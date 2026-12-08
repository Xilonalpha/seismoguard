package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test

/** Deterministic software fixtures, not observed earthquakes. */
class LiveOnsetEvidenceTest {
    private val samples = (0..50).map {
        MotionSample(it*10_000_000L, if(it%2==0) 0.1f else -0.1f, 0f, 0f)
    }
    private val pick = PhaseCandidates.Pick(500_000_000L, 5.0)

    @Test fun measuresLinearMotion() {
        val result = requireNotNull(LiveOnsetEvidence.assess(pick,samples))
        assertEquals(1.0,result.rectilinearity,1e-8)
        assertEquals(100.0,result.sampleRateHz,1e-8)
        assertEquals(10.0,result.largestGapMs,1e-8)
        assertEquals(51,result.sampleCount)
    }

    @Test fun futureSamplesCannotChangeEvidence() {
        val future = MotionSample(510_000_000L,100f,100f,100f)
        assertEquals(LiveOnsetEvidence.assess(pick,samples),
            LiveOnsetEvidence.assess(pick,samples+future))
    }

    @Test fun rejectsIncompleteAndInvalidWindows() {
        assertNull(LiveOnsetEvidence.assess(pick,samples.takeLast(10)))
        assertNull(LiveOnsetEvidence.assess(pick,samples.dropLast(1)))
        assertNull(LiveOnsetEvidence.assess(pick,samples+samples.last()))
        assertNull(LiveOnsetEvidence.assess(pick,samples.map { it.copy(x=Float.NaN) }))
        assertNull(LiveOnsetEvidence.assess(pick.copy(ratio=Double.NaN),samples))
    }
}
