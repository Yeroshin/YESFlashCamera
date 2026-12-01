package com.yes.update.domain.usecase

import android.app.Activity
import com.yes.shared.domain.UseCase
import com.yes.update.data.repository.UpdateRepository
import com.yes.update.domain.model.UpdateType
import kotlinx.coroutines.CoroutineDispatcher

data class StartUpdateParams(
    val activity: Activity,
    val appUpdateInfo: Any,
    val updateType: UpdateType
)

class StartAppUpdateUseCase(
    dispatcher: CoroutineDispatcher,
    private val updateRepository: UpdateRepository
) : UseCase<StartUpdateParams, Boolean>(dispatcher) {
    override suspend fun run(params: StartUpdateParams): Boolean {
        return updateRepository.startUpdate(params.activity, params.appUpdateInfo, params.updateType)
    }
}
