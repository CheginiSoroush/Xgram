package com.xgram.helpers

import android.app.Activity
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.xgram.XgConfig
import com.xgram.helpers.update.UpdateHelper
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.BuildVars
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * xgram: posts user-triggered crash/log reports straight to GitHub Issues on the project repo.
 *
 * Consent-first by design — nothing is uploaded silently: every send goes through an explicit
 * dialog, the payload is passed through LogRedactor (tokens, phones, ids, IPs, …) before it
 * leaves the device, and duplicate crash signatures are skipped for a 24-hour window so one
 * looping crash cannot flood the tracker.
 *
 * The token constant below is empty in the repo on purpose: apk.yml replaces it at build time
 * from the XG_REPORT_TOKEN Actions secret. That secret must be a fine-grained PAT scoped to
 * Issues:RW on CheginiSoroush/Xgram only — it rides inside the distributed APK, so it must not
 * be able to touch code, settings or anything beyond opening issues. Empty constant keeps every
 * entry point hidden on local builds.
 */
object FeedbackReporter {
    private const val REPORT_TOKEN = ""
    private const val REPORT_REPO = "CheginiSoroush/Xgram"
    private const val REPORT_LABEL = "auto-report"

    private const val CRASH_SNIPPET_CHARS = 20_000
    private const val LOG_TAIL_CHARS = 8_000
    private const val NOTE_CHARS = 2_000
    private const val BODY_LIMIT = 60_000
    private const val ISSUE_TITLE_LIMIT = 200
    private const val DUPLICATE_WINDOW_MS = 24 * 60 * 60 * 1000L

    @JvmStatic
    fun configured(): Boolean = REPORT_TOKEN.isNotBlank()

    fun promptAndSend(activity: Activity, includeCrash: Boolean, onResult: ((sent: Boolean) -> Unit)? = null) {
        if (!configured()) return
        try {
            val message = TextView(activity).apply {
                text = LocaleController.getString(R.string.XgFeedbackConsentText)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            }
            val note = EditText(activity).apply {
                hint = LocaleController.getString(R.string.XgFeedbackNoteHint)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                maxLines = 4
            }
            val wrap = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(AndroidUtilities.dp(24f), AndroidUtilities.dp(8f), AndroidUtilities.dp(24f), 0)
                addView(message)
                addView(
                    note,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = AndroidUtilities.dp(16f)
                    }
                )
            }
            AlertDialog.Builder(activity)
                .setTitle(LocaleController.getString(R.string.XgFeedbackConsentTitle))
                .setView(wrap)
                .setPositiveButton(LocaleController.getString(R.string.XgFeedbackSend)) { _, _ ->
                    send(activity, includeCrash, note.text.toString().trim(), onResult)
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .show()
        } catch (t: Throwable) {
            // xgram: a theme/resource hiccup must cost the dialog, not the caller
            FileLog.e("xg feedback: consent dialog failed to open", t)
        }
    }

    private fun send(activity: Activity, includeCrash: Boolean, note: String, onResult: ((sent: Boolean) -> Unit)?) {
        val progress = try {
            AlertDialog.Builder(activity)
                .setMessage(LocaleController.getString(R.string.XgFeedbackSending))
                .show()
        } catch (_: Throwable) {
            null
        }
        Thread {
            var ok = false
            var duplicate = false
            var detail: String? = null
            try {
                val crashText = if (includeCrash) readCrashLog() else null
                if (includeCrash && crashText == null) {
                    detail = LocaleController.getString(R.string.XgFeedbackNothingToSend)
                } else if (includeCrash && isDuplicate(crashText!!)) {
                    duplicate = true
                } else {
                    val (title, body) = compose(includeCrash, crashText, note)
                    var response = post(title, body, withLabel = true)
                    // xgram: the auto-report label may not exist yet on a fresh repo — the issues
                    // endpoint answers 422 for unknown labels, so retry once without it
                    if (response.code == 422) response = post(title, body, withLabel = false)
                    ok = response.code in 200..299
                    if (!ok) detail = describeFailure(response)
                    if (ok && crashText != null) rememberSent(crashText)
                }
            } catch (t: Throwable) {
                FileLog.e("xg feedback: send failed", t)
                detail = t.javaClass.simpleName
            }
            val sent = ok
            val wasDuplicate = duplicate
            val failDetail = detail
            AndroidUtilities.runOnUIThread {
                try {
                    progress?.dismiss()
                } catch (_: Throwable) {}
                try {
                    val bulletins = BulletinFactory.global()
                    when {
                        sent -> bulletins.createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.XgFeedbackSent)).show()
                        wasDuplicate -> bulletins.createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.XgFeedbackDuplicate)).show()
                        else -> bulletins.createErrorBulletin(LocaleController.getString(R.string.XgFeedbackFailed).format(failDetail ?: "unknown")).show()
                    }
                } catch (_: Throwable) {}
                onResult?.invoke(sent)
            }
        }.start()
    }

    private fun compose(includeCrash: Boolean, crashText: String?, note: String): Pair<String, String> {
        val errorName = if (includeCrash) CrashReporter.getCrashErrorName() else null
        val label = errorName ?: if (includeCrash) "crash" else "logs"
        val version = try {
            UpdateHelper.getVersionInfoString()
        } catch (_: Throwable) {
            BuildVars.BUILD_VERSION_STRING
        }
        val title = "[auto-report] $label · ${android.os.Build.MODEL} · $version".take(ISSUE_TITLE_LIMIT)
        val body = buildString {
            if (note.isNotEmpty()) {
                append("### user note\n").append(LogRedactor.redact(note.take(NOTE_CHARS))).append("\n\n")
            }
            append("### system\n```text\n").append(LogRedactor.redact(version + "\n" + SystemInfo.build())).append("\n```\n\n")
            if (crashText != null) {
                append("### crash log\n```text\n").append(LogRedactor.redact(crashText)).append("\n```\n\n")
            }
            readLogTail()?.let { tail ->
                append("### log tail\n```text\n").append(LogRedactor.redact(tail)).append("\n```\n")
            }
        }
        return title to clampBody(body)
    }

    private fun clampBody(body: String): String =
        if (body.length <= BODY_LIMIT) body
        else body.take(BODY_LIMIT) + "\n…(truncated)"

    private fun post(title: String, body: String, withLabel: Boolean): Http.Response {
        val payload = JSONObject().apply {
            put("title", title)
            put("body", body)
            if (withLabel) put("labels", JSONArray().put(REPORT_LABEL))
        }.toString()
        val headers = mapOf(
            "Accept" to "application/vnd.github+json",
            "Authorization" to "Bearer $REPORT_TOKEN",
            "X-GitHub-Api-Version" to "2022-11-28",
            "Content-Type" to "application/json; charset=utf-8",
        )
        return Http.request(
            "https://api.github.com/repos/$REPORT_REPO/issues",
            method = "POST",
            headers = headers,
            body = payload.toByteArray(Charsets.UTF_8),
            connectTimeout = 10_000,
            readTimeout = 20_000,
        )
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
    // is on, so without it the manual send still carries SystemInfo + the user note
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
