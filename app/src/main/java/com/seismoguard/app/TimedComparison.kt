package com.seismoguard.app
import java.time.Instant
import java.time.Duration
import kotlin.math.*
/** Compare already band-limited acceleration traces on a shared UTC grid.
 * No event identification, clock correction or propagation model is implied.
 */
object TimedComparison {
    data class Trace(val start:Instant,val hz:Double,val values:DoubleArray,val units:String,val clockUncertaintySeconds:Double?)
    data class Result(val correlation:Double,val samples:Int,val gridHz:Double,val start:Instant,val clockUncertaintySeconds:Double?)
    private fun seconds(a:Instant,b:Instant)=Duration.between(a,b).let{it.seconds+it.nano/1e9}
    fun compare(a:Trace,b:Trace,gridHz:Double,bandHighHz:Double):Result{
        for(t in listOf(a,b)){
            require(t.units=="m/s²" && t.hz.isFinite() && t.hz>0 && t.values.size in 2..131072 && t.values.all{it.isFinite()})
            require(t.clockUncertaintySeconds==null || (t.clockUncertaintySeconds.isFinite() && t.clockUncertaintySeconds>=0))
        }
        require(gridHz.isFinite() && gridHz>0 && gridHz<=min(a.hz,b.hz))
        require(bandHighHz.isFinite() && bandHighHz>0 && bandHighHz<gridHz/2)
        val start=maxOf(a.start,b.start)
        val oa=seconds(a.start,start);val ob=seconds(b.start,start)
        val duration=min((a.values.size-1)/a.hz-oa,(b.values.size-1)/b.hz-ob)
        require(duration.isFinite() && duration>=0)
        val count=floor(duration*gridHz)+1
        require(count in 32.0..131072.0)
        val n=count.toInt()
        fun sample(t:Trace,offset:Double,i:Int):Double{
            val p=((offset+i/gridHz)*t.hz).coerceIn(0.0,t.values.lastIndex.toDouble())
            val j=floor(p).toInt();val w=p-j
            return t.values[j]*(1-w)+t.values[min(j+1,t.values.lastIndex)]*w
        }
        var mx=0.0;var my=0.0;var xx=0.0;var yy=0.0;var xy=0.0
        for(i in 0 until n){
            val x=sample(a,oa,i);val y=sample(b,ob,i)
            val dx=x-mx;val dy=y-my
            mx+=dx/(i+1);my+=dy/(i+1)
            xx+=dx*(x-mx);yy+=dy*(y-my);xy+=dx*(y-my)
        }
        require(xx.isFinite() && yy.isFinite() && xy.isFinite() && xx>0 && yy>0)
        val corr=xy/sqrt(xx)/sqrt(yy);require(corr.isFinite())
        val uncertainty=if(a.clockUncertaintySeconds!=null && b.clockUncertaintySeconds!=null)a.clockUncertaintySeconds+b.clockUncertaintySeconds else null
        return Result(corr.coerceIn(-1.0,1.0),n,gridHz,start,uncertainty)
    }
}
