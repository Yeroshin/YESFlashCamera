package com.yes.camera.domain.repository

import android.net.Uri
import com.yes.camera.domain.model.CapturedPhotoData

interface ImageStorageRepository {
    suspend fun saveCapturedPhoto(photoData: CapturedPhotoData): Uri?
    fun generateNextFileName(savePath: String): String
}
