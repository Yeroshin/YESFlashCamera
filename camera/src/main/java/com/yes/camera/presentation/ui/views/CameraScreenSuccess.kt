package com.yes.camera.presentation.ui.views

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.OrientationEventListener
import kotlinx.coroutines.Job
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.yes.camera.R
import com.yes.camera.presentation.model.*
import android.graphics.Bitmap
import android.content.res.Configuration
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.camera.presentation.ui.adapter.TextSelectorContent
import com.yes.camera.presentation.ui.custom.compose.*
import com.yes.camera.presentation.ui.custom.gles.GLRenderer
import com.yes.shared.presentation.ui.theme.AppTheme
import com.yes.shared.presentation.ui.theme.FlashCameraTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

enum class LayoutOrientation {
    PORTRAIT, LANDSCAPE_LEFT, LANDSCAPE_RIGHT, REVERSE_PORTRAIT
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun CameraScreenSuccess(
    context: Context,
    renderer: GLRenderer,
    characteristicsFlow: StateFlow<CharacteristicsUI>,
    previewSize: IntSize = IntSize.Zero,
    previewPosition: Offset = Offset.Zero,
    onSettingsClick: () -> Unit,
    onStartVideoRecord: (enabled: Boolean, isSubscribed: Boolean) -> Unit,
    onSingleCapture: (isSubscribed: Boolean) -> Unit,
    onSetCharacteristic: (characteristics: CharacteristicsUI) -> Unit,
    onSelectCategory: (category: SettingsItem) -> Unit,
    onSwitchCamera: () -> Unit = {},
    onThumbnailClick: (Bitmap, String?) -> Unit = { _, _ -> },
    onClearCapturedBitmap: () -> Unit = {},
    isSubscribed: Boolean = false,
    onBillingClick: () -> Unit = {}
) {
    val characteristics by characteristicsFlow.collectAsState()

    val toneGenerator = remember {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
        } catch (e: Exception) {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            toneGenerator?.release()
        }
    }

    var selfTimerCountdown by remember { mutableStateOf<Int?>(null) }
    var selfTimerJob by remember { mutableStateOf<Job?>(null) }

    var layoutOrientation by remember { mutableStateOf(LayoutOrientation.PORTRAIT) }

    DisposableEffect(context) {
        val orientationEventListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val newOrientation = when (orientation) {
                    in 45..135 -> LayoutOrientation.LANDSCAPE_RIGHT
                    in 135..225 -> LayoutOrientation.REVERSE_PORTRAIT
                    in 225..315 -> LayoutOrientation.LANDSCAPE_LEFT
                    else -> LayoutOrientation.PORTRAIT
                }
                if (newOrientation != layoutOrientation) {
                    layoutOrientation = newOrientation
                }
            }
        }
        if (orientationEventListener.canDetectOrientation()) {
            orientationEventListener.enable()
        }
        onDispose {
            orientationEventListener.disable()
        }
    }

    val isLandscape = layoutOrientation == LayoutOrientation.LANDSCAPE_LEFT || layoutOrientation == LayoutOrientation.LANDSCAPE_RIGHT

    // Top elements follow top edge of phone
    val targetTopRotation = when (layoutOrientation) {
        LayoutOrientation.PORTRAIT -> 0f
        LayoutOrientation.LANDSCAPE_LEFT -> 90f
        LayoutOrientation.LANDSCAPE_RIGHT -> 270f
        LayoutOrientation.REVERSE_PORTRAIT -> 180f
    }

    // Bottom elements follow bottom edge of phone (opposite of top when in landscape)
    val targetBottomRotation = when (layoutOrientation) {
        LayoutOrientation.PORTRAIT -> 0f
        LayoutOrientation.LANDSCAPE_LEFT -> 90f
        LayoutOrientation.LANDSCAPE_RIGHT -> 270f
        LayoutOrientation.REVERSE_PORTRAIT -> 180f
    }

    val topRotation by animateFloatAsState(
        targetValue = targetTopRotation,
        animationSpec = tween(durationMillis = 300),
        label = "topRotation"
    )

    val bottomRotation by animateFloatAsState(
        targetValue = targetBottomRotation,
        animationSpec = tween(durationMillis = 300),
        label = "bottomRotation"
    )

    // Sync magnifier
    LaunchedEffect(characteristics.touchPoint) {
        characteristics.touchPoint?.let { point ->
            val normalizedX = point.x * 2f - 1f
            val normalizedY = -(point.y * 2f - 1f)
            renderer.handleTouchPress(normalizedX, normalizedY)
        }
    }

    LaunchedEffect(characteristics.magnifierValue, characteristics.isFocused) {
        val mag = characteristics.magnifierValue?.replace("x", "")?.toFloatOrNull() ?: 1f
        val frame = if (characteristics.isFocused) 1 else 0
        val tintColor = if (characteristics.isFocused) {
            android.graphics.Color.parseColor("#81c784") // Green when focused
        } else {
            android.graphics.Color.parseColor("#d3e2ff") // Primary accent / light blue when searching
        }
        renderer.configureMagnifier(mag, frame = frame, tintColor = tintColor)
    }

    var shutterBoxIsOpen by remember { mutableStateOf(true) }

    val paramsRadioGroupItems = remember(characteristics.characteristicsItems) {
        characteristics.characteristicsItems.map { data ->
            RadioUiItem(id = data.id) { isSelected ->
                when (data) {
                    is RadioGroupItem.IconItem -> {
                        val activeColor = AppTheme.colors.primaryAccent
                        val normalColor = AppTheme.colors.textPrimary
                        val shadowColor = AppTheme.colors.shadow
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = data.title,
                                style = TextStyle(
                                    color = if (isSelected) activeColor else normalColor,
                                    fontSize = 8.sp,
                                    shadow = Shadow(shadowColor, Offset(5f, 5f), 5f)
                                )
                            )
                            VectorShadow(
                                Modifier.size(AppTheme.dimens.iconSmall),
                                vectorColor = if (isSelected) activeColor else AppTheme.colors.iconPrimary,
                                shadowColor = shadowColor,
                                resId = data.iconRes
                            )
                        }
                    }
                    is RadioGroupItem.TextItem -> TextRadioContent(data.title, data.currentValue, isSelected)
                }
            }
        }.toImmutableList()
    }

    val isAutoForCategory = remember(characteristics.isAutoForSelectedCategory) { characteristics.isAutoForSelectedCategory }
    val currentPosition = remember(characteristics.currentCategoryPosition) { characteristics.currentCategoryPosition }
    var isShutterClosed by remember { mutableStateOf(true) }
    val scopeEnteringShutter = rememberCoroutineScope()
    val animationDuration =300

    // 2. Открываем шторки сразу после появления экрана
    LaunchedEffect(Unit) {
        isShutterClosed = false
    }

    // 3. Функция плавного закрытия шторок перед выходом с экрана
    val closeScreenWithShutter: (onFinished: () -> Unit) -> Unit = { onFinished ->
        if (!isShutterClosed) {
            scopeEnteringShutter.launch {
                isShutterClosed = true
                delay(animationDuration.toLong().milliseconds) // Ждём полного закрытия шторок
                onFinished() // Выполняем нужное действие (назад или в настройки)
            }
        }
    }



    val stateFraction by animateFloatAsState(
        targetValue = if (isShutterClosed) 0.5f else 0f,
        animationSpec = tween(durationMillis = animationDuration),
        label = "screenShutter"
    )
    val cameraShutterFraction = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colors.transparent)) {
        if (characteristics.externalFlash && !isSubscribed) {
            Box(
                modifier = Modifier
                    .padding(top = 100.dp)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onBillingClick)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = com.yes.shared.R.drawable.crown),
                        contentDescription = "PRO",
                        modifier = Modifier.size(16.dp),
                        colorFilter = ColorFilter.tint(AppTheme.colors.primaryAccent)
                    )
                    Text(
                        text = "Режим предпросмотра • Сохранение в PRO",
                        color = AppTheme.colors.textPrimary,
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    )
                }
            }
        }

        ShutterBox(
            fraction = cameraShutterFraction.value,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = if (characteristics.fullScreen || isLandscape) {
                        AppTheme.dimens.none
                    } else {
                        AppTheme.dimens.shutterTopPadding
                    }
                )
        ) {
            // Превью камеры
        }
        characteristics.capturedBitmap?.let { rawBitmap ->
            var visible by remember(rawBitmap) { mutableStateOf(true) }
            var animationStarted by remember(rawBitmap) { mutableStateOf(false) }

            val previewRotationDegrees = remember(layoutOrientation, characteristics.sensorOrientation, characteristics.backCamera) {
                val deviceDegrees = when (layoutOrientation) {
                    LayoutOrientation.PORTRAIT -> 0
                    LayoutOrientation.LANDSCAPE_LEFT -> 90
                    LayoutOrientation.REVERSE_PORTRAIT -> 180
                    LayoutOrientation.LANDSCAPE_RIGHT -> 270
                }
                val sensor = characteristics.sensorOrientation
                if (characteristics.backCamera) {
                    (sensor - deviceDegrees + 360) % 360
                } else {
                    (sensor + deviceDegrees) % 360
                }
            }

            val bitmap = remember(rawBitmap, previewRotationDegrees, characteristics.backCamera) {
                if (previewRotationDegrees == 0 && characteristics.backCamera) {
                    rawBitmap
                } else {
                    try {
                        val matrix = Matrix().apply {
                            postRotate(previewRotationDegrees.toFloat())
                            if (!characteristics.backCamera) {
                                postScale(-1f, 1f)
                            }
                        }
                        Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                    } catch (e: Exception) {
                        rawBitmap
                    }
                }
            }

            LaunchedEffect(rawBitmap) {
                val renderTime = System.currentTimeMillis()
                val elapsed = if (CaptureTimingTracker.captureClickTime > 0) renderTime - CaptureTimingTracker.captureClickTime else -1
                Log.d("TIMING_CAPTURE", "=== [+$elapsed ms | $renderTime] 09. UI: Captured preview displayed to user! TOTAL LATENCY: ${elapsed}ms ===")
                animationStarted = false
                visible = true
                delay(50.milliseconds)
                animationStarted = true

                delay(15000.milliseconds) // 5 seconds display
                visible = false
                delay(300.milliseconds) // fade out duration
                onClearCapturedBitmap()
            }

            val progress by animateFloatAsState(
                targetValue = if (animationStarted) 1f else 0f,
                animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
                label = "previewProgress"
            )
            val alpha by animateFloatAsState(
                targetValue = if (visible) 1f else 0f,
                animationSpec = tween(durationMillis = 300),
                label = "previewAlpha"
            )

            if (alpha > 0f) {
                val bitmapWidth = bitmap.width.toFloat()
                val bitmapHeight = bitmap.height.toFloat()
                val aspectRatio = if (bitmapHeight > 0f) bitmapWidth / bitmapHeight else (4f / 3f)

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(alpha = alpha),
                    contentAlignment = Alignment.TopStart
                ) {
                    val density = LocalDensity.current
                    val rootWidthPx = maxWidth.value * density.density
                    val rootHeightPx = maxHeight.value * density.density

                    // Start geometry (matches live CameraPreviewContainer bounds 100%!)
                    val startX = if (previewSize.width > 0) previewPosition.x else 0f
                    val startY = if (previewSize.height > 0) previewPosition.y else 0f
                    val startWidth = if (previewSize.width > 0) previewSize.width.toFloat() else rootWidthPx
                    val startHeight = if (previewSize.height > 0) previewSize.height.toFloat() else rootHeightPx * 0.7f

                    // End geometry (strictly on the left, strictly above parameter value selector with small padding)
                    val thumbHeightPx = with(density) {180.dp.toPx() }
                    val thumbWidthPx = thumbHeightPx * aspectRatio

                    val leftPaddingPx = with(density) { 16.dp.toPx() }
                    val paddingAboveSliderPx = with(density) { 12.dp.toPx() }
                    val controlBarTopApproxPx = rootHeightPx - with(density) { 210.dp.toPx() }

                    val endX = leftPaddingPx
                    val endY = controlBarTopApproxPx - paddingAboveSliderPx - thumbHeightPx
                    val endWidth = thumbWidthPx
                    val endHeight = thumbHeightPx

                    val lerp: (Float, Float, Float) -> Float = { start, stop, fraction -> start + (stop - start) * fraction }

                    val currentX = lerp(startX, endX, progress)
                    val currentY = lerp(startY, endY, progress)
                    val currentWidth = lerp(startWidth, endWidth, progress)
                    val currentHeight = lerp(startHeight, endHeight, progress)
                    val currentCornerRadius = lerp(0f, 16f, progress)

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(currentX.toInt(), currentY.toInt()) }
                            .width(with(density) { currentWidth.toDp() })
                            .height(with(density) { currentHeight.toDp() })
                            .clip(RoundedCornerShape(currentCornerRadius.dp))
                            .background(androidx.compose.ui.graphics.Color.Black)
                            .pointerInput(bitmap) {
                                var dragOffset = Offset.Zero
                                detectDragGestures(
                                    onDragStart = { dragOffset = Offset.Zero },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffset += dragAmount
                                    },
                                    onDragEnd = {
                                        if (dragOffset.getDistance() > 30f || abs(dragOffset.x) > 25f || abs(dragOffset.y) > 25f) {
                                            onClearCapturedBitmap()
                                        }
                                    },
                                    onDragCancel = { dragOffset = Offset.Zero }
                                )
                            }
                            .clickable {
                                onThumbnailClick(bitmap, characteristics.filePath)
                            }
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Captured Preview Animation",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }



        // Top category bar (near top of phone / camera cutout) rotates with topRotation
        UniversalRadioGroup(
            items = paramsRadioGroupItems,
            selectedItem = characteristics.selectedCategory,
            onItemClick = { onSelectCategory(it as SettingsItem) },
            modifier = Modifier
                .padding(AppTheme.dimens.small)
                .fillMaxWidth()
                .padding(top = AppTheme.dimens.large),
            itemRotation = topRotation
        )

        // Top-end resolution & format text rotates with topRotation
        Column(
            modifier = Modifier
                .padding(top = AppTheme.dimens.histogramTopPadding, end = AppTheme.dimens.large)
                .align(Alignment.TopEnd)
                .graphicsLayer { rotationZ = topRotation },
            horizontalAlignment = Alignment.End
        ) {
            characteristics.resolution?.let {
                Text(
                    text = it,
                    textAlign = TextAlign.End,
                    style = TextStyle(
                        color = AppTheme.colors.textPrimary,
                        fontSize = AppTheme.dimens.textMedium,
                        shadow = Shadow(AppTheme.colors.shadow, Offset(5f, 5f), 5f)
                    )
                )
            }
            Text(
                text = characteristics.imgFormat,
                textAlign = TextAlign.End,
                style = TextStyle(
                    color = AppTheme.colors.textPrimary.copy(alpha = 0.8f),
                    fontSize = AppTheme.dimens.textSmall,
                    shadow = Shadow(AppTheme.colors.shadow, Offset(3f, 3f), 3f)
                )
            )
        }

        // Top-start histogram rotates with topRotation
        if (characteristics.histogramEnabled) {
            Histogram(
                modifier = Modifier
                    .padding(start = AppTheme.dimens.large, top = AppTheme.dimens.histogramTopPadding)
                    .align(Alignment.TopStart)
                    .graphicsLayer { rotationZ = topRotation },
                values = characteristics.histogramData,
                widthDp = AppTheme.dimens.histogramWidth,
                heightDp = AppTheme.dimens.histogramHeight
            )
        }

        // Bottom control bar and shutter row rotate with bottomRotation
        Column(
            modifier = Modifier
                .padding(start= 8.dp,end=8.dp,top=8.dp,bottom=2.dp)
                .fillMaxWidth()
               .align(Alignment.BottomCenter),
           // verticalArrangement = Arrangement.spacedBy(AppTheme.dimens.small),
                    horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CameraControlBar(
                selectedCategory = characteristics.selectedCategory,
                isAutoForCategory = isAutoForCategory,
                shutterItems = characteristics.shutterItems,
                isoItems = characteristics.isoItems,
                wbItems = characteristics.wbItems,
                focusItems = characteristics.focusItems,
                magnifierItems = characteristics.magnifierItems,
                currentPosition = currentPosition,
                topRotation = topRotation,
                wbModeItems = characteristics.wbModeItems,
                focusModeItems = characteristics.focusModeItems,
                wbMode = characteristics.wbMode,
                focusMode = characteristics.focusMode,
                renderer = renderer,
                onAutoToggle = {
                    val updated = when (characteristics.selectedCategory) {
                        SettingsItem.SHUTTER -> characteristics.copy(isShutterAuto = !characteristics.isShutterAuto, isSubscribed = isSubscribed)
                        SettingsItem.ISO -> characteristics.copy(isIsoAuto = !characteristics.isIsoAuto, isSubscribed = isSubscribed)
                        SettingsItem.WB -> characteristics.copy(
                            isWbAuto = !characteristics.isWbAuto,
                            wbMode = characteristics.wbMode ?: ModeItem.WbItem.AUTO,
                            isSubscribed = isSubscribed
                        )
                        SettingsItem.FOCUS -> characteristics.copy(
                            isFocusAuto = !characteristics.isFocusAuto,
                            focusMode = characteristics.focusMode ?: ModeItem.FocusItem.CONTINUOUS,
                            isSubscribed = isSubscribed
                        )
                        else -> null
                    }
                    updated?.let(onSetCharacteristic)
                },
                onWbModeClick = { mode: ModeItem.WbItem ->
                    val updated = characteristics.copy(isWbAuto = true, wbValue = null, wbMode = mode, isSubscribed = isSubscribed)
                    onSetCharacteristic(updated)
                },
                onFocusModeClick = { mode: ModeItem.FocusItem ->
                    val updated = characteristics.copy(isFocusAuto = true, focusValue = null, focusMode = mode, isSubscribed = isSubscribed)
                    onSetCharacteristic(updated)
                },
                onValueIndexChanged = { index: Int, newValue: String?, isUserAction: Boolean ->
                    if (isUserAction || isAutoForCategory || characteristics.selectedCategory == SettingsItem.MAGNIFIER) {
                        if (characteristics.selectedCategory == SettingsItem.SHUTTER && newValue != null) {
                            Log.d("TIMING_CAPTURE", "[T=${System.currentTimeMillis()}ms] UI: User changed shutter speed to $newValue")
                        }
                        val updated = when (characteristics.selectedCategory) {
                            SettingsItem.SHUTTER -> characteristics.copy(isShutterAuto = false, shutterValue = newValue, shutterPosition = index, isSubscribed = isSubscribed)
                            SettingsItem.ISO -> characteristics.copy(isIsoAuto = false, isoValue = newValue, isoPosition = index, isSubscribed = isSubscribed)
                            SettingsItem.WB -> characteristics.copy(isWbAuto = false, wbValue = newValue, wbPosition = index, isSubscribed = isSubscribed)
                            SettingsItem.FOCUS -> characteristics.copy(isFocusAuto = false, focusValue = newValue, focusPosition = index, isSubscribed = isSubscribed)
                            SettingsItem.MAGNIFIER -> characteristics.copy(magnifierValue = newValue, isSubscribed = isSubscribed)
                        }
                        onSetCharacteristic(updated)
                    }
                }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(50.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,


            ){
                Column(

                            horizontalAlignment = Alignment.End,
                   // horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        VectorShadow(
                            modifier = Modifier
                                .size(AppTheme.dimens.iconLarge)
                                .graphicsLayer { rotationZ = bottomRotation },
                            resId = R.drawable.timer,
                            vectorColor = if (characteristics.selfTimerEnabled) AppTheme.colors.primaryAccent else AppTheme.colors.iconPrimary,
                            shadowColor = AppTheme.colors.shadow,
                            onClick = {
                                val updated = characteristics.copy(selfTimerEnabled = !characteristics.selfTimerEnabled)
                                onSetCharacteristic(updated)
                            }
                        )
                        VectorShadow(
                            modifier = Modifier
                                .size(AppTheme.dimens.iconLarge)
                                .graphicsLayer { rotationZ = bottomRotation },
                            resId = com.yes.shared.R.drawable.flash_on,
                            vectorColor = if (characteristics.flashEnabled) AppTheme.colors.primaryAccent else AppTheme.colors.iconPrimary,
                            shadowColor = AppTheme.colors.shadow,
                            onClick = {
                                val updated = characteristics.copy(flashEnabled = !characteristics.flashEnabled)
                                onSetCharacteristic(updated)
                            }
                        )
                        VectorShadow(
                            modifier = Modifier
                                .size(AppTheme.dimens.iconLarge)
                                .graphicsLayer { rotationZ = bottomRotation },
                            resId = R.drawable.cameraswitch,
                            vectorColor = AppTheme.colors.iconPrimary,
                            shadowColor = AppTheme.colors.shadow,
                            onClick = onSwitchCamera
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        VectorShadow(
                            modifier = Modifier
                                .size(AppTheme.dimens.iconLarge)
                                .graphicsLayer { rotationZ = bottomRotation },
                            resId = R.drawable.settings,
                            vectorColor = AppTheme.colors.iconPrimary,
                            shadowColor = AppTheme.colors.shadow,
                            onClick = {
                                closeScreenWithShutter(
                                    onSettingsClick
                                )

                            }
                        )
                    }
                }
                var isRecordEnabled by remember { mutableStateOf(false) }
                LaunchedEffect(characteristics.externalFlash) {
                    if (!characteristics.externalFlash) {
                        isRecordEnabled = false
                    }
                }
                val maxScale = 1.25f
                val targetRecordSize = 96.dp
                val maxRecordContainerSize = targetRecordSize * maxScale
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false) // Не растягивает на пустое место (чтобы прижать вправо), но сжимает на узких экранах
                        .widthIn(max = maxRecordContainerSize) // Целевой предел 96.dp * 1.25f = 120.dp
                        .aspectRatio(1f), // Всегда квадрат, без деформации
                    contentAlignment = Alignment.Center
                ) {
                    RecordButton(
                        modifier = Modifier
                            .fillMaxSize(1f / maxScale)
                            .graphicsLayer { rotationZ = bottomRotation },
                        isChecked = characteristics.externalFlash && isRecordEnabled,
                        activeColor = if (characteristics.externalFlash && isRecordEnabled) {
                            AppTheme.colors.recordActive
                        } else {
                            AppTheme.colors.primaryAccent
                        },
                        onClick = {
                            if (characteristics.externalFlash) {
                                isRecordEnabled = !isRecordEnabled
                                onStartVideoRecord(isRecordEnabled, isSubscribed)
                            } else {
                                if (characteristics.selfTimerEnabled) {
                                    selfTimerJob?.cancel()
                                    selfTimerJob = scope.launch {
                                        for (i in 10 downTo 1) {
                                            selfTimerCountdown = i
                                            try {
                                                toneGenerator?.startTone(
                                                    ToneGenerator.TONE_PROP_BEEP,
                                                    150
                                                )
                                            } catch (_: Exception) {
                                            }

                                            val interval = when {
                                                i > 6 -> 1000L
                                                i > 3 -> 600L
                                                else -> 300L
                                            }
                                            delay(interval)
                                        }
                                        selfTimerCountdown = null
                                        cameraShutterFraction.snapTo(0f)
                                        cameraShutterFraction.animateTo(0.5f, tween(120))
                                        cameraShutterFraction.animateTo(0f, tween(120))
                                        CaptureTimingTracker.captureClickTime = System.currentTimeMillis()
                                        Log.d("TIMING_CAPTURE", "[T=0ms | ${CaptureTimingTracker.captureClickTime}] 00. UI: Shutter button clicked (Self-Timer finished)")
                                        onSingleCapture(isSubscribed)
                                    }
                                } else {
                                    CaptureTimingTracker.captureClickTime = System.currentTimeMillis()
                                    Log.d("TIMING_CAPTURE", "[T=0ms | ${CaptureTimingTracker.captureClickTime}] 00. UI: Shutter button clicked")
                                    scope.launch {
                                        cameraShutterFraction.snapTo(0f)
                                        cameraShutterFraction.animateTo(0.5f, tween(120))
                                        cameraShutterFraction.animateTo(0f, tween(120))
                                    }
                                    onSingleCapture(isSubscribed)
                                }
                            }
                        }
                    )
                }
            }
        }

        selfTimerCountdown?.let { count ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),

                contentAlignment = Alignment.Center
            ) {
                Text(
                    modifier = Modifier
                        .graphicsLayer { rotationZ = bottomRotation },
                    text = count.toString(),
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 96.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(Color.Black, Offset(10f, 10f), 10f)
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }

        ShutterBox(
            fraction = stateFraction,
            modifier = Modifier
                .fillMaxSize()

        ) {

        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun CameraScreenSuccessPreview() {
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val renderer = remember { GLRenderer(context, handler) {} }
    val stateFlow = remember {
        MutableStateFlow(
            CharacteristicsUI(
                resolution = "1920x1080",
                shutterValue = "1/60",
                isoValue = "100",
                wbValue = "5000K",
                characteristicsItems = persistentListOf(
                    RadioGroupItem.TextItem(SettingsItem.SHUTTER, "SHUTTER", "1/60"),
                    RadioGroupItem.TextItem(SettingsItem.ISO, "ISO", "100"),
                    RadioGroupItem.TextItem(SettingsItem.WB, "WB", "5000K"),
                    RadioGroupItem.TextItem(SettingsItem.FOCUS, "FOCUS", "A"),
                    RadioGroupItem.TextItem(SettingsItem.MAGNIFIER, "MAGNIFIER", "1")
                ),
                shutterItems = persistentListOf(SelectorItem(0, "1/500"), SelectorItem(1, "1/250"), SelectorItem(2, "1/125"), SelectorItem(3, "1/60")),
                isoItems = persistentListOf(SelectorItem(0, "50"), SelectorItem(1, "100"), SelectorItem(2, "200")),
                isShutterAuto = false,
                isIsoAuto = false
            )
        )
    }
    FlashCameraTheme {
        Box(modifier = Modifier.fillMaxSize().background(AppTheme.colors.background)) {
            CameraScreenSuccess(
                context = context,
                renderer = renderer,
                characteristicsFlow = stateFlow,
                onSettingsClick = {},
                onStartVideoRecord = { _, _ -> },
                onSingleCapture = { _ -> },
                onSetCharacteristic = {},
                onSelectCategory = {}
            )
        }
    }
}

@Composable
private fun CameraControlBar(
    selectedCategory: SettingsItem,
    isAutoForCategory: Boolean,
    shutterItems: ImmutableList<SelectorItem>,
    isoItems: ImmutableList<SelectorItem>,
    wbItems: ImmutableList<SelectorItem>,
    focusItems: ImmutableList<SelectorItem>,
    magnifierItems: ImmutableList<SelectorItem>,
    currentPosition: Int,
    topRotation: Float,
    wbModeItems: List<RadioGroupItem>,
    focusModeItems: List<RadioGroupItem>,
    wbMode: ModeItem.WbItem?,
    focusMode: ModeItem.FocusItem?,
    renderer: GLRenderer,
    onAutoToggle: () -> Unit,
    onWbModeClick: (ModeItem.WbItem) -> Unit,
    onFocusModeClick: (ModeItem.FocusItem) -> Unit,
    onValueIndexChanged: (Int, String?, Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        VectorShadow(
            modifier = Modifier
                .size(AppTheme.dimens.iconLarge)
                .graphicsLayer { rotationZ = topRotation },
            resId = R.drawable.auto,
            vectorColor = if (isAutoForCategory) AppTheme.colors.primaryAccent else AppTheme.colors.iconPrimary,
            shadowColor = AppTheme.colors.shadow,
            onClick = onAutoToggle
        )

        Box(modifier = Modifier.fillMaxWidth().padding(AppTheme.dimens.small).height(40.dp)) {
            if (isAutoForCategory && (selectedCategory == SettingsItem.WB || selectedCategory == SettingsItem.FOCUS)) {
                val modeItems = if (selectedCategory == SettingsItem.FOCUS) focusModeItems else wbModeItems
                val uiModeItems = remember(selectedCategory, modeItems) {
                    modeItems.map { data ->
                        RadioUiItem(id = data.id as ModeItem) { isSelected ->
                            when (data) {
                                is RadioGroupItem.IconItem -> IconRadioContent(data.iconRes, isSelected)
                                is RadioGroupItem.TextItem -> TextRadioContent(data.title, data.currentValue, isSelected)
                            }
                        }
                    }.toImmutableList()
                }
                val selectedMode = if (selectedCategory == SettingsItem.FOCUS) focusMode else wbMode

                UniversalRadioGroup(
                    items = uiModeItems,
                    selectedItem = selectedMode,
                    onItemClick = { mode ->
                        when (mode) {
                            is ModeItem.WbItem -> onWbModeClick(mode)
                            is ModeItem.FocusItem -> onFocusModeClick(mode)
                        }
                    },
                    itemRotation = topRotation
                )
            } else {
                key(selectedCategory) {
                    val categoryItems = when (selectedCategory) {
                        SettingsItem.SHUTTER -> shutterItems
                        SettingsItem.ISO -> isoItems
                        SettingsItem.WB -> wbItems
                        SettingsItem.FOCUS -> focusItems
                        SettingsItem.MAGNIFIER -> magnifierItems
                    }
                    val uiItems = remember(selectedCategory, categoryItems) {
                        categoryItems.map { data ->
                            SelectorUiItem(id = data.id) { isSelected -> TextSelectorContent(data, isSelected) }
                        }
                    }

                    ValueSelector(
                        modifier = Modifier.fillMaxSize(),
                        position = currentPosition,
                        items = uiItems,
                        onSelectedItemChanged = { index, isUserAction ->
                            val newValue = categoryItems.getOrNull(index)?.value
                            if (selectedCategory == SettingsItem.MAGNIFIER) {
                                renderer.configureMagnifier(newValue?.replace("x", "")?.toFloatOrNull() ?: 1f)
                            }
                            onValueIndexChanged(index, newValue, isUserAction)
                        },
                        itemRotation = topRotation
                    )
                }
            }
        }
    }
}
