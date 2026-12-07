package com.seismoguard.app
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test
import org.junit.Assert.*
class MiniSeed3Test {
    private fun fixture():ByteArray {
        val id="FDSN:XX_TEST__H_N_Z".toByteArray()
        val b=ByteBuffer.allocate(40+id.size+8).order(ByteOrder.LITTLE_ENDIAN)
        b.put(0,77.toByte());b.put(1,83.toByte());b.put(2,3.toByte())
        b.putShort(8,2020.toShort());b.putShort(10,1.toShort());b.put(15,3.toByte())
        b.putDouble(16,100.0);b.putInt(24,2);b.put(33,id.size.toByte());b.putInt(36,8)
        b.position(40);b.put(id);b.putInt(-42);b.putInt(123)
        b.putInt(28,MiniSeed3.crc(b.array(),0,b.capacity()).toInt())
        return b.array()
    }
    @Test fun decode(){
        val r=MiniSeed3.parse(fixture()).single()
        assertArrayEquals(doubleArrayOf(-42.0,123.0),r.samples,0.0)
        assertEquals(100.0,r.hz,0.0)
    }
    @Test fun corruption(){
        val a=fixture();a[a.lastIndex]=0x7f
        assertTrue(runCatching{MiniSeed3.parse(a)}.isFailure)
        assertTrue(runCatching{MiniSeed3.parse(a.copyOf(40))}.isFailure)
    }
}
