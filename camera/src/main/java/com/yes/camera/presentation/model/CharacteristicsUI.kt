package com.yes.camera.presentation.model

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import com.yes.camera.domain.model.DEFAULT_ISO_VALUES
import com.yes.camera.domain.model.DEFAULT_SHUTTER_SPEEDS
import com.yes.camera.domain.model.DEFAULT_WB_VALUES
import kotlinx.collections.immutable.persistentListOf
import com.yes.shared.domain.Dimensions
import kotlinx.collections.immutable.ImmutableList

@Immutable
data class CharacteristicsUI(
    val shutterItems: ImmutableList<SelectorItem> = persistentListOf(),
    val isoItems: ImmutableList<SelectorItem> = persistentListOf(),
    val wbItems: ImmutableList<SelectorItem> = persistentListOf(),
    val wbModeItems: List<RadioGroupItem> = emptyList(),
    val focusItems: ImmutableList<SelectorItem> = persistentListOf(),
    val focusModeItems: List<RadioGroupItem> = emptyList(),
    val magnifierItems: ImmutableList<SelectorItem> = persistentListOf(),
    val characteristicsItems: ImmutableList<RadioGroupItem> = persistentListOf(),

    val backCamera: Boolean = true,
    val sensorOrientation: Int = 90,
    val shutterValue: String? = null,
    val shutterPosition: Int = 0,
    val isoValue: String? = null,
    val isoPosition: Int = 0,
    val wbValue: String? = null,
    val wbPosition: Int = 0,
    val wbMode: ModeItem.WbItem? = null,
    val focusValue: String? = null,
    val focusPosition: Int = 0,
    val focusMode: ModeItem.FocusItem? = null,
    val magnifierValue: String? = null,
    val touchPoint: Offset? = Offset(0.5f, 0.5f),
    val fullScreen: Boolean = false,
    val resolution: String? = null,
    val aspectRatio: Dimensions? = null,
    val imgFormat: String = "JPEG",
    val filePath: String = "",
    val isFocused: Boolean = false,
    val capturedBitmap: Bitmap? = null,
    val latestPhotoUri: String? = null,
    val gridEnabled: Boolean = true,
    val saveLocation: Boolean = false,
    val externalFlash: Boolean = false,
    val externalFlashPower: Int = 24,
    val histogramEnabled: Boolean = true,
    val flashEnabled: Boolean = false,
    val selfTimerEnabled: Boolean = false,
    val isSubscribed: Boolean = false,

    // Flags for Auto/Manual status from Domain
    val isShutterAuto: Boolean = true,
    val isIsoAuto: Boolean = true,
    val isWbAuto: Boolean = true,
    val isFocusAuto: Boolean = true,

    val isCaptureRequested: Boolean = false,

    val histogramData: Map<Int, Int> = emptyMap(),
    val allStandardShutterSpeeds: Map<Long, String> = DEFAULT_SHUTTER_SPEEDS,
    val allStandardIsoValues: List<Int> = DEFAULT_ISO_VALUES,
    val standardWbValues: List<Int> = DEFAULT_WB_VALUES,
    val selectedCategory: SettingsItem = SettingsItem.SHUTTER
) {
    val isAutoForSelectedCategory: Boolean
        get() = when (selectedCategory) {
            SettingsItem.SHUTTER -> isShutterAuto
            SettingsItem.ISO -> isIsoAuto
            SettingsItem.WB -> isWbAuto
            SettingsItem.FOCUS -> isFocusAuto
            else -> false
        }

    val currentCategoryItems: List<SelectorItem>
        get() = when (selectedCategory) {
            SettingsItem.SHUTTER -> shutterItems
            SettingsItem.ISO -> isoItems
            SettingsItem.WB -> wbItems
            SettingsItem.FOCUS -> focusItems
            SettingsItem.MAGNIFIER -> magnifierItems
        }

    val currentCategoryPosition: Int
        get() = when (selectedCategory) {
            SettingsItem.SHUTTER -> shutterPosition
            SettingsItem.ISO -> isoPosition
            SettingsItem.WB -> wbPosition
            SettingsItem.FOCUS -> focusPosition
            SettingsItem.MAGNIFIER -> {
                val index = magnifierItems.indexOfFirst { it.value == magnifierValue }
                if (index >= 0) index else 0
            }
        }
}

@Immutable
sealed interface RadioGroupItem  {
    val id: Enum<*>

    data class IconItem(
        override val id: Enum<*>,
        val title: String = "",
        val iconRes: Int
    ) : RadioGroupItem

    data class TextItem(
        override val id: Enum<*>,
        val title: String,
        val currentValue: String
    ) : RadioGroupItem
}

@Immutable
data class SelectorItem(
    val id: Int,
    val value: String,
    val valid: Boolean = true
)

enum class SettingsItem  {
    SHUTTER, ISO, FOCUS, WB, MAGNIFIER
}

sealed interface ModeItem {
    enum class WbItem: ModeItem {
        AUTO, INCANDESCENT, FLUORESCENT, WARM_FLUORESCENT, DAYLIGHT, CLOUDY_DAYLIGHT, TWILIGHT, SHADE
    }

    enum class FocusItem: ModeItem {
        MACRO, CONTINUOUS, TOUCH, INFINITE
    }
}
