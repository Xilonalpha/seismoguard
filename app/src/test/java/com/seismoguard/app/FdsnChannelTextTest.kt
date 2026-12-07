package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class FdsnChannelTextTest {
    @Test fun channel(){
        val row="XX|TEST||HNZ|10|20|30|0|0|-90|Fixture|1000|1|M/S**2|100|2020-01-01T00:00:00|"
        val r=FdsnChannelText.parse(row+"\n"+row.replace("|100|","|-100|"))
        assertEquals(1,r.channels.size)
        assertEquals(1,r.rejected)
        assertEquals(100.0,r.channels.single().sampleRate!!,0.0)
        assertEquals("",r.channels.single().location)
        assertNull(r.channels.single().end)
    }
}
