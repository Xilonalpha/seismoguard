import com.seismoguard.app.SignalAnalysis
import kotlin.math.*
fun main(){
 val a=SignalAnalysis()
 repeat(600){k->a.add(k*20_000_000L,sin(2*PI*5*k/50),0.0,0.0)}
 val m=a.metrics()!!;check(abs(m.hz-50)<.001);check(abs(m.dominantHz!!-5)<.4);check(abs(m.rms-.707)<.03);check(abs(m.ratio!!-1)<.05)
 val w=m.welch!!
 check(m.welchSegments==8)
 check(abs(w.density.sum()*w.binHz-0.5)<0.03)
 val psd=m.spectrum!!
 check(psd.density.size==65)
 check(abs(psd.binHz-50.0/128)<1e-9)
 check(abs(psd.density.sum()*psd.binHz-0.5)<0.03)
 check(psd.density.all { it.isFinite() && it>=0 })
 a.add(20_000_000_000L,0.0,0.0,0.0);check(a.metrics()==null)
 val irregular=SignalAnalysis()
 var t=0L
 repeat(600){k-> t+=if(k%2==0) 10_000_000L else 30_000_000L; irregular.add(t,sin(2*PI*5*t/1e9),0.0,0.0)}
 check(irregular.metrics()!!.dominantHz==null)
 check(irregular.metrics()!!.spectrum==null)
 val shifted=SignalAnalysis()
 repeat(600){k->shifted.add(8_000_000_000_000_000L+k*20_000_000L,sin(2*PI*5*k/50),0.0,0.0)}
 val shiftedPsd=shifted.metrics()!!.spectrum!!
 check(shiftedPsd.density.zip(psd.density).all { (x,y)->abs(x-y)<1e-10 })
 println("PASS: sampling rate, FFT 5 Hz, RMS, STA/LTA, gap reset")
}
