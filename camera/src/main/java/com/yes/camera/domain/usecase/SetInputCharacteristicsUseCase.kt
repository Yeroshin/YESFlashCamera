package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.net.Uri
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
    private val externalFlashFrameProcessor: ExternalFlashFrameProcessor<CapturedPhotoData?>,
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
                if (params.characteristics.externalFlash ) {
                    val extFlashStart = System.currentTimeMillis()
                    Log.d(LOG_TAG, "[T=$extFlashStart] External Flash: Starting frame subscription...")
                    cameraRepository.setFrameProcessor(externalFlashFrameProcessor)
                    cameraRepository.subscribeCapturedPhotoFlow().collect { photoData ->
                        val collectTime = System.currentTimeMillis()
                        Log.d(LOG_TAG, "[T=$collectTime] External Flash: [COLLECT] Received peak photoData from flow (elapsed ${collectTime - extFlashStart}ms)")

                        val processStart = System.currentTimeMillis()
                        val processedPhoto = processPhotoData(photoData)
                        val processEnd = System.currentTimeMillis()
                        Log.d(LOG_TAG, "[T=$processEnd] External Flash: [PROCESS] processPhotoData took ${processEnd - processStart}ms")

                        var savedUri: Uri? = null
                        if (params.characteristics.isSubscribed){
                            val saveStart = System.currentTimeMillis()
                            savedUri = saveCapturedPhotoDirectly(
                                photoData = processedPhoto,
                                externalFlash = false,
                                isSubscribed = params.characteristics.isSubscribed
                            )
                            val saveEnd = System.currentTimeMillis()
                            Log.d(LOG_TAG, "[T=$saveEnd] External Flash: [SAVE] saveCapturedPhotoDirectly took ${saveEnd - saveStart}ms")
                        } else {
                            Log.d(LOG_TAG, "[T=${System.currentTimeMillis()}] External Flash: [SAVE] Skipped saving because isSubscribed is false")
                        }

                        val previewStart = System.currentTimeMillis()
                        emitPreviewBitmap(processedPhoto, savedUri)
                        val previewEnd = System.currentTimeMillis()
                        Log.d(LOG_TAG, "[T=$previewEnd] External Flash: [PREVIEW] emitPreviewBitmap took ${previewEnd - previewStart}ms")
                    }
                } else {
                    Log.d(LOG_TAG, "[+${System.currentTimeMillis() - ucStartTime}ms] 05. SetInputCharacteristicsUC: disabling frame processor & subscribing to photo flow...")
                    cameraRepository.setFrameProcessor(null)
                    val subWaitStart = System.currentTimeMillis()
                    val photoData = cameraRepository.subscribeCapturedPhotoFlow().first()
                    val subWaitEnd = System.currentTimeMillis()
                    Log.d(LOG_TAG, "[+${subWaitEnd - ucStartTime}ms (wait for frame took ${subWaitEnd - subWaitStart}ms)] 07. SetInputCharacteristicsUC: photoData received from flow!")

                    // Immediately remove capture surfaces from repeating request so hardware reverts to preview-only
                   // cameraRepository.removeRenderTargets()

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

                   // cameraRepository.removeRenderTargets()
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Error in capture flow subscription: ${e.message}", e)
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
