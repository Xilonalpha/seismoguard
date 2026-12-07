package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import java.time.Instant
import kotlin.math.*
class ProfessionalCalibrationTest {
    private val t=Instant.parse("2020-01-01T00:00:00Z")
    private val record=MiniSeed3.Record("FDSN:XX_TEST__B_H_Z",t,128.0,0,3,0,DoubleArray(4096){2*sin(2*PI*8*it/128)})
    private val channel=StationXml.Channel("XX","TEST","","BHZ",t.minusSeconds(1),null,0.0,0.0,0.0,0.0,128.0,2.0,1.0,"M/S","COUNTS",listOf(StationXml.AnalogMetadata(1,"M/S","COUNTS",1.0,1.0,InstrumentResponse.AnalogStage(InstrumentResponse.Convention.HERTZ,1.0,2.0,emptyList(),emptyList()))))
    @Test fun matching(){
        val r=ProfessionalCalibration.reconstruct(record,listOf(channel),listOf(2.0,4.0,12.0,16.0),0.001)
        assertSame(record,r.raw);assertEquals("m/s",r.calibrated.units)
        assertEquals(record.samples[1028]/2,r.calibrated.samples[1028],0.01)
    }
    @Test(expected=IllegalArgumentException::class) fun wrongEpoch(){
        ProfessionalCalibration.reconstruct(record,listOf(channel.copy(start=t.plusSeconds(1))),listOf(2.0,4.0,12.0,16.0),0.001)
    }
    @Test(expected=IllegalArgumentException::class) fun ambiguous(){
        ProfessionalCalibration.reconstruct(record,listOf(channel,channel),listOf(2.0,4.0,12.0,16.0),0.001)
    }
}
