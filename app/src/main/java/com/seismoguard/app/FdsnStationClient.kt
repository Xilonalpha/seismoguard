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
    fun queryUrl(source:Source,network:String,station:String,start:Instant,end:Instant):URL {
        require(network.matches(Regex("[A-Za-z0-9*?,_-]{1,64}")) && station.matches(Regex("[A-Za-z0-9*?,_-]{1,64}")))
        require(network.any{it.isLetterOrDigit()} || station.any{it.isLetterOrDigit()})
        require(start<end)
        val params=mapOf("network" to network,"station" to station,"starttime" to start.toString(),"endtime" to end.toString(),"level" to "station","format" to "text","includerestricted" to "false","nodata" to "204")
        return URL(source.endpoint+"?"+params.entries.joinToString("&"){(k,v)->k+"="+URLEncoder.encode(v,"UTF-8")})
    }
    fun fetch(source:Source,network:String,station:String,start:Instant,end:Instant):FdsnStationText.Result {
        val c=queryUrl(source,network,station,start,end).openConnection() as HttpsURLConnection
        c.connectTimeout=10000;c.readTimeout=15000;c.instanceFollowRedirects=false
        try{
            val status=c.responseCode
            if(status==204)return FdsnStationText.Result(emptyList(),0)
            check(status==200){"HTTP $status"}
            val bytes=c.inputStream.use{input->
                val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192)
                while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=8_000_000){"Response too large"};out.write(buf,0,n)}
                out.toByteArray()
            }
            val result=FdsnStationText.parse(String(bytes,Charsets.UTF_8))
            check(result.rejected==0){"Invalid station metadata rows: ${result.rejected}"}
            return result
        }finally{c.disconnect()}
    }
}
