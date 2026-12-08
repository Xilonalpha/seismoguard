package com.seismoguard.app
import kotlin.math.*
/** Diagnostic lag search on prefiltered traces. Positive lag shifts B later in UTC. */
object TraceLag {
    data class Result(val lagSeconds:Double,val correlation:Double,val samples:Int,val tested:Int)
    fun estimate(a:TimedComparison.Trace,b:TimedComparison.Trace,gridHz:Double,bandHighHz:Double,maxLagSeconds:Double):Result{
        require(gridHz.isFinite() && gridHz>0 && maxLagSeconds.isFinite() && maxLagSeconds>=0)
        val steps=floor(maxLagSeconds*gridHz)
        require(steps in 0.0..256.0)
        var best:Result?=null
        var tested=0
        for(k in -steps.toInt()..steps.toInt()){
            val lag=k/gridHz
            val shifted=b.copy(start=b.start.plusNanos(round(lag*1e9).toLong()))
            val r=runCatching{TimedComparison.compare(a,shifted,gridHz,bandHighHz)}.getOrNull() ?: continue
            tested++
            val old=best
            if(old==null || r.correlation>old.correlation+1e-12 || (abs(r.correlation-old.correlation)<=1e-12 && abs(lag)<abs(old.lagSeconds)))best=Result(lag,r.correlation,r.samples,0)
        }
        return requireNotNull(best).copy(tested=tested)
    }
}
