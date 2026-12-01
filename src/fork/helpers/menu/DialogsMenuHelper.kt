package com.xgram.helpers.menu

import com.xgram.XgConfig
import com.xgram.helpers.dialogs.MainTabsHelper

object DialogsMenuHelper {
    @JvmStatic
    fun isEnabled(item: DialogsMenuConfig.Item): Boolean {
        if (item == DialogsMenuConfig.Item.FEED && !com.xgram.helpers.feed.FeedHelper.isEnabled()) return false
        return XgConfig.DIALOGS_MENU_ITEMS.value.firstOrNull { it.item == item }?.enabled ?: true
    }

    @JvmStatic
    fun hasMainItems(walletAvailable: Boolean, proxyVisible: Boolean): Boolean {
        // #if PLUGINS
        if (!XgConfig.NAVIGATION_DRAWER.value && com.xgram.helpers.plugins.ui.PluginActions.hasRows(com.xgram.helpers.plugins.ui.PluginActions.KIND_GLOBAL)) return true
        // #endif
        val tabsHidden = MainTabsHelper.isHidden
        return DialogsMenuConfig.Item.values().any { item ->
            isEnabled(item) && when (item) {
                DialogsMenuConfig.Item.WALLET -> walletAvailable
                DialogsMenuConfig.Item.PROXY -> proxyVisible || XgConfig.PROXY_MENU_ROW.value
                DialogsMenuConfig.Item.MY_PROFILE -> tabsHidden
                DialogsMenuConfig.Item.CONTACTS -> tabsHidden || !MainTabsHelper.isEnabled(MainTabsMenuConfig.Item.CONTACTS.index)
                DialogsMenuConfig.Item.SETTINGS -> tabsHidden || !MainTabsHelper.isEnabled(MainTabsMenuConfig.Item.SETTINGS.index)
                DialogsMenuConfig.Item.RECENT_CHATS -> com.xgram.helpers.dialogs.RecentChatsHelper.isEnabled()
                DialogsMenuConfig.Item.PARANOIA -> !com.xgram.helpers.security.ParanoiaHelper.isParanoia()
                else -> true
            }
        }
    }
}
