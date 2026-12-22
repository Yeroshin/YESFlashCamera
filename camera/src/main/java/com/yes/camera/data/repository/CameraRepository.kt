package com.yes.camera.data.repository

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import com.yes.camera.domain.model.CaptureEvent
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface CameraRepository {
    fun setFrameProcessor(processor: ExternalFlashFrameProcessor<CapturedPhotoData?>?)
    suspend fun mapRawFrame(rawFrame: ExternalFlashFrameProcessor.RawFrame): CapturedPhotoData?
    fun subscribeCameraSettings(): StateFlow<Characteristics?>
    fun subscribeCapturedPhotoFlow(): SharedFlow<CapturedPhotoData>
    fun clearCapturedBitmap()
    fun setCapturedBitmap(bitmap: Bitmap?, photoUri: String? = null)
    fun processCapturedBitmap(jpegBytes: ByteArray): Bitmap?
    fun subscribeHistogramBuffer(): Flow<ByteArray>
    fun getCameraSensorOrientation(backCamera: Boolean): Int
    fun updateCharacteristicsForSwitch(backCamera: Boolean, sensorOrientation: Int)
    fun openCamera(backCamera: Boolean): StateFlow<Characteristics?>
    fun closeCamera()
    fun startSession(glSurfaceTexture: SurfaceTexture, characteristics: Characteristics)
    fun startPreviewCaptureRequest(characteristics: Characteristics)
   // fun singleCapture(): Flow<Bitmap?>
 //   fun emitCapturedPhoto(jpegBytes: ByteArray)
   // fun executeStillCapture(characteristics: Characteristics): Flow<CaptureEvent>
    fun removeRenderTargets()
}
