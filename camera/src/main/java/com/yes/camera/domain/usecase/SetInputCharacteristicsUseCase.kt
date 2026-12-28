package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.mapper.CameraSettingsMapper
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.domain.repository.YuvFrameAnalyzer
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

@SuppressLint("NewApi")
class SetInputCharacteristicsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository,
    private val externalFlashDetectionHandler: ExternalFlashDetectionHandler,
    private val cameraMapper: CameraMapper = CameraMapper(),
    private val cameraSettingsMapper: CameraSettingsMapper = CameraSettingsMapper()
) : UseCase<SetInputCharacteristicsUseCase.Params, Unit>(dispatcher) {

    private val LOG_TAG = "TIMING_CAPTURE"

    override suspend fun run(params: Params) {
        if (params.characteristics.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsed = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
            Log.d(
                LOG_TAG,
                "[+$elapsed ms] 02. SetInputCharacteristicsUC: starting preview capture request"
            )
        }
        cameraRepository.startPreviewCaptureRequest(params.characteristics)

        val ucStartTime = System.currentTimeMillis()
        if (params.characteristics.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsedFromClick = if (clickTime > 0) ucStartTime - clickTime else 0
            Log.d(
                LOG_TAG,
                "[+$elapsedFromClick ms] 03. SetInputCharacteristicsUC.run: starting capture flow"
            )

            val effectiveCharacteristics = params.characteristics

            try {
                if (effectiveCharacteristics.externalFlash) {
                    externalFlashDetectionHandler.handleExternalFlash(effectiveCharacteristics)
                } else {
                    val subStartFromClick =
                        if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
                    Log.d(
                        LOG_TAG,
                        "[+$subStartFromClick ms] 05. SetInputCharacteristicsUC: registering YUV analyzer for capture..."
                    )
                    val channel = Channel<CapturedPhotoData>(Channel.CONFLATED)
                    val isCaptured = AtomicBoolean(false)
                    val captureAnalyzer = YuvFrameAnalyzer { image ->
                        if (isCaptured.getAndSet(true)) return@YuvFrameAnalyzer
                        val frameClickTime = CaptureTimingTracker.captureClickTime
                        val elapsed = if (frameClickTime > 0) System.currentTimeMillis() - frameClickTime else 0
                        Log.d(
                            LOG_TAG,
                            "[+$elapsed ms] 06a. CameraRepo: YUV frame available from sensor (ImageReader) via SetInputCharacteristicsUC analyzer"
                        )
                        val width = image.width
                        val height = image.height
                        val yuvBytes = cameraMapper.extractYuvBytes(image)
                        val savePath = effectiveCharacteristics.filePath.ifEmpty { "/DCIM/Camera" }
                        val imageFormat = effectiveCharacteristics.imgFormat
                        val saveLocation = effectiveCharacteristics.saveLocation
                        val jpegOrientation = cameraRepository.getCameraSensorOrientation(effectiveCharacteristics.backCamera ?: true)
                        val exifOrientation = 1

                        val photoData = CapturedPhotoData(
                            jpegBytes = null,
                            yuvBytes = yuvBytes,
                            rawBytes = null,
                            rawWidth = width,
                            rawHeight = height,
                            captureResult = null,
                            cameraCharacteristics = null,
                            savePath = savePath,
                            imageFormat = imageFormat,
                            saveLocation = saveLocation,
                            location = null,
                            jpegOrientation = jpegOrientation,
                            exifOrientation = exifOrientation,
                            isSubscribed = effectiveCharacteristics.isSubscribed
                        )
                        channel.trySend(photoData)
                    }

                    cameraRepository.addYuvAnalyzer(captureAnalyzer)
                    try {
                        for (photoData in channel) {
                            val subWaitEnd = System.currentTimeMillis()
                            val recvFromClick = if (clickTime > 0) subWaitEnd - clickTime else 0
                            Log.d(
                                LOG_TAG,
                                "[+$recvFromClick ms] 07. SetInputCharacteristicsUC: photoData received from YUV analyzer!"
                            )

                            val processStart = System.currentTimeMillis()
                            val processedPhoto = processPhotoData(photoData, effectiveCharacteristics)
                            val processEnd = System.currentTimeMillis()
                            val processFromClick = if (clickTime > 0) processEnd - clickTime else 0
                            Log.d(
                                LOG_TAG,
                                "[+$processFromClick ms (YUV->JPEG/location took ${processEnd - processStart}ms)] 08. SetInputCharacteristicsUC: processPhotoData completed"
                            )

                            coroutineScope {
                                val previewJob = launch {
                                    val previewStart = System.currentTimeMillis()
                                    emitPreviewBitmap(processedPhoto, null)
                                    val previewEndFromClick =
                                        if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
                                    Log.d(
                                        LOG_TAG,
                                        "[+$previewEndFromClick ms (emitPreview took ${System.currentTimeMillis() - previewStart}ms)] 15. SetInputCharacteristicsUC: emitPreviewBitmap completed!"
                                    )
                                }

                                val saveJob = async {
                                    val saveStart = System.currentTimeMillis()
                                    val savedUri = saveCapturedPhotoDirectly(
                                        photoData = processedPhoto,
                                        externalFlash = false,
                                        isSubscribed = params.characteristics.isSubscribed
                                    )
                                    val saveEnd = System.currentTimeMillis()
                                    val saveFromClick = if (clickTime > 0) saveEnd - clickTime else 0
                                    Log.d(
                                        LOG_TAG,
                                        "[+$saveFromClick ms (saveCapturedPhoto took ${saveEnd - saveStart}ms)] 14. SetInputCharacteristicsUC: saveCapturedPhotoDirectly completed!"
                                    )
                                    savedUri
                                }

                                previewJob.join()
                                val savedUri = saveJob.await()
                                if (savedUri != null) {
                                    val currentBitmap = cameraRepository.subscribeCameraSettings().value?.capturedBitmap
                                    if (currentBitmap != null) {
                                        cameraRepository.setCapturedBitmap(currentBitmap, savedUri.toString())
                                    }
                                }
                            }
                            break
                        }
                    } finally {
                        cameraRepository.removeYuvAnalyzer(captureAnalyzer)
                        cameraRepository.removeRenderTargets()
                    }
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Error in capture flow subscription: ${e.message}", e)
            }
        } else {
            settingsRepository.setSettings(
                cameraSettingsMapper.mapToData(
                    params.characteristics.copy(
                        isCaptureRequested = false
                    )
                )
            )
        }
    }

    private fun emitPreviewBitmap(photoData: CapturedPhotoData, photoUri: Uri?) {
        val bytes = photoData.jpegBytes ?: return
        val bitmap = try {
            val options = BitmapFactory.Options().apply {
                inSampleSize = 4
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Error decoding preview bitmap: ${e.message}", e)
            null
        }
        if (bitmap != null) {
            cameraRepository.setCapturedBitmap(bitmap, photoUri?.toString())
        }
    }

    private fun processPhotoData(
        photoData: CapturedPhotoData,
        characteristics: Characteristics
    ): CapturedPhotoData {
        val location = if (photoData.saveLocation) locationRepository.getCurrentLocation() else null

        val yuvBytes = photoData.yuvBytes
        val rawWidth = photoData.rawWidth
        val rawHeight = photoData.rawHeight

        val jpegBytes = if (yuvBytes != null && rawWidth > 0 && rawHeight > 0) {
            cameraMapper.convertYuvBytesToJpeg(yuvBytes, rawWidth, rawHeight)
        } else {
            photoData.jpegBytes
        }

        val jpegOrientation = characteristics.sensorOrientation
        val exifOrientation = when (jpegOrientation) {
            90 -> androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90
            180 -> androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180
            270 -> androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270
            else -> androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
        }

        return photoData.copy(
            jpegBytes = jpegBytes,
            yuvBytes = yuvBytes,
            rawWidth = rawWidth,
            rawHeight = rawHeight,
            location = location,
            jpegOrientation = jpegOrientation,
            exifOrientation = exifOrientation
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
