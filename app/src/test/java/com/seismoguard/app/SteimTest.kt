package com.seismoguard.app
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test
import org.junit.Assert.*
class SteimTest {
    @Test fun bothEncodings(){
        val b=ByteBuffer.allocate(64).order(ByteOrder.BIG_ENDIAN)
        b.putInt(0,1 shl 24);b.putInt(4,100);b.putInt(8,104);b.putInt(12,0x0002ff03)
        for(e in listOf(10,11))assertArrayEquals(doubleArrayOf(100.0,102.0,101.0,104.0),Steim.decode(b.array(),0,64,4,e),0.0)
        b.putInt(8,999)
        assertTrue(runCatching{Steim.decode(b.array(),0,64,4,10)}.isFailure)
    }
}
