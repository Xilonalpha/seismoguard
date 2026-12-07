package com.seismoguard.app

import kotlin.math.*
import java.util.ArrayDeque

/** Timestamp-aware, experimental signal metrics; no seismic phase inference. */
class SignalAnalysis {
    data class Sample(val t: Long, val x: Double, val y: Double, val z: Double)
    data class Metrics(val hz: Double, val ratio: Double?, val dominantHz: Double?, val rms: Double, val spectrum: Spectrum? = null, val welch: Spectrum? = null, val welchSegments: Int = 0, val noiseRms: Double? = null, val energyContrastDb: Double? = null)
    /** One-sided summed XYZ acceleration periodogram, (m/s²)²/Hz. */
    data class Spectrum(val binHz: Double, val density: List<Double>)
    private val samples = ArrayDeque<Sample>()
    fun reset() = samples.clear()
    fun add(t: Long, x: Double, y: Double, z: Double) {
        if (t < 0 || !x.isFinite() || !y.isFinite() || !z.isFinite()) return
        samples.lastOrNull()?.let { if (t <= it.t || t-it.t > 250_000_000L) samples.clear() }
        samples.addLast(Sample(t,x,y,z))
        while (samples.size > 4096 || t-samples.first().t > 12_000_000_000L) samples.removeFirst()
    }
    fun metrics(): Metrics? {
        val a=samples.toList(); if(a.size<64) return null
        val end=a.last().t; val duration=(end-a.first().t)/1e9
        if(duration<2) return null
        val hz=(a.size-1)/duration
        fun energy(s: Sample)=s.x*s.x+s.y*s.y+s.z*s.z
        val recent=a.filter { end-it.t<=1_000_000_000L }
        val baseline=a.filter { end-it.t in 1_000_000_001L..11_000_000_000L }
        val sta=recent.map(::energy).average()
        val lta=baseline.map(::energy).average()
        val ratio=if(duration>=11 && lta.isFinite() && lta>1e-12) sta/lta else null
        // Resample onto a uniform grid before windowed FFT. No interpolation across large gaps.
        val n=128
        val intervals=a.zipWithNext().map { (u,v)->v.t-u.t }.sorted()
        val median=intervals[(intervals.size-1)/2]/2.0+intervals[intervals.size/2]/2.0
        val spectralHz=1e9/median
        val step=median
        val origin=a.first().t
        val start=(end-origin)-(n-1)*step
        var dominant: Double?=null
        var spectrum: Spectrum?=null
        fun periodogram(start:Double): DoubleArray? {
        val finish=start+(n-1)*step
        if(start>=0 && spectralHz>=10 && a.zipWithNext().filter { (u,v)->v.t-origin>=start && u.t-origin<=finish }.all { (u,v)->(v.t-u.t).toDouble() in (0.5*step)..(1.5*step) }) {
            val power=DoubleArray(n/2+1); var j=0
            val axes=Array(3){DoubleArray(n)}
            for(i in 0 until n){
                val t=start+i*step
                while(j<a.size-2 && a[j+1].t-origin<t) j++
                val u=a[j]; val v=a[j+1]; val f=((t-(u.t-origin))/(v.t-u.t)).coerceIn(0.0,1.0)
                axes[0][i]=u.x+f*(v.x-u.x); axes[1][i]=u.y+f*(v.y-u.y); axes[2][i]=u.z+f*(v.z-u.z)
            }
            val window=DoubleArray(n){i->.5-.5*cos(2*PI*i/(n-1))}
            val normalization=spectralHz*window.sumOf { it*it }
            for(axis in axes){
                val mean=axis.average(); val re=DoubleArray(n){i->(axis[i]-mean)*window[i]}; val im=DoubleArray(n)
                fft(re,im); for(k in 0..n/2) power[k]+=(re[k]*re[k]+im[k]*im[k])*(if(k==0 || k==n/2) 1.0 else 2.0)/normalization
            }
            if(power.all { it.isFinite() }) return power
        }
        return null
        }
        val latest=periodogram(start)
        if(latest!=null){
            spectrum=Spectrum(spectralHz/n,latest.toList())
            val k=(1 until n/2).maxByOrNull { latest[it] }!!
            if(latest[k]>1e-12) dominant=k*spectralHz/n
        }
        val sum=DoubleArray(n/2+1)
        var count=0
        for(i in 0 until 8){
            val offset=start-i*(n/2)*step
            if(offset<0)break
            val power=periodogram(offset) ?: continue
            for(k in sum.indices)sum[k]+=power[k]
            count++
        }
        val welch=if(count>=2 && sum.all { it.isFinite() }) Spectrum(spectralHz/n,sum.map { it/count }) else null
        val noiseRms=if(duration>=11 && lta.isFinite() && lta>=0) sqrt(lta) else null
        // Recent-to-baseline energy contrast, not an independently measured SNR.
        val contrast=if(noiseRms!=null && lta>0 && sta>0 && sta.isFinite()) 10*(log10(sta)-log10(lta)) else null
        return Metrics(hz,ratio,dominant,sqrt(sta),spectrum,welch,count,noiseRms,contrast)
    }
    private fun fft(r:DoubleArray,i:DoubleArray){
        val n=r.size; var j=0
        for(k in 1 until n){var bit=n shr 1; while(j and bit !=0){j=j xor bit;bit=bit shr 1};j=j xor bit;if(k<j){val t=r[k];r[k]=r[j];r[j]=t}}
        var len=2
        while(len<=n){for(b in 0 until n step len) for(k in 0 until len/2){val angle=-2*PI*k/len;val c=cos(angle);val s=sin(angle);val u=b+k;val v=u+len/2;val x=r[v]*c-i[v]*s;val y=r[v]*s+i[v]*c;r[v]=r[u]-x;i[v]=i[u]-y;r[u]+=x;i[u]+=y};len*=2}
    }
}
