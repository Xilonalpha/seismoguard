package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class StationXmlDigitalTest {
    @Test fun fir(){
        val xml="""<FDSNStationXML xmlns="http://www.fdsn.org/xml/station/1"><Network code="XX"><Station code="TEST"><Channel code="BHZ" locationCode=""><Latitude>0</Latitude><Longitude>0</Longitude><Elevation>0</Elevation><Depth>0</Depth><Response><Stage number="1"><FIR><InputUnits><Name>COUNTS</Name></InputUnits><OutputUnits><Name>COUNTS</Name></OutputUnits><Symmetry>EVEN</Symmetry><NumeratorCoefficient i="0">0.5</NumeratorCoefficient></FIR><Decimation><InputSampleRate>100</InputSampleRate><Factor>2</Factor><Offset>0</Offset><Delay>0.005</Delay><Correction>0.005</Correction></Decimation><StageGain><Value>1</Value><Frequency>0</Frequency></StageGain></Stage></Response></Channel></Station></Network></FDSNStationXML>"""
        val c=StationXml.parse(xml.toByteArray()).single()
        assertEquals(0,c.unsupportedStages)
        val d=c.digitalStages.single()
        assertEquals(2,d.factor)
        assertEquals(listOf(0.5,0.5),d.transfer.numerator)
        assertEquals(1.0,d.transfer.evaluate(0.0).magnitude,1e-12)
    }
}
