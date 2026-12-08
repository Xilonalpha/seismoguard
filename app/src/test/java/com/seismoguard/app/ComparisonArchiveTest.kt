package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
class ComparisonArchiveTest {
    @Test fun allPayloadsHashed(){
        val output=ByteArrayOutputStream()
        val window=ComparisonCapture.Window(listOf(MotionSample(1L,1f,2f,3f)),ClockAnchor(2L,1000L,0L))
        ComparisonArchive.write(output,window,emptyList(),emptyList(),ProfessionalCalibration.Provenance(byteArrayOf(1,2),byteArrayOf(3,4),"https://example.org/a","https://example.org/b"))
        val entries=linkedMapOf<String,ByteArray>()
        ZipInputStream(output.toByteArray().inputStream()).use{z->
            while(true){val e=z.nextEntry ?: break;assertFalse(entries.containsKey(e.name));entries[e.name]=z.readBytes();z.closeEntry()}
        }
        val manifest=entries.remove("SHA256SUMS")!!.toString(Charsets.UTF_8).trim().lines()
        assertEquals(7,entries.size)
        assertEquals(entries.map{(name,bytes)->ArchiveDigest.sha256(bytes)+"  "+name}.toSet(),manifest.toSet())
    }
}
