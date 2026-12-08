package com.seismoguard.app
import kotlin.math.*
/** Windowed sinc low-pass; discard edge samples rather than invent padding. */
object TraceAntialias {
    fun filter(trace:TimedComparison.Trace,cutoff:Double,halfWidth:Int=128):TimedComparison.Trace {
        require(trace.hz.isFinite() && trace.hz>0 && cutoff.isFinite() && cutoff>0 && cutoff<trace.hz/2)
        require(halfWidth in 16..512 && trace.values.size in (2*halfWidth+32)..131072 && trace.values.all{it.isFinite()})
        val ratio=cutoff/trace.hz
        val kernel=DoubleArray(2*halfWidth+1){i->
            val k=i-halfWidth
            val sinc=if(k==0)2*ratio else sin(2*PI*ratio*k)/(PI*k)
            sinc*(0.42+0.5*cos(PI*k/halfWidth)+0.08*cos(2*PI*k/halfWidth))
        }
        val sum=kernel.sum();require(sum.isFinite() && abs(sum)>1e-12)
        val output=DoubleArray(trace.values.size-2*halfWidth){i->
            var v=0.0
            for(j in kernel.indices)v+=trace.values[i+j]*(kernel[j]/sum)
            v
        }
        require(output.all{it.isFinite()})
        return trace.copy(start=trace.start.plusNanos(round(halfWidth/trace.hz*1e9).toLong()),values=output)
    }
}
