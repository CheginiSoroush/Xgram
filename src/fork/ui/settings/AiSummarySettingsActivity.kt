package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ai.AiComposeHelper
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AiSummarySettingsActivity : AiTaskSettingsActivity(
    false,
    XgConfig.AI_SUMMARY_PROVIDER_ID,
    XgConfig.AI_SUMMARY_MODEL,
    BUTTON_PROVIDER,
    BUTTON_MODEL,
) {

    private var temperatureBar: AvatarCornerPreviewCell.AltSeekbar? = null

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAiSummary)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val provider = taskProvider()
        addTaskItems(
            items,
            mkTwoLineCheckItem(
                TOGGLE_ENABLED,
                R.string.XgAiSummary,
                R.string.XgAiSummaryInfo,
                XgConfig.AI_SUMMARY_ENABLED.value,
            ),
            provider,
        )

        val ctx = context ?: return
        val bar = temperatureBar ?: AvatarCornerPreviewCell.AltSeekbar(
            ctx,
            onDrag = { value, _ -> XgConfig.AI_SUMMARY_TEMPERATURE.value = Math.round(value) / 10f },
            min = 0,
            max = 20,
            header = LocaleController.getString(R.string.XgAiSectionTemperature),
            leftText = "0.0",
            rightText = "2.0",
            formatValue = { String.format(java.util.Locale.US, "%.1f", it / 10f) },
        ).also {
            it.setProgress(AiComposeHelper.temperatureFor(AiComposeHelper.Feature.SUMMARY) / 2f)
            temperatureBar = it
        }
        items.add(UItem.asCustom(bar))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgAiSummaryTemperatureInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (onTaskClick(item.id)) return
        if (item.id == TOGGLE_ENABLED) (view as? NotificationsCheckCell)?.isChecked = XgConfig.AI_SUMMARY_ENABLED.toggle()
    }

    companion object {
        private val TOGGLE_ENABLED = XgUtils.generateId()
        private val BUTTON_PROVIDER = XgUtils.generateId()
        private val BUTTON_MODEL = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "ai-summary-page",
            titleRes = R.string.XgAiSummary,
            iconRes = R.drawable.xgram_ai_summary,
            factory = ::AiSummarySettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ai-summary", R.string.XgAiSummary, TOGGLE_ENABLED),
                SearchRegistry.Entry("ai-summary-provider", R.string.XgAiFeatureProvider, BUTTON_PROVIDER),
                SearchRegistry.Entry("ai-summary-model", R.string.XgAiTranscribeModel, BUTTON_MODEL),
            ),
        )
    }
}
