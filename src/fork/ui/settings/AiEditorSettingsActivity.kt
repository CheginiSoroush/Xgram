package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ai.AiComposeHelper
import com.xgram.helpers.ai.AiRolesHelper
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AiEditorSettingsActivity : AiTaskSettingsActivity(
    false,
    XgConfig.AI_EDITOR_PROVIDER_ID,
    XgConfig.AI_EDITOR_MODEL,
    BUTTON_PROVIDER,
    BUTTON_MODEL,
) {

    private var temperatureBar: AvatarCornerPreviewCell.AltSeekbar? = null

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAiEditorTitle)

    private fun reasoningLabel(): String = when {
        !XgConfig.AI_REASONING_ENABLED.value -> LocaleController.getString(R.string.PasswordOff)
        XgConfig.AI_REASONING_EFFORT.value == "low" -> LocaleController.getString(R.string.XgAiReasoningLow)
        XgConfig.AI_REASONING_EFFORT.value == "high" -> LocaleController.getString(R.string.XgAiReasoningHigh)
        else -> LocaleController.getString(R.string.XgAiReasoningMedium)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val provider = taskProvider()
        val ready = AiComposeHelper.useOwnEditor()
        addTaskItems(
            items,
            mkTwoLineCheckItem(
                TOGGLE_ENABLED,
                R.string.XgAiEditorTitle,
                if (ready) R.string.XgAiEditorButtonInfo else R.string.XgAiEditorButtonSetupInfo,
                !XgConfig.HIDE_AI_EDITOR.value,
            ),
            provider,
        ) {
            it.add(
                UItem.asButton(
                    BUTTON_ROLE,
                    LocaleController.getString(R.string.XgAiRoles),
                    AiRolesHelper.activeRoleText().trim().ifEmpty { LocaleController.getString(R.string.XgAiRolesAssistant) },
                )
            )
        }

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAiSectionGeneration)))
        items.add(mkTwoLineCheckItem(TOGGLE_ONLY_ANSWER, R.string.XgAiOnlyAnswer, R.string.XgAiOnlyAnswerInfo, XgConfig.AI_ONLY_ANSWER.value))
        items.add(mkTwoLineCheckItem(TOGGLE_QUOTE, R.string.XgAiInsertQuote, R.string.XgAiInsertQuoteInfo, XgConfig.AI_INSERT_QUOTE.value))
        items.add(UItem.asButton(BUTTON_REASONING, LocaleController.getString(R.string.XgAiReasoning), reasoningLabel()))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgAiReasoningInfo)))

        val ctx = context ?: return
        val bar = temperatureBar ?: AvatarCornerPreviewCell.AltSeekbar(
            ctx,
            onDrag = { value, _ -> XgConfig.AI_TEMPERATURE.value = Math.round(value) / 10f },
            min = 0,
            max = 20,
            header = LocaleController.getString(R.string.XgAiSectionTemperature),
            leftText = "0.0",
            rightText = "2.0",
            formatValue = { String.format(java.util.Locale.US, "%.1f", it / 10f) },
        ).also {
            it.setProgress(XgConfig.AI_TEMPERATURE.value / 2f)
            temperatureBar = it
        }
        items.add(UItem.asCustom(bar))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgAiTemperatureInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (onTaskClick(item.id)) return
        when (item.id) {
            TOGGLE_ENABLED -> {
                val hidden = XgConfig.HIDE_AI_EDITOR.toggle()
                (view as? NotificationsCheckCell)?.isChecked = !hidden
            }
            BUTTON_ROLE -> presentFragment(AiRolesSettingsActivity())
            TOGGLE_ONLY_ANSWER -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.AI_ONLY_ANSWER.toggle()
            TOGGLE_QUOTE -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.AI_INSERT_QUOTE.toggle()
            BUTTON_REASONING -> {
                val ctx = parentActivity ?: return
                val labels = arrayOf<CharSequence>(
                    LocaleController.getString(R.string.PasswordOff),
                    LocaleController.getString(R.string.XgAiReasoningLow),
                    LocaleController.getString(R.string.XgAiReasoningMedium),
                    LocaleController.getString(R.string.XgAiReasoningHigh),
                )
                val efforts = arrayOf("", "low", "medium", "high")
                val selected = if (!XgConfig.AI_REASONING_ENABLED.value) 0 else efforts.indexOf(XgConfig.AI_REASONING_EFFORT.value).coerceAtLeast(2)
                showDialog(
                    RadioDialogBuilder(ctx, resourceProvider)
                        .setTitle(LocaleController.getString(R.string.XgAiReasoning))
                        .setItems(labels, selected) { dialog, which ->
                            if (which == 0) {
                                XgConfig.AI_REASONING_ENABLED.value = false
                            } else {
                                XgConfig.AI_REASONING_ENABLED.value = true
                                XgConfig.AI_REASONING_EFFORT.value = efforts[which]
                            }
                            dialog.dismiss()
                            listView?.adapter?.update(true)
                        }
                        .create()
                )
            }
        }
    }

    companion object {
        private val TOGGLE_ENABLED = XgUtils.generateId()
        private val BUTTON_PROVIDER = XgUtils.generateId()
        private val BUTTON_MODEL = XgUtils.generateId()
        private val BUTTON_ROLE = XgUtils.generateId()
        private val TOGGLE_ONLY_ANSWER = XgUtils.generateId()
        private val TOGGLE_QUOTE = XgUtils.generateId()
        private val BUTTON_REASONING = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "ai-editor",
            titleRes = R.string.XgAiEditorTitle,
            iconRes = R.drawable.xgram_ai_editor,
            factory = ::AiEditorSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ai-editor-button", R.string.XgAiEditorTitle, TOGGLE_ENABLED),
                SearchRegistry.Entry("ai-editor-provider", R.string.XgAiFeatureProvider, BUTTON_PROVIDER),
                SearchRegistry.Entry("ai-editor-model", R.string.XgAiTranscribeModel, BUTTON_MODEL),
                SearchRegistry.Entry("ai-role", R.string.XgAiRoles, BUTTON_ROLE),
                SearchRegistry.Entry("ai-only-answer", R.string.XgAiOnlyAnswer, TOGGLE_ONLY_ANSWER),
                SearchRegistry.Entry("ai-insert-quote", R.string.XgAiInsertQuote, TOGGLE_QUOTE),
                SearchRegistry.Entry("ai-reasoning", R.string.XgAiReasoning, BUTTON_REASONING),
            ),
        )
    }
}
