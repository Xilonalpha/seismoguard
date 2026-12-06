package com.seismoguard.app

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.Signature
import java.security.MessageDigest
import java.util.Base64

/** Offline authenticated exchange. Trust must be established out of band. */
object SignedStationBatch {
 data class Envelope(val station:String,val sequence:Long,val issuedMs:Long,val csv:String,val signature:String)
 fun generateKey():KeyPair=KeyPairGenerator.getInstance("EC").apply{initialize(256)}.generateKeyPair()
 fun fingerprint(key:PublicKey):String=MessageDigest.getInstance("SHA-256").digest(key.encoded).joinToString(""){ "%02x".format(it.toInt() and 255) }
 private fun payload(e:Envelope):ByteArray {
  require(e.station.matches(Regex("[A-Za-z0-9_-]{1,80}")) && e.sequence>=0 && e.issuedMs>0 && e.csv.toByteArray(Charsets.UTF_8).size<=65536)
  return ("SG1\n${e.station}\n${e.sequence}\n${e.issuedMs}\n${e.csv}").toByteArray(Charsets.UTF_8)
 }
 fun sign(station:String,sequence:Long,issuedMs:Long,csv:String,key:KeyPair):Envelope {
  val e=Envelope(station,sequence,issuedMs,csv,"")
  require(StationExchange.parse(csv).single().station==station)
  val sig=Signature.getInstance("SHA256withECDSA").apply{initSign(key.private);update(payload(e))}.sign()
  return e.copy(signature=Base64.getEncoder().encodeToString(sig))
 }
 fun verify(e:Envelope,key:PublicKey,expectedStation:String,lastSequence:Long,nowMs:Long):StationExchange.Pick? = runCatching {
  require(nowMs>0 && e.station==expectedStation && e.sequence>lastSequence && e.issuedMs<=nowMs && nowMs-e.issuedMs in 0..86400000L && e.signature.length<=256)
  require(Signature.getInstance("SHA256withECDSA").apply{initVerify(key);update(payload(e))}.verify(Base64.getDecoder().decode(e.signature)))
  StationExchange.parse(e.csv).single().also{require(it.station==expectedStation && it.utcMs<=e.issuedMs && e.issuedMs-it.utcMs<=86400000.0)}
 }.getOrNull()
}
