package com.seismoguard.app

/** UTC estimate from a bracketed wall-clock read; not a GNSS accuracy guarantee. */
data class ClockAnchor(val elapsedNs:Long,val utcMs:Long,val readSpanNs:Long) {
    init { require(elapsedNs>=0 && utcMs>0 && readSpanNs>=0) }
    fun estimate(sensorNs:Long):Long? {
        if(sensorNs<0 || sensorNs>elapsedNs || elapsedNs-sensorNs>60_000_000_000L) return null
        return utcMs-(elapsedNs-sensorNs)/1_000_000L
    }
    fun agreesWith(other:ClockAnchor,toleranceMs:Long=100):Boolean {
        require(toleranceMs>=0)
        return kotlin.math.abs((other.utcMs-utcMs).toDouble()-(other.elapsedNs-elapsedNs)/1e6)<=toleranceMs
    }
}
