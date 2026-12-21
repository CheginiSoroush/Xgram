package com.xgram.helpers.proxy.v2ray

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import java.net.URLDecoder
import java.util.UUID

/**
 * A V2Ray-style server the person listed, parsed from and exported back to the standard
 * vmess://, vless://, trojan:// and ss:// link forms, kept as JSON in the app's own settings.
 */
data class V2RayServer(
    val id: String,
    val name: String,
    val kind: String,
    val host: String,
    val port: Int,
    val secret: String,
    val cipher: String,
    val tls: Boolean,
    val sni: String,
    val alpn: String,
    val allowInsecure: Boolean,
    val ws: Boolean,
    val wsPath: String,
    val wsHost: String,
) {
    companion object {
        const val SS = "ss"
        const val VMESS = "vmess"
        const val VLESS = "vless"
        const val TROJAN = "trojan"

        internal fun fromJson(json: JSONObject): V2RayServer = V2RayServer(
            id = json.optString("id"),
            name = json.optString("name"),
            kind = json.optString("kind"),
            host = json.optString("host"),
            port = json.optInt("port"),
            secret = json.optString("secret"),
            cipher = json.optString("cipher", "auto"),
            tls = json.optBoolean("tls"),
            sni = json.optString("sni"),
            alpn = json.optString("alpn"),
            allowInsecure = json.optBoolean("allowInsecure"),
            ws = json.optBoolean("ws"),
            wsPath = json.optString("wsPath", "/"),
            wsHost = json.optString("wsHost"),
        )
    }

    internal fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("kind", kind)
        .put("host", host)
        .put("port", port)
        .put("secret", secret)
        .put("cipher", cipher)
        .put("tls", tls)
        .put("sni", sni)
        .put("alpn", alpn)
        .put("allowInsecure", allowInsecure)
        .put("ws", ws)
        .put("wsPath", wsPath)
        .put("wsHost", wsHost)

    /** What TLS names the server: the link's sni, else its host. */
    val tlsName: String get() = if (sni.isEmpty()) host else sni
}

/** Reads and writes V2Ray-style links, and keeps the server list in a JSON string. */
internal object V2RayLinks {
    const val MAX_SERVERS = 100
    private const val MAX_NAME = 60
    private const val MAX_LINK = 8192
    private const val DEFAULT_SS = "chacha20-ietf-poly1305"

    // ---- list storage ------------------------------------------------------------------------------

    fun load(json: String): MutableList<V2RayServer> {
        val servers = mutableListOf<V2RayServer>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val server = V2RayServer.fromJson(array.getJSONObject(i))
                if (server.kind in setOf(V2RayServer.SS, V2RayServer.VMESS, V2RayServer.VLESS, V2RayServer.TROJAN) &&
                    server.host.isNotEmpty() && server.port in 1..65535
                ) {
                    servers.add(server)
                }
            }
        } catch (_: Throwable) {
            // A broken list comes back empty rather than crashing the app.
        }
        return servers
    }

    fun save(servers: List<V2RayServer>): String {
        val array = JSONArray()
        for (server in servers.take(MAX_SERVERS)) array.put(server.toJson())
        return array.toString()
    }

    // ---- link parsing ------------------------------------------------------------------------------

    /** Parses one vmess://, vless://, trojan:// or ss:// link, or null when it isn't one. */
    fun parse(rawLink: String): V2RayServer? {
        val link = rawLink.trim().take(MAX_LINK)
        if (link.isEmpty()) return null
        return try {
            when {
                link.startsWith("vmess://", true) -> parseVmess(link.substring(8))
                link.startsWith("vless://", true) -> parseVless(link.substring(8))
                link.startsWith("trojan://", true) -> parseTrojan(link.substring(9))
                link.startsWith("ss://", true) -> parseSs(link.substring(5))
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun base64(text: String): ByteArray = try {
        Base64.decode(text.trim(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    } catch (_: IllegalArgumentException) {
        Base64.decode(text.trim(), Base64.DEFAULT or Base64.NO_WRAP)
    }

    private fun base64Text(text: String): String = String(base64(text), Charsets.UTF_8)

    private fun unescape(text: String): String = try {
        URLDecoder.decode(text, "UTF-8")
    } catch (_: Throwable) {
        text
    }

    /** Splits off "#name" and "?query", giving the authority left of both. */
    private fun split(text: String): Triple<String, Map<String, String>, String> {
        val at = text.indexOf('#')
        val name = if (at >= 0) unescape(text.substring(at + 1)) else ""
        val rest = if (at >= 0) text.substring(0, at) else text
        val queryAt = rest.indexOf('?')
        val query = if (queryAt >= 0) rest.substring(queryAt + 1) else ""
        val authority = if (queryAt >= 0) rest.substring(0, queryAt) else rest
        val map = mutableMapOf<String, String>()
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) map[pair.substring(0, eq).lowercase()] = unescape(pair.substring(eq + 1))
            else if (pair.isNotEmpty()) map[pair.lowercase()] = ""
        }
        return Triple(authority, map, name)
    }

    private fun hostPort(authority: String, defaultPort: Int): Pair<String, Int>? {
        val text = authority.trim().trim('@')
        if (text.isEmpty()) return null
        val colon = text.lastIndexOf(':')
        if (colon <= 0) return text to defaultPort
        val port = text.substring(colon + 1).toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        var host = text.substring(0, colon)
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length - 1)
        if (host.isEmpty()) return null
        return host to port
    }

    private fun name(map: Map<String, String>, raw: String, fallback: String): String {
        val text = raw.ifEmpty { map["remarks"] ?: map["title"] ?: "" }.take(MAX_NAME)
        return text.ifEmpty { fallback }
    }

    private fun transport(map: Map<String, String>): Triple<Boolean, String, String> {
        val type = (map["type"] ?: map["net"] ?: "tcp").lowercase()
        if (type == "ws" || type == "websocket") {
            val path = (map["path"] ?: "/").ifEmpty { "/" }
            val host = map["host"] ?: ""
            return Triple(true, path, host)
        }
        return Triple(false, "", "")
    }

    private fun parseVless(text: String): V2RayServer? {
        val (authority, map, rawName) = split(text)
        val at = authority.indexOf('@')
        if (at <= 0) return null
        val id = authority.substring(0, at)
        val (host, port) = hostPort(authority.substring(at + 1), 443) ?: return null
        if (V2RayCrypto.uuid(id) == null) return null
        val (ws, wsPath, wsHost) = transport(map)
        val security = (map["security"] ?: "tls").lowercase()
        return V2RayServer(
            id = UUID.randomUUID().toString(),
            name = name(map, rawName, host),
            kind = V2RayServer.VLESS,
            host = host,
            port = port,
            secret = id,
            cipher = map["encryption"] ?: "none",
            tls = security == "tls" || security == "reality" || security == "xtls",
            sni = map["sni"] ?: map["peer"] ?: "",
            alpn = map["alpn"] ?: "",
            allowInsecure = map["allowInsecure"] in setOf("1", "true"),
            ws = ws,
            wsPath = wsPath,
            wsHost = wsHost,
        )
    }

    private fun parseTrojan(text: String): V2RayServer? {
        val (authority, map, rawName) = split(text)
        val at = authority.indexOf('@')
        if (at <= 0) return null
        val password = unescape(authority.substring(0, at))
        val (host, port) = hostPort(authority.substring(at + 1), 443) ?: return null
        if (password.isEmpty()) return null
        val (ws, wsPath, wsHost) = transport(map)
        val security = (map["security"] ?: "tls").lowercase()
        return V2RayServer(
            id = UUID.randomUUID().toString(),
            name = name(map, rawName, host),
            kind = V2RayServer.TROJAN,
            host = host,
            port = port,
            secret = password,
            cipher = map["encryption"] ?: "none",
            tls = security != "none",
            sni = map["sni"] ?: map["peer"] ?: "",
            alpn = map["alpn"] ?: "",
            allowInsecure = map["allowInsecure"] in setOf("1", "true"),
            ws = ws,
            wsPath = wsPath,
            wsHost = wsHost,
        )
    }

    private fun parseVmess(text: String): V2RayServer? {
        val json = try {
            JSONObject(base64Text(text.replace("\n", "")))
        } catch (_: Throwable) {
            return null
        }
        val host = json.optString("add") ?: return null
        val port = (json.optString("port") ?: "").toIntOrNull() ?: return null
        val id = json.optString("id") ?: return null
        if (host.isEmpty() || port !in 1..65535 || V2RayCrypto.uuid(id) == null) return null
        val net = (json.optString("net") ?: "tcp").lowercase()
        val tls = (json.optString("tls") ?: "").lowercase() == "tls"
        val sni = (json.optString("sni") ?: json.optString("peer") ?: "").toString()
        return V2RayServer(
            id = UUID.randomUUID().toString(),
            name = (json.optString("ps") ?: host).take(MAX_NAME).ifEmpty { host },
            kind = V2RayServer.VMESS,
            host = host,
            port = port,
            secret = id,
            cipher = (json.optString("scy") ?: "auto").ifEmpty { "auto" },
            tls = tls,
            sni = sni,
            alpn = json.optString("alpn") ?: "",
            allowInsecure = false,
            ws = net == "ws",
            wsPath = json.optString("path") ?: "/",
            wsHost = json.optString("host") ?: "",
        )
    }

    private fun parseSs(text: String): V2RayServer? {
        val (authority, map, rawName) = split(text)
        // SIP002 carries the cipher and password in the userinfo, either plain or base64.
        val at = authority.indexOf('@')
        val (userInfo, hostPortText) = if (at > 0) {
            authority.substring(0, at) to authority.substring(at + 1)
        } else {
            val decoded = try {
                base64Text(authority.substringBefore('#').substringBefore('?'))
            } catch (_: Throwable) {
                return null
            }
            if (!decoded.contains('@')) return null
            decoded.substringBefore('@') to decoded.substringAfter('@')
        }
        val (host, port) = hostPort(hostPortText, 443) ?: return null
        val userInfoText = unescape(userInfo)
        val methodPassword = if (userInfoText.contains(':')) {
            userInfoText.split(":", limit = 2)
        } else {
            // SIP002 also allows the cipher and password as one base64 blob.
            try {
                base64Text(userInfoText).split(":", limit = 2)
            } catch (_: Throwable) {
                return null
            }
        }
        if (methodPassword.size != 2 || methodPassword[0].isEmpty() || methodPassword[1].isEmpty()) return null
        val cipher = methodPassword[0].lowercase()
        if (cipher !in setOf("aes-128-gcm", "aes-256-gcm", "chacha20-ietf-poly1305", "chacha20-poly1305")) return null
        val (ws, wsPath, wsHost) = transport(map)
        return V2RayServer(
            id = UUID.randomUUID().toString(),
            name = name(map, rawName, host),
            kind = V2RayServer.SS,
            host = host,
            port = port,
            secret = methodPassword[1],
            cipher = cipher,
            tls = map["security"] == "tls",
            sni = map["sni"] ?: "",
            alpn = map["alpn"] ?: "",
            allowInsecure = map["allowInsecure"] in setOf("1", "true"),
            ws = ws,
            wsPath = wsPath,
            wsHost = wsHost,
        )
    }

    /** The first vmess, vless, trojan or ss link found in a longer text, for pastes and subscriptions. */
    fun parseAny(text: String): V2RayServer? {
        val trimmed = text.trim().take(MAX_LINK)
        parse(trimmed)?.let { return it }
        for (prefix in listOf("vmess://", "vless://", "trojan://", "ss://")) {
            val at = trimmed.indexOf(prefix, 0, true)
            if (at < 0) continue
            parse(trimmed.substring(at))?.let { return it }
        }
        return null
    }

    // ---- link export -------------------------------------------------------------------------------

    fun toLink(server: V2RayServer): String {
        val label = java.net.URLEncoder.encode(server.name.ifEmpty { server.host }, "UTF-8")
        val hostText = if (server.host.contains(':')) "[${server.host}]" else server.host
        val query = StringBuilder()
        if (server.kind == V2RayServer.VLESS || server.kind == V2RayServer.TROJAN || server.kind == V2RayServer.SS) {
            query.append("encryption=").append(java.net.URLEncoder.encode(server.cipher, "UTF-8"))
            query.append("&security=").append(if (server.tls) "tls" else "none")
            if (server.sni.isNotEmpty()) query.append("&sni=").append(java.net.URLEncoder.encode(server.sni, "UTF-8"))
            if (server.alpn.isNotEmpty()) query.append("&alpn=").append(java.net.URLEncoder.encode(server.alpn, "UTF-8"))
            query.append("&type=").append(if (server.ws) "ws" else "tcp")
            if (server.ws) {
                query.append("&path=").append(java.net.URLEncoder.encode(server.wsPath, "UTF-8"))
                if (server.wsHost.isNotEmpty()) query.append("&host=").append(java.net.URLEncoder.encode(server.wsHost, "UTF-8"))
            }
            if (server.allowInsecure) query.append("&allowInsecure=1")
        }
        return when (server.kind) {
            V2RayServer.VMESS -> {
                val json = JSONObject()
                    .put("v", "2")
                    .put("ps", server.name)
                    .put("add", server.host)
                    .put("port", server.port.toString())
                    .put("id", server.secret)
                    .put("aid", "0")
                    .put("scy", server.cipher)
                    .put("net", if (server.ws) "ws" else "tcp")
                    .put("type", "none")
                    .put("host", server.wsHost)
                    .put("path", server.wsPath)
                    .put("tls", if (server.tls) "tls" else "")
                    .put("sni", server.sni)
                    .put("alpn", server.alpn)
                "vmess://" + Base64.encodeToString(json.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }

            V2RayServer.VLESS -> "vless://${server.secret}@$hostText:${server.port}?$query#$label"

            V2RayServer.TROJAN -> "trojan://${java.net.URLEncoder.encode(server.secret, "UTF-8")}@$hostText:${server.port}?$query#$label"

            else -> {
                val userInfo = Base64.encodeToString(
                    "${server.cipher}:${server.secret}".toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP or Base64.NO_PADDING,
                )
                "ss://$userInfo@$hostText:${server.port}?$query#$label"
            }
        }
    }

    /** A short label for the screen: what it is and where it goes. */
    fun describe(server: V2RayServer): String {
        val security = buildString {
            if (server.tls) append("tls")
            if (server.ws) append(if (isEmpty()) "ws" else "+ws")
            if (isEmpty()) append("tcp")
        }
        val label = "${server.kind} · $security · ${server.host}:${server.port}"
        // the link asked to skip TLS certificate checks: keep that visible wherever the server is listed
        if (server.allowInsecure) {
            return label + " · " + LocaleController.getString(R.string.XgV2RayInsecureBadge)
        }
        return label
    }
}
