package com.yes.camera.data.mapper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.util.Log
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

    private fun nv21ToJpegBytes(nv21: ByteArray, width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        yuvImage.compressToJpeg(Rect(0, 0, width, height), 100, out)
        return out.toByteArray()
    }

    fun extractYuvBytes(image: Image): ByteArray {
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        try {
            val yBuffer = image.planes[0].buffer
            val uBuffer = image.planes[1].buffer
            val vBuffer = image.planes[2].buffer

            yBuffer.rewind()
            uBuffer.rewind()
            vBuffer.rewind()

            val yRowStride = image.planes[0].rowStride
            val yPixelStride = image.planes[0].pixelStride

            var pos = 0
            for (row in 0 until height) {
                val rowLength = minOf(width, yBuffer.remaining())
                if (rowLength <= 0) break
                for (col in 0 until rowLength) {
                    val yIndex = row * yRowStride + col * yPixelStride
                    if (yIndex < yBuffer.capacity()) {
                        nv21[pos++] = yBuffer.get(yIndex)
                    } else {
                        nv21[pos++] = 0
                    }
                }
            }

            val uvHeight = height / 2
            val uvWidth = width / 2

            val vRowStride = image.planes[2].rowStride
            val vPixelStride = image.planes[2].pixelStride
            val uRowStride = image.planes[1].rowStride
            val uPixelStride = image.planes[1].pixelStride

            for (row in 0 until uvHeight) {
                for (col in 0 until uvWidth) {
                    val uIndex = row * uRowStride + col * uPixelStride
                    val vIndex = row * vRowStride + col * vPixelStride

                    val vVal = if (vIndex < vBuffer.capacity()) vBuffer.get(vIndex) else 0
                    val uVal = if (uIndex < uBuffer.capacity()) uBuffer.get(uIndex) else 0

                    nv21[pos++] = vVal
                    nv21[pos++] = uVal
                }
            }
        } catch (e: Exception) {
            Log.e("CameraMapper", "Error extracting YUV bytes safely: ${e.message}", e)
        }
        return nv21
    }
}
