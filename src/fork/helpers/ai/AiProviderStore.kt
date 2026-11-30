package com.xgram.helpers.ai

import com.xgram.XgConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object AiProviderStore {

    data class Provider(
        val id: String,
        val kind: Int,
        val name: String,
        val url: String,
        val key: String,
        val accountId: String,
        val chatModel: String,
        val voiceModel: String,
    )

    val PRESET_ORDER = listOf(
        XgConfig.TRANSCRIBE_PROVIDER_GEMINI,
        XgConfig.TRANSCRIBE_PROVIDER_OPENAI,
        XgConfig.TRANSCRIBE_PROVIDER_GROQ,
        XgConfig.AI_PROVIDER_OPENROUTER,
        XgConfig.TRANSCRIBE_PROVIDER_CF,
        XgConfig.TRANSCRIBE_PROVIDER_CUSTOM,
    )

    const val NONE = "-"

    private var cache: List<Provider>? = null

    fun canChat(kind: Int) = kind != XgConfig.TRANSCRIBE_PROVIDER_CF

    fun canVoice(kind: Int) = kind != XgConfig.AI_PROVIDER_OPENROUTER

    fun needsKey(kind: Int) = kind != XgConfig.TRANSCRIBE_PROVIDER_CUSTOM

    fun defaultName(kind: Int) = when (kind) {
        XgConfig.TRANSCRIBE_PROVIDER_GEMINI -> "Gemini"
        XgConfig.TRANSCRIBE_PROVIDER_OPENAI -> "OpenAI"
        XgConfig.TRANSCRIBE_PROVIDER_GROQ -> "Groq"
        XgConfig.AI_PROVIDER_OPENROUTER -> "OpenRouter"
        XgConfig.TRANSCRIBE_PROVIDER_CF -> "Cloudflare"
        else -> "Custom"
    }

    fun presetBaseUrl(kind: Int) = when (kind) {
        XgConfig.TRANSCRIBE_PROVIDER_GEMINI -> "https://generativelanguage.googleapis.com/v1beta/openai"
        XgConfig.TRANSCRIBE_PROVIDER_OPENAI -> "https://api.openai.com/v1"
        XgConfig.TRANSCRIBE_PROVIDER_GROQ -> "https://api.groq.com/openai/v1"
        XgConfig.AI_PROVIDER_OPENROUTER -> "https://openrouter.ai/api/v1"
        else -> ""
    }

    fun defaultChatModel(kind: Int) = when (kind) {
        XgConfig.TRANSCRIBE_PROVIDER_GEMINI -> "gemini-3.1-flash-lite"
        XgConfig.TRANSCRIBE_PROVIDER_OPENAI -> "gpt-4o-mini"
        XgConfig.TRANSCRIBE_PROVIDER_GROQ -> "llama-3.3-70b-versatile"
        XgConfig.AI_PROVIDER_OPENROUTER -> "openai/gpt-4o-mini"
        else -> ""
    }

    fun defaultVoiceModel(kind: Int) = when (kind) {
        XgConfig.TRANSCRIBE_PROVIDER_GEMINI -> "gemini-3.5-flash"
        XgConfig.TRANSCRIBE_PROVIDER_OPENAI -> "whisper-1"
        XgConfig.TRANSCRIBE_PROVIDER_GROQ -> "whisper-large-v3-turbo"
        XgConfig.TRANSCRIBE_PROVIDER_CF -> "@cf/openai/whisper"
        else -> ""
    }

    fun create(kind: Int) = Provider(
        id = UUID.randomUUID().toString(),
        kind = kind,
        name = defaultName(kind),
        url = "",
        key = "",
        accountId = "",
        chatModel = if (canChat(kind)) defaultChatModel(kind) else "",
        voiceModel = if (canVoice(kind)) defaultVoiceModel(kind) else "",
    )

    // xgram: chat and voice requests share one base URL; only the custom kind lets the user set it
    fun baseUrl(p: Provider): String =
        if (p.kind == XgConfig.TRANSCRIBE_PROVIDER_CUSTOM) AiComposeHelper.normalizeBase(p.url) else presetBaseUrl(p.kind)

    @Synchronized
    fun all(): List<Provider> {
        cache?.let { return it }
        val raw = XgConfig.AI_PROVIDERS.value
        val list = if (raw.isBlank()) migrateLegacy().also { save(it) } else parse(raw)
        cache = list
        return list
    }

    fun get(id: String?): Provider? = if (id.isNullOrBlank()) null else all().firstOrNull { it.id == id }

    // xgram: without an explicit choice the first ready provider serves, so a configured card never looks dead
    fun chatProvider(): Provider? {
        val id = XgConfig.AI_CHAT_PROVIDER_ID.value
        if (id == NONE) return null
        return get(id)?.takeIf { canChat(it.kind) } ?: all().firstOrNull { canChat(it.kind) && isReady(it) }
    }

    fun voiceProvider(): Provider? {
        val id = XgConfig.AI_VOICE_PROVIDER_ID.value
        if (id == NONE) return null
        val p = get(id)?.takeIf { canVoice(it.kind) } ?: all().firstOrNull { canVoice(it.kind) && isReady(it) } ?: return null
        val model = XgConfig.AI_VOICE_MODEL.value.trim()
        return if (model.isEmpty()) p else p.copy(voiceModel = model)
    }

    // xgram: a feature may pin its own provider and model; blank falls back to the default chat provider
    fun featureProvider(providerId: String, model: String): Provider? {
        val p = get(providerId)?.takeIf { canChat(it.kind) } ?: chatProvider() ?: return null
        val m = model.trim()
        return if (m.isEmpty()) p else p.copy(chatModel = m)
    }

    fun isReady(p: Provider): Boolean = when (p.kind) {
        XgConfig.TRANSCRIBE_PROVIDER_CUSTOM -> p.url.isNotBlank()
        XgConfig.TRANSCRIBE_PROVIDER_CF -> p.accountId.isNotBlank() && p.key.isNotBlank()
        else -> p.key.isNotBlank()
    }

    @Synchronized
    fun upsert(p: Provider) {
        val list = all().toMutableList()
        val index = list.indexOfFirst { it.id == p.id }
        if (index >= 0) list[index] = p else list.add(p)
        save(list)
    }

    @Synchronized
    fun remove(id: String) {
        save(all().filter { it.id != id })
        if (XgConfig.AI_CHAT_PROVIDER_ID.value == id) XgConfig.AI_CHAT_PROVIDER_ID.value = ""
        if (XgConfig.AI_VOICE_PROVIDER_ID.value == id) XgConfig.AI_VOICE_PROVIDER_ID.value = ""
    }

    private fun save(list: List<Provider>) {
        cache = list
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject()
                    .put("id", p.id).put("kind", p.kind).put("name", p.name).put("url", p.url)
                    .put("key", p.key).put("account", p.accountId)
                    .put("chat", p.chatModel).put("voice", p.voiceModel)
            )
        }
        XgConfig.AI_PROVIDERS.value = arr.toString()
    }

    private fun parse(raw: String): List<Provider> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Provider(
                id = o.getString("id"),
                kind = o.getInt("kind"),
                name = o.optString("name"),
                url = o.optString("url"),
                key = o.optString("key"),
                accountId = o.optString("account"),
                chatModel = o.optString("chat"),
                voiceModel = o.optString("voice"),
            )
        }
    }.getOrDefault(emptyList())

    private fun keyed(kind: Int, key: String, block: (Provider) -> Provider): Provider? =
        key.trim().takeIf { it.isNotBlank() }?.let { block(create(kind).copy(key = it)) }

    private fun migrateLegacy(): List<Provider> {
        val gemini = keyed(XgConfig.TRANSCRIBE_PROVIDER_GEMINI, XgConfig.AI_PROVIDER_GEMINI_KEY.value) {
            it.copy(
                chatModel = XgConfig.AI_CHAT_GEMINI_MODEL.value.ifBlank { it.chatModel },
                voiceModel = XgConfig.AI_TRANSCRIBE_GEMINI_MODEL.value.ifBlank { it.voiceModel },
            )
        }
        val openai = keyed(XgConfig.TRANSCRIBE_PROVIDER_OPENAI, XgConfig.AI_PROVIDER_OPENAI_KEY.value) {
            it.copy(
                chatModel = XgConfig.AI_CHAT_OPENAI_MODEL.value.ifBlank { it.chatModel },
                voiceModel = XgConfig.AI_TRANSCRIBE_OPENAI_MODEL.value.ifBlank { it.voiceModel },
            )
        }
        val groq = keyed(XgConfig.TRANSCRIBE_PROVIDER_GROQ, XgConfig.AI_PROVIDER_GROQ_KEY.value) {
            it.copy(
                chatModel = XgConfig.AI_CHAT_GROQ_MODEL.value.ifBlank { it.chatModel },
                voiceModel = XgConfig.AI_TRANSCRIBE_GROQ_MODEL.value.ifBlank { it.voiceModel },
            )
        }
        val openrouter = keyed(XgConfig.AI_PROVIDER_OPENROUTER, XgConfig.AI_CHAT_OPENROUTER_KEY.value) {
            it.copy(chatModel = XgConfig.AI_CHAT_OPENROUTER_MODEL.value.ifBlank { it.chatModel })
        }
        val cf = keyed(XgConfig.TRANSCRIBE_PROVIDER_CF, XgConfig.AI_TRANSCRIBE_CF_API_TOKEN.value) {
            it.copy(
                accountId = XgConfig.AI_TRANSCRIBE_CF_ACCOUNT_ID.value.trim(),
                voiceModel = XgConfig.AI_TRANSCRIBE_CF_MODEL.value.ifBlank { it.voiceModel },
            )
        }

        val custom = XgConfig.TRANSCRIBE_PROVIDER_CUSTOM
        val chatUrl = XgConfig.AI_CHAT_CUSTOM_URL.value.trim()
        val voiceUrl = XgConfig.AI_TRANSCRIBE_CUSTOM_URL.value.trim().removeSuffix("/audio/transcriptions")
        val sameCustom = chatUrl.isNotBlank() && voiceUrl.isNotBlank() &&
            AiComposeHelper.normalizeBase(chatUrl) == AiComposeHelper.normalizeBase(voiceUrl)
        val customChat = if (chatUrl.isNotBlank()) create(custom).copy(
            name = XgConfig.AI_CHAT_CUSTOM_NAME.value.ifBlank { defaultName(custom) },
            url = chatUrl,
            key = XgConfig.AI_CHAT_CUSTOM_KEY.value.trim(),
            chatModel = XgConfig.AI_CHAT_CUSTOM_MODEL.value.trim(),
            voiceModel = if (sameCustom) XgConfig.AI_TRANSCRIBE_CUSTOM_MODEL.value.trim() else "",
        ) else null
        val customVoice = if (voiceUrl.isNotBlank() && !sameCustom) create(custom).copy(
            name = XgConfig.AI_TRANSCRIBE_CUSTOM_NAME.value.ifBlank { defaultName(custom) },
            url = voiceUrl,
            key = XgConfig.AI_TRANSCRIBE_CUSTOM_KEY.value.trim(),
            voiceModel = XgConfig.AI_TRANSCRIBE_CUSTOM_MODEL.value.trim(),
        ) else null

        val chatId = when (XgConfig.AI_CHAT_ACTIVE_PROVIDER.value) {
            XgConfig.TRANSCRIBE_PROVIDER_GEMINI -> gemini
            XgConfig.TRANSCRIBE_PROVIDER_OPENAI -> openai
            XgConfig.TRANSCRIBE_PROVIDER_GROQ -> groq
            XgConfig.AI_PROVIDER_OPENROUTER -> openrouter
            custom -> customChat
            else -> null
        }?.id
        val voiceId = when (XgConfig.AI_TRANSCRIBE_PROVIDER.value) {
            XgConfig.TRANSCRIBE_PROVIDER_GEMINI -> gemini
            XgConfig.TRANSCRIBE_PROVIDER_OPENAI -> openai
            XgConfig.TRANSCRIBE_PROVIDER_GROQ -> groq
            XgConfig.TRANSCRIBE_PROVIDER_CF -> cf
            custom -> customVoice ?: customChat
            else -> null
        }?.id
        XgConfig.AI_CHAT_PROVIDER_ID.value = chatId.orEmpty()
        XgConfig.AI_VOICE_PROVIDER_ID.value = voiceId.orEmpty()
        return listOfNotNull(gemini, openai, groq, openrouter, cf, customChat, customVoice)
    }
}
