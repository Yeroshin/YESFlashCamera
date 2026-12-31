package com.yes.camera.data.repository

import android.hardware.camera2.CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
import android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_AUTO
import android.os.Environment
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.yes.camera.data.mapper.CameraSettingsMapper
import com.yes.camera.data.model.CameraSettingsData
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.BACKCAMERA
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.FILEPATH
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.FOCUSMODE
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.FOCUSVALUE
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.FULLSCREEN
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.ISOVALUE
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.RESOLUTIONS
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.RESOLUTIONVALUE
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.SHUTTERVALUE
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.TOUCHPOINT
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.WBMODE
import com.yes.camera.data.repository.SettingsRepository.PreferencesKeys.WBVALUE
import com.yes.camera.domain.model.Characteristics
import com.yes.camera.domain.model.DEFAULT_ISO_VALUES
import com.yes.camera.domain.model.DEFAULT_SHUTTER_SPEEDS
import com.yes.camera.domain.model.DEFAULT_WB_VALUES
import com.yes.shared.data.dataSource.SettingsDataSource
import com.yes.shared.domain.Dimensions
import com.yes.shared.domain.ImgFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SettingsRepository(
    private val settingsDataSource: SettingsDataSource,
    private val mapper: CameraSettingsMapper = CameraSettingsMapper()
) {
    object PreferencesKeys {
        val BACKCAMERA = booleanPreferencesKey("backCamera")
        val RESOLUTIONS = stringPreferencesKey("resolutionItems")
        val RESOLUTIONVALUE = stringPreferencesKey("resolutionValue")
        val ISOVALUE = intPreferencesKey("isoValue")
        val SHUTTERVALUE = longPreferencesKey("shutterValue")
        val WBVALUE = intPreferencesKey("wbValue")
        val WBMODE = intPreferencesKey("wbMode")
        val FOCUSVALUE = floatPreferencesKey("focusValue")
        val FOCUSMODE = intPreferencesKey("focusMode")
        val TOUCHPOINT = stringPreferencesKey("touchPoint")
        val FULLSCREEN = booleanPreferencesKey("fullScreen")
        val FILEPATH = stringPreferencesKey("filePath")
        val IMGFORMAT = stringPreferencesKey("imgFormat")
        val SUPPORTS_RAW = booleanPreferencesKey("supportsRaw")
        val GRID_ENABLED = booleanPreferencesKey("gridEnabled")
        val SAVE_LOCATION = booleanPreferencesKey("saveLocation")
        val EXTERNAL_FLASH = booleanPreferencesKey("externalFlash")
        val EXTERNAL_FLASH_POWER = intPreferencesKey("externalFlashPower")
        val HISTOGRAM_ENABLED = booleanPreferencesKey("histogramEnabled")
    }

    fun subscribeHistogramEnabled(): Flow<Boolean?> {
        return settingsDataSource.subscribe(PreferencesKeys.HISTOGRAM_ENABLED, true)
    }

    suspend fun getHistogramEnabled(): Boolean? {
        return settingsDataSource.subscribe(PreferencesKeys.HISTOGRAM_ENABLED, true).first()
    }

    suspend fun setHistogramEnabled(enabled: Boolean) {
        settingsDataSource.set(enabled, PreferencesKeys.HISTOGRAM_ENABLED)
    }

    fun subscribeExternalFlashPower(): Flow<Int?> {
        return settingsDataSource.subscribe(PreferencesKeys.EXTERNAL_FLASH_POWER, 24)
    }

    suspend fun getExternalFlashPower(): Int? {
        return settingsDataSource.subscribe(PreferencesKeys.EXTERNAL_FLASH_POWER, 24).first()
    }

    suspend fun setExternalFlashPower(power: Int) {
        settingsDataSource.set(power, PreferencesKeys.EXTERNAL_FLASH_POWER)
    }

    fun subscribeExternalFlash(): Flow<Boolean?> {
        return settingsDataSource.subscribe(PreferencesKeys.EXTERNAL_FLASH, false)
    }

    suspend fun getExternalFlash(): Boolean? {
        return settingsDataSource.subscribe(PreferencesKeys.EXTERNAL_FLASH, false).first()
    }

    suspend fun setExternalFlash(enabled: Boolean) {
        settingsDataSource.set(enabled, PreferencesKeys.EXTERNAL_FLASH)
    }

    fun subscribeSaveLocation(): Flow<Boolean?> {
        return settingsDataSource.subscribe(PreferencesKeys.SAVE_LOCATION, false)
    }

    suspend fun getSaveLocation(): Boolean? {
        return settingsDataSource.subscribe(PreferencesKeys.SAVE_LOCATION, false).first()
    }

    suspend fun setSaveLocation(enabled: Boolean) {
        settingsDataSource.set(enabled, PreferencesKeys.SAVE_LOCATION)
    }

    fun subscribeGridEnabled(): Flow<Boolean?> {
        return settingsDataSource.subscribe(PreferencesKeys.GRID_ENABLED, true)
    }

    suspend fun getGridEnabled(): Boolean? {
        return settingsDataSource.subscribe(PreferencesKeys.GRID_ENABLED, true).first()
    }

    suspend fun getSupportsRaw(): Boolean? {
        return settingsDataSource.subscribe(PreferencesKeys.SUPPORTS_RAW, null).first()
    }

    suspend fun setSupportsRaw(supportsRaw: Boolean) {
        settingsDataSource.set(supportsRaw, PreferencesKeys.SUPPORTS_RAW)
    }

    private val defaultDcimPath by lazy {
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM).absolutePath
    }

    suspend fun setSettings(settings: CameraSettingsData) {
        settingsDataSource.edit { preferences ->
            if (settings.isoValue != null) preferences[ISOVALUE] = settings.isoValue else preferences.remove(ISOVALUE)
            if (settings.shutterValue != null) preferences[SHUTTERVALUE] = settings.shutterValue else preferences.remove(SHUTTERVALUE)
            if (settings.wbValue != null) preferences[WBVALUE] = settings.wbValue else preferences.remove(WBVALUE)
            if (settings.wbMode != null) preferences[WBMODE] = settings.wbMode else preferences.remove(WBMODE)
            if (settings.focusValue != null) preferences[FOCUSVALUE] = settings.focusValue else preferences.remove(FOCUSVALUE)
            if (settings.focusMode != null) preferences[FOCUSMODE] = settings.focusMode else preferences.remove(FOCUSMODE)
            if (settings.touchPoint != null) {
                preferences[TOUCHPOINT] = settings.touchPoint.joinToString(",")
            } else {
                preferences.remove(TOUCHPOINT)
            }
        }
    }

    suspend fun getImgFormat(): ImgFormat {
        val formatStr = settingsDataSource.subscribe(PreferencesKeys.IMGFORMAT, "jpeg").first()
        return when (formatStr?.lowercase()) {
            "dng", "raw" -> ImgFormat.DNG
            "jpegdng", "jpeg_dng", "jpeg+dng", "jpegraw" -> ImgFormat.JPEGDNG
            else -> ImgFormat.JPEG
        }
    }

    fun subscribeImageFormat(): Flow<ImgFormat?> {
        return settingsDataSource.subscribe(PreferencesKeys.IMGFORMAT, "jpeg")
            .map {
                when (it?.lowercase()) {
                    "dng", "raw" -> ImgFormat.DNG
                    "jpegdng", "jpeg_dng", "jpeg+dng", "jpegraw" -> ImgFormat.JPEGDNG
                    else -> ImgFormat.JPEG
                }
            }
    }

    fun subscribeSupportsRaw(): Flow<Boolean?> {
        return settingsDataSource.subscribe(PreferencesKeys.SUPPORTS_RAW, null)
    }

    suspend fun getSettings(): CameraSettingsData {
        return CameraSettingsData(
            backCamera = getBackCamera() ?: true,
            isoValue = getIsoValue(),
            shutterValue = getShutterValue(),
            wbValue = getWbValue(),
            wbMode = getWbMode(),
            focusValue = getFocusValue(),
            focusMode = getFocusMode(),
            fullscreen = getFullScreen() ?: false,
            resolution = getResolutionValue() ?: Dimensions(0, 0),
            imgFormat = getImgFormat(),
            supportsRaw = getSupportsRaw() == true,
            gridEnabled = getGridEnabled() == true,
            saveLocation = getSaveLocation() == true,
            externalFlash = getExternalFlash() == true,
            externalFlashPower = getExternalFlashPower() ?: 24,
            histogramEnabled = getHistogramEnabled() == true,
            filePath = getFilePath() ?: defaultDcimPath
        )
    }

    fun subscribeSettingsData(): Flow<CameraSettingsData> {
        return settingsDataSource.subscribePreferences { prefs ->
            val formatStr = prefs[PreferencesKeys.IMGFORMAT] ?: "jpeg"
            val imgFormat = when (formatStr.lowercase()) {
                "dng", "raw" -> ImgFormat.DNG
                "jpegdng", "jpeg_dng", "jpeg+dng", "jpegraw" -> ImgFormat.JPEGDNG
                else -> ImgFormat.JPEG
            }
            val resStr = prefs[RESOLUTIONVALUE]
            val resolution = resStr?.split("x")
                ?.takeIf { it.size == 2 }
                ?.let { parts ->
                    val width = parts[0].toIntOrNull()
                    val height = parts[1].toIntOrNull()
                    if (width != null && height != null) Dimensions(width, height) else null
                } ?: Dimensions(0, 0)

            CameraSettingsData(
                backCamera = prefs[BACKCAMERA] ?: true,
                fullscreen = prefs[FULLSCREEN] ?: false,
                resolution = resolution,
                imgFormat = imgFormat,
                supportsRaw = prefs[PreferencesKeys.SUPPORTS_RAW] == true,
                gridEnabled = prefs[PreferencesKeys.GRID_ENABLED] ?: true,
                saveLocation = prefs[PreferencesKeys.SAVE_LOCATION] == true,
                externalFlash = prefs[PreferencesKeys.EXTERNAL_FLASH] == true,
                externalFlashPower = prefs[PreferencesKeys.EXTERNAL_FLASH_POWER] ?: 24,
                histogramEnabled = prefs[PreferencesKeys.HISTOGRAM_ENABLED] ?: true,
                isoValue = prefs[ISOVALUE],
                shutterValue = prefs[SHUTTERVALUE],
                wbValue = prefs[WBVALUE],
                wbMode = prefs[WBMODE] ?: CONTROL_AWB_MODE_AUTO,
                focusValue = prefs[FOCUSVALUE],
                focusMode = prefs[FOCUSMODE] ?: CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                filePath = prefs[FILEPATH] ?: defaultDcimPath
            )
        }
    }

    val allStandardShutterSpeeds = DEFAULT_SHUTTER_SPEEDS
    val allStandardIsoValues = DEFAULT_ISO_VALUES
    val standardWbValues = DEFAULT_WB_VALUES

    // Domain methods mapping via CameraSettingsMapper (used exclusively in repository)
    suspend fun getCharacteristics(): Characteristics {
        val characteristics = mapper.mapToDomain(getSettings())
        return characteristics.copy(
            allStandardShutterSpeeds = allStandardShutterSpeeds,
            allStandardIsoValues = allStandardIsoValues,
            standardWbValues = standardWbValues
        )
    }

    suspend fun setCharacteristics(characteristics: Characteristics) {
        setSettings(mapper.mapToData(characteristics))
    }

    fun subscribeSettings(): Flow<Characteristics> {
        return subscribeSettingsData().map { data ->
            val characteristics = mapper.mapToDomain(data)
            characteristics.copy(
                allStandardShutterSpeeds = allStandardShutterSpeeds,
                allStandardIsoValues = allStandardIsoValues,
                standardWbValues = standardWbValues
            )
        }
    }

    fun subscribeIsoValue(): Flow<Int?> = settingsDataSource.subscribe(ISOVALUE, null)
    fun subscribeShutterValue(): Flow<Long?> = settingsDataSource.subscribe(SHUTTERVALUE, null)
    fun subscribeWbValue(): Flow<Int?> = settingsDataSource.subscribe(WBVALUE, null)
    fun subscribeWbMode(): Flow<Int?> = settingsDataSource.subscribe(WBMODE, CONTROL_AWB_MODE_AUTO)
    fun subscribeFocusValue(): Flow<Float?> = settingsDataSource.subscribe(FOCUSVALUE, null)
    fun subscribeFocusMode(): Flow<Int?> = settingsDataSource.subscribe(FOCUSMODE, CONTROL_AF_MODE_CONTINUOUS_PICTURE)

    suspend fun getFullScreen(): Boolean? {
        return settingsDataSource.subscribe(FULLSCREEN, null).first()
    }

    fun subscribeFullScreen(): Flow<Boolean?> {
        return settingsDataSource.subscribe(FULLSCREEN, null)
    }

    fun subscribeBackCamera(): Flow<Boolean?> {
        return settingsDataSource.subscribe(BACKCAMERA, true)
    }

    suspend fun setBackCamera(backCamera: Boolean?) {
        backCamera?.let {
            settingsDataSource.set(it, BACKCAMERA)
        } ?: run {
            settingsDataSource.remove(BACKCAMERA)
        }
    }

    suspend fun getBackCamera(): Boolean? {
        return settingsDataSource.subscribe(BACKCAMERA, null).first()
    }

    suspend fun setResolutions(dimensions: List<Dimensions>?) {
        dimensions?.let {
            settingsDataSource.set(
                it.joinToString(",") { dim -> "${dim.width}x${dim.height}" },
                RESOLUTIONS
            )
        } ?: run {
            settingsDataSource.remove(RESOLUTIONS)
        }
    }

    suspend fun getResolutions(): List<Dimensions>? {
        return settingsDataSource.subscribe(RESOLUTIONS, "").first()
            ?.split(",")?.mapNotNull { resolution ->
                val parts = resolution.trim().split("x")
                if (parts.size == 2) {
                    val width = parts[0].trim().toIntOrNull()
                    val height = parts[1].trim().toIntOrNull()
                    if (width != null && height != null) Dimensions(width, height) else null
                } else null
            }
    }

    suspend fun setResolutionValue(dimension: Dimensions?) {
        dimension?.let {
            settingsDataSource.set("${it.width}x${it.height}", RESOLUTIONVALUE)
        } ?: run {
            settingsDataSource.remove(RESOLUTIONVALUE)
        }
    }

    suspend fun getResolutionValue(): Dimensions? {
        return settingsDataSource.subscribe(RESOLUTIONVALUE, null).first()
            ?.split("x")
            ?.takeIf { it.size == 2 }
            ?.let { parts ->
                val width = parts[0].toIntOrNull()
                val height = parts[1].toIntOrNull()
                if (width != null && height != null) Dimensions(width, height) else null
            }
    }

    fun subscribeResolutionValue(): Flow<Dimensions?> {
        return settingsDataSource.subscribe(RESOLUTIONVALUE, null)
            .map { str ->
                str?.split("x")
                    ?.takeIf { it.size == 2 }
                    ?.let { parts ->
                        val width = parts[0].toIntOrNull()
                        val height = parts[1].toIntOrNull()
                        if (width != null && height != null) Dimensions(width, height) else null
                    }
            }
    }

    private suspend fun getIsoValue(): Int? {
        return settingsDataSource.subscribe(ISOVALUE, null).first()
    }

    private suspend fun getShutterValue(): Long? {
        return settingsDataSource.subscribe(SHUTTERVALUE, null).first()
    }

    private suspend fun getWbValue(): Int? {
        return settingsDataSource.subscribe(WBVALUE, null).first()
    }

    private suspend fun getWbMode(): Int? {
        return settingsDataSource.subscribe(WBMODE, CONTROL_AWB_MODE_AUTO).first()
    }

    private suspend fun getFocusValue(): Float? {
        return settingsDataSource.subscribe(FOCUSVALUE, -1f).first()
    }

    private suspend fun getFocusMode(): Int? {
        return settingsDataSource.subscribe(FOCUSMODE, CONTROL_AF_MODE_CONTINUOUS_PICTURE).first()
    }

    private suspend fun getFilePath(): String? {
        return settingsDataSource.subscribe(FILEPATH, defaultDcimPath).first()
    }
}
