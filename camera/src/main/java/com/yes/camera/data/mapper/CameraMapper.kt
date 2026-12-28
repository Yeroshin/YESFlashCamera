package com.yes.camera.data.mapper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import com.yes.camera.domain.model.RawFrame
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

    fun convertYuvBytesToFastPreviewJpeg(
        yuvBytes: ByteArray,
        width: Int,
        height: Int,
        sample: Int = 4,
        quality: Int = 75
    ): ByteArray? {
        return try {
            if (width <= 0 || height <= 0 || yuvBytes.isEmpty()) return null
            val actualSample = maxOf(1, minOf(sample, minOf(width / 16, height / 16)))
            val newWidth = width / actualSample
            val newHeight = height / actualSample
            val ySize = newWidth * newHeight
            val uvSize = ySize / 2
            val nv21 = ByteArray(ySize + uvSize)

            var pos = 0
            val srcYSize = width * height
            for (row in 0 until newHeight) {
                val srcRow = row * actualSample
                val rowOffset = srcRow * width
                var srcCol = 0
                repeat(newWidth) {
                    val srcIdx = rowOffset + srcCol
                    nv21[pos++] = if (srcIdx in 0 until srcYSize && srcIdx in yuvBytes.indices) {
                        yuvBytes[srcIdx]
                    } else 0
                    srcCol += actualSample
                }
            }

            val chromaHeight = newHeight / 2
            val chromaWidth = newWidth / 2
            val uvSrcOffset = srcYSize
            for (row in 0 until chromaHeight) {
                val srcRow = row * actualSample
                val vRowStart = uvSrcOffset + srcRow * width
                var srcCol = 0
                repeat(chromaWidth) {
                    val srcIndex = vRowStart + srcCol * 2
                    if (srcIndex + 1 < yuvBytes.size) {
                        nv21[pos++] = yuvBytes[srcIndex]
                        nv21[pos++] = yuvBytes[srcIndex + 1]
                    } else {
                        nv21[pos++] = 0
                        nv21[pos++] = 0
                    }
                    srcCol += actualSample
                }
            }

            val yuvImage = YuvImage(nv21, ImageFormat.NV21, newWidth, newHeight, null)
            ByteArrayOutputStream().use { out ->
                yuvImage.compressToJpeg(Rect(0, 0, newWidth, newHeight), quality, out)
                out.toByteArray()
            }
        } catch (e: Exception) {
            Log.e("CameraMapper", "Error converting YUV bytes to fast preview JPEG: ${e.message}", e)
            null
        }
    }

    fun convertYuvToBitmap(image: Image): Bitmap? {
        val jpegBytes = convertYuvToJpeg(image) ?: return null
        return BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
    }

    fun convertYuvBytesToBitmap(yuvBytes: ByteArray, width: Int, height: Int): Bitmap? {
        return try {
            val jpegBytes = convertYuvBytesToJpeg(yuvBytes, width, height) ?: return null
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        } catch (e: Exception) {
            Log.e("CameraMapper", "Error converting YUV bytes to Bitmap: ${e.message}", e)
            null
        }
    }

    fun convertYuvBytesToFastPreviewBitmap(yuvBytes: ByteArray, width: Int, height: Int, sample: Int = 4): Bitmap? {
        return try {
            val jpegBytes = convertYuvBytesToFastPreviewJpeg(yuvBytes, width, height, sample) ?: return null
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        } catch (e: Exception) {
            Log.e("CameraMapper", "Error converting YUV bytes to fast preview Bitmap: ${e.message}", e)
            null
        }
    }


    fun rawFrameToJpegBytes(
        rawFrame: RawFrame,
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
        val hwBytes = encodeYuvToJpegWithHardware(nv21, width, height)
        if (hwBytes != null && hwBytes.isNotEmpty()) {
            return hwBytes
        }
        val out = ByteArrayOutputStream()
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        yuvImage.compressToJpeg(Rect(0, 0, width, height), 100, out)
        return out.toByteArray()
    }

    private fun encodeYuvToJpegWithHardware(nv21: ByteArray, width: Int, height: Int, quality: Int = 100): ByteArray? {
        return try {
            val format = MediaFormat.createVideoFormat("image/jpeg", width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)
                setInteger(MediaFormat.KEY_QUALITY, quality)
            }
            val codecName = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format) ?: return null
            val codec = MediaCodec.createByCodecName(codecName)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val inputBufferIndex = codec.dequeueInputBuffer(10000L)
            if (inputBufferIndex >= 0) {
                val inputBuffer = codec.getInputBuffer(inputBufferIndex)
                inputBuffer?.clear()
                inputBuffer?.put(nv21)
                codec.queueInputBuffer(inputBufferIndex, 0, nv21.size, System.nanoTime() / 1000, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }

            val bufferInfo = MediaCodec.BufferInfo()
            val outputStream = ByteArrayOutputStream()
            var isEos = false
            var attempts = 0
            while (!isEos && attempts < 20) {
                attempts++
                val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 10000L)
                if (outputBufferIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                    if (outputBuffer != null && bufferInfo.size > 0) {
                        val outData = ByteArray(bufferInfo.size)
                        outputBuffer.get(outData)
                        outputStream.write(outData)
                    }
                    codec.releaseOutputBuffer(outputBufferIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        isEos = true
                    }
                } else if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (outputStream.size() > 0) break
                }
            }
            codec.stop()
            codec.release()
            val result = outputStream.toByteArray()
            if (result.isNotEmpty()) result else null
        } catch (e: Exception) {
            Log.w("CameraMapper", "Hardware MediaCodec JPEG encoding unavailable, using YuvImage: ${e.message}")
            null
        }
    }
    fun extractYuvBytes(rawFrame: RawFrame): ByteArray {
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

    fun rawFrameToFastPreviewJpeg(rawFrame: RawFrame): ByteArray {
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

    fun rotateNv21(data: ByteArray, width: Int, height: Int, rotation: Int, backCamera: Boolean): Pair<ByteArray, Pair<Int, Int>> {
        val rot = (rotation % 360 + 360) % 360
        if (rot == 0 && backCamera) {
            return data to (width to height)
        }

        val outWidth = if (rot == 90 || rot == 270) height else width
        val outHeight = if (rot == 90 || rot == 270) width else height
        val ySize = width * height
        val uvSize = width * height / 2
        val output = ByteArray(ySize + uvSize)

        // Rotate Y plane
        for (y in 0 until height) {
            for (x in 0 until width) {
                val srcIdx = y * width + x
                val dstIdx = when (rot) {
                    90 -> x * outWidth + (height - 1 - y)
                    180 -> (height - 1 - y) * outWidth + (width - 1 - x)
                    270 -> (width - 1 - x) * outWidth + y
                    else -> y * width + x
                }
                val finalDstIdx = if (!backCamera) {
                    val dstX = dstIdx % outWidth
                    val dstY = dstIdx / outWidth
                    dstY * outWidth + (outWidth - 1 - dstX)
                } else {
                    dstIdx
                }
                if (srcIdx in data.indices && finalDstIdx in output.indices) {
                    output[finalDstIdx] = data[srcIdx]
                }
            }
        }

        // Rotate UV plane (NV21: V and U interleaved per chroma row of width bytes)
        val chromaWidth = width / 2
        val chromaHeight = height / 2
        val outChromaWidth = outWidth / 2
        val outChromaHeight = outHeight / 2

        for (y in 0 until chromaHeight) {
            for (x in 0 until chromaWidth) {
                val srcVIdx = ySize + y * width + x * 2
                val srcUIdx = srcVIdx + 1
                if (srcVIdx + 1 < data.size) {
                    val vVal = data[srcVIdx]
                    val uVal = data[srcUIdx]

                    val (dstChromaX, dstChromaY) = when (rot) {
                        90 -> (chromaHeight - 1 - y) to x
                        180 -> (chromaWidth - 1 - x) to (chromaHeight - 1 - y)
                        270 -> y to (chromaWidth - 1 - x)
                        else -> x to y
                    }

                    val finalDstChromaX = if (!backCamera) outChromaWidth - 1 - dstChromaX else dstChromaX
                    val finalDstChromaY = dstChromaY

                    val dstIdx = finalDstChromaY * outWidth + finalDstChromaX * 2
                    val dstVIdx = ySize + dstIdx
                    val dstUIdx = dstVIdx + 1

                    if (dstVIdx + 1 < output.size) {
                        output[dstVIdx] = vVal
                        output[dstUIdx] = uVal
                    }
                }
            }
        }

        return output to (outWidth to outHeight)
    }
}
