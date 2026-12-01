package com.yes.update.domain.usecase

import com.yes.shared.domain.UseCase
import com.yes.update.data.repository.UpdateRepository
import com.yes.update.domain.model.UpdateInfoModel
import kotlinx.coroutines.CoroutineDispatcher

class CheckAppUpdateUseCase(
    dispatcher: CoroutineDispatcher,
    private val updateRepository: UpdateRepository
) : UseCase<Unit, UpdateInfoModel>(dispatcher) {
    override suspend fun run(): UpdateInfoModel {
        return updateRepository.checkForUpdate()
    }
}
