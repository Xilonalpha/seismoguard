package com.seismoguard.app
import java.time.Duration
import kotlin.math.abs
/** Merge only matching epochs and contiguous sample grids; retain all observations. */
object ContinuousRecords {
    fun assemble(records:List<MiniSeed3.Record>,metadata:List<StationXml.Channel>):List<MiniSeed3.Record>{
        val out=mutableListOf<MiniSeed3.Record>()
        for(group in records.groupBy{it.source}.values){
            var first:MiniSeed3.Record?=null
            var epoch:StationXml.Channel?=null
            val parts=mutableListOf<DoubleArray>()
            var count=0
            fun flush(){
                val f=first ?: return
                val samples=DoubleArray(count);var pos=0
                for(part in parts){part.copyInto(samples,pos);pos+=part.size}
                out.add(f.copy(samples=samples))
                first=null;epoch=null;parts.clear();count=0
            }
            for(r in group.sortedBy{it.start}){
                require(r.hz.isFinite() && r.hz>0 && r.samples.size in 1..131072 && r.samples.all{it.isFinite()})
                val e=requireNotNull(InstrumentResponse.matchingChannel(r,metadata))
                val f=first
                if(f!=null){
                    val d=Duration.between(f.start,r.start)
                    val elapsed=d.seconds+d.nano/1e9
                    val error=abs(elapsed-count/f.hz)
                    val tolerance=minOf(0.000001,0.01/f.hz)
                    if(e!==epoch || r.hz!=f.hz || r.flags!=f.flags || r.encoding!=f.encoding || r.publication!=f.publication || error>tolerance || count+r.samples.size>131072)flush()
                }
                if(first==null){first=r;epoch=e}
                parts.add(r.samples);count+=r.samples.size
            }
            flush()
        }
        return out
    }
}
