package com.seismoguard.app

import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Explicitly configured research relay; invoke off the UI thread.
 * No default server, no public alert dispatch, no redirects. */
object ResearchInternetTransport {
    private const val LIMIT = 65536
    fun exchange(endpoint: String, token: String, payload: ByteArray): ByteArray {
        require(payload.size in 1..LIMIT)
        require(token.length in 16..4096 && token.all { it.code in 33..126 })
        val url = URL(endpoint)
        require(url.protocol == "https" && url.host.isNotBlank() &&
            url.userInfo == null && url.ref == null && url.query == null)
        val c = url.openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 10000
            c.requestMethod = "POST"
            c.doOutput = true
            c.useCaches = false
            c.setRequestProperty("Authorization", "Bearer " + token)
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.setFixedLengthStreamingMode(payload.size)
            c.outputStream.use { it.write(payload) }
            check(c.responseCode == 200) { "Research relay request failed" }
            check(c.contentLengthLong <= LIMIT)
            return c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    check(out.size() + n <= LIMIT)
                    out.write(buffer,0,n)
                }
                out.toByteArray()
            }
        } finally { c.disconnect() }
    }
}
