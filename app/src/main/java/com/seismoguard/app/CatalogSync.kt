package com.seismoguard.app
import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit
object CatalogSync {
    private val lock=Any()
    private val sourceLocks=CatalogClient.Source.values().associateWith { Any() }
    fun fetch(context:Context,source:CatalogClient.Source):List<CatalogEvent> = synchronized(sourceLocks.getValue(source)) {
        val events=try { CatalogClient.recent(source) } catch(e:Exception) {
            synchronized(lock){ CatalogStore(context).use { it.status(source.name,null,e.javaClass.simpleName) } }
            throw e
        }
        synchronized(lock){
            CatalogStore(context).use { store ->
                try { store.save(events);store.status(source.name,events.size,null) }
                catch(e:Exception){store.status(source.name,null,e.javaClass.simpleName);throw e}
            }
        }
        events
    }
    fun fetchAll(context:Context):Map<CatalogClient.Source,kotlin.Result<List<CatalogEvent>>> {
        val executor=java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            val tasks=CatalogClient.Source.values().associateWith { source ->
                executor.submit(java.util.concurrent.Callable { runCatching { fetch(context.applicationContext,source) } })
            }
            return tasks.mapValues { (_,task)->task.get() }
        } finally { executor.shutdownNow() }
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
