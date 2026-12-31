package com.yes.camera.domain.model

import android.graphics.Bitmap
import com.yes.shared.domain.Dimensions
import com.yes.shared.domain.ImgFormat

val DEFAULT_SHUTTER_SPEEDS = mapOf(
    250_000L to "1/4000",
    500_000L to "1/2000",
    1_000_000L to "1/1000",
    2_000_000L to "1/500",
    4_000_000L to "1/250",
    8_000_000L to "1/125",
    16_000_000L to "1/60",
    33_333_333L to "1/30",
    66_666_666L to "1/15",
    125_000_000L to "1/8",
    250_000_000L to "1/4",
    500_000_000L to "1/2",
    1_000_000_000L to "1s",
    2_000_000_000L to "2s",
    4_000_000_000L to "4s"
)
val DEFAULT_ISO_VALUES = listOf(50, 100, 200, 400, 800, 1600, 3200, 6400, 12800, 25600)
val DEFAULT_WB_VALUES = listOf(1000, 2000, 3000, 4000, 5000, 6000, 7000, 8000, 9000, 10000)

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
    val isSubscribed: Boolean = false,
    val allStandardShutterSpeeds: Map<Long, String> = DEFAULT_SHUTTER_SPEEDS,
    val allStandardIsoValues: List<Int> = DEFAULT_ISO_VALUES,
    val standardWbValues: List<Int> = DEFAULT_WB_VALUES
)
