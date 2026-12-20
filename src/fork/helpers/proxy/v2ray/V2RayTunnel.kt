package com.xgram.helpers.proxy.v2ray

import android.os.Build
import android.os.SystemClock
import org.telegram.messenger.FileLog
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.AEADBadTagException
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * The V2Ray-style tunnel: dials a server over TCP, TLS and WebSocket as its link asks, speaks
 * Shadowsocks AEAD, VMess AEAD, VLESS or Trojan for one destination, and serves Telegram as a
 * SOCKS5 proxy on localhost. Written from the public specifications of those protocols.
 */
internal object V2RayTunnel {
    private val CRLF = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte())
    private const val CONNECT_MS = 8000
    private const val SETUP_MS = 15_000
    private const val FAILOVER_SERVERS = 3
    private const val MAX_FRAME = 1 shl 20
    private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    private const val SS_CHUNK = 0x3FFF
    private const val VMESS_CHUNK = 8000

    // ---- destination -------------------------------------------------------------------------------

    /** Where Telegram asked to go, as SOCKS5 names it: type 1 is IPv4, 3 a host name, 4 IPv6. */
    class Target(val type: Int, val address: ByteArray, val port: Int) {
        companion object {
            const val IPV4 = 1
            const val DOMAIN = 3
            const val IPV6 = 4

            fun domain(host: String, port: Int) = Target(DOMAIN, host.toByteArray(StandardCharsets.US_ASCII), port)
        }

        /** SOCKS5's own form, which Shadowsocks and Trojan use: type, address, port. */
        fun socks(): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(type)
            if (type == DOMAIN) out.write(address.size)
            out.write(address)
            out.write(port shr 8)
            out.write(port)
            return out.toByteArray()
        }

        /** VMess's and VLESS's form: port, then type (1 IPv4, 2 host name, 3 IPv6) and address. */
        fun portFirst(): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(port shr 8)
            out.write(port)
            out.write(if (type == IPV4) 1 else if (type == DOMAIN) 2 else 3)
            if (type == DOMAIN) out.write(address.size)
            out.write(address)
            return out.toByteArray()
        }
    }

    /** A connection to a server, with TCP, TLS and WebSocket set up as its link asks. */
    class Wire(val input: InputStream, val output: OutputStream, private val ends: Closeable) : Closeable {
        fun timeout(ms: Int) {
            (ends as? Timeout)?.setTimeout(ms)
        }

        override fun close() {
            try {
                ends.close()
            } catch (_: IOException) {
                // Closing is all that's asked, and a connection that's gone is closed.
            }
        }

        interface Timeout {
            @Throws(IOException::class)
            fun setTimeout(ms: Int)
        }
    }

    /** One destination through a server: what Telegram sends goes to [output], what comes back from [input]. */
    class Tunnel(val input: InputStream, val output: OutputStream, val wire: Wire) : Closeable {
        override fun close() = wire.close()
    }

    fun readFully(input: InputStream, into: ByteArray, endAllowed: Boolean): Boolean {
        var at = 0
        while (at < into.size) {
            val n = input.read(into, at, into.size - at)
            if (n < 0) {
                if (at == 0 && endAllowed) return false
                throw EOFException("cut short")
            }
            at += n
        }
        return true
    }

    /** A stream read a chunk at a time from the wire; [next] gives the next one, or null at the end. */
    abstract class ChunkIn(protected val wire: InputStream) : InputStream() {
        private var chunk: ByteArray = ByteArray(0)
        private var at = 0
        private var ended = false

        @Throws(IOException::class)
        protected abstract fun next(): ByteArray?

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(into: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            while (at == chunk.size) {
                if (ended) return -1
                val more = try {
                    next()
                } catch (_: AEADBadTagException) {
                    throw IOException("a chunk didn't open")
                }
                if (more == null) {
                    ended = true
                    return -1
                }
                chunk = more
                at = 0
            }
            val n = minOf(length, chunk.size - at)
            System.arraycopy(chunk, at, into, offset, n)
            at += n
            return n
        }

        override fun available(): Int = chunk.size - at

        override fun close() {
            wire.close()
        }
    }

    /** Counts a Shadowsocks nonce up as a little-endian number. */
    fun increment(nonce: ByteArray) {
        for (i in nonce.indices) {
            val next = (nonce[i].toInt() + 1) and 0xff
            nonce[i] = next.toByte()
            if (next != 0) return
        }
    }

    // ---- dialing -----------------------------------------------------------------------------------

    private val IPV4 = Regex("[0-9]{1,3}(?:\\.[0-9]{1,3}){3}")

    fun dial(server: V2RayServer): Wire {
        val raw = Socket()
        var done = false
        try {
            raw.connect(InetSocketAddress(server.host, server.port), CONNECT_MS)
            raw.soTimeout = SETUP_MS
            raw.tcpNoDelay = true
            var open: Socket = raw
            if (server.tls) open = tls(raw, server)
            val held = open
            val ends = object : Closeable, Wire.Timeout {
                override fun setTimeout(ms: Int) {
                    held.soTimeout = ms
                }

                override fun close() {
                    try {
                        held.close()
                    } finally {
                        raw.close()
                    }
                }
            }
            val wire = if (server.ws) {
                webSocket(server, open.getInputStream(), open.getOutputStream(), ends)
            } else {
                Wire(open.getInputStream(), open.getOutputStream(), ends)
            }
            done = true
            return wire
        } finally {
            if (!done) raw.close()
        }
    }

    private fun tls(raw: Socket, server: V2RayServer): SSLSocket {
        val name = server.tlsName
        val tls: SSLSocket = try {
            val context = SSLContext.getInstance("TLS")
            context.init(null, if (server.allowInsecure) arrayOf<TrustManager>(TrustAll()) else null, null)
            context.socketFactory.createSocket(raw, name, server.port, true) as SSLSocket
        } catch (failure: Exception) {
            throw IOException("TLS isn't available", failure)
        }
        val parameters: SSLParameters = tls.sslParameters
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !IPV4.matches(name) && !name.contains(':')) {
            parameters.serverNames = listOf(SNIHostName(name))
        }
        if (!server.allowInsecure) parameters.endpointIdentificationAlgorithm = "HTTPS"
        val alpn = if (server.ws) listOf("http/1.1") else server.alpn.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (alpn.isNotEmpty()) {
            try {
                parameters.applicationProtocols = alpn.toTypedArray()
            } catch (_: Throwable) {
                // Older Androids have no ALPN here; the handshake goes on without it.
            }
        }
        tls.sslParameters = parameters
        tls.startHandshake()
        return tls
    }

    private class TrustAll : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}

        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    }

    /** The Host header: the link's, else the TLS name, else the server, with the port when it isn't the usual one. */
    private fun hostHeader(server: V2RayServer): String {
        if (server.wsHost.isNotEmpty()) return server.wsHost
        var name = if (server.tls && server.sni.isNotEmpty()) server.sni else server.host
        if (name.contains(':')) name = "[$name]"
        val usual = server.port == (if (server.tls) 443 else 80)
        return if (usual) name else "$name:${server.port}"
    }

    private fun webSocket(server: V2RayServer, rawIn: InputStream, rawOut: OutputStream, ends: Closeable): Wire {
        val key = Base64.getEncoder().encodeToString(V2RayCrypto.random(16))
        var path = server.wsPath.ifEmpty { "/" }
        if (!path.startsWith("/")) path = "/$path"
        val request = "GET $path HTTP/1.1\r\n" +
            "Host: ${hostHeader(server)}\r\n" +
            "User-Agent: Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36\r\n" +
            "Upgrade: websocket\r\n" +
            "Connection: Upgrade\r\n" +
            "Sec-WebSocket-Key: $key\r\n" +
            "Sec-WebSocket-Version: 13\r\n" +
            "\r\n"
        rawOut.write(request.toByteArray(StandardCharsets.US_ASCII))
        rawOut.flush()
        val input = BufferedInputStream(rawIn, 16 * 1024)
        val response = head(input)
        val lines = response.split("\r\n")
        if (lines.isEmpty() || !Regex("HTTP/1\\.[01] 101( .*)?").matches(lines[0])) {
            throw IOException("the server didn't take the WebSocket")
        }
        val expected = Base64.getEncoder().encodeToString(
            V2RayCrypto.digest("SHA-1", (key + WS_GUID).toByteArray(StandardCharsets.US_ASCII)),
        )
        val accepted = lines.drop(1).any { line ->
            val colon = line.indexOf(':')
            colon > 0 && line.substring(0, colon).trim().lowercase() == "sec-websocket-accept" &&
                line.substring(colon + 1).trim() == expected
        }
        if (!accepted) throw IOException("the WebSocket answer doesn't match")
        val out = WsOut(rawOut)
        return Wire(WsIn(out, input), out, ends)
    }

    /** The response head up to its blank line. */
    private fun head(input: InputStream): String {
        val bytes = ByteArrayOutputStream(256)
        var matched = 0
        while (matched < 4) {
            val b = input.read()
            if (b < 0) throw IOException("the WebSocket answer was cut short")
            bytes.write(b)
            if (bytes.size() > 8192) throw IOException("the WebSocket answer is too long")
            matched = when {
                matched % 2 == 0 && b == '\r'.code -> matched + 1
                matched % 2 == 1 && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return String(bytes.toByteArray(), StandardCharsets.ISO_8859_1)
    }

    /** Binary frames, masked as a client's must be. Synchronized, since a ping's pong comes from the reading side. */
    private class WsOut(private val wire: OutputStream) : OutputStream() {
        override fun write(b: Int) {
            write(ByteArray(1) { b.toByte() }, 0, 1)
        }

        @Synchronized
        override fun write(data: ByteArray, offset: Int, length: Int) {
            if (length == 0) return
            wire.write(frame(0x2, data, offset, length))
        }

        @Synchronized
        fun control(opcode: Int, payload: ByteArray) {
            wire.write(frame(opcode, payload, 0, payload.size))
            wire.flush()
        }

        @Synchronized
        override fun flush() {
            wire.flush()
        }

        override fun close() {
            wire.close()
        }

        private fun frame(opcode: Int, data: ByteArray, offset: Int, length: Int): ByteArray {
            val out = ByteArrayOutputStream(length + 14)
            out.write(0x80 or opcode)
            if (length < 126) {
                out.write(0x80 or length)
            } else if (length < 65536) {
                out.write(0x80 or 126)
                out.write(length shr 8)
                out.write(length)
            } else {
                out.write(0x80 or 127)
                for (shift in 56 downTo 0 step 8) out.write((length.toLong() shr shift).toInt())
            }
            val mask = V2RayCrypto.random(4)
            out.write(mask)
            for (i in 0 until length) out.write(data[offset + i].toInt() xor mask[i and 3].toInt())
            return out.toByteArray()
        }
    }

    /** The data of a server's frames. A close frame ends the stream, and a ping is answered. */
    private class WsIn(private val out: WsOut, wire: InputStream) : ChunkIn(wire) {
        override fun next(): ByteArray? {
            val head = ByteArray(2)
            if (!readFully(wire, head, true)) return null
            val opcode = head[0].toInt() and 0x0f
            val masked = head[1].toInt() and 0x80 != 0
            var length = (head[1].toInt() and 0x7f).toLong()
            if (length == 126L) {
                val more = ByteArray(2)
                readFully(wire, more, false)
                length = ((more[0].toInt() and 0xff) shl 8 or (more[1].toInt() and 0xff)).toLong()
            } else if (length == 127L) {
                val more = ByteArray(8)
                readFully(wire, more, false)
                length = 0
                for (b in more) length = length shl 8 or (b.toLong() and 0xff)
            }
            if (length < 0 || length > MAX_FRAME) throw IOException("a WebSocket frame is too large")
            val mask = ByteArray(4)
            if (masked) readFully(wire, mask, false)
            val payload = ByteArray(length.toInt())
            readFully(wire, payload, false)
            if (masked) for (i in payload.indices) payload[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
            return when (opcode) {
                0x0, 0x1, 0x2 -> payload
                0x8 -> null
                0x9 -> {
                    out.control(0xA, payload)
                    ByteArray(0)
                }

                0xA -> ByteArray(0)
                else -> throw IOException("not a WebSocket frame")
            }
        }
    }

    // ---- protocol tunnels --------------------------------------------------------------------------

    /** Asks [server], over [wire], for [target], sending [early] with the request. */
    fun open(server: V2RayServer, wire: Wire, target: Target, early: ByteArray): Tunnel = when (server.kind) {
        V2RayServer.SS -> shadowsocks(server, wire, target, early)
        V2RayServer.VMESS -> vmess(server, wire, target, early)
        V2RayServer.VLESS -> vless(server, wire, target, early)
        V2RayServer.TROJAN -> trojan(server, wire, target, early)
        else -> throw IOException("not a kind of server this carries")
    }

    // Shadowsocks AEAD: salt, then chunks of a sealed two-byte length and a sealed payload.

    private fun ssKeyLength(cipher: String) = if (cipher == "aes-128-gcm") 16 else 32

    private fun ssAead(cipher: String) = if (cipher.startsWith("aes-")) V2RayCrypto.Aead.AES_GCM else V2RayCrypto.Aead.CHACHA

    private class SsOut(private val wire: OutputStream, private val aead: V2RayCrypto.Aead) : OutputStream() {
        private val nonce = ByteArray(12)

        fun first(prefix: ByteArray, payload: ByteArray) {
            val bytes = ByteArrayOutputStream(prefix.size + payload.size + 64)
            bytes.write(prefix)
            var at = 0
            do {
                val n = minOf(SS_CHUNK, payload.size - at)
                seal(bytes, payload, at, n)
                at += n
            } while (at < payload.size)
            wire.write(bytes.toByteArray())
            wire.flush()
        }

        override fun write(b: Int) {
            write(ByteArray(1) { b.toByte() }, 0, 1)
        }

        override fun write(data: ByteArray, offset: Int, length: Int) {
            if (length == 0) return
            val bytes = ByteArrayOutputStream(length + 64)
            var at = offset
            while (at < offset + length) {
                val n = minOf(SS_CHUNK, offset + length - at)
                seal(bytes, data, at, n)
                at += n
            }
            wire.write(bytes.toByteArray())
        }

        private fun seal(into: ByteArrayOutputStream, data: ByteArray, offset: Int, length: Int) {
            val size = aead.seal(nonce, byteArrayOf((length shr 8).toByte(), length.toByte()))
            increment(nonce)
            val sealed = aead.seal(nonce, data, offset, length, null)
            increment(nonce)
            into.write(size)
            into.write(sealed)
        }

        override fun flush() {
            wire.flush()
        }

        override fun close() {
            wire.close()
        }
    }

    private class SsIn(wire: InputStream, cipher: String, private val masterKey: ByteArray) : ChunkIn(wire) {
        private val saltLength = ssKeyLength(cipher)
        private val aeadKind = ssAead(cipher)
        private var aead: V2RayCrypto.Aead? = null

        override fun next(): ByteArray? {
            if (aead == null) {
                val salt = ByteArray(saltLength)
                if (!readFully(wire, salt, true)) return null
                val subkey = V2RayCrypto.hkdfSha1(masterKey, salt, "ss-subkey".toByteArray(StandardCharsets.US_ASCII), saltLength)
                aead = V2RayCrypto.Aead(aeadKind, subkey)
            }
            val sealedSize = ByteArray(2 + V2RayCrypto.TAG)
            if (!readFully(wire, sealedSize, true)) return null
            val size = aead!!.open(readNonce, sealedSize)
            increment(readNonce)
            if (size.size < 2) throw IOException("a Shadowsocks chunk is too short")
            val length = (size[0].toInt() and 0xff) shl 8 or (size[1].toInt() and 0xff)
            if (length == 0) return null
            val sealed = ByteArray(length + V2RayCrypto.TAG)
            readFully(wire, sealed, false)
            val payload = aead!!.open(readNonce, sealed)
            increment(readNonce)
            return payload
        }

        private val readNonce = ByteArray(12)
    }

    private fun shadowsocks(server: V2RayServer, wire: Wire, target: Target, early: ByteArray): Tunnel {
        val length = ssKeyLength(server.cipher)
        val key = V2RayCrypto.passwordKey(server.secret.toByteArray(StandardCharsets.UTF_8), length)
        val salt = V2RayCrypto.random(length)
        val out = SsOut(wire.output, V2RayCrypto.Aead(ssAead(server.cipher), V2RayCrypto.hkdfSha1(key, salt, "ss-subkey".toByteArray(StandardCharsets.US_ASCII), length)))
        // The address goes in the first chunk with what Telegram sent, after the salt, in one write.
        out.first(salt, V2RayCrypto.concat(target.socks(), early))
        return Tunnel(SsIn(wire.input, server.cipher, key), out, wire)
    }

    // VMess AEAD with alterId 0: a sealed request header, then masked chunks.

    private const val VMESS_AES = 3
    private const val VMESS_CHACHA = 4
    private const val VMESS_NONE = 5
    private const val VMESS_CHUNKED = 0x01 or 0x04

    private class VmessOut(
        private val wire: OutputStream,
        private val security: Int,
        private val raw: Boolean,
        key: ByteArray,
        private val iv: ByteArray,
    ) : OutputStream() {
        private val aead = if (security == VMESS_NONE) null else vmessAead(security, key)
        private val masks = V2RayCrypto.Shake128(iv)
        private var count = 0

        fun first(header: ByteArray, early: ByteArray) {
            val bytes = ByteArrayOutputStream(header.size + early.size + 64)
            bytes.write(header)
            chunks(bytes, early)
            wire.write(bytes.toByteArray())
            wire.flush()
        }

        override fun write(b: Int) {
            write(ByteArray(1) { b.toByte() }, 0, 1)
        }

        override fun write(data: ByteArray, offset: Int, length: Int) {
            if (length == 0) return
            val bytes = ByteArrayOutputStream(length + 64)
            chunks(bytes, data, offset, length)
            wire.write(bytes.toByteArray())
        }

        private fun chunks(into: ByteArrayOutputStream, data: ByteArray, offset: Int = 0, length: Int = data.size) {
            if (raw) {
                into.write(data, offset, length)
                return
            }
            var at = offset
            while (at < offset + length) {
                val n = minOf(VMESS_CHUNK, offset + length - at)
                val payload = if (aead == null) {
                    data.copyOfRange(at, at + n)
                } else {
                    aead.seal(V2RayCrypto.vmessNonce(iv, count++), data, at, n, null)
                }
                val size = masks.nextShort() xor payload.size
                into.write(size shr 8)
                into.write(size)
                into.write(payload)
                at += n
            }
        }

        override fun flush() {
            wire.flush()
        }

        override fun close() {
            wire.close()
        }
    }

    /** VMess's response: its sealed header first, checked against the request, then the body's chunks. */
    private class VmessIn(wire: InputStream, private val security: Int, private val raw: Boolean, key: ByteArray, iv: ByteArray, private val check: Int) : ChunkIn(wire) {
        private val responseKey = V2RayCrypto.digest("SHA-256", key).copyOf(16)
        private val responseIv = V2RayCrypto.digest("SHA-256", iv).copyOf(16)
        private var aead: V2RayCrypto.Aead? = null
        private var masks: V2RayCrypto.Shake128? = null
        private var count = 0

        override fun next(): ByteArray? {
            if (masks == null) {
                if (!header()) return null
                masks = V2RayCrypto.Shake128(responseIv)
                if (security != VMESS_NONE) aead = vmessAead(security, responseKey)
            }
            if (raw) {
                val some = ByteArray(8192)
                val n = wire.read(some)
                return if (n < 0) null else some.copyOf(n)
            }
            val sizeBytes = ByteArray(2)
            if (!readFully(wire, sizeBytes, true)) return null
            val size = (masks!!.nextShort() xor ((sizeBytes[0].toInt() and 0xff) shl 8 or (sizeBytes[1].toInt() and 0xff))) and 0xffff
            val chunk = ByteArray(size)
            readFully(wire, chunk, false)
            val payload = if (aead == null) chunk else aead!!.open(V2RayCrypto.vmessNonce(responseIv, count++), chunk)
            // An empty chunk is the server's end of the stream.
            return if (payload.isEmpty()) null else payload
        }

        private fun header(): Boolean {
            val sealedLength = ByteArray(2 + V2RayCrypto.TAG)
            if (!readFully(wire, sealedLength, true)) return false
            val length = V2RayCrypto.Aead(V2RayCrypto.Aead.AES_GCM, V2RayCrypto.vmessKdf16(responseKey, "AEAD Resp Header Len Key"))
                .open(V2RayCrypto.cut(V2RayCrypto.vmessKdf(responseIv, "AEAD Resp Header Len IV"), 12), sealedLength)
            val sealed = ByteArray(((length[0].toInt() and 0xff) shl 8 or (length[1].toInt() and 0xff)) + V2RayCrypto.TAG)
            readFully(wire, sealed, false)
            val header = V2RayCrypto.Aead(V2RayCrypto.Aead.AES_GCM, V2RayCrypto.vmessKdf16(responseKey, "AEAD Resp Header Key"))
                .open(V2RayCrypto.cut(V2RayCrypto.vmessKdf(responseIv, "AEAD Resp Header IV"), 12), sealed)
            if (header.size < 4 || (header[0].toInt() and 0xff) != check) {
                throw IOException("the response isn't for this request")
            }
            return true
        }
    }

    private fun vmessAead(security: Int, key: ByteArray) = if (security == VMESS_CHACHA) {
        V2RayCrypto.Aead(V2RayCrypto.Aead.CHACHA, V2RayCrypto.vmessChachaKey(key))
    } else {
        V2RayCrypto.Aead(V2RayCrypto.Aead.AES_GCM, key)
    }

    /** VMess's AEAD request header: AuthID, sealed length, connection nonce, sealed header (v2fly aead/encrypt.go). */
    private fun sealVmessHeader(cmdKey: ByteArray, header: ByteArray, seconds: Long): ByteArray {
        val authId = authId(cmdKey, seconds, V2RayCrypto.random(4))
        val nonce = V2RayCrypto.random(8)
        val sealedLength = V2RayCrypto.Aead(V2RayCrypto.Aead.AES_GCM, V2RayCrypto.vmessKdf16(cmdKey, "VMess Header AEAD Key_Length", authId, nonce))
            .seal(V2RayCrypto.cut(V2RayCrypto.vmessKdf(cmdKey, "VMess Header AEAD Nonce_Length", authId, nonce), 12),
                byteArrayOf((header.size shr 8).toByte(), header.size.toByte()), authId)
        val sealedHeader = V2RayCrypto.Aead(V2RayCrypto.Aead.AES_GCM, V2RayCrypto.vmessKdf16(cmdKey, "VMess Header AEAD Key", authId, nonce))
            .seal(V2RayCrypto.cut(V2RayCrypto.vmessKdf(cmdKey, "VMess Header AEAD Nonce", authId, nonce), 12), header, authId)
        return V2RayCrypto.concat(authId, sealedLength, nonce, sealedHeader)
    }

    /** The 16-byte AuthID: time, 4 random bytes and their CRC32, under AES keyed from cmdKey. */
    private fun authId(cmdKey: ByteArray, seconds: Long, random: ByteArray): ByteArray {
        val block = ByteArray(16)
        for (i in 0 until 8) block[i] = (seconds ushr (56 - 8 * i)).toByte()
        System.arraycopy(random, 0, block, 8, 4)
        val crc = V2RayCrypto.crc32(block, 0, 12)
        block[12] = (crc ushr 24).toByte()
        block[13] = (crc ushr 16).toByte()
        block[14] = (crc ushr 8).toByte()
        block[15] = crc.toByte()
        return V2RayCrypto.aesBlock(V2RayCrypto.vmessKdf16(cmdKey, "AES Auth ID Encryption"), block)
    }

    private fun vmess(server: V2RayServer, wire: Wire, target: Target, early: ByteArray): Tunnel {
        val id = V2RayCrypto.uuid(server.secret) ?: throw IOException("not an id")
        val cmdKey = V2RayCrypto.vmessCmdKey(id)
        val bodyKey = V2RayCrypto.random(16)
        val bodyIv = V2RayCrypto.random(16)
        val check = V2RayCrypto.random(1)[0].toInt() and 0xff
        val zero = server.cipher == "zero"
        val security = if (zero || server.cipher == "none") VMESS_NONE
        else if (server.cipher == "chacha20-poly1305") VMESS_CHACHA
        else VMESS_AES
        val options = if (zero) 0 else VMESS_CHUNKED

        val header = ByteArrayOutputStream(96)
        header.write(1)
        header.write(bodyIv)
        header.write(bodyKey)
        header.write(check)
        header.write(options)
        val padding = V2RayCrypto.random(1)[0].toInt() and 0x0f
        header.write(padding shl 4 or security)
        header.write(0)
        header.write(1)
        val address = target.portFirst()
        header.write(address)
        header.write(V2RayCrypto.random(padding))
        val plain = header.toByteArray()
        val hash = V2RayCrypto.fnv1a(plain, 0, plain.size)
        header.write(hash ushr 24)
        header.write(hash ushr 16)
        header.write(hash ushr 8)
        header.write(hash)

        val sealed = sealVmessHeader(cmdKey, header.toByteArray(), System.currentTimeMillis() / 1000L)
        val out = VmessOut(wire.output, security, zero, bodyKey, bodyIv)
        out.first(sealed, early)
        return Tunnel(VmessIn(wire.input, security, zero, bodyKey, bodyIv, check), out, wire)
    }

    // VLESS and Trojan write plain requests over the wire, which TLS protects.

    private fun vless(server: V2RayServer, wire: Wire, target: Target, early: ByteArray): Tunnel {
        val id = V2RayCrypto.uuid(server.secret) ?: throw IOException("not an id")
        val request = ByteArrayOutputStream(64 + early.size)
        request.write(0)
        request.write(id)
        request.write(0)
        request.write(1)
        request.write(target.portFirst())
        request.write(early)
        wire.output.write(request.toByteArray())
        wire.output.flush()
        return Tunnel(VlessIn(wire.input), wire.output, wire)
    }

    /** VLESS answers with its version and addons before the data, which are read past. */
    private class VlessIn(wire: InputStream) : ChunkIn(wire) {
        private var started = false

        override fun next(): ByteArray? {
            if (!started) {
                val head = ByteArray(2)
                if (!readFully(wire, head, true)) return null
                if (head[0].toInt() != 0) throw IOException("not a VLESS answer")
                readFully(wire, ByteArray(head[1].toInt() and 0xff), false)
                started = true
            }
            val some = ByteArray(8192)
            val n = wire.read(some)
            return if (n < 0) null else some.copyOf(n)
        }
    }

    private fun trojan(server: V2RayServer, wire: Wire, target: Target, early: ByteArray): Tunnel {
        val password = V2RayCrypto.hex(
            V2RayCrypto.digest("SHA-224", server.secret.toByteArray(StandardCharsets.UTF_8)),
        ).toByteArray(StandardCharsets.US_ASCII)
        val address = target.socks()
        val request = ByteArrayOutputStream(80 + address.size + early.size)
        request.write(password)
        request.write(CRLF)
        request.write(1)
        request.write(address)
        request.write(CRLF)
        request.write(early)
        wire.output.write(request.toByteArray())
        wire.output.flush()
        return Tunnel(wire.input, wire.output, wire)
    }

    /** How long a connect to [server] takes, for the test in the settings screen; throws when it doesn't come up. */
    fun probe(server: V2RayServer): Long {
        val started = SystemClock.elapsedRealtime()
        val wire = dial(server)
        wire.close()
        return SystemClock.elapsedRealtime() - started
    }

    // ---- SOCKS5 serving ----------------------------------------------------------------------------

    /**
     * A SOCKS5 proxy on localhost that carries each connection through the server [provider]
     * names. Telegram's connection manager is pointed at it; nothing outside sees it.
     */
    class SocksServer(private val provider: () -> List<V2RayServer>, private val onResult: ((V2RayServer, Throwable?) -> Unit)? = null) {
        @Volatile private var server: ServerSocket? = null
        @Volatile var isRunning = false
            private set
        private val threadId = AtomicInteger()
        private val pool = Executors.newCachedThreadPool(ThreadFactory { runnable ->
            Thread(runnable, "xg-v2ray-${threadId.incrementAndGet()}").apply { isDaemon = true }
        })
        private val open = ConcurrentHashMap.newKeySet<Closeable>()

        val port: Int get() = if (isRunning) server?.localPort ?: 0 else 0

        fun start(preferredPort: Int): Int {
            server?.let { return it.localPort }
            val socket = ServerSocket()
            socket.reuseAddress = true
            try {
                socket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), preferredPort))
            } catch (_: Throwable) {
                socket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
            }
            server = socket
            isRunning = true
            pool.execute { acceptLoop(socket) }
            return socket.localPort
        }

        fun stop() {
            isRunning = false
            closeQuietly(server)
            server = null
            for (c in open) closeQuietly(c)
            open.clear()
            pool.shutdownNow()
        }

        private fun acceptLoop(socket: ServerSocket) {
            while (isRunning && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: Throwable) {
                    break
                }
                track(client)
                pool.execute { serve(client) }
            }
        }

        private fun track(closeable: Closeable) {
            open.add(closeable)
        }

        private fun untrack(closeable: Closeable) {
            open.remove(closeable)
        }

        private fun serve(client: Socket) {
            var tunnel: Tunnel? = null
            try {
                client.tcpNoDelay = true
                val input = client.getInputStream()
                val output = client.getOutputStream()
                handshake(input, output)
                val target = readTarget(input)
                val candidates = provider().take(FAILOVER_SERVERS)
                if (candidates.isEmpty()) throw IOException("no V2Ray server is active")
                // Early bytes are read once; every failover attempt reuses the same payload.
                val early = ByteArray(maxOf(0, input.available())).also { if (it.isNotEmpty()) readFully(input, it, false) }
                var failure: Throwable? = null
                for (server in candidates) {
                    val wire = try {
                        dial(server)
                    } catch (t: Throwable) {
                        failure = t
                        onResult?.invoke(server, t)
                        continue
                    }
                    // Report at most one result per attempt: a client that hangs up right after
                    // the open must not turn the success back into a strike on a healthy server.
                    var reported = false
                    try {
                        wire.timeout(SETUP_MS)
                        val opened = open(server, wire, target, early)
                        tunnel = opened
                        // Reads wait as long as it takes once the tunnel carries data.
                        wire.timeout(0)
                        onResult?.invoke(server, null)
                        reported = true
                        output.write(SUCCESS)
                        output.flush()
                        relay(client, input, output, opened, wire)
                        return
                    } catch (t: Throwable) {
                        failure = t
                        if (!reported) onResult?.invoke(server, t)
                        closeQuietly(wire)
                    }
                }
                throw failure ?: IOException("no V2Ray server worked")
            } catch (_: Throwable) {
                try {
                    client.getOutputStream().write(FAILURE)
                    client.getOutputStream().flush()
                } catch (_: Throwable) {
                }
                closeQuietly(client)
                closeQuietly(tunnel)
            } finally {
                untrack(client)
            }
        }

        private fun handshake(input: InputStream, output: OutputStream) {
            val head = ByteArray(2)
            if (!readFully(input, head, false)) throw EOFException("no SOCKS5 greeting")
            if (head[0].toInt() != 5) throw IOException("not SOCKS5")
            val methods = ByteArray(head[1].toInt() and 0xff)
            if (methods.isNotEmpty()) readFully(input, methods, false)
            // This proxy asks no name and no password.
            output.write(byteArrayOf(5, 0))
            output.flush()
        }

        private fun readTarget(input: InputStream): Target {
            val request = ByteArray(4)
            readFully(input, request, false)
            if (request[0].toInt() != 5 || request[1].toInt() != 1) throw IOException("only SOCKS5 CONNECT is served")
            val type = request[3].toInt()
            val address: ByteArray = when (type) {
                Target.IPV4 -> ByteArray(4).also { readFully(input, it, false) }
                Target.IPV6 -> ByteArray(16).also { readFully(input, it, false) }
                Target.DOMAIN -> {
                    val length = ByteArray(1)
                    readFully(input, length, false)
                    ByteArray(length[0].toInt() and 0xff).also { readFully(input, it, false) }
                }

                else -> throw IOException("not a destination SOCKS5 names")
            }
            val portBytes = ByteArray(2)
            readFully(input, portBytes, false)
            val port = (portBytes[0].toInt() and 0xff) shl 8 or (portBytes[1].toInt() and 0xff)
            return Target(type, address, port)
        }

        private fun relay(client: Socket, clientIn: InputStream, clientOut: OutputStream, tunnel: Tunnel, wire: Wire) {
            track(wire)
            val both = Runnable {
                closeQuietly(client)
                closeQuietly(wire)
            }
            val up = pool.submit {
                try {
                    copy(clientIn, tunnel.output)
                } catch (_: Throwable) {
                } finally {
                    both.run()
                }
            }
            try {
                copy(tunnel.input, clientOut)
            } catch (_: Throwable) {
            } finally {
                both.run()
                up.cancel(true)
            }
        }

        private fun copy(input: InputStream, output: OutputStream) {
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) return
                output.write(buffer, 0, n)
                output.flush()
            }
        }

        companion object {
            private val SUCCESS = byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0)
            private val FAILURE = byteArrayOf(5, 1, 0, 1, 0, 0, 0, 0, 0, 0)
        }
    }

    fun closeQuietly(closeable: Closeable?) {
        if (closeable == null) return
        try {
            closeable.close()
        } catch (_: Throwable) {
        }
    }

    fun log(failure: Throwable) {
        FileLog.e(failure)
    }
}
