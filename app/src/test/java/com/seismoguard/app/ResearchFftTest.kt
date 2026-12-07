package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import kotlin.math.*
class ResearchFftTest {
    @Test fun roundTrip(){
        val x=DoubleArray(128){sin(it*0.2)+it*0.01};val r=x.copyOf();val i=DoubleArray(128)
        ResearchFft.transform(r,i);ResearchFft.transform(r,i,true)
        assertArrayEquals(x,r,1e-10);assertArrayEquals(DoubleArray(128),i,1e-10)
    }
    @Test fun reconstruction(){
        val raw=DoubleArray(4096){2*sin(2*PI*8*it/128)}
        val original=raw.copyOf()
        val h=ResponseInverse.Transfer("m/s",128.0){InstrumentResponse.Complex(2.0,0.0)}
        val out=CalibratedWaveform.reconstruct(raw,h,listOf(2.0,4.0,12.0,16.0),0.001)
        for(i in 1024 until 3072)assertEquals(raw[i]/2,out.samples[i],0.01)
        assertArrayEquals(original,raw,0.0)
    }
}
