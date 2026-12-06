package com.seismoguard.app

import kotlin.math.*

/** Static diagonal calibration; all reference and acceptance parameters are explicit. */
object SixFaceCalibration {
    enum class Face(val axis:Int,val sign:Int) { XP(0,1), XM(0,-1), YP(1,1), YM(1,-1), ZP(2,1), ZM(2,-1) }
    data class Result(val calibration: GeographicMotion.Calibration, val residualRms:Double, val samples:Int)
    fun fit(faces:Map<Face,List<MotionSample>>, gravity:Double, maxNoise:Double,
            maxResidual:Double, minDurationNs:Long):Result? {
        if (!gravity.isFinite() || gravity<=0 || !maxNoise.isFinite() || maxNoise<=0 ||
            !maxResidual.isFinite() || maxResidual<=0 || minDurationNs<=0 || faces.keys!=Face.values().toSet()) return null
        val means=mutableMapOf<Face,DoubleArray>()
        var count=0
        for ((face,samples) in faces) {
            if(samples.size<2 || samples.first().nanos<0 || samples.zipWithNext().any{(a,b)->b.nanos<=a.nanos} ||
                samples.last().nanos-samples.first().nanos<minDurationNs) return null
            val values=samples.map{doubleArrayOf(it.x.toDouble(),it.y.toDouble(),it.z.toDouble())}
            if(values.any{v->v.any{!it.isFinite()}}) return null
            val mean=DoubleArray(3){i->values.map{it[i]}.average()}
            if((0..2).any{i->sqrt(values.map{(it[i]-mean[i]).pow(2)}.average())>maxNoise}) return null
            means[face]=mean; count+=samples.size
        }
        val bias=DoubleArray(3); val gain=DoubleArray(3)
        for(i in 0..2) {
            val up=means.getValue(Face.values()[2*i])[i]; val down=means.getValue(Face.values()[2*i+1])[i]
            if(up<=down) return null
            bias[i]=(up+down)/2; gain[i]=2*gravity/(up-down)
            if(!gain[i].isFinite() || gain[i]<=0) return null
        }
        var sum=0.0
        for((face,mean) in means) for(i in 0..2) {
            val expected=if(i==face.axis) face.sign*gravity else 0.0
            val error=(mean[i]-bias[i])*gain[i]-expected
            if(!error.isFinite() || abs(error)>maxResidual) return null
            sum+=error*error
        }
        return Result(GeographicMotion.Calibration(bias,gain),sqrt(sum/18),count)
    }
}
