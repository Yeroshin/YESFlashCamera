package com.yes.camera.presentation.ui.custom.compose

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yes.shared.presentation.ui.theme.AppTheme
import kotlinx.coroutines.launch
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin


@Composable
fun RecordButton(
    modifier: Modifier = Modifier,
    isChecked: Boolean = false,
    activeColor: Color = if (isChecked) AppTheme.colors.recordActive else Color(0xFF232528),
    onClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val scale = remember { Animatable(1.0f) }
    val scope = rememberCoroutineScope()

    val infiniteTransition = rememberInfiniteTransition(label = "ringGradient")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "plasmaPhase"
    )

    val blobColors = remember {
        listOf(
            Color(0xFFFF2E93), // Неоново-розовый
            Color(0xFF00BBF9), // Электрик-голубой
            Color(0xFF9D4EDD), // Глубокий фиолетовый
            Color(0xFF00F5D4)  // Мятно-бирюзовый
        )
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .size(AppTheme.dimens.recordButtonSize)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .drawBehind {
                val radiusOuter = size.minDimension / 2f

                // 1. Внешний тонкий матовый ободок с лёгким объёмом (верхний свет / нижняя тень)
                val bezelWidth = radiusOuter * 0.22f
                val bezelCenterRadius = radiusOuter - (bezelWidth / 2f)
              /*  drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF34373B), // Светлый край сверху
                            activeColor, // Основной матовый графит
                            Color(0xFF161719)  // Тень снизу
                        )
                    ),

                    radius = bezelCenterRadius,
                    center = center,
                    style = Stroke(width = bezelWidth)
                )*/
                drawCircle(
                    color = Color.White,
                    radius = bezelCenterRadius,
                    center = center
                )
                // Тёмная канавка-углубление между ободком и внутренней частью
                val grooveOuterRadius = radiusOuter - bezelWidth
                drawCircle(
                    color = Color(0xFF0E0F11),
                    radius = grooveOuterRadius,
                    center = center
                )

                // 2. Тончайшая переливающаяся подсветка на внутреннем радиусе
                val innerRadius = radiusOuter * 0.70f
                val glowStrokeWidth = radiusOuter * 0.03f
                val glowCenterRadius = innerRadius + (glowStrokeWidth / 2f)
                val glowStyle = Stroke(width = glowStrokeWidth)

                // Базовый тёмный контур под светящимся кольцом
                drawCircle(
                    color = Color(0xFF1A1A2E),
                    radius = glowCenterRadius,
                    center = center,
                    style = glowStyle
                )

                // Мягкое рассеянное свечение (ореол) вокруг тонкой линии
                val haloStyle = Stroke(width = glowStrokeWidth * 3.2f)

                val frequencies = listOf(
                    1f to 2f,
                    2f to 1f,
                    3f to 2f,
                    2f to 3f
                )

                blobColors.forEachIndexed { index, color ->
                    val (freqX, freqY) = frequencies[index]
                    val offsetAngle = index * (PI.toFloat() / 2f)

                    val blobX = center.x + cos(phase * freqX + offsetAngle) * glowCenterRadius
                    val blobY = center.y + sin(phase * freqY + offsetAngle) * glowCenterRadius
                    val blobCenter = Offset(blobX, blobY)

                    val pulse = 1f + 0.2f * sin(phase * 2f + index)
                    val blobRadius = radiusOuter * 0.65f * pulse

                    // Внешний мягкий ореол подсветки
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                color.copy(alpha = 0.45f),
                                color.copy(alpha = 0.12f),
                                Color.Transparent
                            ),
                            center = blobCenter,
                            radius = blobRadius
                        ),
                        radius = glowCenterRadius,
                        center = center,
                        style = haloStyle
                    )

                    // Чёткая тонкая неоновая нить на внутреннем радиусе
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                color.copy(alpha = 0.95f),
                                color.copy(alpha = 0.4f),
                                Color.Transparent
                            ),
                            center = blobCenter,
                            radius = blobRadius
                        ),
                        radius = glowCenterRadius,
                        center = center,
                        style = glowStyle
                    )
                }

                // 3. Внутренняя матовая кнопка с мягким градиентом объёма
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.92f),
                            activeColor
                        )
                    ),
                    radius = innerRadius,
                    center = center
                )

                // Тонкий внутренний блик по верхнему краю центральной кнопки
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    radius = innerRadius - 0.5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .semantics {
                role = Role.Button
                contentDescription = "Record"
            }
            .pointerInput(onClick) {
                detectTapGestures(
                    onPress = {
                        context.vibrateClick()

                        val pressJob = scope.launch {
                            scale.animateTo(
                                targetValue = 1.22f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessHigh
                                )
                            )
                        }

                        val released = tryAwaitRelease()
                        pressJob.cancel()

                        scope.launch {
                            scale.animateTo(
                                targetValue = 1.0f,
                                initialVelocity = -6f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioHighBouncy,
                                    stiffness = Spring.StiffnessLow,
                                    visibilityThreshold = 0.0005f
                                )
                            )
                        }

                        if (released) {
                            onClick()
                        }
                    }
                )
            }
    )
}




fun Context.vibrateClick(durationMs: Long = 50L) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return

    runCatching {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val effect = VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_TOUCH)
                    .build()
                vibrator.vibrate(effect, attrs)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            }
            else -> {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }
}
