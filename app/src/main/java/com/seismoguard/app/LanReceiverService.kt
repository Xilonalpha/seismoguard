package com.seismoguard.app

import android.app.*
import android.content.Intent
import android.os.IBinder
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.concurrent.atomic.AtomicBoolean

/** User-started receiver; secrets remain in memory and are not restored after process death. */
class LanReceiverService : Service() {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var analysisWorker: Thread? = null
    private val analysisSignal = java.util.concurrent.Semaphore(0)
    private fun signalAnalysis() { if(analysisSignal.availablePermits()==0) analysisSignal.release() }
    override fun onBind(intent: Intent?): IBinder? = null
    private fun notification(message: String): Notification {
        val stop = PendingIntent.getService(this, 0, Intent(this, javaClass).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this,"lan_receiver").setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("SeismoGuard LAN").setContentText(message).setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,getString(R.string.btn_stop),stop).build()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if(intent?.action=="STOP"){stopSelf();return START_NOT_STICKY}
        if(running.get()) return START_NOT_STICKY
        val host=""
        val secret=intent?.getStringExtra("secret") ?: return START_NOT_STICKY.also{stopSelf()}
        if(runCatching{LanTransport.key(secret).fill(0)}.isFailure) { stopSelf(); return START_NOT_STICKY }
        val nm=getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("lan_receiver",getString(R.string.sg_service_5),NotificationManager.IMPORTANCE_LOW))
        startForeground(38471,notification(getString(R.string.sg_service_6)))
        running.set(true)
        analysisSignal.drainPermits()
        val configPrefs=getSharedPreferences("collective",MODE_PRIVATE)
        val configListener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if(key=="config" || key==null) signalAnalysis() }
        configPrefs.registerOnSharedPreferenceChangeListener(configListener)
        analysisWorker=Thread {
            var previous: Pair<String,List<StationExchange.Pick>>?=null
            try {
                TrustedStations(applicationContext).use { store ->
                    while(running.get()) {
                        val raw=getSharedPreferences("collective",MODE_PRIVATE).getString("config",null)
                        if(raw==null) { previous=null; nm.cancel(38472) }
                        else try {
                            val config=CollectiveAnalysis.Config.parse(raw.split(",").map{it.toDouble()})
                            val picks=store.history(System.currentTimeMillis())
                            val snapshot=raw to picks
                            if(snapshot!=previous) {
                                val report=config.run(picks)
                                if(running.get() && raw==getSharedPreferences("collective",MODE_PRIVATE).getString("config",null)) {
                                    nm.notify(38472,NotificationCompat.Builder(this,"lan_receiver").setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle(getString(R.string.sg_service_7)).setContentText(getString(R.string.sg_service_8, report.groups, report.candidates.size)).setOnlyAlertOnce(true).build())
                                    previous=snapshot
                                }
                            }
                        } catch(e:Exception) { nm.cancel(38472); previous=null }
                        analysisSignal.tryAcquire(if(raw==null) 300L else 60L,java.util.concurrent.TimeUnit.SECONDS)
                        analysisSignal.drainPermits()
                    }
                }
            } catch(e:InterruptedException) { Thread.currentThread().interrupt() }
            finally { configPrefs.unregisterOnSharedPreferenceChangeListener(configListener) }
        }.also{it.start()}
        worker=Thread {
            var total=0L
            var retryMs=2000L
            var lastNotification=0L
            try {
                TrustedStations(applicationContext).use { store ->
                    while(running.get()) {
                        val discovery=LanDiscovery(applicationContext){}
                        try {
                            LanTransport.receiveMany(host,secret,seconds=300,maxConnections=128,onBound={runCatching{discovery.advertise()};retryMs=2000L},cancelled={!running.get()},continuous=true) { bytes ->
                                val accepted=running.get() && store.accept(bytes,System.currentTimeMillis(),allowRetry=true)!=null
                                if(accepted) {
                                    total++
                                    signalAnalysis()
                                    val now=android.os.SystemClock.elapsedRealtime()
                                    if(running.get() && (lastNotification==0L || now-lastNotification>=1000L)) {
                                        nm.notify(38471,notification(getString(R.string.sg_service_9,total.toString())))
                                        lastNotification=now
                                    }
                                }
                                accepted
                            }
                            if(running.get()) nm.notify(38471,notification(getString(R.string.sg_service_9, total.toString())))
                        } catch(e:java.io.IOException) {
                            if(running.get()) { nm.notify(38471,notification(getString(R.string.sg_service_10))); Thread.sleep(retryMs); retryMs=(retryMs*2).coerceAtMost(60000L) }
                        } finally { discovery.stop() }
                    }
                }
            } catch(e:Exception) {
                if(running.get()) nm.notify(38471,notification(getString(R.string.sg_service_11)))
            } finally { running.set(false);signalAnalysis();stopSelf() }
        }.also{it.start()}
        return START_NOT_STICKY
    }
    override fun onDestroy(){running.set(false);signalAnalysis();worker?.interrupt();analysisWorker?.interrupt();getSystemService(NotificationManager::class.java).cancel(38472);super.onDestroy()}
}
