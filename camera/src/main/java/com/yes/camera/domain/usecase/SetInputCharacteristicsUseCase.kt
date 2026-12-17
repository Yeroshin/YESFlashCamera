package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.util.Log
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.repository.CameraRepository
import com.yes.camera.data.repository.ExternalFlashFrameProcessor
import com.yes.camera.data.repository.ImageStorageRepository
import com.yes.camera.data.repository.LocationRepository
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

@SuppressLint("NewApi")
class SetInputCharacteristicsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository,
    private val cameraMapper: CameraMapper = CameraMapper()
) : UseCase<SetInputCharacteristicsUseCase.Params, Unit>(dispatcher) {

    private val TAG = "SetInputCharacteristicsUC"
    
    // Мгновенная часть: Камера
    override fun runSync(params: Params) {
        cameraRepository.startPreviewCaptureRequest(params.characteristics)
    }

    // Асинхронная часть: Диск и подписка на захват кадров
    override suspend fun run(params: Params) {
        settingsRepository.setCharacteristics(params.characteristics)

        if (params.characteristics.isCaptureRequested) {
            try {
                if (params.characteristics.externalFlash /*&& params.characteristics.isSubscribed*/) {
                    // Режим внешней вспышки: непрерывный анализ поступающих кадров YUV на предмет пика вспышки
                    Log.d(TAG, "External Flash: Starting frame subscription for flash detection...")
                   cameraRepository.setFrameProcessor(
                        true
                    )
                    cameraRepository.subscribeCapturedPhotoFlow().collect { photoData ->
                       /* val luma = calculateLuma(photoData)
                        val threshold = params.characteristics.externalFlashPower.toDouble()

                        Log.d(TAG, "[External Flash] Frame received | Luma: %.2f | BaseLuma: %.2f | Threshold: %.2f".format(luma, baseLuma, threshold))

                        if (baseLuma == 0.0) {
                            baseLuma = luma
                            Log.d(TAG, "[External Flash] Initialized baseline luma = %.2f".format(baseLuma))
                            return@collect
                        }

                        if (bufferedPeakPhotoData == null) {
                            // Ожидаем вспышку: яркость кадра должна превысить базовый уровень на величину externalFlashPower (threshold)
                            if (luma > baseLuma + threshold) {
                                Log.d(TAG, "[External Flash] FLASH PEAK DETECTED! Current Luma (%.2f) > BaseLuma (%.2f) + Threshold (%.2f). Buffering peak frame into temporary buffer.".format(luma, baseLuma, threshold))
                                bufferedPeakPhotoData = photoData
                                peakLuma = luma
                            } else {
                                // Вспышка не обнаружена, обновляем базовый уровень освещенности для отслеживания изменений среды
                                baseLuma = luma
                                Log.d(TAG, "[External Flash] Baseline luma updated to %.2f".format(baseLuma))
                            }
                        } else {
                            // Кадр со вспышкой сохранен во временный буфер: отслеживаем дальнейшую динамику (рост пика или спад)
                            if (luma >= peakLuma) {
                                // Яркость вспышки выросла еще сильнее — обновляем временный буфер более ярким пиковым кадром
                                Log.d(TAG, "[External Flash] Higher flash peak detected! Luma (%.2f) >= Previous Peak (%.2f). Updating temporary buffer with brighter frame.".format(luma, peakLuma))
                                bufferedPeakPhotoData = photoData
                                peakLuma = luma
                            } else if (luma < baseLuma + threshold) {
                                // FLASH DROP DETECTED! Яркость упала до базового уровня — импульс вспышки завершен!
                                Log.d(TAG, "[External Flash] FLASH DROP DETECTED! Luma (%.2f) dropped back below baseLuma + threshold. Confirming flash capture!".format(luma))
                                val peakPhoto = bufferedPeakPhotoData!!
                                bufferedPeakPhotoData = null
                                baseLuma = luma
                                peakLuma = 0.0

                                // Извлекаем сохраненный из буфера пиковый кадр, генерируем превью и сохраняем на диск
                                val processedPhoto = processPhotoData(peakPhoto)
                                emitPreviewBitmap(processedPhoto)
                                saveCapturedPhotoDirectly(
                                    photoData = processedPhoto,
                                    externalFlash = true,
                                    isSubscribed = params.characteristics.isSubscribed
                                )
                                Log.d(TAG, "[External Flash] SUCCESS: Peak flash frame saved from temporary buffer to disk!")
                            } else {
                                Log.d(TAG, "[External Flash] Flash decaying... Luma: %.2f | PeakLuma: %.2f | Waiting for drop below threshold.".format(luma, peakLuma))
                            }
                        }*/
                        val photoData = cameraRepository.subscribeCapturedPhotoFlow().first()
                        val processedPhoto = processPhotoData(photoData)
                        emitPreviewBitmap(processedPhoto)
                        if (params.characteristics.isSubscribed){
                            saveCapturedPhotoDirectly(
                                photoData = processedPhoto,
                                externalFlash = false,
                                isSubscribed = params.characteristics.isSubscribed
                            )
                        }

                    }
                } else {
                    // Single capture mode: capture one frame, then remove render targets
                    cameraRepository.setFrameProcessor(false)
                    val photoData = cameraRepository.subscribeCapturedPhotoFlow().first()
                    val processedPhoto = processPhotoData(photoData)
                    emitPreviewBitmap(processedPhoto)
                    saveCapturedPhotoDirectly(
                        photoData = processedPhoto,
                        externalFlash = false,
                        isSubscribed = params.characteristics.isSubscribed
                    )
                    cameraRepository.removeRenderTargets()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in capture flow subscription: ${e.message}", e)
            }
        } else {
            cameraRepository.removeRenderTargets()
        }
    }

    private fun calculateLuma(photoData: CapturedPhotoData): Double {
        val yuv = photoData.yuvBytes
        if (yuv != null && yuv.isNotEmpty()) {
            val ySize = if (photoData.rawWidth > 0 && photoData.rawHeight > 0) {
                (photoData.rawWidth * photoData.rawHeight).coerceAtMost(yuv.size)
            } else {
                (yuv.size * 2 / 3).coerceAtLeast(1)
            }
            val step = (ySize / 1000).coerceAtLeast(1)
            var sum = 0L
            var count = 0
            var i = 0
            while (i < ySize) {
                sum += (yuv[i].toInt() and 0xFF)
                count++
                i += step
            }
            return if (count > 0) sum.toDouble() / count else 128.0
        }

        val jpeg = photoData.jpegBytes
        if (jpeg != null && jpeg.isNotEmpty()) {
            val step = (jpeg.size / 1000).coerceAtLeast(1)
            var sum = 0L
            var count = 0
            var i = 0
            while (i < jpeg.size) {
                sum += (jpeg[i].toInt() and 0xFF)
                count++
                i += step
            }
            return if (count > 0) sum.toDouble() / count else 128.0
        }
        return 128.0
    }

    private fun emitPreviewBitmap(photoData: CapturedPhotoData) {
        val bytes = photoData.jpegBytes ?: return
        val bitmap = cameraRepository.processCapturedBitmap(bytes)
        if (bitmap != null) {
            cameraRepository.setCapturedBitmap(bitmap)
        }
    }

    private fun processPhotoData(photoData: CapturedPhotoData): CapturedPhotoData {
        val location = if (photoData.saveLocation) locationRepository.getCurrentLocation() else null
        val jpegBytes = photoData.jpegBytes ?: if (photoData.yuvBytes != null && photoData.rawWidth > 0 && photoData.rawHeight > 0) {
            cameraMapper.convertYuvBytesToJpeg(photoData.yuvBytes, photoData.rawWidth, photoData.rawHeight)
        } else null
        return photoData.copy(
            jpegBytes = jpegBytes,
            location = location
        )
    }

    private suspend fun saveCapturedPhotoDirectly(
        photoData: CapturedPhotoData,
        externalFlash: Boolean,
        isSubscribed: Boolean
    ) {
        try {
            if (externalFlash && !isSubscribed) {
                Log.d(TAG, "Skipping save: external flash requires active subscription.")
                return
            }
            imageStorageRepository.saveCapturedPhoto(photoData)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving captured photo: ${e.message}", e)
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
