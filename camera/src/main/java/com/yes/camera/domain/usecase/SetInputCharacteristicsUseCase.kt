package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.util.Log
import com.yes.camera.data.repository.CameraRepository
import com.yes.camera.data.repository.ImageStorageRepository
import com.yes.camera.data.repository.LocationRepository
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first

@SuppressLint("NewApi")
class SetInputCharacteristicsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository
) : UseCase<SetInputCharacteristicsUseCase.Params, Unit>(dispatcher) {

    private val TAG = "SetInputCharacteristicsUC"
    
    // Мгновенная часть: Камера
    override fun runSync(params: Params) {
        cameraRepository.startPreviewCaptureRequest(params.characteristics)
    }

    // Асинхронная часть: Диск и подписка на захват кадров
    override suspend fun run(params: Params) {
        settingsRepository.setCharacteristics(params.characteristics)

        if (params.characteristics.isCaptureRequested) {
            try {
                if (params.characteristics.externalFlash && params.characteristics.isSubscribed) {
                    // External flash mode: subscription continues for raw YUV analysis
                    cameraRepository.subscribeCapturedPhotoFlow().collect { photoData ->
                        // Raw YUV bytes (photoData.yuvBytes) will be analyzed here for flash peak detection
                        val processedPhoto = processPhotoData(photoData)
                        emitPreviewBitmap(processedPhoto)
                        saveCapturedPhotoDirectly(
                            photoData = processedPhoto,
                            externalFlash = true,
                            isSubscribed = params.characteristics.isSubscribed
                        )
                    }
                } else {
                    // Single capture mode: capture one frame, then remove render targets
                    val photoData = cameraRepository.subscribeCapturedPhotoFlow().first()
                    val processedPhoto = processPhotoData(photoData)
                    emitPreviewBitmap(processedPhoto)
                    saveCapturedPhotoDirectly(
                        photoData = processedPhoto,
                        externalFlash = false,
                        isSubscribed = params.characteristics.isSubscribed
                    )
                    cameraRepository.removeRenderTargets()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in capture flow subscription: ${e.message}", e)
            }
        } else {
            cameraRepository.removeRenderTargets()
        }
    }

    private fun emitPreviewBitmap(photoData: CapturedPhotoData) {
        val bytes = photoData.jpegBytes ?: return
        val bitmap = cameraRepository.processCapturedBitmap(bytes)
        if (bitmap != null) {
            cameraRepository.setCapturedBitmap(bitmap)
        }
    }

    private fun processPhotoData(photoData: CapturedPhotoData): CapturedPhotoData {
        val location = if (photoData.saveLocation) locationRepository.getCurrentLocation() else null
        return photoData.copy(location = location)
    }

    private suspend fun saveCapturedPhotoDirectly(
        photoData: CapturedPhotoData,
        externalFlash: Boolean,
        isSubscribed: Boolean
    ) {
        try {
            if (externalFlash && !isSubscribed) {
                Log.d(TAG, "Skipping save: external flash requires active subscription.")
                return
            }
            imageStorageRepository.saveCapturedPhoto(photoData)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving captured photo: ${e.message}", e)
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
