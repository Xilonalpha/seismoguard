package com.seismoguard.app
import kotlin.math.*
/** Explicit digital coefficients in ascending powers of z^-1. No inferred normalization. */
object DigitalResponse {
    data class Stage(val inputHz:Double,val gain:Double,val numerator:List<Double>,val denominator:List<Double> = listOf(1.0)){
        init{
            require(inputHz.isFinite() && inputHz>0 && gain.isFinite() && gain!=0.0)
            require(numerator.size in 1..8192 && denominator.size in 1..8192)
            require(numerator.all{it.isFinite()} && denominator.all{it.isFinite()} && denominator.first()!=0.0)
        }
        fun evaluate(hz:Double):InstrumentResponse.Complex{
            require(hz.isFinite() && hz in 0.0..inputHz/2)
            val angle=-2*PI*(hz/inputHz)
            val z=InstrumentResponse.Complex(cos(angle),sin(angle))
            fun polynomial(c:List<Double>):InstrumentResponse.Complex{
                var h=InstrumentResponse.Complex(0.0,0.0)
                for(v in c.asReversed()){
                    val p=h*z
                    h=InstrumentResponse.Complex(p.re+v,p.im)
                }
                return h
            }
            return (polynomial(numerator)/polynomial(denominator))*InstrumentResponse.Complex(gain,0.0)
        }
    }
    enum class Symmetry { NONE, EVEN, ODD }
    fun expandFir(coefficients:List<Double>,symmetry:Symmetry):List<Double>{
        require(coefficients.size in 1..4096 && coefficients.all{it.isFinite()})
        return when(symmetry){
            Symmetry.NONE->coefficients.toList()
            Symmetry.EVEN->coefficients+coefficients.asReversed()
            Symmetry.ODD->coefficients+coefficients.dropLast(1).asReversed()
        }
    }
}
