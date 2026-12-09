package com.seismoguard.app

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

object ModelTransfer {
    const val URL = "https://raw.githubusercontent.com/swiss-seismological-service/scdlrtpicker/f51190a288ff89d213b5348d25ea01f50f83a849/models/phasenet_ethz.onnx"
    const val MAX_BYTES = 128L * 1024 * 1024
    fun copy(input: InputStream, output: OutputStream, expected: Long? = null, max: Long = MAX_BYTES): String {
        require(max > 0 && (expected == null || expected in 1..max)) { "Invalid model size: $expected (maximum $max bytes)" }
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(n > 0 && n.toLong() <= max-total) { "Model prea mare sau flux invalid" }
            total += n
            digest.update(buffer,0,n)
            output.write(buffer,0,n)
        }
        require(total > 0 && (expected == null || total == expected)) { "Model incomplet" }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
