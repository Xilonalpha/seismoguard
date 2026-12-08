package com.seismoguard.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.work.*
import java.io.*
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Explicitly approved messages, encrypted at rest; WorkManager stores only opaque IDs. */
object StationOutbox {
    private const val ALIAS="seismoguard-outbox-v1"
    private const val TAG="station-outbox"
    private fun dir(c:Context)=File(c.noBackupFilesDir,"station-outbox").apply{mkdirs()}
    private fun file(c:Context,id:String):File { require(UUID.fromString(id).toString()==id);return File(dir(c),id) }
    @Synchronized private fun key():SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        return (ks.getKey(ALIAS,null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    data class Message(val host:String,val secret:String,val bytes:ByteArray)
    @Synchronized fun enqueue(c:Context,host:String,secret:String,bytes:ByteArray):String {
        DynamicDestination.validate(host);LanTransport.key(secret).fill(0)
        val envelope=StationWire.decode(bytes)
        for (entry in dir(c).listFiles().orEmpty()) {
            val existingId=entry.name
            if(!runCatching{UUID.fromString(existingId).toString()==existingId}.getOrDefault(false)) continue
            val existing=runCatching{read(c,existingId)}.getOrNull() ?: continue
            if(existing.host!=host || existing.secret!=secret) continue
            val previous=runCatching{StationWire.decode(existing.bytes)}.getOrNull() ?: continue
            if(previous.station==envelope.station && previous.csv==envelope.csv &&
                System.currentTimeMillis()-previous.issuedMs in 0..86400000L) {
                schedule(c,existingId)
                return existingId
            }
        }
        require(bytes.size<=StationWire.MAX_BYTES-16)
        val id=UUID.randomUUID().toString();val f=file(c,id)
        val plain=ByteArrayOutputStream().also{out->DataOutputStream(out).use{it.writeUTF(host);it.writeUTF(secret);it.writeInt(bytes.size);it.write(bytes)}}.toByteArray()
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());cipher.updateAAD(id.toByteArray())
        val encrypted=try{cipher.iv+cipher.doFinal(plain)}finally{plain.fill(0)}
        val atomic=android.util.AtomicFile(f);val stream=atomic.startWrite()
        try{stream.write(encrypted);atomic.finishWrite(stream)}catch(e:Exception){atomic.failWrite(stream);throw e}
        schedule(c,id);return id
    }
    private fun schedule(c:Context,id:String){
        val work=OneTimeWorkRequestBuilder<StationDeliveryWorker>().setInputData(workDataOf("id" to id)).addTag(TAG)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.SECONDS).build()
        WorkManager.getInstance(c).enqueueUniqueWork("station-$id",ExistingWorkPolicy.KEEP,work)
    }
    fun recover(c:Context){dir(c).listFiles()?.filter{runCatching{UUID.fromString(it.name).toString()==it.name}.getOrDefault(false)}?.forEach{schedule(c,it.name)}}
    fun exists(c:Context,id:String)=file(c,id).exists()
    fun pending(c:Context)=dir(c).listFiles()?.count{runCatching{UUID.fromString(it.name).toString()==it.name}.getOrDefault(false)}?:0
    fun read(c:Context,id:String):Message? {
        val f=file(c,id);if(!f.exists())return null
        require(f.length() in 29..(StationWire.MAX_BYTES+512).toLong())
        val data=f.readBytes();val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,data.copyOfRange(0,12)));cipher.updateAAD(id.toByteArray())
        val plain=cipher.doFinal(data.copyOfRange(12,data.size))
        try{return DataInputStream(plain.inputStream()).use{val h=it.readUTF();val s=it.readUTF();val n=it.readInt();require(n in 1..StationWire.MAX_BYTES-16);val b=ByteArray(n);it.readFully(b);require(it.read()==-1);Message(h,s,b)}}finally{plain.fill(0)}
    }
    @Synchronized fun remove(c:Context,id:String){android.util.AtomicFile(file(c,id)).delete()}
    @Synchronized fun cancelStation(c:Context,stationId:String) {
        val target=DynamicDestination.encode(stationId)
        dir(c).listFiles()?.forEach { entry ->
            val id=entry.name
            if(runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false)) {
                val message=runCatching{read(c,id)}.getOrNull()
                if(message?.host==target) {
                    remove(c,id)
                    WorkManager.getInstance(c).cancelUniqueWork("station-$id")
                }
            }
        }
    }
    @Synchronized fun cancelAll(c:Context){WorkManager.getInstance(c).cancelAllWorkByTag(TAG);dir(c).listFiles()?.forEach{it.delete()}}
}
class StationDeliveryWorker(c:Context,p:WorkerParameters):Worker(c,p){
    override fun doWork():Result {
        val id=inputData.getString("id")?:return Result.failure()
        if(isStopped)return Result.retry()
        val message=try{StationOutbox.read(applicationContext,id)}catch(e:Exception){return Result.failure()}?:return Result.success()
        val decision=try{OutboxPolicy.attempt(StationWire.decode(message.bytes).issuedMs,System.currentTimeMillis()){
            val host=DynamicResolver.resolve(applicationContext,message.host){isStopped || !StationOutbox.exists(applicationContext,id)}
            if(isStopped || !StationOutbox.exists(applicationContext,id)) throw IOException("Delivery cancelled")
            LanTransport.send(host,message.secret,message.bytes)
        }}catch(e:Exception){return Result.failure()}
        if(decision==OutboxPolicy.Decision.RETRY)return Result.retry()
        StationOutbox.remove(applicationContext,id)
        return if(decision==OutboxPolicy.Decision.DELIVERED)Result.success() else Result.failure()
    }
}
