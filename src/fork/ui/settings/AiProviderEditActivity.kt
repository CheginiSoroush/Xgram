package com.xgram.ui.settings

import android.text.InputType
import android.view.View
import com.xgram.XgConfig
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ai.AiModelsHelper
import com.xgram.helpers.ai.AiProviderStore
import com.xgram.ui.showInputDialog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AiProviderEditActivity(private val existingId: String?, private val kind: Int) : SettingsPageActivity() {

    private var draft: AiProviderStore.Provider = AiProviderStore.get(existingId) ?: AiProviderStore.create(kind)
    private var saved: Boolean = existingId != null && AiProviderStore.get(existingId) != null

    override fun getTitle(): CharSequence = draft.name

    private val isCustom get() = draft.kind == XgConfig.TRANSCRIBE_PROVIDER_CUSTOM
    private val isCloudflare get() = draft.kind == XgConfig.TRANSCRIBE_PROVIDER_CF

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val notSet = LocaleController.getString(R.string.XgAiProviderNotSet)
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAiProviderConnection)))
        items.add(UItem.asButton(BUTTON_NAME, LocaleController.getString(R.string.XgAiProviderName), draft.name))
        if (isCustom) {
            items.add(UItem.asButton(BUTTON_URL, LocaleController.getString(R.string.XgAiEndpointUrl), draft.url.ifBlank { notSet }))
            items.add(UItem.asButton(BUTTON_DETECT, LocaleController.getString(R.string.XgAiProviderDetect)))
        }
        if (isCloudflare) {
            items.add(UItem.asButton(BUTTON_ACCOUNT, LocaleController.getString(R.string.XgAiTranscribeAccountId), draft.accountId.ifBlank { notSet }))
        }
        val keyTitle = if (isCloudflare) R.string.XgAiTranscribeApiToken else R.string.XgAiApiKeyHint
        items.add(UItem.asButton(BUTTON_KEY, LocaleController.getString(keyTitle), maskKey(draft.key, notSet)))
        items.add(UItem.asShadow(if (isCustom) LocaleController.getString(R.string.XgAiChatCustomInfo) else null))

        val canChat = AiProviderStore.canChat(draft.kind)
        val canVoice = AiProviderStore.canVoice(draft.kind)
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAiProviderModels)))
        if (canChat) {
            items.add(UItem.asButton(BUTTON_CHAT_MODEL, LocaleController.getString(R.string.XgAiProviderChatModel), draft.chatModel.ifBlank { notSet }))
        }
        if (canVoice) {
            items.add(UItem.asButton(BUTTON_VOICE_MODEL, LocaleController.getString(R.string.XgAiProviderVoiceModel), draft.voiceModel.ifBlank { notSet }))
        }
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAiProviderUseFor)))
        if (canChat) {
            items.add(
                UItem.asCheck(TOGGLE_CHAT, LocaleController.getString(R.string.XgAiProvidersActiveForChat))
                    .setChecked(saved && AiProviderStore.chatProvider()?.id == draft.id)
            )
        }
        if (canVoice) {
            items.add(
                UItem.asCheck(TOGGLE_VOICE, LocaleController.getString(R.string.XgAiProvidersActiveForVoice))
                    .setChecked(saved && AiProviderStore.voiceProvider()?.id == draft.id)
            )
        }
        items.add(UItem.asShadow(null))

        if (saved) {
            items.add(UItem.asButton(BUTTON_DELETE, R.drawable.xgram_trash, LocaleController.getString(R.string.Delete)))
            items.add(UItem.asShadow(null))
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            BUTTON_NAME -> ask(R.string.XgAiProviderName, draft.name) { text ->
                if (text.isBlank()) return@ask false
                draft = draft.copy(name = text)
                true
            }

            BUTTON_URL -> ask(R.string.XgAiEndpointUrl, draft.url, InputType.TYPE_TEXT_VARIATION_URI) { text ->
                draft = draft.copy(url = text)
                true
            }

            BUTTON_ACCOUNT -> ask(R.string.XgAiTranscribeAccountId, draft.accountId) { text ->
                draft = draft.copy(accountId = text)
                true
            }

            BUTTON_KEY -> ask(
                if (isCloudflare) R.string.XgAiTranscribeApiToken else R.string.XgAiApiKeyHint,
                draft.key,
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
            ) { text ->
                draft = draft.copy(key = text)
                true
            }

            BUTTON_DETECT -> detectEndpoint()

            BUTTON_CHAT_MODEL -> AiModelPickerActivity.present(this, draft, false, draft.chatModel) { model ->
                draft = draft.copy(chatModel = model)
                persist()
                listView?.adapter?.update(true)
            }

            BUTTON_VOICE_MODEL -> AiModelPickerActivity.present(this, draft, true, draft.voiceModel) { model ->
                draft = draft.copy(voiceModel = model)
                persist()
                listView?.adapter?.update(true)
            }

            TOGGLE_CHAT -> {
                persist()
                val on = AiProviderStore.chatProvider()?.id != draft.id
                XgConfig.AI_CHAT_PROVIDER_ID.value = if (on) draft.id else AiProviderStore.NONE
                (view as? TextCheckCell)?.isChecked = on
            }

            TOGGLE_VOICE -> {
                persist()
                val on = AiProviderStore.voiceProvider()?.id != draft.id
                XgConfig.AI_VOICE_PROVIDER_ID.value = if (on) draft.id else AiProviderStore.NONE
                (view as? TextCheckCell)?.isChecked = on
            }

            BUTTON_DELETE -> {
                AiProviderStore.remove(draft.id)
                finishFragment()
            }
        }
    }

    private fun ask(titleRes: Int, initial: String, inputType: Int = InputType.TYPE_CLASS_TEXT, apply: (String) -> Boolean) {
        showInputDialog(this, LocaleController.getString(titleRes), initialText = initial, selectAll = true, inputType = inputType) { raw ->
            if (!apply(raw.trim())) return@showInputDialog false
            persist()
            listView?.adapter?.update(true)
            true
        }
    }

    private fun persist() {
        val first = !saved
        AiProviderStore.upsert(draft)
        saved = true
        simpleActionBar?.setTitle(draft.name)
        if (first) {
            // xgram: the first saved provider becomes active so it works immediately
            if (AiProviderStore.canChat(draft.kind) && XgConfig.AI_CHAT_PROVIDER_ID.value.isBlank()) XgConfig.AI_CHAT_PROVIDER_ID.value = draft.id
            if (AiProviderStore.canVoice(draft.kind) && XgConfig.AI_VOICE_PROVIDER_ID.value.isBlank()) XgConfig.AI_VOICE_PROVIDER_ID.value = draft.id
        }
    }

    private fun detectEndpoint() {
        if (draft.url.isBlank()) {
            BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.XgAiEndpointUrl)).show()
            return
        }
        AiModelsHelper.detectEndpoint(draft.url, draft.key) { result ->
            result.onSuccess { base ->
                draft = draft.copy(url = base)
                persist()
                listView?.adapter?.update(true)
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, LocaleController.formatString(R.string.XgAiProviderDetected, base))
                    .show()
            }.onFailure {
                BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.XgAiProviderDetectFailed)).show()
            }
        }
    }

    private fun maskKey(key: String, empty: String): String = when {
        key.isBlank() -> empty
        key.length > 8 -> "••••" + key.takeLast(4)
        else -> "••••"
    }

    companion object {
        private val BUTTON_NAME = XgUtils.generateId()
        private val BUTTON_URL = XgUtils.generateId()
        private val BUTTON_DETECT = XgUtils.generateId()
        private val BUTTON_ACCOUNT = XgUtils.generateId()
        private val BUTTON_KEY = XgUtils.generateId()
        private val BUTTON_CHAT_MODEL = XgUtils.generateId()
        private val BUTTON_VOICE_MODEL = XgUtils.generateId()
        private val TOGGLE_CHAT = XgUtils.generateId()
        private val TOGGLE_VOICE = XgUtils.generateId()
        private val BUTTON_DELETE = XgUtils.generateId()

        fun forExisting(id: String) = AiProviderEditActivity(id, -1)

        fun forNew(kind: Int) = AiProviderEditActivity(null, kind)
    }
}
