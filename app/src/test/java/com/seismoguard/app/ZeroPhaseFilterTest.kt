package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*
class ZeroPhaseFilterTest {
    @Test fun interiorPhase(){
        val x=DoubleArray(4000){sin(2*PI*3*it/100)}
        val y=DigitalFilter.zeroPhaseBandPass(x,100.0,1.0,10.0)
        var sine=0.0;var cosine=0.0
        for(i in 1000 until 3000){sine+=y[i]*x[i];cosine+=y[i]*cos(2*PI*3*i/100)}
        assertTrue(sine>800)
        assertTrue(abs(atan2(cosine,sine))<0.001)
    }
}
