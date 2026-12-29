package com.yes.camera.data.mapper

import com.yes.camera.data.model.CameraRepositorySettings
import com.yes.camera.domain.model.Characteristics

class CameraRepositorySettingsMapper {

    fun mapToDomain(settings: CameraRepositorySettings): Characteristics {
        return Characteristics(
            backCamera = settings.backCamera,
            sensorOrientation = settings.sensorOrientation,
            isoValue = settings.isoValue,
            isoRange = settings.isoRange,
            shutterValue = settings.shutterValue,
            shutterRange = settings.shutterRange,
            wbValue = settings.wbValue,
            wbMode = settings.wbMode,
            wbValueItems = settings.wbValueItems,
            wbModeItems = settings.wbModeItems,
            focusValue = settings.focusValue,
            focusMode = settings.focusMode,
            minFocusValue = settings.minFocusValue,
            maxFocusValue = settings.maxFocusValue,
            resolution = settings.resolution,
            resolutionItems = settings.resolutionItems,
            touchPoint = settings.touchPoint,
            fullscreen = settings.fullscreen,
            imgFormat = settings.imgFormat,
            filePath = settings.filePath,
            actualIso = settings.actualIso,
            actualShutter = settings.actualShutter,
            actualFocusDistance = settings.actualFocusDistance,
            actualWbKelvin = settings.actualWbKelvin,
            isFocused = settings.isFocused,
            supportsRaw = settings.supportsRaw,
            isCaptureRequested = settings.isCaptureRequested,
            gridEnabled = settings.gridEnabled,
            saveLocation = settings.saveLocation,
            externalFlash = settings.externalFlash,
            externalFlashPower = settings.externalFlashPower,
            histogramEnabled = settings.histogramEnabled,
            flashEnabled = settings.flashEnabled,
            selfTimerEnabled = settings.selfTimerEnabled,
            isSubscribed = settings.isSubscribed
        )
    }

    fun mapToData(characteristics: Characteristics): CameraRepositorySettings {
        return CameraRepositorySettings(
            backCamera = characteristics.backCamera,
            sensorOrientation = characteristics.sensorOrientation,
            isoValue = characteristics.isoValue ?: characteristics.actualIso ?: 100,
            isoRange = characteristics.isoRange,
            shutterValue = characteristics.shutterValue ?: characteristics.actualShutter ?: 33_333_333L,
            shutterRange = characteristics.shutterRange,
            wbValue = characteristics.wbValue,
            wbMode = characteristics.wbMode,
            wbValueItems = characteristics.wbValueItems,
            wbModeItems = characteristics.wbModeItems,
            focusValue = characteristics.focusValue,
            focusMode = characteristics.focusMode,
            minFocusValue = characteristics.minFocusValue,
            maxFocusValue = characteristics.maxFocusValue,
            resolution = characteristics.resolution,
            resolutionItems = characteristics.resolutionItems,
            touchPoint = characteristics.touchPoint,
            fullscreen = characteristics.fullscreen,
            imgFormat = characteristics.imgFormat,
            filePath = characteristics.filePath,
            actualIso = characteristics.actualIso,
            actualShutter = characteristics.actualShutter,
            actualFocusDistance = characteristics.actualFocusDistance,
            actualWbKelvin = characteristics.actualWbKelvin,
            isFocused = characteristics.isFocused,
            supportsRaw = characteristics.supportsRaw,
            isCaptureRequested = characteristics.isCaptureRequested,
            gridEnabled = characteristics.gridEnabled,
            saveLocation = characteristics.saveLocation,
            externalFlash = characteristics.externalFlash,
            externalFlashPower = characteristics.externalFlashPower,
            histogramEnabled = characteristics.histogramEnabled,
            flashEnabled = characteristics.flashEnabled,
            selfTimerEnabled = characteristics.selfTimerEnabled,
            isSubscribed = characteristics.isSubscribed
        )
    }
}
