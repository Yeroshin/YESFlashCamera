package com.yes.camera.domain.usecase

import android.media.Image
import android.util.Log
import com.yes.camera.data.model.RefCountedFrame
import com.yes.camera.domain.model.RawFrame
import com.yes.camera.domain.repository.FrameProcessor

class ExternalFlashDetector : FrameProcessor {

    private val LOG_TAG = "TIMING_CAPTURE"

    var threshold: Float = 0f
    var onPeakFrameCaptured: ((RawFrame) -> Unit)? = null

    private var baseLuma: Float = 0f
    private var peakLuma: Float = 0f
    private var peakRawFrame: RawFrame? = null
    private var flashTriggered: Boolean = false

    private var frameCount = 0
    private var lastCollectTime = 0L

    fun reset() {
        baseLuma = 0f
        peakLuma = 0f
        peakRawFrame = null
        flashTriggered = false
        frameCount = 0
        lastCollectTime = 0L
    }

    override fun processFrame(frame: RefCountedFrame) {
        try {
            processImage(frame.image, threshold)
        } finally {
            frame.release()
        }
    }

    fun processImage(image: Image, threshold: Float) {
        frameCount++
        val now = System.currentTimeMillis()
        val delta = if (lastCollectTime > 0) now - lastCollectTime else 0L
        lastCollectTime = now

        val lumaStart = System.nanoTime()
        val currentLuma = calculateFastLuma(image)
        val lumaDurationUs = (System.nanoTime() - lumaStart) / 1000

        val fps = if (delta > 0) 1000f / delta else 0f
        Log.d(LOG_TAG, "External Flash [Frame #$frameCount]: delta=${delta}ms (%.1f fps), luma=%.2f, lumaTimeUs=${lumaDurationUs}us, base=%.2f, threshold=%.2f".format(fps, currentLuma, baseLuma, threshold))

        if (baseLuma == 0f) {
            baseLuma = currentLuma
            return
        }

        if (!flashTriggered) {
            if (currentLuma > baseLuma + threshold) {
                Log.d(LOG_TAG, "External Flash [Frame #$frameCount]: FLASH TRIGGER DETECTED! luma=$currentLuma, base=$baseLuma, threshold=$threshold")
                flashTriggered = true
                peakLuma = currentLuma
                peakRawFrame = RawFrame.createSnapshot(image)
            } else {
                baseLuma = currentLuma
            }
        } else {
            if (currentLuma >= peakLuma) {
                Log.d(LOG_TAG, "External Flash [Frame #$frameCount]: NEW PEAK luma=$currentLuma >= prevPeak=$peakLuma")
                peakLuma = currentLuma
                peakRawFrame = RawFrame.createSnapshot(image)
            } else if (currentLuma < baseLuma + threshold) {
                Log.d(LOG_TAG, "External Flash [Frame #$frameCount]: PULSE ENDED. Processing peak frame (peakLuma=$peakLuma)...")
                val bestFrame = peakRawFrame ?: RawFrame.createSnapshot(image)

                // Reset flash state to prepare for the NEXT flash pulse in continuous mode
                flashTriggered = false
                peakLuma = 0f
                peakRawFrame = null
                baseLuma = currentLuma

                onPeakFrameCaptured?.invoke(bestFrame)
            }
        }
    }

    fun calculateFastLuma(image: Image, step: Int = 32): Float {
        val yPlane = image.planes[0]
        val buffer = yPlane.buffer
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val width = image.width
        val height = image.height
        val limit = buffer.capacity()

        var sum = 0L
        var count = 0

        for (y in 0 until height step step) {
            val rowOffset = y * rowStride
            for (x in 0 until width step step) {
                val index = rowOffset + x * pixelStride
                if (index < limit) {
                    sum += (buffer.get(index).toInt() and 0xFF)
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
}
