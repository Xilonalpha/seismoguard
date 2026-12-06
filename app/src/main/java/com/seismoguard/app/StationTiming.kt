package com.seismoguard.app

import kotlin.math.*
/** GNSS location time paired with Android elapsed realtime. Uncertainty is a reported component, not absolute UTC accuracy. */
data class StationTiming(val elapsedNs:Long,val utcMs:Long,val elapsedUncertaintyNs:Double?) {
    init { require(elapsedNs>=0 && utcMs>0 && (elapsedUncertaintyNs==null || elapsedUncertaintyNs.isFinite() && elapsedUncertaintyNs>=0)) }
    data class Estimate(val utcMs:Double,val reportedComponentMs:Double?,val anchorAgeSeconds:Double)
    fun estimate(sampleNs:Long):Estimate? {
        if(sampleNs<0) return null
        val delta=sampleNs-elapsedNs
        if(abs(delta)>30_000_000_000L) return null
        return Estimate(utcMs+delta/1e6,elapsedUncertaintyNs?.let{it/1e6},abs(delta)/1e9)
    }
}
