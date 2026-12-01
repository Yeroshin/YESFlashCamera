package com.yes.update.presentation.contract

import android.app.Activity
import com.yes.update.presentation.model.UpdateUI
import com.yes.shared.presentation.vm.BaseViewModel.UiEffect
import com.yes.shared.presentation.vm.BaseViewModel.UiEvent
import com.yes.shared.presentation.vm.BaseViewModel.UiState

class UpdateContract {
    sealed class Event : UiEvent {
        data class CheckUpdate(val activity: Activity) : Event()
        data class StartUpdate(val activity: Activity, val updateInfo: UpdateUI) : Event()
        data object CompleteUpdate : Event()
    }

    data class State(
        val updateState: UpdateState
    ) : UiState

    sealed class UpdateState {
        data object Idle : UpdateState()
        data object Checking : UpdateState()
        data class Available(val update: UpdateUI) : UpdateState()
        data object UpToDate : UpdateState()
        data class Error(val message: String) : UpdateState()
    }
}
