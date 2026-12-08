package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
class NormalGravityTest {
    @Test fun referenceValues(){
        assertEquals(9.7803253359,NormalGravity.estimate(0.0,0.0)!!,1e-10)
        assertEquals(9.83218494,NormalGravity.estimate(90.0,0.0)!!,1e-7)
        assertEquals(0.003086,NormalGravity.estimate(45.0,0.0)!!-NormalGravity.estimate(45.0,1000.0)!!,1e-10)
        assertNull(NormalGravity.estimate(91.0,0.0))
    }
}
