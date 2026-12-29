package com.yes.camera.data.repository

import android.media.Image
import android.util.Log
import com.yes.camera.domain.repository.YuvFrameAnalyzer
import com.yes.camera.domain.repository.LumaProcessor
import com.yes.camera.data.model.RefCountedFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.exp

class HistogramFrameProcessor : YuvFrameAnalyzer, LumaProcessor, AndroidFrameProcessor {
    private var frameCounter = 0
    private val _histogramFlow = MutableStateFlow<Map<Int, Int>>(emptyMap())
    override val histogramFlow: StateFlow<Map<Int, Int>> = _histogramFlow.asStateFlow()

    override fun analyze(image: Image) {
        val histogram = processToHistogramMap(image) ?: return
        _histogramFlow.value = histogram
    }

    override fun process(frame: RefCountedFrame) {
        try {
            analyze(frame.image)
        } finally {
            frame.release()
        }
    }

    fun processToHistogramMap(image: Image): Map<Int, Int>? {
        try {
            // Throttle: process every 3rd frame to ensure zero preview lag or freezing
            if (++frameCounter % 3 != 0) return null

            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val srcW = image.width
            val srcH = image.height
            val limit = buffer.capacity()

            val histogram = IntArray(256)

            for (y in 0 until 240) {
                val srcY = (y * srcH) / 240
                val srcRowOffset = srcY * rowStride
                for (x in 0 until 320) {
                    val srcX = (x * srcW) / 320
                    val index = srcRowOffset + srcX * pixelStride
                    if (index < limit) {
                        val value = buffer.get(index).toInt() and 0xFF
                        histogram[value]++
                    }
                }
            }

            val smoothed = applyGaussianSmoothing(histogram, kernelSize = 5, sigma = 1.0f)
            val result = mutableMapOf<Int, Int>()
            for (i in 0..255) {
                result[i] = smoothed[i]
            }
            return result
        } catch (e: Exception) {
            Log.e("HistogramFrameProcessor", "Error processing histogram: ${e.message}", e)
            return null
        }
    }

    private fun applyGaussianSmoothing(histogram: IntArray, kernelSize: Int, sigma: Float): IntArray {
        if (kernelSize % 2 == 0) return histogram
        val radius = kernelSize / 2
        val kernel = FloatArray(kernelSize)
        var sum = 0.0f
        for (i in -radius..radius) {
            kernel[i + radius] = exp(-(i * i).toFloat() / (2 * sigma * sigma))
            sum += kernel[i + radius]
        }
        kernel.forEachIndexed { index, _ -> kernel[index] /= sum }
        val smoothed = IntArray(256)
        for (i in 0 until 256) {
            var weightedSum = 0.0f
            for (j in -radius..radius) {
                val neighborIndex = (i + j).coerceIn(0, 255)
                weightedSum += histogram[neighborIndex] * kernel[j + radius]
            }
            smoothed[i] = weightedSum.toInt()
        }
        return smoothed
    }
}
