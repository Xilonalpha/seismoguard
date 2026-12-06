import com.seismoguard.app.SeismoDetector
fun main() {
 var count=0; var t=0L
 val d=SeismoDetector { peak, onset -> check(peak>=1.2f); check(onset>=0); count++ }
 repeat(600) { d.onAccelerometer(0f,0f,9.81f,t); t+=20_000_000 }
 check(d.isStationary()); check(count==0)
 repeat(5) { d.onAccelerometer(3f,0f,9.81f,t); t+=20_000_000 }
 check(count==1)
 repeat(100) { d.onAccelerometer(3f,0f,9.81f,t); t+=20_000_000 }
 check(count==1)
 check(d.onAccelerometer(Float.NaN,0f,0f,t).isNaN())
 println("PASS: stationary, horizontal vibration, cooldown, invalid sample")
}
