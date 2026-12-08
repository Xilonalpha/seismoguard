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
    // Local receipt index: no raw coordinates, CSV or transport secret are persisted here.
    private fun receipts(c:Context)=c.getSharedPreferences("station_delivery_receipts",Context.MODE_PRIVATE)
    private fun receiptKey(host:String,secret:String,bytes:ByteArray):String {
        val e=StationWire.decode(bytes)
        val mac=javax.crypto.Mac.getInstance("HmacSHA256")
        val raw=LanTransport.key(secret)
        try { mac.init(javax.crypto.spec.SecretKeySpec(raw,"HmacSHA256")) } finally { raw.fill(0) }
        return mac.doFinal((host+"\n"+e.station+"\n"+e.csv).toByteArray(Charsets.UTF_8))
            .joinToString(""){ "%02x".format(it.toInt() and 255) }
    }
    @Synchronized fun recordDelivery(c:Context,id:String,message:Message) {
        val now=System.currentTimeMillis()
        val prefs=receipts(c)
        val editor=prefs.edit()
        for((k,v) in prefs.all) {
            val stamp=(v as? String)?.substringBefore(':')?.toLongOrNull()
            if(stamp==null || !OutboxPolicy.valid(stamp,now)) editor.remove(k)
        }
        editor.putString(receiptKey(message.host,message.secret,message.bytes),"$now:$id")
        check(editor.commit())
    }
    private fun deliveredId(c:Context,host:String,secret:String,bytes:ByteArray):String? {
        val value=receipts(c).getString(receiptKey(host,secret,bytes),null) ?: return null
        val stamp=value.substringBefore(':').toLongOrNull() ?: return null
        return value.substringAfter(':').takeIf{OutboxPolicy.valid(stamp,System.currentTimeMillis())}
    }
    @Synchronized fun alreadyDelivered(c:Context,message:Message):Boolean =
        deliveredId(c,message.host,message.secret,message.bytes)!=null
    enum class DeliveryState { NEW, PENDING, DELIVERED }
    data class Submission(val id:String,val state:DeliveryState)
    fun enqueue(c:Context,host:String,secret:String,bytes:ByteArray):String = submit(c,host,secret,bytes).id
    @Synchronized fun submit(c:Context,host:String,secret:String,bytes:ByteArray):Submission {
        DynamicDestination.validate(host);LanTransport.key(secret).fill(0)
        require(bytes.size in 1..StationWire.MAX_BYTES-16)
        val envelope=StationWire.decode(bytes)
        require(OutboxPolicy.valid(envelope.issuedMs,System.currentTimeMillis()))
        deliveredId(c,host,secret,bytes)?.let{return Submission(it,DeliveryState.DELIVERED)}
        for (existingId in pendingIds(c)) {
            val existing=runCatching{read(c,existingId)}.getOrNull() ?: continue
            if(existing.host!=host || existing.secret!=secret) continue
            val previous=runCatching{StationWire.decode(existing.bytes)}.getOrNull() ?: continue
            if(previous.station==envelope.station && previous.csv==envelope.csv &&
                OutboxPolicy.valid(previous.issuedMs,System.currentTimeMillis())) {
                schedule(c,existingId)
                return Submission(existingId,DeliveryState.PENDING)
            }
        }
        val id=UUID.randomUUID().toString();val f=file(c,id)
        val plain=ByteArrayOutputStream().also{out->DataOutputStream(out).use{it.writeUTF(host);it.writeUTF(secret);it.writeInt(bytes.size);it.write(bytes)}}.toByteArray()
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());cipher.updateAAD(id.toByteArray())
        val encrypted=try{cipher.iv+cipher.doFinal(plain)}finally{plain.fill(0)}
        val atomic=android.util.AtomicFile(f);val stream=atomic.startWrite()
        try{stream.write(encrypted);atomic.finishWrite(stream)}catch(e:Exception){atomic.failWrite(stream);throw e}
        schedule(c,id);return Submission(id,DeliveryState.NEW)
    }
    private fun schedule(c:Context,id:String){
        val work=OneTimeWorkRequestBuilder<StationDeliveryWorker>().setInputData(workDataOf("id" to id)).addTag(TAG)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.SECONDS).build()
        WorkManager.getInstance(c).enqueueUniqueWork("station-$id",ExistingWorkPolicy.KEEP,work)
    }
    private fun pendingIds(c:Context):List<String> = dir(c).listFiles().orEmpty()
        .map{it.name.removeSuffix(".bak")}
        .filter{runCatching{UUID.fromString(it).toString()==it}.getOrDefault(false)}
        .distinct().sorted()
    @Synchronized fun recover(c:Context){
        for(id in pendingIds(c)) {
            val message=try { read(c,id) } catch(e:Exception) { schedule(c,id); continue }
            if(message==null) continue
            val issued=try { StationWire.decode(message.bytes).issuedMs } catch(e:Exception) {
                runCatching { quarantine(c,id) }; continue
            }
            if(runCatching{deliveredId(c,message.host,message.secret,message.bytes)!=null}.getOrDefault(false)) remove(c,id)
            else if(OutboxPolicy.valid(issued,System.currentTimeMillis())) schedule(c,id)
            else if(issued>0 && System.currentTimeMillis()>=issued) remove(c,id)
        }
    }
    fun exists(c:Context,id:String)=file(c,id).let{it.exists() || File(it.path+".bak").exists()}
    fun pending(c:Context)=pendingIds(c).size
    // Preserve unreadable encrypted files; retry transient storage/Keystore failures.
    @Synchronized fun quarantine(c:Context,id:String) {
        val source=file(c,id)
        val target=File(c.noBackupFilesDir,"station-outbox-quarantine").apply{mkdirs()}
        for (suffix in listOf("", ".bak", ".new")) {
            val item=File(source.path+suffix)
            if(item.exists() && !item.renameTo(File(target,id+suffix))) throw IOException("Cannot quarantine outbox entry")
        }
    }
    @Synchronized fun read(c:Context,id:String):Message? {
        val f=file(c,id);if(!exists(c,id))return null
        val data=android.util.AtomicFile(f).openRead().use{stream->
            val size=stream.channel.size();require(size in 29..(StationWire.MAX_BYTES+512).toLong());stream.readBytes()
        };val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,data.copyOfRange(0,12)));cipher.updateAAD(id.toByteArray())
        val plain=cipher.doFinal(data.copyOfRange(12,data.size))
        try{return DataInputStream(plain.inputStream()).use{val h=it.readUTF();val s=it.readUTF();val n=it.readInt();require(n in 1..StationWire.MAX_BYTES-16);val b=ByteArray(n);it.readFully(b);require(it.read()==-1);Message(h,s,b)}}finally{plain.fill(0)}
    }
    @Synchronized fun remove(c:Context,id:String){android.util.AtomicFile(file(c,id)).delete()}
    @Synchronized fun cancelStation(c:Context,stationId:String) {
        val target=DynamicDestination.encode(stationId)
        pendingIds(c).forEach { id ->
            if(runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false)) {
                val message=runCatching{read(c,id)}.getOrNull()
                if(message?.host==target) {
                    remove(c,id)
                    WorkManager.getInstance(c).cancelUniqueWork("station-$id")
                }
            }
        }
    }
    @Synchronized fun cancelAll(c:Context){WorkManager.getInstance(c).cancelAllWorkByTag(TAG);dir(c).listFiles()?.forEach{it.delete()};File(c.noBackupFilesDir,"station-outbox-quarantine").listFiles()?.forEach{it.delete()}}
}
class StationDeliveryWorker(c:Context,p:WorkerParameters):Worker(c,p){
    override fun doWork():Result {
        val id=inputData.getString("id")?:return Result.failure()
        if(isStopped)return Result.retry()
        val message=try{StationOutbox.read(applicationContext,id)}catch(e:Exception){
            if(runAttemptCount<5) return Result.retry()
            try { StationOutbox.quarantine(applicationContext,id) } catch(e:Exception) { return Result.retry() }
            return Result.failure()
        }?:return Result.success()
        if (try { StationOutbox.alreadyDelivered(applicationContext,message) } catch(e:Exception) { return Result.retry() }) {
            StationOutbox.remove(applicationContext,id)
            return Result.success()
        }
        val decision=try{OutboxPolicy.attempt(StationWire.decode(message.bytes).issuedMs,System.currentTimeMillis()){
            val host=DynamicResolver.resolve(applicationContext,message.host){isStopped || !StationOutbox.exists(applicationContext,id)}
            if(isStopped || !StationOutbox.exists(applicationContext,id)) throw IOException("Delivery cancelled")
            if(!OutboxPolicy.valid(StationWire.decode(message.bytes).issuedMs,System.currentTimeMillis())) return@attempt false
            LanTransport.send(host,message.secret,message.bytes)
        }}catch(e:Exception){return Result.failure()}
        if(decision==OutboxPolicy.Decision.RETRY)return Result.retry()
        if(decision==OutboxPolicy.Decision.DELIVERED) {
            try { StationOutbox.recordDelivery(applicationContext,id,message) } catch(e:Exception) { return Result.retry() }
        }
        StationOutbox.remove(applicationContext,id)
        return if(decision==OutboxPolicy.Decision.DELIVERED)Result.success() else Result.failure()
    }
}
