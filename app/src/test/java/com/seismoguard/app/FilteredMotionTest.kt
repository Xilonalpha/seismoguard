package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*
class FilteredMotionTest {
    @Test fun regularAndGap(){
        val raw=List(1000){i->MotionSample(i*10_000_000L,sin(2*PI*3*i/100).toFloat(),0f,0f)}
        val result=FilteredMotion.bandPass(raw,1.0,10.0)!!
        assertEquals(100.0,result.hz,1e-9)
        assertEquals(raw.size,result.samples.size)
        assertTrue(result.samples.drop(500).maxOf{abs(it.x)}>0.8f)
        assertNull(FilteredMotion.bandPass(raw.filterIndexed{i,_->i!=500},1.0,10.0))
        assertNull(FilteredMotion.bandPass(raw,1.0,50.0))
    }
}
