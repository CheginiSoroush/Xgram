package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ai.VoskModels
import com.xgram.helpers.ai.VoskTranscriber
import com.xgram.ui.showInputDialog
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.BulletinFactory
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

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgVoskSection)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_VOSK,
                R.string.XgVoskOffline,
                R.string.XgVoskOfflineInfo,
                XgConfig.AI_TRANSCRIBE_VOSK.value,
            ),
        )
        items.add(
            UItem.asButton(
                BUTTON_VOSK_MODELS,
                LocaleController.getString(R.string.XgVoskModels),
                voskModelsStatus(),
            )
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgVoskSectionInfo)))
    }

    // xgram: one-line summary of downloaded vosk models for the models row
    private fun voskModelsStatus(): String {
        val downloaded = VoskModels.downloadedLangs()
        return if (downloaded.isEmpty()) {
            LocaleController.getString(R.string.XgVoskStatusNone)
        } else {
            downloaded.joinToString(", ") { lang -> VoskModels.find(lang)?.title ?: lang }
        }
    }

    // xgram: vosk model manager — tap a model to download it or delete it
    private fun showModelManager() {
        val activity = getParentActivity() ?: return
        val models = VoskModels.models()
        val labels = models.map { m ->
            val status = when {
                VoskTranscriber.isBusy(m.lang) -> LocaleController.getString(R.string.XgVoskDownloading)
                VoskModels.isDownloaded(m.lang) -> LocaleController.getString(R.string.XgVoskStatusDownloaded)
                else -> LocaleController.formatString(R.string.XgVoskStatusDownload, AndroidUtilities.formatFileSize(m.sizeBytes))
            }
            "${m.title} \u00b7 $status"
        }.toTypedArray()
        AlertDialog.Builder(activity, getResourceProvider())
            .setTitle(LocaleController.getString(R.string.XgVoskModels))
            .setItems(labels) { _, which ->
                val model = models[which]
                if (VoskModels.isDownloaded(model.lang)) {
                    confirmModelDelete(model)
                } else {
                    startModelDownload(model)
                }
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .show()
    }

    private fun confirmModelDelete(model: VoskModels.Entry) {
        val activity = getParentActivity() ?: return
        AlertDialog.Builder(activity, getResourceProvider())
            .setTitle(LocaleController.getString(R.string.XgVoskDeleteTitle))
            .setMessage(LocaleController.formatString(R.string.XgVoskDeleteInfo, model.title))
            .setPositiveButton(LocaleController.getString(R.string.Delete)) { _, _ ->
                runCatching { VoskTranscriber.delete(model.lang) }
                BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, LocaleController.getString(R.string.XgVoskModelDeleted)).show()
                listView?.adapter?.update(true)
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .show()
    }

    private fun startModelDownload(model: VoskModels.Entry) {
        if (VoskTranscriber.isBusy(model.lang)) return
        BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download, LocaleController.getString(R.string.XgVoskDownloading)).show()
        VoskTranscriber.download(
            model,
            onProgress = { _, _ -> },
            onDone = { success, _ ->
                AndroidUtilities.runOnUIThread {
                    BulletinFactory.of(this).createSimpleBulletin(
                        // xgram: R.raw.ic_error does not exist upstream — R.raw.error is the bulletin failure sound
                        if (success) R.raw.ic_download else R.raw.error,
                        LocaleController.getString(if (success) R.string.XgVoskModelDownloaded else R.string.XgVoskModelError),
                    ).show()
                    listView?.adapter?.update(true)
                }
            },
        )
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (onTaskClick(item.id)) return
        when (item.id) {
            TOGGLE_ENABLED -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.AI_TRANSCRIBE_ENABLED.toggle()
            TOGGLE_VOSK -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.AI_TRANSCRIBE_VOSK.toggle()
                if (XgConfig.AI_TRANSCRIBE_VOSK.value) {
                    listView?.adapter?.update(true)
                }
            }
            BUTTON_VOSK_MODELS -> showModelManager()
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
        private val TOGGLE_VOSK = XgUtils.generateId()
        private val BUTTON_VOSK_MODELS = XgUtils.generateId()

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
                SearchRegistry.Entry("ai-transcribe-vosk", R.string.XgVoskOffline, TOGGLE_VOSK),
                SearchRegistry.Entry("vosk-models", R.string.XgVoskModels, BUTTON_VOSK_MODELS),
            ),
        )
    }
}
