package com.seismoguard.app

object LiveCatalogPolicy {
    const val MAX_MESSAGE = 262144
    fun retrySeconds(attempt: Int): Long = (2L shl attempt.coerceIn(0, 5)).coerceAtMost(60)
    fun acceptable(event: CatalogEvent, now: Long): Boolean =
        event.source == "EMSC" && event.id.isNotBlank() && event.id.length <= 160 &&
        event.utcMillis > 0 && event.utcMillis <= now + 120000 && event.utcMillis >= now - 7*86400000L &&
        event.latitude?.let { it in -90.0..90.0 } == true && event.longitude?.let { it in -180.0..180.0 } == true &&
        (event.magnitude == null || event.magnitude.isFinite()) && (event.depthKm == null || event.depthKm.isFinite())
}
