package com.seismoguard.app

object OutboxPolicy {
    const val VALIDITY_MS = 86_400_000L
    enum class Decision { DELIVERED, REJECTED, RETRY, EXPIRED }
    fun valid(issued:Long, now:Long):Boolean = issued > 0 && now >= issued && now-issued <= VALIDITY_MS
    fun attempt(issued:Long, now:Long, send:()->Boolean):Decision {
        if(!valid(issued,now)) return Decision.EXPIRED
        return try { if(send()) Decision.DELIVERED else Decision.REJECTED }
        catch(e:java.io.IOException) { Decision.RETRY }
    }
}
