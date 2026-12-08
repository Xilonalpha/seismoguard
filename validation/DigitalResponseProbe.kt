import com.seismoguard.app.*
fun main(){
    val stages=listOf(
        DigitalResponse.Stage(64.0,2.0,listOf(0.25,0.5,0.25)),
        DigitalResponse.Stage(64.0,1.5,listOf(0.2,0.1),listOf(1.0,-0.6,0.12)),
        DigitalResponse.Stage(64.0,1.0,DigitalResponse.expandFir(listOf(0.1,0.4),DigitalResponse.Symmetry.EVEN)),
        DigitalResponse.Stage(64.0,1.0,DigitalResponse.expandFir(listOf(0.1,0.2,0.4),DigitalResponse.Symmetry.ODD))
    )
    for((j,s) in stages.withIndex())for(i in 0..512){
        val f=i/16.0
        val h=s.evaluate(f)
        println("$j,$f,${h.re},${h.im}")
    }
}
