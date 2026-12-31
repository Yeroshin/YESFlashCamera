package com.yes.camera.domain.repository

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.RawFrame
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface CameraRepository {
    fun subscribeCameraSettings(): StateFlow<Characteristics?>
    fun subscribeCapturedPhotoFlow(): SharedFlow<CapturedPhotoData>
    fun subscribeYuvStream(): SharedFlow<RawFrame>
    fun subscribeFrameStream(): SharedFlow<AbstractFrame>
    fun addYuvAnalyzer(analyzer: YuvFrameAnalyzer)
    fun removeYuvAnalyzer(analyzer: YuvFrameAnalyzer)
    fun registerProcessor(processor: FrameProcessor)
    fun unregisterProcessor(processor: FrameProcessor)
    fun clearCapturedBitmap()
    fun setCapturedBitmap(bitmap: Bitmap?, photoUri: String? = null)
    fun getCameraSensorOrientation(backCamera: Boolean): Int
    fun updateCharacteristicsForSwitch(backCamera: Boolean, sensorOrientation: Int)
    suspend fun openCamera(backCamera: Boolean): StateFlow<Characteristics?>
    suspend fun closeCamera()
    fun startSession(glSurfaceTexture: SurfaceTexture, characteristics: Characteristics)
    fun startPreviewCaptureRequest(characteristics: Characteristics)
    fun removeRenderTargets()
}
