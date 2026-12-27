package com.xgram.helpers.plugins

import android.content.Context
import android.os.SystemClock
import com.xgram.XgConfig
import com.xgram.core.plugins.FsQuota
import com.xgram.core.plugins.GrantCatalog
import com.xgram.core.plugins.GrantValidator
import com.xgram.core.plugins.PluginAsset
import com.xgram.core.plugins.PluginAssetsException
import com.xgram.core.plugins.PluginAssetsParser
import com.xgram.core.plugins.PluginInstalls
import com.xgram.core.plugins.PluginManifest
import com.xgram.core.plugins.PluginManifestParser
import com.xgram.core.plugins.PluginPermissions
import com.xgram.core.plugins.PluginOrigin
import com.xgram.core.plugins.TlTables
import com.xgram.helpers.LocaleHelper
import com.xgram.helpers.ShortcutHelper
import com.xgram.helpers.plugins.io.PluginAssetFiles
import com.xgram.helpers.plugins.io.PluginBlobs
import com.xgram.helpers.plugins.io.PluginFetch
import com.xgram.helpers.plugins.io.PluginFs
import com.xgram.helpers.plugins.io.PluginLocalStorage
import com.xgram.helpers.plugins.io.PluginSqlite
import com.xgram.helpers.plugins.io.PluginPaths
import com.xgram.helpers.plugins.io.PluginTransfers
import com.xgram.helpers.plugins.platform.PluginJvm
import com.xgram.helpers.plugins.platform.PluginNotifications
import com.xgram.helpers.plugins.platform.PluginPlatform
import com.xgram.helpers.plugins.platform.PluginXposed
import com.xgram.helpers.plugins.telegram.PluginAccounts
import com.xgram.helpers.plugins.telegram.PluginMedia
import com.xgram.helpers.plugins.telegram.PluginOptimisticSend
import com.xgram.helpers.plugins.telegram.PluginRpc
import com.xgram.helpers.plugins.telegram.PluginSends
import com.xgram.helpers.plugins.telegram.PluginMessageFilters
import com.xgram.helpers.plugins.telegram.PluginTextEntities
import com.xgram.helpers.plugins.telegram.PluginTranslation
import com.xgram.helpers.plugins.telegram.PluginUpdates
import com.xgram.helpers.plugins.tl.TlReflect
import com.xgram.helpers.plugins.ui.PluginActions
import com.xgram.helpers.plugins.ui.PluginAppVisibility
import com.xgram.helpers.plugins.ui.PluginCanvas
import com.xgram.helpers.plugins.ui.PluginWeb
import com.xgram.helpers.plugins.ui.PluginFilePicker
import com.xgram.helpers.plugins.ui.PluginChatHistory
import com.xgram.helpers.plugins.ui.PluginDialogEntries
import com.xgram.helpers.plugins.ui.PluginUi
import com.xgram.helpers.update.UpdateHelper
import com.xgram.ui.settings.PluginTextSheet
import com.xgram.ui.settings.findGrantsBeyond
import com.xgram.ui.settings.sortedGrants
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildVars
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.TLRPC
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.LaunchActivity
import java.io.File
import java.util.IdentityHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Engine ops run on [EngineDispatch.scheduler]; structural list/flag mutations on the ui thread. */
object PluginManager {
    const val SAFE_MODE_ACTION = "com.xgram.action.SAFE_MODE"
    const val PLUGIN_API_VERSION = GrantCatalog.PLUGIN_API
    private const val PLATFORM = "android"

    private const val LOG_BUDGET = 200
    private const val LOG_WINDOW_MS = 10_000L

    @Suppress("DEPRECATION")
    private val appBuild by lazy { UpdateHelper.packageInfo?.versionCode?.toString() ?: "0" }

    private val plugins = mutableListOf<Plugin>()

    /** a minted id is random, so none will be this one; boot sweeps its storage as an orphan */
    private val SCRATCH_ID = "0".repeat(PluginInstalls.ID_LENGTH)

    /**
     * `xg eval --scratch`: every grant, created on demand and never stored or listed. Dispatch reaches
     * it through [getDispatchTargets]. Ui-thread owned
     */
    @Volatile private var scratch: Plugin? = null
    private var unannouncedCrash: Plugin? = null

    // the engine queue reads the order to sort interceptor chains while the ui thread mutates it
    @Volatile
    private var snapshot: List<Plugin> = emptyList()

    /** cache-clear queue readers (boot orphan sweep) cannot touch the ui-thread registry; same projection
     *  pattern as [snapshot], extended to install ids — republished on every id-changing mutation */
    @Volatile
    private var installIds: Set<String> = emptySet()

    private val guard = BootGuard()

    val safeMode: Boolean get() = guard.safeMode

    val safeModeReason: BootGuard.Reason? get() = guard.reason

    private var booted = false
    private var lateLoaded = false

    /** a store load has been started (the boot preload, or the engine-off sync path), so a second call waits instead of reading again */
    private var loaded = false

    /** a load result was applied on the ui thread; only the ui thread writes it, so a plain volatile read is enough */
    @Volatile
    private var preloaded = false

    /** counted when the boot preload hands over its load result; a ui thread waits at most [BootCohort.EARLY_BUDGET_MILLIS] on it */
    private val preloadLatch = CountDownLatch(1)

    /** counted when the early boot pass finishes, so update processing starts after the registrations */
    private val bootPassLatch = CountDownLatch(1)

    /** the boot preload hands its load result here; the ui thread takes and applies it exactly once */
    private var handedOff: PluginStore.Loaded? = null

    private var hosting = false

    /** read first by every stock hook, so a disabled engine costs one volatile read */
    @Volatile
    var anyRunning = false
        private set

    fun refreshAnyRunning() {
        anyRunning = snapshot.any { it.session != null } || scratch?.session != null
    }

    // the plugins page and an info page can be mounted at once, and the revealed fragment resumes before the other pauses
    private val changeListeners = CopyOnWriteArrayList<() -> Unit>()

    fun init(context: Context) {
        if (!isEngineEnabled()) return
        startHosting(context)
    }

    /** with the engine off, registers no observers and reads no plugin directory on the calling thread */
    private fun startHosting(context: Context) {
        if (hosting) return
        hosting = true
        PluginAppVisibility.watch(context)
        PluginAccounts.watch()
        watchLanguage()
        PluginBlobs.scheduleSweep()
        PluginTransfers.scheduleSweep()
        preloadAsync()
        PluginDevServer.sync(context)
    }

    /** the plugins page needs this with the engine disabled too */
    fun ensureLoaded() {
        val waiting: Boolean
        synchronized(this) {
            if (preloaded) return
            waiting = loaded
            // a load has been started, so a second call waits instead of reading again
            loaded = true
        }
        if (waiting) {
            // the boot preload has not applied yet: wait within the budget, then run with what is applied.
            // not under the monitor above, or the preload could not hand its result over to count the latch
            takePreloadResult(SystemClock.uptimeMillis() + BootCohort.EARLY_BUDGET_MILLIS)
                ?.let { applyLoad(it, postPass = true) }
            return
        }
        // the engine is off and no preload was started: the old synchronous read, since nothing will start from it
        applyLoad(PluginStore.load(), postPass = false)
    }

    /**
     * The old boot read and reconciled every stored plugin on the ui thread inside [startHosting]. The read
     * now runs on [Utilities.globalQueue]; the result is handed to the ui thread, which applies it and posts
     * the early pass, and the orphan sweep runs on [Utilities.cacheClearQueue] like the other boot sweeps.
     */
    private fun preloadAsync() {
        synchronized(this) {
            if (loaded) return
            loaded = true
        }
        Utilities.globalQueue.postRunnable {
            // PluginStore.load reads and reconciles every stored plugin: background only
            val stored = PluginStore.load()
            synchronized(this) { handedOff = stored }
            preloadLatch.countDown()
            // if no one took the result within the boot budget, applying it here still registers the plugins
            AndroidUtilities.runOnUIThread { applyHandedOffLoad() }
        }
    }

    /** ui thread: applies the handed-off load result exactly once, then registers what boots early */
    private fun applyHandedOffLoad() {
        val stored = synchronized(this) { handedOff.also { handedOff = null } } ?: return
        applyLoad(stored, postPass = true)
    }

    /** ui thread: waits for the boot preload to hand over its result within the boot budget; null on timeout */
    private fun takePreloadResult(deadline: Long): PluginStore.Loaded? {
        val wait = deadline - SystemClock.uptimeMillis()
        if (wait > 0 && !preloadLatch.await(wait, TimeUnit.MILLISECONDS)) return null
        return synchronized(this) { handedOff.also { handedOff = null } }
    }

    /** ui thread: applies a store load. `postPass` is true for the boot preload's result, whose pass follows the apply */
    private fun applyLoad(stored: PluginStore.Loaded, postPass: Boolean) {
        PluginStore.applyLoaded(stored)
        plugins.addAll(stored.plugins.orEmpty())
        PluginStore.persist(plugins)
        republishOrder()
        preloaded = true
        notifyChanged()
        // the sweep re-reads the published install ids at sweep time (see sweepOrphans), so installs that
        // land after this snapshot are protected too; posting it keeps the before-any-plugin-starts guarantee
        if (stored.plugins != null) {
            val live = PluginStore.installIds(plugins)
            Utilities.cacheClearQueue.postRunnable { sweepOrphans(live) }
        }
        if (postPass) {
            EngineDispatch.scheduler.postRunnable {
                try {
                    runPass { it.enabled && BootCohort.bootsEarly(PluginPermissions.parse(it.manifest.grants)) }
                } finally {
                    bootPassLatch.countDown()
                }
            }
        }
    }

    /** boot schedules this on the cache-clear queue with the apply-time `live` snapshot; it only trashes ids outside it */
    private fun sweepOrphans(live: Set<String>) {
        // re-read at sweep time: cache-clear work can queue-jump the sweep by minutes, and an install that
        // landed in between (dev push, user import) publishes its id here before any start can create its
        // dirs — so a fresh id must never be swept by the stale snapshot. A live scratch session keeps its
        // fixed all-zero id, which a minted id can never collide with; without a session it stays sweepable
        val current = live + installIds + (if (scratch != null) setOf(SCRATCH_ID) else emptySet())
        PluginFs.sweepOrphans(current)
        PluginAssetFiles.sweepOrphans(current)
        PluginLocalStorage.sweepOrphans(current)
        PluginSqlite.sweepOrphans(current)
        PluginJvm.sweepOrphans(current)
        PluginPaths.emptyTrash()
        PluginActions.retainInstalls(current)
        PluginTranslation.retainInstalls(current)
        PluginNotifications.sweepOrphans(current)
    }

    fun isEngineEnabled(): Boolean = XgConfig.PLUGINS_ENABLED.value

    fun plugins(): List<Plugin> = snapshot

    /** [plugins], and the scratch plugin last while it runs. For dispatch, never for anything shown */
    fun getDispatchTargets(): List<Plugin> {
        val scratch = scratch?.takeIf { it.session != null } ?: return snapshot
        return snapshot + scratch
    }

    /** `Plugin` has no `equals()` and a reload replaces the instance */
    fun orderIndex(): IdentityHashMap<Plugin, Int> {
        val order = IdentityHashMap<Plugin, Int>()
        snapshot.forEachIndexed { index, plugin -> order[plugin] = index }
        return order
    }

    /**
     * Runs at the end of `ApplicationLoader.postInitApplication`, which every entry point reaches, including
     * push wakeups that feed `processUpdates` without an activity. Blocks up to
     * [BootCohort.EARLY_BUDGET_MILLIS] so update processing waits for registrations.
     */
    fun onAppBoot() {
        if (booted || ApplicationLoader.applicationContext == null) return
        booted = true
        if (!isEngineEnabled()) return
        // xgram: the store is no longer read or listed on the ui thread. Within the budget this thread takes
        // the preload's result, applies it, and waits for the early pass, so update processing still starts
        // after the registrations. A load that outlasts the budget is applied by the preload itself, which
        // posts the pass whenever it lands.
        val deadline = SystemClock.uptimeMillis() + BootCohort.EARLY_BUDGET_MILLIS
        if (!preloaded) takePreloadResult(deadline)?.let { applyLoad(it, postPass = true) }
        if (!preloaded) return
        val wait = deadline - SystemClock.uptimeMillis()
        if (wait > 0) bootPassLatch.await(wait, TimeUnit.MILLISECONDS)
    }

    fun onAppInteractive() {
        if (lateLoaded) return
        lateLoaded = true
        if (!isEngineEnabled()) return
        EngineDispatch.scheduler.postRunnable { runPass { it.enabled } }
    }

    private fun runPass(wanted: (Plugin) -> Boolean) {
        if (!guard.startPass()) {
            PluginLog.HOST.w("manager", "safe mode (${guard.reason}, plugin=${guard.culprit}, exit=${guard.previousExit}); skipping plugins")
            guard.reason?.let { if (it != BootGuard.Reason.FORCED) PluginCrashLog.markReport(it.name, guard.culprit) }
            return
        }
        for (plugin in plugins()) {
            // arming is a durable write
            if (!wanted(plugin) || plugin.running) continue
            watchCrashes()
            guard.guardPlugin(plugin.manifest.name) { start(plugin) }
        }
    }

    private var watchingCrashes = false

    /** plugin queue only */
    private fun watchCrashes() {
        if (watchingCrashes) return
        watchingCrashes = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                guard.recordCrash()
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, e)
        }
        EngineDispatch.scheduler.postRunnable({ guard.survivedWindow() }, BootGuard.CRASH_WINDOW_MILLIS)
    }

    /** plugin queue only; the looper resumes after this returns */
    fun onEngineThreadError(e: Throwable) {
        PluginLog.HOST.e("manager", "uncaught on the plugin thread, stopping every plugin", e)
        if (!guard.enterSafeMode(BootGuard.Reason.HOST_ERROR)) return
        PluginCrashLog.markReport(BootGuard.Reason.HOST_ERROR.name, null)
        for (plugin in plugins()) stop(plugin)
        scratch?.let { stop(it) }
        notifyChanged()
    }

    /** closes rather than restarts: android refuses a background activity start, and no alarm set here would fire in time */
    fun requestSafeMode() {
        guard.armForcedSafeMode()
        Runtime.getRuntime().exit(0)
    }

    fun toggleEngine(): Boolean {
        val enabled = XgConfig.PLUGINS_ENABLED.toggle()
        ApplicationLoader.applicationContext?.let { ShortcutHelper.sync(it) }
        if (enabled) ApplicationLoader.applicationContext?.let { startHosting(it) }
        if (enabled && !safeMode) {
            // xgram: the store may still be preloading in the background, so start from what is applied
            ensureLoaded()
            for (plugin in plugins) if (plugin.enabled) {
                plugin.failure = null
                run(plugin)
            }
        } else {
            for (plugin in plugins) stop(plugin)
            scratch?.let { stop(it) }
        }
        return enabled
    }

    fun setEnabled(plugin: Plugin, enabled: Boolean) {
        plugin.enabled = enabled
        if (enabled) plugin.failure = null
        PluginStore.persist(plugins)
        notifyChanged()
        if (enabled) {
            if (mayRun(plugin)) run(plugin)
            retryUnmet()
        } else {
            stop(plugin)
            stopUnmet()
        }
    }

    /** a plugin that needs another one stops with it: a dependent keeps its reason on the plugin list */
    private fun stopUnmet() {
        for (dependent in plugins()) {
            if (!dependent.running) continue
            val problem = PluginDependencies.unmet(dependent.manifest) ?: continue
            stop(dependent)
            dependent.failure = PluginFailure(PluginFailure.Site.REFUSED, problem)
        }
        notifyChanged()
    }

    /** and starts again once what it needs is back */
    private fun retryUnmet() {
        for (dependent in plugins()) {
            if (dependent.running || !dependent.enabled || dependent.failure?.at != PluginFailure.Site.REFUSED) continue
            if (PluginDependencies.unmet(dependent.manifest) != null) continue
            dependent.failure = null
            if (mayRun(dependent)) run(dependent)
        }
        notifyChanged()
    }

    fun reload(plugin: Plugin) {
        stop(plugin)
        plugin.failure = null
        val source = try {
            plugin.file.readText()
        } catch (e: Exception) {
            fail(plugin, PluginFailure.Site.REFUSED, e.message ?: e.toString())
            return
        }
        val manifest = PluginManifestParser.parseOrNull(source)
        if (manifest == null) {
            fail(plugin, PluginFailure.Site.REFUSED, getString(R.string.XgPluginsErrorNoManifest))
            return
        }
        (badGrants(manifest) ?: badAssets(source))?.let {
            fail(plugin, PluginFailure.Site.REFUSED, it)
            return
        }
        plugin.source = source
        plugin.manifest = manifest
        notifyChanged()
        if (mayRun(plugin)) run(plugin)
    }

    fun findUpdateTarget(manifest: PluginManifest): Plugin? {
        val pluginId = manifest.id ?: return null
        // answered off the ui thread that mutates the list
        return plugins().firstOrNull { it.manifest.id == pluginId }
    }

    /**
     * Reuses the install id of a same-id record that failed to load this boot, to keep its otherwise
     * unreachable storage. Plugins already in the installed list go through [update].
     */
    fun import(source: String, enabled: Boolean = true, dev: Boolean = false, origin: PluginOrigin? = null): ImportResult {
        val manifest = PluginManifestParser.parseOrNull(source)
            ?: return refused(getString(R.string.XgPluginsErrorNoManifest))
        (badGrants(manifest) ?: badAssets(source))?.let { return refused(it) }
        PluginDependencies.unmet(manifest)?.let { return refused(it) }
        val reclaimed = manifest.id?.let { PluginStore.findUnloaded(it) }
        val id = reclaimed?.id ?: PluginInstalls.mintId()
        val target = File(PluginStore.dir, PluginInstalls.fileName(id))
        if (!PluginStore.writeSource(target, source)) {
            return refused(getString(R.string.XgPluginsErrorWrite))
        }
        reclaimed?.let { PluginStore.dropUnloaded(it) }
        val plugin = Plugin(id, target, source, manifest)
            .apply {
                this.enabled = enabled
                this.dev = dev
                this.grants = manifest.grants
                this.origin = origin
            }
        val reversible = reclaimed == null
        plugins.add(plugin)
        PluginStore.persist(plugins)
        republishOrder()
        notifyChanged()
        if (mayRun(plugin)) run(plugin)
        retryUnmet()
        return ImportResult.Installed(plugin, reversible)
    }

    /** every refusal must land on the record: the plugin crash log ships in the full diagnostics report */
    private fun refused(reason: String): ImportResult.Refused {
        PluginLog.HOST.e("manager", "import refused: $reason")
        return ImportResult.Refused(reason)
    }

    private fun refuseUpdate(reason: String): String? {
        PluginLog.HOST.e("manager", "update refused: $reason")
        return reason
    }

    fun update(plugin: Plugin, source: String, dev: Boolean = false, origin: PluginOrigin? = null): String? {
        val manifest = PluginManifestParser.parseOrNull(source)
            ?: return refuseUpdate(getString(R.string.XgPluginsErrorNoManifest))
        (incompatibility(manifest) ?: badAssets(source))?.let { return refuseUpdate(it) }
        if (!PluginStore.writeSource(plugin.file, source)) return refuseUpdate(getString(R.string.XgPluginsErrorWrite))
        plugin.dev = dev
        plugin.grants = manifest.grants
        plugin.origin = origin
        if (dev && !plugin.enabled && plugin.failure?.disables == true) plugin.enabled = true
        reload(plugin)
        PluginStore.persist(plugins)
        return null
    }

    /** main thread. [onReady] runs on the plugin queue with the running scratch session, or null when it did not start */
    fun withScratch(onReady: (PluginSession?) -> Unit) {
        val plugin = scratch ?: createScratch().also { scratch = it }
        plugin.enabled = true
        plugin.failure = null
        run(plugin) { onReady(plugin.session) }
    }

    /** stops the scratch plugin and wipes its storage; [after] runs on the plugin queue */
    fun resetScratch(after: () -> Unit = {}) {
        val plugin = scratch ?: return after()
        stop(plugin) {
            wipeInstall(plugin.id)
            after()
        }
    }

    private fun createScratch(): Plugin {
        val name = "Scratch"
        val grants = GrantCatalog.names.sorted()
        val manifest = PluginManifest(
            name = name,
            author = null,
            declaredId = null,
            version = null,
            description = null,
            localizedDescriptions = emptyMap(),
            icon = null,
            grants = grants,
            pluginApi = PLUGIN_API_VERSION,
            platform = PLATFORM,
            raw = mapOf("name" to listOf(name), "grant" to grants),
        )
        return Plugin(SCRATCH_ID, File(PluginStore.dir, PluginInstalls.fileName(SCRATCH_ID)), "", manifest).apply {
            dev = true
            this.grants = grants
        }
    }

    sealed interface ImportResult {
        /** false when this took over a failed record's id: [remove] would wipe storage that belonged to it */
        class Installed(val plugin: Plugin, val reversible: Boolean) : ImportResult
        class Refused(val reason: String) : ImportResult
    }

    fun remove(plugin: Plugin) {
        plugin.enabled = false
        plugin.failure = null
        // same queue as stop()'s completion, so the wipe is ordered after the engine is gone
        stop(plugin) { wipeInstall(plugin.id) }
        plugin.file.delete()
        plugins.remove(plugin)
        PluginStore.persist(plugins)
        PluginActions.retainInstalls(PluginStore.installIds(plugins))
        PluginTranslation.retainInstalls(PluginStore.installIds(plugins))
        PluginWeb.wipeTabs(plugin.id)
        republishOrder()
        stopUnmet()
        notifyChanged()
    }

    fun setOrder(ordered: List<Plugin>) {
        if (ordered.size != plugins.size || !plugins.containsAll(ordered)) return
        plugins.clear()
        plugins.addAll(ordered)
        PluginStore.persist(plugins)
        republishOrder()
    }

    /** chain order is plugin-list order per `common.d.ts` */
    private fun republishOrder() {
        installIds = PluginStore.installIds(plugins)
        snapshot = plugins.toList()
        PluginRpc.refreshChainOrder()
        PluginSends.refreshOrder()
        PluginUpdates.refreshOrder()
        PluginMessageFilters.refreshOrder()
        PluginTextEntities.refreshOrder()
    }

    /** also the install flow's gate. `@plugin-api` reads like minSdkVersion: a shipped level never breaks */
    @JvmOverloads
    fun incompatibility(manifest: PluginManifest, checkDependencies: Boolean = true): String? {
        val wanted = manifest.pluginApi
        if (wanted != null && wanted > PLUGIN_API_VERSION) {
            return formatString(R.string.XgPluginsErrorApiVersion, wanted, PLUGIN_API_VERSION)
        }
        val platform = manifest.platform
        if (platform != null && !platform.equals(PLATFORM, ignoreCase = true)) {
            return formatString(R.string.XgPluginsErrorPlatform, platform)
        }
        if (checkDependencies) PluginDependencies.unmet(manifest)?.let { return it }
        return badGrants(manifest)
    }

    /**
     * The source is the plugin's to rewrite (`unsafe.fs` reaches the store), so grants run from what
     * the user consented to, never from the file alone.
     */
    private fun unconsentedGrants(plugin: Plugin): String? =
        unreviewedGrants(plugin)?.let { formatString(R.string.XgPluginsErrorUnconsentedGrants, it) }

    private fun unreviewedGrants(plugin: Plugin): String? {
        val consented = plugin.grants
        val beyond = if (consented == null) sortedGrants(plugin.manifest.grants) else findGrantsBeyond(consented, plugin.manifest.grants)
        if (beyond.isEmpty()) return null
        return beyond.joinToString(", ") { (name, scopes) -> if (scopes == null) name else "$name(${scopes.joinToString(",")})" }
    }

    class PendingReview(val plugin: Plugin, val grants: String)

    /** ui thread; plugins whose file asks for more than the user consented to, for example after an update */
    fun pendingReviews(): List<PendingReview> =
        plugins().mapNotNull { plugin -> unreviewedGrants(plugin)?.let { PendingReview(plugin, it) } }

    /** ui thread; the user confirmed the listed grants, so they run from what the file asks for now */
    fun approveReviews(reviews: List<PendingReview>) {
        for (review in reviews) {
            val plugin = review.plugin
            val manifest = runCatching { PluginManifestParser.parseOrNull(plugin.file.readText()) }.getOrNull() ?: plugin.manifest
            plugin.grants = manifest.grants
        }
        PluginStore.persist(plugins)
        for (review in reviews) reload(review.plugin)
    }

    /** an unknown scope is a typo that narrowing would hide. unknown grant names stay ignored */
    private fun badGrants(manifest: PluginManifest): String? {
        val problems = GrantValidator.validateGrants(manifest.grants)
        if (problems.isEmpty()) return null
        return formatString(R.string.XgPluginsErrorBadGrant, problems.joinToString("; "))
    }

    fun badAssets(source: String): String? = try {
        PluginAssetsParser.parse(source)
        null
    } catch (e: PluginAssetsException) {
        formatString(R.string.XgPluginsErrorBadAssets, e.message)
    }

    private val stopping = java.util.IdentityHashMap<Plugin, MutableList<() -> Unit>>()

    private fun run(plugin: Plugin, after: () -> Unit = {}) {
        EngineDispatch.scheduler.postRunnable {
            val pending = stopping[plugin]
            if (pending != null) pending.add { start(plugin); after() }
            else { start(plugin); after() }
        }
    }

    private var warmed = false

    /** plugin queue only */
    private fun warmTlTables() {
        if (warmed) return
        warmed = true
        EngineDispatch.scheduler.postRunnable {
            TlTables.allNames
            TlReflect.prewarm()
        }
    }

    /** plugin queue only */
    private fun start(plugin: Plugin) {
        if (plugin.engine != null) return
        if (!mayRun(plugin)) return
        warmTlTables()
        incompatibility(plugin.manifest)?.let {
            fail(plugin, PluginFailure.Site.REFUSED, it)
            return
        }
        unconsentedGrants(plugin)?.let {
            fail(plugin, PluginFailure.Site.REFUSED, it)
            return
        }
        val session = PluginSession(plugin, QuickJs())
        plugin.session = session
        refreshAnyRunning()
        val budget = LogBudget()
        val timers = TimerThrottle(session)::schedule
        val onHost = EngineDispatch.createHostDispatcher(session::isCurrent)
        val core = object : CoreListener {
            private val faultReported = AtomicBoolean()

            override fun onConsole(level: Int, message: String) {
                logConsole(session, budget, level, message)
                if (level == QuickJs.LEVEL_FAULT && faultReported.compareAndSet(false, true)) {
                    EngineDispatch.onEngine(session) { fail(session, PluginFailure.Site.RUNTIME, message) }
                }
            }

            override fun onTimerSchedule(delayMs: Long) = onHost { timers(delayMs) }
        }
        // rust caches its method ids off `PluginBridge` at `start`
        val jvm = PluginJvm.listenerFor(session)
        val tl = session.tl
        val bridge = PluginBridge(
            core = core,
            rpc = PluginRpc.listenerFor(session),
            sends = PluginSends.listenerFor(session),
            updates = PluginUpdates.listenerFor(session),
            tl = tl,
            account = PluginAccounts.listenerFor(session),
            ui = PluginUi.listenerFor(session),
            platform = PluginPlatform.listenerFor(session.log),
            fetch = PluginFetch.listenerFor(session),
            canvas = PluginCanvas.listenerFor(session),
            notifications = PluginNotifications.listenerFor(session),
            translation = PluginTranslation.listenerFor(session),
            filters = PluginMessageFilters.listenerFor(session),
            textEntities = PluginTextEntities.listenerFor(session),
            jvm = jvm,
            xposed = PluginXposed.listenerFor(session, jvm),
        )
        try {
            val assets = PluginAssetFiles.extract(plugin.id, session.source, PluginAssetsParser.parse(session.source))
            // runs the JNI bridge wiring, which throws when a descriptor does not resolve
            startEngine(session, bridge, assets)
            installInfo(session)
            val code = session.source.substring(0, PluginAssetsParser.findFooter(session.source))
            session.engine.evaluate(code, session.manifest.name)
            notifyChanged()
        } catch (e: Throwable) {
            teardown(session) {
                // before the field is cleared: [fail] reads it to decide the fault is still this plugin's
                fail(session, PluginFailure.Site.LOAD, e.message ?: e.toString())
            }
        }
    }

    private fun installInfo(session: PluginSession) {
        session.engine.installInfo(
            appVersion = BuildVars.BUILD_VERSION_STRING,
            appBuild = appBuild,
            apiVersion = PLUGIN_API_VERSION,
            layer = TLRPC.LAYER,
            languages = getLanguages(),
            header = session.manifest.raw,
        )
    }

    private fun getLanguages(): List<String> =
        LocaleController.getInstance().currentLocaleInfo?.let(LocaleHelper::candidatesFor).orEmpty()
            .map { it.toLanguageTag().lowercase() }

    private var lastLanguages: List<String>? = null
    private var languageWatched = false

    /** `LocaleController` has no language-changed event, but posts `reloadInterface` after applying one */
    private fun watchLanguage() {
        if (languageWatched) return
        languageWatched = true
        AndroidUtilities.runOnUIThread {
            lastLanguages = getLanguages()
            NotificationCenter.getGlobalInstance().addObserver({ _, _, _ ->
                val languages = getLanguages()
                if (languages != lastLanguages) {
                    lastLanguages = languages
                    EngineDispatch.scheduler.postRunnable {
                        for (plugin in getDispatchTargets()) plugin.session?.let(::installInfo)
                    }
                }
            }, NotificationCenter.reloadInterface)
        }
    }

    private fun startEngine(session: PluginSession, bridge: PluginBridge, assets: List<Pair<PluginAsset, String>>) {
        val quota = FsQuota.forGrants(session.manifest.grants)
        val sqliteQuota = FsQuota.forGrants(session.manifest.grants, "sqlite")
        session.engine.start(
            bridge,
            QuickJs.Config(
                spillDir = PluginBlobs.dirFor(session.plugin.id),
                transferDir = PluginTransfers.dirFor(session.plugin.id),
                fsDir = quota?.let { PluginFs.dirFor(session.plugin.id) } ?: "",
                fsQuotaBytes = quota ?: 0,
                fsUnscoped = session.permissions.has("unsafe.fs"),
                installFs = quota != null,
                androidDirs = PluginFs.androidDirs(),
                localStoragePath = PluginLocalStorage.pathFor(session.plugin.id),
                sqlitePath = sqliteQuota?.let { PluginSqlite.pathFor(session.plugin.id) } ?: "",
                sqliteQuotaBytes = sqliteQuota ?: 0,
                installJvm = bridge.jvm != null,
                installXposed = bridge.xposed != null,
                grants = session.permissions,
                assets = assets,
            ),
        )
        // no callback can hear this, the plugin's code not having run yet
        if (!PluginAppVisibility.isForeground) session.engine.appVisibilityChanged(PluginAppVisibility.MODE_BACKGROUND)
    }

    private fun mayRun(plugin: Plugin): Boolean = plugin.enabled && isEngineEnabled() && !safeMode

    private fun failUnload(session: PluginSession, e: Throwable) =
        fail(session, PluginFailure.Site.UNLOAD, e.message ?: e.toString())

    private fun wipeInstall(installId: String) {
        PluginLocalStorage.wipe(installId)
        PluginSqlite.wipe(installId)
        wipeSessionScratch(installId)
        PluginFs.wipe(installId)
        PluginAssetFiles.wipe(installId)
        PluginNotifications.wipe(installId)
        // a class cannot be unloaded, so staged dex outlives the engine
        PluginJvm.wipe(installId)
    }

    /** durable trees ([PluginFs], [PluginJvm], [PluginLocalStorage], [PluginSqlite]) are uninstall's alone */
    private fun wipeSessionScratch(installId: String) {
        PluginBlobs.wipe(installId)
        PluginTransfers.wipe(installId)
        PluginFetch.wipe(installId)
        PluginCanvas.wipe(installId)
    }

    private val CHAIN_OWNERS: List<SessionResource> = listOf(PluginRpc, PluginSends, PluginUpdates)

    private val SESSION_RESOURCES: List<SessionResource> = listOf(
        PluginMedia,
        PluginOptimisticSend,
        PluginUi,
        PluginChatHistory,
        PluginDialogEntries,
        PluginFilePicker,
        PluginFetch,
        PluginActions,
        PluginTranslation,
        PluginMessageFilters,
        PluginTextEntities,
        PluginNotifications,
        PluginCanvas,
        PluginXposed,
        PluginJvm,
    )

    /**
     * Xposed needs the JVM handle table while removing hooks. File cleanup waits for `close()`, which
     * releases rust's spill-file descriptors. [beforeClear] runs while `plugin.engine` is still [engine].
     */
    private fun teardown(session: PluginSession, beforeClear: () -> Unit = {}) {
        session.engine.stopCallbacks()
        // handle table released last: abandoned continuations may still read their own request view
        session.stopDispatching()
        for (owner in CHAIN_OWNERS) owner.detach(session)
        session.tl.releaseAll()
        for (resource in SESSION_RESOURCES) resource.detach(session)
        session.engine.close()
        wipeSessionScratch(session.plugin.id)
        beforeClear()
        session.plugin.session = null
        session.settingsPageId = null
        refreshAnyRunning()
        notifyChanged()
    }

    private fun stop(plugin: Plugin, after: () -> Unit = {}) {
        EngineDispatch.scheduler.postRunnable {
            stopping[plugin]?.let { it.add(after); return@postRunnable }
            val session = plugin.session
            if (session == null) { after(); return@postRunnable }
            stopping[plugin] = arrayListOf(after)
            fun finish() {
                try { teardown(session) }
                finally { stopping.remove(plugin)?.forEach { it() } }
            }
            try {
                session.stopDispatching()
                session.engine.stopCallbacks()
                session.engine.notifyUnload()
            } catch (e: Throwable) {
                failUnload(session, e)
                finish()
                return@postRunnable
            }
            val poll = object : Runnable {
                override fun run() {
                    try {
                        if (!session.engine.pollUnload()) {
                            EngineDispatch.scheduler.postRunnable(this, 16)
                            return
                        }
                    } catch (e: Throwable) {
                        failUnload(session, e)
                    }
                    finish()
                }
            }
            poll.run()
        }
    }

    /**
     * Faults arrive during JNI upcalls while the engine's `RefCell` is borrowed, so handling is posted.
     * Engine identity is checked on the queue that owns [Plugin.engine]: an `onUnload` failure during
     * reload must not disable the replacement engine.
     */
    private fun fail(session: PluginSession, at: PluginFailure.Site, detail: String) {
        if (session.isCurrent()) fail(session.plugin, at, detail)
    }

    private fun fail(plugin: Plugin, at: PluginFailure.Site, detail: String) {
        PluginLog.of(plugin).e("manager", "$at: $detail")
        val failure = PluginFailure(at, detail)
        AndroidUtilities.runOnUIThread {
            plugin.failure = failure
            if (failure.disables && plugin.enabled) {
                plugin.enabled = false
                PluginStore.persist(plugins)
                stop(plugin)
                unannouncedCrash = plugin
                announcePendingCrash()
            }
            notifyChanged()
        }
    }

    /** ui thread. Without a resumed, unlocked ui the crash waits for the next resume */
    fun announcePendingCrash() {
        if (!LaunchActivity.isResumed || SharedConfig.isWaitingForPasscodeEnter) return
        val plugin = unannouncedCrash ?: return
        unannouncedCrash = null
        val failure = plugin.failure?.takeIf { it.disables } ?: return
        BulletinFactory.global().createSimpleBulletin(
            R.raw.error,
            formatString(R.string.XgPluginCrashed, plugin.manifest.name),
            failure.describe(),
            getString(R.string.ViewAction),
        ) {
            LaunchActivity.instance?.let { PluginTextSheet.createForFailure(it, plugin.manifest.name, failure).show() }
        }.show()
    }

    private fun logConsole(session: PluginSession, budget: LogBudget, level: Int, message: String) {
        when (budget.charge(SystemClock.uptimeMillis())) {
            LogBudget.Verdict.DROP -> return
            LogBudget.Verdict.LAST -> {
                session.log.w("console", "spent its log budget ($LOG_BUDGET per ${LOG_WINDOW_MS / 1000}s); muting the rest")
                return
            }

            LogBudget.Verdict.PASS -> Unit
        }
        session.log.console(level, message)
    }

    private class LogBudget {
        private var windowStart = 0L
        private var used = 0

        @Synchronized
        fun charge(now: Long): Verdict {
            if (now - windowStart >= LOG_WINDOW_MS) {
                windowStart = now
                used = 0
            }
            if (used < LOG_BUDGET + 1) used++
            return when {
                used < LOG_BUDGET -> Verdict.PASS
                used == LOG_BUDGET -> Verdict.LAST
                else -> Verdict.DROP
            }
        }

        enum class Verdict { PASS, LAST, DROP }
    }

    fun addOnChangedListener(listener: () -> Unit) {
        changeListeners.addIfAbsent(listener)
    }

    fun removeOnChangedListener(listener: () -> Unit) {
        changeListeners.remove(listener)
    }

    /** anything mutating a [Plugin] field owes a call */
    fun notifyChanged() {
        AndroidUtilities.runOnUIThread { for (listener in changeListeners) listener() }
    }
}
