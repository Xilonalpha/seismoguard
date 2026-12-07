package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class StationXmlTest {
    @Test fun channel(){
        val xml="""<FDSNStationXML xmlns="http://www.fdsn.org/xml/station/1"><Network code="XX"><Station code="TEST"><Channel code="HNZ" locationCode=""><Latitude>10</Latitude><Longitude>20</Longitude><Elevation>30</Elevation><Depth>0</Depth><SampleRate>100</SampleRate><Response><InstrumentSensitivity><Value>200</Value><Frequency>1</Frequency><InputUnits><Name>M/S**2</Name></InputUnits><OutputUnits><Name>COUNTS</Name></OutputUnits></InstrumentSensitivity></Response></Channel></Station></Network></FDSNStationXML>"""
        val c=StationXml.parse(xml.toByteArray()).single()
        assertEquals(100.0,c.sampleRate!!,0.0)
        assertEquals(200.0,c.sensitivity!!,0.0)
        assertEquals("COUNTS",c.outputUnits)
    }
    @Test fun rejectsDtd(){
        val xml="""<!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]><FDSNStationXML xmlns="http://www.fdsn.org/xml/station/1">&e;</FDSNStationXML>"""
        assertTrue(runCatching{StationXml.parse(xml.toByteArray())}.isFailure)
    }
}
