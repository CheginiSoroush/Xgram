package com.xgram.helpers.plugins.market

import com.xgram.core.plugins.PluginManifest
import com.xgram.helpers.plugins.PluginRepoPost
import org.telegram.messenger.R

enum class MarketSource { OFFICIAL, CHANNEL, LOCAL }

class MarketFile(val url: String, val size: Long, val sha256: String)

class MarketEntry(
    val id: String,
    val manifest: PluginManifest,
    val tags: List<String>,
    val source: MarketSource,
    val changelog: String? = null,
    val file: MarketFile? = null,
    val post: PluginRepoPost? = null,
) {
    val slug: String = id.removePrefix(OFFICIAL_PREFIX)
    val name: String get() = manifest.name
    val official: Boolean get() = source == MarketSource.OFFICIAL || id.startsWith(OFFICIAL_PREFIX)

    companion object {
        const val OFFICIAL_PREFIX = "xgram."
    }
}

class MarketTag(val id: String, val iconRes: Int, val nameRes: Int, val aboutRes: Int)

object MarketTags {
    val ALL = listOf(
        MarketTag("privacy", R.drawable.xgram_permissions, R.string.XgMarketTagPrivacy, R.string.XgMarketTagPrivacyAbout),
        MarketTag("chat", R.drawable.xgram_chat_more, R.string.XgMarketTagChat, R.string.XgMarketTagChatAbout),
        MarketTag("media", R.drawable.xgram_camera, R.string.XgMarketTagMedia, R.string.XgMarketTagMediaAbout),
        MarketTag("ui", R.drawable.xgram_chat_header, R.string.XgMarketTagUi, R.string.XgMarketTagUiAbout),
        MarketTag("calls", R.drawable.xgram_phone, R.string.XgMarketTagCalls, R.string.XgMarketTagCallsAbout),
        MarketTag("ai", R.drawable.xgram_sparkles, R.string.XgMarketTagAi, R.string.XgMarketTagAiAbout),
        MarketTag("tools", R.drawable.xgram_layers, R.string.XgMarketTagTools, R.string.XgMarketTagToolsAbout),
        MarketTag("integrations", R.drawable.xgram_globe, R.string.XgMarketTagIntegrations, R.string.XgMarketTagIntegrationsAbout),
        MarketTag("fun", R.drawable.xgram_smile, R.string.XgMarketTagFun, R.string.XgMarketTagFunAbout),
        MarketTag("dev", R.drawable.xgram_code, R.string.XgMarketTagDev, R.string.XgMarketTagDevAbout),
    )

    const val MAX_PER_PLUGIN = 3

    private val byId = ALL.associateBy { it.id }

    // xgram: keep in sync with ALIASES in sdk/xgram/src/tags.ts
    private val aliases: Map<String, String> = mapOf(
        "приватность" to "privacy", "приватність" to "privacy", "ghost" to "privacy",
        "чаты" to "chat", "чати" to "chat", "chats" to "chat", "messages" to "chat", "folders" to "chat", "папки" to "chat",
        "notifications" to "chat", "уведомления" to "chat", "сповіщення" to "chat",
        "медиа" to "media", "медіа" to "media", "music" to "media", "video" to "media", "audio" to "media",
        "внешний_вид" to "ui", "вигляд" to "ui", "оформление" to "ui", "оформлення" to "ui", "themes" to "ui", "theme" to "ui",
        "design" to "ui", "look" to "ui", "animations" to "ui", "анимации" to "ui", "анімації" to "ui",
        "звонки" to "calls", "дзвінки" to "calls", "call" to "calls",
        "translate" to "ai", "translation" to "ai", "translator" to "ai", "перевод" to "ai", "переклад" to "ai",
        "ии" to "ai", "ші" to "ai", "llm" to "ai", "gpt" to "ai",
        "инструменты" to "tools", "інструменти" to "tools", "utilities" to "tools", "utils" to "tools", "tool" to "tools",
        "search" to "tools", "поиск" to "tools", "пошук" to "tools", "automation" to "tools", "автоматизация" to "tools",
        "интеграции" to "integrations", "інтеграції" to "integrations", "integration" to "integrations", "maps" to "integrations",
        "развлечения" to "fun", "розваги" to "fun", "games" to "fun", "game" to "fun",
        "разработка" to "dev", "розробка" to "dev", "developer" to "dev", "developers" to "dev", "sdk" to "dev",
    )

    private val hashtag = Regex("#([\\p{L}\\p{N}_]+)")

    fun get(id: String): MarketTag? = byId[id]

    fun of(word: String): String? {
        val key = word.removePrefix("#").lowercase()
        return if (byId.containsKey(key)) key else aliases[key]
    }

    fun fromText(text: String): List<String> =
        hashtag.findAll(text).mapNotNull { of(it.groupValues[1]) }.distinct().take(MAX_PER_PLUGIN).toList()

    fun fromHeader(raw: List<String>?): List<String> =
        raw.orEmpty().flatMap { it.split(Regex("\\s+")) }.mapNotNull { of(it) }.distinct().take(MAX_PER_PLUGIN)
}
