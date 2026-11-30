package com.xgram.ui.settings


import android.content.Context
import android.view.View
import com.xgram.XgConfig
import com.xgram.ui.FormattingPopupConfig
import com.xgram.helpers.XgUtils
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class FormattingPopupActivity : SettingsPageActivity() {
    private var entries = XgConfig.FORMATTING_POPUP_ITEMS.value.toMutableList()
    private var reorderSectionId = -1

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgFormattingPopup)

    override fun createView(context: Context): View {
        val view = super.createView(context)
        listView.listenReorder { id, items ->
            if (id != reorderSectionId) return@listenReorder
            val byItem = entries.associateBy { it.item }
            val newOrder = ArrayList<FormattingPopupConfig.Entry>(items.size)
            for (i in items) {
                val key = i.`object` as? FormattingPopupConfig.Item ?: continue
                val existing = byItem[key] ?: continue
                newOrder.add(existing)
            }
            if (newOrder.size == entries.size) {
                entries = newOrder
                XgConfig.FORMATTING_POPUP_ITEMS.value = entries
            }
        }
        listView.allowReorder(true)
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            UItem.asRippleCheck(TOGGLE_ENABLED, LocaleController.getString(R.string.Enable))
                .setChecked(XgConfig.FORMATTING_POPUP.value)
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgFormattingPopupItemsInfo)))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgFormattingPopupItems)))
        reorderSectionId = adapter.reorderSectionStart()
        for (entry in entries) {
            val u = UItem.asCheck(ITEM_BASE + entry.item.ordinal, LocaleController.getString(entry.item.labelRes))
                .setChecked(entry.enabled)
            u.`object` = entry.item
            items.add(u)
        }
        adapter.reorderSectionEnd()
        items.add(UItem.asShadow(null))

        items.add(
            UItem.asButton(
                BUTTON_RESET,
                R.drawable.msg_reset,
                LocaleController.getString(R.string.XgFormattingPopupReset)
            )
        )
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            TOGGLE_ENABLED -> {
                val new = XgConfig.FORMATTING_POPUP.toggle()
                (view as? TextCheckCell)?.setChecked(new)
                (view as? TextCheckCell)?.setBackgroundColorAnimated(
                    new,
                    Theme.getColor(if (new) Theme.key_windowBackgroundChecked else Theme.key_windowBackgroundUnchecked)
                )
            }

            BUTTON_RESET -> {
                XgConfig.FORMATTING_POPUP_ITEMS.resetToDefault()
                entries = FormattingPopupConfig.DEFAULT.toMutableList()
                listView.adapter.update(true)
            }

            else -> {
                val key = item.`object` as? FormattingPopupConfig.Item ?: return
                val idx = entries.indexOfFirst { it.item == key }
                if (idx < 0) return
                entries[idx] = entries[idx].copy(enabled = !entries[idx].enabled)
                XgConfig.FORMATTING_POPUP_ITEMS.value = entries
                listView.adapter.update(true)
            }
        }
    }

    companion object {
        private val TOGGLE_ENABLED = XgUtils.generateId()
        private val BUTTON_RESET = XgUtils.generateId()
        private const val ITEM_BASE = 10000
    }
}
