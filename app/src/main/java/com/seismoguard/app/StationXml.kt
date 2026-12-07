package com.seismoguard.app
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.time.Instant

/** Partial StationXML reader: channel metadata and overall sensitivity only. */
object StationXml {
    private const val NS="http://www.fdsn.org/xml/station/1"
    data class Channel(val network:String,val station:String,val location:String,val code:String,val start:Instant?,val end:Instant?,val latitude:Double,val longitude:Double,val elevation:Double,val depth:Double,val sampleRate:Double?,val sensitivity:Double?,val sensitivityHz:Double?,val inputUnits:String?,val outputUnits:String?)
    private fun Element.children(name:String):List<Element> = (0 until childNodes.length).mapNotNull{childNodes.item(it) as? Element}.filter{it.namespaceURI==NS && it.localName==name}
    private fun Element.one(name:String)=children(name).singleOrNull()
    private fun Element.number(name:String):Double? = one(name)?.textContent?.trim()?.toDouble()?.also{require(it.isFinite())}
    private fun Element.code(name:String)=getAttribute(name).also{require(it.isNotBlank())}
    private fun Element.time(name:String)=getAttribute(name).takeIf{it.isNotBlank()}?.let{Instant.parse(if(it.endsWith("Z") || Regex("[+-]\\d{2}:\\d{2}$").containsMatchIn(it))it else it+"Z")}
    fun parse(bytes:ByteArray):List<Channel>{
        require(bytes.size in 1..8_000_000)
        val f=DocumentBuilderFactory.newInstance()
        f.isNamespaceAware=true
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true)
        f.setFeature("http://xml.org/sax/features/external-general-entities",false)
        f.setFeature("http://xml.org/sax/features/external-parameter-entities",false)
        f.isExpandEntityReferences=false
        val root=f.newDocumentBuilder().parse(ByteArrayInputStream(bytes)).documentElement
        require(root.namespaceURI==NS && root.localName=="FDSNStationXML")
        val out=mutableListOf<Channel>()
        for(n in root.children("Network"))for(s in n.children("Station"))for(c in s.children("Channel")){
            val lat=requireNotNull(c.number("Latitude"));val lon=requireNotNull(c.number("Longitude"))
            require(lat in -90.0..90.0 && lon in -180.0..180.0)
            val start=c.time("startDate");val end=c.time("endDate")
            require(start==null || end==null || end>=start)
            val rate=c.number("SampleRate");require(rate==null || rate>0)
            val sens=c.one("Response")?.one("InstrumentSensitivity")
            out.add(Channel(n.code("code"),s.code("code"),c.getAttribute("locationCode"),c.code("code"),start,end,lat,lon,requireNotNull(c.number("Elevation")),requireNotNull(c.number("Depth")),rate,sens?.number("Value"),sens?.number("Frequency"),sens?.one("InputUnits")?.one("Name")?.textContent?.trim(),sens?.one("OutputUnits")?.one("Name")?.textContent?.trim()))
        }
        return out.distinct()
    }
}
