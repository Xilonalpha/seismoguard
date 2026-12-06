package com.seismoguard.app

import kotlin.math.sqrt

/** Experimental vibration trigger, not a seismic phase classifier. */
class SeismoDetector(private val onQuakeDetected: (Float, Long) -> Unit) {
    private var last = -1L
    private var quietSince = -1L
    private var onset = -1L
    private var cooldown = -1L
    private var peak = 0f
    private var hits = 0
    private val gravity = FloatArray(3)
    val analysis = SignalAnalysis()
    fun onAccelerometer(x: Float, y: Float, z: Float, timestamp: Long): Float {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite() || timestamp < 0) return Float.NaN
        val v = floatArrayOf(x,y,z)
        if (last < 0 || timestamp <= last || timestamp-last > 500_000_000L) {
            analysis.reset(); v.copyInto(gravity); last=timestamp; quietSince=timestamp; onset=-1; hits=0; peak=0f
            return Float.NaN
        }
        val dt = (timestamp-last)/1e9
        last=timestamp
        val alpha = (1.0-kotlin.math.exp(-dt/1.0)).toFloat()
        var sum=0f
        val linear = FloatArray(3)
        for (i in 0..2) { gravity[i] += alpha*(v[i]-gravity[i]); val d=v[i]-gravity[i]; linear[i]=d; sum+=d*d }
        analysis.add(timestamp, linear[0].toDouble(), linear[1].toDouble(), linear[2].toDouble())
        val a=sqrt(sum)
        val armed=isStationary()
        if (onset >= 0 && timestamp-onset > 1_500_000_000L) { onset=-1; hits=0; peak=0f }
        if (a >= 1.2f && (armed || onset>=0) && (cooldown<0 || timestamp-cooldown>=30_000_000_000L)) {
            if (onset<0) { onset=timestamp; hits=0; peak=0f }
            hits++; peak=maxOf(peak,a)
            if (hits>=3 && timestamp-onset>=40_000_000L) {
                val t=onset; val value=peak; onset=-1; hits=0; cooldown=timestamp
                onQuakeDetected(value,t)
            }
        }
        if (a>0.15f) quietSince=-1 else if (quietSince<0) quietSince=timestamp
        return a
    }
    fun getStationarySec(): Int = if (quietSince<0 || last<quietSince) 0 else ((last-quietSince)/1_000_000_000L).toInt()
    fun isStationary() = getStationarySec()>=10
}
