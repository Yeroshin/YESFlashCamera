package com.yes.camera.domain.usecase

import android.util.Log
import com.yes.camera.data.repository.FrameStreamDispatcher
import com.yes.camera.domain.model.AbstractFrame
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class ExternalFlashDetectionHandler(
    private val externalFlashDetector: ExternalFlashDetector,
    private val frameStreamDispatcher: FrameStreamDispatcher
) {
    private val LOG_TAG = "TIMING_CAPTURE"

    private val _detectedFrameFlow = MutableSharedFlow<AbstractFrame>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val detectedFrameFlow: SharedFlow<AbstractFrame> = _detectedFrameFlow.asSharedFlow()

    fun startDetection(threshold: Float) {
        Log.d(LOG_TAG, "External Flash: Registering YUV analyzer for flash detection (threshold=$threshold)...")
        externalFlashDetector.reset()
        externalFlashDetector.threshold = threshold
        externalFlashDetector.onPeakFrameCaptured = { bestFrame ->
            _detectedFrameFlow.tryEmit(bestFrame)
        }
        frameStreamDispatcher.registerProcessor(externalFlashDetector)
    }

    fun stopDetection() {
        Log.d(LOG_TAG, "External Flash: Unregistering YUV analyzer for flash detection...")
        frameStreamDispatcher.unregisterProcessor(externalFlashDetector)
        externalFlashDetector.onPeakFrameCaptured = null
    }

    fun updateThreshold(threshold: Float) {
        externalFlashDetector.threshold = threshold
    }
}
