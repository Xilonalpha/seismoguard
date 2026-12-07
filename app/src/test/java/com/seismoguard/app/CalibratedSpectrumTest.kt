package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class CalibratedSpectrumTest {
    @Test fun physicalPsd(){
        val response=ResponseCascade.Amplitude("M/S","COUNTS",8.0){2.0}
        val r=CalibratedSpectrum.correct(SignalAnalysis.Spectrum(1.0,listOf(4.0,4.0,8.0,12.0,4.0)),response,1.0,3.0,0.01)
        assertEquals("(m/s)²/Hz",r.units)
        assertEquals(listOf(null,1.0,2.0,3.0,null),r.bins.map{it.density})
        assertEquals(2,r.rejected)
    }
    @Test fun weakResponse(){
        val response=ResponseCascade.Amplitude("M","COUNTS",8.0){if(it==2.0)0.00001 else 1.0}
        val r=CalibratedSpectrum.correct(SignalAnalysis.Spectrum(1.0,List(5){1.0}),response,1.0,3.0,0.01)
        assertNull(r.bins[2].density)
    }
    @Test(expected=IllegalArgumentException::class) fun mismatchedGrid(){
        CalibratedSpectrum.correct(SignalAnalysis.Spectrum(1.0,List(5){1.0}),ResponseCascade.Amplitude("M","COUNTS",10.0){1.0},1.0,3.0,0.01)
    }
}
