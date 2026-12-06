package com.seismoguard.app

/** Validated persisted profile; never invent coefficients for missing measurements. */
object CalibrationProfile {
    data class Profile(val calibration: GeographicMotion.Calibration, val utc: Long, val residual: Double)
    fun parse(bias: String?, gain: String?, gravity: String?, residual: String?, utc: Long, samples: Int): Profile? {
        fun vector(s: String?): DoubleArray? {
            val parts=s?.split(',') ?: return null
            if(parts.size!=3) return null
            return parts.map { it.toDoubleOrNull()?.takeIf { v -> v.isFinite() } ?: return null }.toDoubleArray()
        }
        val b=vector(bias) ?: return null
        val g=vector(gain) ?: return null
        val ref=gravity?.toDoubleOrNull() ?: return null
        val rms=residual?.toDoubleOrNull() ?: return null
        if(g.any{it<=0} || ref !in 9.7..9.9 || rms !in 0.0..0.2 || utc<=0 || samples<12) return null
        return Profile(GeographicMotion.Calibration(b,g),utc,rms)
    }
}
