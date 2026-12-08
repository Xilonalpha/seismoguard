package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class CalibrationBandTest {
    @Test fun ordinary(){assertEquals(listOf(0.05,0.1,15.0,20.0),CalibrationBand.suggest(100.0,10000))}
    @Test fun lowerRate(){assertEquals(listOf(0.05,0.1,3.0,4.0),CalibrationBand.suggest(10.0,1000))}
    @Test(expected=IllegalArgumentException::class) fun insufficient(){CalibrationBand.suggest(0.1,64)}
}
