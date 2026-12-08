package com.seismoguard.app
import java.time.Instant
import kotlin.math.*
/** Offline vertical acceleration comparison with explicit surveyed orientation. */
object PhoneStationComparison {
    data class Result(val zeroLag:TimedComparison.Result,val bestLag:TraceLag.Result)
    fun compare(samples:List<MotionSample>,anchor:ClockAnchor,rotation:DoubleArray,declination:Double,calibration:GeographicMotion.Calibration,station:ProfessionalCalibration.Result,low:Double,high:Double,maxLag:Double):Result{
        require(samples.size in 512..15000)
        require(station.raw.source.endsWith("_Z") && station.calibrated.units=="m/s²")
        require(anchor.estimate(samples.last().nanos)!=null)
        val oriented=samples.map{requireNotNull(GeographicMotion.transform(it,rotation,declination,calibration))}
        val filtered=requireNotNull(FilteredMotion.bandPass(oriented,low,high,true))
        val utc=Instant.ofEpochMilli(requireNotNull(anchor.estimate(filtered.samples.first().nanos)))
        val phone=TimedComparison.Trace(utc,filtered.hz,filtered.samples.map{it.x.toDouble()}.toDoubleArray(),"m/s²",null)
        val reference=TimedComparison.Trace(station.raw.start,station.calibrated.hz,station.calibrated.samples,"m/s²",null)
        val grid=min(phone.hz,reference.hz)
        require(high<grid*0.2 && low>=station.calibrated.band[1] && high<=station.calibrated.band[2])
        val p=TraceAntialias.filter(phone,high)
        val s=TraceAntialias.filter(reference,high)
        return Result(TimedComparison.compare(p,s,grid,high),TraceLag.estimate(p,s,grid,high,maxLag))
    }
}
