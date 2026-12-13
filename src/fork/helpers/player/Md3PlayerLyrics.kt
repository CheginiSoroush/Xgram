package com.xgram.helpers.player

import android.text.TextUtils
import android.util.LruCache
import com.xgram.helpers.translate.engine.ProviderConfigException
import com.xgram.helpers.translate.engine.httpJson
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildVars
import org.telegram.messenger.DispatchQueue
import org.telegram.messenger.Utilities
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

class Md3Lyrics internal constructor(
    val lines: List<Line>,
    val synced: Boolean,
    val instrumental: Boolean,
    val online: Boolean,
    // xgram: word-level karaoke timing when the source provides <mm:ss.xx> tags (LRC or lrcmux json)
    val provider: String? = null,
) {
    class Line(val time: Long, val text: String, val words: List<Word>? = null) {
        // xgram: returns active word index + eased within-word fraction for karaoke fill; null when no word timing
        fun wordAt(ms: Long): Pair<Int, Float>? {
            val ws = words ?: return null
            if (ws.isEmpty()) return null
            if (ms < ws[0].start) return 0 to 0f
            for (i in ws.indices) {
                val w = ws[i]
                if (ms < w.end) {
                    val k = if (w.end <= w.start) 1f else ((ms - w.start).toFloat() / (w.end - w.start)).coerceIn(0f, 1f)
                    return i to (k * k * (3f - 2f * k))
                }
            }
            return ws.size - 1 to 1f
        }
    }

    class Word(val start: Long, val end: Long, val from: Int, val to: Int)

    fun toText(): String {
        val sb = StringBuilder()
        for (line in lines) {
            if (synced) {
                val t = max(0L, line.time)
                sb.append(String.format(Locale.US, "[%02d:%02d.%02d]", t / 60000, t / 1000 % 60, t % 1000 / 10))
            }
            sb.append(line.text).append('\n')
        }
        return sb.toString()
    }

    fun indexAt(ms: Long): Int {
        if (!synced) return -1
        var lo = 0
        var hi = lines.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].time <= ms) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }

    companion object {
        private val TIME = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
        private val WORD_TIME = Regex("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>")
        private val OFFSET = Regex("^\\[offset:\\s*([+-]?\\d+)\\s*]", RegexOption.IGNORE_CASE)
        private val META = Regex("^\\[[a-zA-Z#]+:.*]$")

        fun instrumental(online: Boolean) = Md3Lyrics(emptyList(), false, true, online)

        fun parse(text: String?, online: Boolean): Md3Lyrics? = parse(text, online, null)

        fun parse(text: String?, online: Boolean, provider: String?): Md3Lyrics? {
            if (text.isNullOrEmpty()) return null
            val raw = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            var offset = 0L
            val timed = ArrayList<Line>()
            for (row in raw) {
                val line = row.trim()
                val off = OFFSET.find(line)
                if (off != null) {
                    off.groupValues[1].toLongOrNull()?.let { offset = it }
                    continue
                }
                var end = 0
                val times = ArrayList<Long>()
                var m = TIME.find(line)
                while (m != null && m.range.first == end) {
                    times.add(toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3]))
                    end = m.range.last + 1
                    m = m.next()
                }
                if (times.isEmpty()) continue
                val rest = line.substring(end)
                if (times.size == 1) {
                    val words = parseWords(rest, max(0L, times[0] - offset), offset)
                    if (words != null) {
                        timed.add(words)
                        continue
                    }
                }
                val content = WORD_TIME.replace(rest, "").trim()
                for (t in times) timed.add(Line(max(0L, t - offset), content))
            }
            if (timed.isNotEmpty()) {
                timed.sortBy { it.time }
                val out = ArrayList<Line>(timed.size)
                for (i in timed.indices) {
                    val l = timed[i]
                    if (l.text.isEmpty() && (out.isEmpty() || out.last().text.isEmpty() || i == timed.size - 1)) continue
                    out.add(l)
                }
                return if (out.isEmpty()) null else Md3Lyrics(out, true, false, online, provider)
            }
            val plain = ArrayList<Line>()
            for (row in raw) {
                val line = row.trim()
                if (META.matches(line)) continue
                if (line.isEmpty() && (plain.isEmpty() || plain.last().text.isEmpty())) continue
                plain.add(Line(-1, line))
            }
            while (plain.isNotEmpty() && plain.last().text.isEmpty()) plain.removeAt(plain.size - 1)
            return if (plain.isEmpty()) null else Md3Lyrics(plain, false, false, online, provider)
        }

        // xgram: build word spans from <mm:ss.xx> tags — one span per token, from/to index into the joined text
        private fun parseWords(rest: String, lineTime: Long, offset: Long): Line? {
            val matches = WORD_TIME.findAll(rest).toList()
            if (matches.isEmpty()) return null
            class Seg(val text: String, val start: Long, val end: Long)
            val segs = ArrayList<Seg>()
            val prefix = rest.substring(0, matches[0].range.first).trim()
            if (prefix.isNotEmpty()) segs.add(Seg(prefix, lineTime, lineTime))
            for (i in matches.indices) {
                val start = max(0L, toMillis(matches[i].groupValues[1], matches[i].groupValues[2], matches[i].groupValues[3]) - offset)
                val toIdx = if (i + 1 < matches.size) matches[i + 1].range.first else rest.length
                val end = if (i + 1 < matches.size) {
                    max(0L, toMillis(matches[i + 1].groupValues[1], matches[i + 1].groupValues[2], matches[i + 1].groupValues[3]) - offset)
                } else -1L
                val segText = rest.substring(matches[i].range.last + 1, toIdx)
                for (token in segText.trim().split(Regex("\\s+"))) {
                    if (token.isNotEmpty()) segs.add(Seg(token, start, end))
                }
            }
            if (segs.isEmpty()) return null
            val text = StringBuilder()
            val words = ArrayList<Word>(segs.size)
            for ((idx, seg) in segs.withIndex()) {
                if (text.isNotEmpty()) text.append(' ')
                val from = text.length
                text.append(seg.text)
                val to = text.length
                val end = if (seg.end > seg.start) seg.end
                else if (idx + 1 < segs.size) max(seg.start + 1, segs[idx + 1].start)
                else seg.start + max(500L, (to - from) * 150L)
                words.add(Word(seg.start, max(end, seg.start + 1), from, to))
            }
            return Line(lineTime, text.toString(), words)
        }

        private fun toMillis(min: String, sec: String, frac: String): Long {
            var ms = min.toLong() * 60_000L + sec.toLong() * 1000L
            if (frac.isNotEmpty()) {
                val f = frac.toLong()
                ms += when (frac.length) {
                    1 -> f * 100L
                    2 -> f * 10L
                    else -> f
                }
            }
            return ms
        }
    }
}

object Md3OnlineLyrics {
    const val OK = 0
    const val NOT_FOUND = 1
    const val ERROR = 2
    const val PROVIDER = "LRCLIB"
    private const val LRCMUX_NAME = "lrcmux"

    class Query(artist: String?, title: String?, val album: String?, val duration: Int) {
        val artist: String?
        val title: String?

        init {
            var a = clean(artist)
            var t = clean(title)?.let { AUDIO_EXT.replaceFirst(it, "").replace('_', ' ').trim() }
            if (a.isNullOrEmpty() && t != null) {
                val dash = t.indexOf(" - ")
                if (dash > 0) {
                    a = t.substring(0, dash).trim()
                    t = t.substring(dash + 3).trim()
                }
            }
            this.artist = a
            this.title = t?.let { s -> DECORATION.replace(s, "").trim().ifEmpty { s } }
        }

        fun key(): String = (artist?.lowercase(Locale.ROOT) ?: "") + "\u0001" + (title?.lowercase(Locale.ROOT) ?: "") + "\u0001" + duration

        fun valid(): Boolean = !title.isNullOrEmpty()
    }

    private const val API = "https://lrclib.net/api/"
    private const val MAX_DURATION_DIFF = 3
    private val AUDIO_EXT = Regex("\\.(mp3|m4a|flac|ogg|oga|opus|wav|aac|alac|wma)$", RegexOption.IGNORE_CASE)
    private val DECORATION = Regex("\\s*[(\\[][^)\\]]*(official|lyric|video|audio|visualizer|remaster|hq|hd)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)
    private val queue by lazy { DispatchQueue("md3lyrics") }
    private val memory = LruCache<String, Md3Lyrics>(24)
    private val missing = HashSet<String>()

    private fun clean(s: String?): String? = s?.trim()?.ifEmpty { null }

    fun cached(query: Query): Md3Lyrics? = memory.get(query.key())

    fun knownMissing(query: Query): Boolean = missing.contains(query.key())

    fun loadCached(query: Query, callback: (Md3Lyrics?, Int) -> Unit) {
        val key = query.key()
        memory.get(key)?.let {
            callback(it, OK)
            return
        }
        queue.postRunnable {
            val disk = readDisk(key)
            AndroidUtilities.runOnUIThread {
                if (disk != null) memory.put(key, disk)
                callback(disk, if (disk != null) OK else NOT_FOUND)
            }
        }
    }

    fun fetch(query: Query, callback: (Md3Lyrics?, Int) -> Unit) {
        val key = query.key()
        memory.get(key)?.let {
            callback(it, OK)
            return
        }
        queue.postRunnable {
            var result = readDisk(key)
            var status = OK
            if (result == null) {
                try {
                    result = request(query)
                    if (result != null) writeDisk(key, result) else status = NOT_FOUND
                } catch (e: Throwable) {
                    android.util.Log.d("Md3Player", "lyrics fetch failed", e)
                    status = ERROR
                }
            }
            val lyrics = result
            AndroidUtilities.runOnUIThread {
                if (lyrics != null) {
                    memory.put(key, lyrics)
                    missing.remove(key)
                } else if (status == NOT_FOUND) {
                    if (missing.size >= 256) missing.clear()
                    missing.add(key)
                }
                callback(lyrics, status)
            }
        }
    }

    private fun request(q: Query): Md3Lyrics? {
        val title = q.title ?: return null
        if (!q.artist.isNullOrEmpty()) {
            val url = StringBuilder(API).append("get?artist_name=").append(enc(q.artist)).append("&track_name=").append(enc(title))
            if (!q.album.isNullOrEmpty()) url.append("&album_name=").append(enc(q.album))
            if (q.duration > 0) url.append("&duration=").append(q.duration)
            val body = get(url.toString())
            if (body != null) {
                val found = fromJson(JSONObject(body), null)
                if (found != null) return found
            }
        }
        val url = StringBuilder(API).append("search?track_name=").append(enc(title))
        if (!q.artist.isNullOrEmpty()) url.append("&artist_name=").append(enc(q.artist))
        val body = get(url.toString()) ?: return requestLrcmux(q)
        val arr = JSONArray(body)
        var best: Md3Lyrics? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val found = fromJson(o, null) ?: continue
            var score = if (found.synced) 40 else 0
            if (q.duration > 0 && o.has("duration")) {
                val diff = abs(o.optDouble("duration", 0.0).roundToLong() - q.duration).toInt()
                score -= if (diff <= MAX_DURATION_DIFF) diff else 20 + min(diff, 60)
            }
            if (score > bestScore) {
                bestScore = score
                best = found
            }
        }
        return best ?: requestLrcmux(q)
    }

    // xgram: lrcmux fallback with word-level json; tried when lrclib has nothing
    private fun requestLrcmux(q: Query): Md3Lyrics? {
        val title = q.title ?: return null
        val url = StringBuilder("https://api.lrcmux.dev/get?title=").append(enc(title))
            .append("&level=word&format=json")
        if (!q.artist.isNullOrEmpty()) url.append("&artist=").append(enc(q.artist))
        if (!q.album.isNullOrEmpty()) url.append("&album=").append(enc(q.album))
        if (q.duration > 0) url.append("&duration=").append(q.duration)
        val body = try {
            get(url.toString())
        } catch (e: Throwable) {
            null
        } ?: return null
        return try {
            parseLrcmux(JSONObject(body))
        } catch (e: Throwable) {
            null
        }
    }

    private fun parseLrcmux(o: JSONObject): Md3Lyrics? {
        val meta = o.optJSONObject("meta")
        if (meta?.optBoolean("instrumental", false) == true) {
            return Md3Lyrics(emptyList(), false, true, true, lrcmuxProvider(meta))
        }
        val lines = o.optJSONArray("lines") ?: return null
        if (lines.length() == 0) return null
        val level = meta?.optString("level", "") ?: ""
        if (level == "none") {
            val sb = StringBuilder()
            for (i in 0 until lines.length()) {
                sb.append(lines.optJSONObject(i)?.optString("text", "") ?: "").append('\n')
            }
            return Md3Lyrics.parse(sb.toString(), true, lrcmuxProvider(meta))
        }
        val timed = ArrayList<Md3Lyrics.Line>(lines.length())
        for (i in 0 until lines.length()) {
            val line = lines.optJSONObject(i) ?: continue
            val start = max(0L, line.optLong("start", 0L))
            val text = line.optString("text", "").trim()
            val wordArr = line.optJSONArray("words")
            val words = ArrayList<Triple<String, Long, Long>>()
            if (wordArr != null) {
                for (j in 0 until wordArr.length()) {
                    val w = wordArr.optJSONObject(j) ?: continue
                    val t = w.optString("text", "").trim()
                    if (t.isNotEmpty()) words.add(Triple(t, w.optLong("start", start), w.optLong("end", -1L)))
                }
            }
            if (words.isEmpty()) {
                timed.add(Md3Lyrics.Line(start, text))
                continue
            }
            // xgram: assemble spans with exact from/to indices, single-space joined
            val sb = StringBuilder()
            val spans = ArrayList<Md3Lyrics.Word>(words.size)
            for ((idx, w) in words.withIndex()) {
                if (sb.isNotEmpty()) sb.append(' ')
                val from = sb.length
                sb.append(w.first)
                val to = sb.length
                val end = if (w.third > w.second) w.third
                else if (idx + 1 < words.size) max(w.second + 1, words[idx + 1].second)
                else w.second + max(500L, (to - from) * 150L)
                spans.add(Md3Lyrics.Word(w.second, max(end, w.second + 1), from, to))
            }
            val content = sb.toString()
            if (content.isEmpty()) {
                timed.add(Md3Lyrics.Line(start, text))
            } else {
                timed.add(Md3Lyrics.Line(start, content, spans))
            }
        }
        if (timed.isEmpty()) return null
        timed.sortBy { it.time }
        val out = ArrayList<Md3Lyrics.Line>(timed.size)
        for (i in timed.indices) {
            val l = timed[i]
            if (l.text.isEmpty() && (out.isEmpty() || out.last().text.isEmpty() || i == timed.size - 1)) continue
            out.add(l)
        }
        return if (out.isEmpty()) null else Md3Lyrics(out, true, false, true, lrcmuxProvider(meta))
    }

    private fun lrcmuxProvider(meta: JSONObject?): String? {
        val source = meta?.optJSONObject("source")?.optString("name", "") ?: ""
        return if (source.isNotEmpty()) "$LRCMUX_NAME \u00b7 $source" else LRCMUX_NAME
    }

    private fun optString(o: JSONObject, name: String): String? {
        if (o.isNull(name)) return null
        val s = o.optString(name, "")
        return if (TextUtils.isEmpty(s)) null else s
    }

    private fun fromJson(o: JSONObject, provider: String?): Md3Lyrics? {
        if (o.optBoolean("instrumental", false)) return Md3Lyrics(emptyList(), false, true, true, provider)
        val synced = Md3Lyrics.parse(optString(o, "syncedLyrics"), true, provider)
        if (synced != null && synced.synced) return synced
        return Md3Lyrics.parse(optString(o, "plainLyrics"), true, provider) ?: synced
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun get(url: String): String? = try {
        httpJson(
            url,
            headers = mapOf(
                "User-Agent" to "Xgram/" + BuildVars.BUILD_VERSION_STRING + " (https://github.com/CheginiSoroush/Xgram)",
                "Accept" to "application/json",
            ),
        )
    } catch (e: ProviderConfigException) {
        null
    }

    private fun cacheFile(key: String): File? {
        val dir = File(ApplicationLoader.applicationContext.cacheDir, "lrclib")
        if (!dir.exists() && !dir.mkdirs()) return null
        return File(dir, Utilities.MD5(key) + ".json")
    }

    private fun readDisk(key: String): Md3Lyrics? = try {
        val f = cacheFile(key)
        if (f == null || !f.exists()) {
            null
        } else {
            val o = JSONObject(f.readText(Charsets.UTF_8))
            if (o.optBoolean("instrumental", false)) {
                Md3Lyrics(emptyList(), false, true, true, optString(o, "provider"))
            } else {
                val lines = o.optJSONArray("lines")
                if (lines != null) {
                    // xgram: v1 format preserving word spans and provider
                    val out = ArrayList<Md3Lyrics.Line>(lines.length())
                    for (i in 0 until lines.length()) {
                        val l = lines.optJSONObject(i) ?: continue
                        val text = l.optString("x", "")
                        val wordArr = l.optJSONArray("w")
                        var words: List<Md3Lyrics.Word>? = null
                        if (wordArr != null && wordArr.length() >= 4 && wordArr.length() % 4 == 0) {
                            words = ArrayList(wordArr.length() / 4)
                            for (j in 0 until wordArr.length() / 4) {
                                words.add(
                                    Md3Lyrics.Word(
                                        wordArr.getLong(j * 4), wordArr.getLong(j * 4 + 1),
                                        wordArr.getInt(j * 4 + 2), wordArr.getInt(j * 4 + 3)
                                    )
                                )
                            }
                        }
                        out.add(Md3Lyrics.Line(l.optLong("t", 0L), text, words))
                    }
                    if (out.isEmpty()) null else Md3Lyrics(out, o.optBoolean("synced", false), false, true, optString(o, "provider"))
                } else {
                    Md3Lyrics.parse(optString(o, "text"), true, optString(o, "provider"))
                }
            }
        }
    } catch (e: Throwable) {
        null
    }

    private fun writeDisk(key: String, lyrics: Md3Lyrics) {
        try {
            val f = cacheFile(key) ?: return
            val o = JSONObject()
            o.put("instrumental", lyrics.instrumental)
            if (lyrics.provider != null) o.put("provider", lyrics.provider)
            if (!lyrics.instrumental && lyrics.synced && lyrics.lines.any { it.words != null }) {
                o.put("synced", true)
                val arr = JSONArray()
                for (line in lyrics.lines) {
                    val l = JSONObject()
                    l.put("t", line.time)
                    l.put("x", line.text)
                    val ws = line.words
                    if (ws != null) {
                        val wa = JSONArray()
                        for (w in ws) {
                            wa.put(w.start).put(w.end).put(w.from).put(w.to)
                        }
                        l.put("w", wa)
                    }
                    arr.put(l)
                }
                o.put("lines", arr)
            } else {
                o.put("text", lyrics.toText())
            }
            f.writeText(o.toString(), Charsets.UTF_8)
        } catch (e: Throwable) {
            android.util.Log.d("Md3Player", "lyrics cache write failed", e)
        }
    }
}
