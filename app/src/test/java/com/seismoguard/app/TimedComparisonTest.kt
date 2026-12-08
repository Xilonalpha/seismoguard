package com.seismoguard.app
import java.time.Instant
import kotlin.math.*
import org.junit.Test
import org.junit.Assert.*
class TimedComparisonTest {
    private val t=Instant.parse("2020-01-01T00:00:00Z")
    private fun trace(hz:Double,offset:Long,sign:Double=1.0)=TimedComparison.Trace(t.plusSeconds(offset),hz,DoubleArray((hz*10).toInt()){sign*sin(2*PI*(offset+it/hz))},"m/s²",null)
    @Test fun aligned(){val r=TimedComparison.compare(trace(100.0,0),trace(50.0,1),50.0,5.0);assertEquals(1.0,r.correlation,1e-10);assertNull(r.clockUncertaintySeconds)}
    @Test fun opposite(){assertEquals(-1.0,TimedComparison.compare(trace(100.0,0),trace(50.0,1,-1.0),50.0,5.0).correlation,1e-10)}
    @Test(expected=IllegalArgumentException::class) fun noOverlap(){TimedComparison.compare(trace(100.0,0),trace(50.0,20),50.0,5.0)}
    @Test(expected=IllegalArgumentException::class) fun units(){TimedComparison.compare(trace(100.0,0).copy(units="counts"),trace(50.0,1),50.0,5.0)}
}
