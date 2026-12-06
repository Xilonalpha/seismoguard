package com.seismoguard.app

/** Raw magnetic ENU projection, not calibrated or gravity compensated. */
class OrientationHistory {
    data class Frame(val nanos: Long, val matrix: FloatArray)
    data class Projection(val ageMs: Double, val east: Double, val north: Double, val up: Double)
    private val frames = java.util.ArrayDeque<Frame>()
    fun add(nanos: Long, matrix: FloatArray) {
        if (nanos < 0 || matrix.size != 9 || matrix.any { !it.isFinite() } || (frames.lastOrNull()?.nanos ?: -1) >= nanos) return
        frames.addLast(Frame(nanos,matrix.copyOf()))
        while (frames.size > 20000 || nanos-frames.first.nanos > 90_000_000_000L) frames.removeFirst()
    }
    fun snapshot() = frames.map { Frame(it.nanos,it.matrix.copyOf()) }
    companion object {
        fun project(s: MotionSample, frames: List<Frame>): Projection? {
            if (s.nanos < 0 || listOf(s.x,s.y,s.z).any { !it.isFinite() }) return null
            val index = frames.binarySearchBy(s.nanos) { it.nanos }.let { if(it < 0) -it-2 else it }
            val f = frames.getOrNull(index) ?: return null
            val age = s.nanos-f.nanos
            if (age !in 0..50_000_000L) return null
            val m=f.matrix
            if(m.size!=9 || m.any{!it.isFinite()}) return null
            fun axis(i:Int)=m[i].toDouble()*s.x+m[i+1].toDouble()*s.y+m[i+2].toDouble()*s.z
            return Projection(age/1e6,axis(0),axis(3),axis(6))
        }
    }
}
