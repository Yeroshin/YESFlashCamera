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
                    // External flash mode: subscription continues
                    cameraRepository.subscribeCapturedPhotoFlow().collect { photoData ->
                        val yuvBytes = photoData.yuvBytes // ImageFormat.YUV_420_888 bytes
                        // TODO: Implement flash detection analysis on YUV bytes later
                        saveCapturedPhotoDirectly(photoData)
                    }
                } else {
                    // Single capture mode: capture one frame, then remove render targets
                    val photoData = cameraRepository.subscribeCapturedPhotoFlow().first()
                    val yuvBytes = photoData.yuvBytes // ImageFormat.YUV_420_888 bytes
                    // TODO: Implement flash detection analysis on YUV bytes later
                    saveCapturedPhotoDirectly(photoData)
                    cameraRepository.removeRenderTargets()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in capture flow subscription: ${e.message}", e)
            }
        } else {
            cameraRepository.removeRenderTargets()
        }
    }

    private suspend fun saveCapturedPhotoDirectly(photoData: CapturedPhotoData) {
        try {
            if (photoData.isExternalFlash && !photoData.isSubscribed) {
                Log.d(TAG, "Skipping save: external flash requires active subscription.")
                return
            }
            val location = if (photoData.saveLocation) locationRepository.getCurrentLocation() else null
            val photoToSave = photoData.copy(location = location)
            imageStorageRepository.saveCapturedPhoto(photoToSave)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving captured photo: ${e.message}", e)
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
