package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class DigitalResponseTest {
    @Test fun movingAverage(){
        val s=DigitalResponse.Stage(100.0,1.0,listOf(0.5,0.5))
        assertEquals(1.0,s.evaluate(0.0).magnitude,1e-12)
        assertEquals(0.0,s.evaluate(50.0).magnitude,1e-12)
        assertEquals(-0.5,s.evaluate(25.0).im,1e-12)
    }
    @Test fun symmetry(){
        assertEquals(listOf(1.0,2.0,2.0,1.0),DigitalResponse.expandFir(listOf(1.0,2.0),DigitalResponse.Symmetry.EVEN))
        assertEquals(listOf(1.0,2.0,1.0),DigitalResponse.expandFir(listOf(1.0,2.0),DigitalResponse.Symmetry.ODD))
    }
    @Test fun rational(){
        val s=DigitalResponse.Stage(100.0,1.0,listOf(0.5),listOf(1.0,-0.5))
        assertEquals(1.0,s.evaluate(0.0).magnitude,1e-12)
        assertEquals(1.0/3,s.evaluate(50.0).magnitude,1e-12)
    }
}
