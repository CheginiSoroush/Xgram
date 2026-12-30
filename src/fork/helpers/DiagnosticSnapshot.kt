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
import android.system.Os
import com.xgram.XgConfig
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import com.xgram.helpers.update.UpdateHelper
import java.io.File
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.Socket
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
    private const val EXIT_EVENT_DEDUPE_MS = 2000L
    private const val PROBE_TIMEOUT_MS = 2500
    private const val FRESH_INSTALL_MS = 2L * 60 * 60 * 1000
    private const val CONFIG_HEAVY_CUSTOMIZED = 20

    fun buildCompact(): String = buildString {
        append("### runtime — وضعیت زندهٔ دستگاه\n```text\n")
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
            append("### identity — شناسنامهٔ دستگاه\n```text\n").append(identitySection(findings)).append("```\n\n")
            append("### runtime — وضعیت زندهٔ دستگاه\n```text\n")
            append(memorySection(findings, metrics))
            append(storageSection(findings, metrics))
            append(batterySection(findings, metrics))
            append(networkSection(findings, metrics))
            append("```\n\n")
            append("### recent exits — بستن‌های اخیر برنامه\n```text\n").append(exitHistorySection(findings, metrics)).append("```\n\n")
            append("### db health (structure only) — سلامت دیتابیس\n```text\n").append(dbHealthSection(findings, metrics)).append("```\n\n")
            // xgram: presence/size of the fork's own debug artifacts — the files a triage round
            // would ask about next anyway (crash log? heap dump? file log on?)
            append("### debug artifacts — فایل‌های عیب‌یابی\n```text\n").append(debugArtifactsSection(findings, metrics)).append("```\n\n")
            // xgram: every functional domain of the fork reports its live state — the manifest
            // inside AppSections guarantees no section can be missing from the report, and the
            // stateful domains contribute their own findings (proxy consistency, cloud sync
            // preconditions, download health, push delivery, update in flight)
            append(AppSections.build(findings))
            // xgram: the analysis block interprets the raw sections above — problems ([!]) first,
            // informational notes ([i]) second — computed during the same single pass, never a
            // second collection round; the config line puts customization depth in front of triage
            append("### analysis (auto-interpreted) — تحلیل خودکار به زبان ساده\n```text\n")
            append("نمرهٔ سلامت دستگاه: ").append(AnalysisHistory.scoreOf(findings)).append("/100\n")
            append(configStatsLine(findings, metrics))
            append(renderFindings(findings))
            append("```\n")
            // xgram: the action plan — every flagged finding gets one plain "what to do next"
            // line; the verdict says what is wrong, the plan says what to do about it
            val plan = renderActionPlan(findings)
            if (plan.isNotBlank()) {
                append("### action plan — اقدام پیشنهادی\n```text\n").append(plan).append("```\n")
            }
            // xgram: the trend block — this pass is recorded on-device and compared with the
            // previous stored check (deltas on the key metrics, new/resolved problem tags), so
            // the direction of travel ships with the report and lives on in the Analysis screen
            val trend = AnalysisHistory.recordAndRender(findings, metrics)
            if (trend.isNotBlank()) {
                append("### analysis history (trend) — تاریخچه و روند\n```text\n").append(trend).append("```\n")
            }
        }
    }

    /**
     * xgram: the in-app Analysis screen consumes the same single pass the report runs, but
     * sectioned for UI rendering. Returns an ordered key -> body map ("device", "memory",
     * "storage", "battery", "network", "apps", "exits", "db") plus a final "analysis" entry
     * holding the rendered findings ([!] problems first, [i] notes, [ok] on a clean device)
     * and a "trend" entry holding the delta block against the last recorded check, and a
     * "plan" entry holding the rendered "اقدام پیشنهادی" lines for every flagged finding.
     * Findings are collected by the very same section builders the report uses — one pass,
     * never a second collection round, so the screen always matches what the dev receives.
     * `actions` (optional) collects one-word action ids ("cache", "logs", "battery", "proxy")
     * for findings the user can react to with one tap in the Analysis screen.
     */
    fun buildUiSections(findings: MutableList<String>, actions: MutableList<String>? = null): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val metrics = LinkedHashMap<String, Long>()
        out["device"] = identitySection(findings)
        out["memory"] = memorySection(findings, metrics, actions)
        out["storage"] = storageSection(findings, metrics, actions)
        out["battery"] = batterySection(findings, metrics, actions)
        out["network"] = networkSection(findings, metrics, actions)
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
        out["analysis"] = "نمرهٔ سلامت دستگاه: " + AnalysisHistory.scoreOf(findings) + "/100\n" +
            configStatsLine(findings, metrics) + renderFindings(findings)
        // xgram: the trend card — the same block the report carries, rendered live
        out["trend"] = AnalysisHistory.recordAndRender(findings, metrics)
        // xgram: the plan card — the same "اقدام پیشنهادی" block the report carries
        out["plan"] = renderActionPlan(findings)
        return out
    }

    fun buildConfigDump(): String = buildString {
        append("### xgram config snapshot (registered items at report time) — تنظیمات غیرپیش‌فرض\n```text\n")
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
                findings?.add("[i] برنامه در دو ساعت اخیر نصب یا به‌روزرسانی شده — بعضی رفتارهای عجیب ممکن است موقتی و مربوط به همین به‌روزرسانی باشد")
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

    private fun memorySection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null, actions: MutableList<String>? = null): String = buildString {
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
            if (mi.lowMemory) {
                findings?.add("[!] گوشی همین حالا در وضعیت کمبود جدی حافظه است")
                // xgram: the app's own safe reaction to real memory pressure — free the image cache
                if (MemoryTrimHelper.trimNow()) {
                    findings?.add("[i] واکنش خودکار: برنامه کش حافظه را آزاد کرد تا فشار کم شود")
                }
            }
            else if (availMb < RAM_LOW_MB) findings?.add("[!] حافظهٔ آزاد گوشی کم است: فقط ${availMb}MB از رم آزاد است")
        }
        runCatching {
            val dmi = Debug.MemoryInfo()
            Debug.getMemoryInfo(dmi)
            val pss = if (Build.VERSION.SDK_INT >= 23) dmi.totalPss else -1
            append("Process PSS=").append(pss).append("KB native=").append(dmi.nativePrivateDirty)
                .append("KB dalvik=").append(dmi.dalvikPrivateDirty).append("KB\n")
            if (pss >= 0) metrics?.put("pssKb", pss.toLong())
            if (pss > PSS_HEAVY_KB) findings?.add("[!] خودِ برنامه حافظهٔ زیادی گرفته است: ${pss / 1024}MB")
            else if (pss > PSS_ELEVATED_KB) findings?.add("[i] مصرف حافظهٔ برنامه بالاتر از حالت عادی است: ${pss / 1024}MB")
        }
        runCatching {
            val fds = File("/proc/self/fd").list()?.size ?: -1
            append("Threads=").append(readProcStatusField("Threads")).append(" FDs=").append(fds).append('\n')
            if (fds >= 0) metrics?.put("fds", fds.toLong())
            if (fds > FD_PRESSURE) findings?.add("[!] شمار فایل‌های بازِ برنامه خیلی بیشتر از حالت عادی است: $fds")
            // xgram: deeper look — what kind of handles fill the table (sockets vs files) tells
            // a connection storm and a leak apart without any new permission
            runCatching {
                val detail = fdBreakdown()
                if (detail != null) append("FDs detail ").append(detail).append('\n')
            }
        }
    }

    private fun storageSection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null, actions: MutableList<String>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val sf = StatFs(ctx.filesDir.absolutePath)
            val availMb = sf.availableBytes / 1048576
            append("DataDir avail=").append(availMb)
                .append("MB total=").append(sf.totalBytes / 1048576).append("MB\n")
            metrics?.put("storageAvailMb", availMb)
            if (availMb < STORAGE_CRITICAL_MB) {
                findings?.add("[!] فضای خالی حافظهٔ گوشی خیلی کم است: فقط ${availMb}MB — نصب، به‌روزرسانی و نوشتن دیتابیس ممکن است خراب شود")
                actions?.add("cache")
            } else if (availMb < STORAGE_LOW_MB) {
                findings?.add("[i] فضای خالی حافظهٔ گوشی کم است: ${availMb}MB")
            }
        }
        runCatching {
            val cacheMb = dirSize(ctx.cacheDir) / 1048576
            append("CacheSize=").append(cacheMb).append("MB\n")
            metrics?.put("cacheMb", cacheMb)
            if (cacheMb >= CACHE_LARGE_MB) {
                findings?.add("[i] کش برنامه بزرگ شده است (${cacheMb}MB) — پاک‌کردنش جا خالی می‌کند و به داده‌های شما آسیب نمی‌زند")
                actions?.add("cache")
            }
            // xgram: deeper look — which cache subdirs eat the space, so clearing is informed
            runCatching {
                val top = ctx.cacheDir.listFiles()?.filter { it.isDirectory }
                    ?.map { it.name to dirSize(it) }
                    ?.sortedByDescending { it.second }?.take(3).orEmpty()
                if (top.isNotEmpty()) {
                    append("CacheTop ").append(top.joinToString(" ") { "${it.first}=${it.second / 1048576}MB" }).append('\n')
                }
            }
        }
        runCatching {
            val state = Environment.getExternalStorageState()
            append("External ").append(state).append('\n')
            if (state != Environment.MEDIA_MOUNTED) {
                findings?.add("[!] حافظهٔ جانبی گوشی در دسترس نیست ($state) — ذخیرهٔ رسانه‌ها و دانلودها خراب می‌شود")
            }
        }
    }

    private fun batterySection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null, actions: MutableList<String>? = null): String = buildString {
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
            if (tenths >= BATTERY_HOT_TENTHS) findings?.add("[!] گوشی داغ است: دمای باتری ${tenths / 10.0} درجه")
            else if (tenths >= BATTERY_WARM_TENTHS) findings?.add("[i] باتری کمی گرم است: ${tenths / 10.0} درجه")
            if (level in 0..BATTERY_LOW_PCT && plugged == 0) {
                findings?.add("[i] باتری کم است ($level%) و گوشی به شارژ وصل نیست — کارهای پس‌زمینه ممکن است نیمه‌کاره بمانند")
            }
        }
        if (Build.VERSION.SDK_INT >= 29) runCatching {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val thermal = pm?.currentThermalStatus ?: 0
            append("Thermal=").append(thermalName(thermal)).append('\n')
            if (thermal >= 0) metrics?.put("thermal", thermal.toLong())
            if (thermal >= PowerManager.THERMAL_STATUS_SEVERE) findings?.add("[!] گوشی به‌خاطر گرما مجبور به کند شدن است (${thermalName(thermal)}) — اندروید عمداً سرعت را کم می‌کند تا خنک شود")
            else if (thermal == PowerManager.THERMAL_STATUS_MODERATE) findings?.add("[i] گوشی رو به گرم شدن است (${thermalName(thermal)})")
            // xgram: power saver is the OS deliberately starving us — explain delayed pushes/downloads
            if (pm?.isPowerSaveMode == true) {
                append("PowerSaver=on\n")
                metrics?.put("powerSaver", 1L)
                findings?.add("[i] صرفه‌جویی باتری اندروید روشن است — اتصال پس‌زمینه، رسیدن پیام‌ها و دانلودها محدود می‌شوند")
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
            if (!exempt) {
                findings?.add("[i] برنامه در فهرست بهینه‌سازی باتری اندروید است — ممکن است پیام‌های پس‌زمینه دیر برسند؛ معاف کردن برنامه از بهینه‌سازی کمک می‌کند")
                actions?.add("battery")
            }
        }
    }

    private fun networkSection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null, actions: MutableList<String>? = null): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        var netValidated = false
        runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            if (caps == null) {
                append("Network <none>\n")
                metrics?.put("netValidated", 0L)
                findings?.add("[!] گوشی به اینترنت وصل نیست — بررسی به‌روزرسانی و ارسال گزارش خراب می‌شود")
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
                netValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    findings?.add("[!] اینترنت وصل است ولی تأیید نشده — احتمالاً صفحهٔ ورود وای‌فای باز است یا اتصال قطع است؛ درخواست‌ها ممکن است بلاتکلیف بمانند")
                } else if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                    findings?.add("[i] اینترنت حجم‌محدود است (دادهٔ موبایل) — بعضی دانلودها صبر می‌کنند تا وای‌فای وصل شود")
                }
                if (labels.contains("vpn")) findings?.add("[i] ترافیک برنامه از VPN می‌گذرد")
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
                findings?.add("[i] پروکسی روشن است و همهٔ حساب‌های فعال وصل‌اند")
            } else {
                findings?.add("[i] پروکسی روشن است ولی این حساب‌ها وصل نیستند: ${notConnected.joinToString(" ")} — وصل شدن شاید فقط با پروکسی ممکن باشد")
            }
        } else if (dcStates.isNotEmpty() && dcStates.none { it.substringAfter('=').endsWith("connected") }) {
            findings?.add("[!] هیچ‌کدام از حساب‌های فعال به سرور وصل نیستند — الان فرستادن و گرفتن پیام متوقف است")
        }
        // xgram: deeper look — two bounded read-only probes (Telegram itself, and the first saved
        // proxy when enabled). ok/fail + latency only; never the proxy host or credentials. The
        // probe thread is joined with a hard cap so broken DNS can never stall the snapshot.
        runCatching {
            val t = probe("web.telegram.org", 443)
            append("Telegram probe ").append(t).append('\n')
            if (!t.startsWith("ok")) {
                if (netValidated) {
                    findings?.add("[!] اینترنت گوشی تأیید شده ولی سرورهای برنامه جواب نمی‌دهند — معمول‌ترین علت فیلترینگ است؛ روشن کردن پروکسی معمولاً حل می‌کند")
                    actions?.add("proxy")
                }
            } else if (!proxyEnabled && dcStates.isNotEmpty() && dcStates.none { it.substringAfter('=').endsWith("connected") }) {
                findings?.add("[!] اینترنت و سرورهای برنامه در دسترس‌اند ولی حساب‌ها وصل نمی‌شوند — مشکل داخل تنظیمات اتصال برنامه است")
                actions?.add("proxy")
            }
        }
        if (proxyEnabled) runCatching {
            val s = SharedConfig.currentProxy?.settings
            if (s != null) {
                val host = s.address
                if (!host.isNullOrBlank()) {
                    val r = probe(host, s.port)
                    append("Proxy probe ").append(r).append('\n')
                    if (!r.startsWith("ok")) {
                        findings?.add("[!] پروکسی روشن است ولی خودش جواب نمی‌دهد — تا وقتی پروکسی درست نشود یا عوض شود، اتصال‌ها برقرار نمی‌شوند")
                        actions?.add("proxy")
                    }
                }
            }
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
        // xgram: app-caused exits vs exits the user or system chose on purpose; the same physical
        // close is often recorded twice (main process + its isolated process), so record deduped
        val appExitTimes = mutableListOf<Long>()
        val userKillTimes = mutableListOf<Long>()
        for (exit in exits) {
            runCatching {
                val name = exitReasonName(exit.reason)
                append("reason=").append(name)
                if (name == "crash" || name == "native-crash") crashes++
                else if (name == "anr") anrs++
                else if (name == "low-memory") memoryKills++
                else if (name == "excessive-usage") excessive++
                val wall = runCatching { exit.timestamp }.getOrDefault(-1L)
                val desc = runCatching { exit.description }.getOrNull().orEmpty().take(300)
                if (wall > 0) {
                    append(" at=").append(Instant.ofEpochMilli(wall))
                    if (isBenignExit(name, desc)) {
                        if (name == "user-requested") recordDeduped(userKillTimes, wall)
                    } else {
                        recordDeduped(appExitTimes, wall)
                    }
                }
                if (desc.isNotEmpty()) append(" desc=").append(desc.replace('\n', ' '))
                append('\n')
            }
        }
        if (crashes >= 2) findings?.add("[!] برنامه پشت‌سرهم خراب شده است: $crashes خرابی در ${exits.size} بستنِ اخیر — جزئیات در بخش بستن‌های اخیر")
        else if (crashes == 1) findings?.add("[i] یک بار خرابی در بستن‌های اخیر ثبت شده — جزئیات در بخش بستن‌های اخیر")
        if (anrs > 0) findings?.add("[!] برنامه اخیراً جواب نداده و اندروید مجبور به بستن آن شده است ($anrs بار)")
        if (memoryKills > 0) findings?.add("[!] اندروید برنامه را به‌خاطر کمبود حافظه بسته است ($memoryKills بار)")
        if (excessive > 0) findings?.add("[i] اندروید مصرف بیش‌ازحد منابع برنامه را علامت زده است ($excessive بار)")
        if (metrics != null) {
            metrics["exitsSeen"] = exits.size.toLong()
            metrics["exitCrashes"] = crashes.toLong()
            metrics["exitAnrs"] = anrs.toLong()
            metrics["exitLowMem"] = memoryKills.toLong()
        }
        // xgram: several app-caused exits inside a short wall-clock window is a restart loop — far
        // more telling than a raw count over an unbounded period (n <= 6, so the scan is free).
        // Exits the user or system chose on purpose (swipe away / cleaner tools / own isolated
        // process cleanup / stop during a package update) never raise the [!] alarm; frequent
        // user-initiated closes get a calm informational line instead.
        runCatching {
            val loop = maxExitsInWindow(appExitTimes)
            val killLoop = maxExitsInWindow(userKillTimes)
            if (loop >= CRASH_LOOP_COUNT) {
                findings?.add("[!] برنامه مدام باز و بسته می‌شود: $loop بار در 10 دقیقه — جزئیات در بخش بستن‌های اخیر")
            } else if (killLoop >= CRASH_LOOP_COUNT) {
                findings?.add("[i] برنامه $killLoop بار در 10 دقیقه توسط خود کاربر یا ابزار پاک‌سازی گوشی بسته شده — این خرابی نیست، ولی پیام‌های پس‌زمینه تا باز شدن دوباره نمی‌رسند")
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

    // xgram: exits that were done on purpose, not caused by a fault — the user swiped the app away
    // or a cleaner tool killed it, the fork ended its own unneeded isolated process, or Android
    // stopped the app while its package was being replaced. None of these is a restart loop.
    private fun isBenignExit(name: String, desc: String): Boolean =
        name == "user-requested" ||
            desc.contains("isolated not needed", ignoreCase = true) ||
            desc.contains("installpackageli", ignoreCase = true)

    private fun recordDeduped(list: MutableList<Long>, wall: Long) {
        if (list.none { kotlin.math.abs(wall - it) <= EXIT_EVENT_DEDUPE_MS }) list.add(wall)
    }

    private fun maxExitsInWindow(times: List<Long>): Int =
        times.maxOfOrNull { start -> times.count { it in start..start + CRASH_LOOP_WINDOW_MS } } ?: 0

    // xgram: deeper look — what kind of handles fill the fd table: sockets vs files vs native
    // libs. A socket-heavy table points to live connections, a file-heavy one to a leak.
    private fun fdBreakdown(): String? = try {
        val dir = File("/proc/self/fd")
        val links = dir.list() ?: return null
        var socket = 0
        var pipe = 0
        var anon = 0
        var lib = 0
        var file = 0
        var other = 0
        for (name in links) {
            val target = try {
                Os.readlink(dir.absolutePath + "/" + name)
            } catch (_: Throwable) {
                "?"
            }
            when {
                target.contains("socket:") -> socket++
                target.contains("pipe:") -> pipe++
                target.contains("anon_inode:") -> anon++
                target.endsWith(".so") || target.contains("/lib/") -> lib++
                target.startsWith("/") -> file++
                else -> other++
            }
        }
        "socket=$socket file=$file lib=$lib pipe=$pipe anon=$anon other=$other"
    } catch (_: Throwable) {
        null
    }

    // xgram: bounded TCP reachability probe — runs in a daemon thread joined with a hard cap so
    // a hanging DNS or a dead host can never stall the snapshot builder
    private fun probe(host: String, port: Int): String {
        val result = arrayOf("fail (timeout)")
        val thread = Thread {
            result[0] = try {
                Socket().use { socket ->
                    val start = SystemClock.elapsedRealtime()
                    socket.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
                    "ok (${SystemClock.elapsedRealtime() - start}ms)"
                }
            } catch (t: Throwable) {
                "fail (${t.javaClass.simpleName})"
            }
        }
        thread.isDaemon = true
        thread.start()
        try {
            thread.join(PROBE_TIMEOUT_MS + 1500L)
        } catch (_: InterruptedException) {
        }
        return result[0]
    }

    // xgram: the root cause of the last crash — the top exception class from the crash log head
    private fun crashReasonLabel(): String? = try {
        val head = readCrashHead(2000) ?: return null
        Regex("[A-Za-z][A-Za-z0-9_\$.]*?(Exception|Error)\\b").find(head)?.value?.substringAfterLast('.')?.take(60)
    } catch (_: Throwable) {
        null
    }

    // xgram: triage order for the [!] problems — the verdict leads with the finding that most
    // likely explains the user-visible problem, instead of raw section emission order
    private fun problemPriority(problem: String): Int = when {
        problem.contains("سالم نیست") -> 0          // db corruption
        problem.contains("باز و بسته می‌شود") -> 1   // restart loop
        problem.contains("خراب شده است: ") -> 2      // repeated crashes
        problem.contains("علت آخرین خرابی") -> 3     // correlated crash root cause
        problem.contains("جواب نداده") -> 4          // ANR
        problem.contains("کمبود حافظه بسته") -> 5    // low-memory kill
        problem.contains("خودش جواب نمی‌دهد") -> 6   // proxy dead
        problem.contains("سرورهای برنامه جواب نمی‌دهند") -> 7
        problem.contains("به سرور وصل نیستند") -> 8  // all DCs stalled
        problem.contains("وصل نمی‌شوند") -> 9        // reachable-but-not-connected
        problem.contains("به اینترنت وصل نیست") -> 10
        problem.contains("تأیید نشده") -> 11         // unvalidated network
        problem.contains("خیلی کم است") -> 12        // storage critical
        problem.contains("در دسترس نیست") -> 13      // external storage
        problem.contains("داغ است") -> 14            // hot battery
        problem.contains("مجبور به کند شدن") -> 15   // thermal severe
        problem.contains("حافظهٔ زیادی گرفته") -> 16 // heavy PSS
        problem.contains("کمبود جدی حافظه") -> 17    // low RAM
        problem.contains("حافظهٔ آزاد گوشی کم") -> 18
        problem.contains("فایل‌های باز") -> 19       // fd pressure
        problem.contains("heap dump") -> 20
        else -> 50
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
                findings?.add("[i] دیتابیس ${db.name} بزرگ شده است (${db.length() / 1048576}MB) — با گذر زمان کار با آن کندتر می‌شود")
            }
            runCatching {
                val wal = File(db.absolutePath + "-wal")
                if (wal.isFile && wal.length() >= WAL_LARGE_MB * 1048576) {
                    walBig++
                    findings?.add("[i] ژورنال دیتابیس ${db.name} به ${wal.length() / 1048576}MB رسیده — پاک‌سازی خودکار آن مدتی انجام نشده")
                }
            }
            if (db.length() > MAX_DB_CHECK_BYTES) {
                append(" check=skipped(too big)\n")
                findings?.add("[i] دیتابیس ${db.name} (${db.length() / 1048576}MB) برای بررسی سلامت خیلی بزرگ است — بررسی رد شد")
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
                        val firstLine = check.lineSequence().firstOrNull().orEmpty().trim().take(120)
                        findings?.add("[!] دیتابیس ${db.name} سالم نیست — احتمال خرابی جدی (نتیجهٔ بررسی: $firstLine). اگر رفتار عجیب می‌بینید: معمول‌ترین راه رفع این است که بعد از کپی گرفتن از چت‌های مهم، از حساب خارج و دوباره وارد شوید تا برنامه دیتابیس را از نو بسازد؛ توجه: چت‌های مخفی با خروج پاک می‌شوند")
                    }
                }
            } catch (t: Throwable) {
                append(" check=busy/failed(").append(t.javaClass.simpleName).append(')')
                findings?.add("[i] بررسی سلامت دیتابیس ${db.name} ممکن نشد (${t.javaClass.simpleName})")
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
    private fun debugArtifactsSection(findings: MutableList<String>? = null, metrics: MutableMap<String, Long>? = null, actions: MutableList<String>? = null): String = buildString {
        runCatching {
            val crash = CrashReporter.getLogFile()
            val crashKb = if (crash.isFile && crash.length() > 0) crash.length() / 1024 else 0L
            metrics?.put("crashLogKb", crashKb)
            if (crashKb > 0) {
                append("CrashLog ").append(crashKb).append("KB mtime=")
                    .append(Instant.ofEpochMilli(crash.lastModified())).append('\n')
                findings?.add("[i] لاگ خرابی روی گوشی موجود است (${crashKb}KB) — ابتدای آن همراه گزارش ارسال می‌شود")
                actions?.add("logs")
                // xgram: deeper look — the root cause class of the last crash, straight from the
                // crash log head; when recent exits show real crashes the two are correlated
                runCatching {
                    val reason = crashReasonLabel()
                    if (reason != null) {
                        append("CrashReason ").append(reason).append('\n')
                        if ((metrics?.get("exitCrashes") ?: 0L) > 0L) {
                            findings?.add("[!] علت آخرین خرابی «$reason» بوده — اگر برنامه پشت‌سرهم بسته می‌شود، ردش همین خرابی است")
                        }
                    }
                }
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
                    findings?.add("[!] فایل حافظهٔ برنامه (heap dump) موجود است (${mb}MB) — نشانهٔ کم‌آوردن حافظه در گذشته و جای زیادی می‌گیرد؛ با پاک کردن لاگ‌ها حذف می‌شود")
                    actions?.add("logs")
                } else {
                    findings?.add("[i] فایل حافظهٔ برنامه (heap dump) موجود است (${mb}MB) — نشانهٔ کم‌آوردن حافظه در گذشته")
                    actions?.add("logs")
                }
            } else {
                append("HeapDump <none>\n")
            }
        }
        runCatching {
            if (LogsHelper.isEnabled()) {
                val log = LogsHelper.currentLogFile()
                append("FilesLog on ").append(log?.let { (it.length() / 1024).toString() + "KB" } ?: "<no file>").append('\n')
                findings?.add("[i] نوشتن لاگ روی فایل روشن است — آخر لاگ همراه گزارش ارسال می‌شود")
            } else {
                append("FilesLog off\n")
            }
        }
        runCatching {
            if (NotificationDebugHelper.isEnabled()) {
                append("NotifyDebug on\n")
                findings?.add("[i] لاگ اشکال‌زدایی اعلان‌ها روشن است — جزئیات پیام‌های نرسیده در لاگ ثبت می‌شود")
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
            findings?.add("[i] تنظیمات برنامه خیلی دست‌کاری شده است ($customized از $total مورد) — اگر رفتار عجیب است، ردش احتمالاً به تغییرهای اخیر تنظیمات می‌رسد")
        }
        "تنظیمات: $customized/$total مورد تغییر کرده\n"
    } catch (t: Throwable) {
        "تنظیمات: وضعیت در دسترس نیست (${t.javaClass.simpleName})\n"
    }

    // xgram: the action plan — a stable "اقدام:" line per finding the user or the dev can
    // act on, keyed by the same substrings problemPriority matches on; findings without a
    // hint simply get no plan line, so the block can never invent advice
    private fun actionHint(finding: String): String? = when {
        finding.contains("سالم نیست") ->
            "بعد از کپی گرفتن از چت‌های مهم، از حساب خارج و دوباره وارد شوید تا دیتابیس از نو ساخته شود؛ اگر رفتار عجیب ماند گزارش بفرستید"
        finding.contains("باز و بسته می‌شود") || finding.contains("خراب شده است: ") || finding.contains("علت آخرین خرابی") ->
            "دکمهٔ «ارسال گزارش به توسعه‌دهنده» را بزنید تا لاگ خرابی همراه گزارش برسد"
        finding.contains("جواب نداده") || finding.contains("کمبود حافظه بسته") ->
            "اگر تکرار شد دکمهٔ «ارسال گزارش» را بزنید؛ کش برنامه را هم پاک کنید"
        finding.contains("خودش جواب نمی‌دهد") || finding.contains("هیچ پروکسی‌ای ذخیره نشده") ->
            "پروکسی سالم را جایگزین کنید یا موقتاً غیرفعالش کنید"
        finding.contains("سرورهای برنامه جواب نمی‌دهند") ->
            "پروکسی روشن کنید؛ اگر پروکسی دارید سرورش را عوض کنید"
        finding.contains("به سرور وصل نیستند") || finding.contains("وصل نمی‌شوند") ->
            "چند دقیقه صبر کنید؛ نشد، از حساب خارج و دوباره وارد شوید تا اتصال تازه شود"
        finding.contains("به اینترنت وصل نیست") ->
            "وای‌فای یا دیتای گوشی را چک کنید و دوباره امتحان کنید"
        finding.contains("تأیید نشده") ->
            "مرورگر را باز کنید تا صفحهٔ ورود شبکه (کپتیو پورتال) بالا بیاید و تأیید کنید"
        finding.contains("خیلی کم است") || finding.contains("حافظهٔ آزاد گوشی کم") ->
            "فضا یا رم را خالی کنید؛ کش برنامه را از همین صفحه پاک کنید"
        finding.contains("در دسترس نیست") ->
            "حافظهٔ جانبی (کارت حافظه) را دوباره جا بزنید"
        finding.contains("داغ است") || finding.contains("مجبور به کند شدن") ->
            "از شارژ جدا کنید و برنامه‌های سنگین را ببندید تا خنک شود"
        finding.contains("حافظهٔ زیادی گرفته") || finding.contains("کمبود جدی حافظه") || finding.contains("فایل‌های بازِ") ->
            "برنامه‌های پس‌زمینه را ببندید؛ اگر مدام تکرار شد گزارش بفرستید"
        finding.contains("heap dump") ->
            "لاگ‌ها و فایل‌های عیب‌یابی را از همین صفحه پاک کنید"
        finding.contains("ناکام مانده") ->
            "پلاگین مشکل‌دار را غیرفعال یا به‌روزرسانی کنید و دوباره امتحان کنید"
        finding.contains("حالت ایمنی") ->
            "پلاگینی که اخیراً نص یا به‌روزرسانی کردید را حذف یا به نسخهٔ قبل برگردانید"
        finding.contains("هم‌گامی ابری") ->
            "در تنظیمات ابر، حساب هم‌گامی را انتخاب کنید"
        finding.contains("دریافت زندهٔ پیام") ->
            "برنامهٔ توزیع‌کنندهٔ push را نصب یا در تنظیمات push انتخاب کنید"
        finding.contains("کش برنامه بزرگ شده است") ->
            "کش را از همین صفحه پاک کنید — به داده‌های شما آسیب نمی‌زند"
        finding.contains("بهینه‌سازی باتری") ->
            "برنامه را از بهینه‌سازی باتری معاف کنید — دکمهٔ تنظیمات باتری همین‌جاست"
        finding.contains("ژورنال دیتابیس") ->
            "اگر در چند بررسی بعدی هم بزرگ ماند گزارش بفرستید؛ معمولاً پاک‌سازی خودکار خودش انجامش می‌دهد"
        else -> null
    }

    // xgram: findings render as "• finding" + indented "اقدام: hint" lines — problems in
    // triage order first, then the notes that have an action; empty when nothing is flagged
    private fun renderActionPlan(findings: List<String>): String = buildString {
        val problems = findings.filter { it.startsWith("[!]") }.sortedBy { problemPriority(it) }
        val notes = findings.filter { it.startsWith("[i]") && actionHint(it) != null }
        for (finding in problems + notes) {
            val hint = actionHint(finding) ?: continue
            append("• ").append(finding.removePrefix("[!]").removePrefix("[i]").trim()).append('\n')
            append("  اقدام: ").append(hint).append('\n')
        }
    }

    // xgram: findings render — hard problems first, informational notes second, and a clean
    // device gets an explicit ok line so an empty analysis can never be mistaken for a bug
    private fun renderFindings(findings: List<String>): String = buildString {
        val problems = findings.filter { it.startsWith("[!]") }.sortedBy { problemPriority(it) }
        val notes = findings.filter { it.startsWith("[i]") }
        if (problems.isEmpty()) {
            append("[ok] هیچ مشکل جدی‌ای دیده نشد — دستگاه، حافظه، فضا، باتری، شبکه، بستن‌های اخیر، دیتابیس، پلاگین‌ها و بخش‌های برنامه همه سالم‌اند\n")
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
