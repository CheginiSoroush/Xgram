package com.xgram.helpers.ai

import org.telegram.messenger.ApplicationLoader
import java.io.File

object VoskModels {

    data class Entry(
        val lang: String,
        val title: String,
        val url: String,
        val sizeBytes: Long,
    )

    // xgram: URLs and byte sizes mirror exteraGram's VoskRecognizer catalog (alphacephei.com small models);
    // titles are plain English, localized display names come from LocaleController at the call site
    private val CATALOG: List<Entry> = listOf(
        Entry("en", "English", "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip", 41205931),
        Entry("fa", "Persian", "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip", 53431220),
        Entry("ru", "Russian", "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip", 46236750),
        Entry("uk", "Ukrainian", "https://alphacephei.com/vosk/models/vosk-model-small-uk-v3-small.zip", 143914407),
        Entry("tr", "Turkish", "https://alphacephei.com/vosk/models/vosk-model-small-tr-0.3.zip", 36855784),
        Entry("es", "Spanish", "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip", 39817833),
        Entry("it", "Italian", "https://alphacephei.com/vosk/models/vosk-model-small-it-0.22.zip", 49665141),
        Entry("ja", "Japanese", "https://alphacephei.com/vosk/models/vosk-model-small-ja-0.22.zip", 49704573),
        Entry("zh", "Chinese", "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip", 43898754),
        // xgram: ar entry added by us, sizeBytes 49287311 is UNVERIFIED — confirm against alphacephei.com before release
        Entry("ar", "Arabic", "https://alphacephei.com/vosk/models/vosk-model-small-ar-0.4.zip", 49287311),
    )

    @JvmStatic
    fun models(): List<Entry> = CATALOG

    @JvmStatic
    fun find(lang: String): Entry? = CATALOG.firstOrNull { it.lang == lang }

    // xgram: fall back to internal storage when external files dir is unavailable (rare, but avoid NPE)
    @JvmStatic
    fun modelsDir(): File {
        val base = ApplicationLoader.applicationContext.getExternalFilesDir(null)
            ?: ApplicationLoader.applicationContext.filesDir
        return File(base, "vosk")
    }

    @JvmStatic
    fun isDownloaded(lang: String): Boolean {
        val dir = File(modelsDir(), lang)
        if (!dir.isDirectory) return false
        // xgram: vosk small models ship final.mdl plus conf/ and am/; any of these proves a real install
        return File(dir, "final.mdl").exists() || File(dir, "conf").exists() || File(dir, "am").isDirectory
    }

    @JvmStatic
    fun downloadedLangs(): List<String> = CATALOG.filter { isDownloaded(it.lang) }.map { it.lang }
}
