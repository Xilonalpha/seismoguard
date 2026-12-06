package com.seismoguard.app

import kotlin.math.*

/** Explicit, externally measured calibration and orientation. No default calibration. */
object GeographicMotion {
    data class Calibration(val bias: DoubleArray, val gain: DoubleArray)
    fun transform(sample: MotionSample, rotation: DoubleArray, declinationDegrees: Double,
                  calibration: Calibration): MotionSample? {
        if (sample.nanos < 0 || rotation.size != 9 || rotation.any { !it.isFinite() } ||
            !declinationDegrees.isFinite() || abs(declinationDegrees)>180 ||
            calibration.bias.size!=3 || calibration.gain.size!=3 ||
            calibration.bias.any{!it.isFinite()} || calibration.gain.any{!it.isFinite() || it<=0}) return null
        for(i in 0..2) for(j in 0..2) {
            val dot=(0..2).sumOf{k->rotation[i*3+k]*rotation[j*3+k]}
            if(abs(dot-(if(i==j) 1.0 else 0.0))>1e-3) return null
        }
        val r=rotation
        val det=r[0]*(r[4]*r[8]-r[5]*r[7])-r[1]*(r[3]*r[8]-r[5]*r[6])+r[2]*(r[3]*r[7]-r[4]*r[6])
        if(abs(det-1)>1e-3) return null
        val raw=doubleArrayOf(sample.x.toDouble(),sample.y.toDouble(),sample.z.toDouble())
        val a=DoubleArray(3){(raw[it]-calibration.bias[it])*calibration.gain[it]}
        val enu=DoubleArray(3){i->(0..2).sumOf{k->r[i*3+k]*a[k]}}
        val d=Math.toRadians(declinationDegrees)
        val zne=floatArrayOf(enu[2].toFloat(),(enu[1]*cos(d)-enu[0]*sin(d)).toFloat(),(enu[0]*cos(d)+enu[1]*sin(d)).toFloat())
        if(zne.any{!it.isFinite()}) return null
        return MotionSample(sample.nanos,zne[0],zne[1],zne[2])
    }
    /** Fixed surveyed orientation only; caller must verify phone did not move. */
    fun prepareFixed(samples: List<MotionSample>, startNs: Long, rotation: DoubleArray,
                     declinationDegrees: Double, calibration: Calibration): PhaseNetInput.Window? {
        val oriented=samples.map{transform(it,rotation,declinationDegrees,calibration) ?: return null}
        return PhaseNetInput.prepare(oriented,startNs)
    }
}
