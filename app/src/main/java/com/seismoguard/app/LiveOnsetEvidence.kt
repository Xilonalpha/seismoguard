package com.seismoguard.app

/** Device-relative evidence, not a phase classifier. All times are sensor elapsed nanoseconds. */
object LiveOnsetEvidence {
    data class Result(
        val onsetNanos: Long,
        val energyRatio: Double,
        val rectilinearity: Double,
        val variance: Double,
        val sampleRateHz: Double,
        val largestGapMs: Double,
        val sampleCount: Int
    )

    fun assess(pick: PhaseCandidates.Pick, samples: List<MotionSample>): Result? {
        if (pick.nanos < 0 || !pick.ratio.isFinite() || pick.ratio < 4.0) return null
        val window = samples.filter { it.nanos >= 0 && it.nanos <= pick.nanos &&
            pick.nanos-it.nanos <= 500_000_000L }
        if (window.size < 20 || window.last().nanos != pick.nanos) return null
        val span = window.last().nanos-window.first().nanos
        if (span < 350_000_000L) return null
        var maxGap = 0L
        for (i in 1 until window.size) {
            val gap = window[i].nanos-window[i-1].nanos
            if (gap <= 0 || gap > 500_000_000L) return null
            maxGap = maxOf(maxGap,gap)
        }
        val polarization = Polarization.assess(window) ?: return null
        val hz = (window.size-1)*1e9/span
        if (!hz.isFinite() || !polarization.rectilinearity.isFinite() ||
            !polarization.variance.isFinite()) return null
        return Result(pick.nanos,pick.ratio,polarization.rectilinearity,
            polarization.variance,hz,maxGap/1e6,window.size)
    }
}
