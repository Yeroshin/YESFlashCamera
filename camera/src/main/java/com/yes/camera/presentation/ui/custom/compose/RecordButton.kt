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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.Color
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


@Composable
fun RecordButton(
    modifier: Modifier = Modifier,
    isChecked: Boolean = false,
    activeColor: Color = if (isChecked) AppTheme.colors.recordActive else AppTheme.colors.primaryAccent,
    onClick: () -> Unit = {}
) {
    val bgBlack = AppTheme.colors.background
    val btnBg = AppTheme.colors.textPrimary
    val context = LocalContext.current

    val scale = remember { Animatable(1.0f) }
    val scope = rememberCoroutineScope()





    Box(
        modifier = modifier
            .aspectRatio(1f)
            .size(AppTheme.dimens.recordButtonSize)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .background(btnBg)
            .drawBehind {
                val radiusOuter = size.minDimension / 2f
                drawCircle(
                    color = bgBlack,
                    radius = radiusOuter * 0.88f,
                    center = center
                )
                val innerRadius = radiusOuter * 0.78f
                drawCircle(
                    color = activeColor,
                    radius = innerRadius,
                    center = center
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

                        // 1. Быстро надуваем кнопку при касании (StiffnessHigh)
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

                        // 2. Резко бьём пружиной вниз (initialVelocity = -6f) и даём ей попрыгать
                        scope.launch {
                            scale.animateTo(
                                targetValue = 1.0f,
                                initialVelocity = -6f,
                                animationSpec = spring(
                                    dampingRatio = 0.18f, // Сильный отскок (3-4 колебания)
                                    stiffness = Spring.StiffnessMediumLow,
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
