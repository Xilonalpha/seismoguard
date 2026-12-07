package com.seismoguard.app
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.time.Instant

/** Partial StationXML reader: channel metadata and overall sensitivity only. */
object StationXml {
    private const val NS="http://www.fdsn.org/xml/station/1"
    data class Channel(val network:String,val station:String,val location:String,val code:String,val start:Instant?,val end:Instant?,val latitude:Double,val longitude:Double,val elevation:Double,val depth:Double,val sampleRate:Double?,val sensitivity:Double?,val sensitivityHz:Double?,val inputUnits:String?,val outputUnits:String?,val analogStages:List<AnalogMetadata> = emptyList(),val unsupportedStages:Int = 0,val digitalStages:List<DigitalMetadata> = emptyList())
    private fun Element.children(name:String):List<Element> = (0 until childNodes.length).mapNotNull{childNodes.item(it) as? Element}.filter{it.namespaceURI==NS && it.localName==name}
    private fun Element.one(name:String)=children(name).singleOrNull()
    private fun Element.number(name:String):Double? = one(name)?.textContent?.trim()?.toDouble()?.also{require(it.isFinite())}
    private fun Element.code(name:String)=getAttribute(name).also{require(it.isNotBlank())}
    private fun Element.time(name:String)=getAttribute(name).takeIf{it.isNotBlank()}?.let{Instant.parse(if(it.endsWith("Z") || Regex("[+-]\\d{2}:\\d{2}$").containsMatchIn(it))it else it+"Z")}
    data class AnalogMetadata(val number:Int,val inputUnits:String,val outputUnits:String,val normalizationHz:Double,val gainHz:Double,val transfer:InstrumentResponse.AnalogStage)
    private fun analog(stage:Element):AnalogMetadata? {
        val p=stage.one("PolesZeros") ?: return null
        if(listOf("Coefficients","FIR","ResponseList","Polynomial","Decimation").any{stage.children(it).isNotEmpty()})return null
        val convention=when(p.one("PzTransferFunctionType")?.textContent?.trim()){
            "LAPLACE (RADIANS/SECOND)"->InstrumentResponse.Convention.RADIANS_PER_SECOND
            "LAPLACE (HERTZ)"->InstrumentResponse.Convention.HERTZ
            else->return null
        }
        val gain=requireNotNull(stage.one("StageGain"))
        fun units(name:String)=requireNotNull(p.one(name)?.one("Name")?.textContent?.trim()).also{require(it.isNotBlank())}
        fun points(name:String)=p.children(name).map{InstrumentResponse.Complex(requireNotNull(it.number("Real")),requireNotNull(it.number("Imaginary")))}
        val n=stage.code("number").toInt();require(n>0)
        val nf=requireNotNull(p.number("NormalizationFrequency"));val gf=requireNotNull(gain.number("Frequency"));require(nf>=0 && gf>=0)
        return AnalogMetadata(n,units("InputUnits"),units("OutputUnits"),nf,gf,InstrumentResponse.AnalogStage(convention,requireNotNull(p.number("NormalizationFactor")),requireNotNull(gain.number("Value")),points("Zero"),points("Pole")))
    }
    data class DigitalMetadata(val number:Int,val inputUnits:String,val outputUnits:String,val factor:Int,val offset:Int,val delay:Double,val correction:Double,val gainHz:Double,val transfer:DigitalResponse.Stage)
    private fun digital(stage:Element):DigitalMetadata? {
        val fir=stage.one("FIR");val coefficients=stage.one("Coefficients")
        if((fir==null)==(coefficients==null) || listOf("PolesZeros","ResponseList","Polynomial").any{stage.children(it).isNotEmpty()})return null
        val p=fir ?: requireNotNull(coefficients)
        if(coefficients!=null && p.one("CfTransferFunctionType")?.textContent?.trim()!="DIGITAL")return null
        val dec=stage.one("Decimation") ?: return null
        val gain=stage.one("StageGain") ?: return null
        fun units(name:String)=requireNotNull(p.one(name)?.one("Name")?.textContent?.trim()).also{require(it.isNotBlank())}
        fun values(name:String,index:String):List<Double>{
            val nodes=p.children(name)
            val indexed=nodes.mapIndexed{i,e->(e.getAttribute(index).takeIf{it.isNotBlank()}?.toInt() ?: i) to e.textContent.trim().toDouble()}
            val sorted=indexed.sortedBy{it.first}
            require(sorted.map{it.first}==sorted.indices.toList())
            return sorted.map{it.second}
        }
        val numerator=if(fir!=null)DigitalResponse.expandFir(values("NumeratorCoefficient","i"),DigitalResponse.Symmetry.valueOf(requireNotNull(p.one("Symmetry")).textContent.trim())) else values("Numerator","number")
        val denominator=if(fir!=null)listOf(1.0) else values("Denominator","number").ifEmpty{listOf(1.0)}
        val n=stage.code("number").toInt()
        val factor=requireNotNull(dec.one("Factor")).textContent.trim().toInt()
        val offset=requireNotNull(dec.one("Offset")).textContent.trim().toInt()
        val gf=requireNotNull(gain.number("Frequency"))
        require(n>0 && factor>0 && offset in 0 until factor && gf>=0)
        return DigitalMetadata(n,units("InputUnits"),units("OutputUnits"),factor,offset,requireNotNull(dec.number("Delay")),requireNotNull(dec.number("Correction")),gf,DigitalResponse.Stage(requireNotNull(dec.number("InputSampleRate")),requireNotNull(gain.number("Value")),numerator,denominator))
    }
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
            val response=c.one("Response")
            val sens=response?.one("InstrumentSensitivity")
            val stages=response?.children("Stage").orEmpty()
            val analog=stages.mapNotNull{analog(it)}.sortedBy{it.number}
            val digital=stages.mapNotNull{digital(it)}.sortedBy{it.number}
            val numbers=analog.map{it.number}+digital.map{it.number}
            require(numbers.distinct().size==numbers.size)
            out.add(Channel(n.code("code"),s.code("code"),c.getAttribute("locationCode"),c.code("code"),start,end,lat,lon,requireNotNull(c.number("Elevation")),requireNotNull(c.number("Depth")),rate,sens?.number("Value"),sens?.number("Frequency"),sens?.one("InputUnits")?.one("Name")?.textContent?.trim(),sens?.one("OutputUnits")?.one("Name")?.textContent?.trim(),analog,stages.size-analog.size-digital.size,digital))
        }
        return out.distinct()
    }
}
