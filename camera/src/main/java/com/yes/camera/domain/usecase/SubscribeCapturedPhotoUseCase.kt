package com.yes.camera.domain.usecase

import android.os.Build
import androidx.annotation.RequiresApi
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class SubscribeCapturedPhotoUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository
) : UseCase<Unit, Flow<CapturedPhotoData>>(dispatcher) {

    override suspend fun run(): Flow<CapturedPhotoData> {
        return cameraRepository.subscribeCapturedPhotoFlow()
    }
}
