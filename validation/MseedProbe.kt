import com.seismoguard.app.*
import java.io.File
fun main(args:Array<String>){
    val records=MiniSeedReader.parse(File(args.single()).readBytes())
    for(r in records)for(i in r.samples.indices){
        val time=r.start.plusNanos(kotlin.math.round(i/r.hz*1e9).toLong())
        println("${r.source},${time.epochSecond*1000000000L+time.nano},${r.hz},${r.samples[i]}")
    }
}
