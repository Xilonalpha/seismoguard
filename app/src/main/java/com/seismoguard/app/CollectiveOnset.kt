package com.seismoguard.app

/** Exploratory coincidence detector. Not a P classifier or public warning trigger.
 * Input timestamps must share an independently synchronized clock.
 * Station identities must be authenticated by the caller. */
class CollectiveOnset(private val windowMs: Long, private val minimumStations: Int) {
    data class Observation(val station: String, val utcMs: Long, val ratio: Double)
    data class Candidate(val decisionUtcMs: Long, val observations: List<Observation>)
    private val recent = java.util.ArrayDeque<Observation>()
    private var lastTime = -1L
    private var active = false
    init {
        require(windowMs in 1..60_000L)
        require(minimumStations in 2..1000)
    }
    @Synchronized fun accept(o: Observation): Candidate? {
        require(o.station.isNotBlank() && o.utcMs >= 0 && o.utcMs >= lastTime)
        require(o.ratio.isFinite() && o.ratio >= 4.0)
        lastTime = o.utcMs
        while (recent.isNotEmpty() && o.utcMs-recent.peekFirst().utcMs > windowMs) {
            recent.removeFirst()
        }
        if (recent.map { it.station }.distinct().size < minimumStations) active = false
        // Keep only the most recent observation per station.
        val iterator = recent.iterator()
        while (iterator.hasNext()) if (iterator.next().station == o.station) iterator.remove()
        recent.addLast(o)
        if (recent.size > 10000) {
            recent.clear()
            active = false
            return null
        }
        if (recent.size < minimumStations || active) return null
        active = true
        return Candidate(o.utcMs, recent.toList())
    }
    @Synchronized fun reset() {
        recent.clear()
        lastTime = -1L
        active = false
    }
}
