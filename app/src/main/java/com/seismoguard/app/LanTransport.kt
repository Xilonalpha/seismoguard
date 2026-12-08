package com.seismoguard.app

import java.io.*
import java.net.*
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Explicitly paired LAN transport. Signed station authorization remains mandatory. */
object LanTransport {
 const val PORT=38471
 private const val MAGIC=0x53474c32
 private const val MAX=StationWire.MAX_BYTES+28
 private val random=SecureRandom()
 fun newSecret():String=Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also{random.nextBytes(it)})
 fun key(secret:String):ByteArray=Base64.getUrlDecoder().decode(secret).also{require(it.size==32)}
 fun seal(bytes:ByteArray,key:ByteArray):ByteArray {
  require(bytes.size in 1..StationWire.MAX_BYTES && key.size==32)
  val nonce=ByteArray(12).also{random.nextBytes(it)}
  val cipher=Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.ENCRYPT_MODE,SecretKeySpec(key,"AES"),GCMParameterSpec(128,nonce))
  cipher.updateAAD("SeismoGuard LAN v2".toByteArray())
  return nonce+cipher.doFinal(bytes)
 }
 fun open(bytes:ByteArray,key:ByteArray):ByteArray {
  require(bytes.size in 29..MAX && key.size==32)
  val cipher=Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.DECRYPT_MODE,SecretKeySpec(key,"AES"),GCMParameterSpec(128,bytes.copyOfRange(0,12)))
  cipher.updateAAD("SeismoGuard LAN v2".toByteArray())
  return cipher.doFinal(bytes.copyOfRange(12,bytes.size))
 }
 fun write(out:OutputStream,bytes:ByteArray,key:ByteArray){val data=seal(bytes,key);DataOutputStream(out).apply{writeInt(MAGIC);writeInt(data.size);write(data);flush()}}
 fun read(input:InputStream,key:ByteArray):ByteArray=DataInputStream(input).let{d->require(d.readInt()==MAGIC);val n=d.readInt();require(n in 29..MAX);open(ByteArray(n).also{d.readFully(it)},key)}
 fun localAddress(host:String):InetAddress {
  require(host.matches(Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")))
  require(host.split('.').all{it.toInt() in 0..255})
  return InetAddress.getByName(host).also{require(it.isSiteLocalAddress && !it.isLoopbackAddress)}
 }
 fun bindAddress(host:String):InetSocketAddress = if(host.isEmpty()) InetSocketAddress(PORT) else InetSocketAddress(localAddress(host),PORT)
 fun allowedPeer(address:InetAddress):Boolean = address is Inet4Address && address.isSiteLocalAddress && !address.isLoopbackAddress
 /** V2 acknowledgement binds the result to the exact encrypted request. */
 fun acknowledgement(request:ByteArray,accepted:Boolean):ByteArray = byteArrayOf(2,if(accepted) 1 else 0)+java.security.MessageDigest.getInstance("SHA-256").digest(request)
 fun confirmed(request:ByteArray,ack:ByteArray):Boolean {
  require(ack.size==34 && ack[0]==2.toByte() && ack[1].toInt() in 0..1)
  require(java.security.MessageDigest.isEqual(ack,acknowledgement(request,ack[1]==1.toByte())))
  return ack[1]==1.toByte()
 }
 fun send(host:String,secret:String,bytes:ByteArray):Boolean {
  require(bytes.size in 1..StationWire.MAX_BYTES-16)
  val k=key(secret);try { Socket().use{s->s.connect(InetSocketAddress(localAddress(host),PORT),5000);s.soTimeout=5000
   // Unique challenge prevents replay of acknowledgements even for identical payloads.
   val request=ByteArray(16).also{random.nextBytes(it)}+bytes
   write(s.getOutputStream(),request,k)
   return confirmed(request,read(s.getInputStream(),k))
  } } finally { k.fill(0) }
 }
 data class Reception(val accepted:Int,val rejected:Int,val failed:Int)
 fun receiveMany(bind:String,secret:String,seconds:Int=60,maxConnections:Int=32,onBound:()->Unit={},cancelled:()->Boolean={false},continuous:Boolean=false,accept:(ByteArray)->Boolean):Reception {
  require(seconds in 1..300 && maxConnections in 1..128)
  val k=key(secret);var accepted=0;var rejected=0;var failed=0
  val deadline=if(continuous) Long.MAX_VALUE else System.nanoTime()+seconds*1_000_000_000L
  try { ServerSocket().use{server->server.reuseAddress=true;server.bind(bindAddress(bind));onBound()
   var connections=0
   while(continuous || connections<maxConnections){
    val remaining=(deadline-System.nanoTime())/1_000_000
    if(cancelled() || remaining<=0)return Reception(accepted,rejected,failed)
    server.soTimeout=remaining.coerceAtMost(1000).toInt().coerceAtLeast(1)
    // Poll until the deadline, not merely until the first idle interval.
    var client:Socket?=null
    while(client==null){val left=(deadline-System.nanoTime())/1_000_000;if(cancelled() || left<=0)return Reception(accepted,rejected,failed);server.soTimeout=left.coerceAtMost(if(continuous) 5000 else 1000).toInt().coerceAtLeast(1);client=try{server.accept()}catch(e:SocketTimeoutException){null}}
    connections++
    client.use{s->try{
     require(allowedPeer(s.inetAddress) && allowedPeer(s.localAddress));s.soTimeout=((deadline-System.nanoTime())/1_000_000).coerceIn(1,5000).toInt()
     val request=read(s.getInputStream(),k);require(request.size>16)
     val ok=accept(request.copyOfRange(16,request.size));if(ok)accepted++ else rejected++
     write(s.getOutputStream(),acknowledgement(request,ok),k)
    }catch(e:Exception){failed++}}
   }
  };return Reception(accepted,rejected,failed) } finally { k.fill(0) }
 }
}
