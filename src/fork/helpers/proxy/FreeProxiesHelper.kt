package com.xgram.helpers.proxy

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.SharedConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.utils.proxy.ProxySettings
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Collections
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

object FreeProxiesHelper {

    private const val INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val FIRST_DELAY_MS = 2 * 60 * 1000L
    private const val KEEP = 10
    private const val MAX_TIMED = 60
    private const val PING_MS = 3000
    private const val PING_THREADS = 12
    private const val PING_BUDGET_MS = 20_000L
    private const val FETCH_MS = 20_000

    /** Public MTProto lists, tried in order until one gives proxies. The jsDelivr copy serves networks that block raw GitHub. */
    private val FEEDS = listOf(
        "https://raw.githubusercontent.com/SoliSpirit/mtproto/master/all_proxies.txt",
        "https://cdn.jsdelivr.net/gh/SoliSpirit/mtproto@master/all_proxies.txt",
        "https://raw.githubusercontent.com/ALIILAPRO/MTProtoProxy/main/mtproto.txt",
    )

    private val LINK = Pattern.compile(
        "(?:(?:https?:)?//)?(?:www\\.)?(?:t\\.me|telegram\\.me|telegram\\.dog)/proxy\\?[A-Za-z0-9._~%+/=&-]+|tg://proxy\\?[A-Za-z0-9._~%+/=&-]+",
        Pattern.CASE_INSENSITIVE,
    )
    private val RAW = Pattern.compile("^([A-Za-z0-9.\\-]+):(\\d{1,5})@([A-Za-z0-9_+/=\\-]{16,})\\s*$")

    private const val OWN_PREFS = "xgram_free_proxies"
    private const val OWN_KEY = "owned"

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "xgram-free-proxies").apply { isDaemon = true } }
    @Volatile
    private var scheduled = false

    private val tick: Runnable = Runnable {
        if (!scheduled) return@Runnable
        handler.postDelayed(tick, INTERVAL_MS)
        executor.execute {
            val listed = fetch()
            if (listed.isEmpty()) return@execute
            val fastest = time(pick(listed))
            if (fastest.isEmpty()) return@execute
            AndroidUtilities.runOnUIThread { apply(fastest) }
        }
    }

    @JvmStatic
    fun init() {
        if (XgConfig.FREE_PROXIES.value) start()
    }

    @JvmStatic
    fun setEnabled(on: Boolean) {
        if (on) start() else stop()
    }

    private fun start() {
        if (scheduled) return
        scheduled = true
        handler.postDelayed(tick, FIRST_DELAY_MS)
    }

    private fun stop() {
        scheduled = false
        handler.removeCallbacks(tick)
    }

    private fun fetch(): List<ProxySettings> {
        for (feed in FEEDS) {
            try {
                val conn = URL(feed).openConnection() as HttpURLConnection
                conn.connectTimeout = FETCH_MS
                conn.readTimeout = FETCH_MS
                conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                if (conn.responseCode != 200) {
                    conn.disconnect()
                    continue
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val parsed = parse(text)
                if (parsed.isNotEmpty()) return parsed
            } catch (e: Throwable) {
                FileLog.e(e)
            }
        }
        return emptyList()
    }

    private fun parse(text: String): List<ProxySettings> {
        val out = LinkedHashSet<ProxySettings>()
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val link = LINK.matcher(trimmed)
            if (link.find()) {
                var url = link.group()
                if (!url.startsWith("tg://") && !url.startsWith("http")) url = "https://$url"
                try {
                    val settings = ProxySettings.fromUri(Uri.parse(url))
                    if (settings != null && settings.isValid()) out.add(settings)
                } catch (_: Throwable) {}
                continue
            }
            val raw = RAW.matcher(trimmed)
            if (raw.matches()) {
                val secret = raw.group(3)
                val settings = ProxySettings.builder()
                    .setAddress(raw.group(1).lowercase(Locale.ROOT))
                    .setPort(raw.group(2).toInt())
                    .setSecret(secret)
                    .setType(if (secret.isEmpty()) ProxySettings.Type.SOCKS5 else ProxySettings.Type.MTPROTO)
                    .build()
                if (settings.isValid()) out.add(settings)
            }
        }
        return out.toList()
    }

    /** At most MAX_TIMED of listed, at random when there are more, so each try reaches different ones. */
    private fun pick(listed: List<ProxySettings>): List<ProxySettings> {
        if (listed.size <= MAX_TIMED) return listed
        val shuffled = listed.toMutableList()
        Collections.shuffle(shuffled)
        return shuffled.subList(0, MAX_TIMED).toList()
    }

    /** The KEEP proxies that connected fastest, fastest first. None when none connected in time. */
    private fun time(candidates: List<ProxySettings>): List<ProxySettings> {
        if (candidates.isEmpty()) return emptyList()
        val pool = Executors.newFixedThreadPool(minOf(PING_THREADS, candidates.size)) { r ->
            Thread(r, "xgram-free-proxy-ping").apply { isDaemon = true }
        }
        val answered = ArrayList<Pair<ProxySettings, Long>>()
        try {
            val callables = candidates.map { s ->
                Callable<Pair<ProxySettings, Long>?> {
                    val socket = Socket()
                    val start = SystemClock.uptimeMillis()
                    try {
                        socket.connect(InetSocketAddress(s.address, s.port), PING_MS)
                        Pair(s, SystemClock.uptimeMillis() - start)
                    } catch (_: Throwable) {
                        null
                    } finally {
                        try { socket.close() } catch (_: Throwable) {}
                    }
                }
            }
            for (future in pool.invokeAll(callables, PING_BUDGET_MS, TimeUnit.MILLISECONDS)) {
                if (future.isCancelled) continue
                try {
                    future.get()?.let { answered.add(it) }
                } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
        } finally {
            pool.shutdownNow()
        }
        answered.sortBy { it.second }
        return answered.take(KEEP).map { it.first }
    }

    /** Keeps the fastest free proxies in Telegram's list. Never turns the proxy connection on —
     *  it only re-routes when the person is already connected to a free proxy this helper added,
     *  so a faster one can replace it. Anything picked by the person stays untouched. */
    private fun apply(fastest: List<ProxySettings>) {
        val own = ApplicationLoader.applicationContext.getSharedPreferences(OWN_PREFS, Context.MODE_PRIVATE)
        val links = fastest.map { it.getLink() }.toSet()
        val previous = own.getStringSet(OWN_KEY, emptySet()) ?: emptySet()
        val current = SharedConfig.currentProxy
        val currentLink = current?.settings?.getLink()
        for (link in previous) {
            if (link in links) continue
            val info = SharedConfig.proxyList.firstOrNull { it.settings.getLink() == link } ?: continue
            if (info === current) continue
            SharedConfig.deleteProxy(info)
        }
        val existing = SharedConfig.proxyList.mapTo(HashSet()) { it.settings.getLink() }
        for (settings in fastest) {
            if (settings.getLink() in existing) continue
            SharedConfig.addProxy(SharedConfig.ProxyInfo(settings))
        }
        own.edit().putStringSet(OWN_KEY, links).apply()

        // Re-routing requires the connection to already be on AND routed through one of ours.
        // If the person never enabled the proxy — or turned it off — nothing is connected here.
        val enabled = MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled", false)
        if (!enabled || currentLink == null || currentLink !in previous) return
        val target = SharedConfig.proxyList.firstOrNull { it.settings.getLink() == links.firstOrNull() } ?: return
        if (target === current) return
        val editor = MessagesController.getGlobalMainSettings().edit()
        target.settings.toSharedPreferences(editor)
        editor.commit()
        SharedConfig.currentProxy = target
        ConnectionsManager.setProxySettings(true, target.settings)
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
    }
}
