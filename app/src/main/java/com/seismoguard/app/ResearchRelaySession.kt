package com.seismoguard.app

/** Explicit research session. Network calls must run on a worker thread. */
class ResearchRelaySession(
    private val client:ResearchRelayClient,
    private val trusted:TrustedStations,
    private val pipeline:RegionalResearchPipeline
) {
    private var cursor=0L
    private val latest=mutableMapOf<String,Long>()
    private var lastPollUtcMs=0L
    @Synchronized fun submit(observation:SignedResearchOnset.Observation) {
        client.submit(SignedResearchOnset.encode(observation))
    }
    @Synchronized fun poll(targetLat:Double,targetLon:Double):List<RegionalResearchPipeline.Result> {
        require(targetLat in -90.0..90.0 && targetLon in -180.0..180.0)
        val pollUtcMs=System.currentTimeMillis()
        if(pollUtcMs<lastPollUtcMs) { pipeline.reset();latest.clear() }
        lastPollUtcMs=pollUtcMs
        // Revocation invalidates previously accumulated regional evidence.
        if(latest.keys.any { trusted.researchKey(it)==null }) {
            pipeline.reset()
            latest.clear()
        }
        val messages=client.poll(cursor)
        val results=mutableListOf<RegionalResearchPipeline.Result>()
        for(message in messages) {
            val observation=SignedResearchOnset.verify(message.payload,trusted::researchKey)
            if(observation!=null) {
                val s=observation.station
                val now=System.currentTimeMillis()
                latest.entries.removeAll { now-it.value>60000L }
                if(s.utcMs<=now && now-s.utcMs<=60000L &&
                    s.utcMs>(latest[s.id]?:-1L) && (s.id in latest || latest.size<1000)) {
                    if(now<lastPollUtcMs) { pipeline.reset();latest.clear() }
                    lastPollUtcMs=now
                    val result=pipeline.accept(s,observation.ratio,now,targetLat,targetLon,System::currentTimeMillis)
                    latest[s.id]=s.utcMs
                    if(result!=null && result.candidate.stations.all { trusted.researchKey(it.id)!=null })results.add(result)
                }
            }
            cursor=message.id
        }
        return results
    }
}
