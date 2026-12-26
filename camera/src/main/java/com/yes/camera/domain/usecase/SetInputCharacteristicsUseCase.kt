package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Log
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.mapper.CameraSettingsMapper
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first

@SuppressLint("NewApi")
class SetInputCharacteristicsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository,
    private val externalFlashDetectionHandler: ExternalFlashDetectionHandler,
    private val cameraMapper: CameraMapper = CameraMapper(),
    private val cameraSettingsMapper: CameraSettingsMapper = CameraSettingsMapper()
) : UseCase<SetInputCharacteristicsUseCase.Params, Unit>(dispatcher) {

    private val LOG_TAG = "TIMING_CAPTURE"

    // Мгновенная часть: Камера
    override fun runSync(params: Params) {
        if (params.characteristics.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsed = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
            Log.d(LOG_TAG, "[+$elapsed ms] 02. SetInputCharacteristicsUC.runSync: starting preview capture request")
        }
        cameraRepository.startPreviewCaptureRequest(params.characteristics)
    }

    // Асинхронная часть: Диск и подписка на захват кадров
    override suspend fun run(params: Params) {
        val ucStartTime = System.currentTimeMillis()
        if (params.characteristics.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsedFromClick = if (clickTime > 0) ucStartTime - clickTime else 0
            Log.d(LOG_TAG, "[+$elapsedFromClick ms] 03. SetInputCharacteristicsUC.run: starting capture flow")
            
            val effectiveCharacteristics = params.characteristics

            try {
                if (effectiveCharacteristics.externalFlash) {
                    externalFlashDetectionHandler.handleExternalFlash(effectiveCharacteristics)
                } else {
                    val subStartFromClick = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
                    Log.d(LOG_TAG, "[+$subStartFromClick ms] 05. SetInputCharacteristicsUC: subscribing to photo flow...")
                    val subWaitStart = System.currentTimeMillis()
                    val photoData = cameraRepository.subscribeCapturedPhotoFlow().first()
                    val subWaitEnd = System.currentTimeMillis()
                    val recvFromClick = if (clickTime > 0) subWaitEnd - clickTime else 0
                    Log.d(LOG_TAG, "[+$recvFromClick ms (wait for frame took ${subWaitEnd - subWaitStart}ms)] 07. SetInputCharacteristicsUC: photoData received from flow!")

                    val fastPreviewStart = System.currentTimeMillis()
                    emitFastPreviewBitmap(photoData)
                    val fastPreviewEnd = System.currentTimeMillis()
                    val fastEmittedFromClick = if (clickTime > 0) fastPreviewEnd - clickTime else 0
                    Log.d(LOG_TAG, "[+$fastEmittedFromClick ms (fast preview took ${fastPreviewEnd - fastPreviewStart}ms)] 07b. SetInputCharacteristicsUC: fast preview emitted to UI!")

                    cameraRepository.removeRenderTargets()

                    val processStart = System.currentTimeMillis()
                    val processedPhoto = processPhotoData(photoData)
                    val processEnd = System.currentTimeMillis()
                    val processFromClick = if (clickTime > 0) processEnd - clickTime else 0
                    Log.d(LOG_TAG, "[+$processFromClick ms (YUV->JPEG/location took ${processEnd - processStart}ms)] 08. SetInputCharacteristicsUC: processPhotoData completed")

                    val saveStart = System.currentTimeMillis()
                    val savedUri = saveCapturedPhotoDirectly(
                        photoData = processedPhoto,
                        externalFlash = false,
                        isSubscribed = params.characteristics.isSubscribed
                    )
                    val saveEnd = System.currentTimeMillis()
                    val saveFromClick = if (clickTime > 0) saveEnd - clickTime else 0
                    Log.d(LOG_TAG, "[+$saveFromClick ms (saveCapturedPhoto took ${saveEnd - saveStart}ms)] 14. SetInputCharacteristicsUC: saveCapturedPhotoDirectly completed!")

                    val previewStart = System.currentTimeMillis()
                    emitPreviewBitmap(processedPhoto, savedUri)
                    val previewEndFromClick = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
                    Log.d(LOG_TAG, "[+$previewEndFromClick ms (emitPreview took ${System.currentTimeMillis() - previewStart}ms)] 15. SetInputCharacteristicsUC: emitPreviewBitmap completed!")
                }

                settingsRepository.setSettings(cameraSettingsMapper.mapToData(params.characteristics.copy(isCaptureRequested = false)))
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Error in capture flow subscription: ${e.message}", e)
            } finally {
                if (!effectiveCharacteristics.externalFlash) {
                    cameraRepository.removeRenderTargets()
                }
            }
        } else {
            settingsRepository.setSettings(cameraSettingsMapper.mapToData(params.characteristics.copy(isCaptureRequested = false)))
            cameraRepository.removeRenderTargets()
        }
    }

    private fun emitFastPreviewBitmap(photoData: CapturedPhotoData) {
        val fastJpegBytes = photoData.jpegBytes ?: if (photoData.yuvBytes != null && photoData.rawWidth > 0 && photoData.rawHeight > 0) {
            cameraMapper.convertYuvBytesToFastPreviewJpeg(photoData.yuvBytes, photoData.rawWidth, photoData.rawHeight)
        } else null
        if (fastJpegBytes != null) {
            val bitmap = cameraRepository.processCapturedBitmap(fastJpegBytes)
            if (bitmap != null) {
                cameraRepository.setCapturedBitmap(bitmap, null)
            }
        }
    }

    private fun emitPreviewBitmap(photoData: CapturedPhotoData, photoUri: Uri?) {
        val bytes = photoData.jpegBytes ?: return
        val bitmap = cameraRepository.processCapturedBitmap(bytes)
        if (bitmap != null) {
            cameraRepository.setCapturedBitmap(bitmap, photoUri?.toString())
        }
    }

    private fun processPhotoData(photoData: CapturedPhotoData): CapturedPhotoData {
        val location = if (photoData.saveLocation) locationRepository.getCurrentLocation() else null
        val jpegBytes = photoData.jpegBytes ?: if (photoData.yuvBytes != null && photoData.rawWidth > 0 && photoData.rawHeight > 0) {
            cameraMapper.convertYuvBytesToJpeg(photoData.yuvBytes, photoData.rawWidth, photoData.rawHeight)
        } else null
        return photoData.copy(
            jpegBytes = jpegBytes,
            location = location
        )
    }

    private suspend fun saveCapturedPhotoDirectly(
        photoData: CapturedPhotoData,
        externalFlash: Boolean,
        isSubscribed: Boolean
    ): Uri? {
        try {
            if (externalFlash && !isSubscribed) {
                Log.d(LOG_TAG, "Skipping save: external flash requires active subscription.")
                return null
            }
            return imageStorageRepository.saveCapturedPhoto(photoData)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Error saving captured photo: ${e.message}", e)
            return null
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
