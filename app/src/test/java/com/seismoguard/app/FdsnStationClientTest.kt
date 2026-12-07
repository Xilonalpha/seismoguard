package com.seismoguard.app
import java.time.Instant
import org.junit.Test
import org.junit.Assert.*
class FdsnStationClientTest {
    @Test fun url(){
        val u=FdsnStationClient.queryUrl(FdsnStationClient.Source.INGV,"IV","*",Instant.EPOCH,Instant.EPOCH.plusSeconds(60))
        assertEquals("webservices.ingv.it",u.host)
        assertTrue(u.query.contains("level=station"))
        assertTrue(u.query.contains("includerestricted=false"))
    }
    @Test(expected=IllegalArgumentException::class) fun injection(){
        FdsnStationClient.queryUrl(FdsnStationClient.Source.INGV,"IV&level=response","*",Instant.EPOCH,Instant.EPOCH.plusSeconds(60))
    }
}
