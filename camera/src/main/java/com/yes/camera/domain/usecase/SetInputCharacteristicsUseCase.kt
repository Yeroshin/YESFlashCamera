package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Log
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.repository.CameraRepository
import com.yes.camera.data.repository.ImageStorageRepository
import com.yes.camera.data.repository.LocationRepository
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.RawFrame
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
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

    private val LOG_TAG = "TIMING_CAPTURE"

    // Мгновенная часть: Камера
    override fun runSync(params: Params) {
        if (params.characteristics.isCaptureRequested) {
            Log.d(LOG_TAG, "[T=${System.currentTimeMillis()}ms] 02. SetInputCharacteristicsUC.runSync: starting preview capture request")
        }
        cameraRepository.startPreviewCaptureRequest(params.characteristics)
    }

    // Асинхронная часть: Диск и подписка на захват кадров
    override suspend fun run(params: Params) {
        val ucStartTime = System.currentTimeMillis()
        if (params.characteristics.isCaptureRequested) {
            Log.d(LOG_TAG, "[T=$ucStartTime] 03. SetInputCharacteristicsUC.run: starting settings update")
        }
        settingsRepository.setCharacteristics(params.characteristics)
        if (params.characteristics.isCaptureRequested) {
            Log.d(LOG_TAG, "[+${System.currentTimeMillis() - ucStartTime}ms] 04. SetInputCharacteristicsUC.run: settings update finished")
        }

        if (params.characteristics.isCaptureRequested) {
            try {
                if (params.characteristics.externalFlash) {
                    val extFlashStart = System.currentTimeMillis()
                    Log.d(LOG_TAG, "[T=$extFlashStart] External Flash: Subscribing to YUV stream for flash detection...")

                    var baseLuma = 0f
                    var peakLuma = 0f
                    var peakRawFrame: RawFrame? = null
                    var flashTriggered = false

                    val threshold = params.characteristics.externalFlashPower.toFloat()

                    try {
                        cameraRepository.subscribeYuvStream().collect { rawFrame ->
                            val currentCharacteristics = cameraRepository.subscribeCameraSettings().value
                            if (currentCharacteristics?.isCaptureRequested == false) {
                                throw CancellationException("External flash capture stopped by user")
                            }

                            val currentLuma = calculateFastLuma(rawFrame)
                            if (baseLuma == 0f) {
                                baseLuma = currentLuma
                                return@collect
                            }

                            if (!flashTriggered) {
                                if (currentLuma > baseLuma + threshold) {
                                    Log.d(LOG_TAG, "External Flash: FLASH TRIGGER DETECTED! luma=$currentLuma, base=$baseLuma, threshold=$threshold")
                                    flashTriggered = true
                                    peakLuma = currentLuma
                                    peakRawFrame = rawFrame
                                } else {
                                    baseLuma = currentLuma
                                }
                            } else {
                                if (currentLuma >= peakLuma) {
                                    Log.d(LOG_TAG, "External Flash: NEW PEAK luma=$currentLuma >= prevPeak=$peakLuma")
                                    peakLuma = currentLuma
                                    peakRawFrame = rawFrame
                                } else if (currentLuma < baseLuma + threshold) {
                                    Log.d(LOG_TAG, "External Flash: PULSE ENDED. Processing peak frame...")
                                    val bestFrame = peakRawFrame ?: rawFrame
                                    val currentIsSubscribed = cameraRepository.subscribeCameraSettings().value?.isSubscribed
                                        ?: params.characteristics.isSubscribed
                                    val photoData = mapRawFrameToPhotoData(bestFrame, params.characteristics.copy(isSubscribed = currentIsSubscribed))
                                    val processedPhoto = processPhotoData(photoData)

                                    var savedUri: Uri? = null
                                    if (currentIsSubscribed) {
                                        val saveStart = System.currentTimeMillis()
                                        savedUri = saveCapturedPhotoDirectly(
                                            photoData = processedPhoto,
                                            externalFlash = false,
                                            isSubscribed = currentIsSubscribed
                                        )
                                        val saveEnd = System.currentTimeMillis()
                                        Log.d(LOG_TAG, "External Flash: [SAVE] saveCapturedPhotoDirectly took ${saveEnd - saveStart}ms")
                                    } else {
                                        Log.d(LOG_TAG, "External Flash: [SAVE] Skipped saving because isSubscribed is false")
                                    }

                                    emitPreviewBitmap(processedPhoto, savedUri)

                                    // Reset flash state to prepare for the NEXT flash pulse in continuous mode
                                    flashTriggered = false
                                    peakLuma = 0f
                                    peakRawFrame = null
                                    baseLuma = currentLuma
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        Log.d(LOG_TAG, "External flash collection finished cleanly.")
                    }
                } else {
                    Log.d(LOG_TAG, "[+${System.currentTimeMillis() - ucStartTime}ms] 05. SetInputCharacteristicsUC: subscribing to photo flow...")
                    val subWaitStart = System.currentTimeMillis()
                    val photoData = cameraRepository.subscribeCapturedPhotoFlow().first()
                    val subWaitEnd = System.currentTimeMillis()
                    Log.d(LOG_TAG, "[+${subWaitEnd - ucStartTime}ms (wait for frame took ${subWaitEnd - subWaitStart}ms)] 07. SetInputCharacteristicsUC: photoData received from flow!")

                    val processStart = System.currentTimeMillis()
                    val processedPhoto = processPhotoData(photoData)
                    val processEnd = System.currentTimeMillis()
                    Log.d(LOG_TAG, "[+${processEnd - ucStartTime}ms (YUV->JPEG/location took ${processEnd - processStart}ms)] 08. SetInputCharacteristicsUC: processPhotoData completed")

                    val saveStart = System.currentTimeMillis()
                    val savedUri = saveCapturedPhotoDirectly(
                        photoData = processedPhoto,
                        externalFlash = false,
                        isSubscribed = params.characteristics.isSubscribed
                    )
                    val saveEnd = System.currentTimeMillis()
                    Log.d(LOG_TAG, "[+${saveEnd - ucStartTime}ms (saveCapturedPhoto took ${saveEnd - saveStart}ms)] 14. SetInputCharacteristicsUC: saveCapturedPhotoDirectly completed!")

                    val previewStart = System.currentTimeMillis()
                    emitPreviewBitmap(processedPhoto, savedUri)
                    Log.d(LOG_TAG, "[+${System.currentTimeMillis() - ucStartTime}ms (emitPreview took ${System.currentTimeMillis() - previewStart}ms)] 15. SetInputCharacteristicsUC: emitPreviewBitmap completed!")
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Error in capture flow subscription: ${e.message}", e)
            }
        } else {
            cameraRepository.removeRenderTargets()
        }
    }

    private fun calculateFastLuma(rawFrame: RawFrame, step: Int = 16): Float {
        val yPlane = rawFrame.planes[0]
        val bytes = yPlane.bytes
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val width = rawFrame.width
        val height = rawFrame.height
        val limit = bytes.size

        var sum = 0L
        var count = 0

        for (y in 0 until height step step) {
            val rowOffset = y * rowStride
            for (x in 0 until width step step) {
                val index = rowOffset + x * pixelStride
                if (index < limit) {
                    sum += (bytes[index].toInt() and 0xFF)
                    count++
                }
            }
        }

        return if (count > 0) {
            sum.toFloat() / count
        } else {
            0f
        }
    }

    private fun mapRawFrameToPhotoData(
        rawFrame: RawFrame,
        characteristics: Characteristics
    ): CapturedPhotoData {
        val yuvBytes = cameraMapper.extractYuvBytes(rawFrame)
        val jpegBytes = if (characteristics.isSubscribed) {
            cameraMapper.rawFrameToJpegBytes(rawFrame, quality = 95)
        } else {
            cameraMapper.rawFrameToFastPreviewJpeg(rawFrame)
        }
        val savePath = characteristics.filePath.ifEmpty { "/DCIM/Camera" }
        val imageFormat = characteristics.imgFormat
        val saveLocation = characteristics.saveLocation
        val jpegOrientation = cameraRepository.getCameraSensorOrientation(characteristics.backCamera ?: true)

        return CapturedPhotoData(
            jpegBytes = jpegBytes,
            yuvBytes = yuvBytes,
            rawBytes = null,
            rawWidth = rawFrame.width,
            rawHeight = rawFrame.height,
            captureResult = null,
            cameraCharacteristics = null,
            savePath = savePath,
            imageFormat = imageFormat,
            saveLocation = saveLocation,
            location = null,
            jpegOrientation = jpegOrientation,
            exifOrientation = 1,
            isSubscribed = characteristics.isSubscribed
        )
    }

    private fun emitPreviewBitmap(photoData: CapturedPhotoData, photoUri: Uri?) {
        val bytes = photoData.jpegBytes ?: return
        val bitmap = cameraRepository.processCapturedBitmap(bytes)
        if (bitmap != null) {
            cameraRepository.setCapturedBitmap(bitmap, photoUri?.toString())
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
    ): Uri? {
        try {
            if (externalFlash && !isSubscribed) {
                Log.d(LOG_TAG, "Skipping save: external flash requires active subscription.")
                return null
            }
            return imageStorageRepository.saveCapturedPhoto(photoData)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Error saving captured photo: ${e.message}", e)
            return null
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
