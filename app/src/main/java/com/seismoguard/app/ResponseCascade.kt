package com.seismoguard.app
import kotlin.math.*
/** Restricted amplitude cascade. Phase is not certified for decimated instruments. */
object ResponseCascade {
    private data class Stage(val number:Int,val input:String,val output:String,val evaluate:(Double)->InstrumentResponse.Complex)
    class Amplitude internal constructor(val inputUnits:String,val outputUnits:String,val sampleHz:Double,private val response:(Double)->Double){
        fun at(hz:Double):Double{
            require(hz.isFinite() && hz in 0.0..sampleHz/2)
            return response(hz).also{require(it.isFinite() && it>=0)}
        }
    }
    fun build(c:StationXml.Channel,tolerance:Double=0.05):Amplitude{
        require(tolerance.isFinite() && tolerance in 0.0..0.1)
        require(c.unsupportedStages==0)
        val rate=requireNotNull(c.sampleRate);require(rate.isFinite() && rate>0)
        val input=requireNotNull(c.inputUnits);val output=requireNotNull(c.outputUnits)
        fun unit(s:String)=s.trim().uppercase(java.util.Locale.ROOT)
        fun sameRate(a:Double,b:Double)=abs(a-b)<=max(a,b)*1e-6
        val stages=(c.analogStages.map{Stage(it.number,it.inputUnits,it.outputUnits,it.transfer::evaluate)}+
            c.digitalStages.map{Stage(it.number,it.inputUnits,it.outputUnits,it.transfer::evaluate)}).sortedBy{it.number}
        require(stages.isNotEmpty() && stages.map{it.number}==(1..stages.size).toList())
        require(unit(input)==unit(stages.first().input) && unit(output)==unit(stages.last().output))
        require(stages.zipWithNext().all{(a,b)->unit(a.output)==unit(b.input)})
        val digital=c.digitalStages.sortedBy{it.number}
        require(digital.all{d->c.analogStages.none{it.number>d.number}})
        require(digital.zipWithNext().all{(a,b)->sameRate(a.transfer.inputHz/a.factor,b.transfer.inputHz)})
        if(digital.isNotEmpty())require(sameRate(digital.last().transfer.inputHz/digital.last().factor,rate))
        val response=Amplitude(input,output,rate){hz->
            stages.fold(1.0){v,s->v*s.evaluate(hz).magnitude}
        }
        val sensitivity=requireNotNull(c.sensitivity);val reference=requireNotNull(c.sensitivityHz)
        require(sensitivity.isFinite() && sensitivity>0)
        require(abs(response.at(reference)/sensitivity-1)<=tolerance)
        return response
    }
}
