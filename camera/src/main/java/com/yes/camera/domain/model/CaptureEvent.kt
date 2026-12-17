package com.yes.camera.domain.model

import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.TotalCaptureResult

sealed interface CaptureEvent {
    data class FrameData(
        val luma: Double,
        val nv21Bytes: ByteArray,
        val width: Int,
        val height: Int
    ) : CaptureEvent {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as FrameData
            if (luma != other.luma) return false
            if (!nv21Bytes.contentEquals(other.nv21Bytes)) return false
            if (width != other.width) return false
            if (height != other.height) return false
            return true
        }

        override fun hashCode(): Int {
            var result = luma.hashCode()
            result = 31 * result + nv21Bytes.contentHashCode()
            result = 31 * result + width
            result = 31 * result + height
            return result
        }
    }
    data class Completed(val result: TotalCaptureResult) : CaptureEvent
    data class Failed(val failure: CaptureFailure) : CaptureEvent
}
