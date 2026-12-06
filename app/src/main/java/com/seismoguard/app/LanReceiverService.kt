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
        val nm=getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("lan_receiver",getString(R.string.sg_service_5),NotificationManager.IMPORTANCE_LOW))
        startForeground(38471,notification(getString(R.string.sg_service_6)))
        running.set(true)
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
                        Thread.sleep(15000)
                    }
                }
            } catch(e:InterruptedException) { Thread.currentThread().interrupt() }
        }.also{it.start()}
        worker=Thread {
            var total=0L
            try {
                TrustedStations(applicationContext).use { store ->
                    while(running.get()) {
                        val discovery=LanDiscovery(applicationContext){}
                        try {
                            val result=LanTransport.receiveMany(host,secret,seconds=300,maxConnections=128,onBound={runCatching{discovery.advertise()}},cancelled={!running.get()}) { bytes ->
                                running.get() && store.accept(bytes,System.currentTimeMillis(),allowRetry=true)!=null
                            }
                            total+=result.accepted
                            if(running.get()) nm.notify(38471,notification(getString(R.string.sg_service_9, total.toString())))
                        } catch(e:java.io.IOException) {
                            if(running.get()) { nm.notify(38471,notification(getString(R.string.sg_service_10))); Thread.sleep(2000) }
                        } finally { discovery.stop() }
                    }
                }
            } catch(e:Exception) {
                if(running.get()) nm.notify(38471,notification(getString(R.string.sg_service_11)))
            } finally { running.set(false);stopSelf() }
        }.also{it.start()}
        return START_NOT_STICKY
    }
    override fun onDestroy(){running.set(false);worker?.interrupt();analysisWorker?.interrupt();getSystemService(NotificationManager::class.java).cancel(38472);super.onDestroy()}
}
