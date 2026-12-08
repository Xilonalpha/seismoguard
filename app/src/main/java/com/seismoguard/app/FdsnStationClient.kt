package com.seismoguard.app
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

/** Blocking public metadata request; call off the UI thread. */
object FdsnStationClient {
    enum class Source(val endpoint:String){
        INGV("https://webservices.ingv.it/fdsnws/station/1/query"),
        ETHZ("https://eida.ethz.ch/fdsnws/station/1/query"),
        BGR("https://eida.bgr.de/fdsnws/station/1/query")
    }
    fun queryUrl(source:Source,network:String,station:String,start:Instant,end:Instant,level:String="station",format:String="text",location:String="*",channel:String="*"):URL {
        require(level in setOf("station","channel","response") && format in setOf("text","xml") && (level!="response" || format=="xml"))
        require(listOf(location,channel).all{it.matches(Regex("[A-Za-z0-9*?,_-]{1,64}"))})
        require(network.matches(Regex("[A-Za-z0-9*?,_-]{1,64}")) && station.matches(Regex("[A-Za-z0-9*?,_-]{1,64}")))
        require(network.any{it.isLetterOrDigit()} || station.any{it.isLetterOrDigit()})
        require(start<end)
        val params=mapOf("network" to network,"station" to station,"starttime" to start.toString(),"endtime" to end.toString(),"location" to location,"channel" to channel,"level" to level,"format" to format,"includerestricted" to "false","nodata" to "204")
        return URL(source.endpoint+"?"+params.entries.joinToString("&"){(k,v)->k+"="+URLEncoder.encode(v,"UTF-8")})
    }
    fun fetch(source:Source,network:String,station:String,start:Instant,end:Instant):FdsnStationText.Result {
        val bytes=download(queryUrl(source,network,station,start,end)) ?: return FdsnStationText.Result(emptyList(),0)
        val result=FdsnStationText.parse(String(bytes,Charsets.UTF_8))
        check(result.rejected==0){"Invalid station metadata rows: ${result.rejected}"}
        return result
    }
    fun fetchChannels(source:Source,network:String,station:String,start:Instant,end:Instant,location:String="*",channel:String="*"):FdsnChannelText.Result {
        val bytes=download(queryUrl(source,network,station,start,end,"channel","text",location,channel)) ?: return FdsnChannelText.Result(emptyList(),0)
        val result=FdsnChannelText.parse(String(bytes,Charsets.UTF_8))
        check(result.rejected==0){"Invalid channel metadata rows: ${result.rejected}"}
        return result
    }
    /** Raw XML response; not yet parsed or schema validated. */
    fun fetchStationXml(source:Source,network:String,station:String,start:Instant,end:Instant,location:String="*",channel:String="*"):ByteArray? =
        download(queryUrl(source,network,station,start,end,"response","xml",location,channel))
    fun nearbyUrl(source:Source,lat:Double,lon:Double,radius:Double,start:Instant,end:Instant,level:String="station"):URL {
        require(level in setOf("station","channel"))
        require(lat in -90.0..90.0 && lon in -180.0..180.0 && radius>0 && radius<=5 && start<end)
        val params=mapOf("latitude" to lat.toString(),"longitude" to lon.toString(),"maxradius" to radius.toString(),"starttime" to start.toString(),"endtime" to end.toString(),"level" to level,"format" to "text","includerestricted" to "false","nodata" to "204")
        return URL(source.endpoint+"?"+params.entries.joinToString("&"){(k,v)->k+"="+URLEncoder.encode(v,"UTF-8")})
    }
    fun nearby(source:Source,lat:Double,lon:Double,radius:Double,start:Instant,end:Instant):List<FdsnStationText.Station>{
        val bytes=download(nearbyUrl(source,lat,lon,radius,start,end)) ?: return emptyList()
        val result=FdsnStationText.parse(String(bytes,Charsets.UTF_8))
        check(result.rejected==0)
        return StationDistance.rank(result.stations,lat,lon,radius)
    }
    fun nearbyChannels(source:Source,lat:Double,lon:Double,radius:Double,start:Instant,end:Instant):List<FdsnChannelText.Channel>{
        val bytes=download(nearbyUrl(source,lat,lon,radius,start,end,"channel")) ?: return emptyList()
        val result=FdsnChannelText.parse(String(bytes,Charsets.UTF_8))
        check(result.rejected==0)
        return result.channels
    }
    private fun download(url:URL):ByteArray? {
        val c=url.openConnection() as HttpsURLConnection
        c.connectTimeout=10000;c.readTimeout=15000;c.instanceFollowRedirects=false
        try{
            val status=c.responseCode
            if(status==204)return null
            check(status==200){"HTTP $status"}
            return c.inputStream.use{input->
                val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192)
                while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=8_000_000){"Response too large"};out.write(buf,0,n)}
                out.toByteArray()
            }
        }finally{c.disconnect()}
    }
}
