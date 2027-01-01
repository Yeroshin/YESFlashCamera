package com.yes.camera.domain.usecase

import android.graphics.SurfaceTexture
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.yes.camera.data.mapper.CameraSettingsMapper
import com.yes.camera.data.repository.FrameStreamDispatcher
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.FrameCaptureProcessor
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.domain.repository.LumaProcessor
import com.yes.camera.data.repository.SettingsRepository
import com.yes.shared.domain.Dimensions
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

class OpenCameraUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val closeCameraUseCase: CloseCameraUseCase,
    private val locationRepository: LocationRepository,
    private val histogramProcessor: LumaProcessor,
    private val frameCaptureProcessor: FrameCaptureProcessor,
    private val frameStreamDispatcher: FrameStreamDispatcher,
    private val cameraSettingsMapper: CameraSettingsMapper = CameraSettingsMapper()
) : UseCase<OpenCameraUseCase.Params, Unit>(dispatcher) {

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override suspend fun run(params: Params) {
        val startTime = System.currentTimeMillis()
        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 04. OpenCameraUC: run started")

        // 0. Запускаем асинхронное отслеживание геопозиции в фоне при открытии камеры
        try {
            locationRepository.startTracking()
        } catch (e: Exception) {
            Log.e("TIMING_CAMERA_STARTUP", "Error starting location tracking: ${e.message}")
        }

        // 1. Закрываем текущую камеру и сессию перед открытием новой
        closeCameraUseCase()
        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 05. OpenCameraUC: closeCameraUseCase finished")

        frameStreamDispatcher.registerProcessor(histogramProcessor)
        frameStreamDispatcher.registerProcessor(frameCaptureProcessor)

        // 2. Считываем сохраненное значение выбранной камеры из settingsrepository
        val savedBack = settingsRepository.getBackCamera()

        // 3. Определяем целевую камеру: при смене камеры (params.backCamera != null) или по сохраненному значению
        val targetBack = params.backCamera ?: savedBack ?: true

        // 4. Получаем ориентацию сенсора и обновляем проекцию
        val targetOrientation = cameraRepository.getCameraSensorOrientation(targetBack)
        cameraRepository.updateCharacteristicsForSwitch(targetBack, targetOrientation)

        // 5. Записываем текущую камеру в settingsrepository
        settingsRepository.setBackCamera(targetBack)
        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 06. OpenCameraUC: target camera & orientation determined ($targetBack)")

        // 6. Открываем выбранную камеру через camerarepository
        val cameraCharacteristics = cameraRepository.openCamera(targetBack)
        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 07. OpenCameraUC: cameraRepository.openCamera requested")

        // 7. Считываем актуальные настройки и характеристики из camerarepository
        val hardwareInfo = cameraCharacteristics.filterNotNull().first { it.resolutionItems.isNotEmpty() }
        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 08. OpenCameraUC: hardwareInfo received (resolutions count=${hardwareInfo.resolutionItems.size}, supportsRaw=${hardwareInfo.supportsRaw})")

        // 8. Всегда записываем актуальные характеристики открытой камеры в settingsrepository
        settingsRepository.setResolutions(hardwareInfo.resolutionItems)
        settingsRepository.setSupportsRaw(hardwareInfo.supportsRaw)

        // 9. Определяем рабочее разрешение для открытой камеры
        val currentResolutionValue = settingsRepository.getResolutionValue()
        val selectedResolution = if (currentResolutionValue != null &&
            hardwareInfo.resolutionItems.contains(currentResolutionValue)) {
            currentResolutionValue
        } else {
            val bestSize = hardwareInfo.resolutionItems.maxByOrNull { it.width * it.height } ?: Dimensions(640, 480)
            settingsRepository.setResolutionValue(bestSize)
            bestSize
        }
        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 09. OpenCameraUC: resolution selected (${selectedResolution.width}x${selectedResolution.height})")

        // 10. Запускаем сессию в camerarepository
        val settingsCharacteristics = cameraSettingsMapper.mapToDomain(settingsRepository.getSettings())
        val currentSubscribed = cameraRepository.subscribeCameraSettings().value?.isSubscribed ?: false
        cameraRepository.startSession(
            params.glSurfaceTexture,
            settingsCharacteristics.copy(
                backCamera = targetBack,
                resolution = selectedResolution,
                supportsRaw = hardwareInfo.supportsRaw,
                isSubscribed = currentSubscribed
            )
        )
        Log.d("TIMING_CAMERA_STARTUP", "[+${System.currentTimeMillis() - startTime}ms] 10. OpenCameraUC: startSession called")
    }

    data class Params(
        val backCamera: Boolean? = null,
        val glSurfaceTexture: SurfaceTexture
    )
}
