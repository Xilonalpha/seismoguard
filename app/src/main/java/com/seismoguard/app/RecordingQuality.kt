package com.seismoguard.app
import kotlin.math.*
object RecordingQuality {
    data class Report(val count:Int,val durationSeconds:Double,val hz:Double?,val largestGapMs:Double?,val jitterMs:Double?,val peakRaw:Double?,val preSeconds:Double,val postSeconds:Double)
    fun assess(r:EventRecorder.Recording):Report {
        val s=r.samples; require(s.isNotEmpty()); require(s.all { it.nanos>=0 && it.x.isFinite() && it.y.isFinite() && it.z.isFinite() }); require(s.zipWithNext().all { (a,b)->b.nanos>a.nanos }); require(r.trigger in s.first().nanos..s.last().nanos)
        val gaps=s.zipWithNext { a,b -> (b.nanos-a.nanos)/1e6 }; val duration=(s.last().nanos-s.first().nanos)/1e9
        val mean=gaps.takeIf{it.isNotEmpty()}?.average()
        return Report(s.size,duration,if(duration>0)(s.size-1)/duration else null,gaps.maxOrNull(),mean?.let{m->sqrt(gaps.map{(it-m).pow(2)}.average())},s.maxOfOrNull{sqrt(it.x.toDouble().pow(2)+it.y.toDouble().pow(2)+it.z.toDouble().pow(2))},(r.trigger-s.first().nanos)/1e9,(s.last().nanos-r.trigger)/1e9)
    }
}
