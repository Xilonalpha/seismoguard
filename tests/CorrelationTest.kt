import com.seismoguard.app.*
import kotlin.math.abs
fun main(){
 check(Correlation.distanceKm(0.0,0.0,0.0,0.0)==0.0)
 check(abs(Correlation.distanceKm(0.0,0.0,0.0,1.0)-111.195)<0.01)
 check(Correlation.distanceKm(0.0,179.9,0.0,-179.9)<23)
 val l=EarthquakeEvent(0,100000,0.0,0.0,10f,2f,null)
 val e=CatalogEvent("USGS","test",90000,"test",null,0.0,1.0,null)
 check(Correlation.candidates(l,listOf(e)).single().delaySeconds==10.0)
 check(Correlation.candidates(l.copy(latitude=null),listOf(e)).isEmpty())
 check(Correlation.candidates(l,listOf(e.copy(latitude=90.0))).isEmpty())
 check(Correlation.candidates(l,listOf(e.copy(utcMillis=200000))).isEmpty())
 val r=EventRecorder.Recording(20000000,listOf(MotionSample(0,0f,0f,9f),MotionSample(20000000,0f,0f,9f),MotionSample(40000000,0f,0f,9f)),true)
 val q=RecordingQuality.assess(r)
 check(q.hz==50.0);check(q.jitterMs==0.0);check(q.preSeconds==0.02);check(q.postSeconds==0.02);check(q.largestGapMs==20.0)
 println("12 correlation and quality checks passed")
}
