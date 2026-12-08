package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class RegionalResearchPipelineTest {
    private val model=ExperimentalWarning.Model(6.0,3.5,5.0,20.0,0.5,0.5,0.1)
    private fun pipeline()=RegionalResearchPipeline(
        RegionalOnset(CollectiveGeometry.Bounds(30.0,40.0,-125.0,-110.0),10000,4,3.0,0.5),
        model,10000)
    private fun station(id:String,t:Long,lat:Double=34.0,lon:Double=-118.0)=
        CollectiveGeometry.Station(id,lat,lon,t,20.0)
    @Test fun staleAndFuturePacketsAreIgnored(){
        val p=pipeline()
        assertNull(p.accept(station("a",1000),4.0,12000,34.0,-118.0){12000})
        assertNull(p.accept(station("b",13000),4.0,12001,34.0,-118.0){12001})
    }
    @Test fun symmetricSyntheticSourceAndProcessingDelay(){
        val p=pipeline()
        val stations=listOf(station("a",100000,34.05,-118.0),
            station("b",100000,33.95,-118.0),
            station("c",100000,34.0,-118.0+0.05/cos(Math.toRadians(34.0))),
            station("d",100000,34.0,-118.0-0.05/cos(Math.toRadians(34.0))))
        var result:RegionalResearchPipeline.Result?=null
        for(s in stations) result=p.accept(s,5.0,100100,34.1,-118.0){100500}
        val r=requireNotNull(result)
        val h=requireNotNull(r.hypothesis)
        val e=requireNotNull(r.estimate)
        assertEquals(34.0,h.latitude,0.01)
        assertEquals(-118.0,h.longitude,0.01)
        assertEquals(e.arrivalUtcSeconds-100.5,e.remainingSeconds,1e-9)
        assertEquals(100500L,r.processedUtcMs)
    }
    @Test fun lateEventDoesNotEnterDetector(){
        val p=pipeline()
        assertNull(p.accept(station("a",10000),4.0,10100,34.0,-118.0){10100})
        assertNull(p.accept(station("b",9999),4.0,10101,34.0,-118.0){10101})
    }
}
