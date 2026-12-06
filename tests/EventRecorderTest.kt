import com.seismoguard.app.*
fun main() {
 fun s(t: Long) = MotionSample(t,1f,2f,3f)
 val r=EventRecorder(20,5)
 check(r.start(10,listOf(s(1),s(10))))
 check(!r.start(11,listOf(s(11))))
 check(r.add(s(10))==null)
 check(r.add(s(20))==null)
 val done=r.add(s(30))!!
 check(done.complete && done.samples.map{it.nanos}==listOf(1L,10L,20L,30L))
 check(r.finish()==null)
 check(r.start(40,listOf(s(40))))
 check(!r.finish()!!.complete)
 val bounded=EventRecorder(100,2)
 check(bounded.start(1,listOf(s(1))))
 check(!bounded.add(s(2))!!.complete)
 println("10 recorder checks passed")
}
