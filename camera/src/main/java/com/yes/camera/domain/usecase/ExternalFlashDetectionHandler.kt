package com.yes.camera.domain.usecase

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.repository.FrameStreamDispatcher
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.RawFrame
import com.yes.camera.domain.repository.FrameCaptureProcessor
import kotlinx.coroutines.channels.Channel

class ExternalFlashDetectionHandler(
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository,
    private val cameraMapper: CameraMapper,
    private val externalFlashDetector: ExternalFlashDetector,
    private val frameCaptureProcessor: FrameCaptureProcessor,
    private val frameStreamDispatcher: FrameStreamDispatcher
) {
    private val LOG_TAG = "TIMING_CAPTURE"

    suspend fun handleExternalFlash(effectiveCharacteristics: Characteristics) {
        val extFlashStart = System.currentTimeMillis()
        Log.d(LOG_TAG, "[T=$extFlashStart] External Flash: Registering YUV analyzer for flash detection...")

        externalFlashDetector.reset()
        val initialPower = settingsRepository.getExternalFlashPower() ?: effectiveCharacteristics.externalFlashPower
        externalFlashDetector.threshold = initialPower.toFloat()

        val channel = Channel<RawFrame>(Channel.CONFLATED)
        externalFlashDetector.onPeakFrameCaptured = { bestFrame ->
            channel.trySend(bestFrame)
        }

        frameStreamDispatcher.registerProcessor(externalFlashDetector)

        try {
            for (bestFrame in channel) {
                val currentCharacteristics = cameraRepository.subscribeCameraSettings().value
                val activeCharacteristics = currentCharacteristics ?: effectiveCharacteristics
                
                val freshPower = settingsRepository.getExternalFlashPower() ?: activeCharacteristics.externalFlashPower
                externalFlashDetector.threshold = freshPower.toFloat()

                val peakHandlingStart = System.currentTimeMillis()
                val currentIsSubscribed = activeCharacteristics.isSubscribed
                val photoData = mapRawFrameToPhotoData(bestFrame, activeCharacteristics)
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
                Log.d(LOG_TAG, "External Flash: [PEAK HANDLED] Total peak frame handling took ${System.currentTimeMillis() - peakHandlingStart}ms")
            }
        } catch (e: Exception) {
            Log.d(LOG_TAG, "External flash collection finished: ${e.message}")
        } finally {
            frameStreamDispatcher.unregisterProcessor(externalFlashDetector)
            externalFlashDetector.onPeakFrameCaptured = null
            cameraRepository.removeRenderTargets()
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
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        if (bitmap != null) {
            frameCaptureProcessor.emitPreviewBitmap(bitmap)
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
}
