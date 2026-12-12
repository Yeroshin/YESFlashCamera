package com.yes.camera.data.repository

import android.location.Location
import com.yes.camera.utils.CameraLocationProvider

interface LocationRepository {
    fun getCurrentLocation(): Location?
    fun startTracking()
    fun stopTracking()
}

class LocationRepositoryImpl(
    private val cameraLocationProvider: CameraLocationProvider
) : LocationRepository {
    override fun getCurrentLocation(): Location? {
        return cameraLocationProvider.getCurrentLocation()
    }

    override fun startTracking() {
        cameraLocationProvider.startTracking()
    }

    override fun stopTracking() {
        cameraLocationProvider.stopTracking()
    }
}
