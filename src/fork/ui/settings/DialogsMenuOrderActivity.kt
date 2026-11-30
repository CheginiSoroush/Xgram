package com.xgram.ui.settings

import com.xgram.XgConfig
import com.xgram.helpers.feed.FeedHelper
import com.xgram.helpers.menu.DialogsMenuConfig
import com.xgram.helpers.menu.MenuOrderEntry
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R

class DialogsMenuOrderActivity : MenuOrderActivity<DialogsMenuConfig.Item>() {
    override val config get() = XgConfig.DIALOGS_MENU_ITEMS
    override val infoStringRes = R.string.XgDialogsMenuOrderInfo
    override val headerStringRes = R.string.XgDialogsMenuItems
    override val resetStringRes = R.string.XgDialogsMenuReset

    override fun rowVisible(entry: MenuOrderEntry<DialogsMenuConfig.Item>): Boolean =
        entry.item != DialogsMenuConfig.Item.FEED || FeedHelper.isEnabled()

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgDialogsMenuOrder)
}
