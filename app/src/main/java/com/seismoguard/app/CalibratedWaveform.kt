package com.seismoguard.app
import kotlin.math.*
/** Experimental band-limited inverse of one contiguous record. */
object CalibratedWaveform {
    data class Result(val samples:DoubleArray,val units:String,val hz:Double,val lowHz:Double,val highHz:Double,val relativeFloor:Double,val band:List<Double>,val taperFraction:Double)
    fun reconstruct(raw:DoubleArray,response:ResponseInverse.Transfer,band:List<Double>,relativeFloor:Double,taperFraction:Double=0.05):Result{
        require(raw.size in 64..131072 && raw.all{it.isFinite()})
        require(response.hz.isFinite() && response.hz>0)
        require(band.size==4 && band.all{it.isFinite()} && band.zipWithNext().all{it.first<it.second} && band.first()>0 && band.last()<response.hz/2)
        require(relativeFloor.isFinite() && relativeFloor>0 && relativeFloor<=1)
        require(taperFraction.isFinite() && taperFraction in 0.0..0.25)
        var n=1;while(n<raw.size*2)n*=2
        val re=DoubleArray(n);val im=DoubleArray(n)
        val mean=raw.average();require(mean.isFinite())
        val edge=(raw.size*taperFraction).toInt()
        for(i in raw.indices){
            val d=min(i,raw.lastIndex-i)
            val w=if(d<edge)0.5*(1-cos(PI*d/edge)) else 1.0
            re[i]=(raw[i]-mean)*w
        }
        ResearchFft.transform(re,im)
        val df=response.hz/n
        val hs=(1 until n/2).filter{it*df>band[0] && it*df<band[3]}.associateWith{response.at(it*df)}
        val peak=hs.values.maxOfOrNull{it.magnitude} ?: throw IllegalArgumentException("Empty band")
        val floor=peak*relativeFloor;require(floor.isFinite() && floor>0)
        re[0]=0.0;im[0]=0.0;re[n/2]=0.0;im[n/2]=0.0
        for(k in 1 until n/2){
            val f=k*df;val h=hs[k]
            val x=if(h==null)InstrumentResponse.Complex(0.0,0.0) else ResponseInverse.coefficient(InstrumentResponse.Complex(re[k],im[k]),h,floor)
            val w=when{h==null->0.0;f<band[1]->0.5*(1-cos(PI*(f-band[0])/(band[1]-band[0])));f>band[2]->0.5*(1-cos(PI*(band[3]-f)/(band[3]-band[2])));else->1.0}
            re[k]=x.re*w;im[k]=x.im*w;re[n-k]=re[k];im[n-k]=-im[k]
        }
        ResearchFft.transform(re,im,true)
        return Result(re.copyOf(raw.size),response.units,response.hz,band[0],band[3],relativeFloor,band.toList(),taperFraction)
    }
}
