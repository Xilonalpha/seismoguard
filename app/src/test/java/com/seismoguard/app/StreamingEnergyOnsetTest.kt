package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test

/** Synthetic unit-test fixtures only; not seismic observations or validation of P phases. */
class StreamingEnergyOnsetTest {
    private fun samples(burst: Boolean) = (0..1000).map { i ->
        val amplitude = if (burst && i in 650..670) 0.1f else 0.001f
        MotionSample(i * 10_000_000L, if (i % 2 == 0) amplitude else -amplitude, 0f, 0f)
    }

    @Test fun constantEnergyDoesNotTrigger() {
        val detector = StreamingEnergyOnset()
        assertTrue(samples(false).mapNotNull { detector.accept(it) }.isEmpty())
    }

    @Test fun burstMatchesBatchOnset() {
        val input = samples(true)
        val detector = StreamingEnergyOnset()
        val live = input.mapNotNull { detector.accept(it) }
        val batch = PhaseCandidates.detect(input)
        assertTrue(live.isNotEmpty())
        assertEquals(batch.map { it.nanos }, live.map { it.nanos })
        live.zip(batch).forEach { (a,b) -> assertEquals(b.ratio,a.ratio,1e-5) }
    }

    @Test fun gapRequiresNewBaseline() {
        val detector = StreamingEnergyOnset()
        samples(false).take(600).forEach { detector.accept(it) }
        val after = samples(true).take(400).map { it.copy(nanos = it.nanos + 20_000_000_000L) }
        assertTrue(after.mapNotNull { detector.accept(it) }.isEmpty())
    }

    @Test fun invalidSampleResetsBaseline() {
        val detector = StreamingEnergyOnset()
        samples(false).take(600).forEach { detector.accept(it) }
        assertNull(detector.accept(MotionSample(6_000_000_000L,Float.NaN,0f,0f)))
        assertNull(detector.accept(MotionSample(6_010_000_000L,1f,0f,0f)))
        assertNull(detector.accept(MotionSample(6_020_000_000L,-1f,0f,0f)))
    }
}
