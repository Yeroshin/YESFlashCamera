package com.yes.update.presentation.vm

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.yes.update.data.repository.UpdateRepository
import com.yes.update.domain.usecase.CheckAppUpdateUseCase
import com.yes.update.domain.usecase.StartAppUpdateUseCase
import com.yes.update.domain.usecase.StartUpdateParams
import com.yes.update.presentation.contract.UpdateContract.*
import com.yes.update.presentation.mapper.MapperUI
import com.yes.update.presentation.model.UpdateUI
import com.yes.shared.presentation.vm.BaseDependency
import com.yes.shared.presentation.vm.BaseViewModel

class UpdateViewModel(
    private val checkAppUpdateUseCase: CheckAppUpdateUseCase,
    private val startAppUpdateUseCase: StartAppUpdateUseCase,
    private val updateRepository: UpdateRepository,
    private val mapperUI: MapperUI
) : BaseViewModel<Event, State, BaseViewModel.UiEffect>() {

    interface DependencyResolver {
        fun resolveUpdateDependency(): BaseDependency
    }

    override fun createInitialState(): State {
        return State(UpdateState.Idle)
    }

    override fun handleEvent(event: Event) {
        when (event) {
            is Event.CheckUpdate -> checkForUpdate(event.activity)
            is Event.StartUpdate -> startUpdate(event.activity, event.updateInfo)
            is Event.CompleteUpdate -> completeUpdate()
        }
    }

    private fun checkForUpdate(activity: Activity) {
        setState { copy(updateState = UpdateState.Checking) }
        withUseCaseScope(
            onError = {
                setState { copy(updateState = UpdateState.Error(it.message ?: "Failed to check update")) }
            },
            block = {
                val info = checkAppUpdateUseCase()
                val updateUI = mapperUI.map(info)
                if (updateUI.updateAvailable) {
                    setState { copy(updateState = UpdateState.Available(updateUI)) }
                    startUpdate(activity, updateUI)
                } else {
                    setState { copy(updateState = UpdateState.UpToDate) }
                }
            }
        )
    }

    private fun startUpdate(activity: Activity, updateUI: UpdateUI) {
        if (updateUI.appUpdateInfo == null) return
        withUseCaseScope(
            onError = {
                setState { copy(updateState = UpdateState.Error("Failed to start update: ${it.message}")) }
            },
            block = {
                startAppUpdateUseCase(
                    StartUpdateParams(
                        activity = activity,
                        appUpdateInfo = updateUI.appUpdateInfo,
                        updateType = updateUI.updateType
                    )
                )
            }
        )
    }

    private fun completeUpdate() {
        updateRepository.completeFlexibleUpdate()
    }

    class Factory(
        val checkAppUpdateUseCase: CheckAppUpdateUseCase,
        val startAppUpdateUseCase: StartAppUpdateUseCase,
        val updateRepository: UpdateRepository,
        val mapperUI: MapperUI
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return UpdateViewModel(
                checkAppUpdateUseCase,
                startAppUpdateUseCase,
                updateRepository,
                mapperUI
            ) as T
        }
    }
}
