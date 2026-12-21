package com.yes.camera.presentation.ui

import android.Manifest
import android.content.Intent
import android.graphics.SurfaceTexture
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yes.shared.presentation.ui.theme.AppTheme
import com.yes.camera.presentation.contract.CameraContract
import com.yes.camera.presentation.model.CharacteristicsUI
import com.yes.camera.presentation.ui.custom.compose.CameraPreviewContainer
import com.yes.camera.presentation.ui.custom.gles.GLRenderer
import com.yes.camera.presentation.ui.views.CameraScreenSuccess
import com.yes.camera.presentation.ui.views.CapturedImageScreen
import com.yes.camera.presentation.ui.views.ErrorScreen
import com.yes.camera.presentation.vm.CameraViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.yes.shared.presentation.ui.PermissionManager
import com.yes.shared.utils.CameraThreadManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import androidx.core.graphics.toColorInt


/*
@Composable
fun CameraScreen(
    onSettingsClick: () -> Unit
    // Убираем cameraViewModel как параметр — он будет создан внутри
) {
    val context = LocalContext.current

    // Получаем фабрику аналогично вашему коду в Activity
    val factory = remember {
        (context.applicationContext as CameraViewModel.DependencyResolver)
            .resolveCameraDependency()
            .viewModelFactory
    }

    // Создаём ViewModel с фабрикой
    val cameraViewModel: CameraViewModel = viewModel(factory = factory)
    val renderer = remember {
        GLRenderer(context) { surfaceTexture ->
            surfaceTexture.setDefaultBufferSize(1920, 1080)
            cameraViewModel.setEvent(
                CameraContract.Event.OnOpenCamera(true, surfaceTexture)
            )
        }
    }

    val viewState = cameraViewModel.uiState.collectAsState()
/////////////////
    when (val state = viewState.value.state) {
        is CameraContract.CameraState.Idle -> { /* Placeholder */ }
        is CameraContract.CameraState.Loading -> { /* Progress indicator */ }
        is CameraContract.CameraState.Success -> {
            CameraScreenSuccess(
                context = context,
                renderer = renderer,
                characteristicsInit = state.characteristics,
                onSettingsClick = {
                    cameraViewModel.setEvent(CameraContract.Event.OnCloseCamera)
                    onSettingsClick()
                },
                onStartVideoRecord = { enabled ->
                    cameraViewModel.setEvent(CameraContract.Event.OnStartVideoRecord(enabled))
                },
                onCharacteristicChanged = { characteristics ->
                    cameraViewModel.setEvent(CameraContract.Event.OnSetCharacteristics(characteristics))
                },
                fullScreen = state.characteristics.fullScreen
            )
        }
    }

    // Дополнительные remember для оптимизации, как в вашем коде
    val shutterSpeeds = remember { ShutterSpeedsResourcesProvider(context).getShutterSpeeds() }
}
*/

///////////////////////////
///////////////////////////


/////////////////////////////


@Composable
fun CameraScreen(
    cameraViewModel: CameraViewModel,
    isSubscribed: Boolean,
    onBillingClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val context = LocalContext.current
    var surface: SurfaceTexture? by remember {
        mutableStateOf(null)
    }
    val cameraThreadManager = remember { CameraThreadManager() }
    var hasPermission by remember { mutableStateOf(false) }
    var isPermanentDenied by remember { mutableStateOf(false) }
   /* PermissionManager(
        permissions = arrayOf(
            Manifest.permission.CAMERA,
            //  Manifest.permission.READ_MEDIA_IMAGES
        ),
        onPermissionsGranted = {
            hasPermission = true
            // Всё содержимое из оригинальной ветки if (permissionsGranted)


        },
        onPermissionsDenied = { isPermanent, onRetry ->
            hasPermission = false


        }
    )*/
    val registryOwner = LocalActivityResultRegistryOwner.current
        ?: error("No ActivityResultRegistryOwner found")
    val permissionManager = remember {
        PermissionManager(
            context = context,
            registry = registryOwner.activityResultRegistry,
            permissions = arrayOf(Manifest.permission.CAMERA),
            onPermissionsGranted = {
                hasPermission = true // Рендерер ниже сразу увидит этот флаг
            },
            onPermissionsDenied = { isPermanent ->
                isPermanentDenied = isPermanent
            }
        )
    }

    // 2. Жизненный цикл менеджера разрешений.
    // Отрабатывает строго ОДИН РАЗ при открытии и закрытии экрана.
    DisposableEffect(permissionManager) {
        permissionManager.register()
        permissionManager.checkAndRequestPermissions()

        onDispose {
            permissionManager.unregister() // Чистим за собой реестр лаунчеров
        }
    }
    val renderer = remember(hasPermission) {
        if (hasPermission) {
            GLRenderer(
                context = context,
                cameraHandler = cameraThreadManager.handler
            ) { surfaceTexture ->

                surface = surfaceTexture
               /* surfaceTexture.setDefaultBufferSize(
                    1920, 1080
                /*,4096,3072*//*1920, 1080*/)*/
                cameraViewModel.setEvent(
                    CameraContract.Event.OnOpenCamera(backCamera = null, surfaceTexture = surfaceTexture)
                )
            }
        } else null

    }

    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner, renderer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    renderer?.onPause()
                    surface = null
                    cameraViewModel.setEvent(CameraContract.Event.OnCloseCamera)
                }
                Lifecycle.Event.ON_RESUME -> {
                    renderer?.onResume()
                }
                else -> {}
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            renderer?.onPause()
            surface = null
            cameraViewModel.setEvent(CameraContract.Event.OnCloseCamera)
        }
    }
    var surfaceViewSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(renderer) {
        // Ждем, когда размеры станут известны (не 0)
        snapshotFlow { surfaceViewSize }
            .filter { it.width > 0 && it.height > 0 }
            .first() // Берем только самое первое валидное значение
            .let {
                val freshestState = cameraViewModel.uiState.value.state
                val charsFlow = (freshestState as? CameraContract.CameraState.Success)?.characteristicsFlow
                val currentChars = charsFlow?.value ?: CharacteristicsUI()

                val mag = currentChars.magnifierValue?.replace("x", "")?.toFloatOrNull() ?: 1f
                val frame = if (currentChars.isFocused) 1 else 0
                val tintColor = if (currentChars.isFocused) {
                    "#00ff00".toColorInt()
                } else {
                    "#ff0000".toColorInt()
                }
                renderer?.configureMagnifier(mag, frame = frame, tintColor = tintColor)

                val point = currentChars.touchPoint ?: Offset(0.5f, 0.5f)
                val normalizedX = point.x * 2f - 1f
                val normalizedY = -(point.y * 2f - 1f)
                renderer?.handleTouchPress(normalizedX, normalizedY)
            }
    }
    val onPreviewTouch: (Offset) -> Unit = remember(cameraViewModel) {
        { offset -> 
            val freshestState = cameraViewModel.uiState.value.state
            (freshestState as? CameraContract.CameraState.Success)?.let { successState ->
                val currentChars = successState.characteristicsFlow.value
                cameraViewModel.setEvent(
                    CameraContract.Event.OnSetCharacteristics(
                        currentChars.copy(touchPoint = offset)
                    )
                )
            }
        }
    }
    val viewState = cameraViewModel.uiState.collectAsState()
    val currentState = viewState.value.state
    if (hasPermission && renderer != null) {
        Box(
            modifier = Modifier.fillMaxSize().background(AppTheme.colors.background),
            contentAlignment = Alignment.TopCenter
        ) {
            val characteristicsFlow = (currentState as? CameraContract.CameraState.Success)?.characteristicsFlow
            
            LaunchedEffect(isSubscribed) {
                val currentChars = characteristicsFlow?.value ?: CharacteristicsUI()
                if (currentChars.isSubscribed != isSubscribed) {
                    cameraViewModel.setEvent(
                        CameraContract.Event.OnSetCharacteristics(
                            currentChars.copy(isSubscribed = isSubscribed)
                        )
                    )
                }
            }

            // We only collect fullScreen and aspectRatio here to minimize recompositions.
            // Even better: use collectAsState with a selector if available, or map it.
            // For now, let's just collect the whole thing but be aware of the performance.
            // Optimization: CameraPreviewContainer will only recompose if these values change
            // because of the remember block below.
            val characteristics by (characteristicsFlow ?: MutableStateFlow(CharacteristicsUI())).collectAsState()

            LaunchedEffect(characteristics.sensorOrientation, characteristics.backCamera) {
                renderer.sensorOrientation = characteristics.sensorOrientation
                renderer.isBackCamera = characteristics.backCamera
            }

            val isFullScreen = remember(characteristics.fullScreen) {
                characteristics.fullScreen
            }

            val currentAspectRatio = remember(characteristics.aspectRatio) {
                characteristics.aspectRatio
            }

            // 2. ОПТИМИЗАЦИЯ: Фиксируем колбэк изменения размера.
            // Теперь эта лямбда имеет стабильную ссылку и не провоцирует перерисовку.
            val onSizeChangedIndexed = remember {
                { size: IntSize -> surfaceViewSize = size }
            }

            // ТЕПЕРЬ ВСЕ АРГУМЕНТЫ НА 100% СТАБИЛЬНЫ:
            // renderer — закеширован
            // fullScreen — примитив Boolean (Stable)
            // aspectRatio — закеширован через remember
            // onSizeChanged — закеширован
            // onTouchPoint — закеширован (onPreviewTouch)
            //
            // Результат: При изменении ISO этот блок кода будет СКИПАТЬСЯ (Skip)!
            val configuration = LocalConfiguration.current
            val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            var previewSize by remember { mutableStateOf(IntSize.Zero) }
            var previewPosition by remember { mutableStateOf(Offset.Zero) }

            CameraPreviewContainer(
                modifier = Modifier
                    .padding(top = if (characteristics.fullScreen || isLandscape) AppTheme.dimens.none else AppTheme.dimens.cameraTopPadding)
                    .onGloballyPositioned { coordinates ->
                        previewSize = coordinates.size
                        previewPosition = coordinates.positionInRoot()
                    },
                renderer = renderer,
                fullScreen = isFullScreen,
                aspectRatio = currentAspectRatio,
                gridEnabled = characteristics.gridEnabled,
                onSizeChanged = onSizeChangedIndexed,
                onTouchPoint = onPreviewTouch
            )


            when (currentState) {
                CameraContract.CameraState.Idle -> {
                    /* Показать idle UI если нужно */
                }

                CameraContract.CameraState.Loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = AppTheme.colors.iconPrimary
                    )
                }

                is CameraContract.CameraState.Success -> {
                    CameraScreenSuccess(
                        context = context,
                        renderer = renderer,
                        characteristicsFlow = currentState.characteristicsFlow,
                        previewSize = previewSize,
                        previewPosition = previewPosition,
                        onSettingsClick = {
                            cameraViewModel.setEvent(CameraContract.Event.OnCloseCamera)
                            onSettingsClick()
                        },
                        onStartVideoRecord = { enabled, isSubscribedVal ->
                            cameraViewModel.setEvent(CameraContract.Event.OnStartVideoRecord(enabled, isSubscribedVal))
                        },
                        onSingleCapture = { isSubscribedVal ->
                            cameraViewModel.setEvent(CameraContract.Event.OnSingleCapture(isSubscribedVal))
                        },
                        onSetCharacteristic = { characteristics ->
                            cameraViewModel.setEvent(
                                CameraContract.Event.OnSetCharacteristics(characteristics)
                            )
                        },
                        onSelectCategory = { category ->
                            cameraViewModel.setEvent(
                                CameraContract.Event.OnSelectCategory(category)
                            )
                        },
                        onSwitchCamera = {
                            surface?.let { surfaceTexture ->
                                val currentBack = currentState.characteristicsFlow.value.backCamera
                                cameraViewModel.setEvent(
                                    CameraContract.Event.OnOpenCamera(!currentBack, surfaceTexture)
                                )
                            }
                        },
                        onThumbnailClick = { bitmap, savePath ->
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                if (!savePath.isNullOrEmpty() && savePath.startsWith("content://")) {
                                    setDataAndType(Uri.parse(savePath), "vnd.android.cursor.dir/image")
                                } else {
                                    setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "vnd.android.cursor.dir/image")
                                }
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            try {
                                context.startActivity(intent)
                                cameraViewModel.setEvent(CameraContract.Event.OnClearCapturedBitmap)
                            } catch (e: Exception) {
                                Log.e("CameraScreen", "Failed to launch folder viewer: ${e.message}", e)
                                cameraViewModel.setEvent(CameraContract.Event.OnShowCapturedPreview(bitmap))
                            }
                        },
                        onClearCapturedBitmap = {
                            cameraViewModel.setEvent(CameraContract.Event.OnClearCapturedBitmap)
                        },
                        isSubscribed = isSubscribed,
                        onBillingClick = onBillingClick
                    )
                }

                is CameraContract.CameraState.CapturedPreview -> {
                    CapturedImageScreen(
                        bitmap = currentState.bitmap,
                        onBackClick = {
                            cameraViewModel.setEvent(CameraContract.Event.OnCancelCapturedImage)
                        }
                    )
                }

                is CameraContract.CameraState.Error -> {
                    ErrorScreen(error = currentState.error) {
                        surface?.let {
                            cameraViewModel.setEvent(
                                CameraContract.Event.OnOpenCamera(backCamera = null, surfaceTexture = it)
                            )
                        }

                    }
                }
            }
        }
    }else{
       /* Column {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isPermanent) {
                    Text("Разрешение заблокировано. Пожалуйста, включите его в настройках.")
                    Spacer(modifier = Modifier.height(8.dp))

                    Button(onClick = {
                        val intent =
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        context.startActivity(intent)
                    }) {
                        Text("Открыть настройки")
                    }
                } else {
                    Text("Для работы приложения необходим доступ к камере")
                    Button(onClick = onRetry) {
                        Text("Дать разрешение")
                    }
                }
            }
        }*/
        CameraScreenError(
            //  onRetryPermission: () -> Unit,
            onSettingsClick= {
                val intent =
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                context.startActivity(intent)
            }
        )
    }


}


// Композит для экрана ошибки
@Composable
fun CameraScreenError(
    //  onRetryPermission: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Разрешение на камеру не предоставлено",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        /*  Button(onClick = onRetryPermission) {
              Text("Запросить разрешение снова")
          }*/
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onSettingsClick) {
            Text("Вернуться в настройки")
        }
    }
}


