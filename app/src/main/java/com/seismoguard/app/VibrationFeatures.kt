package com.seismoguard.app

import kotlin.math.*

/** Descriptive features on demeaned raw acceleration; not MyShake model inputs. */
object VibrationFeatures {
    data class Report(val durationSeconds: Double, val normIqr: Double, val maxCrossingsPerSecond: Double, val integratedNorm: Double, val maxGapSeconds: Double)
    fun assess(s: List<MotionSample>): Report? {
        if (s.size < 3 || s.any { it.nanos < 0 || !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() }) return null
        if (s.zipWithNext().any { (a,b) -> a.nanos >= b.nanos }) return null
        val duration=(s.last().nanos-s.first().nanos)/1e9
        val axes=listOf(s.map { it.x.toDouble() },s.map { it.y.toDouble() },s.map { it.z.toDouble() }).map { a -> val mean=a.average(); a.map { it-mean } }
        val norms=s.indices.map { i -> sqrt(axes.sumOf { it[i]*it[i] }) }
        val sorted=norms.sorted()
        fun quantile(p:Double):Double { val k=p*(sorted.size-1); val i=k.toInt(); return sorted[i]+(sorted[ceil(k).toInt()]-sorted[i])*(k-i) }
        val crossings=axes.maxOf { a -> a.filter { it != 0.0 }.zipWithNext().count { (x,y) -> (x<0)!=(y<0) } }
        var integral=0.0; var gap=0.0
        for(i in 1 until s.size) { val dt=(s[i].nanos-s[i-1].nanos)/1e9; gap=max(gap,dt); integral+=(norms[i]+norms[i-1])*0.5*dt }
        return Report(duration,quantile(.75)-quantile(.25),crossings/duration,integral,gap)
    }
}
