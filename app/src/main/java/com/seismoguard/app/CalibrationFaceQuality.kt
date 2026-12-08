package com.seismoguard.app
import kotlin.math.*
object CalibrationFaceQuality {
    fun accept(face:SixFaceCalibration.Face,samples:List<MotionSample>,gravity:Double):Boolean {
        if(samples.size<20 || !gravity.isFinite() || gravity !in 9.7..9.9)return false
        if(samples.first().nanos<0 || samples.last().nanos-samples.first().nanos<2_000_000_000L || samples.zipWithNext().any{(a,b)->b.nanos<=a.nanos})return false
        val axes=listOf(samples.map{it.x.toDouble()},samples.map{it.y.toDouble()},samples.map{it.z.toDouble()})
        if(axes.any{v->v.any{!it.isFinite()}})return false
        val mean=axes.map{it.average()}
        if(mean[face.axis]*face.sign !in gravity*0.8..gravity*1.2)return false
        if((0..2).any{it!=face.axis && abs(mean[it])>gravity*0.2})return false
        return axes.indices.all{i->sqrt(axes[i].map{(it-mean[i]).pow(2)}.average())<=0.08}
    }
}
