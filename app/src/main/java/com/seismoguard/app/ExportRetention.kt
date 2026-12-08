package com.seismoguard.app
import java.io.File
object ExportRetention {
    const val MAX_AGE_MS=24L*60*60*1000
    fun prune(dir:File,now:Long){
        val root=dir.canonicalFile
        for(f in root.listFiles().orEmpty()){
            if(!f.name.matches(Regex("seismoguard_[A-Za-z0-9_-]+\\.(csv|zip)")))continue
            if(f.canonicalFile.parentFile!=root || !f.isFile)continue
            val modified=f.lastModified()
            if(modified>0 && now>=modified && now-modified>=MAX_AGE_MS)f.delete()
        }
    }
}
