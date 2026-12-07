package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class BandPowerTest {
    private val s=SignalAnalysis.Spectrum(1.0,listOf(0.0,2.0,3.0,4.0,1.0))
    @Test fun partition(){
        assertEquals(10.0,BandPower.integrate(s,0.0,4.0)!!.meanSquare,1e-12)
        assertEquals(2.0,BandPower.integrate(s,0.0,2.0)!!.meanSquare,1e-12)
        assertEquals(8.0,BandPower.integrate(s,2.0,4.0)!!.meanSquare,1e-12)
    }
    @Test fun invalid(){
        assertNull(BandPower.integrate(s,0.0,5.0))
        assertNull(BandPower.integrate(s,0.1,0.2))
        assertNull(BandPower.integrate(s,Double.NaN,2.0))
        assertNull(BandPower.integrate(SignalAnalysis.Spectrum(1.0,listOf(0.0,-1.0)),0.0,1.0))
    }
}
