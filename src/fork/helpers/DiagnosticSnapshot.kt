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
 */
object DiagnosticSnapshot {

    private const val MAX_LOGCAT_LINES = 2500
    private const val MAX_LOGCAT_BYTES = 256 * 1024
    private const val MAX_DB_CHECK_BYTES = 200L * 1024 * 1024
    private const val MAX_DB_FILES = 5

    fun buildCompact(): String = buildString {
        append("### runtime\n```text\n")
        append(memorySection())
        append(batterySection())
        append(networkSection())
        append("```\n")
    }

    fun buildOverview(): String = buildString {
        append("### identity\n```text\n").append(identitySection()).append("```\n\n")
        append("### runtime\n```text\n")
        append(memorySection())
        append(storageSection())
        append(batterySection())
        append(networkSection())
        append("```\n\n")
        append("### recent exits\n```text\n").append(exitHistorySection()).append("```\n\n")
        append("### db health (structure only)\n```text\n").append(dbHealthSection()).append("```\n\n")
        // xgram: every functional domain of the fork reports its live state — the manifest
        // inside AppSections guarantees no section can be missing from the report
        append(AppSections.build())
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

    private fun identitySection(): String = buildString {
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

    private fun memorySection(): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            append("RAM avail=").append(mi.availMem / 1048576).append("MB total=").append(mi.totalMem / 1048576)
                .append("MB low=").append(mi.lowMemory)
                .append(" threshold=").append(mi.threshold / 1048576).append("MB\n")
        }
        runCatching {
            val dmi = Debug.MemoryInfo()
            Debug.getMemoryInfo(dmi)
            val pss = if (Build.VERSION.SDK_INT >= 23) dmi.totalPss else -1
            append("Process PSS=").append(pss).append("KB native=").append(dmi.nativePrivateDirty)
                .append("KB dalvik=").append(dmi.dalvikPrivateDirty).append("KB\n")
        }
        runCatching {
            append("Threads=").append(readProcStatusField("Threads")).append(" FDs=")
                .append(File("/proc/self/fd").list()?.size ?: -1).append('\n')
        }
    }

    private fun storageSection(): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val sf = StatFs(ctx.filesDir.absolutePath)
            append("DataDir avail=").append(sf.availableBytes / 1048576)
                .append("MB total=").append(sf.totalBytes / 1048576).append("MB\n")
        }
        runCatching {
            append("CacheSize=").append(dirSize(ctx.cacheDir) / 1048576).append("MB\n")
        }
        runCatching {
            append("External ").append(Environment.getExternalStorageState()).append('\n')
        }
    }

    private fun batterySection(): String = buildString {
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
        }
        if (Build.VERSION.SDK_INT >= 29) runCatching {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            append("Thermal=").append(thermalName(pm?.currentThermalStatus ?: 0)).append('\n')
        }
    }

    private fun networkSection(): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            if (caps == null) {
                append("Network <none>\n")
            } else {
                val labels = mutableListOf<String>()
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) labels.add("wifi")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) labels.add("cellular")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) labels.add("vpn")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) labels.add("ethernet")
                append("Network ").append(labels.joinToString("+").ifEmpty { "other" })
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) append(" metered")
                append('\n')
            }
        }
        // xgram: proxy presence only — never user/password/secret of the saved proxies
        runCatching {
            append("Proxy enabled=").append(SharedConfig.isProxyEnabled())
                .append(" saved=").append(SharedConfig.proxyList.size).append('\n')
        }
        runCatching {
            val states = mutableListOf<String>()
            for (acc in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                if (UserConfig.getInstance(acc).isClientActivated) {
                    states.add("acc$acc=${connectionLabel(ConnectionsManager.getInstance(acc).connectionState)}")
                }
            }
            if (states.isNotEmpty()) append("DC link ").append(states.joinToString(" ")).append('\n')
        }
    }

    private fun connectionLabel(state: Int): String = when (state) {
        ConnectionsManager.ConnectionStateConnected -> "connected"
        else -> "state=$state"
    }

    private fun exitHistorySection(): String = buildString {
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
            return@buildString
        }
        for (exit in exits) {
            runCatching {
                append("reason=").append(exitReasonName(exit.reason))
                val wall = runCatching { exit.timestamp }.getOrDefault(-1L)
                if (wall > 0) append(" at=").append(Instant.ofEpochMilli(wall))
                val desc = runCatching { exit.description }.getOrNull().orEmpty().take(300)
                if (desc.isNotEmpty()) append(" desc=").append(desc.replace('\n', ' '))
                append('\n')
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

    private fun dbHealthSection(): String = buildString {
        val ctx = ApplicationLoader.applicationContext
        val dirs = listOfNotNull(ctx.filesDir, ctx.getDatabasePath("x").parentFile).distinct()
        val dbs = dirs.flatMap { dir ->
            dir.listFiles { f -> f.isFile && f.name.endsWith(".db") }.orEmpty().toList()
        }.distinctBy { it.absolutePath }.sortedByDescending { it.length() }.take(MAX_DB_FILES)
        if (dbs.isEmpty()) {
            append("<no .db files found>\n")
            return@buildString
        }
        for (db in dbs) {
            append(db.name).append(" size=").append(db.length() / 1048576).append("MB")
            if (db.length() > MAX_DB_CHECK_BYTES) {
                append(" check=skipped(too big)\n")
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
                }
            } catch (t: Throwable) {
                append(" check=busy/failed(").append(t.javaClass.simpleName).append(')')
            }
            append('\n')
        }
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
