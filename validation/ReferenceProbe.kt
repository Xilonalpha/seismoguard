import com.seismoguard.app.*
import kotlin.math.*
fun main(){
    val x=DoubleArray(1024){i->sin(i*0.17)+0.3*cos(i*0.71)+(i%13)*0.01}
    val re=x.copyOf();val im=DoubleArray(x.size)
    ResearchFft.transform(re,im)
    val low=DigitalFilter.apply(x,100.0,8.0,DigitalFilter.Kind.LOW_PASS)
    val high=DigitalFilter.apply(x,100.0,0.5,DigitalFilter.Kind.HIGH_PASS)
    val band=DigitalFilter.bandPass(x,100.0,0.5,8.0)
    println("input,fft_real,fft_imag,low,high,band")
    for(i in x.indices)println(listOf(x[i],re[i],im[i],low[i],high[i],band[i]).joinToString(","))
}
