package com.xgram.helpers.proxy

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import com.xgram.XgConfig
import com.xgram.helpers.proxy.v2ray.V2RayServer
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * A dead route (mtproto proxy, ws tunnel or v2ray) leaves the connection manager in
 * ConnectingToProxy forever — even a vpn cannot rescue the app because every attempt still
 * goes through the dead route. This helper gives the route a grace window, then routes direct
 * and keeps probing the route in the background to switch back once it answers again.
 */
object ProxyFallbackHelper {

    private const val STUCK_MS = 15_000L
    private const val RECHECK_MS = 2 * 60 * 1000L
    private const val CHECK_BUDGET_MS = 25_000L
    private const val PROBE_MS = 6000
    private const val TUNNEL_HOST = "web.telegram.org"
    private const val TUNNEL_PATH = "/apiws"
    private const val EXTRA_PROXY_CHECKS = 8

    private enum class Mode {
        PROXY, TUNNEL, V2RAY;

        fun label(): String = when (this) {
            PROXY -> LocaleController.getString(R.string.Proxy)
            TUNNEL -> LocaleController.getString(R.string.XgWsTunnel)
            V2RAY -> LocaleController.getString(R.string.XgV2Ray)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService =
        Executors.newSingleThreadExecutor { r -> Thread(r, "xgram-proxy-fallback").apply { isDaemon = true } }

    @Volatile
    private var mode: Mode? = null
    private var stuckAt = 0L
    private val giveUp = Runnable { engage() }
    private val recheck = Runnable { recheckRoute() }

    fun handle(id: Int, account: Int) {
        if (!XgConfig.PROXY_AUTO_FALLBACK.value) return
        if (id == NotificationCenter.didUpdateConnectionState && account == UserConfig.selectedAccount) {
            onState(ConnectionsManager.getInstance(account).connectionState)
        }
    }

    private fun onState(state: Int) {
        if (state == ConnectionsManager.ConnectionStateConnectingToProxy) {
            if (mode != null || stuckAt != 0L || currentMode() == null) return
            stuckAt = SystemClock.elapsedRealtime()
            handler.postDelayed(giveUp, STUCK_MS)
        } else if (stuckAt != 0L) {
            stuckAt = 0L
            AndroidUtilities.cancelRunOnUIThread(giveUp)
        }
    }

    private fun currentMode(): Mode? {
        if (CensorshipHelper.isTunnelActive()) return Mode.TUNNEL
        if (V2RayHelper.isActive()) return Mode.V2RAY
        return if (SharedConfig.isProxyEnabled() && SharedConfig.currentProxy != null) Mode.PROXY else null
    }

    private fun engage() {
        stuckAt = 0L
        val m = currentMode() ?: return
        if (ConnectionsManager.getInstance(UserConfig.selectedAccount).connectionState
            != ConnectionsManager.ConnectionStateConnectingToProxy
        ) return
        executor.execute {
            val engaged = when (m) {
                Mode.PROXY -> true
                Mode.TUNNEL -> probeTunnel() <= 0
                Mode.V2RAY -> probeV2Ray(V2RayHelper.active()) <= 0
            }
            if (!engaged) return@execute
            mode = m
            AndroidUtilities.runOnUIThread {
                // xgram: clear the config flag first so the ConnectionsManager wrap stops forcing the dead route
                when (m) {
                    Mode.PROXY -> markCurrentFailed()
                    Mode.TUNNEL -> {
                        XgConfig.ANTICENSOR_WS_TUNNEL.value = false
                        CensorshipHelper.setTunnelEnabled(false)
                    }
                    Mode.V2RAY -> {
                        XgConfig.V2RAY_ENABLED.value = false
                        V2RayHelper.setEnabled(false)
                    }
                }
                ConnectionsManager.setProxySettings(false, null)
                toast(LocaleController.formatString(R.string.XgProxyFallbackDead, m.label()))
            }
            scheduleRecheck()
        }
    }

    private fun markCurrentFailed() {
        val info = SharedConfig.currentProxy ?: return
        info.availableCheckTime = SystemClock.elapsedRealtime()
        info.available = false
        info.ping = 0
    }

    private fun scheduleRecheck() {
        AndroidUtilities.cancelRunOnUIThread(recheck)
        handler.postDelayed(recheck, RECHECK_MS)
    }

    private fun recheckRoute() {
        val m = mode ?: return
        if (!XgConfig.PROXY_AUTO_FALLBACK.value) {
            mode = null
            return
        }
        executor.execute {
            when (m) {
                Mode.PROXY -> recheckProxy()
                Mode.TUNNEL -> if (probeTunnel() > 0) restoreTunnel() else scheduleRecheck()
                Mode.V2RAY -> recheckV2Ray()
            }
        }
    }

    private fun recheckProxy() {
        if (!SharedConfig.isProxyEnabled() || SharedConfig.currentProxy == null) {
            // the user turned the proxy off while the fallback is active
            mode = null
            return
        }
        val account = UserConfig.selectedAccount
        val current = SharedConfig.currentProxy
        val candidates = ArrayList<SharedConfig.ProxyInfo>()
        if (current != null) candidates.add(current)
        for (info in SharedConfig.proxyList) {
            if (candidates.size > EXTRA_PROXY_CHECKS) break
            if (info === current || info.checking) continue
            if (info.availableCheckTime != 0L && !info.available) continue
            candidates.add(info)
        }
        if (candidates.isEmpty()) {
            scheduleRecheck()
            return
        }
        val latch = CountDownLatch(candidates.size)
        val results = Collections.synchronizedList(ArrayList<Pair<SharedConfig.ProxyInfo, Long>>())
        for (info in candidates) {
            try {
                ConnectionsManager.getInstance(account).checkProxy(info.settings) { time ->
                    if (time > 0) results.add(info to time)
                    latch.countDown()
                }
            } catch (_: Throwable) {
                latch.countDown()
            }
        }
        latch.await(CHECK_BUDGET_MS, TimeUnit.MILLISECONDS)
        val winner = results.minByOrNull { it.second } ?: run {
            scheduleRecheck()
            return
        }
        AndroidUtilities.runOnUIThread { restoreProxy(winner.first, winner.second) }
    }

    private fun recheckV2Ray() {
        val server = V2RayHelper.active()
        if (server != null && probeV2Ray(server) > 0) {
            restoreV2Ray()
        } else {
            scheduleRecheck()
        }
    }

    private fun restoreProxy(info: SharedConfig.ProxyInfo, ping: Long) {
        mode = null
        val editor = MessagesController.getGlobalMainSettings().edit()
        editor.putBoolean("proxy_enabled", true)
        info.settings.toSharedPreferences(editor)
        editor.commit()
        SharedConfig.currentProxy = info
        info.available = true
        info.ping = ping.toInt()
        info.availableCheckTime = SystemClock.elapsedRealtime()
        ConnectionsManager.setProxySettings(true, info.settings)
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
        toast(LocaleController.formatString(R.string.XgProxyFallbackBack, Mode.PROXY.label()))
    }

    private fun restoreTunnel() {
        mode = null
        AndroidUtilities.runOnUIThread {
            XgConfig.ANTICENSOR_WS_TUNNEL.value = true
            CensorshipHelper.setTunnelEnabled(true)
            toast(LocaleController.formatString(R.string.XgProxyFallbackBack, Mode.TUNNEL.label()))
        }
    }

    private fun restoreV2Ray() {
        mode = null
        AndroidUtilities.runOnUIThread {
            XgConfig.V2RAY_ENABLED.value = true
            V2RayHelper.setEnabled(true)
            toast(LocaleController.formatString(R.string.XgProxyFallbackBack, Mode.V2RAY.label()))
        }
    }

    private fun probeTunnel(): Long {
        val start = SystemClock.elapsedRealtime()
        return try {
            WsClient.connect(TUNNEL_HOST, TUNNEL_PATH, PROBE_MS, PROBE_MS).use { }
            SystemClock.elapsedRealtime() - start
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun probeV2Ray(server: V2RayServer?): Long = try {
        if (server == null) -1L else V2RayHelper.test(server)
    } catch (_: Throwable) {
        -1L
    }

    private fun toast(text: String) {
        Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show()
    }
}
