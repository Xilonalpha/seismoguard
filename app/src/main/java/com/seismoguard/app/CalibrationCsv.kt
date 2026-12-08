package com.seismoguard.app
object CalibrationCsv {
    fun write(rows:List<ProfessionalCalibration.Result>,out:Appendable){
        out.append("source,segment,utc,sample_index,sample_hz,raw_counts,experimental_value,units,f1_hz,f2_hz,f3_hz,f4_hz,relative_floor,taper_fraction,status\n")
        for((segment,r) in rows.withIndex()){
            val raw=r.raw;val c=r.calibrated
            require(raw.source.matches(Regex("[A-Za-z0-9_:.-]+")) && c.units in setOf("m","m/s","m/s²"))
            require(raw.samples.size==c.samples.size && c.band.size==4)
            for(i in raw.samples.indices){
                val t=raw.start.plusNanos(kotlin.math.round(i/raw.hz*1e9).toLong())
                out.append(listOf(raw.source,segment,t,i,raw.hz,raw.samples[i],c.samples[i],c.units,c.band[0],c.band[1],c.band[2],c.band[3],c.relativeFloor,c.taperFraction,"EXPERIMENTAL").joinToString(",")).append('\n')
            }
        }
    }
}
