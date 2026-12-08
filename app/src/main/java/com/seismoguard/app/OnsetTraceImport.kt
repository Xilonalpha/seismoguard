package com.seismoguard.app

import java.io.Reader

/** Normalized CSV interchange; source and independent label must be supplied by caller.
 * Does not convert raw counts or velocity into acceleration. */
object OnsetTraceImport {
    const val HEADER = "elapsed_ns,x_m_s2,y_m_s2,z_m_s2"
    fun read(reader: Reader, id: String, source: String, label: OnsetReplay.Label,
             referenceNs: Long?): OnsetReplay.Trace {
        require(id.isNotBlank() && source.isNotBlank())
        require((label == OnsetReplay.Label.P_ARRIVAL) == (referenceNs != null))
        val input = reader.buffered()
        fun line(): String? {
            val b = StringBuilder()
            while (true) {
                val ch = input.read()
                if (ch == -1) return if (b.isEmpty()) null else b.toString()
                if (ch == 10) return b.toString().removeSuffix("\r")
                require(b.length < 256) { "CSV line too long" }
                b.append(ch.toChar())
            }
        }
        require(line() == HEADER) { "Expected calibrated acceleration CSV" }
        val samples = ArrayList<MotionSample>()
        while (true) {
            val row = line() ?: break
            require(samples.size < 200000) { "Trace exceeds sample limit" }
            val fields = row.split(',')
            require(fields.size == 4)
            val t = fields[0].toLongOrNull() ?: error("Invalid timestamp")
            val xyz = fields.drop(1).map { it.toFloatOrNull() ?: error("Invalid acceleration") }
            require(t >= 0 && xyz.all { it.isFinite() })
            if (samples.isNotEmpty()) require(t > samples.last().nanos && t-samples.last().nanos <= 500_000_000L)
            samples.add(MotionSample(t,xyz[0],xyz[1],xyz[2]))
        }
        require(samples.size >= 2 && samples.last().nanos-samples.first().nanos > 5_000_000_000L)
        require(referenceNs == null || referenceNs in (samples.first().nanos+5_000_000_000L)..samples.last().nanos)
        return OnsetReplay.Trace(id,source,label,referenceNs,samples.toList())
    }
}
