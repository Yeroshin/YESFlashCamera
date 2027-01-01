package com.yes.camera.presentation.vm

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import android.util.Log
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.usecase.ClearCapturedBitmapUseCase
import com.yes.camera.domain.usecase.CloseCameraUseCase
import com.yes.camera.domain.usecase.OpenCameraUseCase
import com.yes.camera.domain.usecase.SaveCapturedImageUseCase
import com.yes.camera.domain.usecase.SetInputCharacteristicsUseCase
import com.yes.camera.domain.usecase.SubscribeCapturedPhotoUseCase
import com.yes.camera.presentation.contract.CameraContract.*
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.camera.presentation.mapper.MapperUI
import com.yes.camera.presentation.model.CharacteristicsUI
import com.yes.shared.presentation.vm.BaseDependency
import com.yes.shared.presentation.vm.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.CancellationException

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@Stable
class CameraViewModel(
    private val mapper: MapperUI,
    private val openCameraUseCase: OpenCameraUseCase,
    private val closeCameraUseCase: CloseCameraUseCase,
    private val setInputCharacteristicsUseCase: SetInputCharacteristicsUseCase,
    private val saveCapturedImageUseCase: SaveCapturedImageUseCase,
    private val clearCapturedBitmapUseCase: ClearCapturedBitmapUseCase,
    private val subscribeCapturedPhotoUseCase: SubscribeCapturedPhotoUseCase,
) : BaseViewModel<Event, State, Effect>() {
    private val TAG = "CameraViewModel"

    interface DependencyResolver {
        fun resolveCameraDependency(): BaseDependency
    }

    private val _characteristicsInternal = MutableStateFlow(CharacteristicsUI())

    init {
        // Preload initial settings immediately upon ViewModel creation using CoroutinesUseCaseRunner
        withUseCaseScope(
            onError = { Log.e(TAG, "Error preloading initial settings: ${it.message}") },
            onComplete = { Log.d(TAG, "Preloaded initial settings sequence completed") },
            block = {
                val initialData = setInputCharacteristicsUseCase.subscribeCameraSettings().first()
                _characteristicsInternal.value = mapper.map(initialData)
                Log.d(TAG, "Preloaded initial settings successfully in init")
            }
        )
    }

    override fun createInitialState(): State {
        return State(
            CameraState.Idle
        )
    }

    override fun handleEvent(event: Event) {
        when (event) {
            Event.OnGetOffers -> {}
            is Event.OnOpenCamera -> {
                openCamera(event.backCamera, event.surfaceTexture)
            }

            is Event.OnSetCharacteristics -> {
                setCharacteristics(event.characteristics)
            }

            is Event.OnSelectCategory -> {
                _characteristicsInternal.update { it.copy(selectedCategory = event.category) }
            }

            is Event.OnStartVideoRecord -> {
                startVideoRecord(event.enabled, event.isSubscribed)
            }

            is Event.OnSingleCapture -> {
                performSingleCapture(event.isSubscribed)
            }

            Event.OnSaveCapturedImage -> {
                saveCapturedImage()
            }

            Event.OnCancelCapturedImage -> {
                returnToSuccessState()
            }

            is Event.OnShowCapturedPreview -> {
                setState {
                    copy(
                        state = CameraState.CapturedPreview(event.bitmap)
                    )
                }
            }

            Event.OnClearCapturedBitmap -> {
                clearCapturedBitmap()
            }

            Event.OnCloseCamera -> {
                closeCamera()
            }
        }
    }

    private var captureJob: Job? = null

    private fun startVideoRecord(enabled: Boolean, isSubscribed: Boolean) {
        captureJob?.cancel()
        val captureCharacteristics = _characteristicsInternal.value.copy(
            isCaptureRequested = enabled,
            isSubscribed = isSubscribed
        )
        _characteristicsInternal.update { it.copy(isCaptureRequested = enabled, isSubscribed = isSubscribed) }
        val domainModel = mapper.map(captureCharacteristics)
        captureJob = withUseCaseScope(
            onError = { Log.e(TAG, "Video record start error: ${it.message}") },
            onComplete = { Log.d(TAG, "Video record start sequence completed") },
            block = { setInputCharacteristicsUseCase(SetInputCharacteristicsUseCase.Params(domainModel)) }
        )
    }

    private fun performSingleCapture(isSubscribed: Boolean) {
        val clickTime = CaptureTimingTracker.captureClickTime
        val elapsed = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
        Log.d("TIMING_CAPTURE", "[+$elapsed ms] 01. CameraVM: performSingleCapture triggered (isSubscribed=$isSubscribed)")
        val captureCharacteristics = _characteristicsInternal.value.copy(
            isCaptureRequested = true,
            isSubscribed = isSubscribed
        )
        _characteristicsInternal.update { it.copy(isCaptureRequested = false, isSubscribed = isSubscribed) }
        val domainModel = mapper.map(captureCharacteristics)
        withUseCaseScope(
            onError = { Log.e(TAG, "Single capture error: ${it.message}") },
            onComplete = {
                val completeElapsed = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
                Log.d("TIMING_CAPTURE", "[+$completeElapsed ms] Single capture UseCase launch completed")
            },
            block = { setInputCharacteristicsUseCase(SetInputCharacteristicsUseCase.Params(domainModel)) }
        )
    }

    private fun saveCapturedImage() {
        returnToSuccessState()
    }

    private fun clearCapturedBitmap() {
        withUseCaseScope(
            onError = { Log.e(TAG, "Clear captured bitmap error: ${it.message}") },
            onComplete = { Log.d(TAG, "Clear captured bitmap completed") },
            block = {
                clearCapturedBitmapUseCase()
                _characteristicsInternal.update { it.copy(capturedBitmap = null) }
            }
        )
    }

    private fun returnToSuccessState() {
        withUseCaseScope(
            onError = { Log.e(TAG, "Return to success state error: ${it.message}") },
            onComplete = { Log.d(TAG, "Return to success state completed") },
            block = {
                clearCapturedBitmapUseCase()
                val isExternal = _characteristicsInternal.value.externalFlash
                _characteristicsInternal.update { it.copy(capturedBitmap = null, isCaptureRequested = isExternal) }
                setState {
                    copy(
                        state = CameraState.Success(
                            characteristicsFlow = _characteristicsInternal.asStateFlow()
                        )
                    )
                }
            }
        )
    }

    fun getChanges(old: Characteristics, new: Characteristics): Map<String, Pair<Any?, Any?>> {
        val changes = mutableMapOf<String, Pair<Any?, Any?>>()

        old::class.java.declaredFields.forEach { field ->
            field.isAccessible = true
            val oldVal = field.get(old)
            val newVal = field.get(new)

            if (oldVal != newVal) {
                if (oldVal is IntArray && newVal is IntArray) {
                    if (!oldVal.contentEquals(newVal)) {
                        changes[field.name] = oldVal to newVal
                    }
                } else {
                    changes[field.name] = oldVal to newVal
                }
            }
        }
        return changes
    }

    private var previewJob: Job? = null
    private var persistenceJob: Job? = null
    private var subscriptionJob: Job? = null
    private var photoObservationJob: Job? = null
    private var lastHandledBitmap: Bitmap? = null

    private fun setCharacteristics(characteristics: CharacteristicsUI) {
        val current = _characteristicsInternal.value
        val isExternalFlashActive = current.externalFlash && current.isCaptureRequested
        val finalCharacteristics = if (isExternalFlashActive) {
            characteristics.copy(isCaptureRequested = true)
        } else {
            characteristics
        }
        _characteristicsInternal.value = finalCharacteristics
        val domainModel = mapper.map(finalCharacteristics)

        previewJob?.cancel()
        persistenceJob?.cancel()
        captureJob?.cancel()

        if (isExternalFlashActive) {
            withUseCaseScope(
                onError = { Log.e(TAG, "Sync characteristics update error: ${it.message}") },
                onComplete = { Log.d(TAG, "Sync characteristics update completed") },
                block = {
                    setInputCharacteristicsUseCase(SetInputCharacteristicsUseCase.Params(domainModel))
                }
            )
        } else {
            captureJob = withUseCaseScope(
                onError = { Log.e(TAG, "Characteristics update error: ${it.message}") },
                onComplete = { Log.d(TAG, "Characteristics update sequence completed") },
                block = { setInputCharacteristicsUseCase(SetInputCharacteristicsUseCase.Params(domainModel)) }
            )
        }
    }
    private var activeSurfaceTexture: SurfaceTexture? = null
    private var activeBackCamera: Boolean? = null
    private fun openCamera(backCamera: Boolean?, surfaceTexture: SurfaceTexture) {
        // Игнорируем дублирующий вызов с теми же параметрами, если запуск уже идет
        if (subscriptionJob?.isActive == true &&
            activeSurfaceTexture === surfaceTexture &&
            activeBackCamera == backCamera
        ) {
            Log.d(TAG, "Duplicate openCamera event ignored")
            return
        }

        activeSurfaceTexture = surfaceTexture
        activeBackCamera = backCamera


        val startTime = System.currentTimeMillis()
        Log.d("TIMING_CAMERA_STARTUP", "[T=0ms | $startTime] 01. CameraVM: openCamera event received")
        subscriptionJob?.cancel()
        photoObservationJob?.cancel()
        lastHandledBitmap = null

        // Observe captured photos via SubscribeCapturedPhotoUseCase and invoke SaveCapturedImageUseCase using withUseCaseScope
       /* photoObservationJob = useCaseCoroutineScope.launch {
            try {
                subscribeCapturedPhotoUseCase().collect { photoData ->
                    withUseCaseScope(
                        onError = { Log.e(TAG, "Error saving captured photo: ${it.message}") },
                        onComplete = { Log.d(TAG, "Captured photo saved successfully") },
                        block = {
                            saveCapturedImageUseCase(photoData)
                        }
                    )
                }
            } catch (_: CancellationException) {
                // Normal cancellation
            } catch (e: Exception) {
                Log.e(TAG, "Error observing captured photo: ${e.message}")
            }
        }*/

        subscriptionJob = useCaseCoroutineScope.launch {
            try {
                withUseCaseScope(
                    onError = {
                        Log.e(TAG, "Open camera error: ${it.message}", it)
                        setState { copy(state = CameraState.Error(it)) }
                    },
                    onComplete = {
                        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 02. CameraVM: openCamera sequence completed in useCaseScope")
                    },
                    block = {
                        openCameraUseCase(OpenCameraUseCase.Params(backCamera, surfaceTexture))
                    }
                )

                setInputCharacteristicsUseCase.subscribeCameraSettings()
                    .collect { domainCharacteristics ->
                        val newBitmap = domainCharacteristics.capturedBitmap
                        Log.d("TIMING_CAPTURE", "LOG_PATH: 2. CameraViewModel received characteristics flow -> capturedBitmap=${newBitmap != null}")

                        _characteristicsInternal.update { currentUi ->
                            val merged = mapper.merge(currentUi, domainCharacteristics)
                            if (currentUi == merged) currentUi else merged
                        }

                        if (newBitmap != null && newBitmap != lastHandledBitmap) {
                            lastHandledBitmap = newBitmap
                        } else if (newBitmap == null) {
                            lastHandledBitmap = null
                        }
                    }
            } catch (_: CancellationException) {
                Log.e(TAG, "Error: CancellationException")
            } catch (e: Exception) {
                Log.e(TAG, "Open camera error: ${e.message}", e)
                setState { copy(state = CameraState.Error(e)) }
            }
        }

        setState {
            copy(
                state = CameraState.Success(
                    characteristicsFlow = _characteristicsInternal.asStateFlow()
                )
            )
        }
    }

    private fun closeCamera() {
        activeSurfaceTexture = null
        activeBackCamera = null
        subscriptionJob?.cancel() // Обязательно отменяем активное открытие/подписку

        withUseCaseScope(
            onError = { Log.e(TAG, "Close camera error: ${it.message}") },
            onComplete = { Log.d(TAG, "Camera closing sequence completed") },
            block = {
                closeCameraUseCase()
            }
        )
    }

    class Factory(
        private val mapper: MapperUI,
        private val openCameraUseCase: OpenCameraUseCase,
        private val closeCameraUseCase: CloseCameraUseCase,
        private val setInputCharacteristicsUseCase: SetInputCharacteristicsUseCase,
        private val saveCapturedImageUseCase: SaveCapturedImageUseCase,
        private val clearCapturedBitmapUseCase: ClearCapturedBitmapUseCase,
        private val subscribeCapturedPhotoUseCase: SubscribeCapturedPhotoUseCase,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return CameraViewModel(
                mapper,
                openCameraUseCase,
                closeCameraUseCase,
                setInputCharacteristicsUseCase,
                saveCapturedImageUseCase,
                clearCapturedBitmapUseCase,
                subscribeCapturedPhotoUseCase,
            ) as T
        }
    }
}
