package com.yes.camera.presentation.contract

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import androidx.compose.runtime.Stable
import com.yes.camera.presentation.model.CharacteristicsUI
import com.yes.camera.presentation.model.SettingsItem
import com.yes.shared.presentation.vm.BaseViewModel.*
import kotlinx.coroutines.flow.StateFlow

object CaptureTimingTracker {
    @Volatile
    var captureClickTime: Long = 0L
}

class CameraContract {
    sealed class Event : UiEvent {
        data object OnGetOffers : Event()
        data class OnStartVideoRecord(val enabled: Boolean, val isSubscribed: Boolean = false) : Event()
        data class OnSingleCapture(val isSubscribed: Boolean = false) : Event()
        data object OnSaveCapturedImage : Event()
        data object OnCancelCapturedImage : Event()
        data class OnShowCapturedPreview(val bitmap: Bitmap) : Event()
        data object OnClearCapturedBitmap : Event()
        data class OnOpenCamera(
            val backCamera: Boolean? = null,
            val surfaceTexture: SurfaceTexture
        ): Event()
        data object OnCloseCamera: Event()
        data class OnSetCharacteristics(
            val characteristics:CharacteristicsUI
        ): Event()
        data class OnSelectCategory(
            val category: SettingsItem
        ): Event()

    }
    @Stable
    data class State(
        val state:CameraState,
    ) : UiState

    sealed class CameraState {
        data class Error(
            val error:Throwable,
        ): CameraState()
        data object Idle : CameraState()
        data object Loading : CameraState()
        data class Success(
            val characteristicsFlow: StateFlow<CharacteristicsUI>,
        ) : CameraState()
        data class CapturedPreview(
            val bitmap: Bitmap
        ) : CameraState()

    }
    sealed class Effect : UiEffect {
        data object UnknownException : Effect()
    }
}
