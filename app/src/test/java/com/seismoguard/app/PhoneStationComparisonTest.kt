package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import java.time.Instant
import kotlin.math.*
class PhoneStationComparisonTest {
    @Test fun verticalComparison(){
        val n=2000;val hz=100.0;val start=Instant.parse("2020-01-01T00:00:00Z")
        val values=DoubleArray(n){sin(2*PI*3*it/hz)}
        val samples=List(n){MotionSample(it*10_000_000L,0f,0f,values[it].toFloat())}
        val anchor=ClockAnchor(20_000_000_000L,start.toEpochMilli()+20000,1000)
        val raw=MiniSeed3.Record("FDSN:XX_TEST__B_H_Z",start,hz,0,3,0,values.copyOf())
        val calibrated=CalibratedWaveform.Result(values,"m/s²",hz,0.5,15.0,0.001,listOf(0.5,1.0,10.0,15.0),0.05)
        val result=PhoneStationComparison.compare(samples,anchor,doubleArrayOf(1.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,1.0),0.0,GeographicMotion.Calibration(DoubleArray(3),DoubleArray(3){1.0}),ProfessionalCalibration.Result(raw,calibrated),1.0,8.0,0.1)
        assertTrue(result.zeroLag.correlation>0.95)
        assertNull(result.zeroLag.clockUncertaintySeconds)
    }
}
