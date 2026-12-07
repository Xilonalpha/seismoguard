package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class SignalContrastTest {
    @Test fun contrast(){
        val a=SignalAnalysis()
        for(i in 0..600) a.add(i*20_000_000L,if(i>=550) 2.0 else 1.0,0.0,0.0)
        val m=a.metrics()!!
        assertEquals(1.0,m.noiseRms!!,1e-9)
        assertEquals(6.020599913,m.energyContrastDb!!,1e-8)
    }
    @Test fun zeroBaseline(){
        val a=SignalAnalysis()
        for(i in 0..600) a.add(i*20_000_000L,0.0,0.0,0.0)
        assertNull(a.metrics()!!.energyContrastDb)
    }
}
