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
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {}
) {
    val shutterFraction = remember { Animatable(0f) }

    LaunchedEffect(isOpen) {
        if (isOpen) {
            shutterFraction.snapTo(0f)
            shutterFraction.animateTo(
                targetValue = 0.5f,
                animationSpec = tween(durationMillis = 150)
            )
            shutterFraction.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 150)
            )
            onToggle()
        }
    }

    val bgColor = Color.Black

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Нижний слой — контент (превью камеры)
        content()

        // 2. Рисуем шторки только во время анимации
        val fraction = shutterFraction.value
        if (fraction > 0f) {
            // Верхняя шторка
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fraction)
                    .align(Alignment.TopStart)
                    .background(bgColor)
            )

            // Нижняя шторка
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fraction)
                    .align(Alignment.BottomStart)
                    .background(bgColor)
            )
        }
    }
}


