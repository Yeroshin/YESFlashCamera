package com.yes.camera.domain.repository

import android.net.Uri
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics

interface ImageStorageRepository {
    suspend fun saveCapturedPhoto(photoData: CapturedPhotoData): Uri?
    suspend fun saveCapturedPhoto(frame: AbstractFrame, characteristics: Characteristics): Uri?
    fun generateNextFileName(savePath: String): String
}
