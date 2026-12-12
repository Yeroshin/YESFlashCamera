package com.yes.camera.data.repository

import com.yes.camera.domain.model.CapturedPhotoData

interface ImageStorageRepository {
    suspend fun saveCapturedPhoto(photoData: CapturedPhotoData)
    fun generateNextFileName(savePath: String): String
}
