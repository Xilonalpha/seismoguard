package com.seismoguard.app

import kotlin.math.*

/** Research hypothesis only. Energy onsets are not verified P arrivals.
 * Fixed depth and homogeneous speeds are caller-supplied assumptions. */
object ExperimentalWarning {
    data class Model(val pKmS:Double,val sKmS:Double,val depthKm:Double,
        val radiusKm:Double,val stepKm:Double,val maxRmsSeconds:Double,
        val onsetSigmaSeconds:Double)
    data class Hypothesis(val latitude:Double,val longitude:Double,
        val originSeconds:Double,val rmsSeconds:Double,val model:Model)
    data class Estimate(val arrivalUtcSeconds:Double,val remainingSeconds:Double)
    fun locate(candidate:RegionalOnset.Candidate,m:Model):Hypothesis? {
        require(m.pKmS.isFinite() && m.sKmS.isFinite() && m.pKmS>m.sKmS && m.sKmS>0)
        require(m.maxRmsSeconds.isFinite() && m.maxRmsSeconds>0)
        require(m.onsetSigmaSeconds.isFinite() && m.onsetSigmaSeconds in 0.001..60.0)
        val stations=candidate.stations
        if(stations.size !in 4..100 || stations.any{it.lat !in -85.0..85.0 || it.lon !in -180.0..180.0}) return null
        val lat=stations.map{it.lat}.average()
        val lon=Math.toDegrees(atan2(stations.sumOf{sin(Math.toRadians(it.lon))},stations.sumOf{cos(Math.toRadians(it.lon))}))
        val scale=111.195
        val c=cos(Math.toRadians(lat))
        fun wrap(x:Double)=((x+540)%360)-180
        val picks=stations.map {
            ArrivalLocator.Pick(it.id,wrap(it.lon-lon)*scale*c,(it.lat-lat)*scale,
                it.utcMs/1000.0,hypot(it.clockUncertaintyMs/1000,m.onsetSigmaSeconds))
        }
        if(picks.any{hypot(it.xKm,it.yKm)>100} || m.radiusKm>100)return null
        val solution=ArrivalLocator.solve(picks,m.pKmS,m.depthKm,m.radiusKm,m.stepKm)?:return null
        if(solution.boundary || solution.rmsSeconds>m.maxRmsSeconds)return null
        val resultLat=lat+solution.yKm/scale
        if(resultLat !in -90.0..90.0)return null
        return Hypothesis(resultLat,wrap(lon+solution.xKm/(scale*c)),solution.originSeconds,solution.rmsSeconds,m)
    }
    fun estimate(h:Hypothesis,latitude:Double,longitude:Double,nowUtcMs:Long):Estimate? {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0 && nowUtcMs>=0)
        val a=Math.toRadians(h.latitude); val b=Math.toRadians(latitude)
        val q=sin((b-a)/2).pow(2)+cos(a)*cos(b)*sin(Math.toRadians(longitude-h.longitude)/2).pow(2)
        val distance=6371.0088*2*asin(sqrt(q.coerceIn(0.0,1.0)))
        if(distance>100)return null
        val arrival=h.originSeconds+hypot(distance,h.model.depthKm)/h.model.sKmS
        if(!arrival.isFinite())return null
        return Estimate(arrival,arrival-nowUtcMs/1000.0)
    }
}
