package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class ComparisonCaptureTest {
    private val before=ClockAnchor(0,1700000000000L,1000)
    private fun capture()=ComparisonCapture(before).apply{
        repeat(600){assertTrue(append(MotionSample(it*10000000L,0f,0f,1f)))}
    }
    @Test fun continuous(){val w=capture().finish(ClockAnchor(6000000000L,1700000006000L,1000));assertEquals(600,w.samples.size)}
    @Test(expected=IllegalArgumentException::class) fun clockJump(){capture().finish(ClockAnchor(6000000000L,1700000007000L,1000))}
    @Test(expected=IllegalArgumentException::class) fun duplicate(){val c=capture();assertFalse(c.append(MotionSample(0,0f,0f,1f)));c.finish(ClockAnchor(6000000000L,1700000006000L,1000))}
    @Test(expected=IllegalArgumentException::class) fun gap(){val c=capture();c.append(MotionSample(7000000000L,0f,0f,1f));c.finish(ClockAnchor(8000000000L,1700000008000L,1000))}
}
