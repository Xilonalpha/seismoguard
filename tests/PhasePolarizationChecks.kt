import com.seismoguard.app.*
fun main(){
 val s=(0..500).map{MotionSample(it*20_000_000L, kotlin.math.sin(it*.2).toFloat(),0f,9.8f)}
 val p=Polarization.assess(s)!!;check(p.rectilinearity>.999);check(kotlin.math.abs(p.axisX)>.999);check(Polarization.assess(s.map{it.copy(x=0f)})==null);check(Polarization.assess(s.reversed())==null);check(Polarization.assess(s.take(10))==null);check(PhaseCandidates.detect(s.reversed()).isEmpty());check(PhaseCandidates.detect(s.map{it.copy(x=0f)}).isEmpty());val burst=s.mapIndexed{i,v->v.copy(x=v.x*if(i in 350..380)20f else 1f)};check(PhaseCandidates.detect(burst).isNotEmpty());println("8 checks passed")
}
