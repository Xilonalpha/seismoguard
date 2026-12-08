package com.seismoguard.app
/** Experimental comparison of captured vertical acceleration with reconstructed station data. */
object ComparisonPipeline {
    data class Report(val source:String,val lowHz:Double,val highHz:Double,val result:PhoneStationComparison.Result)
    fun analyze(window:ComparisonCapture.Window,station:ProfessionalCalibration.Result):Report{
        val rotation=requireNotNull(window.rotation){"Orientation unavailable"}
        val calibration=requireNotNull(window.calibration){"Measured calibration unavailable"}
        require(window.samples.size>=512)
        val intervals=window.samples.zipWithNext().map{(a,b)->b.nanos-a.nanos}.sorted()
        require(intervals.first()>0)
        val hz=1e9/intervals[intervals.size/2]
        val grid=minOf(hz,station.calibrated.hz)
        val low=maxOf(0.5,station.calibrated.band[1])
        val high=minOf(8.0,grid*0.15,station.calibrated.band[2])
        require(low<high)
        // Declination affects horizontal axes only; vertical projection is invariant.
        val result=PhoneStationComparison.compare(window.samples,window.anchor,rotation,0.0,calibration,station,low,high,minOf(0.5,128/grid))
        return Report(station.raw.source,low,high,result)
    }
}
