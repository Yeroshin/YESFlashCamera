package com.yes.camera.domain.repository

import android.location.Location

interface LocationRepository {
    fun getCurrentLocation(): Location?
    fun startTracking()
    fun stopTracking()
}
