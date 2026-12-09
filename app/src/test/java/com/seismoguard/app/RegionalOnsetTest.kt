package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test

class RegionalOnsetTest {
    private fun engine() = RegionalOnset(
        CollectiveGeometry.Bounds(30.0,40.0,-125.0,-110.0),
        4000L,3,4.0,0.1)
    private fun station(id:String,t:Long,lon:Double=-118.0,lat:Double=34.0) =
        CollectiveGeometry.Station(id,lat,lon,t,20.0)

    @Test fun compatibleDistinctStationsProduceCandidate() {
        val e=engine()
        assertNull(e.accept(station("a",1000),4.0))
        assertNull(e.accept(station("b",1100,-118.1),5.0))
        val c=requireNotNull(e.accept(station("c",1200,-118.2),6.0))
        assertEquals(1200L,c.decisionUtcMs)
        assertEquals(3,c.stations.size)
        assertEquals(3,c.checks.size)
        assertTrue(c.checks.all { it.compatible })
        assertNull(e.accept(station("d",1300,-118.3),5.0))
    }
    @Test fun duplicateStationDoesNotCountTwice() {
        val e=engine()
        assertNull(e.accept(station("a",1000),4.0))
        assertNull(e.accept(station("a",1100),4.0))
        assertNull(e.accept(station("b",1200),4.0))
    }
    @Test fun rejectsOutsideRegion() {
        val e=engine()
        e.accept(station("a",1000),4.0)
        e.accept(station("b",1100),4.0)
        assertNull(e.accept(station("c",1200,0.0,0.0),4.0))
    }
    @Test fun incompatibleTimesDoNotTrigger() {
        val e=engine()
        e.accept(station("a",1000),4.0)
        e.accept(station("b",1100),4.0)
        assertNull(e.accept(station("c",3000),4.0))
    }
    @Test fun expiredObservationsDoNotCount() {
        val e=engine()
        e.accept(station("a",1000),4.0)
        e.accept(station("b",6000),4.0)
        assertNull(e.accept(station("c",6100),4.0))
    }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsOutOfOrderInput() {
        val e=engine()
        e.accept(station("a",1000),4.0)
        e.accept(station("b",999),4.0)
    }

    @Test fun antimeridianRegionIncludesBothSidesButNotGreenwich() {
        val bounds=CollectiveGeometry.Bounds(-20.0,-10.0,170.0,-170.0)
        assertTrue(bounds.containsLongitude(179.9))
        assertTrue(bounds.containsLongitude(-179.9))
        assertFalse(bounds.containsLongitude(0.0))
        assertFalse(bounds.containsLongitude(Double.NaN))
        assertFalse(bounds.containsLongitude(181.0))
        val e=RegionalOnset(bounds,4000L,3,4.0,0.1)
        assertNull(e.accept(station("a",1000,179.9,-15.0),4.0))
        assertNull(e.accept(station("outside",1050,0.0,-15.0),4.0))
        assertNull(e.accept(station("b",1100,-179.9,-15.0),4.0))
        val result=requireNotNull(e.accept(station("c",1200,179.8,-15.1),4.0))
        assertEquals(setOf("a","b","c"),result.stations.map{it.id}.toSet())
        assertTrue(result.checks.all{it.compatible})
        assertEquals(21.48,result.checks.first().distanceKm,0.1)
    }
    @Test fun ordinaryAndWorldwideBoundsRemainValid() {
        val ordinary=CollectiveGeometry.Bounds(-90.0,90.0,-20.0,20.0)
        assertTrue(ordinary.containsLongitude(0.0))
        assertFalse(ordinary.containsLongitude(179.0))
        val world=CollectiveGeometry.Bounds(-90.0,90.0,-180.0,180.0)
        assertTrue(world.containsLongitude(-180.0))
        assertTrue(world.containsLongitude(180.0))
    }
}
