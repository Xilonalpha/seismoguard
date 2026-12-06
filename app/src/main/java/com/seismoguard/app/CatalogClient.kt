package com.seismoguard.app
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
object CatalogClient {
    enum class Source(val endpoint:String) {
        USGS("https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/all_day.geojson"),
        INGV("https://webservices.ingv.it/fdsnws/event/1/query?format=text"),
        EMSC("https://www.seismicportal.eu/fdsnws/event/1/query?format=text"),
        GFZ("https://geofon.gfz.de/fdsnws/event/1/query?format=text")
    }
    fun recent(source:Source=Source.USGS):List<CatalogEvent> {
        val end=java.time.Instant.now(); val start=end.minusSeconds(86400)
        val url=source.endpoint+if(source==Source.USGS) "" else "&starttime=$start&endtime=$end&orderby=time&nodata=204"
        val c=URL(url).openConnection() as HttpsURLConnection
        c.connectTimeout=10000; c.readTimeout=15000; c.instanceFollowRedirects=false
        try {
            if(c.responseCode==204) return emptyList()
            check(c.responseCode==200){"HTTP ${c.responseCode}"}
            val bytes=c.inputStream.use { input -> val out=java.io.ByteArrayOutputStream(); val buf=ByteArray(8192); while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=8_000_000);out.write(buf,0,n)};out.toByteArray() }
            return if(source==Source.USGS) parse(source,String(bytes,Charsets.UTF_8)) else FdsnText.parse(source.name,String(bytes,Charsets.UTF_8))
        } finally { c.disconnect() }
    }
    fun parse(source:Source,json:String):List<CatalogEvent> {
        require(source==Source.USGS)
        val features=JSONObject(json).getJSONArray("features")
        val events = (0 until features.length()).mapNotNull { i ->
            val f=features.optJSONObject(i) ?: return@mapNotNull null
            val p=f.optJSONObject("properties") ?: return@mapNotNull null
            val id=f.optString("id").takeIf{it.isNotBlank()} ?: return@mapNotNull null
            val raw=p.opt("time")
            val time=when(raw){is Number->raw.toLong();is String->runCatching{java.time.Instant.parse(raw).toEpochMilli()}.getOrNull();else->null} ?: return@mapNotNull null
            if(time<=0)return@mapNotNull null
            val g=f.optJSONObject("geometry"); val coords=if(g?.optString("type")=="Point")g.optJSONArray("coordinates") else null
            CatalogEvent(source.name,id,time,p.optString("place",p.optString("flynn_region","Locație indisponibilă")),p.optDouble("mag").takeIf{it.isFinite()},coords?.optDouble(1)?.takeIf{it in -90.0..90.0},coords?.optDouble(0)?.takeIf{it in -180.0..180.0},coords?.optDouble(2)?.takeIf{it.isFinite()},p.optString("magType").takeIf{it.isNotBlank()},p.optString("net").takeIf{it.isNotBlank()},p.optString("type").takeIf{it.isNotBlank()})
        }
        require(events.size == features.length()) { "Răspuns GeoJSON incomplet" }
        return events.distinctBy{it.id}.sortedByDescending{it.utcMillis}
    }
}
