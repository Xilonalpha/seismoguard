package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class StationXmlResponseTest {
    @Test fun stages(){
        val xml="""<FDSNStationXML xmlns="http://www.fdsn.org/xml/station/1"><Network code="XX"><Station code="TEST"><Channel code="BHZ" locationCode=""><Latitude>0</Latitude><Longitude>0</Longitude><Elevation>0</Elevation><Depth>0</Depth><Response><Stage number="1"><PolesZeros><InputUnits><Name>M/S</Name></InputUnits><OutputUnits><Name>V</Name></OutputUnits><PzTransferFunctionType>LAPLACE (HERTZ)</PzTransferFunctionType><NormalizationFactor>1</NormalizationFactor><NormalizationFrequency>1</NormalizationFrequency><Pole><Real>-1</Real><Imaginary>0</Imaginary></Pole></PolesZeros><StageGain><Value>2</Value><Frequency>1</Frequency></StageGain></Stage><Stage number="2"><FIR/></Stage></Response></Channel></Station></Network></FDSNStationXML>"""
        val c=StationXml.parse(xml.toByteArray()).single()
        assertEquals(1,c.unsupportedStages)
        assertEquals(2.0,c.analogStages.single().transfer.evaluate(0.0).magnitude,1e-12)
    }
}
