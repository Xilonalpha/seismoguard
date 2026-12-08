package com.seismoguard.app

/** Replay calibrated acceleration in m/s², never raw instrument counts.
 * Caller must establish independent labels and data provenance. */
object OnsetReplay {
    enum class Label { P_ARRIVAL, VERIFIED_NEGATIVE }
    data class Trace(val id: String, val source: String, val label: Label,
        val referenceNs: Long?, val samples: List<MotionSample>)
    data class Result(val evaluation: OnsetEvaluation.Record,
        val source: String, val candidates: List<PhaseCandidates.Pick>)

    fun replay(trace: Trace): Result {
        require(trace.id.isNotBlank() && trace.source.isNotBlank())
        val s=trace.samples
        require(s.size>=2)
        require(s.all { it.nanos>=0 && it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
        // Reject discontinuous records rather than count missing time as monitored exposure.
        require(s.zipWithNext().all { (a,b) -> b.nanos>a.nanos && b.nanos-a.nanos<=500_000_000L })
        require(s.last().nanos-s.first().nanos>5_000_000_000L)
        val start=s.first().nanos+5_000_000_000L
        when(trace.label) {
            Label.P_ARRIVAL -> require(trace.referenceNs?.let { it in start..s.last().nanos }==true)
            Label.VERIFIED_NEGATIVE -> require(trace.referenceNs==null)
        }
        val detector=StreamingEnergyOnset()
        val picks=s.mapNotNull { detector.accept(it) }
        return Result(OnsetEvaluation.Record(trace.id,start,s.last().nanos,
            trace.referenceNs,picks.map { it.nanos }),trace.source,picks)
    }

    fun evaluate(traces: List<Trace>, toleranceNs: Long): OnsetEvaluation.Report =
        OnsetEvaluation.evaluate(traces.map { replay(it).evaluation },toleranceNs)
}
