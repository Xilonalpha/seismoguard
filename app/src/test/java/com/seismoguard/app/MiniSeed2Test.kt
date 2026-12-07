package com.seismoguard.app
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test
import org.junit.Assert.*
class MiniSeed2Test {
    private fun fixture(second:Int):ByteArray {
        val b=ByteBuffer.allocate(256).order(ByteOrder.BIG_ENDIAN)
        b.put("000001D TEST   BHZXX".toByteArray())
        b.putShort(20,2020.toShort());b.putShort(22,1.toShort());b.put(26,second.toByte())
        b.putShort(30,2.toShort());b.putShort(32,1.toShort());b.putShort(34,1.toShort())
        b.put(39,1.toByte());b.putShort(44,56.toShort());b.putShort(46,48.toShort())
        b.putShort(48,1000.toShort());b.put(52,3.toByte());b.put(53,1.toByte());b.put(54,8.toByte())
        b.putInt(56,-12);b.putInt(60,34)
        return b.array()
    }
    @Test fun recordsAndGap(){
        val result=ProfessionalWaveform.load(fixture(0)+fixture(5)).values.single()
        assertEquals(2,result.size)
        assertArrayEquals(doubleArrayOf(-12.0,34.0),result[0].record.samples,0.0)
        assertEquals(3.0,result[1].gapSeconds!!,0.0)
    }
    @Test fun truncated(){assertTrue(runCatching{MiniSeedReader.parse(fixture(0).copyOf(200))}.isFailure)}
}
