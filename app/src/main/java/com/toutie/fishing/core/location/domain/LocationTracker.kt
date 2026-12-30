package com.toutie.fishing.core.location.domain

import android.location.Location

interface LocationTracker {
    suspend fun getCurrentLocation(): Location?
}
