package com.seismoguard.app

/** Sensor-derived gravity subtraction; not instrument calibration. */
object LinearMotion {
    fun compensate(raw: MotionSample, gravity: SensorContext.Reading?, rotation: SensorContext.Reading?, calibration: GeographicMotion.Calibration? = null): MotionSample? {
        if (gravity == null || rotation == null || gravity.values.size != 3 || rotation.values.size != 9) return null
        if (gravity.nanos < 0 || rotation.nanos < 0 || raw.nanos < gravity.nanos || raw.nanos < rotation.nanos || raw.nanos-gravity.nanos > 50_000_000L || raw.nanos-rotation.nanos > 50_000_000L) return null
        val g = gravity.values
        val linear = MotionSample(raw.nanos,raw.x-g[0],raw.y-g[1],raw.z-g[2])
        // Gravity is a composite sensor in the same reported frame; common bias cancels in subtraction.
        val gain = calibration?.gain ?: DoubleArray(3){1.0}
        return GeographicMotion.transform(linear,rotation.values.map { it.toDouble() }.toDoubleArray(),0.0, GeographicMotion.Calibration(DoubleArray(3),gain))
    }
}
