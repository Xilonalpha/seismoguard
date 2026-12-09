package com.seismoguard.app

import kotlin.math.*

/** Necessary consistency screen under an explicitly assumed homogeneous P-wave model.
 * Not phase identification, localization, or sufficient evidence of an earthquake. */
object CollectiveGeometry {
    data class Station(val id: String, val lat: Double, val lon: Double,
        val utcMs: Long, val clockUncertaintyMs: Double)
    data class Bounds(val south: Double, val north: Double, val west: Double, val east: Double) {
        fun containsLongitude(lon: Double): Boolean = lon in -180.0..180.0 &&
            (if (west <= east) lon in west..east else lon >= west || lon <= east)
    }
    data class PairCheck(val first: String, val second: String, val distanceKm: Double,
        val observedDifferenceSeconds: Double, val allowedSeconds: Double,
        val compatible: Boolean)
    fun screen(stations: List<Station>, region: Bounds, minimumSpeedKmS: Double,
               onsetAllowanceSeconds: Double): List<PairCheck> {
        require(stations.size in 2..1000 && stations.map { it.id }.distinct().size == stations.size)
        require(region.south in -90.0..90.0 && region.north in region.south..90.0)
        require(region.west in -180.0..180.0 && region.east in -180.0..180.0)
        require(minimumSpeedKmS.isFinite() && minimumSpeedKmS > 0)
        require(onsetAllowanceSeconds.isFinite() && onsetAllowanceSeconds >= 0)
        require(stations.all { it.id.isNotBlank() && it.lat in region.south..region.north &&
            region.containsLongitude(it.lon) && it.utcMs >= 0 &&
            it.clockUncertaintyMs.isFinite() && it.clockUncertaintyMs >= 0 })
        val result = ArrayList<PairCheck>()
        for (i in stations.indices) for (j in i+1 until stations.size) {
            val a=stations[i]; val b=stations[j]
            val p1=Math.toRadians(a.lat); val p2=Math.toRadians(b.lat)
            val h=sin((p2-p1)/2).pow(2)+cos(p1)*cos(p2)*sin(Math.toRadians(b.lon-a.lon)/2).pow(2)
            val distance=6371.0088*2*asin(sqrt(h.coerceIn(0.0,1.0)))
            val observed=abs(a.utcMs-b.utcMs)/1000.0
            val allowed=distance/minimumSpeedKmS+a.clockUncertaintyMs/1000+b.clockUncertaintyMs/1000+onsetAllowanceSeconds
            require(allowed.isFinite())
            result.add(PairCheck(a.id,b.id,distance,observed,allowed,observed<=allowed))
        }
        return result
    }
}
