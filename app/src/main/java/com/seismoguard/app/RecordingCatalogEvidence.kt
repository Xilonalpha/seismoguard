package com.seismoguard.app

/** Catalog proximity is weak evidence, never a training ground-truth label. */
object RecordingCatalogEvidence {
    data class Metadata(val utc: Long,val lat: Double,val lon: Double,val accuracy: Double)
    fun metadata(csv: String): Metadata? {
        val lines=csv.lineSequence().iterator()
        if(!lines.hasNext()) return null
        val header=lines.next().split(',')
        val indices=listOf("trigger_approx_utc_ms","station_lat","station_lon","station_accuracy_m").map { header.indexOf(it) }
        if(indices.any { it<0 } || header.distinct().size!=header.size) return null
        var result: Metadata?=null
        while(lines.hasNext()) {
            val line=lines.next(); if(line.isBlank()) continue
            val row=line.split(','); if(row.size!=header.size) return null
            val t=row[indices[0]].toLongOrNull() ?: return null
            val a=row[indices[1]].toDoubleOrNull() ?: return null
            val b=row[indices[2]].toDoubleOrNull() ?: return null
            val c=row[indices[3]].toDoubleOrNull() ?: return null
            if(t<=0 || a !in -90.0..90.0 || b !in -180.0..180.0 || !c.isFinite() || c<0) return null
            val m=Metadata(t,a,b,c); if(result!=null && result!=m) return null; result=m
        }
        return result
    }
    fun report(hash:String,m:Metadata,events:List<CatalogEvent>,checkedUtc:Long):String {
        require(hash.matches(Regex("[0-9a-f]{64}")) && checkedUtc>0)
        val matches=Correlation.candidates(EarthquakeEvent(0,m.utc,m.lat,m.lon,null,0f,null),events)
        return buildString {
            append("schema=1\nsha256=$hash\nchecked_utc_ms=$checkedUtc\nprovenance=local_catalog_cache\ninterpretation=unverified_proximity_only\n")
            append("catalog_rows_examined=${events.size}\nmatch_count=${matches.size}\nstation_accuracy_m=${m.accuracy}\n")
            for(match in matches) {
                val e=match.event
                fun safe(s:String)=s.replace(Regex("[\\p{Cntrl}]")," ").replace('|','_')
                append("candidate=${safe(e.source)}|${safe(e.id)}|${e.utcMillis}|${match.distanceKm}|${match.delaySeconds}\n")
            }
            append("absence_is_not_negative_label=true\n")
        }
    }
}
