package com.seismoguard.app
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
object FdsnText {
    fun parse(source:String, body:String):List<CatalogEvent> {
        val rows=body.lineSequence().map{it.trim()}.filter{it.isNotEmpty() && !it.startsWith("#")}.toList()
        val events=rows.mapNotNull { row ->
            val f=row.split('|').map{it.trim()}
            if(f.size<13 || f[0].isBlank()) return@mapNotNull null
            val time=runCatching{Instant.parse(f[1])}.recoverCatching{LocalDateTime.parse(f[1]).toInstant(ZoneOffset.UTC)}.getOrNull()?.toEpochMilli() ?: return@mapNotNull null
            if(time<=0) return@mapNotNull null
            val lat=f[2].toDoubleOrNull()?.takeIf{it in -90.0..90.0} ?: return@mapNotNull null
            val lon=f[3].toDoubleOrNull()?.takeIf{it in -180.0..180.0} ?: return@mapNotNull null
            fun number(i:Int)=f[i].toDoubleOrNull()?.takeIf{it.isFinite()}
            CatalogEvent(source,f[0],time,f[12].ifBlank{"Locație indisponibilă"},number(10),lat,lon,number(4),f[9].ifBlank{null},f[5].ifBlank{null},f.getOrNull(13)?.ifBlank{null})
        }
        require(rows.size == events.size){ "Răspuns FDSN invalid sau incompatibil" }
        return events.distinctBy{it.id}.sortedByDescending{it.utcMillis}
    }
}
