package com.yes.camera.data.repository

import android.location.Location
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.utils.CameraLocationProvider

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
