package com.xgram.helpers

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.ApplicationLoader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * xgram: on-device memory for the auto-analysis — every full snapshot pass (report or Analysis
 * screen) is recorded here, bounded to the last MAX_ENTRIES checks, and the current frame is
 * compared with the previous recorded one so the trend block can answer the question a single
 * frame cannot: "is this getting better or worse?".
 *
 * What is kept per check (numeric metadata only, same privacy bar as DiagnosticSnapshot):
 * - the key metrics the analysis thresholds act on (RAM, PSS, FDs, storage, cache, battery
 *   temperature, connected DCs, recent exits, db integrity, artifact sizes, config drift);
 * - the problem tags ([!] findings reduced to their stable prefix) so new and resolved
 *   problems can be diffed between checks.
 *
 * Privacy: everything stays in the app's own private preferences and never leaves the device
 * through this file; when a report carries the trend block, it is a compact rendered summary
 * that passes LogRedactor with the rest of the payload. Recording is throttled (MIN_INTERVAL_MS)
 * so rapid refresh taps cannot fill the history with duplicate frames — a throttled pass is
 * still rendered, just compared against the last stored frame instead of replacing it. Every
 * path is total (runCatching): a history failure must never break the snapshot itself.
 */
object AnalysisHistory {

    private const val PREF_FILE = "xg_analysis_history"
    private const val KEY_ENTRIES = "entries"
    private const val MAX_ENTRIES = 20
    private const val MIN_INTERVAL_MS = 2L * 60 * 1000
    private const val SHOWN_ENTRIES = 5
    private const val MAX_TAG_LEN = 72

    // xgram: delta reporting policy per metric — label shown in the trend block, the smallest
    // change worth a line (below it the movement is noise), and which direction is "worse"
    // (+1 rising is worse, -1 falling is worse, 0 no direction — informational only)
    private class Metric(val label: String, val unit: String, val epsilon: Long, val badWhenRising: Int)

    private val METRICS = mapOf(
        "score" to Metric("نمرهٔ سلامت", "", 1, -1),
        "ramAvailMb" to Metric("رم آزاد گوشی", "MB", 64, -1),
        "pssKb" to Metric("حافظهٔ برنامه", "MB", 32768, 1),
        "fds" to Metric("فایل‌های باز", "", 25, 1),
        "storageAvailMb" to Metric("فضای خالی گوشی", "MB", 128, -1),
        "cacheMb" to Metric("کش برنامه", "MB", 32, 1),
        "battTempTenths" to Metric("دمای باتری", "C", 15, 1),
        "dcConnected" to Metric("حساب‌های وصل", "", 1, -1),
        "exitCrashes" to Metric("بستن‌های اخیر: خرابی", "", 1, 1),
        "exitAnrs" to Metric("بستن‌های اخیر: جواب‌ندادن", "", 1, 1),
        "exitLowMem" to Metric("بستن‌های اخیر: کمبود حافظه", "", 1, 1),
        "dbBad" to Metric("خرابی دیتابیس", "", 1, 1),
        "dbWalBig" to Metric("ژورنال‌های بزرگ دیتابیس", "", 1, 1),
        "crashLogKb" to Metric("لاگ خرابی", "KB", 64, 1),
        "heapDumpMb" to Metric("فایل حافظه", "MB", 8, -1),
        "configCustomized" to Metric("تنظیمات تغییرکرده", "", 1, 0),
    )

    // xgram: boolean states — any flip between two checks is worth a trend line
    private data class Binary(val label: String, val onWord: String, val offWord: String, val badWhenOn: Int)

    private val BINARIES = mapOf(
        "powerSaver" to Binary("صرفه‌جویی باتری", "روشن", "خاموش", 1),
        "proxyOn" to Binary("پروکسی", "فعال", "غیرفعال", 0),
        "netValidated" to Binary("اینترنت تأییدشده", "بله", "نه", -1),
        "battOpt" to Binary("معاف از بهینه‌سازی باتری", "بله", "نه", -1),
    )

    private class Entry(
        val ts: Long,
        val metrics: Map<String, Long>,
        val tags: List<String>,
        val problems: Int,
        val notes: Int,
    )

    /**
     * xgram: single entry point for a snapshot pass — records this check (throttled, bounded)
     * and renders the trend block against the previous stored frame. Returns "" when anything
     * fails so the caller can omit the block entirely.
     */
    fun recordAndRender(findings: List<String>, metrics: Map<String, Long>): String = try {
        val now = System.currentTimeMillis()
        val tags = problemTagsOf(findings)
        val before = readEntries().firstOrNull()
        val appended = before == null || now - before.ts >= MIN_INTERVAL_MS
        // xgram: the health score rides the metrics map — one number 0..100 that sums up the
        // whole frame, so both the trend deltas and the report triage compare checks at a glance
        val withScore = LinkedHashMap(metrics)
        withScore["score"] = scoreOf(findings).toLong()
        if (appended) {
            appendEntry(Entry(now, withScore, tags, problemsOf(findings).size, notesOf(findings).size))
        }
        render(now, withScore, tags, appended)
    } catch (_: Throwable) {
        ""
    }

    // ---- rendering -----------------------------------------------------------------------

    private fun render(now: Long, metrics: Map<String, Long>, tags: List<String>, appended: Boolean): String {
        val entries = readEntries()
        if (entries.isEmpty()) return ""
        // xgram: the baseline is the frame BEFORE this pass — when this pass was just recorded
        // it sits at index 0 and the comparison must use index 1, otherwise a fresh entry would
        // always render a fake "no significant change" against itself
        val baseline = if (appended) entries.getOrNull(1) else entries.firstOrNull()
        return buildString {
            append("بررسی‌های ثبت‌شده: ${entries.size} (روی خودِ گوشی؛ $MAX_ENTRIES مورد آخر نگه داشته می‌شود)\n")
            if (baseline == null) {
                append("این اولین بررسی ثبت‌شده است — روند از بررسی بعدی نشان داده می‌شود\n")
            } else {
                val ageMin = (now - baseline.ts) / 60000
                append("در مقایسه با بررسی قبلی (")
                append(if (ageMin <= 0) "کمتر از ۱ دقیقه پیش" else "$ageMin دقیقه پیش")
                append("):\n")
                val lines = deltaLines(baseline, metrics) + flipLines(baseline, metrics) +
                    tagDiffLines(baseline, tags) + recurrenceLines(tags, entries)
                if (lines.isEmpty()) {
                    append("  تغییر مهمی نسبت به قبل نبوده\n")
                } else {
                    for (line in lines) append("  ").append(line).append('\n')
                }
            }
            append("بررسی‌های اخیر:\n")
            for (entry in entries.take(SHOWN_ENTRIES)) {
                append("  ").append(entryLine(entry)).append('\n')
            }
        }
    }

    private fun deltaLines(baseline: Entry, metrics: Map<String, Long>): List<String> {
        val lines = mutableListOf<String>()
        for ((key, metric) in METRICS) {
            val a = baseline.metrics[key] ?: continue
            val b = metrics[key] ?: continue
            val diff = b - a
            if (kotlin.math.abs(diff) < metric.epsilon) continue
            val qual = when {
                metric.badWhenRising == 0 -> "اطلاع"
                diff > 0 && metric.badWhenRising > 0 -> "بدتر"
                diff < 0 && metric.badWhenRising < 0 -> "بدتر"
                else -> "بهتر"
            }
            lines.add(
                metric.label + " " + formatValue(key, a) + "→" + formatValue(key, b) +
                    " (" + qual + ", " + signedDelta(key, diff) + ")",
            )
        }
        return lines
    }

    private fun flipLines(baseline: Entry, metrics: Map<String, Long>): List<String> {
        val lines = mutableListOf<String>()
        for ((key, spec) in BINARIES) {
            val a = baseline.metrics[key] ?: continue
            val b = metrics[key] ?: continue
            if (a == b) continue
            val diff = b - a
            val qual = when {
                spec.badWhenOn == 0 -> ""
                diff > 0 && spec.badWhenOn > 0 -> " (بدتر)"
                diff < 0 && spec.badWhenOn < 0 -> " (بدتر)"
                else -> " (بهتر)"
            }
            val word = { v: Long -> if (v != 0L) spec.onWord else spec.offWord }
            lines.add(spec.label + " " + word(a) + "→" + word(b) + qual)
        }
        return lines
    }

    // xgram: recurrence — a problem that keeps coming back across checks is qualitatively
    // different from a one-off blip; the trend block says so explicitly instead of leaving
    // the reader to scroll through the per-check lines and notice it themselves
    private fun recurrenceLines(tags: List<String>, entries: List<Entry>): List<String> {
        if (tags.isEmpty() || entries.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        for (tag in tags.distinct()) {
            val hits = entries.count { it.tags.contains(tag) }
            if (hits >= 2) lines.add("تکرارشونده: «$tag» — در $hits از ${entries.size} بررسیِ ثبت‌شده حاضر بوده است")
        }
        return lines
    }

    // xgram: "new problems" = problem tags present now that were absent at the baseline;
    // "no longer flagged" = the reverse. Notes never escalate into these lines.
    private fun tagDiffLines(baseline: Entry, tags: List<String>): List<String> {
        val lines = mutableListOf<String>()
        val newTags = tags.filter { it !in baseline.tags }
        if (newTags.isNotEmpty()) {
            lines.add("مشکل‌های تازه از بررسی قبل: " + newTags.joinToString("; "))
        }
        val resolved = baseline.tags.filter { it !in tags }
        if (resolved.isNotEmpty()) {
            lines.add("از بررسی قبل دیگر علامت نمی‌خورند (بهتر شدند): " + resolved.joinToString("; "))
        }
        return lines
    }

    private fun signedDelta(key: String, diff: Long): String = when (key) {
        "pssKb" -> (if (diff > 0) "+" else "") + diff / 1024 + "MB"
        "battTempTenths" -> (if (diff > 0) "+" else "") + diff / 10.0 + "C"
        else -> (if (diff > 0) "+" else "") + diff + METRICS[key]?.unit.orEmpty()
    }

    private fun formatValue(key: String, value: Long): String = when (key) {
        "pssKb" -> "${value / 1024}MB"
        "battTempTenths" -> "${value / 10.0}C"
        else -> "$value${METRICS[key]?.unit.orEmpty()}"
    }

    private fun entryLine(entry: Entry): String = buildString {
        append(entryTime(entry.ts))
        if (entry.problems > 0) {
            append(" [!]").append(entry.problems)
            entry.tags.firstOrNull()?.let { append(" بدترین: ").append(it) }
        } else if (entry.notes > 0) {
            append(" [i]").append(entry.notes)
        } else {
            append(" [ok]")
        }
        entry.metrics["score"]?.let { append(" · نمرهٔ ").append(it) }
    }

    private fun entryTime(ts: Long): String = try {
        SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(ts))
    } catch (_: Throwable) {
        ts.toString()
    }

    // ---- findings to stable tags ---------------------------------------------------------

    // xgram: a finding's dynamic part (the exact numbers) changes every run; the prefix before
    // the first ':', '—' or '(' is stable enough to diff between checks
    private fun tagOf(finding: String): String {
        val body = if (finding.startsWith("[!]")) finding.removePrefix("[!]").trim()
        else finding.removePrefix("[i]").trim()
        val cut = body.indexOfAny(charArrayOf(':', '—', '('))
        val stable = if (cut > 0) body.substring(0, cut) else body
        return stable.trim().take(MAX_TAG_LEN)
    }

    private fun problemsOf(findings: List<String>): List<String> = findings.filter { it.startsWith("[!]") }
    private fun notesOf(findings: List<String>): List<String> = findings.filter { it.startsWith("[i]") }
    private fun problemTagsOf(findings: List<String>): List<String> = problemsOf(findings).map { tagOf(it) }

    /**
     * xgram: deterministic health score — starts at 100; every hard problem subtracts by how
     * disruptive it is (data loss > crashes > stalls > degraded), notes subtract 2, floor 5.
     * Pure arithmetic over the findings, total (never throws) and stable across devices, so
     * the score is comparable between checks and between reports.
     */
    fun scoreOf(findings: List<String>): Int = try {
        var score = 100
        for (problem in problemsOf(findings)) {
            score -= when {
                problem.contains("سالم نیست") -> 20
                problem.contains("باز و بسته می‌شود") || problem.contains("خراب شده است: ") -> 18
                problem.contains("جواب نداده") || problem.contains("کمبود حافظه بسته") -> 15
                problem.contains("سرورهای برنامه جواب نمی‌دهند") || problem.contains("به سرور وصل نیستند") ||
                    problem.contains("خودش جواب نمی‌دهد") || problem.contains("علت آخرین خرابی") -> 12
                problem.contains("خیلی کم است") || problem.contains("به اینترنت وصل نیست") ||
                    problem.contains("کمبود جدی حافظه") || problem.contains("هیچ پروکسی‌ای ذخیره نشده") ||
                    problem.contains("حالت ایمنی") -> 10
                problem.contains("حافظهٔ زیادی گرفته") || problem.contains("فایل‌های بازِ") ||
                    problem.contains("داغ است") || problem.contains("مجبور به کند شدن") ||
                    problem.contains("حافظهٔ آزاد گوشی کم") || problem.contains("ناکام مانده") ||
                    problem.contains("وصل نمی‌شوند") -> 8
                problem.contains("تأیید نشده") || problem.contains("در دسترس نیست") ||
                    problem.contains("heap dump") || problem.contains("هم‌گامی ابری") ||
                    problem.contains("دریافت زندهٔ پیام") -> 6
                else -> 10
            }
        }
        score -= notesOf(findings).size * 2
        score.coerceIn(5, 100)
    } catch (_: Throwable) {
        100
    }

    // ---- storage -------------------------------------------------------------------------

    private fun prefs() = ApplicationLoader.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    private fun readEntries(): List<Entry> = try {
        val raw = prefs().getString(KEY_ENTRIES, null) ?: return emptyList()
        val array = JSONArray(raw)
        val out = mutableListOf<Entry>()
        for (i in 0 until array.length()) {
            runCatching {
                val obj = array.getJSONObject(i)
                val metrics = mutableMapOf<String, Long>()
                val m = obj.getJSONObject("m")
                for (key in m.keys()) metrics[key] = m.getLong(key)
                val tags = mutableListOf<String>()
                val t = obj.getJSONArray("t")
                for (j in 0 until t.length()) tags.add(t.getString(j))
                out.add(
                    Entry(
                        ts = obj.getLong("ts"),
                        metrics = metrics,
                        tags = tags,
                        problems = obj.optInt("p", 0),
                        notes = obj.optInt("i", 0),
                    ),
                )
            }
        }
        out
    } catch (_: Throwable) {
        emptyList()
    }

    private fun appendEntry(entry: Entry) {
        val array = try {
            JSONArray(prefs().getString(KEY_ENTRIES, null) ?: "[]")
        } catch (_: Throwable) {
            JSONArray()
        }
        val obj = JSONObject()
        obj.put("ts", entry.ts)
        obj.put("p", entry.problems)
        obj.put("i", entry.notes)
        obj.put("t", JSONArray(entry.tags))
        val m = JSONObject()
        for ((key, value) in entry.metrics) m.put(key, value)
        obj.put("m", m)
        val out = JSONArray()
        out.put(obj)
        for (i in 0 until array.length()) {
            if (out.length() >= MAX_ENTRIES) break
            out.put(array.getJSONObject(i))
        }
        prefs().edit().putString(KEY_ENTRIES, out.toString()).apply()
    }
}
