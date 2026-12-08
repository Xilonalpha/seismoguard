package com.seismoguard.app
import kotlin.math.*
/** Conservative motion gate; not proof of stationary installation. */
class CaptureOrientation {
    private var reference:FloatArray?=null
    fun snapshot():DoubleArray?=reference?.map{it.toDouble()}?.toDoubleArray()
    fun accept(rotation:FloatArray?,gyro:FloatArray?):Boolean{
        if(rotation==null || gyro==null || rotation.size!=9 || gyro.size!=3 ||
            rotation.any{!it.isFinite()} || gyro.any{!it.isFinite()})return false
        if(sqrt(gyro.sumOf{it.toDouble()*it})>0.05)return false
        for(i in 0..2)for(j in 0..2){
            val dot=(0..2).sumOf{k->rotation[i*3+k].toDouble()*rotation[j*3+k]}
            if(abs(dot-(if(i==j)1.0 else 0.0))>0.001)return false
        }
        val r=reference ?: rotation.copyOf().also{reference=it}
        val trace=(0..8).sumOf{i->r[i].toDouble()*rotation[i]}
        val angle=acos(((trace-1)/2).coerceIn(-1.0,1.0))
        return angle<=Math.toRadians(2.0)
    }
}
