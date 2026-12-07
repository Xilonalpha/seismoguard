package com.seismoguard.app

/** Offline analysis only: resample a contiguous raw XYZ window before filtering. */
object FilteredMotion {
    data class Result(val hz:Double,val samples:List<MotionSample>)
    fun bandPass(samples:List<MotionSample>,low:Double,high:Double,zeroPhase:Boolean=false):Result? {
        if(samples.size !in 64..15000 || samples.any { it.nanos<0 || !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() })return null
        val dt=samples.zipWithNext().map{(a,b)->b.nanos-a.nanos}
        if(dt.any{it<=0})return null
        val sorted=dt.sorted()
        val step=sorted[(sorted.size-1)/2]/2.0+sorted[sorted.size/2]/2.0
        if(dt.any{it<0.5*step || it>1.5*step})return null
        val hz=1e9/step
        if(!low.isFinite() || !high.isFinite() || low<=0 || high<=low || high>=hz/2)return null
        val origin=samples.first().nanos
        val count=((samples.last().nanos-origin)/step).toInt()+1
        if(count !in 64..15000)return null
        val axes=Array(3){DoubleArray(count)}
        var j=0
        for(i in 0 until count){
            val t=i*step
            while(j<samples.size-2 && samples[j+1].nanos-origin<t)j++
            val a=samples[j];val b=samples[j+1]
            val f=((t-(a.nanos-origin))/(b.nanos-a.nanos)).coerceIn(0.0,1.0)
            axes[0][i]=a.x.toDouble()+f*(b.x.toDouble()-a.x)
            axes[1][i]=a.y.toDouble()+f*(b.y.toDouble()-a.y)
            axes[2][i]=a.z.toDouble()+f*(b.z.toDouble()-a.z)
        }
        val filtered=try{axes.map{ axis ->
            val mean=axis.average()
            val centered=DoubleArray(axis.size){axis[it]-mean}
            if(zeroPhase) DigitalFilter.zeroPhaseBandPass(centered,hz,low,high) else DigitalFilter.bandPass(centered,hz,low,high)
        }}catch(e:IllegalArgumentException){return null}
        val out=List(count){i->MotionSample(origin+(i*step).toLong(),filtered[0][i].toFloat(),filtered[1][i].toFloat(),filtered[2][i].toFloat())}
        if(out.any{!it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite()})return null
        return Result(hz,out)
    }
}
