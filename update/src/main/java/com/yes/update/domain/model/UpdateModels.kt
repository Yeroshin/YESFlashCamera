package com.yes.update.domain.model

enum class UpdateType {
    FLEXIBLE,
    IMMEDIATE,
    NONE
}

data class UpdateInfoModel(
    val updateAvailable: Boolean,
    val updateType: UpdateType,
    val stalenessDays: Int?,
    val availableVersionCode: Int,
    val appUpdateInfo: Any? = null
)
