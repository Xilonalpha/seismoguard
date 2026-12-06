package com.seismoguard.app

import kotlin.math.*

/** Descriptive measurements, not a seismic/anthropic classifier. */
object MotionDiagnostics {
    data class Report(val rms: Double, val peak: Double, val gyroCoverage: Double, val gyroRms: Double?, val gyroPeak: Double?)
    fun assess(samples: List<MotionSample>, gyro: List<MotionSample>): Report? {
        if (samples.size < 2 || !valid(samples) || !valid(gyro)) return null
        if (gyro.any { it.nanos < samples.first().nanos || it.nanos > samples.last().nanos }) return null
        val mean = listOf(samples.map { it.x.toDouble() }.average(), samples.map { it.y.toDouble() }.average(), samples.map { it.z.toDouble() }.average())
        val power = samples.map { (it.x-mean[0]).pow(2)+(it.y-mean[1]).pow(2)+(it.z-mean[2]).pow(2) }
        val gp = gyro.map { it.x.toDouble().pow(2)+it.y.toDouble().pow(2)+it.z.toDouble().pow(2) }
        val coverage = gyro.count { g -> samples.binarySearchBy(g.nanos) { it.nanos } >= 0 }.toDouble()/samples.size
        return Report(sqrt(power.average()),sqrt(power.maxOrNull()!!),coverage,gp.takeIf { it.isNotEmpty() }?.let { sqrt(it.average()) },gp.maxOrNull()?.let { sqrt(it) })
    }
    private fun valid(s: List<MotionSample>) = s.all { it.nanos >= 0 && it.x.isFinite() && it.y.isFinite() && it.z.isFinite() } && s.zipWithNext().all { (a,b) -> a.nanos < b.nanos }
}
