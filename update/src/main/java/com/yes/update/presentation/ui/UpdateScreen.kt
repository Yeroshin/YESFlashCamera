package com.yes.update.presentation.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.yes.update.presentation.ui.views.UpdateScreenSuccess
import com.yes.update.presentation.vm.UpdateViewModel
import com.yes.update.presentation.contract.UpdateContract

@Composable
fun UpdateScreen(
    updateViewModel: UpdateViewModel,
    onBackClick: () -> Unit
) {
    val viewState = updateViewModel.uiState.collectAsState()

    UpdateScreenSuccess(
        updateState = viewState.value.updateState,
        onBackClick = onBackClick,
        onCheckUpdate = { activity ->
            updateViewModel.setEvent(UpdateContract.Event.CheckUpdate(activity))
        },
        onStartUpdate = { activity, updateUI ->
            updateViewModel.setEvent(UpdateContract.Event.StartUpdate(activity, updateUI))
        }
    )
}
