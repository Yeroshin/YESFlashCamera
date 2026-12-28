package com.yes.camera.domain.usecase

import android.os.Build
import androidx.annotation.RequiresApi
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher

class CloseCameraUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val locationRepository: LocationRepository
) : UseCase<Unit, Unit>(dispatcher) {
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override suspend fun run() {
        try {
            locationRepository.stopTracking()
        } catch (_: Exception) {}
        cameraRepository.closeCamera()
    }
}
