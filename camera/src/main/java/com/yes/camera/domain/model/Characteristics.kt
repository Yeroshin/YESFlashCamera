package com.yes.camera.domain.model

import android.graphics.Bitmap
import com.yes.shared.domain.Dimensions
import com.yes.shared.domain.ImgFormat

data class Characteristics(
    val backCamera: Boolean? = null,
    val sensorOrientation: Int = 90,
    val isoValue: Int? = null,
    val isoRange: IntRange = IntRange(0, 0),
    val shutterValue: Long? = null,
    val shutterRange: LongRange = LongRange(0L, 0L),
    val wbValue: Int? = null,
    val wbMode: Int? = null,
    val wbValueItems: List<Int>? = null,
    val wbModeItems: IntArray? = null,
    val focusValue: Float? = null,
    val focusMode: Int? = null,
    val minFocusValue: Float = 0f,
    val maxFocusValue: Float = 0f,
    val resolution: Dimensions = Dimensions(0, 0),
    val resolutionItems: List<Dimensions> = emptyList(),
    val touchPoint: FloatArray? = null,
    val fullscreen: Boolean? = null,
    val imgFormat: ImgFormat = ImgFormat.JPEG,
    val filePath: String = "",
    val histogramData: MutableMap<Int, Int> = mutableMapOf(),
    
    // Observed hardware state (Metadata)
    val actualIso: Int? = null,
    val actualShutter: Long? = null,
    val actualFocusDistance: Float? = null,
    val actualWbKelvin: Int? = null,
    val isFocused: Boolean = false,
    val capturedBitmap: Bitmap? = null,
    val latestPhotoUri: String? = null,
    val supportsRaw: Boolean = false,
    val isCaptureRequested: Boolean = false,
    val gridEnabled: Boolean = true,
    val saveLocation: Boolean = false,
    val externalFlash: Boolean = false,
    val externalFlashPower: Int = 24,
    val histogramEnabled: Boolean = true,
    val flashEnabled: Boolean = false,
    val selfTimerEnabled: Boolean = false,
    val isSubscribed: Boolean = false
)
