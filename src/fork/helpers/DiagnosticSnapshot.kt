package com.xgram.helpers

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.sqlite.SQLiteDatabase
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import com.xgram.XgConfig
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import com.xgram.helpers.update.UpdateHelper
import java.io.File
import java.io.RandomAccessFile
import java.time.Instant

/**
 * xgram: builds the "zero to hundred" diagnostic snapshot for FeedbackReporter's full-report
 * path — identity, runtime, storage, battery, network, recent process exits, database health
 * and the registered XgConfig item dump, plus bounded logcat/log-file readers.
 *
 * Privacy contract, same bar as FeedbackReporter/LogRedactor:
 * - metadata about our own process and our own files only — never message content;
 * - database access is read-only and runs PRAGMA quick_check + a table count, never queries;
 * - proxy details report enable/count only, never user/password;
 * - string config values are summarized (name + length) unless short AND exportable, and the
 *   caller redacts every produced chunk through LogRedactor again before it leaves the device;
 * - every section is total (runCatching) — a diagnostics builder must never crash the app.
 *
 * The overview ends with an auto-analysis block: every section also reports findings while it
 * formats (identity freshness, memory, storage, battery/thermal + OS power constraints, network
 * validity, recent exits incl. restart loops, db health + WAL journals, debug artifacts — plus
 * live app domains and their findings from AppSections), rendered as [!] problems and [i] notes
 * with an explicit [ok] line when nothing hard is flagged — triage starts from conclusions, not
 * raw dumps. The block opens with a config-customization count so heavily modified installs are
 * visible at a glance.
 */
object DiagnosticSnapshot {

    private const val MAX_LOGCAT_LINES = 2500
    private const val MAX_LOGCAT_BYTES = 256 * 1024
    private const val MAX_DB_CHECK_BYTES = 200L * 1024 * 1024
    private const val MAX_DB_FILES = 5

    // xgram: analysis thresholds — a finding is only emitted when a value crosses these
    private const val RAM_LOW_MB = 512L
    private const val PSS_HEAVY_KB = 1_200_000
    private const val PSS_ELEVATED_KB = 800_000
    private const val FD_PRESSURE = 1000
    private const val STORAGE_CRITICAL_MB = 250L
    private const val STORAGE_LOW_MB = 1000L
    private const val CACHE_LARGE_MB = 500L
    private const val HEAP_DUMP_LARGE_MB = 64L
    private const val DB_LARGE_MB = 400L
    private const val WAL_LARGE_MB = 64L
    private const val BATTERY_HOT_TENTHS = 430
    private const val BATTERY_WARM_TENTHS = 400
    private const val BATTERY_LOW_PCT = 15
    private const val CRASH_LOOP_WINDOW_MS = 10L * 60 * 1000
    private const val CRASH_LOOP_COUNT = 3
    private const val FRESH_INSTALL_MS = 2L * 60 * 60 * 1000
    private const val CONFIG_HEAVY_CUSTOMIZED = 20

    fun buildCompact(): String = buildString {
        append("### runtime\n```text\n")
        append(memorySection())
        append(batterySection())
        append(networkSection())
        append("```\n")
    }

    fun buildOverview(): String {
        val findings = mutableListOf<String>()
        // xgram: key metrics ride the same single pass — they feed the on-device analysis
        // history (AnalysisHistory) so the report can carry the trend, not just this frame
        val metrics = LinkedHashMap<String, Long>()
        return buildString {
            append("### identity\n```text\n").append(identitySection(findings)).append("```\n\n")
            append("### runtime\n```text\n")
            append(memorySection(findings, metrics))
            append(storageSection(findings, metrics))
            append(batterySection(findings, metrics))
            append(networkSection(findings, metrics))
            append("```\n\n")
            append("### recent exits\n```text\n").append(exitHistorySection(findings, metrics)).append("```\n\n")
            append("### db health (structure only)\n```text\n").append(dbHealthSection(findings, metrics)).append("```\n\n")
            // xgram: presence/size of the fork's own debug artifacts — the files a triage round
            // would ask about next anyway (crash log? heap dump? file log on?)
            append("### debug artifacts\n```text\n").append(debugArtifactsSection(findings, metrics)).append("```\n\n")
            // xgram: every functional domain of the fork reports its live state — the manifest
            // inside AppSections guarantees no section can be missing from the report, and the
            // stateful domains contribute their own findings (proxy consistency, cloud sync
            // preconditions, download health, push delivery, update in flight)
            append(AppSections.build(findings))
            // xgram: the analysis block interprets the raw sections above — problems ([!]) first,
            // informational notes ([i]) second — computed during the same single pass, never a
            // second collection round; the config line puts customization depth in front of triage
            append("### analysis (auto-interpreted)\n```text\n")
            append(configStatsLine(findings, metrics))
            append(renderFindings(findings))
            append("```\n")
            // xgram: the trend block — this pass is recorded on-device and compared with the
            // previous stored check (deltas on the key metrics, new/resolved problem tags), so
            // the direction of travel ships with the report and lives on in the Analysis screen
            val trend = AnalysisHistory.recordAndRender(findings, metrics)
            if (trend.isNotBlank()) {
                append("### analysis history (trend)\n```text\n").append(trend).append("```\n")
            }
        }
    }

    /**
     * xgram: the in-app Analysis screen consumes the same single pass the report runs, but
     * sectioned for UI rendering. Returns an ordered key -> body map ("device", "memory",
     * "storage", "battery", "network", "apps", "exits", "db") plus a final "analysis" entry
     * holding the rendered findings ([!] problems first, [i] notes, [ok] on a clean device)
     * and a "trend" entry holding the delta block against the last recorded check.
     * Findings are collected by the very same section builders the report uses — one pass,
     * never a second collection round, so the screen always matches what the dev receives.
     */
    fun buildUiSections(findings: MutableList<String>): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val metrics = LinkedHashMap<String, Long>()
        out["device"] = identitySection(findings)
        out["memory"] = memorySection(findings, metrics)
        out["storage"] = storageSection(findings, metrics)
        out["battery"] = batterySection(findings, metrics)
        out["network"] = networkSection(findings, metrics)
        // xgram: strip the report-level markdown wrapper — the screen renders cards, not fences
        val rawApps = AppSections.build(findings)
        out["apps"] = rawApps.substringAfter("```text\n", rawApps).substringBeforeLast("```").trim()
        out["exits"] = exitHistorySection(findings, metrics)
        out["db"] = dbHealthSection(findings, metrics)
        out["artifacts"] = debugArtifactsSection(findings, metrics)
        val rawConfig = buildConfigDump()
        out["config"] = rawConfig.substringAfter("```text\n", rawConfig).substringBeforeLast("```").trim()
        // xgram: the same opening stat + findings the report's analysis block carries, so the
        // verdict card on-device matches what the dev receives — config line first, then [!]/[i]
        out["analysis"] = configStatsLine(findings, metrics) + renderFindings(findings)
        // xgram: the trend card — the same block the report carries, rendered live
        out["trend"] = AnalysisHistory.recordAndRender(findings, metrics)
        return out
    }

    fun buildConfigDump(): String = buildString {
        append("### xgram config snapshot (registered items at report time)\n```text\n")
        XgConfig.items
            .sortedBy { it.key }
            .forEach { item -> append(describeItem(item)).append('\n') }
        append("```\n")
    }

    // xgram: own-process logcat ring — logcat never exposes other apps, --pid scopes it further
    fun readLogcat(maxLines: Int = MAX_LOGCAT_LINES): String? {
        if (Build.VERSION.SDK_INT < 23) return null
        var proc: java.lang.Process? = null
        return try {
            proc = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "time", "--pid=${android.os.Process.myPid()}"))
            val bytes = ByteArray(MAX_LOGCAT_BYTES)
            var read = 0
            val input = proc.inputStream
            while (read < MAX_LOGCAT_BYTES) {
                val n = input.read(bytes, read, MAX_LOGCAT_BYTES - read)
                if (n < 0) break
                read += n
            }
            val text = String(bytes, 0, read, Charsets.UTF_8)
            val lines = text.split('\n')
            if (lines.size <= maxLines) text else lines.takeLast(maxLines).joinToString("\n")
        } catch (_: Throwable) {
            null
        } finally {
            try {
                proc?.destroy()
            } catch (_: Throwable) {}
        }
    }

    fun readFilesLogTail(chars: Int): String? = try {
        if (!LogsHelper.isEnabled()) null
        else {
            val file = LogsHelper.currentLogFile() ?: return null
            readTail(file, chars)
        }
    } catch (_: Throwable) {
        null
    }

    fun readCrashHead(chars: Int): String? = try {
        val file = CrashReporter.getLogFile()
        if (!file.exists() || file.length() == 0L) null else readHead(file, chars)
    } catch (_: Throwable) {
        null
    }

    private fun readHead(file: File, chars: Int): String? = try {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            if (len == 0L) null
            else {
                val bytes = ByteArray(minOf(len, chars.toLong()).toInt())
                raf.readFully(bytes)
                String(bytes, Charsets.UTF_8)
            }
        }
    } catch (_: Throwable) {
        null
    }

    private fun readTail(file: File, chars: Int): String? = try {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            if (len == 0L) null
            else {
                val start = (len - chars).coerceAtLeast(0)
                raf.seek(start)
                val bytes = ByteArray((len - start).toInt())
                raf.readFully(bytes)
                val text = String(bytes, Charsets.UTF_8)
                if (start > 0) text.substringAfter('\n', text) else text
            }
        }
    } catch (_: Throwable) {
        null
    }

    private fun describeItem(item: XgConfig.Item<*>): String = try {
        when (item.prefType) {
            XgConfig.PrefType.STRING -> {
                val value = item.value as? String
                if (value != null && item.exportable && value.length <= 64) {
                    "${item.key}=${LogRedactor.redact(value)}"
                } else {
                    "${item.key}=<len:${value?.length ?: 0}>"
                }
            }
            else -> "${item.key}=${item.value}"
        }
    } catch (t: Throwable) {
        "${item.key}=<err:${t.javaClass.simpleName}>"
    }

    private fun identitySection(findings: MutableList<String>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            append(UpdateHelper.getVersionInfoString()).append('\n')
        }
        runCatching {
            append("ABIs ").append(Build.SUPPORTED_ABIS.joinToString(",")).append('\n')
        }
        runCatching {
            val pm = ctx.packageManager
            val pkg = ctx.packageName
            val pi = pm.getPackageInfo(pkg, 0)
            append("First install ").append(Instant.ofEpochMilli(pi.firstInstallTime))
                .append(" last update ").append(Instant.ofEpochMilli(pi.lastUpdateTime)).append('\n')
            // xgram: an update minutes before the report explains "it broke after updating" —
            // flag fresh installs so post-update transients are not chased as regressions
            if (System.currentTimeMillis() - pi.lastUpdateTime in 0 until FRESH_INSTALL_MS) {
                findings?.add("[i] app installed/updated within the last 2 hours — some symptoms may be post-update transients")
            }
            val installer = if (Build.VERSION.SDK_INT >= 30) {
                runCatching { pm.getInstallSourceInfo(pkg).installingPackageName }.getOrNull()
            } else null
                ?: runCatching { pm.getInstallerPackageName(pkg) }.getOrNull()
            append("Installer ").append(installer ?: "<unk>").append('\n')
        }
        runCatching {
            val start = if (Build.VERSION.SDK_INT >= 24) android.os.Process.getStartElapsedRealtime() else 0L
            append("Process uptime ").append(formatDuration(SystemClock.elapsedRealtime() - start))
                .append(" device uptime ").append(formatDuration(SystemClock.elapsedRealtime())).append('\n')
        }
        runCatching {
            val locale = if (Build.VERSION.SDK_INT >= 24) {
                ctx.resources.configuration.locales.get(0)
            } else {
                @Suppress("DEPRECATION")
                ctx.resources.configuration.locale
            }
            append("Locale ").append(locale).append('\n')
        }
        runCatching {
            val dm = ctx.resources.displayMetrics
            append("Screen ").append(dm.widthPixels).append("x").append(dm.heightPixels)
                .append(" @").append(dm.densityDpi).append("dpi\n")
        }
    }

    private fun memorySection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val availMb = mi.availMem / 1048576
            append("RAM avail=").append(availMb).append("MB total=").append(mi.totalMem / 1048576)
                .append("MB low=").append(mi.lowMemory)
                .append(" threshold=").append(mi.threshold / 1048576).append("MB\n")
            metrics?.put("ramAvailMb", availMb)
            if (mi.lowMemory) findings?.add("[!] device reports a low-memory state right now")
            else if (availMb < RAM_LOW_MB) findings?.add("[!] device RAM low: avail=${availMb}MB")
        }
        runCatching {
            val dmi = Debug.MemoryInfo()
            Debug.getMemoryInfo(dmi)
            val pss = if (Build.VERSION.SDK_INT >= 23) dmi.totalPss else -1
            append("Process PSS=").append(pss).append("KB native=").append(dmi.nativePrivateDirty)
                .append("KB dalvik=").append(dmi.dalvikPrivateDirty).append("KB\n")
            if (pss >= 0) metrics?.put("pssKb", pss.toLong())
            if (pss > PSS_HEAVY_KB) findings?.add("[!] process memory heavy: PSS=${pss / 1024}MB")
            else if (pss > PSS_ELEVATED_KB) findings?.add("[i] process memory elevated: PSS=${pss / 1024}MB")
        }
        runCatching {
            val fds = File("/proc/self/fd").list()?.size ?: -1
            append("Threads=").append(readProcStatusField("Threads")).append(" FDs=").append(fds).append('\n')
            if (fds >= 0) metrics?.put("fds", fds.toLong())
            if (fds > FD_PRESSURE) findings?.add("[!] file descriptor pressure: FDs=$fds")
        }
    }

    private fun storageSection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val sf = StatFs(ctx.filesDir.absolutePath)
            val availMb = sf.availableBytes / 1048576
            append("DataDir avail=").append(availMb)
                .append("MB total=").append(sf.totalBytes / 1048576).append("MB\n")
            metrics?.put("storageAvailMb", availMb)
            if (availMb < STORAGE_CRITICAL_MB) {
                findings?.add("[!] storage critically low: data dir avail=${availMb}MB — installs/updates/db writes can fail")
            } else if (availMb < STORAGE_LOW_MB) {
                findings?.add("[i] storage low: data dir avail=${availMb}MB")
            }
        }
        runCatching {
            val cacheMb = dirSize(ctx.cacheDir) / 1048576
            append("CacheSize=").append(cacheMb).append("MB\n")
            metrics?.put("cacheMb", cacheMb)
            if (cacheMb >= CACHE_LARGE_MB) {
                findings?.add("[i] app cache is large (${cacheMb}MB) — clearing it frees space and cannot lose user data")
            }
        }
        runCatching {
            val state = Environment.getExternalStorageState()
            append("External ").append(state).append('\n')
            if (state != Environment.MEDIA_MOUNTED) {
                findings?.add("[!] external storage not mounted ($state) — saving media and downloads will fail")
            }
        }
    }

    private fun batterySection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            append("Battery level=").append(level).append("% plugged=").append(plugLabel(plugged))
                .append(" status=").append(
                    when (status) {
                        BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
                        BatteryManager.BATTERY_STATUS_FULL -> "full"
                        else -> "idle/unk"
                    }
                )
                .append(" temp=").append(if (tenths > 0) (tenths / 10.0).toString() else "<unk>").append("C\n")
            if (level >= 0) metrics?.put("battLevel", level.toLong())
            if (tenths > 0) metrics?.put("battTempTenths", tenths.toLong())
            if (tenths >= BATTERY_HOT_TENTHS) findings?.add("[!] device hot: battery temp=${tenths / 10.0}C")
            else if (tenths >= BATTERY_WARM_TENTHS) findings?.add("[i] battery warm: temp=${tenths / 10.0}C")
            if (level in 0..BATTERY_LOW_PCT && plugged == 0) {
                findings?.add("[i] battery low ($level%) and unplugged — background work may be cut short")
            }
        }
        if (Build.VERSION.SDK_INT >= 29) runCatching {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val thermal = pm?.currentThermalStatus ?: 0
            append("Thermal=").append(thermalName(thermal)).append('\n')
            if (thermal >= 0) metrics?.put("thermal", thermal.toLong())
            if (thermal >= PowerManager.THERMAL_STATUS_SEVERE) findings?.add("[!] thermal throttling: ${thermalName(thermal)}")
            else if (thermal == PowerManager.THERMAL_STATUS_MODERATE) findings?.add("[i] thermal status moderate: ${thermalName(thermal)}")
            // xgram: power saver is the OS deliberately starving us — explain delayed pushes/downloads
            if (pm?.isPowerSaveMode == true) {
                append("PowerSaver=on\n")
                metrics?.put("powerSaver", 1L)
                findings?.add("[i] OS power saver active — background connections, push timing and downloads are restricted")
            } else {
                append("PowerSaver=off\n")
                metrics?.put("powerSaver", 0L)
            }
        }
        // xgram: battery optimization decides whether Android lets the process stay connected —
        // the classic cause of "notifications arrive late" on stock Android
        if (Build.VERSION.SDK_INT >= 23) runCatching {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val exempt = pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true
            append("BatteryOpt=").append(if (exempt) "exempt" else "optimized").append('\n')
            metrics?.put("battOpt", if (exempt) 1L else 0L)
            if (!exempt) findings?.add("[i] app is battery-optimized — Android may delay background pushes and reconnects; exempting the app helps")
        }
    }

    private fun networkSection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            if (caps == null) {
                append("Network <none>\n")
                metrics?.put("netValidated", 0L)
                findings?.add("[!] no active network — update checks and report delivery will fail")
            } else {
                val labels = mutableListOf<String>()
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) labels.add("wifi")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) labels.add("cellular")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) labels.add("vpn")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) labels.add("ethernet")
                append("Network ").append(labels.joinToString("+").ifEmpty { "other" })
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) append(" metered")
                append('\n')
                metrics?.put("netValidated", if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 1L else 0L)
                metrics?.put("netMetered", if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) 0L else 1L)
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    findings?.add("[!] network marked unvalidated — captive portal or broken uplink; requests will fail or hang")
                } else if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                    findings?.add("[i] connection is metered — metered-sensitive downloads may wait for wifi")
                }
                if (labels.contains("vpn")) findings?.add("[i] VPN transport active")
            }
        }
        // xgram: proxy presence only — never user/password/secret of the saved proxies
        // xgram: DC states are collected first so the proxy finding can correlate them
        val dcStates = mutableListOf<String>()
        runCatching {
            for (acc in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                if (UserConfig.getInstance(acc).isClientActivated) {
                    dcStates.add("acc$acc=${connectionLabel(ConnectionsManager.getInstance(acc).connectionState)}")
                }
            }
        }
        var proxyEnabled = false
        runCatching {
            proxyEnabled = SharedConfig.isProxyEnabled()
            append("Proxy enabled=").append(proxyEnabled)
                .append(" saved=").append(SharedConfig.proxyList.size).append('\n')
        }
        if (metrics != null) {
            metrics["proxyOn"] = if (proxyEnabled) 1L else 0L
            metrics["dcActivated"] = dcStates.size.toLong()
            metrics["dcConnected"] = dcStates.count { it.substringAfter('=').endsWith("connected") }.toLong()
        }
        runCatching {
            if (dcStates.isNotEmpty()) append("DC link ").append(dcStates.joinToString(" ")).append('\n')
        }
        if (proxyEnabled) {
            val notConnected = dcStates.filter { !it.substringAfter('=').endsWith("connected") }
            if (notConnected.isEmpty()) {
                findings?.add("[i] proxy enabled and every activated account reports connected")
            } else {
                findings?.add("[i] proxy enabled while ${notConnected.joinToString(" ")} — connectivity may depend on the proxy")
            }
        } else if (dcStates.isNotEmpty() && dcStates.none { it.substringAfter('=').endsWith("connected") }) {
            findings?.add("[!] no activated account reports a connected DC — sending/receiving is stalled right now")
        }
    }

    private fun connectionLabel(state: Int): String = when (state) {
        ConnectionsManager.ConnectionStateConnected -> "connected"
        else -> "state=$state"
    }

    private fun exitHistorySection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = buildString {
        if (Build.VERSION.SDK_INT < 30) {
            append("unavailable (needs Android 11+)\n")
            return@buildString
        }
        val ctx = ApplicationLoader.applicationContext
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val exits = runCatching {
            am?.getHistoricalProcessExitReasons(ctx.packageName, 0, 6).orEmpty()
        }.getOrDefault(emptyList())
        if (exits.isEmpty()) {
            append("<none>\n")
            metrics?.put("exitsSeen", 0L)
            metrics?.put("exitCrashes", 0L)
            metrics?.put("exitAnrs", 0L)
            metrics?.put("exitLowMem", 0L)
            return@buildString
        }
        var crashes = 0
        var anrs = 0
        var memoryKills = 0
        var excessive = 0
        val exitTimes = mutableListOf<Long>()
        for (exit in exits) {
            runCatching {
                val name = exitReasonName(exit.reason)
                append("reason=").append(name)
                if (name == "crash" || name == "native-crash") crashes++
                else if (name == "anr") anrs++
                else if (name == "low-memory") memoryKills++
                else if (name == "excessive-usage") excessive++
                val wall = runCatching { exit.timestamp }.getOrDefault(-1L)
                if (wall > 0) {
                    append(" at=").append(Instant.ofEpochMilli(wall))
                    exitTimes.add(wall)
                }
                val desc = runCatching { exit.description }.getOrNull().orEmpty().take(300)
                if (desc.isNotEmpty()) append(" desc=").append(desc.replace('\n', ' '))
                append('\n')
            }
        }
        if (crashes >= 2) findings?.add("[!] repeated crashes: $crashes of the last ${exits.size} process exits — see 'recent exits' above")
        else if (crashes == 1) findings?.add("[i] one recent process crash recorded — see 'recent exits' above")
        if (anrs > 0) findings?.add("[!] ANR recorded in recent exits ($anrs)")
        if (memoryKills > 0) findings?.add("[!] system killed the process for memory in recent exits ($memoryKills)")
        if (excessive > 0) findings?.add("[i] system flagged excessive resource usage in recent exits ($excessive)")
        if (metrics != null) {
            metrics["exitsSeen"] = exits.size.toLong()
            metrics["exitCrashes"] = crashes.toLong()
            metrics["exitAnrs"] = anrs.toLong()
            metrics["exitLowMem"] = memoryKills.toLong()
        }
        // xgram: several exits inside a short wall-clock window is a restart loop — far more
        // telling than a raw count over an unbounded period (n <= 6, so the scan is free)
        runCatching {
            val times = exitTimes.sorted()
            val loop = times.maxOfOrNull { start -> times.count { it in start..start + CRASH_LOOP_WINDOW_MS } } ?: 0
            if (loop >= CRASH_LOOP_COUNT) {
                findings?.add("[!] restart loop suspected: $loop exits within 10 minutes — see 'recent exits' above")
            }
        }
    }

    private fun exitReasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native-crash"
        ApplicationExitInfo.REASON_ANR -> "anr"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low-memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "excessive-usage"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "user-requested"
        ApplicationExitInfo.REASON_SIGNALED -> "signaled"
        else -> "reason=$reason"
    }

    private fun dbHealthSection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        val dirs = listOfNotNull(ctx.filesDir, ctx.getDatabasePath("x").parentFile).distinct()
        val dbs = dirs.flatMap { dir ->
            dir.listFiles { f -> f.isFile && f.name.endsWith(".db") }.orEmpty().toList()
        }.distinctBy { it.absolutePath }.sortedByDescending { it.length() }.take(MAX_DB_FILES)
        if (dbs.isEmpty()) {
            append("<no .db files found>\n")
            return@buildString
        }
        var badDbs = 0
        var walBig = 0
        for (db in dbs) {
            append(db.name).append(" size=").append(db.length() / 1048576).append("MB")
            if (db.length() >= DB_LARGE_MB * 1048576) {
                findings?.add("[i] ${db.name} is large (${db.length() / 1048576}MB) — long history; operations touching it get slower")
            }
            runCatching {
                val wal = File(db.absolutePath + "-wal")
                if (wal.isFile && wal.length() >= WAL_LARGE_MB * 1048576) {
                    walBig++
                    findings?.add("[i] WAL journal of ${db.name} is ${wal.length() / 1048576}MB — a checkpoint has not run recently")
                }
            }
            if (db.length() > MAX_DB_CHECK_BYTES) {
                append(" check=skipped(too big)\n")
                findings?.add("[i] ${db.name} (${db.length() / 1048576}MB) too large for an integrity check — skipped")
                continue
            }
            try {
                SQLiteDatabase.openDatabase(db.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { handle ->
                    val check = handle.rawQuery("PRAGMA quick_check", null).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else "<empty>"
                    }
                    val tables = handle.rawQuery("SELECT count(*) FROM sqlite_master WHERE type='table'", null).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getLong(0) else -1L
                    }
                    append(" quick_check=").append(check).append(" tables=").append(tables)
                    if (check != "ok") {
                        badDbs++
                        findings?.add("[!] db ${db.name}: quick_check=$check — possible corruption")
                    }
                }
            } catch (t: Throwable) {
                append(" check=busy/failed(").append(t.javaClass.simpleName).append(')')
                findings?.add("[i] ${db.name} integrity check unavailable (${t.javaClass.simpleName})")
            }
            append('\n')
        }
        if (metrics != null) {
            metrics["dbBad"] = badDbs.toLong()
            metrics["dbWalBig"] = walBig.toLong()
        }
    }

    // xgram: presence/size of the fork's own debug artifacts — metadata only here; their contents
    // ship as redacted chunks elsewhere in the report. A big heap dump is both OOM evidence and a
    // storage eater, so it is the one artifact that escalates to a problem.
    private fun debugArtifactsSection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = buildString {
        runCatching {
            val crash = CrashReporter.getLogFile()
            val crashKb = if (crash.isFile && crash.length() > 0) crash.length() / 1024 else 0L
            metrics?.put("crashLogKb", crashKb)
            if (crashKb > 0) {
                append("CrashLog ").append(crashKb).append("KB mtime=")
                    .append(Instant.ofEpochMilli(crash.lastModified())).append('\n')
                findings?.add("[i] crash log present (${crashKb}KB) — its head ships with the report")
            } else {
                append("CrashLog <none>\n")
            }
        }
        runCatching {
            val heap = CrashReporter.getHeapDumpFile()
            val heapMb = if (heap.isFile && heap.length() > 0) heap.length() / 1048576 else 0L
            metrics?.put("heapDumpMb", heapMb)
            if (heapMb > 0) {
                val mb = heapMb
                append("HeapDump ").append(mb).append("MB\n")
                if (mb >= HEAP_DUMP_LARGE_MB) {
                    findings?.add("[!] heap dump present (${mb}MB) — evidence of a past OOM and it eats storage; clearing logs removes it")
                } else {
                    findings?.add("[i] heap dump present (${mb}MB) — evidence of a past OOM")
                }
            } else {
                append("HeapDump <none>\n")
            }
        }
        runCatching {
            if (LogsHelper.isEnabled()) {
                val log = LogsHelper.currentLogFile()
                append("FilesLog on ").append(log?.let { (it.length() / 1024).toString() + "KB" } ?: "<no file>").append('\n')
                findings?.add("[i] file logging is enabled — app log tail ships with the report")
            } else {
                append("FilesLog off\n")
            }
        }
        runCatching {
            if (NotificationDebugHelper.isEnabled()) {
                append("NotifyDebug on\n")
                findings?.add("[i] notification debug logging is enabled — push-drop diagnostics live in FileLog")
            } else {
                append("NotifyDebug off\n")
            }
        }
    }

    // xgram: how far the install drifts from defaults — a heavily customized config narrows the
    // suspect set when behavior goes wrong, so the analysis opens with this count
    private fun configStatsLine(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null): String = try {
        val total = XgConfig.items.size
        val customized = XgConfig.items.count { item -> runCatching { item.value != item.default }.getOrDefault(false) }
        metrics?.put("configCustomized", customized.toLong())
        metrics?.put("configTotal", total.toLong())
        if (customized >= CONFIG_HEAVY_CUSTOMIZED) {
            findings?.add("[i] config heavily customized ($customized of $total items) — correlate misbehavior with recent setting changes")
        }
        "config: $customized/$total items customized\n"
    } catch (t: Throwable) {
        "config: state unavailable (${t.javaClass.simpleName})\n"
    }

    // xgram: findings render — hard problems first, informational notes second, and a clean
    // device gets an explicit ok line so an empty analysis can never be mistaken for a bug
    private fun renderFindings(findings: List<String>): String = buildString {
        val problems = findings.filter { it.startsWith("[!]") }
        val notes = findings.filter { it.startsWith("[i]") }
        if (problems.isEmpty()) {
            append("[ok] no hard problems flagged in identity, memory, storage, battery/thermal/power, network, exits, db integrity, debug artifacts, plugins or the app-domain lines\n")
        }
        for (problem in problems) append(problem).append('\n')
        for (note in notes) append(note).append('\n')
    }

    private fun readProcStatusField(field: String): String = try {
        File("/proc/self/status").readText()
            .lineSequence()
            .firstOrNull { it.startsWith(field) }
            ?.substringAfter(':')?.trim() ?: "<unk>"
    } catch (_: Throwable) {
        "<unk>"
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.isDirectory) return 0
        var total = 0L
        var visited = 0
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty() && visited < 4096) {
            val file = stack.removeFirst()
            visited++
            if (file.isFile) {
                total += file.length()
            } else {
                file.listFiles()?.let { stack.addAll(it) }
            }
        }
        return total
    }

    private fun plugLabel(plugged: Int): String = when (plugged) {
        0 -> "unplugged"
        BatteryManager.BATTERY_PLUGGED_AC -> "ac"
        BatteryManager.BATTERY_PLUGGED_USB -> "usb"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
        else -> "plugged=$plugged"
    }

    private fun thermalName(status: Int): String =
        listOf("none", "light", "moderate", "severe", "critical", "emergency")
            .getOrNull(status) ?: "status=$status"

    private fun formatDuration(ms: Long): String {
        val totalMinutes = ms / 60000
        val days = totalMinutes / 1440
        val hours = (totalMinutes % 1440) / 60
        val minutes = totalMinutes % 60
        return "${days}d ${hours}h ${minutes}m"
    }
}
