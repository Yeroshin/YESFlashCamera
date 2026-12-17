package com.yes.camera.domain.model

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.TotalCaptureResult
import android.location.Location
import com.yes.shared.domain.ImgFormat

data class CapturedPhotoData(
    val jpegBytes: ByteArray?,
    val yuvBytes: ByteArray?,
    val rawBytes: ByteArray?,
    val rawWidth: Int,
    val rawHeight: Int,
    val captureResult: TotalCaptureResult?,
    val cameraCharacteristics: CameraCharacteristics?,
    val savePath: String,
    val imageFormat: ImgFormat,
    val saveLocation: Boolean,
    val location: Location?,
    val jpegOrientation: Int,
    val exifOrientation: Int,
    val isExternalFlash: Boolean = false,
    val isSubscribed: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CapturedPhotoData

        if (jpegBytes != null) {
            if (other.jpegBytes == null) return false
            if (!jpegBytes.contentEquals(other.jpegBytes)) return false
        } else if (other.jpegBytes != null) return false

        if (yuvBytes != null) {
            if (other.yuvBytes == null) return false
            if (!yuvBytes.contentEquals(other.yuvBytes)) return false
        } else if (other.yuvBytes != null) return false

        if (rawBytes != null) {
            if (other.rawBytes == null) return false
            if (!rawBytes.contentEquals(other.rawBytes)) return false
        } else if (other.rawBytes != null) return false

        if (rawWidth != other.rawWidth) return false
        if (rawHeight != other.rawHeight) return false
        if (captureResult != other.captureResult) return false
        if (cameraCharacteristics != other.cameraCharacteristics) return false
        if (savePath != other.savePath) return false
        if (imageFormat != other.imageFormat) return false
        if (saveLocation != other.saveLocation) return false
        if (location != other.location) return false
        if (jpegOrientation != other.jpegOrientation) return false
        if (exifOrientation != other.exifOrientation) return false
        if (isExternalFlash != other.isExternalFlash) return false
        if (isSubscribed != other.isSubscribed) return false

        return true
    }

    override fun hashCode(): Int {
        var result = jpegBytes?.contentHashCode() ?: 0
        result = 31 * result + (yuvBytes?.contentHashCode() ?: 0)
        result = 31 * result + (rawBytes?.contentHashCode() ?: 0)
        result = 31 * result + rawWidth
        result = 31 * result + rawHeight
        result = 31 * result + (captureResult?.hashCode() ?: 0)
        result = 31 * result + (cameraCharacteristics?.hashCode() ?: 0)
        result = 31 * result + savePath.hashCode()
        result = 31 * result + imageFormat.hashCode()
        result = 31 * result + saveLocation.hashCode()
        result = 31 * result + (location?.hashCode() ?: 0)
        result = 31 * result + jpegOrientation
        result = 31 * result + exifOrientation
        result = 31 * result + isExternalFlash.hashCode()
        result = 31 * result + isSubscribed.hashCode()
        return result
    }
}
