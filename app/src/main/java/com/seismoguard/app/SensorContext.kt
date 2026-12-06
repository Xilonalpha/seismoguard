package com.seismoguard.app

/** Causal association: never substitutes future or stale sensor readings. */
class SensorContext(private val maxAgeNs: Long = 50_000_000L) {
    init { require(maxAgeNs > 0) }
    data class Reading(val nanos: Long, val values: FloatArray)
    private val streams = mutableMapOf<String, Reading>()
    fun update(kind: String, nanos: Long, values: FloatArray) {
        if (nanos < 0 || nanos <= (streams[kind]?.nanos ?: -1L)) return
        if (values.isEmpty() || values.any { !it.isFinite() }) { streams.remove(kind); return }
        streams[kind] = Reading(nanos, values.copyOf())
    }
    fun at(kind: String, nanos: Long): Reading? = streams[kind]?.takeIf {
        nanos >= it.nanos && nanos-it.nanos <= maxAgeNs
    }?.let { Reading(it.nanos,it.values.copyOf()) }
    fun clear() = streams.clear()
    fun invalidate(kind: String) { streams.remove(kind) }
    fun csv(kind: String, nanos: Long, count: Int): String {
        val r=at(kind,nanos)?.takeIf { it.values.size==count }
        return if(r==null) List(count+1){""}.joinToString(",") else (listOf(r.nanos.toString())+r.values.map{it.toString()}).joinToString(",")
    }
}
