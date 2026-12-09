package com.seismoguard.app

import java.io.Closeable
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Opt-in research monitor. No public warning notifications. */
class ResearchMonitor(
    private val session:ResearchRelaySession,
    private val targetLat:Double,
    private val targetLon:Double,
    private val onResult:(RegionalResearchPipeline.Result)->Unit,
    private val onError:(Exception)->Unit,
    private val calibrationExpiresUtcMs:Long=Long.MAX_VALUE
):Closeable {
    init { require(targetLat in -90.0..90.0 && targetLon in -180.0..180.0) }
    private val executor=ScheduledThreadPoolExecutor(1)
    private val pending=AtomicBoolean(false)
    private val closed=AtomicBoolean(false)
    init {
        executor.scheduleWithFixedDelay({
            if(!closed.get() && System.currentTimeMillis()<calibrationExpiresUtcMs) try {
                session.poll(targetLat,targetLon).forEach { if(!closed.get() && System.currentTimeMillis()<calibrationExpiresUtcMs) onResult(it) }
            } catch(e:Exception) { if(!closed.get()) onError(e) }
        },0,2,TimeUnit.SECONDS)
    }
    /** Requires independently established absolute UTC uncertainty, not GNSS elapsed component. */
    fun offer(observation:SignedResearchOnset.Observation):Boolean {
        if(closed.get() || System.currentTimeMillis()>=calibrationExpiresUtcMs || !pending.compareAndSet(false,true)) return false
        return try {
            executor.execute {
                try {
                    val age=System.currentTimeMillis()-observation.station.utcMs
                    if(!closed.get() && System.currentTimeMillis()<calibrationExpiresUtcMs && age in 0..60000L) session.submit(observation)
                } catch(e:Exception) { if(!closed.get()) onError(e) }
                finally { pending.set(false) }
            }
            true
        } catch(e:java.util.concurrent.RejectedExecutionException) {
            pending.set(false);false
        }
    }
    override fun close() {
        closed.set(true)
        executor.shutdownNow()
    }
}
