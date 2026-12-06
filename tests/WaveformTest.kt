import com.seismoguard.app.*
fun main() {
 val w=Waveform(2)
 w.add(MotionSample(1,1f,2f,3f)); w.add(MotionSample(2,2f,3f,4f)); w.add(MotionSample(3,3f,4f,5f))
 check(w.snapshot().map{it.nanos}==listOf(2L,3L))
 w.add(MotionSample(4,Float.NaN,0f,0f)); check(w.snapshot().size==2)
 w.add(MotionSample(2,0f,0f,0f)); check(w.snapshot().last().nanos==3L)
 check(w.csv().lines()[1]=="2,2.0,3.0,4.0")
 println("4 waveform checks passed")
}
