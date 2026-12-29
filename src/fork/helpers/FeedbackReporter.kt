package com.xgram.helpers

import com.xgram.XgConfig
// #if PLUGINS
import com.xgram.helpers.plugins.PluginCrashLog
// #endif
import com.xgram.helpers.update.UpdateHelper
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.BuildVars
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.Utilities
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * xgram: always-on diagnostics — crash reports and full diagnostic snapshots are posted to
 * GitHub Issues on the project repo on their own, without asking. Product decision: the
 * analyzer ships permanently ON, there is no opt-in/out switch and no prompt; the app the
 * user downloaded for free reports back on its own so failures surface without any user
 * effort (the same model as Google/Play and every mainstream telemetry pipeline).
 *
 * What still protects the user (privacy + abuse bounds — none of these are consent):
 * - every payload passes LogRedactor before it leaves the device (tokens, phones, ids, IPs,
 *   emails, usernames, links, proxy credentials) and DiagnosticSnapshot only ever reads
 *   metadata about our own process — never message content;
 * - a looping crash cannot flood the tracker: duplicate signatures are skipped for 24h;
 * - the full snapshot is rate-limited to one per 6-hour window;
 * - sends are silent and best-effort: failures only hit FileLog and are retried on the
 *   next start (the timestamps/signatures are remembered only after a confirmed 2xx).
 *
 * The token constant below is empty in the repo on purpose: apk.yml replaces it at build time
 * from the XG_REPORT_TOKEN Actions secret. That secret must be a fine-grained PAT scoped to
 * Issues:RW on CheginiSoroush/Xgram only — it rides inside the distributed APK, so it must not
 * be able to touch code, settings or anything beyond opening issues. Empty constant keeps the
 * pipeline inert on local builds.
 */
object FeedbackReporter {
    private const val REPORT_TOKEN = ""
    private const val REPORT_REPO = "CheginiSoroush/Xgram"
    private const val REPORT_LABEL = "auto-report"

    private const val CRASH_SNIPPET_CHARS = 20_000
    private const val LOG_TAIL_CHARS = 8_000
    private const val BODY_LIMIT = 60_000
    private const val ISSUE_TITLE_LIMIT = 200
    private const val DUPLICATE_WINDOW_MS = 24 * 60 * 60 * 1000L

    private const val DIAG_WINDOW_MS = 6 * 60 * 60 * 1000L
    private const val DIAG_FILES_TAIL_CHARS = 40_000
    private const val DIAG_CRASH_HEAD_CHARS = 8_000
    private const val CHUNK_CHARS = 55_000
    private const val MAX_CHUNKS = 8
    private const val PLUGIN_CRASH_TAIL_LINES = 120

    private val startupOnce = AtomicBoolean(false)
    private val manualInFlight = AtomicBoolean(false)

    @JvmStatic
    fun configured(): Boolean = REPORT_TOKEN.isNotBlank()

    /**
     * xgram: the single always-on entry point — called from XgHooks.onResume on every app
     * start. Fires at most once per process: the crash report first (if a crash log exists),
     * then the full diagnostics snapshot when the 6-hour window allows it. Silent by design:
     * no dialog, no bulletin, no setting — the report simply goes out.
     */
    fun autoReportAtStartup() {
        if (!configured()) return
        if (!startupOnce.compareAndSet(false, true)) return
        Thread {
            trySendCrash()
            trySendDiagnostics()
        }.start()
    }

    private fun trySendCrash() {
        val crashText = readCrashLog() ?: return
        if (isDuplicate(crashText)) return
        try {
            val (title, body) = compose(crashText)
            var response = post(title, body, withLabel = true)
            // xgram: the auto-report label may not exist yet on a fresh repo — the issues
            // endpoint answers 422 for unknown labels, so retry once without it
            if (response.code == 422) response = post(title, body, withLabel = false)
            if (response.code in 200..299) {
                rememberSent(crashText)
                FileLog.d("xg feedback: auto crash report sent")
            } else {
                FileLog.e("xg feedback: auto crash report failed — " + describeFailure(response))
            }
        } catch (t: Throwable) {
            // xgram: the crash log stays on disk — the next start retries until it lands
            FileLog.e("xg feedback: auto crash report failed", t)
        }
    }

    private fun trySendDiagnostics() {
        if (System.currentTimeMillis() - XgConfig.FEEDBACK_DIAG_LAST_TS.value < DIAG_WINDOW_MS) return
        sendFullDiagnostics()
    }

    /**
     * xgram: manual "send now" from the in-app Analysis screen — the same full snapshot the
     * auto pipeline posts, sent immediately because the user tapped the button (this bypasses
     * the 6-hour auto window, which exists to bound silence-traffic, not explicit requests).
     * Everything else is identical: redaction, chunking, dedupe of any pending crash report
     * and the window timestamp is consumed on a confirmed post. Never throws; runs on its own
     * thread and answers on the UI thread.
     */
    fun sendNow(callback: (Boolean) -> Unit) {
        if (!configured() || !manualInFlight.compareAndSet(false, true)) {
            callback(false)
            return
        }
        Thread {
            var ok = false
            try {
                trySendCrash()
                ok = sendFullDiagnostics()
            } finally {
                manualInFlight.set(false)
            }
            AndroidUtilities.runOnUIThread { callback(ok) }
        }.start()
    }

    /** xgram: the full-snapshot post — one issue + best-effort chunks; true only on a confirmed post */
    private fun sendFullDiagnostics(): Boolean {
        return try {
            val version = try {
                UpdateHelper.getVersionInfoString()
            } catch (_: Throwable) {
                BuildVars.BUILD_VERSION_STRING
            }
            val title = "[diag-report] ${android.os.Build.MODEL} · $version".take(ISSUE_TITLE_LIMIT)
            val body = clampBody(LogRedactor.redact(DiagnosticSnapshot.buildOverview()))
            var response = post(title, body, withLabel = true)
            // xgram: the auto-report label may not exist yet — retry once without it
            if (response.code == 422) response = post(title, body, withLabel = false)
            if (response.code !in 200..299) {
                FileLog.e("xg feedback: diagnostics failed — " + describeFailure(response))
                return false
            }
            // xgram: window consumed on the confirmed post — chunks are best-effort riders
            XgConfig.FEEDBACK_DIAG_LAST_TS.value = System.currentTimeMillis()
            val issueNumber = parseIssueNumber(response)
            if (issueNumber == null) {
                FileLog.e("xg feedback: diagnostics issue number missing in response")
                return false
            }
            val chunks = buildChunks(
                DiagnosticSnapshot.readCrashHead(DIAG_CRASH_HEAD_CHARS)?.let { LogRedactor.redact(it) },
                DiagnosticSnapshot.readFilesLogTail(DIAG_FILES_TAIL_CHARS)?.let { LogRedactor.redact(it) },
                DiagnosticSnapshot.readLogcat()?.let { LogRedactor.redact(it) },
                LogRedactor.redact(DiagnosticSnapshot.buildConfigDump()),
                pluginCrashTail(),
            )
            for (chunk in chunks) {
                val result = postComment(issueNumber, chunk)
                if (result.code !in 200..299) {
                    FileLog.e("xg feedback: diagnostics chunk failed — " + describeFailure(result))
                    break
                }
            }
            FileLog.d("xg feedback: diagnostics sent (${chunks.size} chunks)")
            true
        } catch (t: Throwable) {
            FileLog.e("xg feedback: diagnostics failed", t)
            false
        }
    }

    /** xgram: the plugin engine has its own guard log — plugin failures must ride along */
    private fun pluginCrashTail(): String? {
        // #if PLUGINS
        return PluginCrashLog.tail(PLUGIN_CRASH_TAIL_LINES)
            .takeIf { it.isNotBlank() }
            ?.let { LogRedactor.redact(it) }
        // #else
        return null
        // #endif
    }

    private fun buildChunks(crashHead: String?, filesTail: String?, logcat: String?, configDump: String?, pluginCrashTail: String?): List<String> {
        val chunks = mutableListOf<String>()
        crashHead?.let { chunks += chunkSection("crash log head — لاگ خرابی", it) }
        filesTail?.let { chunks += chunkSection("app log tail — آخر لاگ برنامه", it) }
        logcat?.let { chunks += chunkSection("logcat — لاگ اندروید", it) }
        configDump?.takeIf { it.isNotBlank() }?.let { chunks += chunkSection("xgram config — تنظیمات برنامه", it) }
        // xgram: the plugin engine has its own guard log — plugin failures must ride along
        pluginCrashTail?.let { chunks += chunkSection("plugin crash log tail — آخر لاگ خرابی پلاگین", it) }
        if (chunks.size > MAX_CHUNKS) {
            val kept = chunks.take(MAX_CHUNKS).toMutableList()
            kept[kept.lastIndex] = kept.last() + "\n\n(چند بخش آخر به‌خاطر محدودیت حجم حذف شد)"
            return kept
        }
        return chunks
    }

    private fun chunkSection(header: String, text: String): List<String> {
        val parts = splitAtLineBoundaries(text, CHUNK_CHARS)
        return parts.mapIndexed { index, part ->
            val headerLine = if (parts.size == 1) "### $header" else "### $header (part ${index + 1}/${parts.size})"
            "$headerLine\n```text\n$part\n```"
        }
    }

    private fun splitAtLineBoundaries(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = mutableListOf<String>()
        val current = StringBuilder()
        for (line in text.lineSequence()) {
            var line = line
            while (line.length > maxChars) {
                if (current.isNotEmpty()) {
                    out.add(current.toString())
                    current.setLength(0)
                }
                out.add(line.take(maxChars))
                line = line.substring(maxChars)
            }
            if (current.isNotEmpty() && current.length + line.length + 1 > maxChars) {
                out.add(current.toString())
                current.setLength(0)
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }

    private fun compose(crashText: String): Pair<String, String> {
        val label = CrashReporter.getCrashErrorName() ?: "crash"
        val version = try {
            UpdateHelper.getVersionInfoString()
        } catch (_: Throwable) {
            BuildVars.BUILD_VERSION_STRING
        }
        val title = "[auto-report] $label · ${android.os.Build.MODEL} · $version".take(ISSUE_TITLE_LIMIT)
        val body = buildString {
            append("### system — مشخصات دستگاه\n```text\n").append(LogRedactor.redact(version + "\n" + SystemInfo.build())).append("\n```\n\n")
            // xgram: compact runtime probe (memory/battery/network) rides along with every report
            append(LogRedactor.redact(DiagnosticSnapshot.buildCompact())).append("\n")
            append("### crash log — لاگ خرابی\n```text\n").append(LogRedactor.redact(crashText)).append("\n```\n\n")
            readLogTail()?.let { tail ->
                append("### log tail — آخر لاگ برنامه\n```text\n").append(LogRedactor.redact(tail)).append("\n```\n")
            }
        }
        return title to clampBody(body)
    }

    private fun clampBody(body: String): String =
        if (body.length <= BODY_LIMIT) body
        else body.take(BODY_LIMIT) + "\n…(بقیهٔ گزارش به‌خاطر حجم بریده شد)"

    private fun authHeaders(): Map<String, String> = mapOf(
        "Accept" to "application/vnd.github+json",
        "Authorization" to "Bearer $REPORT_TOKEN",
        "X-GitHub-Api-Version" to "2022-11-28",
        "Content-Type" to "application/json; charset=utf-8",
    )

    private fun post(title: String, body: String, withLabel: Boolean): Http.Response {
        val payload = JSONObject().apply {
            put("title", title)
            put("body", body)
            if (withLabel) put("labels", JSONArray().put(REPORT_LABEL))
        }.toString()
        return Http.request(
            "https://api.github.com/repos/$REPORT_REPO/issues",
            method = "POST",
            headers = authHeaders(),
            body = payload.toByteArray(Charsets.UTF_8),
            connectTimeout = 10_000,
            readTimeout = 20_000,
        )
    }

    private fun postComment(issueNumber: Int, body: String): Http.Response {
        val payload = JSONObject().put("body", body).toString()
        return Http.request(
            "https://api.github.com/repos/$REPORT_REPO/issues/$issueNumber/comments",
            method = "POST",
            headers = authHeaders(),
            body = payload.toByteArray(Charsets.UTF_8),
            connectTimeout = 10_000,
            readTimeout = 20_000,
        )
    }

    private fun parseIssueNumber(response: Http.Response): Int? = try {
        JSONObject(response.body).optInt("number", -1).takeIf { it > 0 }
    } catch (_: Throwable) {
        null
    }

    private fun describeFailure(response: Http.Response): String = try {
        val json = JSONObject(response.body)
        "HTTP ${response.code}: ${json.optString("message").ifEmpty { "no message" }}"
    } catch (_: Throwable) {
        "HTTP ${response.code}"
    }

    private fun readCrashLog(): String? = try {
        val file = CrashReporter.getLogFile()
        if (!file.exists() || file.length() == 0L) {
            null
        } else {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                val bytes = ByteArray(minOf(len, CRASH_SNIPPET_CHARS.toLong()).toInt())
                raf.readFully(bytes)
                String(bytes, Charsets.UTF_8)
            }
        }
    } catch (_: Throwable) {
        null
    }

    // xgram: mirrors CrashReporter's tail approach — logs are only written when debug logging
    // is on, so without it the auto report still carries SystemInfo + the runtime probe
    private fun readLogTail(): String? {
        if (!LogsHelper.isEnabled()) return null
        return try {
            val file = LogsHelper.currentLogFile() ?: return null
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                if (len == 0L) return null
                val start = (len - LOG_TAIL_CHARS).coerceAtLeast(0)
                raf.seek(start)
                val bytes = ByteArray((len - start).toInt())
                raf.readFully(bytes)
                val text = String(bytes, Charsets.UTF_8)
                if (start > 0) text.substringAfter('\n', text) else text
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun crashSignature(crashText: String): String = try {
        val digest = MessageDigest.getInstance("SHA-256").digest(crashText.take(4000).toByteArray(Charsets.UTF_8))
        Utilities.bytesToHex(digest).take(16)
    } catch (_: Throwable) {
        ""
    }

    private fun isDuplicate(crashText: String): Boolean {
        val sig = crashSignature(crashText)
        if (sig.isEmpty()) return false
        return XgConfig.FEEDBACK_LAST_SIG.value == sig &&
            System.currentTimeMillis() - XgConfig.FEEDBACK_LAST_TS.value < DUPLICATE_WINDOW_MS
    }

    private fun rememberSent(crashText: String) {
        val sig = crashSignature(crashText)
        if (sig.isEmpty()) return
        XgConfig.FEEDBACK_LAST_SIG.value = sig
        XgConfig.FEEDBACK_LAST_TS.value = System.currentTimeMillis()
    }
}
