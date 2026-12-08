import com.seismoguard.app.*
import java.io.File
fun main(args:Array<String>){
    val channel=StationXml.parse(File(args.single()).readBytes()).single()
    val transfer=ResponseInverse.build(channel)
    require(transfer.units=="m/s")
    for(i in 1..256){
        val f=i/16.0
        val h=transfer.at(f)
        println("$f,${h.re},${h.im}")
    }
}
