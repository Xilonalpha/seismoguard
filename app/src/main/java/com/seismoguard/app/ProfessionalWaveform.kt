package com.seismoguard.app
import java.time.Instant
import java.time.Duration
import kotlin.math.abs
/** Preserve record boundaries, gaps and overlaps; never interpolate missing observations. */
object ProfessionalWaveform {
    data class Segment(val record:MiniSeed3.Record,val endExclusive:Instant,val gapSeconds:Double?)
    fun load(bytes:ByteArray):Map<String,List<Segment>> =
        MiniSeedReader.parse(bytes).groupBy{it.source}.mapValues{(_,records)->
            var previous:Instant?=null
            records.sortedBy{it.start}.map{r->
                val duration=r.samples.size/r.hz
                require(duration.isFinite() && duration>0 && duration<=86400)
                val end=r.start.plusNanos((duration*1e9).toLong())
                val gap=previous?.let{Duration.between(it,r.start).let{d->d.seconds+d.nano/1e9}}
                previous=end
                Segment(r,end,gap)
            }
        }
    fun fetch(source:FdsnDataSelect.Source,net:String,sta:String,loc:String,cha:String,start:Instant,end:Instant):Map<String,List<Segment>> {
        val bytes=FdsnDataSelect.fetch(source,net,sta,loc,cha,start,end) ?: return emptyMap()
        val result=load(bytes)
        val expected="FDSN:"+net+"_"+sta+"_"+(if(loc=="--")"" else loc)+"_"+cha.toList().joinToString("_")
        require(result.keys.all{it==expected}){"Unexpected waveform source"}
        return result
    }
}
