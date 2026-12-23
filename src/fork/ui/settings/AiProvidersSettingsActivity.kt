package com.xgram.ui.settings

import android.view.View
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ai.AiProviderStore
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AiProvidersSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAiProvidersTitle)

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            UItem.asTopView(
                LocaleController.getString(R.string.XgAiProvidersTitle),
                LocaleController.getString(R.string.XgAiProvidersSubtitle),
                120,
                "tg_superplaceholders_android_2",
                "🤖🏝️",
            )
        )
        items.add(UItem.asButton(BUTTON_ADD, R.drawable.xgram_add_provider, LocaleController.getString(R.string.XgAiProviderAdd)))
        items.add(UItem.asShadow(null))

        val providers = AiProviderStore.all()
        if (providers.isEmpty()) {
            items.add(UItem.asCenterShadow(LocaleController.getString(R.string.XgAiProvidersEmpty)))
        } else {
            val chatId = AiProviderStore.chatProvider()?.id
            val voiceId = AiProviderStore.voiceProvider()?.id
            for ((index, p) in providers.withIndex()) {
                val tags = ArrayList<String>()
                if (p.id == chatId) tags.add(LocaleController.getString(R.string.XgAiProviderTagChat))
                if (p.id == voiceId) tags.add(LocaleController.getString(R.string.XgAiProviderTagVoice))
                val value = if (tags.isNotEmpty()) tags.joinToString(" • ") else p.chatModel.ifBlank { p.voiceModel }
                items.add(UItem.asButton(ENTRY_BASE + index, AiFeatureSupport.iconFor(p.kind), AiFeatureSupport.providerName(p), value))
            }
            items.add(UItem.asShadow(null))
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        // fixed ids first: BUTTON_ADD is minted from the process-global id pool, which can
        // exceed ENTRY_BASE after enough list renders, and the old unbounded `id >= ENTRY_BASE`
        // range check silently swallowed it (the Add button opened nothing)
        if (item.id == BUTTON_ADD) {
            presentFragment(AiProviderPickerActivity())
            return
        }
        val index = item.id - ENTRY_BASE
        if (index in 0 until AiProviderStore.all().size) {
            AiProviderStore.all().getOrNull(index)?.let { presentFragment(AiProviderEditActivity.forExisting(it.id)) }
        }
    }

    companion object {
        private val BUTTON_ADD = XgUtils.generateId()
        private const val ENTRY_BASE = 26000
    }
}
