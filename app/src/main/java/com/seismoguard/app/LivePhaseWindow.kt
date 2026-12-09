package com.seismoguard.app

/** Calibrated ZNE only. No padding or future samples. */
class LivePhaseWindow {
    private val samples=java.util.ArrayDeque<MotionSample>()
    private var lastAttempt=-1L
    fun reset(){samples.clear();lastAttempt=-1L}
    fun append(s:MotionSample):List<MotionSample>? {
        if(s.nanos<0 || !s.x.isFinite() || !s.y.isFinite() || !s.z.isFinite()){reset();return null}
        val previous=samples.peekLast()
        if(previous!=null && (s.nanos<=previous.nanos || s.nanos-previous.nanos>15_000_000L))reset()
        samples.addLast(s)
        while(samples.size>4000 || s.nanos-samples.peekFirst().nanos>31_000_000_000L)samples.removeFirst()
        if(s.nanos-samples.peekFirst().nanos<30_000_000_000L)return null
        if(lastAttempt>=0 && s.nanos-lastAttempt<2_000_000_000L)return null
        lastAttempt=s.nanos
        return samples.toList()
    }
    companion object {
        fun prepare(samples:List<MotionSample>, allowNearNativeUpsampling:Boolean=false):PhaseNetInput.Window? {
            val end=samples.lastOrNull()?.nanos ?: return null
            return PhaseNetInput.prepare(samples,end-30_000_000_000L,allowNearNativeUpsampling=allowNearNativeUpsampling)
        }
    }
}
