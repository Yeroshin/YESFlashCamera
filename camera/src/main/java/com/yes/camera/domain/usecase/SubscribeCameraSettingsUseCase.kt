package com.yes.camera.domain.usecase

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.yes.camera.data.repository.CameraRepository
import com.yes.camera.data.repository.HistogramFrameProcessor
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.Characteristics
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.sample
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SubscribeCameraSettingsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val histogramFrameProcessor: HistogramFrameProcessor = HistogramFrameProcessor()
) : UseCase<Unit, Flow<Characteristics>>(dispatcher) {

    private val TAG = "SubscribeSettingsUC"

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override suspend fun run(): Flow<Characteristics> {
        // 1. Поток настроек.
        val settingsFlow = settingsRepository.subscribeSettings()
            .onStart { emit(settingsRepository.getCharacteristics()) }
            .distinctUntilChanged()

        // 2. Поток гистограммы.
        val histogramFlow = settingsFlow
            .flatMapLatest { settings ->
                if (settings.histogramEnabled) {
                    flow {
                        cameraRepository.addYuvAnalyzer(histogramFrameProcessor)
                        try {
                            histogramFrameProcessor.histogramFlow
                                .sample(100.milliseconds)
                                .collect { emit(it) }
                        } finally {
                            cameraRepository.removeYuvAnalyzer(histogramFrameProcessor)
                        }
                    }
                } else {
                    flowOf(emptyMap())
                }
            }
            .onStart { emit(emptyMap()) }
            .distinctUntilChanged()

        // 3. Поток характеристик из камеры. 
        // Начинаем с текущего значения (даже если оно null), чтобы не блокировать combine.
        val cameraCharacteristicsFlow = cameraRepository.subscribeCameraSettings()
            .onStart { emit(cameraRepository.subscribeCameraSettings().value) }
            .distinctUntilChanged()

        // 4. Объединение данных.
        return combine(
            cameraCharacteristicsFlow,
            histogramFlow,
            settingsFlow
        ) { cameraData, histogram, settings ->
            // Если данных от камеры еще нет, берем данные из настроек как базу
            val base = cameraData ?: settings
            base.copy(
                isoValue = settings.isoValue,
                shutterValue = settings.shutterValue,
                wbValue = settings.wbValue,
                wbMode = settings.wbMode ?: base.wbMode,
                focusValue = settings.focusValue,
                focusMode = settings.focusMode ?: base.focusMode,
                fullscreen = settings.fullscreen,
                resolution = settings.resolution,
                imgFormat = settings.imgFormat,
                supportsRaw = cameraData?.supportsRaw ?: settings.supportsRaw,
                gridEnabled = settings.gridEnabled,
                saveLocation = settings.saveLocation,
                externalFlash = settings.externalFlash,
                externalFlashPower = settings.externalFlashPower,
                histogramEnabled = settings.histogramEnabled,
                isSubscribed = base.isSubscribed,
                histogramData = histogram.toMutableMap()
            )
        }.catch { e ->
            Log.e(TAG, "Subscription error: ${e.message}")
            throw e
        }
    }
}
