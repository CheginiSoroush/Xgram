package com.xgram.ui.settings

import android.view.View
import com.xgram.helpers.XgUtils
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.browser.Browser
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

// xgram: all support flows lead to the Xgram developer's own pages — the upstream Boosty,
// Patreon, monobank and wallet addresses belonged to the original project and were removed.
class DonateActivity : SettingsPageActivity() {

    private class Row(val icon: Int, val titleRes: Int, val infoRes: Int, val url: String) {
        val id = XgUtils.generateId()
    }

    private val rows = listOf(
        Row(R.drawable.xgram_coffee, R.string.XgDonateBmcTitle, R.string.XgDonateBmcInfo, BUY_ME_A_COFFEE),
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
        /** Point BUY_ME_A_COFFEE at the live page once it exists. */
        const val BUY_ME_A_COFFEE = "https://www.buymeacoffee.com/xgram"
        const val SUPPORT_BOT = "https://t.me/xgramci_bot"
    }
}
