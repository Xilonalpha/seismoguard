package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class ResponseCascadeTest {
    private fun channel()=StationXml.Channel("XX","TEST","","BHZ",null,null,0.0,0.0,0.0,0.0,50.0,6.0,0.0,"M/S","COUNTS",
        listOf(StationXml.AnalogMetadata(1,"M/S","V",0.0,0.0,InstrumentResponse.AnalogStage(InstrumentResponse.Convention.HERTZ,1.0,2.0,emptyList(),emptyList()))),0,
        listOf(StationXml.DigitalMetadata(2,"V","COUNTS",2,0,0.0,0.0,0.0,DigitalResponse.Stage(100.0,3.0,listOf(1.0)))))
    @Test fun cascade(){assertEquals(6.0,ResponseCascade.build(channel()).at(10.0),1e-12)}
    @Test(expected=IllegalArgumentException::class) fun incomplete(){ResponseCascade.build(channel().copy(unsupportedStages=1))}
    @Test(expected=IllegalArgumentException::class) fun sensitivityMismatch(){ResponseCascade.build(channel().copy(sensitivity=10.0))}
    @Test(expected=IllegalArgumentException::class) fun rateMismatch(){ResponseCascade.build(channel().copy(sampleRate=40.0))}
    @Test(expected=IllegalArgumentException::class) fun unitMismatch(){ResponseCascade.build(channel().copy(inputUnits="M"))}
}
