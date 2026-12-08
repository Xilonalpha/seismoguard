package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.*
import java.nio.file.Files
import java.io.File
class ExportRetentionTest {
    @Test fun onlyExpiredExportsRemoved(){
        val dir=Files.createTempDirectory("exports").toFile()
        try{
            val now=System.currentTimeMillis()
            val old=File(dir,"seismoguard_old.zip").apply{writeText("test");assertTrue(setLastModified(now-ExportRetention.MAX_AGE_MS-10000))}
            val fresh=File(dir,"seismoguard_new.csv").apply{writeText("test")}
            val other=File(dir,"other.zip").apply{writeText("test");setLastModified(old.lastModified())}
            ExportRetention.prune(dir,now)
            assertFalse(old.exists());assertTrue(fresh.exists());assertTrue(other.exists())
        }finally{dir.deleteRecursively()}
    }
}
