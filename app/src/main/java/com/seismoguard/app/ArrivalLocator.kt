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
        val weights=DoubleArray(picks.size){1/(picks[it].sigmaSeconds*picks[it].sigmaSeconds)}; val sum=weights.sum()
        val origins=DoubleArray(picks.size)
        for(i in -n..n) for(j in -n..n) {
            val x=cx+i*radiusKm/n; val y=cy+j*radiusKm/n
            var weighted=0.0
            for(k in picks.indices) {
                val p=picks[k]
                origins[k]=p.arrivalSeconds-base-hypot(hypot(x-p.xKm,y-p.yKm),depthKm)/velocityKmS
                weighted+=origins[k]*weights[k]
            }
            val t=weighted/sum
            var s=0.0; var residual=0.0
            for(k in origins.indices) {
                val d=origins[k]-t; val square=d*d
                s+=square*weights[k]; residual+=square
            }
            if(s<score){score=s;best=Solution(x,y,base+t,sqrt(residual/picks.size),abs(i)==n || abs(j)==n)}
        }
        return best
    }
}
