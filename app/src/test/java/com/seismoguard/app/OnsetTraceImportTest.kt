package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test
import java.io.StringReader

class OnsetTraceImportTest {
    private val csv = OnsetTraceImport.HEADER + "\n" +
        (0..600).joinToString("\n") { "${it*10_000_000L},0.01,0,0" }
    private fun read(value: String) = OnsetTraceImport.read(StringReader(value),
        "fixture","synthetic software test",OnsetReplay.Label.VERIFIED_NEGATIVE,null)

    @Test fun importsNormalizedAcceleration() {
        val trace=read(csv)
        assertEquals(601,trace.samples.size)
        assertEquals(6_000_000_000L,trace.samples.last().nanos)
        assertEquals(0.01f,trace.samples.first().x,0.000001f)
        assertNull(trace.referenceNs)
    }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsWrongUnits() { read(csv.replace("x_m_s2","x_counts")) }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsNonFiniteAcceleration() { read(csv.replace("0.01","NaN")) }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsDuplicateTimestamp() { read(csv+"\n6000000000,0,0,0") }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsGap() { read(csv+"\n7000000000,0,0,0") }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsMissingArrival() {
        OnsetTraceImport.read(StringReader(csv),"fixture","test",OnsetReplay.Label.P_ARRIVAL,null)
    }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsOversizedLine() { read(csv+"\n"+"1".repeat(257)) }
}
