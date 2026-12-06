package com.seismoguard.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.*
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors

/** Foreground-only, opt-in stream. No local sensor data is transmitted. */
class EmscLive(context: Context, private val status: (String)->Unit) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val writer = Executors.newSingleThreadExecutor()
    private val client = OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private var socket: WebSocket? = null
    private var active = false
    private var attempt = 0
    private var generation = 0L
    fun start() { if(active) return; active=true; attempt=0; connect() }
    fun stop() { active=false; generation++; handler.removeCallbacksAndMessages(null); socket?.cancel(); socket=null; status("Flux EMSC oprit") }
    fun close() { stop(); writer.shutdownNow(); client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll() }
    private fun connect() {
        if(!active) return
        val token=++generation
        status("Conectare EMSC…")
        socket=client.newWebSocket(Request.Builder().url("wss://www.seismicportal.eu/standing_order/websocket").build(),object:WebSocketListener(){
            override fun onOpen(webSocket:WebSocket,response:Response) { handler.post { if(active && token==generation) status("EMSC conectat; aștept date") } }
            override fun onMessage(webSocket:WebSocket,text:String) {
                handler.post {
                    if(!active || token!=generation) return@post
                    val event=runCatching { parse(text,System.currentTimeMillis()) }.getOrNull() ?: return@post
                    attempt=0
                    writer.execute {
                        val saved=runCatching { CatalogStore(app).use { it.save(listOf(event)) } }.isSuccess
                        handler.post { if(active && token==generation) status(if(saved) "EMSC: raport primit și salvat" else "EMSC: eroare stocare") }
                    }
                }
            }
            override fun onClosing(webSocket:WebSocket,code:Int,reason:String) { webSocket.close(code,null) }
            override fun onClosed(webSocket:WebSocket,code:Int,reason:String) { retry(token) }
            override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?) { retry(token) }
        })
    }
    private fun retry(token:Long) { handler.post {
        if(!active || token!=generation) return@post
        generation++; socket?.cancel(); socket=null
        val delay=LiveCatalogPolicy.retrySeconds(attempt++).coerceAtMost(60)
        status("EMSC indisponibil; reîncercare în $delay s")
        handler.postDelayed({connect()},delay*1000)
    } }
    companion object {
        fun parse(text:String,now:Long):CatalogEvent? {
            require(text.length<=LiveCatalogPolicy.MAX_MESSAGE)
            val root=JSONObject(text)
            if(root.optString("action") !in setOf("create","update")) return null
            val data=root.getJSONObject("data"); val p=data.getJSONObject("properties")
            fun number(key:String)=p.optDouble(key).takeIf{it.isFinite()}
            val id=p.optString("unid").takeIf{it.isNotBlank()} ?: return null
            val event=CatalogEvent("EMSC",id,Instant.parse(p.getString("time")).toEpochMilli(),p.optString("flynn_region","Locație indisponibilă"),number("mag"),number("lat"),number("lon"),number("depth"),p.optString("magtype").takeIf{it.isNotBlank()},p.optString("auth").takeIf{it.isNotBlank()})
            return event.takeIf{LiveCatalogPolicy.acceptable(it,now)}
        }
    }
}
