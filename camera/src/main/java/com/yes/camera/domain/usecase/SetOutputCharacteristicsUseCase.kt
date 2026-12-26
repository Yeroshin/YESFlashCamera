package com.yes.camera.domain.usecase

import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.model.Characteristics
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
@Deprecated("not used")
class SetOutputCharacteristicsUseCase (
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository
) : UseCase<SetOutputCharacteristicsUseCase.Params, Unit>(dispatcher) {
    override suspend fun run(params: Params) {

        cameraRepository.startPreviewCaptureRequest(params.characteristics)

    }

    data class Params(
        val characteristics: Characteristics
    )
}