package com.yes.update.presentation.model

import com.yes.update.domain.model.UpdateType

data class UpdateUI(
    val updateAvailable: Boolean,
    val updateType: UpdateType,
    val stalenessDays: Int?,
    val availableVersionCode: Int,
    val appUpdateInfo: Any?
)
