package com.seismoguard.app

import java.io.*
import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import java.security.interfaces.ECPublicKey
import java.util.Base64

/** Bounded binary exchange; no Java object deserialization. */
object StationWire {
 const val MAX_BYTES=67000
 fun encode(e:SignedStationBatch.Envelope):ByteArray {
  val out=ByteArrayOutputStream()
  DataOutputStream(out).use { d ->
   d.writeInt(0x53473101); d.writeUTF(e.station); d.writeLong(e.sequence); d.writeLong(e.issuedMs)
   val csv=e.csv.toByteArray(Charsets.UTF_8); require(csv.size<=65536); d.writeInt(csv.size); d.write(csv); d.writeUTF(e.signature)
  }
  return out.toByteArray().also{require(it.size<=MAX_BYTES)}
 }
 fun decode(bytes:ByteArray):SignedStationBatch.Envelope {
  require(bytes.size<=MAX_BYTES)
  return DataInputStream(bytes.inputStream()).use { d ->
   require(d.readInt()==0x53473101); val station=d.readUTF(); val seq=d.readLong(); val time=d.readLong()
   require(station.matches(Regex("[A-Za-z0-9_-]{1,80}")) && seq>=0 && time>0)
   val n=d.readInt(); require(n in 1..65536 && n<=d.available()); val csv=ByteArray(n); d.readFully(csv)
   val decoded=Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(csv)).toString()
   val sig=d.readUTF(); require(sig.length in 1..256 && d.read()==-1)
   SignedStationBatch.Envelope(station,seq,time,decoded,sig)
  }
 }
 fun read(input:InputStream):ByteArray { val out=ByteArrayOutputStream(); val b=ByteArray(4096); while(true){val n=input.read(b); if(n<0)break; require(n>0 && out.size()+n<=MAX_BYTES);out.write(b,0,n)};return out.toByteArray() }
 fun publicKey(encoded:String):PublicKey { require(encoded.length in 1..512); val key=KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(encoded))) as ECPublicKey; require(key.params.curve.field.fieldSize==256);return key }
}
