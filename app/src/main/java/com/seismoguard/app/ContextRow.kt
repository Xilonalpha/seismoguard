package com.seismoguard.app

internal data class ContextRow(val rotation:SensorContext.Reading?,val gyro:SensorContext.Reading?,val gravity:SensorContext.Reading?,val linear:MotionSample?){
        private fun fields(r:SensorContext.Reading?,count:Int):String =
            if(r==null || r.values.size!=count) ",".repeat(count) else r.nanos.toString()+","+r.values.joinToString(",")
        fun csv()=fields(rotation,9)+","+fields(gyro,3)+","+fields(gravity,3)+","+(linear?.let{"${it.x},${it.y},${it.z}"} ?: ",,")
    }
