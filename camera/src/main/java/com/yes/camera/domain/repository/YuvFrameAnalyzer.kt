package com.yes.camera.domain.repository

import android.media.Image

@Deprecated("Replaced by FrameProcessor and FrameStreamDispatcher")
fun interface YuvFrameAnalyzer {
    fun analyze(image: Image)
}
