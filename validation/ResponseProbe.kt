import com.seismoguard.app.*
import kotlin.math.*
fun main(){
    val stage=InstrumentResponse.AnalogStage(InstrumentResponse.Convention.RADIANS_PER_SECOND,1.0,2.0,listOf(InstrumentResponse.Complex(0.0,0.0)),listOf(InstrumentResponse.Complex(-2*PI,0.0)))
    for(i in 1..512){
        val f=i/32.0
        val h=stage.evaluate(f)
        println("$f,${h.re},${h.im}")
    }
}
