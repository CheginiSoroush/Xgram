package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.ui.showInputDialog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AiVoiceSettingsActivity : AiTaskSettingsActivity(
    true,
    XgConfig.AI_VOICE_PROVIDER_ID,
    XgConfig.AI_VOICE_MODEL,
    BUTTON_PROVIDER,
    BUTTON_MODEL,
) {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAiTranscribe)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val provider = taskProvider()
        addTaskItems(
            items,
            mkTwoLineCheckItem(
                TOGGLE_ENABLED,
                R.string.XgAiTranscribe,
                R.string.XgAiTranscribeInfo,
                XgConfig.AI_TRANSCRIBE_ENABLED.value,
            ),
            provider,
        )

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAiSectionRecognition)))
        items.add(
            UItem.asButton(
                BUTTON_LANGUAGE,
                LocaleController.getString(R.string.XgAiTranscribeLanguage),
                XgConfig.AI_TRANSCRIBE_LANGUAGE.value.ifBlank { LocaleController.getString(R.string.XgAiTranscribeLanguageAuto) },
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_PROMPT,
                LocaleController.getString(R.string.XgAiTranscribePrompt),
                XgConfig.AI_TRANSCRIBE_PROMPT.value.ifBlank { LocaleController.getString(R.string.PasswordOff) },
            )
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgAiTranscribePromptInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (onTaskClick(item.id)) return
        when (item.id) {
            TOGGLE_ENABLED -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.AI_TRANSCRIBE_ENABLED.toggle()
            BUTTON_LANGUAGE -> showInputDialog(
                this,
                LocaleController.getString(R.string.XgAiTranscribeLanguage),
                hint = "en, uk, ru",
                initialText = XgConfig.AI_TRANSCRIBE_LANGUAGE.value,
                selectAll = true,
            ) { text ->
                XgConfig.AI_TRANSCRIBE_LANGUAGE.value = text.trim()
                listView?.adapter?.update(true)
                true
            }
            BUTTON_PROMPT -> showInputDialog(
                this,
                LocaleController.getString(R.string.XgAiTranscribePrompt),
                initialText = XgConfig.AI_TRANSCRIBE_PROMPT.value,
                selectAll = true,
                multiline = true,
            ) { text ->
                XgConfig.AI_TRANSCRIBE_PROMPT.value = text.trim()
                listView?.adapter?.update(true)
                true
            }
        }
    }

    companion object {
        private val TOGGLE_ENABLED = XgUtils.generateId()
        private val BUTTON_PROVIDER = XgUtils.generateId()
        private val BUTTON_MODEL = XgUtils.generateId()
        private val BUTTON_LANGUAGE = XgUtils.generateId()
        private val BUTTON_PROMPT = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "ai-voice",
            titleRes = R.string.XgAiTranscribe,
            iconRes = R.drawable.xgram_voice_to_text,
            factory = ::AiVoiceSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ai-transcribe-enabled", R.string.XgAiTranscribe, TOGGLE_ENABLED),
                SearchRegistry.Entry("ai-voice-provider", R.string.XgAiFeatureProvider, BUTTON_PROVIDER),
                SearchRegistry.Entry("ai-voice-model", R.string.XgAiTranscribeModel, BUTTON_MODEL),
                SearchRegistry.Entry("ai-transcribe-language", R.string.XgAiTranscribeLanguage, BUTTON_LANGUAGE),
                SearchRegistry.Entry("ai-transcribe-prompt", R.string.XgAiTranscribePrompt, BUTTON_PROMPT),
            ),
        )
    }
}
