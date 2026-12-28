package com.xgram.helpers.proxy

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import com.xgram.XgConfig
import com.xgram.helpers.Http
import com.xgram.helpers.proxy.v2ray.V2RayLinks
import com.xgram.helpers.proxy.v2ray.V2RayServer
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.utils.proxy.ProxySettings
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Collections
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

object ProxySubscriptionsHelper {

    private const val INTERVAL_MS = 4 * 60 * 60 * 1000L
    private const val FIRST_DELAY_MS = 45_000L
    private const val FETCH_MS = 10_000
    private const val FETCH_THREADS = 6
    private const val FETCH_BUDGET_MS = 45_000L
    private const val CYCLE_MS = 110_000L
    private const val MAX_FEED_BYTES = 3_000_000
    private const val MAX_LINK = 8192
    private const val V2_PARSE_CAP = 900
    private const val MT_CANDIDATES = 200
    private const val V2_CANDIDATES = 200
    private const val TCP_MS = 2500
    private const val TCP_THREADS = 12
    private const val TCP_BUDGET_MS = 12_000L
    private const val MT_TCP_KEEP = 80
    private const val MT_CHECK_BUDGET_MS = 20_000L
    private const val MT_CHECK_WAVE = 20
    private const val MT_KEEP = 40
    private const val MT_FALLBACK_MIN = 5
    private const val V2_TCP_KEEP = 40
    private const val V2_PROBE_WAVE = 20
    private const val V2_PROBE_THREADS = 6
    private const val V2_PROBE_BUDGET_MS = 25_000L
    private const val V2_PROBE_OK_MIN = 8
    private const val V2_FILL_MIN = 10
    private const val V2_FILL_MAX = 20
    private const val V2_KEEP = 40

    private class Feed(val primary: String, val mirrors: List<String> = emptyList())

    // raw.githubusercontent.com and the main jsdelivr domain are filtered in some regions
    // (notably Iran), so every feed carries fallbacks on the other official jsdelivr CDNs
    // (fastly, gcore) that serve the same file.
    private fun feed(repo: String, branch: String, path: String): Feed = Feed(
        "https://raw.githubusercontent.com/$repo/$branch/$path",
        listOf("cdn", "fastly", "gcore").map { cdn -> "https://$cdn.jsdelivr.net/gh/$repo@$branch/$path" },
    )

    private val FEEDS = listOf(
        feed("tgmtproxy/telegram-mtproto-proxy-list", "main", "proxies.txt"),
        feed("SoliSpirit/mtproto", "master", "all_proxies.txt"),
        feed("ALIILAPRO/MTProtoProxy", "main", "mtproto.txt"),
        feed("mahdibland/V2RayAggregator", "master", "sub/sub_merge.txt"),
        feed("MatinGhanbari/v2ray-configs", "main", "subscriptions/v2ray/all_sub.txt"),
        feed("pashadolf/Eternal-Sub", "main", "gemini-sub.txt"),
        feed("V2HUBIR/V2HUBIR-Free-V2Ray-Configs-free-Sub", "main", "sub.txt"),
    )

    private val V2_SCHEMES = arrayOf("vmess://", "vless://", "trojan://", "ss://")

    private val MT_LINK = Pattern.compile(
        "(?:(?:https?:)?//)?(?:www\\.)?(?:t\\.me|telegram\\.me|telegram\\.dog)/proxy\\?[A-Za-z0-9._~%+/=&-]+|tg://proxy\\?[A-Za-z0-9._~%+/=&-]+",
        Pattern.CASE_INSENSITIVE,
    )
    private val MT_RAW = Pattern.compile("^\\[?([A-Za-z0-9.\\-]+)\\]?:(\\d{1,5})@([A-Za-z0-9_+/=\\-]{16,})\\s*$")

    class Entry(val mt: Boolean, val link: String, val name: String, val ms: Int)

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "xgram-proxy-subs").apply { isDaemon = true } }
    @Volatile
    private var scheduled = false
    @Volatile
    private var running = false
    @Volatile
    var updateListener: (() -> Unit)? = null

    @JvmStatic
    fun init() {
        if (XgConfig.PROXY_SUBSCRIPTIONS.value) start()
    }

    @JvmStatic
    fun setEnabled(on: Boolean) {
        if (on) start() else stop()
    }

    private fun start() {
        if (scheduled) return
        scheduled = true
        val last = lastUpdate()
        val age = System.currentTimeMillis() - last
        val delay = if (last <= 0L || age >= INTERVAL_MS) FIRST_DELAY_MS else INTERVAL_MS - age
        handler.postDelayed(tick, delay)
    }

    private fun stop() {
        scheduled = false
        handler.removeCallbacks(tick)
    }

    private val tick: Runnable = Runnable {
        if (!scheduled) return@Runnable
        handler.postDelayed(tick, INTERVAL_MS)
        executor.execute { cycle(false) }
    }

    @JvmStatic
    fun isBusy(): Boolean = running

    @JvmStatic
    fun refreshNow(): Boolean {
        if (running) return false
        executor.execute { cycle(true) }
        return true
    }

    fun lastUpdate(): Long = try {
        JSONObject(XgConfig.PROXY_SUB_DATA.value).optLong("t")
    } catch (_: Throwable) {
        0L
    }

    fun entries(): List<Entry> = try {
        val array = JSONObject(XgConfig.PROXY_SUB_DATA.value).optJSONArray("i") ?: return emptyList()
        val out = ArrayList<Entry>(array.length())
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            val link = item.optString("l")
            if (link.isEmpty()) continue
            out.add(Entry(item.optInt("m") == 1, link, item.optString("n"), item.optInt("p")))
        }
        out
    } catch (_: Throwable) {
        emptyList()
    }

    private fun store(list: List<Entry>) {
        val array = JSONArray()
        for (entry in list) {
            array.put(
                JSONObject()
                    .put("m", if (entry.mt) 1 else 0)
                    .put("l", entry.link)
                    .put("n", entry.name)
                    .put("p", entry.ms)
            )
        }
        XgConfig.PROXY_SUB_DATA.value = JSONObject().put("t", System.currentTimeMillis()).put("i", array).toString()
    }

    /** Flags the last attempt as fruitless while keeping whatever was listed before. */
    private fun markFailed() {
        try {
            val data = JSONObject(XgConfig.PROXY_SUB_DATA.value)
            val array = data.optJSONArray("i") ?: return
            XgConfig.PROXY_SUB_DATA.value = JSONObject()
                .put("t", data.optLong("t"))
                .put("f", 1)
                .put("i", array)
                .toString()
        } catch (_: Throwable) {
        }
    }

    fun lastFailed(): Boolean = try {
        JSONObject(XgConfig.PROXY_SUB_DATA.value).optInt("f") == 1
    } catch (_: Throwable) {
        false
    }

    private fun cycle(manual: Boolean) {
        if (running) return
        running = true
        try {
            val deadline = SystemClock.elapsedRealtime() + CYCLE_MS
            val mt = LinkedHashMap<String, ProxySettings>(512)
            val v2 = LinkedHashMap<String, V2RayServer>(512)
            for (text in fetchAll(feeds())) {
                collect(text, mt, v2)
            }
            val list = rankMt(mt.values, deadline) + rankV2(v2.values.filter { !it.allowInsecure }, deadline)
            if (list.isNotEmpty()) store(list) else markFailed()
        } catch (t: Throwable) {
            FileLog.e(t)
        } finally {
            running = false
            AndroidUtilities.runOnUIThread { updateListener?.invoke() }
        }
    }

    private fun feeds(): List<Feed> {
        val custom = XgConfig.PROXY_SUB_FEEDS.value
            .lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .map { Feed(it) }
            .toList()
        return (FEEDS + custom).distinctBy { it.primary }
    }

    // All feeds download in parallel; each one falls back to its CDN mirror
    // when the primary host is unreachable, so a filtered host no longer
    // serializes the whole fetch phase behind long timeouts.
    private fun fetchAll(list: List<Feed>): List<String> =
        mapParallel(list, FETCH_THREADS, FETCH_BUDGET_MS) { feed -> fetch(feed) }.filterNotNull()

    private fun fetch(feed: Feed): String? {
        fetchOne(feed.primary)?.let { return it }
        for (mirror in feed.mirrors) {
            fetchOne(mirror)?.let { return it }
        }
        return null
    }

    private fun fetchOne(url: String): String? = try {
        val response = Http.request(url = url, connectTimeout = FETCH_MS, readTimeout = FETCH_MS)
        if (response.code == 200 && response.body.isNotEmpty() && response.body.length <= MAX_FEED_BYTES) response.body else null
    } catch (t: Throwable) {
        FileLog.e(t)
        null
    }

    private fun decode(text: String): String {
        if (text.contains("://")) return text
        val trimmed = text.trim()
        if (trimmed.length < 64) return text
        for (flags in intArrayOf(Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING, Base64.DEFAULT)) {
            try {
                val decoded = String(Base64.decode(trimmed, flags), Charsets.UTF_8)
                if (decoded.contains("://")) return decoded
            } catch (_: Throwable) {
            }
        }
        return text
    }

    private fun collect(text: String, mt: LinkedHashMap<String, ProxySettings>, v2: LinkedHashMap<String, V2RayServer>) {
        for (raw in decode(text).lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.length > MAX_LINK) continue
            val mtLink = MT_LINK.matcher(line)
            if (mtLink.find()) {
                var url = mtLink.group()
                if (!url.startsWith("tg://") && !url.startsWith("http")) url = "https://$url"
                val settings = try {
                    ProxySettings.fromUri(Uri.parse(url))
                } catch (_: Throwable) {
                    null
                }
                if (settings != null && settings.isValid() && mt.size < V2_PARSE_CAP) {
                    mt[mtKey(settings)] = settings
                }
                continue
            }
            val rawMatch = MT_RAW.matcher(line)
            if (rawMatch.matches()) {
                val secret = rawMatch.group(3)
                val settings = ProxySettings.builder()
                    .setAddress(rawMatch.group(1).lowercase(Locale.ROOT))
                    .setPort(rawMatch.group(2).toInt())
                    .setSecret(secret)
                    .setType(if (secret.isEmpty()) ProxySettings.Type.SOCKS5 else ProxySettings.Type.MTPROTO)
                    .build()
                if (settings.isValid() && mt.size < V2_PARSE_CAP) {
                    mt[mtKey(settings)] = settings
                }
                continue
            }
            val lower = line.lowercase(Locale.ROOT)
            for (scheme in V2_SCHEMES) {
                val at = lower.indexOf(scheme)
                if (at < 0) continue
                val server = try {
                    // xgram: shared feeds are untrusted — never inherit allowInsecure (TrustAll) from
                    // them; a manual server may keep the flag, a subscription one may not (audit item 3)
                    V2RayLinks.parseAny(line.substring(at))?.copy(allowInsecure = false)
                } catch (_: Throwable) {
                    null
                }
                if (server != null && v2.size < V2_PARSE_CAP) {
                    v2["${server.kind}:${server.host}:${server.port}:${server.secret}"] = server
                }
                break
            }
        }
    }

    private fun mtKey(settings: ProxySettings): String =
        "${settings.address.orEmpty()}:${settings.port}:${settings.secret.orEmpty()}"

    private fun <T> sample(items: Collection<T>, max: Int): List<T> {
        if (items.size <= max) return items.toList()
        val shuffled = items.toMutableList()
        Collections.shuffle(shuffled)
        return shuffled.subList(0, max).toList()
    }

    private fun <T, R> mapParallel(items: List<T>, threads: Int, budgetMs: Long, work: (T) -> R?): List<R> {
        if (items.isEmpty()) return emptyList()
        val pool = Executors.newFixedThreadPool(minOf(threads, items.size)) { r ->
            Thread(r, "xgram-sub-ping").apply { isDaemon = true }
        }
        val out = ArrayList<R>()
        try {
            val callables = items.map { item ->
                Callable<R?> { work(item) }
            }
            for (future in pool.invokeAll(callables, budgetMs, TimeUnit.MILLISECONDS)) {
                if (future.isCancelled) continue
                try {
                    future.get()?.let { out.add(it) }
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        } finally {
            pool.shutdownNow()
        }
        return out
    }

    private fun <T> testBatch(items: List<T>, threads: Int, budgetMs: Long, test: (T) -> Long?): List<Pair<T, Long>> =
        mapParallel(items, threads, budgetMs) { item -> test(item)?.let { item to it } }

    private fun tcpTime(host: String, port: Int): Long? {
        val socket = Socket()
        val start = SystemClock.elapsedRealtime()
        return try {
            socket.connect(InetSocketAddress(host, port), TCP_MS)
            SystemClock.elapsedRealtime() - start
        } catch (_: Throwable) {
            null
        } finally {
            try {
                socket.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun rankMt(candidates: Collection<ProxySettings>, deadline: Long): List<Entry> {
        val reachable = testBatch(
            sample(candidates, MT_CANDIDATES).filter { !it.address.isNullOrEmpty() },
            TCP_THREADS,
            TCP_BUDGET_MS,
        ) { tcpTime(it.address.orEmpty(), it.port) }
            .sortedBy { it.second }
            .take(MT_TCP_KEEP)
        if (reachable.isEmpty()) return emptyList()
        if (SystemClock.elapsedRealtime() >= deadline) {
            return reachable.take(MT_KEEP).map { (settings, ms) -> Entry(true, settings.getLink(), name(settings), ms.toInt()) }
        }
        // Real checks go out in waves so a big list never holds dozens of handshakes open at once.
        val checked = Collections.synchronizedList(ArrayList<Pair<ProxySettings, Long>>())
        var index = 0
        while (index < reachable.size && checked.size < MT_KEEP && SystemClock.elapsedRealtime() < deadline) {
            val end = minOf(index + MT_CHECK_WAVE, reachable.size)
            val latch = CountDownLatch(end - index)
            for (i in index until end) {
                val settings = reachable[i].first
                try {
                    ConnectionsManager.getInstance(UserConfig.selectedAccount).checkProxy(settings) { time ->
                        if (time > 0) checked.add(settings to time)
                        latch.countDown()
                    }
                } catch (t: Throwable) {
                    FileLog.e(t)
                    latch.countDown()
                }
            }
            latch.await(MT_CHECK_BUDGET_MS, TimeUnit.MILLISECONDS)
            index = end
        }
        val real = checked.sortedBy { it.second }.take(MT_KEEP)
        if (real.size >= MT_FALLBACK_MIN) {
            return real.map { (settings, ms) -> Entry(true, settings.getLink(), name(settings), ms.toInt()) }
        }
        return reachable.take(MT_KEEP).map { (settings, ms) -> Entry(true, settings.getLink(), name(settings), ms.toInt()) }
    }

    private fun name(settings: ProxySettings): String = "${settings.address.orEmpty()}:${settings.port}"

    private fun rankV2(candidates: Collection<V2RayServer>, deadline: Long): List<Entry> {
        val tcp = testBatch(sample(candidates, V2_CANDIDATES), TCP_THREADS, TCP_BUDGET_MS) {
            tcpTime(it.host, it.port)
        }.sortedBy { it.second }
        if (tcp.isEmpty()) return emptyList()
        val probed = ArrayList<Pair<V2RayServer, Long>>()
        val probedIndices = HashSet<Int>()
        var index = 0
        while (index < tcp.size && index < V2_TCP_KEEP && probed.size < V2_PROBE_OK_MIN && SystemClock.elapsedRealtime() < deadline) {
            val end = minOf(index + V2_PROBE_WAVE, tcp.size, V2_TCP_KEEP)
            val wave = tcp.subList(index, end)
            if (wave.isEmpty()) break
            probedIndices.addAll(index until end)
            probed.addAll(
                testBatch(wave.map { it.first }, V2_PROBE_THREADS, V2_PROBE_BUDGET_MS) { server ->
                    try {
                        V2RayHelper.test(server)
                    } catch (_: Throwable) {
                        null
                    }
                }
            )
            index = end
            if (end >= tcp.size || end >= V2_TCP_KEEP) break
        }
        val out = ArrayList<Entry>()
        for ((server, ms) in probed.sortedBy { it.second }.take(V2_KEEP)) {
            out.add(Entry(false, V2RayLinks.toLink(server), server.name.ifEmpty { server.host }, ms.toInt()))
        }
        if (out.size < V2_FILL_MIN) {
            for ((idx, pair) in tcp.withIndex()) {
                if (out.size >= V2_FILL_MAX) break
                if (idx in probedIndices) continue
                val server = pair.first
                out.add(Entry(false, V2RayLinks.toLink(server), server.name.ifEmpty { server.host }, pair.second.toInt()))
            }
            out.sortBy { it.ms }
        }
        return out
    }

    private fun disableOtherTunnels(keepV2Ray: Boolean) {
        if (XgConfig.ANTICENSOR_WS_TUNNEL.value) {
            XgConfig.ANTICENSOR_WS_TUNNEL.value = false
            CensorshipHelper.setTunnelEnabled(false)
        }
        if (!keepV2Ray && XgConfig.V2RAY_ENABLED.value) {
            XgConfig.V2RAY_ENABLED.value = false
            V2RayHelper.setEnabled(false)
        }
    }

    @JvmStatic
    fun connectMt(entry: Entry): Boolean {
        val settings = try {
            ProxySettings.fromUri(Uri.parse(entry.link))
        } catch (_: Throwable) {
            null
        } ?: return false
        if (!settings.isValid()) return false
        disableOtherTunnels(keepV2Ray = false)
        Utilities.globalQueue.postRunnable {
            AndroidUtilities.runOnUIThread { applyMt(settings) }
        }
        return true
    }

    private fun applyMt(settings: ProxySettings) {
        try {
            SharedConfig.loadProxyList()
            val link = settings.getLink()
            var info = SharedConfig.proxyList.firstOrNull { it.settings.getLink() == link }
            if (info == null) {
                info = SharedConfig.ProxyInfo(settings)
                SharedConfig.addProxy(info)
            }
            val editor = MessagesController.getGlobalMainSettings().edit()
            editor.putBoolean("proxy_enabled", true)
            settings.toSharedPreferences(editor)
            editor.commit()
            SharedConfig.currentProxy = info
            ConnectionsManager.setProxySettings(true, settings)
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    @JvmStatic
    fun connectV2(entry: Entry): Boolean {
        val server = V2RayLinks.parse(entry.link) ?: return false
        val existing = V2RayHelper.servers().firstOrNull {
            it.kind == server.kind && it.host == server.host && it.port == server.port && it.secret == server.secret
        }
        val id = existing?.id ?: run {
            if (!V2RayHelper.add(server)) return false
            server.id
        }
        disableOtherTunnels(keepV2Ray = true)
        V2RayHelper.setActive(id)
        // Always: the toggle-on path starts the server when it is down and reapplies the
        // connection routing, so a second connect never leaves a stale or dead tunnel.
        XgConfig.V2RAY_ENABLED.value = true
        V2RayHelper.setEnabled(true)
        return true
    }
}
