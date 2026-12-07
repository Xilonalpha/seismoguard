package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import kotlin.math.PI
class InstrumentResponseTest {
    @Test fun lowPass(){
        val s=InstrumentResponse.AnalogStage(InstrumentResponse.Convention.RADIANS_PER_SECOND,2*PI,1.0,emptyList(),listOf(InstrumentResponse.Complex(-2*PI,0.0)))
        assertEquals(1.0,s.evaluate(0.0).magnitude,1e-12)
        assertEquals(1/kotlin.math.sqrt(2.0),s.evaluate(1.0).magnitude,1e-12)
        assertEquals(-0.5,s.evaluate(1.0).im,1e-12)
    }
    @Test fun hertzConvention(){
        val s=InstrumentResponse.AnalogStage(InstrumentResponse.Convention.HERTZ,1.0,1.0,emptyList(),listOf(InstrumentResponse.Complex(-1.0,0.0)))
        assertEquals(0.5,s.evaluate(1.0).re,1e-12)
    }
}
