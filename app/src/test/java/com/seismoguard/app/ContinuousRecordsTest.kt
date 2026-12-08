package com.seismoguard.app
import java.time.Instant
import org.junit.Test
import org.junit.Assert.*
class ContinuousRecordsTest {
    private val t=Instant.parse("2020-01-01T00:00:00Z")
    private val c=StationXml.Channel("XX","TEST","","BHZ",t.minusSeconds(1),null,0.0,0.0,0.0,0.0,10.0,null,null,null,null)
    private fun record(ms:Long)=MiniSeed3.Record("FDSN:XX_TEST__B_H_Z",t.plusMillis(ms),10.0,0,3,0,doubleArrayOf(1.0,2.0))
    @Test fun contiguous(){val r=ContinuousRecords.assemble(listOf(record(200),record(0)),listOf(c));assertEquals(1,r.size);assertArrayEquals(doubleArrayOf(1.0,2.0,1.0,2.0),r.single().samples,0.0)}
    @Test fun gap(){assertEquals(2,ContinuousRecords.assemble(listOf(record(0),record(300)),listOf(c)).size)}
    @Test fun overlap(){assertEquals(2,ContinuousRecords.assemble(listOf(record(0),record(100)),listOf(c)).size)}
    @Test fun epochBoundary(){assertEquals(2,ContinuousRecords.assemble(listOf(record(0),record(200)),listOf(c.copy(end=t.plusMillis(200)),c.copy(start=t.plusMillis(200)))).size)}
}
