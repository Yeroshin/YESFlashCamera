package com.yes.camera.data.mapper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.util.Log
import com.yes.camera.data.repository.ExternalFlashFrameProcessor
import java.io.ByteArrayOutputStream

class CameraMapper {

    fun convertYuvToJpeg(image: Image): ByteArray? {
        return try {
            val nv21 = extractYuvBytes(image)
            nv21ToJpegBytes(nv21, image.width, image.height)
        } catch (e: Exception) {
            Log.e("CameraMapper", "Error converting YUV to JPEG: ${e.message}", e)
            null
        }
    }

    fun convertYuvBytesToJpeg(yuvBytes: ByteArray, width: Int, height: Int): ByteArray? {
        return try {
            nv21ToJpegBytes(yuvBytes, width, height)
        } catch (e: Exception) {
            Log.e("CameraMapper", "Error converting YUV bytes to JPEG: ${e.message}", e)
            null
        }
    }

    fun convertYuvToBitmap(image: Image): Bitmap? {
        val jpegBytes = convertYuvToJpeg(image) ?: return null
        return BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
    }


    fun rawFrameToJpegBytes(
        rawFrame: ExternalFlashFrameProcessor.RawFrame,
        quality: Int = 95
    ): ByteArray {
        val width = rawFrame.width
        val height = rawFrame.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        val yPlane = rawFrame.planes[0]
        val uPlane = rawFrame.planes[1]
        val vPlane = rawFrame.planes[2]

        // 1. Копируем Y-плоскость (яркость)
        var pos = 0
        if (yPlane.rowStride == width) {
            System.arraycopy(yPlane.bytes, 0, nv21, 0, ySize)
            pos = ySize
        } else {
            for (row in 0 until height) {
                System.arraycopy(yPlane.bytes, row * yPlane.rowStride, nv21, pos, width)
                pos += width
            }
        }

        // 2. Собираем U и V плоскости в формат NV21 (чередование V и U, нужное для YuvImage)
        val chromaHeight = height / 2
        val chromaWidth = width / 2
        val vRowStride = vPlane.rowStride
        val uRowStride = uPlane.rowStride
        val vPixelStride = vPlane.pixelStride
        val uPixelStride = uPlane.pixelStride

        for (row in 0 until chromaHeight) {
            val vRowStart = row * vRowStride
            val uRowStart = row * uRowStride
            for (col in 0 until chromaWidth) {
                nv21[pos++] = vPlane.bytes[vRowStart + col * vPixelStride]
                nv21[pos++] = uPlane.bytes[uRowStart + col * uPixelStride]
            }
        }

        // 3. Сжимаем NV21 в JPEG
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        return ByteArrayOutputStream().use { out ->
            yuvImage.compressToJpeg(Rect(0, 0, width, height), quality, out)
            out.toByteArray()
        }
    }

    private fun nv21ToJpegBytes(nv21: ByteArray, width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        yuvImage.compressToJpeg(Rect(0, 0, width, height), 100, out)
        return out.toByteArray()
    }
    fun extractYuvBytes(rawFrame: ExternalFlashFrameProcessor.RawFrame): ByteArray {
        val width = rawFrame.width
        val height = rawFrame.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        val yPlane = rawFrame.planes[0]
        val uPlane = rawFrame.planes[1]
        val vPlane = rawFrame.planes[2]

        // 1. Копируем Y-плоскость
        var pos = 0
        if (yPlane.rowStride == width) {
            System.arraycopy(yPlane.bytes, 0, nv21, 0, ySize)
            pos = ySize
        } else {
            for (row in 0 until height) {
                System.arraycopy(yPlane.bytes, row * yPlane.rowStride, nv21, pos, width)
                pos += width
            }
        }

        // 2. Копируем U и V плоскости (в формате NV21: чередование V и U)
        val chromaHeight = height / 2
        val chromaWidth = width / 2
        val vRowStride = vPlane.rowStride
        val uRowStride = uPlane.rowStride
        val vPixelStride = vPlane.pixelStride
        val uPixelStride = uPlane.pixelStride

        for (row in 0 until chromaHeight) {
            val vRowStart = row * vRowStride
            val uRowStart = row * uRowStride
            for (col in 0 until chromaWidth) {
                nv21[pos++] = vPlane.bytes[vRowStart + col * vPixelStride]
                nv21[pos++] = uPlane.bytes[uRowStart + col * uPixelStride]
            }
        }

        return nv21
    }
    fun extractYuvBytes(image: Image): ByteArray {
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        try {
            val yPlane = image.planes[0]
            val uPlane = image.planes[1]
            val vPlane = image.planes[2]

            val yBuffer = yPlane.buffer.duplicate()
            val uBuffer = uPlane.buffer.duplicate()
            val vBuffer = vPlane.buffer.duplicate()

            yBuffer.rewind()
            uBuffer.rewind()
            vBuffer.rewind()

            val yRowStride = yPlane.rowStride
            val yPixelStride = yPlane.pixelStride

            var pos = 0
            if (yPixelStride == 1 && yRowStride == width) {
                val copySize = minOf(ySize, yBuffer.remaining())
                yBuffer.get(nv21, 0, copySize)
                pos = ySize
            } else {
                for (row in 0 until height) {
                    val rowStart = row * yRowStride
                    if (rowStart < yBuffer.limit()) {
                        yBuffer.position(rowStart)
                        val bytesToRead = minOf(width, yBuffer.remaining())
                        if (bytesToRead > 0) {
                            yBuffer.get(nv21, pos, bytesToRead)
                        }
                    }
                    pos += width
                }
            }

            val uBytes = ByteArray(uBuffer.remaining())
            uBuffer.get(uBytes)

            val vBytes = ByteArray(vBuffer.remaining())
            vBuffer.get(vBytes)

            val uvHeight = height / 2
            val uvWidth = width / 2

            val vRowStride = vPlane.rowStride
            val vPixelStride = vPlane.pixelStride
            val uRowStride = uPlane.rowStride
            val uPixelStride = uPlane.pixelStride

            for (row in 0 until uvHeight) {
                val vRowStart = row * vRowStride
                val uRowStart = row * uRowStride
                for (col in 0 until uvWidth) {
                    val vIndex = vRowStart + col * vPixelStride
                    val uIndex = uRowStart + col * uPixelStride

                    val vVal = if (vIndex in vBytes.indices) vBytes[vIndex] else 0
                    val uVal = if (uIndex in uBytes.indices) uBytes[uIndex] else 0

                    nv21[pos++] = vVal
                    nv21[pos++] = uVal
                }
            }
        } catch (e: Exception) {
            Log.e("CameraMapper", "Error extracting YUV bytes safely: ${e.message}", e)
        }
        return nv21
    }

    fun rawFrameToFastPreviewJpeg(rawFrame: ExternalFlashFrameProcessor.RawFrame): ByteArray {
        val sample = 4
        val width = rawFrame.width / sample
        val height = rawFrame.height / sample
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        val yPlane = rawFrame.planes[0]
        val uPlane = rawFrame.planes[1]
        val vPlane = rawFrame.planes[2]

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride

        var pos = 0
        for (row in 0 until height) {
            val srcRow = row * sample
            val rowOffset = srcRow * yRowStride
            for (col in 0 until width) {
                val srcCol = col * sample
                val index = rowOffset + srcCol * yPixelStride
                nv21[pos++] = yPlane.bytes[index]
            }
        }

        val chromaHeight = height / 2
        val chromaWidth = width / 2
        val vRowStride = vPlane.rowStride
        val uRowStride = uPlane.rowStride
        val vPixelStride = vPlane.pixelStride
        val uPixelStride = uPlane.pixelStride

        for (row in 0 until chromaHeight) {
            val srcRow = row * sample
            val vRowStart = srcRow * vRowStride
            val uRowStart = srcRow * uRowStride
            for (col in 0 until chromaWidth) {
                val srcCol = col * sample
                nv21[pos++] = vPlane.bytes[vRowStart + srcCol * vPixelStride]
                nv21[pos++] = uPlane.bytes[uRowStart + srcCol * uPixelStride]
            }
        }

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        return ByteArrayOutputStream().use { out ->
            yuvImage.compressToJpeg(Rect(0, 0, width, height), 70, out)
            out.toByteArray()
        }
    }
}
