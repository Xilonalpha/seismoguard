package com.seismoguard.app

import java.io.IOException
import java.security.MessageDigest

/** Retry identical signed bytes only on transport errors, never on explicit rejection. */
object DeliveryRetry {
 fun digest(bytes:ByteArray):String=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){ "%02x".format(it.toInt() and 255) }
 fun matches(sequence:Long,last:Long,digest:String,stored:String?):Boolean = sequence>=0 && sequence==last && stored!=null && MessageDigest.isEqual(digest.toByteArray(),stored.toByteArray())
 fun send(attempts:Int=3, pause:(Long)->Unit={Thread.sleep(it)}, operation:()->Boolean):Boolean {
  require(attempts in 1..5)
  repeat(attempts){i->
   try{return operation()}catch(e:IOException){if(i==attempts-1)throw e;pause(500L shl i)}
  }
  error("unreachable")
 }
}
