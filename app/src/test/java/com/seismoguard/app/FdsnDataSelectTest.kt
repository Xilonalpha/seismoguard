package com.seismoguard.app
import java.time.Instant
import org.junit.Test
import org.junit.Assert.*
class FdsnDataSelectTest {
    @Test fun url(){
        val u=FdsnDataSelect.queryUrl(FdsnDataSelect.Source.EARTHSCOPE,"IU","ANMO","","BHZ",Instant.EPOCH,Instant.EPOCH.plusSeconds(60))
        assertEquals("service.earthscope.org",u.host)
        assertTrue(u.query.contains("loc=--"))
        assertTrue(u.query.contains("nodata=204"))
    }
    @Test(expected=IllegalArgumentException::class) fun oversized(){
        FdsnDataSelect.queryUrl(FdsnDataSelect.Source.NCEDC,"BK","CMB","00","BHZ",Instant.EPOCH,Instant.EPOCH.plusSeconds(1801))
    }
}
