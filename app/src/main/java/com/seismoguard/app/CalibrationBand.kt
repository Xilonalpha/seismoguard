package com.seismoguard.app
/** Experimental engineering preset based on actual duration and sampling rate. */
object CalibrationBand {
    fun suggest(hz:Double,count:Int):List<Double>{
        require(hz.isFinite() && hz>0 && count in 64..131072)
        val df=hz/count
        val f1=maxOf(0.05,2*df)
        val f2=2*f1
        val f4=minOf(20.0,0.4*hz)
        val f3=0.75*f4
        require(f2<f3){"Insufficient duration or bandwidth"}
        return listOf(f1,f2,f3,f4)
    }
}
