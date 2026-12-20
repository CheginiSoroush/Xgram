package com.xgram.helpers.plugins.ui

import android.os.Handler
import android.os.Looper
import com.xgram.helpers.plugins.EngineDispatch
import com.xgram.helpers.plugins.PluginSession
import com.xgram.core.plugins.PluginWire
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.ApplicationLoader
import org.telegram.ui.LaunchActivity
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Host for `xg.web` (rust: `web.rs`): one-off browser pages and persistent plugin tabs.
 *
 * Handles the six `uiWeb*` ops the engine calls, owns the webview registries (ui thread only),
 * and persists tab metadata per install so tabs survive engine restarts. The message bridge is
 * a URL-channel: the injected bridge script posts `xgbridge://post?d=…` with a per-view token,
 * [PluginWebViewActivity] intercepts it in `shouldOverrideUrlLoading` (no `addJavascriptInterface`
 * anywhere, doc §7). Plugin → page messages ride `evaluateJavascript` as `xgWebMessage` DOM events.
 */
object PluginWeb {

    /** keep in sync with rust `web::WEB_SLOT_MESSAGE` */
    const val WEB_SLOT_MESSAGE = 1

    /** one webview per plugin is the engine's quota; the host mirrors it so timers cannot stack pages */
    private const val MAX_OPEN_VIEWS_PER_SESSION = 1

    private val mainHandler = Handler(Looper.getMainLooper())

    // ui thread only
    private val openViews = HashMap<PluginSession, PluginWebViewActivity>()
    private val openTabViews = HashMap<PluginSession, HashMap<Long, PluginWebViewActivity>>()
    /** numeric tab id -> the register options the engine sent, kept while the session lives */
    private val tabs = HashMap<PluginSession, HashMap<Long, JSONObject>>()

    /** thread-safe mirror of the open view handles per session (written on the ui thread),
        so webPostMessage can answer not-found off-thread instead of holding the plugin
        thread on a latch for up to 3s per call */
    private val openHandles = ConcurrentHashMap<PluginSession, MutableSet<Long>>()

    private fun mirrorAdd(session: PluginSession, handle: Long) {
        openHandles.getOrPut(session) { ConcurrentHashMap.newKeySet() }.add(handle)
    }

    private fun mirrorDrop(session: PluginSession, handle: Long) {
        openHandles[session]?.remove(handle)
    }

    /** tab metadata files: one per install id, written off the ui thread, read nowhere at runtime (v1) */
    private val persistExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "xg-webtabs").apply { isDaemon = true } }
    private val persisting = AtomicBoolean(false)

    /** plugin thread; hops to the ui thread for the registry and the fragment */
    fun webOpen(session: PluginSession, handle: Long, optionsJson: String): String? {
        val options = parseOptions(optionsJson) ?: return PluginWire.encodePluginError("invalid-argument", "webOpen: malformed options")
        val activity = PluginWebViewActivity(session, handle, options.optString("url"), options.optString("title"), options, isTab = false)
        mainHandler.post {
            if (openViews.containsKey(session)) return@post
            val current = LaunchActivity.getSafeLastFragment() ?: return@post
            openViews[session] = activity
            // a refused or failed present must free the quota slot again, or the next webOpen stalls
            val presented = try {
                current.presentFragment(activity)
            } catch (t: Throwable) {
                openViews.remove(session)
                com.xgram.helpers.plugins.PluginLog.HOST.e("web", "webOpen: presentFragment threw", t)
                return@post
            }
            if (!presented) {
                openViews.remove(session)
                com.xgram.helpers.plugins.PluginLog.HOST.e("web", "webOpen: presentFragment refused the fragment")
            } else {
                mirrorAdd(session, handle)
            }
        }
        return null
    }

    fun webClose(session: PluginSession, handle: Long): String? {
        mainHandler.post {
            val activity = openViews.remove(session)
            if (activity != null && activity.handleId == handle) {
                mirrorDrop(session, handle)
                activity.removeSelfFromStack()
            }
        }
        return null
    }

    fun webRegisterTab(session: PluginSession, tabId: Long, optionsJson: String): String? {
        val options = parseOptions(optionsJson) ?: return PluginWire.encodePluginError("invalid-argument", "webRegisterTab: malformed options")
        val key = options.optString("tabKey")
        if (key.isEmpty()) return PluginWire.encodePluginError("invalid-argument", "webRegisterTab: missing tabKey")
        mainHandler.post {
            tabs.getOrPut(session) { HashMap() }[tabId] = options
            persistTabs(session)
        }
        return null
    }

    fun webUnregisterTab(session: PluginSession, tabId: Long): String? {
        mainHandler.post {
            tabs[session]?.remove(tabId)
            openTabViews[session]?.remove(tabId)?.let { it.removeSelfFromStack() }
            persistTabs(session)
        }
        return null
    }

    fun webOpenTab(session: PluginSession, tabId: Long): String? {
        mainHandler.post {
            val spec = tabs[session]?.get(tabId)
            if (spec != null) {
                val activity = PluginWebViewActivity(session, tabId, spec.optString("url"), spec.optString("title"), spec, isTab = true)
                openTabViews.getOrPut(session) { HashMap() }[tabId] = activity
                mirrorAdd(session, tabId)
                LaunchActivity.getSafeLastFragment()?.presentFragment(activity)
            }
        }
        return null
    }

    /** the webview must be alive: a quick ui-thread round trip answers not-found otherwise */
    fun webPostMessage(session: PluginSession, handle: Long, json: String): String? {
        // fast path: a handle that this session never had open (or has since closed) never earns
        // a ui round trip, so dead-handle floods cannot hold the plugin thread on the latch.
        // A session with no mirror yet may simply not have had its webOpen runnable run - take
        // the latch there, so webOpen();webPostMessage() back-to-back still delivers.
        val handles = openHandles[session]
        if (handles != null && !handles.contains(handle)) {
            return PluginWire.encodePluginError("not-found", "webPostMessage: that web view is not open")
        }
        val latch = java.util.concurrent.CountDownLatch(1)
        val found = arrayOf<String?>(null)
        mainHandler.post {
            val activity = openViews[session]?.takeIf { it.handleId == handle }
                ?: openTabViews[session]?.get(handle)
            found[0] = if (activity != null) {
                activity.postMessage(json)
                null
            } else {
                PluginWire.encodePluginError("not-found", "webPostMessage: that web view is not open")
            }
            latch.countDown()
        }
        if (!latch.await(3, java.util.concurrent.TimeUnit.SECONDS)) {
            return PluginWire.encodePluginError("timed-out", "webPostMessage: the ui thread did not answer in 3s")
        }
        return found[0]
    }

    /** [PluginWebViewActivity] destroyed: retire the registry entry; views also settle `closed` */
    fun onViewClosed(session: PluginSession, handle: Long, isTab: Boolean) {
        mainHandler.post {
            if (isTab) {
                // a tab survives its webview: the metadata stays, only the live view retires
                openTabViews[session]?.remove(handle)
            } else {
                openViews.remove(session)
            }
            mirrorDrop(session, handle)
        }
        if (isTab) return
        EngineDispatch.scheduler.postRunnable {
            if (!session.isCurrent()) return@postRunnable
            session.engine.uiPageClosed(handle)
        }
    }

    /** [PluginWebViewActivity] got a bridge post from the page: parse, then dispatch on the plugin queue */
    fun onBridgeMessage(session: PluginSession, handle: Long, payload: String) {
        EngineDispatch.scheduler.postRunnable {
            if (!session.isCurrent()) return@postRunnable
            session.engine.uiEvent(handle, WEB_SLOT_MESSAGE, payload)
        }
    }

    /** the engine is going away: retire everything this session owned */
    fun detach(session: PluginSession) {
        mainHandler.post {
            val oneOff = openViews.remove(session)
            oneOff?.removeSelfFromStack()
            openTabViews.remove(session)?.values?.forEach { it.removeSelfFromStack() }
            tabs.remove(session)
            openHandles.remove(session)
        }
    }

    /** a registered persistent tab as the host ui sees it (C.2 strip) */
    data class LiveTab(
        val session: PluginSession,
        val tabId: Long,
        val tabKey: String,
        val title: String,
        val url: String,
        /** the serialized `scope` the engine stored, or null when the plugin left it unset */
        val scope: String?,
    )

    /**
     * snapshot of every registered tab across live sessions (ui thread; the engine re-registers
     * on each boot, so this is the authoritative view for the host tab strip)
     */
    fun liveTabs(): List<LiveTab> {
        if (Looper.myLooper() != Looper.getMainLooper()) return emptyList()
        val out = ArrayList<LiveTab>()
        for ((session, specs) in tabs) {
            for ((tabId, spec) in specs) {
                out.add(
                    LiveTab(
                        session = session,
                        tabId = tabId,
                        tabKey = spec.optString("tabKey"),
                        title = spec.optString("title"),
                        url = spec.optString("url"),
                        scope = spec.optString("scope").takeIf { it.isNotEmpty() },
                    )
                )
            }
        }
        return out
    }

    /** host ui open path: finds the live session owning this plugin tab and opens it bridged */
    fun openTabByKey(installId: String, tabKey: String) {
        mainHandler.post {
            val sessionHit = tabs.entries.asSequence()
                .firstOrNull { it.key.plugin.id == installId }
            if (sessionHit != null) {
                val session = sessionHit.key
                val entry = sessionHit.value.entries.asSequence()
                    .firstOrNull { it.value.optString("tabKey") == tabKey }
                if (entry != null) {
                    val tabId = entry.key
                    val spec = entry.value
                    val activity = PluginWebViewActivity(session, tabId, spec.optString("url"), spec.optString("title"), spec, isTab = true)
                    openTabViews.getOrPut(session) { HashMap() }[tabId] = activity
                    LaunchActivity.getSafeLastFragment()?.presentFragment(activity)
                }
            }
        }
    }

    /** the plugin was uninstalled: its persisted tabs die with it */
    fun wipeTabs(installId: String) {
        persistExecutor.execute { tabsFile(installId).delete() }
    }

    private fun tabsFile(installId: String): File =
        File(ApplicationLoader.applicationContext.filesDir, "xgram_plugin_web").apply { mkdirs() }
            .let { File(it, "tabs_$installId.json") }

    /** write-through: the engine re-registers on restart, so this file only serves future host ui */
    private fun persistTabs(session: PluginSession) {
        val specs = tabs[session] ?: return
        val installId = session.plugin.id
        val snapshot = JSONArray().apply {
            for ((_, spec) in specs) {
                put(
                    JSONObject().apply {
                        put("tabKey", spec.optString("tabKey"))
                        put("title", spec.optString("title"))
                        put("url", spec.optString("url"))
                        if (spec.has("icon")) put("icon", spec.opt("icon"))
                        if (spec.has("scope")) put("scope", spec.opt("scope"))
                    }
                )
            }
        }
        persisting.set(true)
        persistExecutor.execute {
            try {
                val file = tabsFile(installId)
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(snapshot.toString())
                if (!tmp.renameTo(file)) {
                    file.writeText(snapshot.toString())
                    tmp.delete()
                }
            } catch (e: Exception) {
                com.xgram.helpers.plugins.PluginLog.HOST.e("webtabs", "persist failed for $installId", e)
            } finally {
                persisting.set(false)
            }
        }
    }

    private fun parseOptions(optionsJson: String): JSONObject? = try {
        JSONObject(optionsJson)
    } catch (_: Exception) {
        null
    }
}
