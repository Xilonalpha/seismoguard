package com.seismoguard.app
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.Duration
import javax.net.ssl.HttpsURLConnection

/** Explicit historical waveform request, never a polling service. */
object FdsnDataSelect {
    enum class Source(val endpoint:String){
        INGV("https://webservices.ingv.it/fdsnws/dataselect/1/query"),
        EARTHSCOPE("https://service.earthscope.org/fdsnws/dataselect/1/query"),
        NCEDC("https://service.ncedc.org/fdsnws/dataselect/1/query")
    }
    fun queryUrl(source:Source,net:String,sta:String,loc:String,cha:String,start:Instant,end:Instant):URL {
        require(net.matches(Regex("[A-Za-z0-9]{1,8}")) && sta.matches(Regex("[A-Za-z0-9]{1,8}"))){"NET / STA: invalid or missing"}
        require(loc.isEmpty() || loc=="--" || loc.matches(Regex("[A-Za-z0-9]{2}")))
        require(cha.matches(Regex("[A-Za-z0-9]{3}"))){"CHA: expected three characters"}
        require(start<end && Duration.between(start,end)<=Duration.ofMinutes(30)){"UTC interval: expected 0–30 minutes"}
        val params=mapOf("net" to net,"sta" to sta,"loc" to loc.ifEmpty{"--"},"cha" to cha,"starttime" to start.toString(),"endtime" to end.toString(),"nodata" to "204")
        return URL(source.endpoint+"?"+params.entries.joinToString("&"){(k,v)->k+"="+URLEncoder.encode(v,"UTF-8")})
    }
    fun fetch(source:Source,net:String,sta:String,loc:String,cha:String,start:Instant,end:Instant):ByteArray? {
        val c=queryUrl(source,net,sta,loc,cha,start,end).openConnection() as HttpsURLConnection
        c.connectTimeout=10000;c.readTimeout=20000;c.instanceFollowRedirects=false
        try{
            if(c.responseCode==204)return null
            check(c.responseCode==200){"HTTP ${c.responseCode}"}
            return c.inputStream.use{input->
                val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192)
                while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=8_000_000){"Response too large"};out.write(buf,0,n)}
                out.toByteArray().also{require(it.isNotEmpty())}
            }
        }finally{c.disconnect()}
    }
}
