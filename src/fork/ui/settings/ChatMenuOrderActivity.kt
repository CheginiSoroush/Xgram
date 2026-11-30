package com.xgram.ui.settings

import com.xgram.XgConfig
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import com.xgram.helpers.menu.ChatMenuConfig
import com.xgram.helpers.menu.MenuOrderEntry
// #if PLUGINS
import com.xgram.helpers.plugins.ui.PluginActions
// #endif
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R

class ChatMenuOrderActivity : MenuOrderActivity<ChatMenuConfig.Item>() {
    override val config get() = XgConfig.CHAT_MENU_ITEMS
    override val infoStringRes = R.string.XgChatMenuOrderInfo
    override val headerStringRes = R.string.XgChatMenuItems
    override val resetStringRes = R.string.XgChatMenuReset
    // #if PLUGINS
    override val pluginActionKind = PluginActions.KIND_CHAT
    // #endif

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgChatMenuOrder)

    override fun mainRowVisible(entry: MenuOrderEntry<ChatMenuConfig.Item>): Boolean =
        super.mainRowVisible(entry) && !entry.item.isXgramMenuItem

    override fun isToggleable(item: ChatMenuConfig.Item): Boolean =
        item != ChatMenuConfig.Item.XGRAM_MENU

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        fillMainSection(items, adapter)
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgChatMenuXgram)))
        val groupedEntries = entries.filter {
            !it.bottom && rowVisible(it) && isAvailable(it.item) && it.item.isXgramMenuItem
        }
        openReorderSection(adapter, toBottom = false) { reordered -> reorderXgramItems(reordered) }
        for (entry in groupedEntries) items.add(buildRow(entry))
        adapter.reorderSectionEnd()
        // #if PLUGINS
        fillPluginSection(items, adapter)
        // #endif
        fillResetSection(items, adapter)
    }

    private fun reorderXgramItems(items: List<UItem>) {
        val reordered = items.mapNotNull { it.`object` as? ChatMenuConfig.Item }
        val byItem = entries.associateBy { it.item }
        val reorderedEntries = reordered.mapNotNull(byItem::get)
        val visible = entries.filter {
            !it.bottom && rowVisible(it) && isAvailable(it.item) && it.item.isXgramMenuItem
        }
        if (reorderedEntries.size != visible.size) return
        val next = reorderedEntries.iterator()
        entries = entries.map { if (it in visible) next.next() else it }.toMutableList()
        config.value = entries
    }

}
