package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class FdsnStationTextTest {
    @Test fun epochsAndInvalidRows(){
        val r=FdsnStationText.parse("# header\nXX|TEST|10|20|30|Fixture|2020-01-01T00:00:00|2021-01-01T00:00:00\nXX|TEST|11|20|30|Fixture|2021-01-01T00:00:00|\nXX|BAD|91|20|30|Fixture|2020-01-01T00:00:00|")
        assertEquals(2,r.stations.size)
        assertEquals(1,r.rejected)
        assertNull(r.stations.last().end)
        assertEquals(11.0,r.stations.last().latitude,0.0)
    }
}
