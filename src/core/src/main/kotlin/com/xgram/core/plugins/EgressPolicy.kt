package com.xgram.core.plugins

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

/** Decides which fetch hosts are allowed. */
object EgressPolicy {
    /**
     * Returns the URL's connection host, or null for unsupported URLs.
     * Checks the original string to reject spellings that different parsers interpret differently.
     */
    fun parseHost(url: String): String? {
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        // `http://allowed.com@127.0.0.1/` reads as one host and connects to another
        if (uri.rawUserInfo != null) return null
        val host = uri.host ?: return null
        val stripped = host.removeSurrounding("[", "]").trimEnd('.').lowercase()
        // xgram: an ipv6 literal is granted by its canonical form — the native gate prints the std
        // `Ipv6Addr` form, so a padded or shorthand spelling must canonicalize or the gates diverge
        if (stripped.contains(':')) return canonicalIpv6(stripped)
        return stripped.ifEmpty { null }
    }

    private fun refuse(code: String, message: String, grant: String? = null) =
        PluginWire.encodePluginError(code, message, grant = grant)

    fun screenHop(
        permissions: PluginPermissions,
        url: String,
        resolve: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) },
    ): String? {
        val host = parseHost(url)
            ?: return refuse("invalid-argument", "fetch: '$url' is not an http(s) url this api will follow")
        if (!permissions.allows("fetch", host, ScopeMatch.DOMAIN)) {
            // a canonical ip literal is a valid catalog scope now, so the grant hint is installable
            // for every host this policy can parse
            return refuse("not-granted", "missing grant: fetch($host)", grant = "fetch($host)")
        }
        // an address literal was compared exactly, so arriving here granted means the manifest names
        // the address itself: that is the explicit opt-in for a private-network target, visible on
        // the install sheet like any other scope
        if (isPrivateIpLiteral(host)) return null
        // a domain whose resolution lands in a private range is refused the same way, unless the
        // address literal itself is granted too; resolution runs per hop, before a byte leaves for
        // that hop, so a redirect cannot smuggle a request onto the LAN either
        val privateLiteral = resolvedPrivateLiteral(host, resolve) ?: return null
        if (!permissions.allows("fetch", privateLiteral, ScopeMatch.DOMAIN)) {
            return refuse(
                "not-granted",
                "fetch: '$host' resolves to $privateLiteral, a private-network address; private targets " +
                    "need the address literal granted exactly (fetch($privateLiteral))",
                grant = "fetch($privateLiteral)",
            )
        }
        return null
    }

    /**
     * fetch is the plugin's only door to the network, and it must not be a door into the user's
     * LAN, its router, or localhost. A private-network address (RFC1918 + loopback + link-local +
     * CGNAT + the reserved blocks, and their v6 equivalents including mapped/NAT64/6to4 forms)
     * passes only when the plugin was granted that address literal itself — a domain grant never
     * carries a request into a private range.
     */
    fun isPrivateIpLiteral(host: String): Boolean {
        val segments = parseIpv6Segments(host)
        if (segments != null) return isPrivateIpv6(segments)
        if (host.contains(':')) return false
        if (!IPV4_DOTTED.matches(host)) return false
        val octets = host.split('.').map { it.toInt() }
        if (octets.size != 4 || octets.any { it > 255 }) return false
        return isPrivateIpv4(octets.toIntArray())
    }

    /** Same classification for an already-resolved address (any shape the policy cannot read is refused). */
    fun isPrivateAddress(address: InetAddress): Boolean = when (address) {
        is Inet4Address -> isPrivateIpv4(octetsOf(address.address))
        is Inet6Address -> isPrivateIpv6(segmentsOf(address.address))
        else -> true
    }

    private fun resolvedPrivateLiteral(host: String, resolve: (String) -> Array<InetAddress>): String? {
        // address literals never resolve here (they were classified above); only names are looked up
        if (host.contains(':') || IPV4_DOTTED.matches(host)) return null
        val addresses = try {
            resolve(host)
        } catch (e: Exception) {
            // unresolvable: the connect fails on its own with its own error, nothing to classify
            return null
        }
        val address = addresses.firstOrNull { isPrivateAddress(it) } ?: return null
        return addressLiteral(address)
    }

    /** The grant-scope spelling of a resolved address: dotted for v4, the full v6 form for v6. */
    private fun addressLiteral(address: InetAddress): String = address.hostAddress ?: ""

    // 0/8 "this network", 10/8 + 172.16/12 + 192.168/16 (RFC1918), 100.64/10 CGNAT, 127/8 loopback,
    // 169.254/16 link-local (+169.254.169.254 metadata), 192.0.0/24 and the TEST-NETs,
    // 198.18/15 benchmarks, and everything multicast/reserved/broadcast (224/4 and up)
    private fun isPrivateIpv4(o: IntArray): Boolean = when {
        o[0] == 0 -> true
        o[0] == 10 -> true
        o[0] == 100 && o[1] in 64..127 -> true
        o[0] == 127 -> true
        o[0] == 169 && o[1] == 254 -> true
        o[0] == 172 && o[1] in 16..31 -> true
        o[0] == 192 && o[1] == 168 -> true
        o[0] == 192 && o[1] == 0 && (o[2] == 0 || o[2] == 2) -> true
        o[0] == 198 && (o[1] == 18 || o[1] == 19 || (o[1] == 51 && o[2] == 100)) -> true
        o[0] == 203 && o[1] == 0 && o[2] == 113 -> true
        o[0] >= 224 -> true
        else -> false
    }

    private fun isPrivateIpv6(s: IntArray): Boolean = when {
        s.all { it == 0 } -> true
        s[0] == 0 && s[1] == 0 && s[2] == 0 && s[3] == 0 && s[4] == 0 && s[5] == 0 && s[6] == 0 && s[7] == 1 -> true
        (s[0] and 0xfe00) == 0xfc00 -> true
        (s[0] and 0xffc0) == 0xfe80 -> true
        s[0] == 0 && s[1] == 0 && s[2] == 0 && s[3] == 0 && s[4] == 0 && s[5] == 0xffff ->
            isPrivateIpv4(octets(s[6], s[7]))
        s[0] == 0 && s[1] == 0 && s[2] == 0 && s[3] == 0 && s[4] == 0 && s[5] == 0 && (s[6] != 0 || s[7] != 0) ->
            isPrivateIpv4(octets(s[6], s[7]))
        s[0] == 0x64 && s[1] == 0xff9b && s[2] == 0 && s[3] == 0 && s[4] == 0 && s[5] == 0 ->
            isPrivateIpv4(octets(s[6], s[7]))
        s[0] == 0x2002 -> isPrivateIpv4(octets(s[1], s[2]))
        else -> false
    }

    private fun octets(high: Int, low: Int) = intArrayOf(high shr 8, high and 0xff, low shr 8, low and 0xff)

    private fun octetsOf(bytes: ByteArray) = IntArray(bytes.size) { bytes[it].toInt() and 0xff }

    private fun segmentsOf(bytes: ByteArray) =
        IntArray(8) { i -> ((bytes[2 * i].toInt() and 0xff) shl 8) or (bytes[2 * i + 1].toInt() and 0xff) }

    /**
     * The canonical textual form of an ipv6 literal, or null. Byte-for-byte `std::net::Ipv6Addr`'s
     * Display: lowercase hex, one longest-leftmost `::` run of zeros, a dotted tail only for the
     * v4-mapped form, `::` and `::1` special-cased. Zone ids and padded spellings are refused, so
     * both gates always compare the same string.
     */
    fun canonicalIpv6(literal: String): String? = parseIpv6Segments(literal)?.let(::renderIpv6)

    private fun parseIpv6Segments(literal: String): IntArray? {
        if (literal.isEmpty() || literal.length > 45) return null
        if (literal.none { it == ':' }) return null
        if (literal.any { it == '%' }) return null
        val doubleColon = literal.indexOf("::")
        if (doubleColon >= 0 && literal.indexOf("::", doubleColon + 1) != -1) return null
        val head = if (doubleColon >= 0) literal.substring(0, doubleColon) else literal
        val tail = if (doubleColon >= 0) literal.substring(doubleColon + 2) else ""
        val headGroups = if (head.isEmpty()) emptyList() else head.split(':')
        val tailGroups = if (tail.isEmpty()) emptyList() else tail.split(':')
        if (headGroups.any { it.isEmpty() } || tailGroups.any { it.isEmpty() }) return null
        val groups = ArrayList<Int>(8)
        var v4: IntArray? = null
        val all = headGroups + tailGroups
        for ((index, group) in all.withIndex()) {
            if (group.contains('.')) {
                // an embedded ipv4 can only be the last group
                if (index != all.size - 1) return null
                v4 = parseIpv4Tail(group) ?: return null
                break
            }
            // ascii-only hex check: Character.digit accepts unicode digits (arabic-indic two etc.) that
            // `String.toInt(16)` would later throw on
            if (group.length > 4 || group.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
            groups.add(group.toInt(16))
        }
        if (v4 != null) {
            // the head groups sit at the front, the tail groups before the ipv4 pair sit at the end,
            // and a `::` zero-fills whatever gap is left between them
            val preTail = tailGroups.dropLast(1)
            if (headGroups.size + preTail.size > 6 || (doubleColon < 0 && headGroups.size + preTail.size != 6)) return null
            val segments = IntArray(8)
            headGroups.forEachIndexed { i, group -> segments[i] = group.toInt(16) }
            val tailStart = 6 - preTail.size
            preTail.forEachIndexed { i, group -> segments[tailStart + i] = group.toInt(16) }
            segments[6] = (v4[0].shl(8)) or v4[1]
            segments[7] = (v4[2].shl(8)) or v4[3]
            return segments
        }
        if (doubleColon < 0 && groups.size != 8) return null
        if (doubleColon >= 0 && groups.size > 7) return null
        val segments = IntArray(8)
        headGroups.forEachIndexed { i, group -> segments[i] = group.toInt(16) }
        val tailStart = 8 - tailGroups.size
        tailGroups.forEachIndexed { i, group -> segments[tailStart + i] = group.toInt(16) }
        return segments
    }

    private val IPV4_DOTTED = Regex("""\d{1,3}(\.\d{1,3}){3}""")

    private fun parseIpv4Tail(group: String): IntArray? {
        val parts = group.split('.')
        if (parts.size != 4) return null
        val octets = IntArray(4)
        for ((i, part) in parts.withIndex()) {
            if (part.isEmpty() || part.length > 3) return null
            // a leading zero is octal-shaped: the native parser refuses it, so must we
            if (part.length > 1 && part[0] == '0') return null
            if (part.any { it !in '0'..'9' }) return null
            val value = part.toInt()
            if (value > 255) return null
            octets[i] = value
        }
        return octets
    }

    private fun renderIpv6(segments: IntArray): String {
        if (segments[0] == 0 && segments[1] == 0 && segments[2] == 0 && segments[3] == 0 &&
            segments[4] == 0 && segments[5] == 0xffff
        ) {
            return "::ffff:${segments[6].ushr(8)}.${segments[6] and 0xff}.${segments[7].ushr(8)}.${segments[7] and 0xff}"
        }
        // longest leftmost run of zero segments, compressed only when longer than one group
        var bestStart = -1
        var bestLength = 1
        var i = 0
        while (i < 8) {
            if (segments[i] != 0) {
                i++
                continue
            }
            var j = i
            while (j < 8 && segments[j] == 0) j++
            if (j - i > bestLength) {
                bestLength = j - i
                bestStart = i
            }
            i = j
        }
        val parts = ArrayList<String>(9)
        var k = 0
        while (k < 8) {
            if (k == bestStart) {
                // the run collapses into one empty slot (a "1", "", "2" join reads as `1::2`); an edge
                // the run touches adds one more empty, since the outer colon has nothing on its side
                if (k == 0) parts.add("")
                parts.add("")
                k += bestLength
                if (k == 8) parts.add("")
                continue
            }
            parts.add(segments[k].toString(16))
            k++
        }
        return parts.joinToString(":")
    }
}
