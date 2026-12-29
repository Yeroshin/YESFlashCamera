package com.yes.camera.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import androidx.exifinterface.media.ExifInterface
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.RggbChannelVector
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.FrameProcessor
import com.yes.camera.domain.repository.YuvFrameAnalyzer
import com.yes.camera.data.model.RefCountedFrame
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.mapper.CameraRepositorySettingsMapper
import com.yes.camera.data.model.CameraRepositorySettings
import com.yes.camera.data.repository.AutoExposure.getIsoPriorityWithClassicSteps
import com.yes.camera.data.repository.AutoExposure.getShutterPriorityWithClassicSteps
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.RawFrame
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.data.model.ImageFrame
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.shared.domain.Dimensions
import com.yes.shared.domain.ImgFormat
import com.yes.shared.utils.CameraThreadManager
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.util.Arrays
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.abs
import kotlin.math.ln

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class CameraRepositoryImpl(
    private val cameraThreadManager: CameraThreadManager,
    private val context: Context,
    private val cameraManager: CameraManager,
    private val encoder: MediaEncoder,
    private val cameraMapper: CameraMapper,
    private val cameraRepositorySettingsMapper: CameraRepositorySettingsMapper = CameraRepositorySettingsMapper()
) : CameraRepository {
    var cameraSession: CameraCaptureSession? = null
    internal lateinit var cameraDevice: CameraDevice
    internal lateinit var cameraCharacteristics: CameraCharacteristics
    internal var persistentBuilder: CaptureRequest.Builder? = null

    private lateinit var previewSurface: Surface
    private lateinit var captureSurfaceYUV: Surface
    private lateinit var captureSurfaceRaw: Surface

    private var sensorBaseRGain = 2.0f
    private var sensorBaseBGain = 1.8f
    private var lastColorTransform: ColorSpaceTransform? = null

    private val _settingsFlow = MutableStateFlow<CameraRepositorySettings?>(null)
    private val _characteristicsFlow = MutableStateFlow<Characteristics?>(null)

    init {
        CoroutineScope(Dispatchers.Unconfined).launch {
            _settingsFlow.collect { settings ->
                _characteristicsFlow.update { current ->
                    val domain = settings?.let { cameraRepositorySettingsMapper.mapToDomain(it) }
                    domain?.copy(
                        capturedBitmap = current?.capturedBitmap,
                        latestPhotoUri = current?.latestPhotoUri
                    )
                }
            }
        }
    }

    override fun subscribeCameraSettings(): StateFlow<Characteristics?> = _characteristicsFlow

    private val _capturedPhotoFlow = MutableSharedFlow<CapturedPhotoData>(
        extraBufferCapacity = 5,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override fun subscribeCapturedPhotoFlow(): SharedFlow<CapturedPhotoData> = _capturedPhotoFlow.asSharedFlow()

    override fun clearCapturedBitmap() {
        _characteristicsFlow.update { it?.copy(capturedBitmap = null, latestPhotoUri = null, isCaptureRequested = false) }
        _settingsFlow.update { it?.copy(isCaptureRequested = false) }
        if (::lastCharacteristics.isInitialized) {
            lastCharacteristics = lastCharacteristics.copy(isCaptureRequested = false)
        }
        lastCapturedBitmap = null
        lastJpegBytes = null
        lastRawBytes = null
        lastRawWidth = 0
        lastRawHeight = 0
    }

    override fun setCapturedBitmap(bitmap: Bitmap?, photoUri: String?) {
        _characteristicsFlow.update {
            it?.copy(
                capturedBitmap = bitmap,
                latestPhotoUri = photoUri
            )
        }
    }

    private val _yuvStreamFlow = MutableSharedFlow<RawFrame>(
        extraBufferCapacity = 5,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override fun subscribeYuvStream(): SharedFlow<RawFrame> = _yuvStreamFlow.asSharedFlow()

    private val _frameStreamFlow = MutableSharedFlow<AbstractFrame>(
        extraBufferCapacity = 5,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override fun subscribeFrameStream(): SharedFlow<AbstractFrame> = _frameStreamFlow.asSharedFlow()

    private val yuvAnalyzers = CopyOnWriteArraySet<YuvFrameAnalyzer>()
    private val processors = CopyOnWriteArraySet<AndroidFrameProcessor>()

    override fun addYuvAnalyzer(analyzer: YuvFrameAnalyzer) {
        yuvAnalyzers.add(analyzer)
        if (analyzer is AndroidFrameProcessor) {
            processors.add(analyzer)
        }
    }

    override fun removeYuvAnalyzer(analyzer: YuvFrameAnalyzer) {
        yuvAnalyzers.remove(analyzer)
        if (analyzer is AndroidFrameProcessor) {
            processors.remove(analyzer)
        }
    }

    override fun registerProcessor(processor: FrameProcessor) {
        require(processor is AndroidFrameProcessor) {
            "Processor must implement AndroidFrameProcessor"
        }
        processors.add(processor)
        if (processor is YuvFrameAnalyzer) {
            yuvAnalyzers.add(processor)
        }
    }

    override fun unregisterProcessor(processor: FrameProcessor) {
        if (processor is AndroidFrameProcessor) {
            processors.remove(processor)
        }
        if (processor is YuvFrameAnalyzer) {
            yuvAnalyzers.remove(processor)
        }
    }

    private lateinit var imageReaderYUV: ImageReader
    private lateinit var imageReaderRaw: ImageReader
    private lateinit var filePath: String

    private var lastJpegBytes: ByteArray? = null
    private var lastRawBytes: ByteArray? = null
    private var lastRawWidth: Int = 0
    private var lastRawHeight: Int = 0

    private val listenerYUV = ImageReader.OnImageAvailableListener { reader ->
        val image = reader.acquireLatestImage() ?: return@OnImageAvailableListener
        val activeAndroid = processors.toList()
        val activeYuv = yuvAnalyzers.toList()

        val frame = ImageFrame(image)
        try {
            val totalRefCount = activeAndroid.size + if (activeYuv.isNotEmpty()) 1 else 0
            if (totalRefCount > 0) {
                val sharedFrame = RefCountedFrame(image, totalRefCount)

                for (processor in activeAndroid) {
                    try {
                        processor.process(sharedFrame)
                    } catch (e: Exception) {
                        Log.e("CameraRepository", "Error in AndroidFrameProcessor: ${e.message}", e)
                        sharedFrame.release()
                    }
                }

                if (activeYuv.isNotEmpty()) {
                    try {
                        for (analyzer in activeYuv) {
                            try {
                                analyzer.analyze(image)
                            } catch (e: Exception) {
                                Log.e("CameraRepository", "Error in YUV analyzer: ${e.message}", e)
                            }
                        }
                    } finally {
                        sharedFrame.release()
                    }
                }
            } else {
                image.close()
            }
            _frameStreamFlow.tryEmit(frame)
        } catch (e: Exception) {
            Log.e("CameraRepository", "Error processing YUV image: ${e.message}", e)
            frame.closeSafely()
        } finally {
            frame.closeSafely()
        }
    }

    private fun emitCapturedPhotoData() {
        val emitTime = System.currentTimeMillis()
        val settings = appliedCharacteristics ?: _settingsFlow.value ?: return
        if (settings.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsed = if (clickTime > 0) emitTime - clickTime else 0
            Log.d("TIMING_CAPTURE", "[+$elapsed ms] 06b. CameraRepo: emitting CapturedPhotoData to _capturedPhotoFlow")
        }
        val savePath = settings.filePath.ifEmpty { "/DCIM/Camera" }
        val imageFormat = settings.imgFormat
        val saveLocation = settings.saveLocation
        val location: Location? = null
        val jpegOrientation = computeJpegOrientation()
        val exifOrientation = degreesToExifOrientation(jpegOrientation)

        val width = lastRawWidth
        val height = lastRawHeight

        val photoData = CapturedPhotoData(
            jpegBytes = lastJpegBytes,
            yuvBytes = null,
            rawBytes = lastRawBytes,
            rawWidth = width,
            rawHeight = height,
            captureResult = lastCaptureResult,
            cameraCharacteristics = if (::cameraCharacteristics.isInitialized) cameraCharacteristics else null,
            savePath = savePath,
            imageFormat = imageFormat,
            saveLocation = saveLocation,
            location = location,
            jpegOrientation = jpegOrientation,
            exifOrientation = exifOrientation,
            isSubscribed = settings.isSubscribed
        )
        _capturedPhotoFlow.tryEmit(photoData)
    }

    private var lastCaptureResult: TotalCaptureResult? = null

    private fun computeJpegOrientation(): Int {
        return 0
    }

    private fun degreesToExifOrientation(degrees: Int): Int {
        return ExifInterface.ORIENTATION_NORMAL
    }

    private val listenerRaw = ImageReader.OnImageAvailableListener { reader ->
        val image = reader.acquireLatestImage() ?: return@OnImageAvailableListener
        try {
            lastRawWidth = image.width
            lastRawHeight = image.height
            val plane = image.planes[0]
            val buffer = plane.buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            lastRawBytes = bytes
        } catch (e: Exception) {
            Log.e("CameraRepository", "Error reading RAW image: ${e.message}", e)
        } finally {
            image.close()
        }
    }

    override fun getCameraSensorOrientation(backCamera: Boolean): Int {
        return try {
            val facing = if (backCamera) CameraCharacteristics.LENS_FACING_BACK else CameraCharacteristics.LENS_FACING_FRONT
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == facing
            } ?: cameraManager.cameraIdList.firstOrNull()
            
            if (cameraId != null) {
                cameraManager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            } else 90
        } catch (e: Exception) {
            90
        }
    }

    override fun updateCharacteristicsForSwitch(backCamera: Boolean, sensorOrientation: Int) {
        val current = _settingsFlow.value ?: CameraRepositorySettings(
            backCamera = backCamera,
            sensorOrientation = sensorOrientation
        )
        _settingsFlow.value = current.copy(
            backCamera = backCamera,
            sensorOrientation = sensorOrientation
        )
    }

    @SuppressLint("MissingPermission")
    override fun openCamera(backCamera: Boolean): StateFlow<Characteristics?> {
        try {
            val facing = if (backCamera) CameraCharacteristics.LENS_FACING_BACK else CameraCharacteristics.LENS_FACING_FRONT
            val camera = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == facing
            } ?: cameraManager.cameraIdList.firstOrNull()

            if (camera != null) {
                cameraCharacteristics = cameraManager.getCameraCharacteristics(camera)
                val currentSubscribed = _settingsFlow.value?.isSubscribed ?: false
                val repoSettings = getCameraCharacteristics(camera)
                _settingsFlow.value = repoSettings.copy(isSubscribed = currentSubscribed)
                cameraManager.openCamera(camera, cameraThreadManager.executor, object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        cameraDevice = device
                    }
                    override fun onDisconnected(device: CameraDevice) {
                        device.close()
                    }
                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                    }
                })
            }
        } catch (e: Exception) {
            Log.e("CameraRepository", "Open camera error: ${e.message}", e)
        }
        return _characteristicsFlow
    }

    override fun closeCamera() {
        try {
            cameraSession?.close()
            cameraSession = null
            if (::cameraDevice.isInitialized) {
                cameraDevice.close()
            }
        } catch (e: Exception) {
            Log.e("CameraRepository", "Close camera error: ${e.message}", e)
        }
        _settingsFlow.update { null }
    }

    private fun getCameraCharacteristics(id: String): CameraRepositorySettings {
        val map = cameraCharacteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val allSizes = map?.getOutputSizes(ImageFormat.JPEG)
        val iso = cameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val exposure =
            cameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val minFocus =
            cameraCharacteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
        val maxFocus =
            cameraCharacteristics.get(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE)
        val awbModes = cameraCharacteristics.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
        val caps = cameraCharacteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val supportsRaw =
            caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        val lensFacing = cameraCharacteristics.get(CameraCharacteristics.LENS_FACING)
        val isBack = lensFacing == CameraCharacteristics.LENS_FACING_BACK
        val sensorOrientation =
            cameraCharacteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

        return CameraRepositorySettings(
            backCamera = isBack,
            sensorOrientation = sensorOrientation,
            isoRange = iso?.let { IntRange(it.lower, it.upper) } ?: IntRange(0, 0),
            shutterRange = exposure?.let { LongRange(it.lower, it.upper) } ?: LongRange(0, 0),
            wbModeItems = awbModes,
            minFocusValue = minFocus ?: 0f,
            maxFocusValue = maxFocus ?: 0f,
            resolutionItems = allSizes?.map { Dimensions(it.width, it.height) } ?: emptyList(),
            resolution = Dimensions(0, 0),
            focusMode = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
            supportsRaw = supportsRaw
        )
    }

    override fun startSession(glSurfaceTexture: SurfaceTexture, characteristics: Characteristics) {
        val settings = cameraRepositorySettingsMapper.mapToData(characteristics)
        filePath = settings.filePath
        val width =
            if (settings.resolution.width > 0) settings.resolution.width else 1920
        val height =
            if (settings.resolution.height > 0) settings.resolution.height else 1080

        val targetW = 1920
        val targetH = 1080
        val scaleX = targetW.toFloat() / width
        val scaleY = targetH.toFloat() / height
        val scale = minOf(1f, scaleX, scaleY)
        val previewWidth = (width * scale).toInt()
        val previewHeight = (height * scale).toInt()

        glSurfaceTexture.setDefaultBufferSize(previewWidth, previewHeight)
        previewSurface = Surface(glSurfaceTexture)

        imageReaderYUV = ImageReader.newInstance(
            width,
            height,
            ImageFormat.YUV_420_888,
            4
        ).apply { setOnImageAvailableListener(listenerYUV, cameraThreadManager.handler) }
        captureSurfaceYUV = imageReaderYUV.surface

        val rawSize =
            cameraCharacteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.RAW_SENSOR)
                ?.maxByOrNull { it.width * it.height }
                ?: Size(width, height)

        imageReaderRaw = ImageReader.newInstance(
            rawSize.width,
            rawSize.height,
            ImageFormat.RAW_SENSOR,
            2
        )
        captureSurfaceRaw = imageReaderRaw.surface

        val capabilities =
            cameraCharacteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val supportsRaw =
            capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true

        val surfaces = mutableListOf(previewSurface, captureSurfaceYUV)
        if (supportsRaw) {
            surfaces.add(captureSurfaceRaw)
        }

        val configs = surfaces.map { OutputConfiguration(it) }
        val config = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR,
            configs,
            cameraThreadManager.executor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    Log.d("TIMING_CAMERA_STARTUP", "13. CameraRepo: CameraCaptureSession.onConfigured callback received")
                    cameraSession = session
                    persistentBuilder =
                        cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(previewSurface)
                            if (supportsRaw) {
                                addTarget(captureSurfaceRaw)
                            }
                            set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                            val fullSensor =
                                cameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)!!
                            set(
                                CaptureRequest.CONTROL_AE_REGIONS,
                                arrayOf(MeteringRectangle(fullSensor, 1000))
                            )
                            set(
                                CaptureRequest.CONTROL_AF_TRIGGER,
                                CaptureRequest.CONTROL_AF_TRIGGER_IDLE
                            )
                            set(
                                CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                                CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_IDLE
                            )
                        }
                    lastCharacteristics = settings
                    startPreviewCaptureRequest(characteristics)
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    Log.e("CameraRepository", "Camera session configuration FAILED!")
                }
            })
        try {
            cameraDevice.createCaptureSession(config)
        } catch (e: Exception) {
            Log.e("CameraRepository", "Create capture session error: ${e.message}", e)
        }
    }

    private val myScope = CoroutineScope(SupervisorJob() + cameraThreadManager.dispatcher)
    internal lateinit var lastCharacteristics: CameraRepositorySettings
    internal var appliedCharacteristics: CameraRepositorySettings? = null

    private var AE = false
    private var af = false
    private var isAfLocked = false
    private var isWaitingForFocus = false
    internal var lastLockedFocusDistance: Float? = null

    private var lastAeUpdateMillis = 0L
    private val UPDATE_TOKEN = Any()

    override fun startPreviewCaptureRequest(characteristics: Characteristics) {
        val settings = cameraRepositorySettingsMapper.mapToData(characteristics)
        if (settings.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsed = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
            Log.d("TIMING_CAPTURE", "[+$elapsed ms] 02b. CameraRepo: startPreviewCaptureRequest (isCaptureRequested=true)")
        }
        lastCharacteristics = settings
        processPreviewCaptureRequest(settings)
    }

    private fun processPreviewCaptureRequest(settings: CameraRepositorySettings) {
        val builder = persistentBuilder ?: return
        val session = cameraSession ?: return
        val hw = _settingsFlow.value
        val old = appliedCharacteristics
        try {
            if (settings.wbValue != null) {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                builder.set(
                    CaptureRequest.COLOR_CORRECTION_GAINS,
                    convertTemperatureToRgb(settings.wbValue)
                )
                builder.set(
                    CaptureRequest.COLOR_CORRECTION_MODE,
                    CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
                )
                if (lastColorTransform != null) {
                    builder.set(CaptureRequest.COLOR_CORRECTION_TRANSFORM, lastColorTransform)
                }
            } else {
                builder.set(
                    CaptureRequest.CONTROL_AWB_MODE,
                    settings.wbMode ?: CaptureRequest.CONTROL_AWB_MODE_AUTO
                )
            }

            updateExposure(builder, settings, old, hw)
            updateFocus(builder, settings, old)

            if (settings.touchPoint != null) {
                val rect = meteringRectangle(settings.touchPoint)
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(rect))
                builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(rect))
            } else {
                val fullSensor =
                    cameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                if (fullSensor != null) {
                    builder.set(
                        CaptureRequest.CONTROL_AE_REGIONS,
                        arrayOf(MeteringRectangle(fullSensor, 1000))
                    )
                }
            }

            appliedCharacteristics = settings
            _settingsFlow.update { current ->
                (current ?: settings).copy(
                    isSubscribed = settings.isSubscribed || (current?.isSubscribed == true),
                    isCaptureRequested = settings.isCaptureRequested
                )
            }
            if (::captureSurfaceYUV.isInitialized) {
                persistentBuilder?.addTarget(captureSurfaceYUV)
            }
            if (settings.isCaptureRequested) {
                Log.d("TIMING_CAPTURE", "[T=${System.currentTimeMillis()}ms] 02c. CameraRepo: processPreviewCaptureRequest setRepeatingRequest WITH capture targets (format=${settings.imgFormat})")
                when (settings.imgFormat) {
                    ImgFormat.JPEG -> {
                    }
                    ImgFormat.DNG -> {
                        if (::captureSurfaceRaw.isInitialized) {
                            persistentBuilder?.addTarget(captureSurfaceRaw)
                        }
                        if (::imageReaderRaw.isInitialized) {
                            imageReaderRaw.setOnImageAvailableListener(listenerRaw, cameraThreadManager.handler)
                        }
                    }
                    ImgFormat.JPEGDNG -> {
                        if (::captureSurfaceYUV.isInitialized) {
                            persistentBuilder?.addTarget(captureSurfaceYUV)
                        }
                        if (::captureSurfaceRaw.isInitialized) {
                            persistentBuilder?.addTarget(captureSurfaceRaw)
                        }
                        if (::imageReaderRaw.isInitialized) {
                            imageReaderRaw.setOnImageAvailableListener(listenerRaw, cameraThreadManager.handler)
                        }
                    }
                }
            } else {
                if (::captureSurfaceRaw.isInitialized) {
                    persistentBuilder?.removeTarget(captureSurfaceRaw)
                }
            }

            session.setRepeatingRequest(
                builder.build(),
                repeatingCaptureCallback,
                cameraThreadManager.handler
            )
        } catch (e: Exception) {
            e.printStackTrace()
            Log.e("CameraRepository", "processPreviewCaptureRequest error: ${e.message}", e)
        }
    }

    override fun removeRenderTargets() {
        try {
            Log.d("TIMING_CAPTURE", "[T=${System.currentTimeMillis()}ms] CameraRepo: removeRenderTargets called -> keeping YUV surface for preview/histogram, removing RAW")
            if (::captureSurfaceRaw.isInitialized) {
                persistentBuilder?.removeTarget(captureSurfaceRaw)
            }
            if (::captureSurfaceYUV.isInitialized) {
                persistentBuilder?.addTarget(captureSurfaceYUV)
            }
            appliedCharacteristics = appliedCharacteristics?.copy(isCaptureRequested = false)
            _settingsFlow.update { it?.copy(isCaptureRequested = false) }
            val builder = persistentBuilder ?: return
            val session = cameraSession ?: return
            session.setRepeatingRequest(
                builder.build(),
                repeatingCaptureCallback,
                cameraThreadManager.handler
            )
        } catch (_: Exception) {
        }
    }

    private data class ExposureResult(val modeChanged: Boolean)

    private fun updateExposure(
        builder: CaptureRequest.Builder,
        new: CameraRepositorySettings,
        old: CameraRepositorySettings?,
        hw: CameraRepositorySettings?
    ): ExposureResult {
        val iso = new.isoValue
        val shutter = new.shutterValue

        val modeChanged = (iso == null) != (old?.isoValue == null) ||
                (shutter == null) != (old?.shutterValue == null) ||
                old == null

        when {
            iso == null && shutter == null -> {
                AE = true
                builder.set(
                    CaptureRequest.CONTROL_AE_MODE,
                    if (new.flashEnabled) CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH else CaptureRequest.CONTROL_AE_MODE_ON
                )
                builder.set(CaptureRequest.CONTROL_AE_LOCK, isWaitingForFocus)
            }

            iso != null && shutter != null -> {
                AE = false
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                builder.set(
                    CaptureRequest.FLASH_MODE,
                    if (new.flashEnabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
                )
                val clampedIso = if (new.isoRange.first > 0 && new.isoRange.last > 0) iso.coerceIn(
                    new.isoRange.first,
                    new.isoRange.last
                ) else iso
                val clampedShutter =
                    if (new.shutterRange.first > 0 && new.shutterRange.last > 0) shutter.coerceIn(
                        new.shutterRange.first,
                        new.shutterRange.last
                    ) else shutter
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, clampedIso)
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, clampedShutter)
                builder.set(
                    CaptureRequest.SENSOR_FRAME_DURATION,
                    maxOf(clampedShutter, 33_333_333L)
                )
                builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
            }

            iso != null -> {
                AE = false
                val meanLum = calculateMeanLuminance()
                val bS = hw?.actualShutter ?: 33_333_333L
                val bI = hw?.actualIso ?: 100
                val calcShutter = getShutterPriorityWithClassicSteps(
                    null,
                    cameraCharacteristics,
                    bI,
                    bS,
                    iso,
                    meanLum.toInt()
                )
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                builder.set(
                    CaptureRequest.FLASH_MODE,
                    if (new.flashEnabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
                )
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, calcShutter)
                builder.set(CaptureRequest.SENSOR_FRAME_DURATION, maxOf(calcShutter, 33_333_333L))
                builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
            }

            else -> { // shutter != null
                AE = false
                val meanLum = calculateMeanLuminance()
                val bS = hw?.actualShutter ?: 33_333_333L
                val bI = hw?.actualIso ?: 100
                val calcIso = getIsoPriorityWithClassicSteps(
                    null,
                    cameraCharacteristics,
                    bI,
                    bS,
                    shutter!!,
                    meanLum.toInt()
                )
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                builder.set(
                    CaptureRequest.FLASH_MODE,
                    if (new.flashEnabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
                )
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, calcIso)
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, shutter)
                builder.set(CaptureRequest.SENSOR_FRAME_DURATION, maxOf(shutter, 33_333_333L))
                builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
            }
        }
        return ExposureResult(modeChanged)
    }

    private fun calculateMeanLuminance(): Float {
        return 128f
    }

    private fun updateFocus(
        builder: CaptureRequest.Builder,
        new: CameraRepositorySettings,
        old: CameraRepositorySettings?
    ) {
        val isManual =
            new.focusValue != null && new.focusMode != -1 && new.focusMode != -2 && new.focusMode != -3
        val wasManual =
            old?.focusValue != null && old?.focusMode != -1 && old?.focusMode != -2 && old?.focusMode != -3
        val modeChanged = new.focusMode != old?.focusMode || isManual != wasManual

        if (new.focusMode == -2 || new.focusMode == -3) {
            if (modeChanged || new.focusValue != old?.focusValue) {
                isAfLocked = false; isWaitingForFocus = false; lastLockedFocusDistance = null
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, new.focusValue ?: 0f)
            }
        } else if (isManual) {
            if (modeChanged || new.focusValue != old?.focusValue) {
                isAfLocked = false; isWaitingForFocus = false; lastLockedFocusDistance = null
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, new.focusValue)
            }
        } else {
            val targetMode = new.focusMode ?: CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            if (targetMode == -1) { // TOUCH
                if (modeChanged && new.touchPoint == null) {
                    isAfLocked = false; isWaitingForFocus = false; lastLockedFocusDistance = null
                    builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                }
                new.touchPoint?.let { point ->
                    val pointChanged = !Arrays.equals(point, old?.touchPoint)
                    val rect = meteringRectangle(point)
                    builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(rect))

                    if (pointChanged || modeChanged) {
                        isAfLocked = false; isWaitingForFocus = true; lastLockedFocusDistance = null
                        builder.set(
                            CaptureRequest.CONTROL_AF_MODE,
                            CaptureRequest.CONTROL_AF_MODE_AUTO
                        )
                        _settingsFlow.update { it?.copy(isFocused = false) }
                        launchAfTrigger(builder, rect)
                    } else if (isAfLocked && lastLockedFocusDistance != null) {
                        builder.set(
                            CaptureRequest.CONTROL_AF_MODE,
                            CaptureRequest.CONTROL_AF_MODE_OFF
                        )
                        builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, lastLockedFocusDistance)
                    }
                }
            } else if (modeChanged) {
                isAfLocked = false; isWaitingForFocus = false; lastLockedFocusDistance = null
                builder.set(CaptureRequest.CONTROL_AF_MODE, targetMode)
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, null)
            }
        }
    }

    private fun launchAfTrigger(base: CaptureRequest.Builder, rect: MeteringRectangle) {
        val session = cameraSession ?: return
        try {
            val trigger = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_MANUAL).apply {
                addTarget(previewSurface)
                set(CaptureRequest.CONTROL_AE_MODE, base.get(CaptureRequest.CONTROL_AE_MODE))
                set(CaptureRequest.SENSOR_SENSITIVITY, base.get(CaptureRequest.SENSOR_SENSITIVITY))
                set(
                    CaptureRequest.SENSOR_EXPOSURE_TIME,
                    base.get(CaptureRequest.SENSOR_EXPOSURE_TIME)
                )
                set(CaptureRequest.CONTROL_AE_REGIONS, base.get(CaptureRequest.CONTROL_AE_REGIONS))
                set(CaptureRequest.CONTROL_AE_LOCK, true)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(rect))
                set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
            }
            af = true
            session.capture(trigger.build(), repeatingCaptureCallback, cameraThreadManager.handler)
        } catch (e: Exception) {
        }
    }

    private val repeatingCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        private var lastUIUpdate = 0L
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val now = System.currentTimeMillis()
            val sIso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100
            val sExp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 10_000_000L
            val fDist = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f
            val wbG = result.get(CaptureResult.COLOR_CORRECTION_GAINS)
            val transform = result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM)
            if (transform != null) {
                lastColorTransform = transform
            }
            if (wbG != null && lastCharacteristics.wbValue == null) {
                sensorBaseRGain = wbG.red.coerceAtLeast(0.5f)
                sensorBaseBGain = wbG.blue.coerceAtLeast(0.5f)
            }

            val isPriorityMode =
                (lastCharacteristics.isoValue == null) != (lastCharacteristics.shutterValue == null)
            if (!isAfLocked && isPriorityMode && (now - lastAeUpdateMillis > 500)) {
                lastAeUpdateMillis = now
                startPreviewCaptureRequest(cameraRepositorySettingsMapper.mapToDomain(lastCharacteristics.copy(isCaptureRequested = false)))
            }

            if (now - lastUIUpdate > 100) {
                lastUIUpdate = now
                val kelvin = wbG?.let { rgbToKelvin(it) } ?: 0
                val afState = result.get(CaptureResult.CONTROL_AF_STATE)
                val focused = afState == CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED
                _settingsFlow.update { current ->
                    val base = current ?: CameraRepositorySettings(
                        isoRange = IntRange(0, 0),
                        shutterRange = LongRange(0, 0)
                    )
                    base.copy(
                        actualIso = sIso,
                        actualShutter = sExp,
                        actualFocusDistance = fDist,
                        actualWbKelvin = kelvin,
                        isFocused = focused,
                        isCaptureRequested = appliedCharacteristics?.isCaptureRequested ?: base.isCaptureRequested
                    )
                }
            }

            if (af) {
                val afState = result.get(CaptureResult.CONTROL_AF_STATE)
                if (afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED || afState == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED) {
                    af = false; isWaitingForFocus = false
                    if (afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED) {
                        isAfLocked = true
                        lastLockedFocusDistance = result.get(CaptureResult.LENS_FOCUS_DISTANCE)
                    }
                    handleFocusResult(afState == CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED)
                    startPreviewCaptureRequest(cameraRepositorySettingsMapper.mapToDomain(lastCharacteristics))
                }
            }
        }
    }

    private fun handleFocusResult(success: Boolean) {
        myScope.launch(Dispatchers.Main) {
            if (success) {
                triggerVibration(context)
            }
            Toast.makeText(context, if (success) "FOCUSED" else "Not focused", Toast.LENGTH_SHORT)
                .show()
        }
    }

    @SuppressLint("MissingPermission")
    private fun triggerVibration(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager =
                    context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vibratorManager?.defaultVibrator
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(
                        50,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(
                            50,
                            VibrationEffect.DEFAULT_AMPLITUDE
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(50)
                }
            }
        } catch (e: Exception) {
            Log.e("CameraRepository", "Vibration error: ${e.message}")
        }
    }

    private fun meteringRectangle(touchPoint: FloatArray): MeteringRectangle {
        val sensorSize =
            cameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)!!
        val orientation = cameraCharacteristics.get(CameraCharacteristics.SENSOR_ORIENTATION)!!
        val coords = touchPoint.copyOf()
        Matrix().apply {
            postRotate(
                -orientation.toFloat(),
                0.5f,
                0.5f
            ); postScale(sensorSize.width().toFloat(), sensorSize.height().toFloat()); mapPoints(
            coords
        )
        }
        val rect = Rect(
            (coords[0] - 150).toInt().coerceIn(0, sensorSize.width()),
            (coords[1] - 150).toInt().coerceIn(0, sensorSize.height()),
            (coords[0] + 150).toInt().coerceIn(0, sensorSize.width()),
            (coords[1] + 150).toInt().coerceIn(0, sensorSize.height())
        )
        return MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX)
    }

    private fun rgbToKelvin(rgb: RggbChannelVector): Int {
        val rGain = rgb.red.coerceAtLeast(0.01f)
        val bGain = rgb.blue.coerceAtLeast(0.01f)

        val rComp = (rGain / sensorBaseRGain).coerceAtLeast(0.01f)
        val bComp = (bGain / sensorBaseBGain).coerceAtLeast(0.01f)

        val rgbD65 = kelvinToRgb(6500f)
        val ratioD65 = rgbD65.blue / rgbD65.red.coerceAtLeast(0.01f)

        val illuminantBlueOverRed = (rComp / bComp) * ratioD65

        var minTemp = 1000f
        var maxTemp = 12000f
        repeat(20) {
            val temp = (minTemp + maxTemp) / 2f
            val testRgb = kelvinToRgb(temp)
            val testRatio = testRgb.blue / testRgb.red.coerceAtLeast(0.01f)
            if (testRatio >= illuminantBlueOverRed) {
                maxTemp = temp
            } else {
                minTemp = temp
            }
        }
        return ((minTemp + maxTemp) / 2f + 0.5f).toInt()
    }

    private fun convertTemperatureToRgb(kelvin: Int): RggbChannelVector {
        val rgb = kelvinToRgb(kelvin.toFloat())
        val rLight = rgb.red.coerceAtLeast(1f)
        val gLight = rgb.greenEven.coerceAtLeast(1f)
        val bLight = rgb.blue.coerceAtLeast(1f)

        val rgbD65 = kelvinToRgb(6500f)
        val rD65 = rgbD65.red.coerceAtLeast(1f)
        val gD65 = rgbD65.greenEven.coerceAtLeast(1f)
        val bD65 = rgbD65.blue.coerceAtLeast(1f)

        val rComp = (gLight / rLight) / (gD65 / rD65)
        val bComp = (gLight / bLight) / (bD65 / bD65)

        val rGain = (sensorBaseRGain * rComp).coerceIn(0.5f, 5.0f)
        val gGain = 1.0f
        val bGain = (sensorBaseBGain * bComp).coerceIn(0.5f, 5.0f)

        return RggbChannelVector(rGain, gGain, gGain, bGain)
    }

    private fun kelvinToRgb(kelvin: Float): RggbChannelVector {
        val t = kelvin / 100.0
        val r =
            if (t < 66.0) 255.0 else (351.97690566805693 + 0.114206453484165 * (t - 55.0) - 40.25366309332127 * ln(
                t - 55.0
            )).coerceIn(0.0, 255.0)
        val g =
            if (t < 66.0) (-155.25485562709179 - 0.44596950469579133 * (t - 2.0) + 104.49216199393888 * ln(
                t - 2.0
            )).coerceIn(
                0.0,
                255.0
            ) else (325.4494125711974 + 0.07943456536662342 * (t - 50.0) - 28.0852963507957 * ln(t - 50.0)).coerceIn(
                0.0,
                255.0
            )
        val b =
            if (t >= 66.0) 255.0 else if (t <= 20.0) 0.0 else (-254.76935184120902 + 0.8274096064007395 * (t - 10.0) + 115.67994401066147 * ln(
                t - 10.0
            )).coerceIn(0.0, 255.0)
        return RggbChannelVector(r.toFloat(), g.toFloat(), g.toFloat(), b.toFloat())
    }

    private var lastCapturedBitmap: Bitmap? = null

}

object AutoExposure {
    private val SHUTTERS = listOf(
        125_000L,
        250_000L,
        500_000L,
        1_000_000L,
        2_000_000L,
        4_000_000L,
        8_000_000L,
        16_666_666L,
        33_333_333L,
        66_666_666L,
        125_000_000L,
        250_000_000L,
        500_000_000L,
        1_000_000_000L
    )
    private val ISOS = listOf(50, 100, 200, 400, 800, 1600, 3200, 6400)

    fun getShutterPriorityWithClassicSteps(
        rb: CaptureRequest.Builder?,
        chars: CameraCharacteristics,
        aeIso: Int,
        aeExp: Long,
        targetIso: Int,
        currentLum: Int
    ): Long {
        if (targetIso <= 0) return aeExp
        val lumFactor = if (currentLum > 0) 128.0 / currentLum.toDouble() else 1.0
        val ideal = (aeExp * (aeIso.toDouble() / targetIso.toDouble()) * lumFactor).toLong()

        val closest = SHUTTERS.minByOrNull { abs(ln(it.toDouble() / ideal)) } ?: ideal
        val range = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        return range?.let { closest.coerceIn(it.lower, it.upper) } ?: closest
    }

    fun getIsoPriorityWithClassicSteps(
        rb: CaptureRequest.Builder?,
        chars: CameraCharacteristics,
        aeIso: Int,
        aeExp: Long,
        targetExp: Long,
        currentLum: Int
    ): Int {
        if (targetExp <= 0) return aeIso
        val lumFactor = if (currentLum > 0) 128.0 / currentLum.toDouble() else 1.0
        val ideal =
            (aeIso.toDouble() * (aeExp.toDouble() / targetExp.toDouble()) * lumFactor).toInt()

        val closest = ISOS.minByOrNull { abs(ln(it.toDouble() / ideal)) } ?: ideal
        val range = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        return range?.let { closest.coerceIn(it.lower, it.upper) } ?: closest
    }
}
