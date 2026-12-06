package com.seismoguard.app
import kotlin.math.*

data class CatalogEvent(val source:String,val id:String,val utcMillis:Long,val place:String,val magnitude:Double?,val latitude:Double?,val longitude:Double?,val depthKm:Double?,val magnitudeType:String?=null,val author:String?=null,val eventType:String?=null)
object Correlation {
    fun distanceKm(a:Double,b:Double,c:Double,d:Double):Double {
        require(a in -90.0..90.0 && c in -90.0..90.0 && b in -180.0..180.0 && d in -180.0..180.0)
        val x=sin(Math.toRadians(c-a)/2).pow(2)+cos(Math.toRadians(a))*cos(Math.toRadians(c))*sin(Math.toRadians(d-b)/2).pow(2)
        return 6371.0088*2*asin(sqrt(x.coerceIn(0.0,1.0)))
    }
    data class Match(val event:CatalogEvent,val distanceKm:Double,val delaySeconds:Double)
    // Broad screening only; not a travel-time model or earthquake confirmation.
    fun candidates(local:EarthquakeEvent,events:List<CatalogEvent>):List<Match> {
        val lat=local.latitude ?: return emptyList(); val lon=local.longitude ?: return emptyList()
        if(lat !in -90.0..90.0 || lon !in -180.0..180.0 || local.approximateUtcMillis<=0) return emptyList()
        return events.mapNotNull { e ->
            val a=e.latitude ?: return@mapNotNull null; val b=e.longitude ?: return@mapNotNull null
            if(a !in -90.0..90.0 || b !in -180.0..180.0 || e.utcMillis<=0) return@mapNotNull null
            val dt=(local.approximateUtcMillis.toDouble()-e.utcMillis)/1000
            val dist=distanceKm(lat,lon,a,b)
            if(dt in -10.0..300.0 && dist<=1000) Match(e,dist,dt) else null
        }.sortedBy { abs(it.delaySeconds) }
    }
}
