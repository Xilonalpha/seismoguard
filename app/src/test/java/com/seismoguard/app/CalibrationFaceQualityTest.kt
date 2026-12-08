package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class CalibrationFaceQualityTest {
    @Test fun rejectsWrongFaceAndMotion(){
        val stable=(0..300).map{MotionSample(it*10_000_000L,0f,0f,9.81f)}
        assertTrue(CalibrationFaceQuality.accept(SixFaceCalibration.Face.ZP,stable,9.81))
        assertFalse(CalibrationFaceQuality.accept(SixFaceCalibration.Face.ZM,stable,9.81))
        assertFalse(CalibrationFaceQuality.accept(SixFaceCalibration.Face.ZP,stable.mapIndexed{i,s->s.copy(x=if(i%2==0)1f else -1f)},9.81))
        assertFalse(CalibrationFaceQuality.accept(SixFaceCalibration.Face.ZP,stable.take(10),9.81))
    }
}
