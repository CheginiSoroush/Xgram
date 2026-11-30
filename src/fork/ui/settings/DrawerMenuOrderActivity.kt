package com.xgram.ui.settings

import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.feed.FeedHelper
import com.xgram.helpers.menu.DrawerMenuConfig
import android.view.View
import com.xgram.helpers.XgUtils
import com.xgram.helpers.menu.MenuOrderEntry
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class DrawerMenuOrderActivity : MenuOrderActivity<DrawerMenuConfig.Item>() {
    override val config get() = XgConfig.DRAWER_MENU_ITEMS
    override val infoStringRes = R.string.XgDrawerMenuOrderInfo
    override val headerStringRes = R.string.XgDrawerMenuItems
    override val resetStringRes = R.string.XgDrawerMenuReset

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgDrawerMenuOrder)

    // dividers are fixed slots: only the ones the user added show up, the rest stay hidden
    override fun rowVisible(entry: MenuOrderEntry<DrawerMenuConfig.Item>): Boolean =
        (entry.item != DrawerMenuConfig.Item.FEED || FeedHelper.isEnabled()) &&
            (!entry.item.isDivider || entry.enabled)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        fillMainSection(items, adapter)
        if (entries.any { it.item.isDivider && !it.enabled }) {
            items.add(UItem.asButton(BUTTON_ADD_DIVIDER, R.drawable.msg_add, LocaleController.getString(R.string.XgDrawerMenuAddDivider)))
        }
        fillResetSection(items, adapter)
    }

    // turning a divider off removes it from the list right away; "Add divider" brings it back
    override fun onRowToggle(entry: MenuOrderEntry<DrawerMenuConfig.Item>, row: MenuOrderRow?) {
        super.onRowToggle(entry, row)
        if (entry.item.isDivider) listView.adapter.update(true)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == BUTTON_ADD_DIVIDER) {
            addDivider()
        } else {
            super.onClick(item, view, position, x, y)
        }
    }

    // appends the next free divider slot after the last main row, like the old standalone screen
    private fun addDivider() {
        val slot = entries.firstOrNull { it.item.isDivider && !it.enabled } ?: return
        val rest = entries.filter { it !== slot }.toMutableList()
        val lastMain = rest.indexOfLast { !it.bottom }
        rest.add(lastMain + 1, slot.copy(enabled = true))
        entries = rest
        config.value = entries
        listView.adapter.update(true)
    }

    override fun onFragmentDestroy() {
        com.xgram.helpers.dialogs.DrawerHelper.reloadItems()
        super.onFragmentDestroy()
    }

    companion object {
        private val BUTTON_ADD_DIVIDER = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "drawer-menu-order",
            titleRes = R.string.XgDrawerMenuOrder,
            iconRes = R.drawable.xgram_side_menu,
            factory = ::DrawerMenuOrderActivity,
            entries = listOf(
                SearchRegistry.Entry("drawer-add-divider", R.string.XgDrawerMenuAddDivider, BUTTON_ADD_DIVIDER),
                // xgram: legacy slug of the former standalone drawer toggle
                SearchRegistry.Entry("drawer-recent-chats", R.string.XgRecentChats),
            ),
        )
    }
}
