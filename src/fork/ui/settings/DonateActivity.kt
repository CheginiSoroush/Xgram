package com.xgram.ui.settings

import android.view.View
import com.xgram.helpers.XgUtils
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.browser.Browser
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

// xgram: all support flows lead to the Xgram support bot — coffees are paid with Telegram
// Stars inside the bot, so no external donation page is needed.
class DonateActivity : SettingsPageActivity() {

    private class Row(val icon: Int, val titleRes: Int, val infoRes: Int, val url: String) {
        val id = XgUtils.generateId()
    }

    private val rows = listOf(
        Row(R.drawable.xgram_bot, R.string.XgDonateBotTitle, R.string.XgDonateBotInfo, SUPPORT_BOT),
    )

    override fun getTitle(): CharSequence = str(R.string.XgDonateSheetTitle)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asShadow(str(R.string.XgDonateSheetInfo)))
        rows.forEach { items.add(mkTwoLineEntry(it.id, it.icon, str(it.titleRes), str(it.infoRes), chevron = true)) }
        items.add(UItem.asShadow(str(R.string.XgDonateThanks)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val row = rows.firstOrNull { it.id == item.id } ?: return
        Browser.openUrl(context ?: return, row.url)
    }

    private fun str(res: Int) = LocaleController.getString(res)

    companion object {
        const val SUPPORT_BOT = "https://t.me/xgramci_bot"
    }
}
