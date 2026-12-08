package com.seismoguard.app

import java.nio.ByteBuffer
import java.security.MessageDigest

/** Opaque research messages; caller must verify station signatures before processing. */
class ResearchRelayClient(private val endpoint:String,private val token:String) {
    data class Message(val id:Long,val payload:ByteArray)
    fun submit(payload:ByteArray) {
        require(payload.size in 1..65520)
        require(!payload.take(8).toByteArray().contentEquals("SGPOLL1:".toByteArray(Charsets.US_ASCII)))
        val expected=MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2,'0')
        }
        val response=ResearchInternetTransport.exchange(endpoint,token,payload)
        check(response.contentEquals(expected.toByteArray(Charsets.US_ASCII)))
    }
    fun poll(after:Long):List<Message> {
        require(after in 0..999999999999999999L)
        val data=ResearchInternetTransport.exchange(endpoint,token,"SGPOLL1:$after".toByteArray(Charsets.US_ASCII))
        val b=ByteBuffer.wrap(data)
        require(b.remaining()>=4)
        val magic=ByteArray(4);b.get(magic)
        require(magic.contentEquals("SGR1".toByteArray(Charsets.US_ASCII)))
        var last=after
        val out=mutableListOf<Message>()
        while(b.hasRemaining()){
            require(b.remaining()>=12 && out.size<100)
            val id=b.long;val n=b.int
            require(id>last && n in 1..65520 && n<=b.remaining())
            val payload=ByteArray(n);b.get(payload)
            out.add(Message(id,payload));last=id
        }
        return out
    }
}
