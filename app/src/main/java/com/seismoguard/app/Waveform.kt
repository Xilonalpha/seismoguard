package com.seismoguard.app

data class MotionSample(val nanos: Long, val x: Float, val y: Float, val z: Float)
class Waveform(private val capacity: Int = 1500) {
    init { require(capacity > 0) }
    private val samples = java.util.ArrayDeque<MotionSample>()
    fun add(s: MotionSample) {
        if (s.nanos < 0 || !s.x.isFinite() || !s.y.isFinite() || !s.z.isFinite()) return
        if (samples.isNotEmpty() && s.nanos <= samples.last.nanos) return
        if (samples.size == capacity) samples.removeFirst()
        samples.addLast(s)
    }
    fun clear() = samples.clear()
    fun snapshot(): List<MotionSample> = samples.toList()
    fun csv(): String = buildString {
        append("sensor_elapsed_ns,raw_x_m_s2,raw_y_m_s2,raw_z_m_s2\n")
        samples.forEach { append("${it.nanos},${it.x},${it.y},${it.z}\n") }
    }
}
