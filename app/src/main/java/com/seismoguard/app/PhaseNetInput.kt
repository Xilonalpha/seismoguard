package com.seismoguard.app

import kotlin.math.sqrt

/** Research preprocessing only. Input must already be calibrated and oriented Z,N,E.
 * Near-native interpolation is opt-in; no gap filling or phase classification. */
object PhaseNetInput {
    const val COUNT = 3001
    const val STEP_NS = 10_000_000L
    data class Window(val startNs: Long, val channels: Array<FloatArray>, val sourceRateHz: Double = 100.0)
    fun prepare(samples: List<MotionSample>, startNs: Long, maxGapNs: Long = 15_000_000L, allowNearNativeUpsampling: Boolean = false): Window? {
        require(maxGapNs in STEP_NS..20_000_000L)
        if (startNs < 0 || startNs > Long.MAX_VALUE - (COUNT-1)*STEP_NS || samples.size < 2) return null
        if (samples.any { it.nanos < 0 || !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() }) return null
        if (samples.zipWithNext().any { (a,b) -> b.nanos <= a.nanos }) return null
        val end = startNs + (COUNT-1)*STEP_NS
        if (samples.first().nanos > startNs || samples.last().nanos < end) return null
        val relevant = samples.zipWithNext().filter { (a,b) -> a.nanos < end && b.nanos > startNs }
        if (relevant.isEmpty() || relevant.any { (a,b) -> b.nanos-a.nanos > maxGapNs }) return null
        // Reject low-rate streams and higher-rate streams requiring an anti-alias filter.
        val meanStep = relevant.map { (a,b) -> (b.nanos-a.nanos).toDouble() }.average()
        val maxMeanStep = if (allowNearNativeUpsampling) 11_111_111.0 else 10_000_000.0
        if (meanStep !in 9_500_000.0..maxMeanStep) return null
        val channels = Array(3) { FloatArray(COUNT) }
        var j=0
        for (i in 0 until COUNT) {
            val t=startNs+i*STEP_NS
            while (j+1<samples.lastIndex && samples[j+1].nanos<t) j++
            val a=samples[j]; val b=samples[j+1]
            val f=(t-a.nanos).toDouble()/(b.nanos-a.nanos)
            if (f !in 0.0..1.0) return null
            channels[0][i]=(a.x.toDouble()+(b.x.toDouble()-a.x)*f).toFloat()
            channels[1][i]=(a.y.toDouble()+(b.y.toDouble()-a.y)*f).toFloat()
            channels[2][i]=(a.z.toDouble()+(b.z.toDouble()-a.z)*f).toFloat()
        }
        for (channel in channels) {
            var sum=0.0
            for(v in channel) sum+=v.toDouble()
            val mean=sum/channel.size
            var squares=0.0
            for(v in channel){val d=v-mean;squares+=d*d}
            val sd=sqrt(squares/channel.size)
            if (!sd.isFinite() || sd<=0.0) return null
            for(i in channel.indices) {
                val normalized=((channel[i]-mean)/sd).toFloat()
                if(!normalized.isFinite())return null
                channel[i]=normalized
            }
        }
        return Window(startNs,channels,1e9/meanStep)
    }
}
