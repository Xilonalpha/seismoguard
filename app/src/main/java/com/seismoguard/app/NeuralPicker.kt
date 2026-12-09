package com.seismoguard.app

import ai.onnxruntime.*
import android.content.Context
import java.io.File
import java.io.InputStream
import java.nio.FloatBuffer

/** Experimental inference; never promotes a model score to a confirmed earthquake. */
object NeuralPicker {
    data class Diagnostic(val windows:Long,val p:Float,val s:Float,val durationMs:Double,val completedAt:Long)
    @Volatile var liveStatus:String="STOPPED"
    @Volatile var diagnostic:Diagnostic?=null
        private set
    private val env by lazy { OrtEnvironment.getEnvironment() }
    private var cached:OrtSession?=null
    private var cachedPhases:List<String>?=null
    private var cachedNorm="std"
    @Synchronized fun release(){
        val old=cached
        cached=null;cachedPhases=null
        old?.close()
    }
    private fun file(c: Context) = File(c.filesDir,"phasenet.onnx")
    fun installed(c: Context) = file(c).isFile
    private fun contract(s: OrtSession): List<String> {
        val m=s.metadata.customMetadata
        val prefix="seiscomp.picker."
        require(m[prefix+"numComponents"]=="3" && m[prefix+"sampleRate"]?.toDoubleOrNull()==100.0 && m[prefix+"windowLength"]=="3001") { "Unsupported model dimensions or sample rate" }
        require(m[prefix+"componentOrder"]=="ZNE") { "Unsupported component order" }
        require(m[prefix+"normalization"] in setOf("std","peak")) { "Unsupported model normalization" }
        val phases=requireNotNull(m[prefix+"phases"]) { "Missing phase metadata" }.split(',').map{it.trim()}
        require(phases.size==3 && phases.toSet()==setOf("P","S","N")) { "Unsupported phase labels" }
        require(s.inputInfo.size==1 && s.outputInfo.size==1) { "Expected one model input and output" }
        for(info in listOf(s.inputInfo.values.single().info,s.outputInfo.values.single().info)) {
            require(info is TensorInfo && info.type==OnnxJavaType.FLOAT && info.shape.contentEquals(longArrayOf(1,3,3001))) { "Expected FLOAT tensor [1,3,3001]" }
        }
        return phases
    }
    @Synchronized fun install(c:Context, input:InputStream, expected:Long? = null, expectedHash:String? = null):String {
        val tmp=File(c.filesDir,"phasenet.import")
        try {
            val hash = input.use { src -> tmp.outputStream().use { dst -> ModelTransfer.copy(src,dst,expected) } }
            require(expectedHash == null || hash == expectedHash) { "Model SHA-256 mismatch" }
            OrtSession.SessionOptions().use { opts -> env.createSession(tmp.absolutePath,opts).use { contract(it) } }
            release()
            check(tmp.renameTo(file(c))) { "Cannot install validated model" }
            diagnostic=null
            return c.getString(R.string.sg_engine_0, hash)
        } finally { tmp.delete() }
    }
    fun download(c: Context): String {
        val client = okhttp3.OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false)
            .callTimeout(120, java.util.concurrent.TimeUnit.SECONDS).build()
        val request = okhttp3.Request.Builder().url(ModelTransfer.URL).build()
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { c.getString(R.string.sg_engine_1, response.code) }
            val body = requireNotNull(response.body)
            install(c, body.byteStream(), body.contentLength().takeIf { it >= 0 }, "d8f6632e902d0a5efa2ecab6bac604be26546290cb37cdbdd2678fd4e5939a02")
        }
    }
    @Synchronized fun selfTest(c:Context):String {
        require(installed(c)) { "ONNX: not installed" }
        val started=android.os.SystemClock.elapsedRealtimeNanos()
        OrtSession.SessionOptions().use { opts ->
            opts.setIntraOpNumThreads(2)
            env.createSession(file(c).absolutePath,opts).use { session ->
                contract(session)
                // Zero tensor is a runtime diagnostic only, never a seismic observation.
                OnnxTensor.createTensor(env,FloatBuffer.wrap(FloatArray(9003)),longArrayOf(1,3,3001)).use { input ->
                    session.run(mapOf(session.inputNames.single() to input)).use { result ->
                        val output=(result[0] as OnnxTensor).floatBuffer
                        require(output.remaining()==9003)
                        while(output.hasRemaining()){val v=output.get();require(v.isFinite() && v in 0f..1f)}
                    }
                }
            }
        }
        return "ONNX: OK\n[1,3,3001]: OK\nRuntime: OK\nms = ${(android.os.SystemClock.elapsedRealtimeNanos()-started)/1e6}\nSELF_TEST_ONLY"
    }
    data class PhaseScore(val phase:String,val score:Float,val elapsedNs:Long)
    fun analyze(c:Context,w:PhaseNetInput.Window):String {
        val scores=infer(c,w) ?: return c.getString(R.string.sg_live_11)
        return scores.joinToString("\n") { c.getString(R.string.sg_engine_2,it.phase,it.score.toString(),it.elapsedNs.toString()) }
    }
    @Synchronized fun infer(c:Context,w:PhaseNetInput.Window):List<PhaseScore>? {
        if(!file(c).isFile) { release();return null }
        require(w.startNs>=0 && w.startNs<=Long.MAX_VALUE-30_000_000_000L)
        require(w.channels.size==3 && w.channels.all { it.size==3001 && it.all { v->v.isFinite() } })
        if(cached==null){
            OrtSession.SessionOptions().use { opts ->
                opts.setIntraOpNumThreads(2)
                val session=env.createSession(file(c).absolutePath,opts)
                try { cachedPhases=contract(session);cachedNorm=session.metadata.customMetadata["seiscomp.picker.normalization"] ?: "std";cached=session }
                catch(e:Throwable){session.close();throw e}
            }
        }
        val started=android.os.SystemClock.elapsedRealtimeNanos()
        val s=requireNotNull(cached)
        val phases=requireNotNull(cachedPhases)
        try {
                val scales=FloatArray(3){c -> if(cachedNorm=="peak") { val peak=w.channels[c].maxOf { kotlin.math.abs(it) }; require(peak>0f); 1f/peak } else kotlin.math.sqrt(3000f/3001f) }
                val flat=FloatArray(9003){i->w.channels[i/3001][i%3001]*scales[i/3001]}
                require(flat.all { it.isFinite() }) { "Non-finite normalized input" }
                OnnxTensor.createTensor(env,FloatBuffer.wrap(flat),longArrayOf(1,3,3001)).use { t ->
                    s.run(mapOf(s.inputNames.single() to t)).use { r ->
                        val output=(r[0] as OnnxTensor).floatBuffer
                        require(output.remaining()==9003)
                        val values=FloatArray(9003); output.get(values)
                        require(values.all{it.isFinite() && it in 0f..1f})
                        val scores=listOf("P","S").map { phase -> val row=phases.indexOf(phase)*3001; val i=(0..3000).maxByOrNull{values[row+it]}!!; PhaseScore(phase,values[row+i],w.startNs+i*PhaseNetInput.STEP_NS) }
                        diagnostic=Diagnostic((diagnostic?.windows ?: 0L)+1,scores[0].score,scores[1].score,(android.os.SystemClock.elapsedRealtimeNanos()-started)/1e6,android.os.SystemClock.elapsedRealtime())
                        return scores
                    }
                }
        } catch(e:Exception){release();throw e}
    }
}
