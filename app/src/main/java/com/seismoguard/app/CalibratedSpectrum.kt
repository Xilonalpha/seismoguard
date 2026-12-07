package com.seismoguard.app
import kotlin.math.*
/** Band-limited PSD correction, not a reconstructed physical waveform. */
object CalibratedSpectrum {
    data class Bin(val hz:Double,val density:Double?)
    data class Result(val units:String,val bins:List<Bin>,val rejected:Int)
    fun correct(raw:SignalAnalysis.Spectrum,response:ResponseCascade.Amplitude,low:Double,high:Double,minRelativeAmplitude:Double):Result{
        require(raw.binHz.isFinite() && raw.binHz>0 && raw.density.size in 2..65537)
        require(raw.density.all{it.isFinite() && it>=0})
        require(low.isFinite() && high.isFinite() && low>0 && high>low && high<=response.sampleHz/2)
        require(minRelativeAmplitude.isFinite() && minRelativeAmplitude>0 && minRelativeAmplitude<=1)
        require(abs(raw.binHz*(raw.density.size-1)-response.sampleHz/2)<=response.sampleHz*1e-6)
        require(response.outputUnits.trim().uppercase(java.util.Locale.ROOT) in setOf("COUNT","COUNTS"))
        val units=when(response.inputUnits.trim().uppercase(java.util.Locale.ROOT)){
            "M"->"m²/Hz"
            "M/S"->"(m/s)²/Hz"
            "M/S**2","M/S^2","M/S/S"->"(m/s²)²/Hz"
            else->throw IllegalArgumentException("Unsupported physical units")
        }
        val amplitudes=raw.density.indices.map{i->val f=i*raw.binHz;if(f in low..high)response.at(f) else null}
        val peak=amplitudes.filterNotNull().maxOrNull() ?: throw IllegalArgumentException("Empty band")
        require(peak>0)
        val floor=peak*minRelativeAmplitude
        val bins=raw.density.mapIndexed{i,p->
            val h=amplitudes[i]
            val v=if(h!=null && h>0 && h>=floor)(p/h/h).takeIf{it.isFinite()} else null
            Bin(i*raw.binHz,v)
        }
        require(bins.any{it.density!=null})
        return Result(units,bins,bins.count{it.density==null})
    }
}
