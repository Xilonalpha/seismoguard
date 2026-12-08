package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test

class PhaseWindowFeaturesTest {
    private fun samples(vertical:Boolean)=List(51){i->
        val a=if(i%2==0)1f else -1f
        MotionSample(i*10_000_000L,if(vertical)a else 0f,0f,if(vertical)0f else a)
    }
    @Test fun verticalAndHorizontal(){
        val v=PhaseWindowFeatures.extract(samples(true),500_000_000L,500_000_000L)!!
        val h=PhaseWindowFeatures.extract(samples(false),500_000_000L,500_000_000L)!!
        assertEquals(1.0,v.verticalEnergyFraction,1e-8)
        assertEquals(1.0,v.verticalAxisFraction,1e-8)
        assertEquals(0.0,h.verticalEnergyFraction,1e-8)
        assertEquals(0.0,h.verticalAxisFraction,1e-8)
        assertEquals(100.0,v.sampleRateHz,1e-8)
    }
    @Test fun futureDoesNotChangeFeatures(){
        val s=samples(true)
        assertEquals(PhaseWindowFeatures.extract(s,500_000_000L,500_000_000L),
            PhaseWindowFeatures.extract(s+MotionSample(510_000_000L,100f,100f,100f),500_000_000L,500_000_000L))
    }
    @Test fun rejectsGap(){
        assertNull(PhaseWindowFeatures.extract(samples(true).filterIndexed{i,_->i !in 10..20},500_000_000L,500_000_000L))
    }
}
