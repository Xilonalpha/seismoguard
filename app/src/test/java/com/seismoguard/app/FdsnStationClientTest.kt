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
    @Test fun responseXml(){
        val u=FdsnStationClient.queryUrl(FdsnStationClient.Source.INGV,"IV","*",Instant.EPOCH,Instant.EPOCH.plusSeconds(60),"response","xml","--","HN?")
        assertTrue(u.query.contains("level=response"))
        assertTrue(u.query.contains("format=xml"))
        assertTrue(u.query.contains("location=--"))
    }
    @Test(expected=IllegalArgumentException::class) fun invalidFormat(){
        FdsnStationClient.queryUrl(FdsnStationClient.Source.INGV,"IV","*",Instant.EPOCH,Instant.EPOCH.plusSeconds(60),"response","text")
    }
    @Test(expected=IllegalArgumentException::class) fun injection(){
        FdsnStationClient.queryUrl(FdsnStationClient.Source.INGV,"IV&level=response","*",Instant.EPOCH,Instant.EPOCH.plusSeconds(60))
    }
}
