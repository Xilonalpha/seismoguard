package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test

class OnsetEvaluationTest {
    @Test fun countsMatchesMissesAndNegativeExposure() {
        val records = listOf(
            OnsetEvaluation.Record("a",0,10_000_000_000L,5_000_000_000L,listOf(5_100_000_000L,8_000_000_000L)),
            OnsetEvaluation.Record("b",0,10_000_000_000L,5_000_000_000L,emptyList()),
            OnsetEvaluation.Record("c",0,3_600_000_000_000L,null,listOf(100L,200L))
        )
        val r=OnsetEvaluation.evaluate(records,200_000_000L)
        assertEquals(2,r.positives)
        assertEquals(1,r.matched)
        assertEquals(1,r.missed)
        assertEquals(3,r.unmatched)
        assertEquals(0.5,requireNotNull(r.recall),1e-9)
        assertEquals(2.0,requireNotNull(r.falseDetectionsPerHour),1e-9)
        assertEquals(0.1,r.delaysSeconds.single(),1e-9)
    }

    @Test fun undefinedMetricsRemainMissing() {
        val r=OnsetEvaluation.evaluate(emptyList(),0)
        assertNull(r.recall)
        assertNull(r.falseDetectionsPerHour)
    }

    @Test fun replayExcludesWarmup() {
        val samples=(0..1000).map { MotionSample(it*10_000_000L,if(it%2==0) 0.001f else -0.001f,0f,0f) }
        val trace=OnsetReplay.Trace("fixture","synthetic software test",OnsetReplay.Label.VERIFIED_NEGATIVE,null,samples)
        val r=OnsetReplay.evaluate(listOf(trace),0)
        assertEquals(5.0/3600,r.negativeHours,1e-12)
        assertEquals(0,r.negativeDetections)
    }

    @Test(expected=IllegalArgumentException::class)
    fun duplicateRecordsRejected() {
        val r=OnsetEvaluation.Record("a",0,100,null,emptyList())
        OnsetEvaluation.evaluate(listOf(r,r),0)
    }
}
