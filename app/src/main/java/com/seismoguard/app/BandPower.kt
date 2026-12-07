package com.seismoguard.app
/** Discrete one-sided PSD bin sum; units (m/s²)², not mechanical energy. */
object BandPower {
    data class Result(val meanSquare:Double,val bins:Int,val resolutionHz:Double)
    fun integrate(s:SignalAnalysis.Spectrum,low:Double,high:Double):Result? {
        val df=s.binHz
        val p=s.density
        if(!df.isFinite() || df<=0 || p.size<2 || p.any{!it.isFinite() || it<0})return null
        val nyquist=(p.size-1)*df
        if(!nyquist.isFinite() || !low.isFinite() || !high.isFinite() || low<0 || high<=low || high>nyquist)return null
        var sum=0.0;var count=0
        for(i in p.indices){
            val f=i*df
            if(f>=low && (f<high || (high==nyquist && i==p.lastIndex))){
                sum+=p[i]*df;count++
            }
        }
        return if(count>0 && sum.isFinite()) Result(sum,count,df) else null
    }
}
