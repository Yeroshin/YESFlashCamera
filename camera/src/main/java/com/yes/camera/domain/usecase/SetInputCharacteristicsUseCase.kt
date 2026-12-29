package com.yes.camera.domain.usecase

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.data.mapper.CameraSettingsMapper
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.domain.model.CapturedPhotoData
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.AbstractFrame
import com.yes.camera.presentation.contract.CaptureTimingTracker
import com.yes.shared.domain.UseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicBoolean

@SuppressLint("NewApi")
class SetInputCharacteristicsUseCase(
    dispatcher: CoroutineDispatcher,
    private val cameraRepository: CameraRepository,
    private val settingsRepository: SettingsRepository,
    private val imageStorageRepository: ImageStorageRepository,
    private val locationRepository: LocationRepository,
    private val externalFlashDetectionHandler: ExternalFlashDetectionHandler,
    private val cameraMapper: CameraMapper = CameraMapper(),
    private val cameraSettingsMapper: CameraSettingsMapper = CameraSettingsMapper()
) : UseCase<SetInputCharacteristicsUseCase.Params, Unit>(dispatcher) {

    private val LOG_TAG = "TIMING_CAPTURE"

    override suspend fun run(params: Params) {
        if (params.characteristics.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsed = if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
            Log.d(
                LOG_TAG,
                "[+$elapsed ms] 02. SetInputCharacteristicsUC: starting preview capture request"
            )
        }
        cameraRepository.startPreviewCaptureRequest(params.characteristics)

        val ucStartTime = System.currentTimeMillis()
        if (params.characteristics.isCaptureRequested) {
            val clickTime = CaptureTimingTracker.captureClickTime
            val elapsedFromClick = if (clickTime > 0) ucStartTime - clickTime else 0
            Log.d(
                LOG_TAG,
                "[+$elapsedFromClick ms] 03. SetInputCharacteristicsUC.run: starting capture flow"
            )

            val effectiveCharacteristics = params.characteristics

            try {
                if (effectiveCharacteristics.externalFlash) {
                    externalFlashDetectionHandler.handleExternalFlash(effectiveCharacteristics)
                } else {
                    val subStartFromClick =
                        if (clickTime > 0) System.currentTimeMillis() - clickTime else 0
                    Log.d(
                        LOG_TAG,
                        "[+$subStartFromClick ms] 05. SetInputCharacteristicsUC: taking capture frame from camera repository..."
                    )

                    val frame = cameraRepository.subscribeFrameStream().first()
                    val subWaitEnd = System.currentTimeMillis()
                    val recvFromClick = if (clickTime > 0) subWaitEnd - clickTime else 0
                    Log.d(
                        LOG_TAG,
                        "[+$recvFromClick ms] 07. SetInputCharacteristicsUC: capture frame received from camera repository!"
                    )

                    val saveStart = System.currentTimeMillis()
                    val savedUri = imageStorageRepository.saveCapturedPhoto(frame, effectiveCharacteristics)
                    val saveEnd = System.currentTimeMillis()
                    val saveFromClick = if (clickTime > 0) saveEnd - clickTime else 0
                    Log.d(
                        LOG_TAG,
                        "[+$saveFromClick ms (saveCapturedPhoto took ${saveEnd - saveStart}ms)] 14. SetInputCharacteristicsUC: saveCapturedPhoto completed!"
                    )

                    if (savedUri != null) {
                        val currentBitmap = cameraRepository.subscribeCameraSettings().value?.capturedBitmap
                        if (currentBitmap != null) {
                            cameraRepository.setCapturedBitmap(currentBitmap, savedUri.toString())
                        }
                    }
                    cameraRepository.removeRenderTargets()
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Error in capture flow subscription: ${e.message}", e)
            }
        } else {
            settingsRepository.setSettings(
                cameraSettingsMapper.mapToData(
                    params.characteristics.copy(
                        isCaptureRequested = false
                    )
                )
            )
        }
    }

    data class Params(
        val characteristics: Characteristics
    )
}
