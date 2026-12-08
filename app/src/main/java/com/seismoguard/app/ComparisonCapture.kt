package com.seismoguard.app

/** Bounded capture for a stationary, explicitly calibrated phone.
 * Caller supplies actual sensor samples and bracketed clock reads.
 */
class ComparisonCapture(private val before:ClockAnchor,private val capacity:Int=6000){
    init { require(capacity in 512..15000) }
    private val samples=ArrayList<MotionSample>()
    private var invalid=false
    private var closed=false
    @Synchronized fun append(sample:MotionSample):Boolean{
        check(!closed)
        if(invalid)return false
        if(sample.nanos<before.elapsedNs || samples.size>=capacity ||
            !sample.x.isFinite() || !sample.y.isFinite() || !sample.z.isFinite() ||
            (samples.isNotEmpty() && sample.nanos<=samples.last().nanos)){
            invalid=true
            return false
        }
        samples.add(sample)
        return true
    }
    data class Window(val samples:List<MotionSample>,val anchor:ClockAnchor,val rotation:DoubleArray?=null,val calibration:GeographicMotion.Calibration?=null)
    @Synchronized fun finish(after:ClockAnchor):Window{
        check(!closed)
        closed=true
        require(!invalid && samples.size>=512)
        require(after.elapsedNs>=samples.last().nanos && before.agreesWith(after,20))
        require(after.estimate(samples.first().nanos)!=null)
        val intervals=samples.zipWithNext().map{(a,b)->b.nanos-a.nanos}.sorted()
        val median=intervals[intervals.size/2].toDouble()
        require(intervals.all{it.toDouble() in (0.5*median)..(1.5*median)})
        return Window(samples.toList(),after)
    }
}
