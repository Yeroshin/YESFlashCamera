package com.yes.camera.domain.repository

import android.graphics.Bitmap
import android.net.Uri
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import kotlinx.coroutines.flow.StateFlow

interface ImageStorageRepository {
    suspend fun saveCapturedPhoto(photoData: CapturedPhotoData): Uri?
    suspend fun saveCapturedPhoto(frame: AbstractFrame, characteristics: Characteristics): Uri?
    fun generateNextFileName(savePath: String): String
    fun subscribePreviewBitmap(): StateFlow<Bitmap?>
}
