package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.mapper.CameraSettingsMapper
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.FrameCaptureProcessor
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.domain.repository.LumaProcessor
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

@OptIn(FlowPreview::class)
@SuppressLint("NewApi")
class SetInputCharacteristicsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository,
    private val externalFlashDetectionHandler: ExternalFlashDetectionHandler,
    private val cameraMapper: CameraMapper = CameraMapper(),
    private val cameraSettingsMapper: CameraSettingsMapper = CameraSettingsMapper(),
    private val frameCaptureProcessor: FrameCaptureProcessor,
    private val histogramProcessor: LumaProcessor,
    private val exposureCalculator: ExposureCalculator = ExposureCalculator()
) : UseCase<SetInputCharacteristicsUseCase.Params, Unit>(dispatcher) {

    private val LOG_TAG = "TIMING_CAPTURE"

    override suspend fun run(params: Params) {
        var effectiveCharacteristics = params.characteristics

        val shutter = effectiveCharacteristics.shutterValue
        val iso = effectiveCharacteristics.isoValue
        val isShutterPriority = shutter != null && iso == null
        val isIsoPriority = iso != null && shutter == null

        if (effectiveCharacteristics.isCaptureRequested) {
            // Single frame capture request: calculate parameter once from latest histogram snapshot
            if (isShutterPriority || isIsoPriority) {
                val histogram = try {
                    histogramProcessor.histogramFlow.first()
                } catch (_: Exception) {
                    emptyMap()
                }

                val currentLum = exposureCalculator.calculateMeanLuminance(histogram)
                val command = exposureCalculator.calculateCommand(currentLum)

                if (isShutterPriority) {
                    val computedIso = exposureCalculator.adjustIso(
                        currentIso = effectiveCharacteristics.isoValue ?: 100,
                        isoRange = effectiveCharacteristics.isoRange,
                        command = command
                    )
                    effectiveCharacteristics = effectiveCharacteristics.copy(isoValue = computedIso)
                } else {
                    val computedShutter = exposureCalculator.adjustShutter(
                        currentShutter = effectiveCharacteristics.shutterValue ?: 33_333_333L,
                        shutterRange = effectiveCharacteristics.shutterRange,
                        command = command
                    )
                    effectiveCharacteristics = effectiveCharacteristics.copy(shutterValue = computedShutter)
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
                    externalFlashDetectionHandler.handleExternalFlash(effectiveCharacteristics)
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
                    val savedUri = imageStorageRepository.saveCapturedPhoto(frame, effectiveCharacteristics)
                    val saveEnd = System.currentTimeMillis()
                    val saveFromClick = if (clickTime > 0) saveEnd - clickTime else 0
                    Log.d(
                        LOG_TAG,
                        "[+$saveFromClick ms (saveCapturedPhoto took ${saveEnd - saveStart}ms)] 14. SetInputCharacteristicsUC: saveCapturedPhoto completed!"
                    )

                    if (savedUri != null) {
                        val currentBitmap = cameraRepository.subscribeCameraSettings().value?.capturedBitmap
                        if (currentBitmap != null) {
                            cameraRepository.setCapturedBitmap(currentBitmap, savedUri.toString())
                        }
                    }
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

            // Continuous exposure monitoring in priority modes
            if (isShutterPriority || isIsoPriority) {
                var currentTrackedIso = effectiveCharacteristics.isoValue ?: 100
                var currentTrackedShutter = effectiveCharacteristics.shutterValue ?: 33_333_333L

                try {
                    histogramProcessor.histogramFlow
                        .sample(1000.milliseconds)
                        .collect { histogram ->
                            if (histogram.isEmpty()) return@collect

                            val currentLum = exposureCalculator.calculateMeanLuminance(histogram)
                            val command = exposureCalculator.calculateCommand(currentLum)

                            var hasChanged = false
                            if (isShutterPriority) {
                                val newIso = exposureCalculator.adjustIso(
                                    currentIso = currentTrackedIso,
                                    isoRange = effectiveCharacteristics.isoRange,
                                    command = command
                                )
                                if (newIso != currentTrackedIso) {
                                    currentTrackedIso = newIso
                                    effectiveCharacteristics = effectiveCharacteristics.copy(isoValue = newIso)
                                    hasChanged = true
                                }
                            } else {
                                val newShutter = exposureCalculator.adjustShutter(
                                    currentShutter = currentTrackedShutter,
                                    shutterRange = effectiveCharacteristics.shutterRange,
                                    command = command
                                )
                                if (newShutter != currentTrackedShutter) {
                                    currentTrackedShutter = newShutter
                                    effectiveCharacteristics = effectiveCharacteristics.copy(shutterValue = newShutter)
                                    hasChanged = true
                                }
                            }

                            if (hasChanged) {
                                // Only update camera hardware preview request; do NOT persist computed priority value to settingsRepository
                                cameraRepository.startPreviewCaptureRequest(effectiveCharacteristics)
                            }
                        }
                } catch (e: Exception) {
                    Log.d(LOG_TAG, "Continuous priority tracking stopped: ${e.message}")
                }
            }
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
