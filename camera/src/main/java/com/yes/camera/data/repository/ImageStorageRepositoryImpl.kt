package com.yes.camera.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.location.Location
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.RawFrame
import com.yes.camera.data.model.ImageFrame
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.shared.domain.ImgFormat
import com.yes.shared.utils.CameraThreadManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

class ImageStorageRepositoryImpl(
    private val context: Context,
    private val cameraThreadManager: CameraThreadManager
) : ImageStorageRepository {

    private val cameraMapper = CameraMapper()
    private val previewBitmapFlow = MutableStateFlow<Bitmap?>(null)

    override fun subscribePreviewBitmap(): StateFlow<Bitmap?> = previewBitmapFlow.asStateFlow()

    override suspend fun saveCapturedPhoto(frame: AbstractFrame, characteristics: Characteristics): Uri? {
        val rawFrame = when (frame) {
            is ImageFrame -> {
                try {
                    RawFrame.createSnapshot(frame.image)
                } finally {
                    frame.closeSafely()
                }
            }
            is RawFrame -> frame
            else -> throw IllegalArgumentException("Unsupported frame type: ${frame.javaClass}")
        }

        val width = rawFrame.width
        val height = rawFrame.height
        val yuvBytes = cameraMapper.extractYuvBytes(rawFrame)
        val jpegBytes = cameraMapper.convertYuvBytesToJpeg(yuvBytes, width, height)

        val savePath = characteristics.filePath.ifEmpty { "/DCIM/Camera" }
        val imageFormat = characteristics.imgFormat
        val saveLocation = characteristics.saveLocation
        val jpegOrientation = characteristics.sensorOrientation
        val exifOrientation = when (jpegOrientation) {
            90 -> ExifInterface.ORIENTATION_ROTATE_90
            180 -> ExifInterface.ORIENTATION_ROTATE_180
            270 -> ExifInterface.ORIENTATION_ROTATE_270
            else -> ExifInterface.ORIENTATION_NORMAL
        }

        val photoData = CapturedPhotoData(
            jpegBytes = jpegBytes,
            yuvBytes = yuvBytes,
            rawBytes = null,
            rawWidth = width,
            rawHeight = height,
            captureResult = null,
            cameraCharacteristics = null,
            savePath = savePath,
            imageFormat = imageFormat,
            saveLocation = saveLocation,
            location = null,
            jpegOrientation = jpegOrientation,
            exifOrientation = exifOrientation,
            isSubscribed = characteristics.isSubscribed
        )

        return saveCapturedPhoto(photoData)
    }

    override suspend fun saveCapturedPhoto(photoData: CapturedPhotoData): Uri? {
        val saveStart = System.currentTimeMillis()
        Log.d("TIMING_CAPTURE", "[T=$saveStart] 11. ImageStorageRepo: saveCapturedPhoto started (isSubscribed=${photoData.isSubscribed})")

        val jpegBytes = photoData.jpegBytes
        val yuvBytes = photoData.yuvBytes
        val rawWidth = photoData.rawWidth
        val rawHeight = photoData.rawHeight

        // 1. Always emit preview bitmap so UI updates immediately
        val bitmap = if (jpegBytes != null) {
            try {
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, options)
            } catch (_: Exception) {
                null
            }
        } else if (yuvBytes != null && rawWidth > 0 && rawHeight > 0) {
            cameraMapper.convertYuvBytesToFastPreviewBitmap(yuvBytes, rawWidth, rawHeight)
        } else null

        if (bitmap != null) {
            previewBitmapFlow.value = bitmap
        }

        // 2. If not subscribed, skip saving to disk but preview is already emitted
        if (!photoData.isSubscribed) {
            Log.d("TIMING_CAPTURE", "ImageStorageRepo: Skipping disk save because isSubscribed is false")
            return null
        }

        val savePath = photoData.savePath.ifEmpty { "/DCIM/Camera" }
        val imageFormat = photoData.imageFormat

        val supportsRaw = photoData.cameraCharacteristics?.let { chars ->
            val capabilities = try {
                chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            } catch (_: Exception) { null }
            capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        } ?: false

        val needRaw = supportsRaw && (imageFormat == ImgFormat.DNG || imageFormat == ImgFormat.JPEGDNG)

        val capResult = photoData.captureResult
        val cameraCharacteristics = photoData.cameraCharacteristics
        val location = photoData.location
        val exifOrientation = photoData.exifOrientation

        var savedUri: Uri? = null

        try {
            val rawBytes = photoData.rawBytes
            if (needRaw && rawBytes == null) {
                Log.d("TIMING_CAPTURE", "[+${System.currentTimeMillis() - saveStart}ms] ImageStorageRepo: rawBytes is null for RAW format request")
            }
            val nameGenStart = System.currentTimeMillis()
            val baseFileName = generateNextFileName(savePath)
            val nameGenEnd = System.currentTimeMillis()
            Log.d("TIMING_CAPTURE", "[+${nameGenEnd - saveStart}ms (nameGen took ${nameGenEnd - nameGenStart}ms)] 12. ImageStorageRepo: generated file name '$baseFileName'")

            when (imageFormat) {
                ImgFormat.JPEG -> {
                    if (jpegBytes != null) {
                        val writeStart = System.currentTimeMillis()
                        savedUri = saveBytes(context, jpegBytes, baseFileName, savePath, location, exifOrientation)
                        val writeEnd = System.currentTimeMillis()
                        Log.d("TIMING_CAPTURE", "[+${writeEnd - saveStart}ms (JPEG write took ${writeEnd - writeStart}ms)] 13. ImageStorageRepo: saved JPEG bytes to disk!")
                    }
                }

                ImgFormat.DNG -> {
                    if (rawBytes != null && capResult != null && cameraCharacteristics != null) {
                        val writeStart = System.currentTimeMillis()
                        savedUri = saveDngBytes(
                            context,
                            cameraCharacteristics,
                            capResult,
                            rawBytes,
                            rawWidth,
                            rawHeight,
                            baseFileName,
                            savePath,
                            location,
                            exifOrientation
                        )
                        val writeEnd = System.currentTimeMillis()
                        Log.d("TIMING_CAPTURE", "[+${writeEnd - saveStart}ms (DNG write took ${writeEnd - writeStart}ms)] 13. ImageStorageRepo: saved DNG bytes to disk!")
                    }
                }

                ImgFormat.JPEGDNG -> {
                    if (jpegBytes != null) {
                        val writeStart = System.currentTimeMillis()
                        savedUri = saveBytes(context, jpegBytes, baseFileName, savePath, location, exifOrientation)
                        val writeEnd = System.currentTimeMillis()
                        Log.d("TIMING_CAPTURE", "[+${writeEnd - saveStart}ms (JPEG write took ${writeEnd - writeStart}ms)] 13a. ImageStorageRepo: saved JPEG bytes to disk!")
                    }
                    if (rawBytes != null && capResult != null && cameraCharacteristics != null) {
                        val writeStart = System.currentTimeMillis()
                        val dngUri = saveDngBytes(
                            context,
                            cameraCharacteristics,
                            capResult,
                            rawBytes,
                            rawWidth,
                            rawHeight,
                            baseFileName,
                            savePath,
                            location,
                            exifOrientation
                        )
                        if (savedUri == null) savedUri = dngUri
                        val writeEnd = System.currentTimeMillis()
                        Log.d("TIMING_CAPTURE", "[+${writeEnd - saveStart}ms (DNG write took ${writeEnd - writeStart}ms)] 13b. ImageStorageRepo: saved DNG bytes to disk!")
                    }
                }
            }
            Log.d("TIMING_CAPTURE", "[+${System.currentTimeMillis() - saveStart}ms] ImageStorageRepo: TOTAL saveCapturedPhoto completed for $baseFileName (uri=$savedUri)")
        } catch (e: Exception) {
            Log.e("TIMING_CAPTURE", "Error saving captured frame: ${e.message}", e)
        }

        return savedUri
    }

    override fun generateNextFileName(savePath: String): String {
        synchronized(this) {
            val prefs = context.getSharedPreferences("camera_file_prefs", Context.MODE_PRIVATE)
            var currentNumber = prefs.getInt("last_file_number", -1)

            if (currentNumber == -1) {
                currentNumber = computeMaxNumberFromStorage(savePath)
            } else {
                currentNumber++
            }

            prefs.edit().putInt("last_file_number", currentNumber).apply()
            return String.format(Locale.US, "IMG_%04d", currentNumber)
        }
    }

    private fun computeMaxNumberFromStorage(savePath: String): Int {
        val existingNumbers = mutableSetOf<Int>()
        val pattern = Regex("^IMG_(\\d+)(?:\\..*)?$", RegexOption.IGNORE_CASE)

        fun parseFileName(name: String?) {
            if (name != null) {
                val match = pattern.find(name)
                if (match != null) {
                    match.groupValues[1].toIntOrNull()?.let { existingNumbers.add(it) }
                }
            }
        }

        try {
            if (savePath.startsWith("content://")) {
                try {
                    val uri = Uri.parse(savePath)
                    val docFile = DocumentFile.fromTreeUri(context, uri)
                    if (docFile != null && docFile.isDirectory) {
                        for (file in docFile.listFiles()) {
                            parseFileName(file.name)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ImageStorageRepo", "Error reading DocumentFile for file naming: ${e.message}")
                }
            }

            val relativePath = getRelativePath(savePath)
            val projection = arrayOf(MediaStore.Images.Media.DISPLAY_NAME)

            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} = ?"
            val selectionArgs = arrayOf(relativePath)
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (nameCol != -1) {
                        parseFileName(cursor.getString(nameCol))
                    }
                }
            }

            val selectionLike = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            val selectionArgsLike = arrayOf("%$relativePath%")
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selectionLike,
                selectionArgsLike,
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (nameCol != -1) {
                        parseFileName(cursor.getString(nameCol))
                    }
                }
            }

            val targetDir = when {
                savePath.startsWith("/storage/") || savePath.startsWith("/sdcard/") -> File(savePath)
                else -> File(Environment.getExternalStorageDirectory(), relativePath)
            }
            if (targetDir.exists() && targetDir.isDirectory) {
                targetDir.listFiles()?.forEach { file ->
                    parseFileName(file.name)
                }
            }
        } catch (e: Exception) {
            Log.e("ImageStorageRepo", "Error generating next file name: ${e.message}")
        }

        return existingNumbers.maxOrNull() ?: 0
    }

    private fun saveBytes(
        context: Context,
        bytes: ByteArray,
        name: String,
        savePath: String = "DCIM/FlashCamera",
        location: Location? = null,
        exifOrientation: Int? = null
    ): Uri? {
        try {
            var targetUri: Uri? = null
            if (savePath.startsWith("content://")) {
                try {
                    val uri = Uri.parse(savePath)
                    val docFile = DocumentFile.fromTreeUri(context, uri)
                    if (docFile != null && docFile.canWrite()) {
                        val newFile = docFile.createFile("image/jpeg", "$name.jpg")
                        if (newFile != null) {
                            targetUri = newFile.uri
                            context.contentResolver.openOutputStream(newFile.uri)
                                ?.use { it.write(bytes) }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ImageStorageRepo", "TreeUri save bytes error: ${e.message}")
                }
            }
            if (targetUri == null) {
                val relativePath = getRelativePath(savePath)
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                }
                targetUri = context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values
                )
                targetUri?.let { uri ->
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }
            }

            if ((location != null || exifOrientation != null) && targetUri != null) {
                try {
                    context.contentResolver.openFileDescriptor(targetUri, "rw")?.use { pfd ->
                        val exif = ExifInterface(pfd.fileDescriptor)
                        if (location != null) {
                            exif.setGpsInfo(location)
                        }
                        if (exifOrientation != null) {
                            exif.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation.toString())
                        }
                        exif.saveAttributes()
                    }
                } catch (e: Exception) {
                    Log.e("ImageStorageRepo", "Failed to write EXIF metadata: ${e.message}")
                }
            }
            return targetUri
        } catch (e: Exception) {
            Log.e("ImageStorageRepo", "Save bytes error: ${e.message}")
            return null
        }
    }

    private fun saveDngBytes(
        context: Context,
        cameraCharacteristics: CameraCharacteristics,
        captureResult: TotalCaptureResult,
        rawBytes: ByteArray,
        width: Int,
        height: Int,
        name: String,
        savePath: String = "DCIM/FlashCamera",
        location: Location? = null,
        exifOrientation: Int? = null
    ): Uri? {
        try {
            val dngCreator = DngCreator(cameraCharacteristics, captureResult)
            if (location != null) {
                dngCreator.setLocation(location)
            }
            if (exifOrientation != null) {
                dngCreator.setOrientation(exifOrientation)
            }
            val byteBuffer = ByteBuffer.wrap(rawBytes)
            val size = Size(width, height)

            if (savePath.startsWith("content://")) {
                try {
                    val uri = Uri.parse(savePath)
                    val docFile = DocumentFile.fromTreeUri(context, uri)
                    if (docFile != null && docFile.canWrite()) {
                        val newFile = docFile.createFile("image/x-adobe-dng", "$name.dng")
                        if (newFile != null) {
                            context.contentResolver.openOutputStream(newFile.uri)
                                ?.use { outputStream ->
                                    dngCreator.writeByteBuffer(outputStream, size, byteBuffer, 0L)
                                }
                            return newFile.uri
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ImageStorageRepo", "TreeUri save DNG bytes error: ${e.message}")
                }
            }
            val relativePath = getRelativePath(savePath)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$name.dng")
                put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            }
            val targetUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            targetUri?.let { uri ->
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    dngCreator.writeByteBuffer(outputStream, size, byteBuffer, 0L)
                }
            }
            return targetUri
        } catch (e: Exception) {
            Log.e("ImageStorageRepo", "Save DNG bytes error: ${e.message}")
            return null
        }
    }

    private fun getRelativePath(savePath: String): String {
        val cleanPath = savePath.trim()

        if (cleanPath.startsWith("content://")) {
            val decoded = try {
                Uri.decode(cleanPath)
            } catch (_: Exception) {
                cleanPath
            }
            if (decoded.contains("tree/")) {
                val treePart = decoded.substringAfter("tree/")
                val parts = treePart.split(":")
                if (parts.size >= 2) {
                    val pathPart = if (parts.size > 2) {
                        parts.subList(2, parts.size).joinToString(":")
                    } else {
                        parts[1]
                    }
                    if (pathPart.isNotEmpty() && !pathPart.startsWith("content")) {
                        return pathPart.trim('/')
                    }
                }
            }
            val primaryIdx = decoded.indexOf("primary:")
            if (primaryIdx != -1) {
                return decoded.substring(primaryIdx + 8).trim('/')
            }
        }

        val externalStoragePath = Environment.getExternalStorageDirectory().absolutePath
        if (cleanPath.startsWith(externalStoragePath)) {
            val relative = cleanPath.removePrefix(externalStoragePath).removePrefix("/")
            if (relative.isNotEmpty()) return relative
        }
        if (cleanPath.startsWith("/storage/") || cleanPath.startsWith("/sdcard/")) {
            val dcimIndex = cleanPath.indexOf("DCIM/")
            val picturesIndex = cleanPath.indexOf("Pictures/")
            val index =
                if (dcimIndex != -1) dcimIndex else if (picturesIndex != -1) picturesIndex else -1
            if (index != -1) {
                return cleanPath.substring(index)
            }
        }
        return cleanPath.removePrefix("/").ifEmpty { "DCIM/FlashCamera" }
    }
}
