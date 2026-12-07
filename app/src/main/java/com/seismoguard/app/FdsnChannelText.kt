package com.seismoguard.app
import java.time.Instant
/** Channel epochs from FDSN station service level=channel, format=text. */
object FdsnChannelText {
    data class Channel(val network:String,val station:String,val location:String,val channel:String,val latitude:Double,val longitude:Double,val elevationM:Double,val depthM:Double,val azimuth:Double?,val dip:Double?,val sensor:String,val sensitivity:Double?,val sensitivityHz:Double?,val units:String?,val sampleRate:Double?,val start:Instant,val end:Instant?)
    data class Result(val channels:List<Channel>,val rejected:Int)
    fun parse(text:String):Result {
        require(text.length<=8_000_000)
        val rows=mutableListOf<Channel>();var rejected=0
        fun time(s:String)=Instant.parse(if(s.endsWith("Z"))s else s+"Z")
        for(line in text.lineSequence()){
            if(line.isBlank() || line.trimStart().startsWith("#"))continue
            val f=line.split('|').map{it.trim()}
            val row=runCatching {
                require(f.size==17 && f[0].isNotBlank() && f[1].isNotBlank() && f[3].isNotBlank())
                fun num(i:Int)=f[i].toDouble().also{require(it.isFinite())}
                fun opt(i:Int)=if(f[i].isBlank())null else num(i)
                val lat=num(4);val lon=num(5);val elev=num(6);val depth=num(7)
                require(lat in -90.0..90.0 && lon in -180.0..180.0)
                val az=opt(8);val dip=opt(9);val rate=opt(14);val freq=opt(12)
                require(az==null || az in 0.0..360.0)
                require(dip==null || dip in -90.0..90.0)
                require(rate==null || rate>0)
                require(freq==null || freq>=0)
                val start=time(f[15]);val end=f[16].takeIf{it.isNotBlank()}?.let(::time)
                require(end==null || end>=start)
                Channel(f[0],f[1],f[2],f[3],lat,lon,elev,depth,az,dip,f[10],opt(11),freq,f[13].takeIf{it.isNotBlank()},rate,start,end)
            }.getOrNull()
            if(row==null)rejected++ else rows.add(row)
        }
        return Result(rows.distinct(),rejected)
    }
}
