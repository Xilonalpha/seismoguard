package com.seismoguard.app
import kotlin.math.*
/** Restricted complex inverse. Decimation and timing correction are deliberately excluded. */
object ResponseInverse {
    class Transfer internal constructor(val units:String,val hz:Double,private val evaluate:(Double)->InstrumentResponse.Complex){
        fun at(f:Double)=evaluate(f)
    }
    fun build(c:StationXml.Channel):Transfer{
        val amplitude=ResponseCascade.build(c)
        require(c.digitalStages.all{it.factor==1 && it.offset==0 && it.delay==0.0 && it.correction==0.0}){"Unsupported digital decimation or timing correction"}
        require(c.analogStages.all{it.normalizationHz==it.gainHz}){"Unsupported analog gain normalization frequency"}
        require(amplitude.outputUnits.trim().uppercase(java.util.Locale.ROOT) in setOf("COUNT","COUNTS"))
        val units=when(amplitude.inputUnits.trim().uppercase(java.util.Locale.ROOT)){
            "M"->"m";"M/S"->"m/s";"M/S**2","M/S^2","M/S/S"->"m/s²"
            else->throw IllegalArgumentException("Unsupported units")
        }
        return Transfer(units,amplitude.sampleHz){f->
            require(f.isFinite() && f in 0.0..amplitude.sampleHz/2)
            var h=InstrumentResponse.Complex(1.0,0.0)
            for(s in c.analogStages)h=h*s.transfer.evaluate(f)
            for(s in c.digitalStages)h=h*s.transfer.evaluate(f)
            h
        }
    }
    /** Tikhonov inverse for a single positive-frequency coefficient. */
    fun coefficient(y:InstrumentResponse.Complex,h:InstrumentResponse.Complex,floor:Double):InstrumentResponse.Complex{
        require(floor.isFinite() && floor>0)
        val scale=max(h.magnitude,floor)
        require(scale.isFinite())
        val a=h.re/scale;val b=h.im/scale;val r=floor/scale
        val d=a*a+b*b+r*r
        return InstrumentResponse.Complex((y.re/scale*a+y.im/scale*b)/d,(y.im/scale*a-y.re/scale*b)/d)
    }
}
