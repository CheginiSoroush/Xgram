package com.xgram.helpers.proxy

import android.os.SystemClock
import com.xgram.XgConfig
import com.xgram.helpers.proxy.v2ray.V2RayLinks
import com.xgram.helpers.proxy.v2ray.V2RayServer
import com.xgram.helpers.proxy.v2ray.V2RayTunnel
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesController
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.utils.proxy.ProxySettings
import java.util.concurrent.ConcurrentHashMap

/**
 * V2Ray-style servers: runs a SOCKS5 proxy on localhost that carries Telegram through the active
 * VMess, VLESS, Trojan or Shadowsocks server, and points the connection manager at it the same
 * way the websocket tunnel does, with Telegram's own proxy settings left untouched.
 */
object V2RayHelper {
    @Volatile private var socks: V2RayTunnel.SocksServer? = null

    @JvmStatic
    fun init() {
        if (XgConfig.V2RAY_ENABLED.value) start()
    }

    @JvmStatic
    fun isActive(): Boolean = XgConfig.V2RAY_ENABLED.value && socks?.isRunning == true

    @JvmStatic
    fun host(): String = "127.0.0.1"

    @JvmStatic
    fun port(): Int = socks?.port ?: 0

    @JvmStatic
    fun settings(): ProxySettings = ProxySettings.builder()
        .setType(ProxySettings.Type.SOCKS5)
        .setAddress(host())
        .setPort(port())
        .build()

    fun setEnabled(enabled: Boolean) {
        Utilities.globalQueue.postRunnable {
            if (enabled) start() else stop()
            AndroidUtilities.runOnUIThread { reapply() }
        }
    }

    @Synchronized
    private fun start() {
        if (socks?.isRunning == true) return
        socks?.stop()
        socks = null
        val server = V2RayTunnel.SocksServer({ candidates() }) { s, err -> noteResult(s, err == null) }
        try {
            XgConfig.V2RAY_PORT.value = server.start(XgConfig.V2RAY_PORT.value)
            socks = server
        } catch (t: Throwable) {
            FileLog.e(t)
            server.stop()
        }
    }

    @Synchronized
    private fun stop() {
        socks?.stop()
        socks = null
    }

    private fun reapply() {
        val proxy = SharedConfig.currentProxy
        val enabled = MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled", false) && proxy != null
        ConnectionsManager.setProxySettings(enabled, proxy?.settings)
    }

    // ---- servers -----------------------------------------------------------------------------------

    @Synchronized
    fun servers(): MutableList<V2RayServer> {
        val raw = XgConfig.V2RAY_SERVERS.value
        cachedServers?.takeIf { it.first == raw }?.let { return it.second.toMutableList() }
        val parsed = V2RayLinks.load(raw)
        cachedServers = raw to parsed
        return parsed.toMutableList()
    }

    @Synchronized
    private fun store(list: List<V2RayServer>) {
        XgConfig.V2RAY_SERVERS.value = V2RayLinks.save(list)
    }

    @Volatile private var cachedActive: Pair<String, V2RayServer?>? = null
    @Volatile private var cachedServers: Pair<String, List<V2RayServer>>? = null

    /** When each server last failed to dial, in elapsedRealtime — the circuit breaker keeps a server
     *  that just failed out of the front of the failover order so new connections stop paying its
     *  connect timeout first. */
    private val strikes = ConcurrentHashMap<String, Long>()
    private const val STRIKE_COOLDOWN_MS = 30_000L

    @Synchronized
    fun active(): V2RayServer? {
        val stamp = XgConfig.V2RAY_SERVERS.value + "|" + XgConfig.V2RAY_ACTIVE.value
        cachedActive?.takeIf { it.first == stamp }?.let { return it.second }
        val list = servers()
        val id = XgConfig.V2RAY_ACTIVE.value
        val result = list.firstOrNull { it.id == id } ?: list.firstOrNull()
        cachedActive = stamp to result
        return result
    }

    @Synchronized
    fun add(server: V2RayServer): Boolean {
        val list = servers()
        if (list.size >= V2RayLinks.MAX_SERVERS) return false
        list.add(server)
        store(list)
        if (list.size == 1) XgConfig.V2RAY_ACTIVE.value = server.id
        restartIfRunning()
        return true
    }

    @Synchronized
    fun findSame(server: V2RayServer): V2RayServer? =
        servers().firstOrNull {
            it.kind == server.kind && it.host == server.host && it.port == server.port && it.secret == server.secret
        }

    @Synchronized
    fun remove(id: String) {
        val list = servers()
        list.removeAll { it.id == id }
        store(list)
        if (XgConfig.V2RAY_ACTIVE.value == id) {
            XgConfig.V2RAY_ACTIVE.value = list.firstOrNull()?.id ?: ""
        }
        strikes.remove(id)
        restartIfRunning()
    }

    @Synchronized
    fun replace(id: String, server: V2RayServer): Boolean {
        val list = servers()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return false
        list[index] = server.copy(id = id)
        store(list)
        strikes.remove(id)
        restartIfRunning()
        return true
    }

    @Synchronized
    fun setActive(id: String) {
        XgConfig.V2RAY_ACTIVE.value = id
        restartIfRunning()
    }

    @Synchronized
    fun clear() {
        store(emptyList())
        XgConfig.V2RAY_ACTIVE.value = ""
        restartIfRunning()
    }

    /** The active server first — unless it just failed — then the rest, servers that failed
     *  recently moved to the back so the tunnel tries a working one before their timeout. */
    private fun candidates(): List<V2RayServer> {
        val list = servers()
        if (list.size < 2) return list
        val now = SystemClock.elapsedRealtime()
        fun failing(s: V2RayServer): Boolean {
            val at = strikes[s.id] ?: return false
            return now - at < STRIKE_COOLDOWN_MS
        }
        val first = active()
        // Compare by id: active() re-parses when the stored list changed mid-call, so its result
        // is not guaranteed to be the same instance as the one in [list] — matching by reference
        // could then list the active server twice.
        val firstId = first?.id
        val ordered = ArrayList<V2RayServer>(list.size)
        if (first != null && !failing(first)) ordered.add(first)
        for (server in list) {
            if (server.id == firstId || failing(server)) continue
            ordered.add(server)
        }
        if (first != null && failing(first)) ordered.add(first)
        for (server in list) {
            if (server.id == firstId || !failing(server)) continue
            ordered.add(server)
        }
        return ordered
    }

    @Synchronized
    private fun restartIfRunning() {
        // The tunnel re-reads candidates() on every dial, so a running one keeps serving the new
        // list untouched; only a dead one (exists but no longer running) is brought back up,
        // so a mutation still ends with a server that matches the toggle.
        val server = socks ?: return
        if (server.isRunning) return
        server.stop()
        socks = null
        if (XgConfig.V2RAY_ENABLED.value) start()
    }

    /** The tunnel reports how each dial attempt ended: a failure arms the breaker, a success
     *  clears it — and when a failover server proved itself, it quietly becomes the active one
     *  so the next connections dial the working server first, without a restart. */
    @Synchronized
    fun noteResult(server: V2RayServer, ok: Boolean) {
        if (ok) {
            strikes.remove(server.id)
            if (server.id != XgConfig.V2RAY_ACTIVE.value && servers().any { it.id == server.id }) {
                XgConfig.V2RAY_ACTIVE.value = server.id
            }
        } else {
            strikes[server.id] = SystemClock.elapsedRealtime()
        }
    }

    /** Times a connect through [server]; throws when it doesn't come up. */
    fun test(server: V2RayServer): Long = V2RayTunnel.probe(server)

    fun log(failure: Throwable) {
        FileLog.e(failure)
    }
}
