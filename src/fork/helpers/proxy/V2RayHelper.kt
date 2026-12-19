package com.xgram.helpers.proxy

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
        val server = V2RayTunnel.SocksServer { candidates() }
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
    fun servers(): MutableList<V2RayServer> = V2RayLinks.load(XgConfig.V2RAY_SERVERS.value)

    @Synchronized
    private fun store(list: List<V2RayServer>) {
        XgConfig.V2RAY_SERVERS.value = V2RayLinks.save(list)
    }

    @Volatile private var cachedActive: Pair<String, V2RayServer?>? = null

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
        restartIfRunning()
    }

    @Synchronized
    fun replace(id: String, server: V2RayServer): Boolean {
        val list = servers()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return false
        list[index] = server.copy(id = id)
        store(list)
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

    /** The active server first, then the rest — the tunnel dials down the list when one is down. */
    private fun candidates(): List<V2RayServer> {
        val list = servers()
        val first = active()
        if (first == null) return list
        return listOf(first) + list.filter { it.id != first.id }
    }

    @Synchronized
    private fun restartIfRunning() {
        if (socks?.isRunning == true) {
            socks?.stop()
            socks = null
        }
        // Also brings the server back up when it is enabled but down (failed bind, stale state),
        // so an active-server change always ends with a server that matches the toggle.
        if (XgConfig.V2RAY_ENABLED.value) start()
    }

    /** Times a connect through [server]; throws when it doesn't come up. */
    fun test(server: V2RayServer): Long = V2RayTunnel.probe(server)

    fun log(failure: Throwable) {
        FileLog.e(failure)
    }
}
