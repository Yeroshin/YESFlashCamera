package com.yes.camera.presentation.ui.custom.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
fun ShutterBox(
    fraction: Float, // 0f — полностью открыто, 0.5f — полностью закрыто
    modifier: Modifier = Modifier,
    shutterColor: Color = Color.Black,
    content: @Composable () -> Unit = {}
) {
    // Защита от некорректных значений за пределами [0f, 0.5f]
    val clampedFraction = fraction.coerceIn(0f, 0.5f)

    Box(modifier = modifier.fillMaxSize()) {
        content()

        if (clampedFraction > 0f) {
            // Верхняя шторка
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(clampedFraction)
                    .align(Alignment.TopStart)
                    .background(shutterColor)
            )

            // Нижняя шторка
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(clampedFraction)
                    .align(Alignment.BottomStart)
                    .background(shutterColor)
            )
        }
    }
}


