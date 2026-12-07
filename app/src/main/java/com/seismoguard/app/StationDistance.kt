package com.seismoguard.app
import kotlin.math.*
object StationDistance {
    fun degrees(lat:Double,lon:Double,otherLat:Double,otherLon:Double):Double{
        require(lat in -90.0..90.0 && otherLat in -90.0..90.0 && lon in -180.0..180.0 && otherLon in -180.0..180.0)
        val a=Math.toRadians(lat);val b=Math.toRadians(otherLat)
        val h=sin((b-a)/2).pow(2)+cos(a)*cos(b)*sin(Math.toRadians(otherLon-lon)/2).pow(2)
        return Math.toDegrees(2*asin(sqrt(h.coerceIn(0.0,1.0))))
    }
    fun rank(stations:List<FdsnStationText.Station>,lat:Double,lon:Double,radius:Double):List<FdsnStationText.Station>{
        require(radius in 0.0..180.0)
        return stations.map{it to degrees(lat,lon,it.latitude,it.longitude)}.filter{it.second<=radius+1e-9}.sortedBy{it.second}.map{it.first}
    }
}
