package com.seismoguard.app

/** Research pipeline, not an operational public warning service.
 * Caller must authenticate observations and independently establish clock accuracy. */
class RegionalResearchPipeline(
    private val detector: RegionalOnset,
    private val model: ExperimentalWarning.Model,
    private val maximumAgeMs: Long
) {
    init { require(maximumAgeMs in 1..60_000L) }
    data class Result(
        val candidate: RegionalOnset.Candidate,
        val hypothesis: ExperimentalWarning.Hypothesis?,
        val processedUtcMs: Long,
        val estimate: ExperimentalWarning.Estimate?
    )
    private var lastArrival = -1L
    @Synchronized fun accept(
        station: CollectiveGeometry.Station, ratio: Double,
        receivedUtcMs: Long, targetLat: Double, targetLon: Double,
        clock: () -> Long
    ): Result? {
        require(receivedUtcMs >= 0 && receivedUtcMs >= lastArrival)
        require(station.utcMs >= 0 && targetLat in -90.0..90.0 && targetLon in -180.0..180.0)
        lastArrival = receivedUtcMs
        if (station.utcMs > receivedUtcMs || receivedUtcMs-station.utcMs > maximumAgeMs) return null
        // RegionalOnset requires event-time order. Late packets are not reordered here.
        if (station.utcMs < lastEvent) return null
        val candidate = detector.accept(station,ratio)
        lastEvent = station.utcMs
        if (candidate == null) return null
        val hypothesis = ExperimentalWarning.locate(candidate,model)
        val processed = clock()
        require(processed >= receivedUtcMs)
        val estimate = hypothesis?.let { ExperimentalWarning.estimate(it,targetLat,targetLon,processed) }
        return Result(candidate,hypothesis,processed,estimate)
    }
    private var lastEvent = -1L
    @Synchronized fun reset() {
        detector.reset()
        lastArrival = -1L
        lastEvent = -1L
    }
}
