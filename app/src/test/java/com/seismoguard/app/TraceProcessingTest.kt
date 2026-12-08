package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import java.time.Instant
import kotlin.math.*
class TraceProcessingTest {
    private val t=Instant.parse("2020-01-01T00:00:00Z")
    @Test fun antialias(){
        val x=TimedComparison.Trace(t,100.0,DoubleArray(2048){sin(2*PI*35*it/100)},"m/s²",null)
        val y=TraceAntialias.filter(x,10.0)
        assertTrue(y.values.maxOf{abs(it)}<0.01)
        assertEquals(t.plusMillis(1280),y.start)
    }
    @Test fun lag(){
        val x=TimedComparison.Trace(t,50.0,DoubleArray(500){exp(-((it-200)/20.0).pow(2))},"m/s²",null)
        val y=x.copy(start=t.plusMillis(200))
        val r=TraceLag.estimate(x,y,50.0,5.0,0.5)
        assertEquals(-0.2,r.lagSeconds,1e-12)
        assertEquals(1.0,r.correlation,1e-10)
    }
}
