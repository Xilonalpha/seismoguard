package com.seismoguard.app

data class EarthquakeEvent(val sensorTimestampNanos: Long, val approximateUtcMillis: Long,
    val latitude: Double?, val longitude: Double?, val locationAccuracyMeters: Float?,
    val peakAccel: Float, val barometerDelta: Float?)
