package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*
class DigitalFilterTest {
    private fun tone(f:Double)=DoubleArray(2000){sin(2*PI*f*it/100)}
    private fun rms(x:DoubleArray)=sqrt(x.drop(500).map{it*it}.average())
    @Test fun frequencyResponse(){
        val low=tone(2.0); val high=tone(30.0); val original=low.copyOf()
        assertTrue(rms(DigitalFilter.apply(low,100.0,10.0,DigitalFilter.Kind.LOW_PASS))>0.65)
        assertTrue(rms(DigitalFilter.apply(high,100.0,10.0,DigitalFilter.Kind.LOW_PASS))<0.08)
        assertTrue(rms(DigitalFilter.bandPass(low,100.0,1.0,10.0))>0.6)
        assertTrue(rms(DigitalFilter.bandPass(high,100.0,1.0,10.0))<0.08)
        assertArrayEquals(original,low,0.0)
    }
    @Test(expected=IllegalArgumentException::class) fun rejectNyquist(){
        DigitalFilter.apply(tone(2.0),100.0,50.0,DigitalFilter.Kind.LOW_PASS)
    }
}
