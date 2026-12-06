package com.seismoguard.app

class BarometerFilter {
    private val pressureWindow = ArrayDeque<Float>()
    private val windowSize = 50 // 50 de eșantioane; interval variabil
    var baseline: Float? = null
        private set
    var lastDelta: Float = 0f
        private set

    fun onPressureChanged(pressure: Float) {
        if (!pressure.isFinite() || pressure <= 0f) return
        pressureWindow.addLast(pressure)
        if (pressureWindow.size > windowSize) pressureWindow.removeFirst()
        if (pressureWindow.size == windowSize) {
            baseline = pressureWindow.average().toFloat()
        }
        baseline?.let {
            lastDelta = pressure - it
        }
    }

    fun getStatusString(): String {
        return if (baseline == null) "calibrare..." else "%.2f hPa (delta %.3f)".format(pressureWindow.lastOrNull() ?: 0f, lastDelta)
    }

    private fun Iterable<Float>.average(): Double {
        var sum = 0.0
        var count = 0
        for (e in this) { sum += e; count++ }
        return if (count == 0) 0.0 else sum / count
    }
}