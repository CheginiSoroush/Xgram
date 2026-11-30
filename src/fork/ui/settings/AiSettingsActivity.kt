package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ai.AiComposeHelper
import com.xgram.helpers.ai.AiProviderStore
import com.xgram.helpers.ai.AiRolesHelper
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AiSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAiChatTitle)

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            UItem.asButton(
                BUTTON_PROVIDERS,
                R.drawable.xgram_ai_providers,
                LocaleController.getString(R.string.XgAiProvidersTitle),
                providersSummary(),
            )
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgAiProvidersSubtitle)))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAiFeatures)))
        items.add(mkTwoLineEntry(ENTRY_VOICE, R.drawable.xgram_voice_to_text, LocaleController.getString(R.string.XgAiTranscribe), voiceSummary()))
        items.add(mkTwoLineEntry(ENTRY_EDITOR, R.drawable.xgram_ai_editor, LocaleController.getString(R.string.XgAiEditorTitle), editorSummary()))
        items.add(mkTwoLineEntry(ENTRY_SUMMARY, R.drawable.xgram_ai_summary, LocaleController.getString(R.string.XgAiSummary), summarySummary()))
        items.add(mkTwoLineCheckItem(TOGGLE_INSECURE, R.string.XgAiAllowInsecure, R.string.XgAiAllowInsecureInfo, XgConfig.AI_ALLOW_INSECURE.value))
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAiRoles)))
        items.add(UItem.asButton(BUTTON_ROLE, LocaleController.getString(R.string.XgAiRoles), roleSummary()))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgAiRolesSubtitle)))

        items.add(mkSubPageButton(BUTTON_TRANSLATOR, R.drawable.xgram_translator, LocaleController.getString(R.string.XgTranslator)))
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            BUTTON_PROVIDERS -> presentFragment(AiProvidersSettingsActivity())
            ENTRY_VOICE -> presentFragment(AiVoiceSettingsActivity())
            ENTRY_EDITOR -> presentFragment(AiEditorSettingsActivity())
            ENTRY_SUMMARY -> presentFragment(AiSummarySettingsActivity())
            TOGGLE_INSECURE -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.AI_ALLOW_INSECURE.toggle()
            BUTTON_ROLE -> presentFragment(AiRolesSettingsActivity())
            BUTTON_TRANSLATOR -> presentFragment(TranslatorSettingsActivity())
        }
    }

    private fun off() = LocaleController.getString(R.string.PasswordOff)

    private fun status(enabled: Boolean, provider: AiProviderStore.Provider?, model: String): String {
        if (!enabled) return off()
        if (provider == null) return LocaleController.getString(R.string.XgAiProviderNotSet)
        return listOf(AiFeatureSupport.providerName(provider), model).filter { it.isNotBlank() }.joinToString(" • ")
    }

    private fun voiceSummary(): String {
        val p = AiFeatureSupport.effectiveProvider(XgConfig.AI_VOICE_PROVIDER_ID.value, true)
        return status(XgConfig.AI_TRANSCRIBE_ENABLED.value, p, p?.voiceModel.orEmpty())
    }

    private fun editorSummary(): String {
        val e = AiComposeHelper.endpointFor(AiComposeHelper.Feature.EDITOR)
        val provider = AiComposeHelper.providerFor(AiComposeHelper.Feature.EDITOR)
        return status(!XgConfig.HIDE_AI_EDITOR.value, provider, e?.model.orEmpty())
    }

    private fun summarySummary(): String {
        val e = AiComposeHelper.endpointFor(AiComposeHelper.Feature.SUMMARY)
        val provider = AiComposeHelper.providerFor(AiComposeHelper.Feature.SUMMARY)
        return status(XgConfig.AI_SUMMARY_ENABLED.value, provider, e?.model.orEmpty())
    }

    private fun providersSummary(): String {
        val chat = AiProviderStore.chatProvider()?.let(AiFeatureSupport::providerName)
        val voice = AiProviderStore.voiceProvider()?.let(AiFeatureSupport::providerName)
        return when {
            chat == null && voice == null -> LocaleController.getString(R.string.XgAiProviderNotSet)
            chat == voice -> chat.orEmpty()
            else -> listOfNotNull(chat, voice).joinToString(" • ")
        }
    }

    private fun roleSummary(): String =
        AiRolesHelper.activeRoleText().trim().ifEmpty { LocaleController.getString(R.string.XgAiRolesAssistant) }

    companion object {
        private val BUTTON_PROVIDERS = XgUtils.generateId()
        private val ENTRY_VOICE = XgUtils.generateId()
        private val ENTRY_EDITOR = XgUtils.generateId()
        private val ENTRY_SUMMARY = XgUtils.generateId()
        private val TOGGLE_INSECURE = XgUtils.generateId()
        private val BUTTON_ROLE = XgUtils.generateId()
        private val BUTTON_TRANSLATOR = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "ai-compose",
            titleRes = R.string.XgAiChatTitle,
            iconRes = R.drawable.xgram_ai_translation,
            factory = ::AiSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ai-roles-open", R.string.XgAiRoles, BUTTON_ROLE),
                SearchRegistry.Entry("ai-providers", R.string.XgAiProvidersTitle, BUTTON_PROVIDERS),
                SearchRegistry.Entry("ai-feature-voice", R.string.XgAiTranscribe, ENTRY_VOICE),
                SearchRegistry.Entry("ai-feature-editor", R.string.XgAiEditorTitle, ENTRY_EDITOR),
                SearchRegistry.Entry("ai-feature-summary", R.string.XgAiSummary, ENTRY_SUMMARY),
                SearchRegistry.Entry("ai-allow-insecure", R.string.XgAiAllowInsecure, TOGGLE_INSECURE),
                SearchRegistry.Entry("open-translator", R.string.XgTranslator, BUTTON_TRANSLATOR),
            ),
        )
    }
}
