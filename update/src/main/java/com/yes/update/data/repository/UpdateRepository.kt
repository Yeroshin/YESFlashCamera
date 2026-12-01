package com.yes.update.data.repository

import android.app.Activity
import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.yes.update.domain.model.UpdateInfoModel
import com.yes.update.domain.model.UpdateType
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class UpdateRepository(
    private val context: Context
) {
    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(context)

    suspend fun checkForUpdate(): UpdateInfoModel = suspendCancellableCoroutine { continuation ->
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { appUpdateInfo ->
                val isUpdateAvailable = appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                val stalenessDays = appUpdateInfo.clientVersionStalenessDays()
                val availableVersionCode = appUpdateInfo.availableVersionCode()

                val updateType = if (!isUpdateAvailable) {
                    UpdateType.NONE
                } else {
                    val days = stalenessDays ?: 0
                    if (days >= 7) {
                        UpdateType.IMMEDIATE
                    } else {
                        UpdateType.FLEXIBLE
                    }
                }

                continuation.resume(
                    UpdateInfoModel(
                        updateAvailable = isUpdateAvailable,
                        updateType = updateType,
                        stalenessDays = stalenessDays,
                        availableVersionCode = availableVersionCode,
                        appUpdateInfo = appUpdateInfo
                    )
                )
            }
            .addOnFailureListener { exception ->
                continuation.resumeWithException(exception)
            }
    }

    fun startUpdate(activity: Activity, appUpdateInfo: Any, updateType: UpdateType): Boolean {
        return try {
            val info = appUpdateInfo as? com.google.android.play.core.appupdate.AppUpdateInfo ?: return false
            val type = if (updateType == UpdateType.IMMEDIATE) AppUpdateType.IMMEDIATE else AppUpdateType.FLEXIBLE
            appUpdateManager.startUpdateFlowForResult(
                info,
                type,
                activity,
                1001
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    fun completeFlexibleUpdate() {
        try {
            appUpdateManager.completeUpdate()
        } catch (_: Exception) {
        }
    }
}
