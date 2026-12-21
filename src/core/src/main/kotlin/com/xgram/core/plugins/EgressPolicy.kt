package com.xgram.core.plugins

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

    fun screenHop(permissions: PluginPermissions, url: String): String? {
        val host = parseHost(url)
            ?: return refuse("invalid-argument", "fetch: '$url' is not an http(s) url this api will follow")
        if (!permissions.allows("fetch", host, ScopeMatch.DOMAIN)) {
            // a canonical ip literal is a valid catalog scope now, so the grant hint is installable
            // for every host this policy can parse
            return refuse("not-granted", "missing grant: fetch($host)", grant = "fetch($host)")
        }
        return null
    }

    /**
     * The canonical textual form of an ipv6 literal, or null. Byte-for-byte `std::net::Ipv6Addr`'s
     * Display: lowercase hex, one longest-leftmost `::` run of zeros, a dotted tail only for the
     * v4-mapped form, `::` and `::1` special-cased. Zone ids and padded spellings are refused, so
     * both gates always compare the same string.
     */
    fun canonicalIpv6(literal: String): String? {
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
            return renderIpv6(segments)
        }
        if (doubleColon < 0 && groups.size != 8) return null
        if (doubleColon >= 0 && groups.size > 7) return null
        val segments = IntArray(8)
        headGroups.forEachIndexed { i, group -> segments[i] = group.toInt(16) }
        val tailStart = 8 - tailGroups.size
        tailGroups.forEachIndexed { i, group -> segments[tailStart + i] = group.toInt(16) }
        return renderIpv6(segments)
    }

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
