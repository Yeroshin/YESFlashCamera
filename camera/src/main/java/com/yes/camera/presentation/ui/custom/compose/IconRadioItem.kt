package com.yes.camera.presentation.ui.custom.compose

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yes.camera.presentation.model.RadioGroupItem
import com.yes.shared.presentation.ui.theme.AppTheme

@Composable
fun createIconRadioItem(
    id: RadioGroupItem,
    resId: Int?,
    valid: Boolean = false
): RadioUiItem<RadioGroupItem> {
    return RadioUiItem(id = id, valid = valid) { selected ->
        resId?.let {
            val isValid = LocalItemValid.current
            val color = if (isValid) AppTheme.colors.recordActive else if (selected) AppTheme.colors.primaryAccent else AppTheme.colors.iconPrimary
            VectorShadow(
                Modifier.size(AppTheme.dimens.iconDefault),
                vectorColor = color,
                shadowColor = AppTheme.colors.shadow,
                resId = it
            )
        }
    }
}

@Composable
fun IconRadioContent(
    resId: Int,
    selected: Boolean
) {
    val isValid = LocalItemValid.current
    val color = if (isValid) AppTheme.colors.recordActive else if (selected) AppTheme.colors.primaryAccent else AppTheme.colors.iconPrimary
    VectorShadow(
        Modifier.size(AppTheme.dimens.iconDefault),
        vectorColor = color,
        shadowColor = AppTheme.colors.shadow,
        resId = resId
    )
}
