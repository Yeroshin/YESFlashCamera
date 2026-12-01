package com.yes.update.presentation.mapper

import com.yes.update.domain.model.UpdateInfoModel
import com.yes.update.presentation.model.UpdateUI

class MapperUI {
    fun map(updateInfo: UpdateInfoModel): UpdateUI {
        return UpdateUI(
            updateAvailable = updateInfo.updateAvailable,
            updateType = updateInfo.updateType,
            stalenessDays = updateInfo.stalenessDays,
            availableVersionCode = updateInfo.availableVersionCode,
            appUpdateInfo = updateInfo.appUpdateInfo
        )
    }
}
