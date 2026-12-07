package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import java.time.Instant
class StationDistanceTest {
    @Test fun dateline(){assertEquals(2.0,StationDistance.degrees(0.0,179.0,0.0,-179.0),1e-9)}
    @Test fun query(){
        val u=FdsnStationClient.nearbyUrl(FdsnStationClient.Source.INGV,0.0,179.0,2.0,Instant.EPOCH,Instant.EPOCH.plusSeconds(60))
        assertTrue(u.query.contains("maxradius=2.0"))
    }
}
