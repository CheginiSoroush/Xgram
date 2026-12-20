package com.xgram.helpers

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

internal object Http {

    data class Response(val code: Int, val body: String)

    // xgram: readText() used to materialize the whole body before any caller-side size check, so a
    // misbehaving or hostile feed/endpoint (feeds are third-party URLs the user can add) could OOM
    // the process. Every caller truncates downstream anyway; the cap just keeps the heap alive.
    private const val MAX_BODY_BYTES = 8 * 1024 * 1024

    fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        connectTimeout: Int,
        readTimeout: Int,
        maxBytes: Int = MAX_BODY_BYTES,
    ): Response {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = connectTimeout
            conn.readTimeout = readTimeout
            if (body != null) conn.doOutput = true
            for ((name, value) in headers) conn.setRequestProperty(name, value)
            if (body != null) conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.let { it.readBounded(maxBytes) } ?: ""
            return Response(code, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun InputStream.readBounded(maxBytes: Int): String {
        val out = ByteArrayOutputStream(minOf(8192, maxBytes))
        val buf = ByteArray(8192)
        use { input ->
            while (out.size() < maxBytes) {
                val n = input.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
                if (n < 0) break
                out.write(buf, 0, n)
            }
        }
        return out.toString()
    }
}
