package com.seismoguard.app
object ArchiveDigest {
    fun sha256(bytes:ByteArray):String=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
}
