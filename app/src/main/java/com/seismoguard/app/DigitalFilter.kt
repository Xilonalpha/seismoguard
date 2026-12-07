package com.seismoguard.app

import kotlin.math.*

/** Causal second-order Butterworth sections for uniformly sampled acceleration.
 * Each call starts with zero state. Initial transient must not be interpreted as an event.
 */
object DigitalFilter {
    enum class Kind { LOW_PASS, HIGH_PASS }
    fun apply(input: DoubleArray, hz: Double, cutoff: Double, kind: Kind): DoubleArray {
        require(hz.isFinite() && hz>0 && cutoff.isFinite() && cutoff>0 && cutoff<hz/2)
        require(input.all { it.isFinite() })
        val w=2*PI*cutoff/hz
        val c=cos(w)
        val alpha=sin(w)/sqrt(2.0)
        val a0=1+alpha
        val a1=-2*c/a0
        val a2=(1-alpha)/a0
        val b0=(if(kind==Kind.LOW_PASS) (1-c)/2 else (1+c)/2)/a0
        val b1=if(kind==Kind.LOW_PASS) 2*b0 else -2*b0
        var z1=0.0; var z2=0.0
        return DoubleArray(input.size){ i ->
            val x=input[i]
            val y=b0*x+z1
            z1=b1*x-a1*y+z2
            z2=b0*x-a2*y
            require(y.isFinite() && z1.isFinite() && z2.isFinite())
            y
        }
    }
    /** Cascaded high/low sections; not a single fourth-order Butterworth bandpass design. */
    fun bandPass(input:DoubleArray,hz:Double,low:Double,high:Double):DoubleArray {
        require(low<high)
        return apply(apply(input,hz,low,Kind.HIGH_PASS),hz,high,Kind.LOW_PASS)
    }
    /** Offline forward/backward cascade; endpoint transients remain. */
    fun zeroPhaseBandPass(input:DoubleArray,hz:Double,low:Double,high:Double):DoubleArray {
        require(input.size>=64)
        val pad=15 // two second-order sections, odd reflection
        val extended=DoubleArray(input.size+2*pad){i ->
            when {
                i<pad -> 2*input.first()-input[pad-i]
                i>=pad+input.size -> 2*input.last()-input[input.lastIndex-(i-pad-input.size+1)]
                else -> input[i-pad]
            }
        }
        val first=bandPass(extended,hz,low,high)
        return bandPass(first.reversedArray(),hz,low,high).reversedArray().copyOfRange(pad,pad+input.size)
    }
}
