package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class LivePhaseWindowTest {
    private fun sample(i:Int)=MotionSample(i*10_000_000L,sin(i*.1).toFloat(),cos(i*.2).toFloat(),sin(i*.3).toFloat())
    @Test fun warmupAndCadence(){
        val b=LivePhaseWindow()
        for(i in 0 until 3000)assertNull(b.append(sample(i)))
        val first=b.append(sample(3000))!!
        assertEquals(3001,first.size)
        assertEquals(0L,LivePhaseWindow.prepare(first)!!.startNs)
        for(i in 3001 until 3200)assertNull(b.append(sample(i)))
        val second=b.append(sample(3200))!!
        assertEquals(2_000_000_000L,LivePhaseWindow.prepare(second)!!.startNs)
        assertEquals(32_000_000_000L,second.last().nanos)
    }
    @Test fun gapRestartsWarmup(){
        val b=LivePhaseWindow()
        for(i in 0..3000)b.append(sample(i))
        assertNull(b.append(sample(3002)))
        for(i in 3003 until 6002)assertNull(b.append(sample(i)))
        assertNotNull(b.append(sample(6002)))
    }
    @Test fun invalidAndReset(){
        val b=LivePhaseWindow()
        for(i in 0..3000)b.append(sample(i))
        assertNull(b.append(MotionSample(30_010_000_000L,Float.NaN,0f,0f)))
        assertNull(b.append(sample(3002)))
        b.reset()
        assertNull(b.append(sample(0)))
        assertNull(LivePhaseWindow.prepare(emptyList()))
    }
    @Test fun measured95HzStreamIsNotSilentlyUpsampled(){
        val step=10_504_202L
        val samples=(0..2950).map { i ->
            MotionSample(i*step,sin(i*.1).toFloat(),cos(i*.2).toFloat(),sin(i*.3).toFloat())
        }
        assertNull(LivePhaseWindow.prepare(samples))
    }
    @Test fun slightlyFasterNativeStreamIsAccepted(){
        val step=9_800_000L
        val samples=(0..3100).map { i ->
            MotionSample(i*step,sin(i*.1).toFloat(),cos(i*.2).toFloat(),sin(i*.3).toFloat())
        }
        val window=LivePhaseWindow.prepare(samples)!!
        assertEquals(3001,window.channels[0].size)
        assertTrue(window.channels.all { channel -> channel.all { it.isFinite() } })
    }
    @Test fun experimentalNearNativeInterpolationPreservesSourceRate(){
        val step=10_504_202L
        val samples=(0..2950).map { i ->
            MotionSample(i*step,sin(i*.1).toFloat(),cos(i*.2).toFloat(),sin(i*.3).toFloat())
        }
        val w=PhaseNetInput.prepare(samples,0L,allowNearNativeUpsampling=true)!!
        assertEquals(95.2,w.sourceRateHz,0.001)
        assertEquals(3,w.channels.size)
        for(c in w.channels){
            assertEquals(3001,c.size)
            assertTrue(c.all { it.isFinite() })
            assertEquals(0.0,c.map { it.toDouble() }.average(),1e-6)
            assertEquals(1.0,c.map { it.toDouble()*it }.average(),1e-6)
        }
        assertNull(PhaseNetInput.prepare(samples,0L))
        assertNull(PhaseNetInput.prepare(samples.take(1000),0L,allowNearNativeUpsampling=true))
        assertNull(PhaseNetInput.prepare(samples.filterIndexed { i,_ -> i!=100 },0L,allowNearNativeUpsampling=true))
    }
    @Test fun experimentalModeRejects80Hz(){
        val samples=(0..2500).map { i ->
            MotionSample(i*12_500_000L,sin(i*.1).toFloat(),cos(i*.2).toFloat(),sin(i*.3).toFloat())
        }
        assertNull(PhaseNetInput.prepare(samples,0L,allowNearNativeUpsampling=true))
    }
}
