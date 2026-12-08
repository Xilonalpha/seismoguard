package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class CaptureOrientationTest {
    private val identity=floatArrayOf(1f,0f,0f,0f,1f,0f,0f,0f,1f)
    @Test fun stable(){val g=CaptureOrientation();assertTrue(g.accept(identity,FloatArray(3)));assertTrue(g.accept(identity,FloatArray(3)))}
    @Test fun moving(){assertFalse(CaptureOrientation().accept(identity,floatArrayOf(0.1f,0f,0f)))}
    @Test fun missing(){assertFalse(CaptureOrientation().accept(null,FloatArray(3)))}
    @Test fun rotated(){val g=CaptureOrientation();assertTrue(g.accept(identity,FloatArray(3)));assertFalse(g.accept(floatArrayOf(0f,-1f,0f,1f,0f,0f,0f,0f,1f),FloatArray(3)))}
}
