package com.seismoguard.app

import kotlin.math.*

/** Geographic acceleration samples: x=east, y=north, z=up, in m/s².
 * Features only; neither polarization nor vertical energy proves phase identity. */
object PhaseWindowFeatures {
    data class Features(val rectilinearity:Double,val verticalEnergyFraction:Double,
        val verticalAxisFraction:Double,val rms:Double,val sampleRateHz:Double)
    fun extract(samples:List<MotionSample>,endNs:Long,windowNs:Long):Features? {
        require(windowNs in 350_000_000L..5_000_000_000L && endNs>=0)
        val s=samples.filter { it.nanos>=0 && it.nanos<=endNs && endNs-it.nanos<=windowNs }
        if(s.size<20 || s.last().nanos!=endNs)return null
        val span=s.last().nanos-s.first().nanos
        if(span<windowNs*0.9)return null
        val hz=(s.size-1)*1e9/span
        if(hz !in 20.0..2000.0)return null
        if(s.zipWithNext().any{(a,b)->b.nanos<=a.nanos || b.nanos-a.nanos>3e9/hz})return null
        val p=Polarization.assess(s)?:return null
        val mean=s.map{it.z.toDouble()}.average()
        val vertical=s.sumOf{(it.z-mean).pow(2)}/s.size
        return Features(p.rectilinearity,(vertical/p.variance).coerceIn(0.0,1.0),
            abs(p.axisZ),sqrt(p.variance),hz)
    }
}
