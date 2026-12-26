package com.yes.camera.domain.repository

import android.media.Image

fun interface YuvFrameAnalyzer {
    fun analyze(image: Image)
}
