package com.seismoguard.app

import java.time.Instant
/** FDSN station-level text metadata; preserve distinct station epochs. */
object FdsnStationText {
    data class Station(val network:String,val station:String,val latitude:Double,val longitude:Double,val elevationM:Double,val site:String,val start:Instant,val end:Instant?)
    data class Result(val stations:List<Station>,val rejected:Int)
    private fun time(s:String):Instant = Instant.parse(if(s.endsWith("Z")) s else s+"Z")
    fun parse(text:String):Result {
        require(text.length<=8_000_000)
        val rows=mutableListOf<Station>()
        var rejected=0
        for(line in text.lineSequence()){
            if(line.isBlank() || line.trimStart().startsWith("#"))continue
            val f=line.split('|').map{it.trim()}
            val row=runCatching {
                require(f.size==8 && f[0].isNotBlank() && f[1].isNotBlank())
                val lat=f[2].toDouble();val lon=f[3].toDouble();val elev=f[4].toDouble()
                require(lat in -90.0..90.0 && lon in -180.0..180.0 && elev.isFinite())
                val start=time(f[6]);val end=f[7].takeIf{it.isNotBlank()}?.let(::time)
                require(end==null || end>=start)
                Station(f[0],f[1],lat,lon,elev,f[5],start,end)
            }.getOrNull()
            if(row==null)rejected++ else rows.add(row)
        }
        return Result(rows.distinct(),rejected)
    }
}
