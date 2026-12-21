package com.yes.camera.presentation.ui.custom.compose

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.yes.shared.presentation.ui.theme.AppTheme

@Composable
fun RecordButton(
    modifier: Modifier = Modifier,
    isChecked: Boolean = false,
    activeColor: Color = if (isChecked) AppTheme.colors.recordActive else AppTheme.colors.primaryAccent,
    onClick: () -> Unit = {}
) {
    val bgBlack = AppTheme.colors.background
    val btnBg = AppTheme.colors.textPrimary
    val haptic = LocalHapticFeedback.current
    // 1. Отслеживаем состояние нажатия пальцем
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // 2. Пружинная анимация масштаба (как в iOS)
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 1.12f else 1.0f, // 1.12f = увеличение на 12%
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "RecordButtonScale"
    )

    Button(
        modifier = modifier
            .size(AppTheme.dimens.recordButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        onClick = {
            // 2. Вызываем короткий щелчок при срабатывании нажатия
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = btnBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(x = this.size.width / 2f, y = this.size.height / 2f)
            val radiusOuter = size.width / 2f
            val radiusMiddle = radiusOuter * 0.88f // Скорректировано под полный размер Canvas без отступов
            val radiusInner = radiusOuter * 0.78f

            drawCircle(color = bgBlack, radius = radiusMiddle, center = center)
            drawCircle(
                color = activeColor,
                radius = radiusInner,
                center = center
            )
        }
    }
}
