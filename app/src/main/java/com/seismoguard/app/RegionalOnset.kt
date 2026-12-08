package com.seismoguard.app

/** Research-only regional coincidence. No automatic public warning.
 * Caller authenticates identities, coordinates and clock uncertainty. */
class RegionalOnset(private val region: CollectiveGeometry.Bounds,
    private val windowMs: Long, private val minimumStations: Int,
    private val minimumSpeedKmS: Double, private val onsetAllowanceSeconds: Double) {
    data class Candidate(val decisionUtcMs: Long, val stations: List<CollectiveGeometry.Station>,
        val checks: List<CollectiveGeometry.PairCheck>)
    private val recent = linkedMapOf<String, CollectiveGeometry.Station>()
    private var lastTime = -1L
    private var active = false
    init {
        require(windowMs in 1..60_000L && minimumStations in 2..100)
        require(region.south in -90.0..90.0 && region.north in region.south..90.0)
        require(region.west in -180.0..180.0 && region.east in region.west..180.0)
        require(minimumSpeedKmS.isFinite() && minimumSpeedKmS > 0)
        require(onsetAllowanceSeconds.isFinite() && onsetAllowanceSeconds >= 0)
    }
    @Synchronized fun accept(s: CollectiveGeometry.Station, ratio: Double): Candidate? {
        require(s.utcMs >= 0 && s.utcMs >= lastTime)
        require(s.id.isNotBlank() && ratio.isFinite() && ratio >= 4)
        require(s.clockUncertaintyMs.isFinite() && s.clockUncertaintyMs >= 0)
        lastTime = s.utcMs
        recent.entries.removeAll { s.utcMs-it.value.utcMs > windowMs }
        if (recent.size < minimumStations) active = false
        if (s.lat !in region.south..region.north || s.lon !in region.west..region.east) return null
        if (s.id !in recent && recent.size >= 100) return null
        recent[s.id] = s
        if (recent.size < minimumStations || active) return null
        val stations = recent.values.toList()
        val checks = CollectiveGeometry.screen(stations,region,minimumSpeedKmS,onsetAllowanceSeconds)
        if (checks.any { !it.compatible }) return null
        active = true
        return Candidate(s.utcMs,stations,checks)
    }
    @Synchronized fun reset() {
        recent.clear()
        lastTime = -1L
        active = false
    }
}
