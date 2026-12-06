package com.seismoguard.app
import kotlin.math.*
/** Offline research solver: local planar, fixed depth, homogeneous velocity. No automatic alert. */
object ArrivalLocator {
    data class Pick(val station:String,val xKm:Double,val yKm:Double,val arrivalSeconds:Double,val sigmaSeconds:Double)
    data class Solution(val xKm:Double,val yKm:Double,val originSeconds:Double,val rmsSeconds:Double,val boundary:Boolean)
    fun solve(picks:List<Pick>, velocityKmS:Double, depthKm:Double, radiusKm:Double, stepKm:Double):Solution? {
        require(velocityKmS.isFinite() && velocityKmS>0 && depthKm.isFinite() && depthKm>=0 && radiusKm.isFinite() && radiusKm>0 && stepKm.isFinite() && stepKm>0 && radiusKm/stepKm<=100)
        if(picks.size !in 4..100 || picks.map{it.station}.distinct().size!=picks.size || picks.any{it.station.isBlank() || !it.xKm.isFinite() || !it.yKm.isFinite() || !it.arrivalSeconds.isFinite() || !it.sigmaSeconds.isFinite() || it.sigmaSeconds !in 0.001..60.0}) return null
        val a=picks.first(); val b=picks.maxByOrNull{hypot(it.xKm-a.xKm,it.yKm-a.yKm)}!!
        if(picks.none{abs((b.xKm-a.xKm)*(it.yKm-a.yKm)-(b.yKm-a.yKm)*(it.xKm-a.xKm))>0.01}) return null
        val cx=picks.map{it.xKm}.average(); val cy=picks.map{it.yKm}.average(); val base=picks.minOf{it.arrivalSeconds}; val n=ceil(radiusKm/stepKm).toInt(); var best:Solution?=null; var score=Double.POSITIVE_INFINITY
        val weights=picks.map{1/(it.sigmaSeconds*it.sigmaSeconds)}; val sum=weights.sum()
        for(i in -n..n) for(j in -n..n) {
            val x=cx+i*radiusKm/n; val y=cy+j*radiusKm/n
            val origins=picks.map{it.arrivalSeconds-base-hypot(hypot(x-it.xKm,y-it.yKm),depthKm)/velocityKmS}
            val t=origins.indices.sumOf{origins[it]*weights[it]}/sum
            val s=origins.indices.sumOf{(origins[it]-t).pow(2)*weights[it]}
            if(s<score){score=s;best=Solution(x,y,base+t,sqrt(origins.map{(it-t).pow(2)}.average()),abs(i)==n || abs(j)==n)}
        }
        return best
    }
}
