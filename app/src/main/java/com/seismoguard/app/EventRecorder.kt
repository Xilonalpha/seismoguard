package com.seismoguard.app

/** Bounded recording of actual sensor samples; no interpolation or fabricated data. */
class EventRecorder(private val postNanos: Long = 20_000_000_000L, private val maxSamples: Int = 10000) {
    init { require(postNanos > 0 && maxSamples > 0) }
    data class Recording(val trigger: Long, val samples: List<MotionSample>, val complete: Boolean)
    private var trigger: Long? = null
    private val samples = ArrayList<MotionSample>()
    fun start(onset: Long, history: List<MotionSample>): Boolean {
        if (trigger != null || onset < 0 || history.isEmpty() || history.size >= maxSamples) return false
        if (history.any { it.nanos < 0 || !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() } || history.zipWithNext().any { (a,b) -> b.nanos <= a.nanos } || onset !in history.first().nanos..history.last().nanos) return false
        trigger = onset
        samples.addAll(history)
        return true
    }
    fun add(sample: MotionSample): Recording? {
        val t = trigger ?: return null
        if (!sample.x.isFinite() || !sample.y.isFinite() || !sample.z.isFinite() || sample.nanos <= samples.last().nanos) return null
        samples.add(sample)
        return when {
            sample.nanos - t >= postNanos -> finish(true)
            samples.size >= maxSamples -> finish(false)
            else -> null
        }
    }
    fun finish(complete: Boolean = false): Recording? {
        val t = trigger ?: return null
        val result = Recording(t, samples.toList(), complete)
        trigger = null; samples.clear()
        return result
    }
}
