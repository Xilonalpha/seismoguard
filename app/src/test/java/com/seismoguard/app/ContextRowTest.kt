package com.seismoguard.app

import org.junit.Assert.*
import org.junit.Test

class ContextRowTest {
    @Test fun missingContextPreservesAllColumns(){
        assertEquals(",".repeat(20),ContextRow(null,null,null,null).csv())
    }
    @Test fun measuredContextPreservesOrder(){
        val row=ContextRow(SensorContext.Reading(10,FloatArray(9){it.toFloat()}),
            SensorContext.Reading(11,floatArrayOf(1f,2f,3f)),
            SensorContext.Reading(12,floatArrayOf(4f,5f,6f)),
            MotionSample(13,7f,8f,9f))
        val expected=listOf("10","0.0","1.0","2.0","3.0","4.0","5.0","6.0","7.0","8.0",
            "11","1.0","2.0","3.0","12","4.0","5.0","6.0","7.0","8.0","9.0")
        assertEquals(expected.joinToString(","),row.csv())
    }
    @Test fun malformedReadingLeavesOnlyItsOwnFieldsBlank(){
        val row=ContextRow(null,SensorContext.Reading(11,floatArrayOf(1f)),null,MotionSample(13,7f,8f,9f))
        assertEquals(",".repeat(18)+"7.0,8.0,9.0",row.csv())
    }
}
