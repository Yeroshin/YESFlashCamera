package com.yes.camera.data.repository

import android.content.Context
import android.graphics.Rect
import android.hardware.camera2.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.view.Surface
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.mapper.CameraRepositorySettingsMapper
import com.yes.camera.data.model.CameraRepositorySettings
import com.yes.camera.domain.model.Characteristics
import com.yes.shared.utils.CameraThreadManager
import io.mockk.*
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.Before
import org.junit.Test

class CameraRepositoryTest {

    @MockK
    lateinit var context: Context
    @MockK
    lateinit var cameraManager: CameraManager
    @MockK
    lateinit var cameraThreadManager: CameraThreadManager
    @MockK
    lateinit var encoder: MediaEncoder
    @MockK
    lateinit var cameraDevice: CameraDevice
    @MockK
    lateinit var cameraSession: CameraCaptureSession
    private lateinit var builder: CaptureRequest.Builder
    @MockK
    lateinit var characteristics: CameraCharacteristics

    private lateinit var repository: CameraRepositoryImpl
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        MockKAnnotations.init(this, relaxUnitFun = true)
        Dispatchers.setMain(testDispatcher)

        mockkStatic(Looper::class)
        mockkStatic(Log::class)
        mockkStatic(SystemClock::class)
        
        val mainLooper = mockk<Looper>()
        every { Looper.getMainLooper() } returns mainLooper
        every { Looper.myLooper() } returns mainLooper
        every { SystemClock.uptimeMillis() } returns 1000L
        
        every { Log.e(any<String>(), any<String>(), any()) } answers { println("ERROR: ${args[1]}"); 0 }
        every { Log.e(any<String>(), any<String>()) } answers { println("ERROR: ${args[1]}"); 0 }
        every { Log.w(any<String>(), any<String>()) } answers { println("WARN: ${args[1]}"); 0 }
        every { Log.d(any<String>(), any<String>()) } answers { println("DEBUG: ${args[1]}"); 0 }

        val handler = mockk<Handler>(relaxed = true)
        every { handler.looper } returns mainLooper
        every { handler.post(any()) } answers { (args[0] as Runnable).run(); true }
        every { handler.postAtTime(any(), any(), any<Long>()) } answers { (args[0] as Runnable).run(); true }
        
        every { cameraThreadManager.handler } returns handler
        every { cameraThreadManager.dispatcher } returns testDispatcher

        builder = mockk<CaptureRequest.Builder>(relaxed = true)
        every { builder.build() } returns mockk()

        repository = CameraRepositoryImpl(cameraThreadManager, context, cameraManager, encoder, CameraMapper())
        repository.cameraSession = cameraSession
        repository.persistentBuilder = builder
        repository.cameraDevice = cameraDevice
        repository.cameraCharacteristics = characteristics
        setInternalField(repository, "previewSurface", mockk<Surface>(relaxed = true))

        val mockExpRange = Range(100L, 1_000_000_000L)
        val mockIsoRange = Range(50, 6400)
        val mockRect = Rect(0, 0, 4000, 3000)

        every { characteristics.get(any<CameraCharacteristics.Key<*>>()) } answers {
            val key = args.firstOrNull() as? CameraCharacteristics.Key<*>
            when (key) {
                CameraCharacteristics.SENSOR_ORIENTATION -> 90
                CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE -> mockRect
                CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE -> mockExpRange
                CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE -> mockIsoRange
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES -> intArrayOf()
                CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES -> intArrayOf(1)
                CameraCharacteristics.LENS_FACING -> CameraCharacteristics.LENS_FACING_BACK
                CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE -> 0f
                else -> {
                    val name = key?.name?.lowercase() ?: key?.toString()?.lowercase() ?: ""
                    when {
                        name.contains("exposure_time_range") || name.contains("exposure") -> mockExpRange
                        name.contains("sensitivity_range") || name.contains("sensitivity") || name.contains("iso") -> mockIsoRange
                        name.contains("active_array_size") || name.contains("array") -> mockRect
                        name.contains("orientation") -> 90
                        name.contains("capabilities") -> intArrayOf()
                        name.contains("awb") -> intArrayOf(1)
                        name.contains("facing") -> CameraCharacteristics.LENS_FACING_BACK
                        name.contains("focus") -> 0f
                        else -> null
                    }
                }
            }
        }
        
        every { cameraSession.setRepeatingRequest(any(), any(), any()) } returns 1
        every { cameraSession.stopRepeating() } returns Unit
        every { cameraSession.capture(any(), any(), any()) } returns 1
        every { cameraDevice.createCaptureRequest(any()) } returns builder
        
        meteringCounter = 0
    }

    private var meteringCounter = 0
    private val settingsMapper = CameraRepositorySettingsMapper()

    @Test
    fun `changing ISO updates appliedCharacteristics`() {
        val initialChars = Characteristics(isoValue = 100, isoRange = IntRange(50, 6400), shutterRange = LongRange(100L, 1_000_000_000L))
        setInternalField(repository, "appliedCharacteristics", settingsMapper.mapToData(initialChars))
        
        val newChars = initialChars.copy(isoValue = 200)
        repository.startPreviewCaptureRequest(newChars)

        val applied = settingsMapper.mapToDomain(getInternalField(repository, "appliedCharacteristics") as CameraRepositorySettings)
        assert(applied.isoValue == 200)
    }

    @Test
    fun `focus lock remains stable during ISO change`() {
        // Given: Фокус заблокирован
        val initialChars = Characteristics(isoValue = 100, isoRange = IntRange(50, 6400), shutterRange = LongRange(100L, 1_000_000_000L), touchPoint = floatArrayOf(0.5f, 0.5f), focusMode = -1)
        setInternalField(repository, "appliedCharacteristics", settingsMapper.mapToData(initialChars))
        setInternalField(repository, "isAfLocked", true)
        setInternalField(repository, "lastLockedFocusDistance", 3.5f)
        
        // When: Меняем ISO
        val newChars = initialChars.copy(isoValue = 500)
        repository.startPreviewCaptureRequest(newChars)

        // Then: ISO обновилось, но импульс фокусировки (capture) не вызывался
        val applied = settingsMapper.mapToDomain(getInternalField(repository, "appliedCharacteristics") as CameraRepositorySettings)
        assert(applied.isoValue == 500)
        verify(exactly = 0) { cameraSession.capture(any(), any(), any()) }
    }

    @Test
    fun `new tap point resets lock and triggers AF refocus`() {
        // Given: Замок на старой точке
        val p1 = floatArrayOf(0.1f, 0.1f)
        val initialChars = Characteristics(isoValue = 100, isoRange = IntRange(50, 6400), shutterRange = LongRange(100L, 1_000_000_000L), touchPoint = p1, focusMode = -1)
        setInternalField(repository, "appliedCharacteristics", settingsMapper.mapToData(initialChars))
        setInternalField(repository, "isAfLocked", true)
        
        // When: Тапаем в НОВУЮ точку
        val p2 = floatArrayOf(0.9f, 0.9f)
        val newChars = initialChars.copy(touchPoint = p2)
        repository.startPreviewCaptureRequest(newChars)

        // Then: Замок сброшен, импульс отправлен
        val isAfLocked = getInternalField(repository, "isAfLocked") as Boolean
        assert(!isAfLocked)
        verify(exactly = 1) { cameraSession.capture(any(), any(), any()) }
    }

    private fun setInternalField(target: Any, fieldName: String, value: Any?) {
        val field = target.javaClass.getDeclaredField(fieldName)
        field.isAccessible = true
        field.set(target, value)
    }

    private fun getInternalField(target: Any, fieldName: String): Any? {
        val field = target.javaClass.getDeclaredField(fieldName)
        field.isAccessible = true
        return field.get(target)
    }
}
