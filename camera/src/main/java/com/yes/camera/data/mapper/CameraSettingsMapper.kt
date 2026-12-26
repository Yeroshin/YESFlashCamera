package com.yes.camera.data.mapper

import com.yes.camera.data.model.CameraSettingsData
import com.yes.camera.domain.model.Characteristics

class CameraSettingsMapper {

    fun mapToDomain(data: CameraSettingsData): Characteristics {
        return Characteristics(
            backCamera = data.backCamera,
            isoValue = data.isoValue,
            shutterValue = data.shutterValue,
            wbValue = data.wbValue,
            wbMode = data.wbMode,
            focusValue = data.focusValue,
            focusMode = data.focusMode,
            touchPoint = data.touchPoint,
            fullscreen = data.fullscreen,
            resolution = data.resolution,
            imgFormat = data.imgFormat,
            supportsRaw = data.supportsRaw,
            gridEnabled = data.gridEnabled,
            saveLocation = data.saveLocation,
            externalFlash = data.externalFlash,
            externalFlashPower = data.externalFlashPower,
            histogramEnabled = data.histogramEnabled,
            filePath = data.filePath
        )
    }

    fun mapToData(characteristics: Characteristics): CameraSettingsData {
        return CameraSettingsData(
            backCamera = characteristics.backCamera ?: true,
            isoValue = characteristics.isoValue,
            shutterValue = characteristics.shutterValue,
            wbValue = characteristics.wbValue,
            wbMode = characteristics.wbMode,
            focusValue = characteristics.focusValue,
            focusMode = characteristics.focusMode,
            touchPoint = characteristics.touchPoint,
            fullscreen = characteristics.fullscreen ?: false,
            resolution = characteristics.resolution,
            imgFormat = characteristics.imgFormat,
            supportsRaw = characteristics.supportsRaw,
            gridEnabled = characteristics.gridEnabled,
            saveLocation = characteristics.saveLocation,
            externalFlash = characteristics.externalFlash,
            externalFlashPower = characteristics.externalFlashPower,
            histogramEnabled = characteristics.histogramEnabled,
            filePath = characteristics.filePath
        )
    }
}
