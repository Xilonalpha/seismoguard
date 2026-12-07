package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class ResponseInverseTest {
    @Test fun complexInverse(){
        val x=ResponseInverse.coefficient(InstrumentResponse.Complex(0.0,6.0),InstrumentResponse.Complex(0.0,2.0),0.001)
        assertEquals(3.0,x.re,1e-6);assertEquals(0.0,x.im,1e-12)
    }
    @Test fun nullResponse(){
        val x=ResponseInverse.coefficient(InstrumentResponse.Complex(3.0,4.0),InstrumentResponse.Complex(0.0,0.0),0.01)
        assertEquals(0.0,x.magnitude,0.0)
    }
    @Test fun regularization(){
        val x=ResponseInverse.coefficient(InstrumentResponse.Complex(1.0,0.0),InstrumentResponse.Complex(0.1,0.0),0.1)
        assertEquals(5.0,x.re,1e-12)
    }
}
