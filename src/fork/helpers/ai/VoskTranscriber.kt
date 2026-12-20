package com.xgram.helpers.ai

import android.text.TextUtils
import org.json.JSONObject
import org.telegram.messenger.FileLog
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechStreamService
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

object VoskTranscriber {

    // xgram: vosk models are expensive to mmap; keep one per language until delete() is called
    private val loadedModels = ConcurrentHashMap<String, Model>()

    // xgram: guards concurrent downloads of the same language
    private val activeDownloads = ConcurrentHashMap<String, Boolean>()

    // xgram: models are native objects — closing one while a recognizer on another thread is
    // mid-acceptWaveForm is a native use-after-free (SIGSEGV). delete() used to close the shared
    // cached model with no coordination with the worker pool. activeUses counts per-language
    // transcriptions; delete() only closes a model nobody is using, otherwise parks it in
    // evictedModels for its last user to close (in the finally below).
    private val activeUses = ConcurrentHashMap<String, AtomicInteger>()
    private val evictedModels = ConcurrentHashMap<String, Model>()

    // xgram: dedicated thread pool, same pattern as TranscribeHelper
    private val worker: ExecutorService = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "xg-vosk").apply { isDaemon = true }
    }

    private const val SAMPLE_RATE = 16000f
    private const val TRANSCRIBE_TIMEOUT_MINUTES = 5L
    private const val SERVICE_STOP_GRACE_SECONDS = 5L
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val DOWNLOAD_BUFFER_SIZE = 32 * 1024
    private const val BYTES_PER_MB = 1024L * 1024L

    @JvmStatic
    fun isBusy(lang: String): Boolean = activeDownloads[lang] == true

    // xgram: blocking call — callers must invoke off the UI thread
    @JvmStatic
    fun transcribe(file: File, lang: String): String? {
        try {
            if (!file.exists() || file.length() == 0L) {
                FileLog.e("VoskTranscriber audio file missing: ${file.absolutePath}")
                return null
            }
            if (!VoskModels.isDownloaded(lang)) {
                FileLog.e("VoskTranscriber model not downloaded: $lang")
                return null
            }
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            // xgram: container rate is logged for diagnostics only; PcmInputStream normalizes to 16k mono
            FileLog.d("VoskTranscriber transcribe ${file.name} lang=$lang containerRate=${VoskPcmConverter.detectSampleRate(file.absolutePath)}")
            // xgram: take the use BEFORE the model leaves the cache — delete() may run any time
            // between obtainModel and Recognizer(); with the use already registered it defers the
            // close instead of freeing a model that is about to be recognized against
            activeUses.computeIfAbsent(lang) { AtomicInteger(0) }.incrementAndGet()
            try {
                val model = obtainModel(lang, File(VoskModels.modelsDir(), lang)) ?: return null
                val recognizer = Recognizer(model, SAMPLE_RATE)
                var stream: SpeechStreamService? = null
                var pcm: VoskPcmConverter.PcmInputStream? = null
                try {
                    pcm = VoskPcmConverter.PcmInputStream(file.absolutePath, true)
                    stream = SpeechStreamService(recognizer, pcm, SAMPLE_RATE)
                    return awaitResult(recognizer, stream, pcm)
                } finally {
                    runCatching { stream?.stop() }
                    runCatching { recognizer.close() }
                    runCatching { pcm?.close() }
                }
            } finally {
                val holder = activeUses[lang]
                val remaining = holder?.decrementAndGet() ?: 0
                if (holder != null && remaining <= 0) activeUses.remove(lang, holder)
                if (remaining <= 0) {
                    // a model evicted by delete() is closed by its last user; a cached one stays
                    evictedModels.remove(lang)?.let { runCatching { it.close() } }
                }
            }
        } catch (e: Throwable) {
            FileLog.e("VoskTranscriber transcribe failed", e)
            return null
        }
    }

    @JvmStatic
    fun download(
        entry: VoskModels.Entry,
        onProgress: (percent: Int, downloadedMb: Long) -> Unit,
        onDone: (success: Boolean, error: String?) -> Unit
    ) {
        if (activeDownloads.putIfAbsent(entry.lang, true) != null) {
            FileLog.e("VoskTranscriber download already running: ${entry.lang}")
            return
        }
        worker.execute {
            try {
                downloadInternal(entry, onProgress, onDone)
            } catch (e: Throwable) {
                FileLog.e("VoskTranscriber download failed: ${entry.lang}", e)
                onDone(false, e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
            } finally {
                activeDownloads.remove(entry.lang)
            }
        }
    }

    @JvmStatic
    fun delete(lang: String) {
        try {
            // xgram: closing a model a recognizer is still using is a native use-after-free. If
            // transcriptions of this language are in flight, the evicted model is parked for the
            // last one to close; otherwise it is freed right away. Either way the files go now —
            // unlink keeps open handles valid and no new recognizer can load the missing model.
            loadedModels.remove(lang)?.let { model ->
                val uses = activeUses[lang]?.get() ?: 0
                if (uses > 0) evictedModels[lang] = model else runCatching { model.close() }
            }
            val dir = File(VoskModels.modelsDir(), lang)
            if (dir.exists()) {
                deleteRecursively(dir)
            }
            // xgram: also clear a leftover zip from an interrupted download
            val zipFile = File(VoskModels.modelsDir(), "$lang.zip")
            if (zipFile.exists() && !zipFile.delete()) {
                FileLog.e("VoskTranscriber failed to delete zip: " + zipFile.absolutePath)
            }
        } catch (e: Exception) {
            FileLog.e("VoskTranscriber delete failed: $lang", e)
        }
    }

    private fun obtainModel(lang: String, modelDir: File): Model? {
        loadedModels[lang]?.let { return it }
        return try {
            FileLog.d("VoskTranscriber loading model $lang")
            val model = Model(modelDir.absolutePath)
            val existing = loadedModels.putIfAbsent(lang, model)
            if (existing != null) {
                // xgram: another thread loaded the same model first; drop our duplicate
                runCatching { model.close() }
                existing
            } else {
                model
            }
        } catch (e: Throwable) {
            FileLog.e("VoskTranscriber failed to load model $lang", e)
            null
        }
    }

    private fun awaitResult(
        recognizer: Recognizer,
        stream: SpeechStreamService,
        pcm: VoskPcmConverter.PcmInputStream
    ): String? {
        val latch = CountDownLatch(1)
        // xgram: counts only on terminal callbacks so we never close the recognizer while the
        // vosk service thread is still inside acceptWaveForm (would be a native use-after-free)
        val serviceDone = CountDownLatch(1)
        val chunks = StringBuilder()
        var lastChunk = ""

        val appendChunk: (String) -> Unit = { text ->
            if (!TextUtils.isEmpty(text) && text != lastChunk) {
                // xgram: onResult fires once per sentence; join chunks so long voice notes are complete
                if (chunks.isNotEmpty()) chunks.append(' ')
                chunks.append(text)
                lastChunk = text
            }
        }

        val listener = object : RecognitionListener {
            override fun onPartialResult(s: String?) {
                // partials are ignored, only sentence-final results are usable
            }

            override fun onResult(s: String?) {
                appendChunk(parseText(s))
            }

            override fun onFinalResult(s: String?) {
                appendChunk(parseText(s))
                latch.countDown()
                serviceDone.countDown()
            }

            override fun onError(e: Exception?) {
                FileLog.e("VoskTranscriber recognition error", e)
                latch.countDown()
                serviceDone.countDown()
            }

            override fun onTimeout() {
                latch.countDown()
                serviceDone.countDown()
            }
        }

        // xgram: SpeechStreamService begins via start(listener); startListening exists only on SpeechService
        stream.start(listener)
        val finished = try {
            latch.await(TRANSCRIBE_TIMEOUT_MINUTES, TimeUnit.MINUTES)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!finished) {
            FileLog.e("VoskTranscriber timed out after $TRANSCRIBE_TIMEOUT_MINUTES minutes")
            // xgram: unblock the service thread first, then wait for its terminal callback
            runCatching { stream.stop() }
            runCatching { pcm.close() }
            try {
                if (!serviceDone.await(SERVICE_STOP_GRACE_SECONDS, TimeUnit.SECONDS)) {
                    FileLog.e("VoskTranscriber service thread did not stop gracefully")
                }
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        var text = chunks.toString().trim()
        if (TextUtils.isEmpty(text) && serviceDone.count == 0L) {
            // xgram: stream can end without a usable onFinalResult; ask the recognizer directly
            text = try {
                parseText(recognizer.finalResult)
            } catch (e: Exception) {
                FileLog.e(e)
                ""
            }
        }
        return text.takeIf { !TextUtils.isEmpty(it) }
    }

    private fun parseText(json: String?): String {
        if (json.isNullOrEmpty()) return ""
        return try {
            JSONObject(json).optString("text", "").trim()
        } catch (e: Exception) {
            FileLog.e("VoskTranscriber failed to parse result", e)
            ""
        }
    }

    private fun downloadInternal(
        entry: VoskModels.Entry,
        onProgress: (percent: Int, downloadedMb: Long) -> Unit,
        onDone: (success: Boolean, error: String?) -> Unit
    ) {
        val modelsDir = VoskModels.modelsDir()
        val modelDir = File(modelsDir, entry.lang)
        val zipFile = File(modelsDir, entry.lang + ".zip")

        // xgram: wipe stale artifacts from a previous failed install
        if (zipFile.exists() && !zipFile.delete()) {
            FileLog.e("VoskTranscriber failed to delete stale zip: " + zipFile.absolutePath)
        }
        if (modelDir.exists()) {
            deleteRecursively(modelDir)
        }
        if (!modelDir.exists() && !modelDir.mkdirs() && !modelDir.isDirectory) {
            onDone(false, "Cannot create directory: " + modelDir.absolutePath)
            return
        }

        var conn: HttpURLConnection? = null
        try {
            conn = URL(entry.url).openConnection() as HttpURLConnection
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            val code = conn.responseCode
            if (code !in 200..299) {
                onDone(false, "HTTP $code")
                return
            }
            // xgram: fall back to the catalog size when Content-Length is missing (gzip/chunked servers)
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: entry.sizeBytes
            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
            var downloaded = 0L
            var lastMb = -1L
            conn.inputStream.use { input ->
                FileOutputStream(zipFile).use { output ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        output.write(buffer, 0, n)
                        downloaded += n
                        val mb = downloaded / BYTES_PER_MB
                        if (mb > lastMb) {
                            // xgram: report progress per 1 MB as required by the caller
                            lastMb = mb
                            val percent = if (total > 0) (downloaded * 100 / total).toInt().coerceIn(0, 100) else 0
                            onProgress(percent, mb)
                        }
                    }
                }
            }
            unzip(zipFile, modelDir)
            try {
                if (!zipFile.delete()) {
                    zipFile.deleteOnExit()
                }
            } catch (e: Exception) {
                FileLog.e(e)
            }
            onDone(true, null)
        } finally {
            conn?.disconnect()
        }
    }

    private fun unzip(zipFile: File, destDir: File) {
        ZipInputStream(FileInputStream(zipFile).buffered()).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            // xgram: vosk zips wrap everything in a single root dir (vosk-model-small-xx-0.y/) — strip it
            val topLevel = entry?.name?.substringBefore('/') ?: ""
            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
            while (entry != null) {
                val rel = if (topLevel.isNotEmpty() && entry.name.startsWith("$topLevel/")) {
                    entry.name.substring(topLevel.length + 1)
                } else {
                    entry.name
                }
                if (rel.isNotEmpty()) {
                    if (rel.contains("..")) {
                        FileLog.e("VoskTranscriber skipping unsafe zip entry: " + entry.name)
                    } else {
                        val out = File(destDir, rel)
                        if (entry.isDirectory) {
                            out.mkdirs()
                        } else {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { output ->
                                while (true) {
                                    val n = zis.read(buffer)
                                    if (n <= 0) break
                                    output.write(buffer, 0, n)
                                }
                            }
                        }
                    }
                }
                entry = zis.nextEntry
            }
        }
    }

    private fun deleteRecursively(directory: File) {
        if (directory.isDirectory) {
            directory.listFiles()?.forEach { deleteRecursively(it) }
        }
        if (!directory.delete() && directory.exists()) {
            FileLog.e("VoskTranscriber failed to delete: " + directory.absolutePath)
        }
    }
}
