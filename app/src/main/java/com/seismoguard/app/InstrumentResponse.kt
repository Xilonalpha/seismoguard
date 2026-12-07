package com.seismoguard.app
import kotlin.math.*
/** Analog pole-zero stage evaluation. Not a complete instrument response. */
object InstrumentResponse {
    data class Complex(val re:Double,val im:Double){
        init{require(re.isFinite() && im.isFinite())}
        operator fun minus(b:Complex)=Complex(re-b.re,im-b.im)
        operator fun times(b:Complex)=Complex(re*b.re-im*b.im,re*b.im+im*b.re)
        operator fun div(b:Complex):Complex{
            val d=b.re*b.re+b.im*b.im
            require(d.isFinite() && d>0)
            return Complex((re*b.re+im*b.im)/d,(im*b.re-re*b.im)/d)
        }
        val magnitude get()=hypot(re,im)
    }
    enum class Convention { RADIANS_PER_SECOND,HERTZ }
    data class AnalogStage(val convention:Convention,val normalization:Double,val gain:Double,val zeros:List<Complex>,val poles:List<Complex>){
        init{require(normalization.isFinite() && normalization!=0.0 && gain.isFinite() && gain!=0.0 && zeros.size<=128 && poles.size<=128)}
        fun evaluate(hz:Double):Complex{
            require(hz.isFinite() && hz>=0)
            val s=Complex(0.0,if(convention==Convention.RADIANS_PER_SECOND)2*PI*hz else hz)
            var h=Complex(normalization*gain,0.0)
            for(z in zeros)h=h*(s-z)
            for(p in poles)h=h/(s-p)
            return h
        }
    }
    /** Exact identity and epoch match; no guessed metadata or ambiguous epochs. */
    fun matchingChannel(record:MiniSeed3.Record,channels:List<StationXml.Channel>):StationXml.Channel? {
        val duration=record.samples.size/record.hz
        if(!duration.isFinite() || duration<=0 || duration>86400)return null
        val last=record.start.plusNanos(((record.samples.size-1)/record.hz*1e9).toLong())
        return channels.filter{c->
            val id="FDSN:"+c.network+"_"+c.station+"_"+c.location+"_"+c.code.toList().joinToString("_")
            id==record.source && c.start!=null && record.start>=c.start && (c.end==null || last<c.end) &&
                c.sampleRate!=null && abs(c.sampleRate-record.hz)<=record.hz*1e-6
        }.singleOrNull()
    }
}
