package com.seismoguard.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.ECGenParameterSpec

object StationIdentity {
 private const val ALIAS="seismoguard.station.v1"
 @Synchronized fun key():KeyPair {
  val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  if(!store.containsAlias(ALIAS)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore").apply {
   initialize(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY).setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build())
  }.generateKeyPair()
  val entry=store.getEntry(ALIAS,null) as KeyStore.PrivateKeyEntry
  return KeyPair(entry.certificate.publicKey,entry.privateKey)
 }
 @Synchronized fun export(context:android.content.Context,pick:StationExchange.Pick):ByteArray {
  val k=key(); val id=SignedStationBatch.fingerprint(k.public)
  require(pick.station==id)
  val prefs=context.getSharedPreferences("station_sequence",0)
  val seq=Math.addExact(prefs.getLong(id,-1),1L)
  val now=System.currentTimeMillis()
  val csv=StationExport.csv(pick,now)
  val bytes=StationWire.encode(SignedStationBatch.sign(id,seq,now,csv,k))
  check(prefs.edit().putLong(id,seq).commit())
  return bytes
 }
 fun id()=SignedStationBatch.fingerprint(key().public)
}
