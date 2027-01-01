package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.yes.camera.data.mapper.CameraSettingsMapper
import com.yes.camera.data.repository.FrameStreamDispatcher
import com.yes.camera.data.repository.HistogramFrameProcessor
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.RawFrame
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.FrameCaptureProcessor
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.domain.repository.LumaProcessor
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.takeWhile
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@SuppressLint("NewApi")
class SetInputCharacteristicsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository,
    private val externalFlashDetectionHandler: ExternalFlashDetectionHandler,
    private val frameStreamDispatcher: FrameStreamDispatcher,
    private val cameraSettingsMapper: CameraSettingsMapper = CameraSettingsMapper(),
    private val frameCaptureProcessor: FrameCaptureProcessor,
    private val histogramProcessor: LumaProcessor,
    private val exposureCalculator: ExposureCalculator = ExposureCalculator(),
    private val histogramFrameProcessor: HistogramFrameProcessor = HistogramFrameProcessor()
) : UseCase<SetInputCharacteristicsUseCase.Params, Unit>(dispatcher) {

    private val LOG_TAG = "TIMING_CAPTURE"

    override suspend fun run(params: Params) {
        var effectiveCharacteristics = params.characteristics

        val shutter = effectiveCharacteristics.shutterValue
        val iso = effectiveCharacteristics.isoValue
        val isShutterPriority = shutter != null && iso == null
        val isIsoPriority = iso != null && shutter == null
        val isFullyAutoExposure = shutter == null && iso == null

        Log.d("EXPOSURE_DEBUG", "run: shutter=$shutter, iso=$iso, isCaptureRequested=${effectiveCharacteristics.isCaptureRequested}, isShutterPriority=$isShutterPriority, isIsoPriority=$isIsoPriority, isFullyAutoExposure=$isFullyAutoExposure")

        if (effectiveCharacteristics.isCaptureRequested) {
            // Single frame capture request: calculate parameter once from latest histogram snapshot
            if (isShutterPriority || isIsoPriority || isFullyAutoExposure) {
                val histogram = try {
                    histogramProcessor.histogramFlow.first()
                } catch (_: Exception) {
                    emptyMap()
                }

                val currentLum = exposureCalculator.calculateMeanLuminance(histogram)
                val command = exposureCalculator.calculateCommand(currentLum)
                Log.d("EXPOSURE_DEBUG", "Single capture: currentLum=$currentLum, command=$command")

                if (isShutterPriority) {
                    val currentCameraData = cameraRepository.subscribeCameraSettings().value
                    val startingIso = currentCameraData?.actualIso ?: currentCameraData?.isoValue ?: effectiveCharacteristics.isoValue ?: 100
                    val computedIso = exposureCalculator.adjustIso(
                        currentIso = startingIso,
                        isoRange = effectiveCharacteristics.isoRange,
                        command = command
                    )
                    effectiveCharacteristics = effectiveCharacteristics.copy(isoValue = computedIso)
                    Log.d("EXPOSURE_DEBUG", "ShutterPriority single capture: startingIso=$startingIso, computedIso=$computedIso")
                } else if (isIsoPriority) {
                    val currentCameraData = cameraRepository.subscribeCameraSettings().value
                    val startingShutter = currentCameraData?.actualShutter ?: currentCameraData?.shutterValue ?: effectiveCharacteristics.shutterValue ?: 33_333_333L
                    val computedShutter = exposureCalculator.adjustShutter(
                        currentShutter = startingShutter,
                        shutterRange = effectiveCharacteristics.shutterRange,
                        command = command
                    )
                    effectiveCharacteristics =
                        effectiveCharacteristics.copy(shutterValue = computedShutter)
                    Log.d("EXPOSURE_DEBUG", "IsoPriority single capture: startingShutter=$startingShutter, computedShutter=$computedShutter")
                } else if (isFullyAutoExposure) {
                    val currentCameraData = cameraRepository.subscribeCameraSettings().value
                    val startingShutter = currentCameraData?.actualShutter ?: currentCameraData?.shutterValue ?: effectiveCharacteristics.shutterValue ?: 33_333_333L
                    val startingIso = currentCameraData?.actualIso ?: currentCameraData?.isoValue ?: effectiveCharacteristics.isoValue ?: 50
                    val (computedShutter, computedIso) = exposureCalculator.adjustAutoExposure(
                        currentShutter = startingShutter,
                        shutterRange = effectiveCharacteristics.shutterRange,
                        currentIso = startingIso,
                        isoRange = effectiveCharacteristics.isoRange,
                        command = command
                    )
                    effectiveCharacteristics = effectiveCharacteristics.copy(
                        shutterValue = computedShutter,
                        isoValue = computedIso
                    )
                    Log.d("EXPOSURE_DEBUG", "FullyAuto single capture: startingShutter=$startingShutter, startingIso=$startingIso -> computedShutter=$computedShutter, computedIso=$computedIso")
                }
            }

            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsed = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
            Log.d(
                LOG_TAG,
                "[+$elapsed ms] 02. SetInputCharacteristicsUC: starting preview capture request"
            )
            cameraRepository.startPreviewCaptureRequest(effectiveCharacteristics)

            val ucStartTime = System.currentTimeMillis()
            val elapsedFromClick = if (clickTime > 0) ucStartTime - clickTime else 0
            Log.d(
                LOG_TAG,
                "[+$elapsedFromClick ms] 03. SetInputCharacteristicsUC.run: starting capture flow"
            )

            try {
                if (effectiveCharacteristics.externalFlash) {
                    val initialPower = settingsRepository.getExternalFlashPower() ?: effectiveCharacteristics.externalFlashPower
                    externalFlashDetectionHandler.startDetection(initialPower.toFloat())
                    try {
                        externalFlashDetectionHandler.detectedFrameFlow.collect { frame ->
                            val activeCharacteristics = cameraRepository.subscribeCameraSettings().value ?: effectiveCharacteristics
                           /* if (activeCharacteristics.isSubscribed) {*/
                                imageStorageRepository.saveCapturedPhoto(frame, activeCharacteristics)
                           // }
                        }
                    } finally {
                        externalFlashDetectionHandler.stopDetection()
                        cameraRepository.removeRenderTargets()
                    }
                } else {
                    val subStartFromClick =
                        if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
                    Log.d(
                        LOG_TAG,
                        "[+$subStartFromClick ms] 05. SetInputCharacteristicsUC: taking capture frame from camera repository..."
                    )

                    val frame = frameCaptureProcessor.captureFrame()
                    val subWaitEnd = System.currentTimeMillis()
                    val recvFromClick = if (clickTime > 0) subWaitEnd - clickTime else 0
                    Log.d(
                        LOG_TAG,
                        "[+$recvFromClick ms] 07. SetInputCharacteristicsUC: capture frame received from camera repository!"
                    )

                    val saveStart = System.currentTimeMillis()
                    imageStorageRepository.saveCapturedPhoto(frame, effectiveCharacteristics)
                    val saveEnd = System.currentTimeMillis()
                    val saveFromClick = if (clickTime > 0) saveEnd - saveStart else 0
                    Log.d(
                        LOG_TAG,
                        "[+$saveFromClick ms (saveCapturedPhoto took ${saveEnd - saveStart}ms)] 14. SetInputCharacteristicsUC: saveCapturedPhoto completed!"
                    )

                    cameraRepository.removeRenderTargets()
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Error in capture flow subscription: ${e.message}", e)
            }
        } else {
            // Preview mode: persist user intent (where priority parameter is null) into settingsRepository
            val intentCharacteristics = params.characteristics.copy(isCaptureRequested = false)
            settingsRepository.setSettings(
                cameraSettingsMapper.mapToData(intentCharacteristics)
            )

            // Send initial capture request to camera
            cameraRepository.startPreviewCaptureRequest(effectiveCharacteristics)

            // Continuous exposure monitoring in priority or fully auto modes
            if (isShutterPriority || isIsoPriority || isFullyAutoExposure) {
                val currentCameraData = cameraRepository.subscribeCameraSettings().value
                var currentTrackedIso = currentCameraData?.actualIso ?: currentCameraData?.isoValue ?: effectiveCharacteristics.isoValue ?: 50
                var currentTrackedShutter = currentCameraData?.actualShutter ?: currentCameraData?.shutterValue ?: effectiveCharacteristics.shutterValue ?: 33_333_333L

                val initialIsShutterPriority = isShutterPriority
                val initialIsFullyAuto = isFullyAutoExposure

                try {
                    histogramProcessor.histogramFlow
                        .sample(1000.milliseconds)
                        .takeWhile {
                            val current = settingsRepository.getCharacteristics()
                            val shutterP = current.shutterValue != null && current.isoValue == null
                            val isoP = current.isoValue != null && current.shutterValue == null
                            val fullyAuto = current.shutterValue == null && current.isoValue == null
                            when {
                                initialIsShutterPriority -> shutterP
                                initialIsFullyAuto -> fullyAuto
                                else -> isoP
                            }
                        }
                        .collect { histogram ->
                            if (histogram.isEmpty()) return@collect

                            val currentLum = exposureCalculator.calculateMeanLuminance(histogram)
                            val command = exposureCalculator.calculateCommand(currentLum)
                            Log.d("EXPOSURE_DEBUG", "Continuous tracking: currentLum=$currentLum, command=$command, currentTrackedShutter=$currentTrackedShutter, currentTrackedIso=$currentTrackedIso")

                            var hasChanged = false
                            if (initialIsShutterPriority) {
                                val newIso = exposureCalculator.adjustIso(
                                    currentIso = currentTrackedIso,
                                    isoRange = effectiveCharacteristics.isoRange,
                                    command = command
                                )
                                Log.d("EXPOSURE_DEBUG", "ShutterPriority tracking: newIso=$newIso, oldIso=$currentTrackedIso")
                                if (newIso != currentTrackedIso) {
                                    currentTrackedIso = newIso
                                    effectiveCharacteristics =
                                        effectiveCharacteristics.copy(isoValue = newIso)
                                    hasChanged = true
                                }
                            } else if (initialIsFullyAuto) {
                                val (newShutter, newIso) = exposureCalculator.adjustAutoExposure(
                                    currentShutter = currentTrackedShutter,
                                    shutterRange = effectiveCharacteristics.shutterRange,
                                    currentIso = currentTrackedIso,
                                    isoRange = effectiveCharacteristics.isoRange,
                                    command = command
                                )
                                Log.d("EXPOSURE_DEBUG", "FullyAuto tracking: newShutter=$newShutter, newIso=$newIso, oldShutter=$currentTrackedShutter, oldIso=$currentTrackedIso")
                                if (newShutter != currentTrackedShutter || newIso != currentTrackedIso) {
                                    currentTrackedShutter = newShutter
                                    currentTrackedIso = newIso
                                    effectiveCharacteristics = effectiveCharacteristics.copy(
                                        shutterValue = newShutter,
                                        isoValue = newIso
                                    )
                                    hasChanged = true
                                }
                            } else {
                                val newShutter = exposureCalculator.adjustShutter(
                                    currentShutter = currentTrackedShutter,
                                    shutterRange = effectiveCharacteristics.shutterRange,
                                    command = command
                                )
                                Log.d("EXPOSURE_DEBUG", "IsoPriority tracking: newShutter=$newShutter, oldShutter=$currentTrackedShutter")
                                if (newShutter != currentTrackedShutter) {
                                    currentTrackedShutter = newShutter
                                    effectiveCharacteristics =
                                        effectiveCharacteristics.copy(shutterValue = newShutter)
                                    hasChanged = true
                                }
                            }

                            if (hasChanged) {
                                Log.d("EXPOSURE_DEBUG", "Parameters changed, updating preview capture request: shutter=${effectiveCharacteristics.shutterValue}, iso=${effectiveCharacteristics.isoValue}")
                                // Only update camera hardware preview request; do NOT persist computed value to settingsRepository
                                cameraRepository.startPreviewCaptureRequest(effectiveCharacteristics)
                            }
                        }
                } catch (e: Exception) {
                    Log.d(LOG_TAG, "Continuous tracking stopped: ${e.message}")
                }
            }
        }
    }

    fun subscribeCameraSettings(): Flow<Characteristics> {
        // 1. Поток настроек.
        val settingsFlow = settingsRepository.subscribeSettings()
            .onStart { emit(settingsRepository.getCharacteristics()) }
            .distinctUntilChanged()

        // 2. Поток гистограммы.
        val histogramFlow = settingsFlow
            .flatMapLatest { settings ->
                if (settings.histogramEnabled) {
                    flow {
                        frameStreamDispatcher.registerProcessor(histogramFrameProcessor)
                        try {
                            histogramFrameProcessor.histogramFlow
                                .sample(100.milliseconds)
                                .collect { emit(it) }
                        } finally {
                            frameStreamDispatcher.unregisterProcessor(histogramFrameProcessor)
                        }
                    }
                } else {
                    flowOf(emptyMap())
                }
            }
            .onStart { emit(emptyMap()) }
            .distinctUntilChanged()

        // 3. Поток характеристик из камеры. 
        // Начинаем с текущего значения (даже если оно null), чтобы не блокировать combine.
        val cameraCharacteristicsFlow = cameraRepository.subscribeCameraSettings()
            .onStart { emit(cameraRepository.subscribeCameraSettings().value) }
            .distinctUntilChanged()
        
        // 4. Поток захваченных кадров (превью bitmap) от ImageStorageRepository как единственного источника превью.
        val capturedImageFlow = imageStorageRepository.subscribePreviewBitmap()
            .onStart { emit(null) }
            .distinctUntilChanged()

        // 5. Объединение данных.
        return combine(
            capturedImageFlow,
            cameraCharacteristicsFlow,
            histogramFlow,
            settingsFlow
        ) { capturedImageFlow, cameraData, histogram, settings ->
            // Если данных от камеры еще нет, берем данные из настроек как базу
            val base = cameraData ?: settings
            base.copy(
                isoValue = cameraData?.actualIso ?: settings.isoValue,
                shutterValue = cameraData?.actualShutter ?: settings.shutterValue,
                wbValue = cameraData?.actualWbKelvin ?: settings.wbValue,
                wbMode = settings.wbMode ?: base.wbMode,
                focusValue = settings.focusValue,
                focusMode = settings.focusMode ?: base.focusMode,
                fullscreen = settings.fullscreen,
                resolution = settings.resolution,
                imgFormat = settings.imgFormat,
                supportsRaw = cameraData?.supportsRaw ?: settings.supportsRaw,
                gridEnabled = settings.gridEnabled,
                saveLocation = settings.saveLocation,
                externalFlash = settings.externalFlash,
                externalFlashPower = settings.externalFlashPower,
                histogramEnabled = settings.histogramEnabled,
                isSubscribed = base.isSubscribed,
                histogramData = histogram.toMutableMap(),
                capturedBitmap = capturedImageFlow
            )
        }.catch { e ->
            Log.e(LOG_TAG, "Subscription error: ${e.message}")
            throw e
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
