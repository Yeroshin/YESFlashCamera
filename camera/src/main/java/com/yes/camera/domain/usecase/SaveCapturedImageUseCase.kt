package com.yes.camera.domain.usecase

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class SaveCapturedImageUseCase(
    dispatcher: CoroutineDispatcher,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository
) : UseCase<CapturedPhotoData, Unit>(dispatcher) {

    private val TAG = "SaveCapturedImageUC"

    override suspend fun run(params: CapturedPhotoData) {
        try {
            if (params.isExternalFlash && !params.isSubscribed) {
                Log.d(TAG, "Skipping save: external flash requires active subscription.")
                return
            }
            val location = if (params.saveLocation) locationRepository.getCurrentLocation() else null
            val photoToSave = params.copy(location = location)
            imageStorageRepository.saveCapturedPhoto(photoToSave)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving captured photo: ${e.message}", e)
        }
    }
}
