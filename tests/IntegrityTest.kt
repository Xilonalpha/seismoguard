import com.seismoguard.app.*
fun main() {
 val r=EventRecorder(); fun s(t:Long)=MotionSample(t,1f,2f,3f)
 check(!r.start(2,listOf(s(2),s(1))))
 check(!r.start(3,listOf(s(1),s(2))))
 check(!r.start(1,listOf(MotionSample(1,Float.NaN,0f,0f))))
 check(r.start(2,listOf(s(1),s(2))))
 check(r.finish()!!.samples.size==2)
 val w=Waveform(); w.add(s(1)); w.clear(); check(w.snapshot().isEmpty())
 val a=SignalAnalysis(); repeat(600){a.add(it*20_000_000L,1.0,0.0,0.0)}; check(a.metrics()!=null); a.reset(); check(a.metrics()==null)
 println("8 integrity checks passed")
}
