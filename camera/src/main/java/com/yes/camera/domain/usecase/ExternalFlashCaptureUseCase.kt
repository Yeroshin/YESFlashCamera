package com.yes.camera.domain.usecase

import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.util.Log
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.model.CaptureEvent
import com.yes.camera.domain.model.Characteristics
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class ExternalFlashCaptureUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository
) : UseCase<ExternalFlashCaptureUseCase.Params, Unit>(dispatcher) {

    private val TAG = "ExternalFlashCaptureUC"

    private var baseLuma = 0.0
    private var bufferedPeakNv21: ByteArray? = null
    private var peakWidth = 0
    private var peakHeight = 0

    override fun runSync(params: Params) {
        if (params.characteristics.externalFlash && params.characteristics.isCaptureRequested) {
            baseLuma = 0.0
            bufferedPeakNv21 = null
            peakWidth = 0
            peakHeight = 0

          /*  CoroutineScope(dispatcher).launch {
                cameraRepository.executeStillCapture(params.characteristics).collect { event ->
                    when (event) {
                        is CaptureEvent.FrameData -> {
                            processExternalFlashFrame(event.luma, event.nv21Bytes, event.width, event.height, params.characteristics)
                        }
                        is CaptureEvent.Completed -> {
                            Log.d(TAG, "External flash capture frame completed")
                        }
                        is CaptureEvent.Failed -> {
                            Log.e(TAG, "External flash capture failed")
                        }
                    }
                }
            }*/
        } else {
            bufferedPeakNv21 = null
            baseLuma = 0.0
            peakWidth = 0
            peakHeight = 0
            cameraRepository.removeRenderTargets()
        }
    }

    override suspend fun run(params: Params) {
        // Background tasks if any
    }

    private fun processExternalFlashFrame(
        luma: Double,
        nv21Bytes: ByteArray,
        width: Int,
        height: Int,
        characteristics: Characteristics
    ) {
        try {
            if (baseLuma == 0.0) {
                baseLuma = luma
                Log.d(TAG, "Initialized baseLuma = $baseLuma")
                return
            }

            val threshold = characteristics.externalFlashPower.toDouble()

            if (bufferedPeakNv21 == null) {
                if (luma > baseLuma + threshold) {
                    Log.d(TAG, "FLASH PEAK DETECTED! luma=$luma, baseLuma=$baseLuma, threshold=$threshold")
                    bufferedPeakNv21 = nv21Bytes
                    peakWidth = width
                    peakHeight = height
                } else {
                    baseLuma = luma
                }
            } else {
                if (luma < baseLuma + threshold) {
                    Log.d(TAG, "FLASH DROP DETECTED! luma=$luma, baseLuma=$baseLuma, emitting peak frame...")
                    val peakBytes = bufferedPeakNv21
                    val pWidth = peakWidth
                    val pHeight = peakHeight

                    baseLuma = luma
                    bufferedPeakNv21 = null
                    peakWidth = 0
                    peakHeight = 0

                    cameraRepository.removeRenderTargets()

                    if (peakBytes != null && pWidth > 0 && pHeight > 0) {
                        CoroutineScope(dispatcher).launch {
                            try {
                                val jpegBytes = yuvToJpegBytes(peakBytes, pWidth, pHeight)
                              //  cameraRepository.emitCapturedPhoto(jpegBytes)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error encoding peak YUV frame to JPEG: ${e.message}", e)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing external flash frame: ${e.message}", e)
        }
    }

    private fun yuvToJpegBytes(nv21: ByteArray, width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        YuvImage(
            nv21,
            ImageFormat.NV21,
            width,
            height,
            null
        ).compressToJpeg(Rect(0, 0, width, height), 100, out)
        return out.toByteArray()
    }

    data class Params(
        val characteristics: Characteristics
    )
}
