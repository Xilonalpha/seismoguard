package com.seismoguard.app
import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit
object CatalogSync {
    private val lock=Any()
    fun fetch(context:Context,source:CatalogClient.Source):List<CatalogEvent> = synchronized(lock) {
        CatalogStore(context).use { store ->
            try { CatalogClient.recent(source).also { store.save(it); store.status(source.name,it.size,null) } }
            catch(e:Exception) { store.status(source.name,null,e.javaClass.simpleName); throw e }
        }
    }
    fun enable(context:Context) {
        val request=PeriodicWorkRequestBuilder<CatalogWorker>(30,TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("catalog-sync",ExistingPeriodicWorkPolicy.KEEP,request)
    }
    fun disable(context:Context) { WorkManager.getInstance(context).cancelUniqueWork("catalog-sync") }
}
class CatalogWorker(context:Context,params:WorkerParameters):Worker(context,params) {
    override fun doWork():Result {
        var failed=false
        for(source in CatalogClient.Source.values()) {
            if(isStopped) return Result.failure()
            if(runCatching { CatalogSync.fetch(applicationContext,source) }.isFailure) failed=true
        }
        return if(failed && runAttemptCount<3) Result.retry() else if(failed) Result.failure() else Result.success()
    }
}
