package com.xgram.helpers.proxy.v2ray

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.AEADBadTagException
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptography the V2Ray-style tunnel needs that Android does not ship, written from the public
 * specifications: ChaCha20 and Poly1305 (RFC 8439), HKDF (RFC 5869), OpenSSL's EVP_BytesToKey,
 * Keccak-f[1600] (FIPS 202) for VMess's length masks, and VMess's nested key derivation as v2fly
 * defines it in proxy/vmess/aead/kdf.go. AES-GCM comes from javax.crypto.
 */
internal object V2RayCrypto {
    const val TAG = 16
    private const val HMAC_BLOCK = 64
    private val VMESS_KDF_ROOT = "VMess AEAD KDF".toByteArray(StandardCharsets.US_ASCII)

    // ---- digests -----------------------------------------------------------------------------------

    fun digest(algorithm: String, vararg data: ByteArray): ByteArray {
        val md = MessageDigest.getInstance(algorithm)
        for (part in data) md.update(part)
        return md.digest()
    }

    fun hmac(algorithm: String, key: ByteArray, vararg data: ByteArray): ByteArray {
        val mac = Mac.getInstance(algorithm)
        mac.init(SecretKeySpec(key, algorithm))
        for (part in data) mac.update(part)
        return mac.doFinal()
    }

    /** HKDF with SHA-1 (RFC 5869), which Shadowsocks AEAD makes each connection's subkey with. */
    fun hkdfSha1(secret: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmac("HmacSHA1", if (salt.isEmpty()) ByteArray(20) else salt, secret)
        val out = ByteArrayOutputStream()
        var block = ByteArray(0)
        var round = 1
        while (out.size() < length) {
            block = hmac("HmacSHA1", prk, block, info, byteArrayOf(round.toByte()))
            out.write(block)
            round++
        }
        return out.toByteArray().copyOf(length)
    }

    /** OpenSSL's EVP_BytesToKey with MD5, one round and no salt: how Shadowsocks makes a key of a password. */
    fun passwordKey(password: ByteArray, length: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var previous = ByteArray(0)
        while (out.size() < length) {
            previous = digest("MD5", previous, password)
            out.write(previous)
        }
        return out.toByteArray().copyOf(length)
    }

    fun crc32(data: ByteArray, offset: Int, length: Int): Int {
        val crc = CRC32()
        crc.update(data, offset, length)
        return crc.value.toInt()
    }

    fun fnv1a(data: ByteArray, offset: Int, length: Int): Int {
        var hash = 0x811c9dc5.toInt()
        for (i in offset until offset + length) {
            hash = (hash xor (data[i].toInt() and 0xff)) * 0x01000193
        }
        return hash
    }

    private val RANDOM = SecureRandom()

    fun random(length: Int): ByteArray = ByteArray(length).also { RANDOM.nextBytes(it) }

    fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        for (part in parts) out.write(part)
        return out.toByteArray()
    }

    fun cut(data: ByteArray, length: Int) = data.copyOf(length)

    fun hex(data: ByteArray): String = data.joinToString("") { "%02x".format(it) }

    // ---- VMess -------------------------------------------------------------------------------------

    /**
     * VMess's key derivation: an HMAC keyed by the root salt, then one HMAC per path element whose
     * hash function is the HMAC before it, over [key]. v2fly's KDF in proxy/vmess/aead/kdf.go,
     * expressed as the same nested construction with ipad/opad blocks.
     */
    fun vmessKdf(key: ByteArray, vararg path: Any): ByteArray {
        fun toBytes(value: Any): ByteArray = when (value) {
            is String -> value.toByteArray(StandardCharsets.US_ASCII)
            is ByteArray -> value
            else -> throw IllegalArgumentException("not a kdf path")
        }
        val parts = path.map(::toBytes).toTypedArray()
        fun nested(level: Int, data: ByteArray): ByteArray {
            if (level == 0) return hmac("HmacSHA256", VMESS_KDF_ROOT, data)
            var inner = parts[level - 1]
            if (inner.size > HMAC_BLOCK) inner = nested(level - 1, inner)
            val ipad = ByteArray(HMAC_BLOCK) { i -> ((if (i < inner.size) inner[i].toInt() else 0) xor 0x36).toByte() }
            val opad = ByteArray(HMAC_BLOCK) { i -> ((if (i < inner.size) inner[i].toInt() else 0) xor 0x5c).toByte() }
            return nested(level - 1, opad + nested(level - 1, ipad + data))
        }
        return nested(parts.size, key)
    }

    fun vmessKdf16(key: ByteArray, vararg path: Any) = cut(vmessKdf(key, *path), 16)

    /** The key VMess makes of a user's id: MD5 of the id and a fixed UUID. */
    fun vmessCmdKey(id: ByteArray) = digest("MD5", id, "c48619fe-8f02-49e0-b9e9-edf763e17e21".toByteArray(StandardCharsets.US_ASCII))

    /** ChaCha20-Poly1305 in VMess takes a 32-byte key made of the 16-byte one: MD5 of it, then MD5 of that. */
    fun vmessChachaKey(key: ByteArray): ByteArray {
        val first = digest("MD5", key)
        return concat(first, digest("MD5", first))
    }

    /** VMess's body nonce for chunk [count]: the count big-endian over the first two bytes of the IV. */
    fun vmessNonce(iv: ByteArray, count: Int): ByteArray {
        val nonce = iv.copyOf(12)
        nonce[0] = (count shr 8).toByte()
        nonce[1] = count.toByte()
        return nonce
    }

    /** The 16 bytes of a VMess or VLESS id: a UUID as written, or for any other text the UUID v5 Xray makes of it. */
    fun uuid(text: String): ByteArray? {
        val clean = text.trim().replace("-", "").lowercase()
        if (clean.length == 32 && clean.all { it.isDigit() || it in 'a'..'f' }) {
            val bytes = ByteArray(16)
            for (i in 0 until 16) bytes[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            return bytes
        }
        if (text.isEmpty() || text.length > 30) return null
        val raw = digest("SHA-1", ByteArray(16), text.toByteArray(StandardCharsets.UTF_8)).copyOf(16)
        raw[6] = ((raw[6].toInt() and 0x0f) or 0x50).toByte()
        raw[8] = ((raw[8].toInt() and 0x3f) or 0x80).toByte()
        return raw
    }

    // ---- AEAD --------------------------------------------------------------------------------------

    /** AES-GCM or ChaCha20-Poly1305 with a 12-byte nonce and a 16-byte tag, one key for its life. */
    class Aead(kind: String, key: ByteArray) {
        companion object {
            const val AES_GCM = "aes-gcm"
            const val CHACHA = "chacha20-poly1305"
        }

        private val aes: SecretKeySpec?
        private val chacha: ByteArray?

        init {
            if (kind == AES_GCM) {
                aes = SecretKeySpec(key, "AES")
                chacha = null
            } else {
                aes = null
                chacha = key.copyOf()
            }
        }

        fun seal(nonce: ByteArray, plain: ByteArray, offset: Int, length: Int, associated: ByteArray?): ByteArray {
            if (aes != null) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, aes, GCMParameterSpec(TAG * 8, nonce))
                if (associated != null) cipher.updateAAD(associated)
                return cipher.doFinal(plain, offset, length)
            }
            return ChaCha20Poly1305.seal(chacha!!, nonce, plain, offset, length, associated)
        }

        fun open(nonce: ByteArray, sealed: ByteArray, offset: Int, length: Int, associated: ByteArray?): ByteArray {
            if (aes != null) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, aes, GCMParameterSpec(TAG * 8, nonce))
                if (associated != null) cipher.updateAAD(associated)
                return cipher.doFinal(sealed, offset, length)
            }
            return ChaCha20Poly1305.open(chacha!!, nonce, sealed, offset, length, associated)
        }

        fun seal(nonce: ByteArray, plain: ByteArray, associated: ByteArray? = null) = seal(nonce, plain, 0, plain.size, associated)

        fun open(nonce: ByteArray, sealed: ByteArray, associated: ByteArray? = null) = open(nonce, sealed, 0, sealed.size, associated)
    }

    /** One AES block, as VMess seals its 16-byte AuthID. */
    fun aesBlock(key: ByteArray, block: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(block)
    }

    // ---- ChaCha20 (RFC 8439) -----------------------------------------------------------------------

    private object ChaCha20 {
        private fun le32(data: ByteArray, at: Int): Int =
            (data[at].toInt() and 0xff) or
                ((data[at + 1].toInt() and 0xff) shl 8) or
                ((data[at + 2].toInt() and 0xff) shl 16) or
                ((data[at + 3].toInt() and 0xff) shl 24)

        private fun qr(state: IntArray, a: Int, b: Int, c: Int, d: Int) {
            state[a] += state[b]; state[d] = state[d].rotateLeft(16) xor state[a]
            state[c] += state[d]; state[b] = state[b].rotateLeft(12) xor state[c]
            state[a] += state[b]; state[d] = state[d].rotateLeft(8) xor state[a]
            state[c] += state[d]; state[b] = state[b].rotateLeft(7) xor state[c]
        }

        /** The 64-byte keystream block for [key], [counter] and [nonce]. */
        fun block(key: ByteArray, counter: Int, nonce: ByteArray, out: ByteArray, outOffset: Int) {
            val start = intArrayOf(
                0x61707865, 0x3320646e, 0x79622d32, 0x6b206574,
                le32(key, 0), le32(key, 4), le32(key, 8), le32(key, 12),
                le32(key, 16), le32(key, 20), le32(key, 24), le32(key, 28),
                counter,
                le32(nonce, 0), le32(nonce, 4), le32(nonce, 8),
            )
            val state = start.copyOf()
            for (round in 0 until 10) {
                qr(state, 0, 4, 8, 12); qr(state, 1, 5, 9, 13); qr(state, 2, 6, 10, 14); qr(state, 3, 7, 11, 15)
                qr(state, 0, 5, 10, 15); qr(state, 1, 6, 11, 12); qr(state, 2, 7, 8, 13); qr(state, 3, 4, 9, 14)
            }
            for (i in 0 until 16) {
                val word = state[i] + start[i]
                out[outOffset + i * 4] = word.toByte()
                out[outOffset + i * 4 + 1] = (word ushr 8).toByte()
                out[outOffset + i * 4 + 2] = (word ushr 16).toByte()
                out[outOffset + i * 4 + 3] = (word ushr 24).toByte()
            }
        }

        fun xor(
            key: ByteArray,
            counter: Int,
            nonce: ByteArray,
            data: ByteArray,
            offset: Int,
            length: Int,
            out: ByteArray,
            outOffset: Int,
        ) {
            val stream = ByteArray(64)
            var at = offset
            var written = outOffset
            var blockCounter = counter
            var left = length
            while (left > 0) {
                block(key, blockCounter++, nonce, stream, 0)
                val take = minOf(64, left)
                for (i in 0 until take) out[written + i] = (data[at + i].toInt() xor stream[i].toInt()).toByte()
                at += take
                written += take
                left -= take
            }
        }
    }

    // ---- Poly1305 ----------------------------------------------------------------------------------

    private object Poly1305 {
        private const val MASK = 0x3ffffffL

        private fun le(data: ByteArray, at: Int): Long {
            var value = 0L
            for (i in 3 downTo 0) value = (value shl 8) or (data[at + i].toLong() and 0xff)
            return value
        }

        fun mac(key: ByteArray, data: ByteArray, offset: Int, length: Int): ByteArray {
            val r0 = le(key, 0) and 0x3ffffff
            val r1 = ((le(key, 0) shr 26) or (le(key, 4) shl 6)) and 0x3ffff03
            val r2 = ((le(key, 4) shr 20) or (le(key, 8) shl 12)) and 0x3ffc0ff
            val r3 = ((le(key, 8) shr 14) or (le(key, 12) shl 18)) and 0x3f03fff
            val r4 = (le(key, 12) shr 8) and 0x00fffff
            val s1 = r1 * 5
            val s2 = r2 * 5
            val s3 = r3 * 5
            val s4 = r4 * 5

            var h0 = 0L
            var h1 = 0L
            var h2 = 0L
            var h3 = 0L
            var h4 = 0L

            var at = offset
            var left = length
            while (left > 0) {
                val take = minOf(16, left)
                val chunk = ByteArray(16)
                System.arraycopy(data, at, chunk, 0, take)
                if (take < 16) chunk[take] = 1
                val hibit = if (take == 16) (1L shl 24) else 0L

                h0 += le(chunk, 0) and 0x3ffffff
                h1 += (le(chunk, 3) shr 2) and 0x3ffffff
                h2 += (le(chunk, 6) shr 4) and 0x3ffffff
                h3 += (le(chunk, 9) shr 6) and 0x3ffffff
                h4 += (le(chunk, 12) shr 8) or hibit

                val d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1
                val d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2
                val d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3
                val d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4
                val d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0

                var carry = d0 shr 26
                h0 = d0 and MASK
                val e1 = d1 + carry
                carry = e1 shr 26
                h1 = e1 and MASK
                val e2 = d2 + carry
                carry = e2 shr 26
                h2 = e2 and MASK
                val e3 = d3 + carry
                carry = e3 shr 26
                h3 = e3 and MASK
                val e4 = d4 + carry
                carry = e4 shr 26
                h4 = e4 and MASK
                h0 += carry * 5
                carry = h0 shr 26
                h0 = h0 and MASK
                h1 += carry

                at += take
                left -= take
            }

            var carry = h1 shr 26
            h1 = h1 and MASK
            h2 += carry
            carry = h2 shr 26
            h2 = h2 and MASK
            h3 += carry
            carry = h3 shr 26
            h3 = h3 and MASK
            h4 += carry
            carry = h4 shr 26
            h4 = h4 and MASK
            h0 += carry * 5
            carry = h0 shr 26
            h0 = h0 and MASK
            h1 += carry

            var g0 = h0 + 5
            carry = g0 shr 26
            g0 = g0 and MASK
            var g1 = h1 + carry
            carry = g1 shr 26
            g1 = g1 and MASK
            var g2 = h2 + carry
            carry = g2 shr 26
            g2 = g2 and MASK
            var g3 = h3 + carry
            carry = g3 shr 26
            g3 = g3 and MASK
            // donna subtracts p and keeps whichever fits in 130 bits; the wrap goes through 32 bits first
            val g4u = (h4 + carry - (1L shl 26)) and 0xffffffffL

            val select = ((g4u shr 31) - 1) and MASK
            val keep = select.inv() and MASK
            h0 = (h0 and keep) or (g0 and select)
            h1 = (h1 and keep) or (g1 and select)
            h2 = (h2 and keep) or (g2 and select)
            h3 = (h3 and keep) or (g3 and select)
            h4 = (h4 and keep) or (g4u and select)

            // the s limbs of the key, as 26-bit values aligned with h's
            val k0 = le(key, 16) and MASK
            val k1 = ((le(key, 16) shr 26) or (le(key, 20) shl 6)) and MASK
            val k2 = ((le(key, 20) shr 20) or (le(key, 24) shl 12)) and MASK
            val k3 = ((le(key, 24) shr 14) or (le(key, 28) shl 18)) and MASK
            val k4 = (le(key, 28) shr 8) and MASK

            h0 += k0
            var outCarry = h0 shr 26
            h0 = h0 and MASK
            h1 += k1 + outCarry
            outCarry = h1 shr 26
            h1 = h1 and MASK
            h2 += k2 + outCarry
            outCarry = h2 shr 26
            h2 = h2 and MASK
            h3 += k3 + outCarry
            outCarry = h3 shr 26
            h3 = h3 and MASK
            h4 += k4 + outCarry

            val out = ByteArray(16)
            pack(out, 0, h0 or (h1 shl 26))
            pack(out, 4, (h1 shr 6) or (h2 shl 20))
            pack(out, 8, (h2 shr 12) or (h3 shl 14))
            pack(out, 12, (h3 shr 18) or (h4 shl 8))
            return out
        }

        private fun pack(out: ByteArray, at: Int, word: Long) {
            out[at] = word.toByte()
            out[at + 1] = (word shr 8).toByte()
            out[at + 2] = (word shr 16).toByte()
            out[at + 3] = (word shr 24).toByte()
        }
    }

    private object ChaCha20Poly1305 {
        private fun pad(out: ByteArrayOutputStream, length: Int) {
            val missing = (16 - (length % 16)) % 16
            if (missing > 0) out.write(ByteArray(missing))
        }

        private fun tag(
            key: ByteArray,
            nonce: ByteArray,
            associated: ByteArray?,
            data: ByteArray,
            offset: Int,
            length: Int,
        ): ByteArray {
            val polyKey = ByteArray(64)
            ChaCha20.block(key, 0, nonce, polyKey, 0)
            val aadLength = associated?.size ?: 0
            val macInput = ByteArrayOutputStream(aadLength + length + 64)
            if (aadLength > 0) {
                macInput.write(associated)
                pad(macInput, aadLength)
            }
            macInput.write(data, offset, length)
            pad(macInput, length)
            for (shift in 0 until 64 step 8) macInput.write(((aadLength.toLong() shr shift) and 0xff).toInt())
            for (shift in 0 until 64 step 8) macInput.write(((length.toLong() shr shift) and 0xff).toInt())
            return Poly1305.mac(polyKey.copyOf(32), macInput.toByteArray(), 0, macInput.size())
        }

        fun seal(
            key: ByteArray,
            nonce: ByteArray,
            plain: ByteArray,
            offset: Int,
            length: Int,
            associated: ByteArray?,
        ): ByteArray {
            val out = ByteArray(length + TAG)
            ChaCha20.xor(key, 1, nonce, plain, offset, length, out, 0)
            System.arraycopy(tag(key, nonce, associated, out, 0, length), 0, out, length, TAG)
            return out
        }

        fun open(
            key: ByteArray,
            nonce: ByteArray,
            sealed: ByteArray,
            offset: Int,
            length: Int,
            associated: ByteArray?,
        ): ByteArray {
            if (length < TAG) throw AEADBadTagException()
            val dataLength = length - TAG
            val expected = tag(key, nonce, associated, sealed, offset, dataLength)
            var difference = 0
            for (i in 0 until TAG) {
                difference = difference or ((sealed[offset + dataLength + i].toInt() xor expected[i].toInt()) and 0xff)
            }
            if (difference != 0) throw AEADBadTagException()
            val out = ByteArray(dataLength)
            ChaCha20.xor(key, 1, nonce, sealed, offset, dataLength, out, 0)
            return out
        }
    }

    // ---- SHAKE128 (FIPS 202) -----------------------------------------------------------------------

    /** The Keccak-f[1600] sponge with SHAKE128's 168-byte rate, which masks VMess's chunk sizes. */
    class Shake128(seed: ByteArray) {
        private val state = LongArray(25)
        private val block = ByteArray(RATE)
        private var taken = RATE

        init {
            var at = 0
            while (seed.size - at >= RATE) {
                xorIn(seed, at, RATE)
                permute()
                at += RATE
            }
            val last = ByteArray(RATE)
            System.arraycopy(seed, at, last, 0, seed.size - at)
            last[seed.size - at] = (last[seed.size - at].toInt() xor 0x1f).toByte()
            last[RATE - 1] = (last[RATE - 1].toInt() xor 0x80).toByte()
            xorIn(last, 0, RATE)
        }

        /** The next two bytes, big-endian, which is how VMess reads a length mask. */
        fun nextShort(): Int {
            val two = squeeze(2)
            return (two[0].toInt() and 0xff) shl 8 or (two[1].toInt() and 0xff)
        }

        private fun squeeze(length: Int): ByteArray {
            val out = ByteArray(length)
            for (i in 0 until length) {
                if (taken == RATE) {
                    permute()
                    for (j in 0 until RATE) block[j] = (state[j / 8] ushr (8 * (j % 8))).toByte()
                    taken = 0
                }
                out[i] = block[taken++]
            }
            return out
        }

        private fun xorIn(data: ByteArray, offset: Int, length: Int) {
            for (i in 0 until length) {
                state[i / 8] = state[i / 8] xor ((data[offset + i].toLong() and 0xff) shl (8 * (i % 8)))
            }
        }

        private fun permute() {
            for (round in 0 until 24) {
                // theta
                val c = LongArray(5)
                for (x in 0 until 5) c[x] = state[x] xor state[x + 5] xor state[x + 10] xor state[x + 15] xor state[x + 20]
                val d = LongArray(5)
                for (x in 0 until 5) d[x] = c[(x + 4) % 5] xor java.lang.Long.rotateLeft(c[(x + 1) % 5], 1)
                for (x in 0 until 5) for (y in 0 until 5) state[x + 5 * y] = state[x + 5 * y] xor d[x]
                // rho and pi: B[y][(2x+3y) mod 5] holds lane (x,y) rotated by r[x][y]
                val b = LongArray(25)
                for (x in 0 until 5) for (y in 0 until 5) {
                    b[y + 5 * ((2 * x + 3 * y) % 5)] = java.lang.Long.rotateLeft(state[x + 5 * y], RHO[x][y])
                }
                // chi and iota
                for (y in 0 until 5) {
                    for (x in 0 until 5) {
                        state[x + 5 * y] = b[x + 5 * y] xor (b[(x + 1) % 5 + 5 * y].inv() and b[(x + 2) % 5 + 5 * y])
                    }
                }
                state[0] = state[0] xor ROUND[round]
            }
        }

        companion object {
            private const val RATE = 168

            // written as (sign bit) or (low 63 bits) because Kotlin rejects hex literals above Long.MAX
            private val ROUND = longArrayOf(
                0x0000000000000001L, 0x0000000000008082L, (1L shl 63) or 0x000000000000808aL, (1L shl 63) or 0x0000000080008000L,
                0x000000000000808bL, 0x0000000080000001L, (1L shl 63) or 0x0000000080008081L, (1L shl 63) or 0x0000000000008009L,
                0x000000000000008aL, 0x0000000000000088L, 0x0000000080008009L, 0x000000008000000aL,
                0x000000008000808bL, (1L shl 63) or 0x000000000000008bL, (1L shl 63) or 0x0000000000008089L, (1L shl 63) or 0x0000000000008003L,
                (1L shl 63) or 0x0000000000008002L, (1L shl 63) or 0x0000000000000080L, 0x000000000000800aL, (1L shl 63) or 0x000000008000000aL,
                (1L shl 63) or 0x0000000080008081L, (1L shl 63) or 0x0000000000008080L, 0x0000000080000001L, (1L shl 63) or 0x0000000080008008L,
            )

            // r[x][y], the rotation offsets Keccak's pi traversal gives
            private val RHO = arrayOf(
                intArrayOf(0, 36, 3, 41, 18),
                intArrayOf(1, 44, 10, 45, 2),
                intArrayOf(62, 6, 43, 15, 61),
                intArrayOf(28, 55, 25, 21, 56),
                intArrayOf(27, 20, 39, 8, 14),
            )
        }
    }
}
