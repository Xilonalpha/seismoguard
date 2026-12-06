package com.seismoguard.app

import kotlin.math.*

/** Magnetic ZNE to geographic ZNE; no invented samples or calibration. */
object NeuralWindow {
    fun prepare(samples: List<MotionSample>, trigger: Long, declination: Double): PhaseNetInput.Window? {
        if (!declination.isFinite() || abs(declination)>180 || trigger<10_000_000_000L) return null
        val start=trigger-10_000_000_000L
        val d=Math.toRadians(declination)
        val corrected=samples.map { s -> MotionSample(s.nanos,s.x,
            (s.y*cos(d)-s.z*sin(d)).toFloat(),(s.z*cos(d)+s.y*sin(d)).toFloat()) }
        return PhaseNetInput.prepare(corrected,start)
    }
}
