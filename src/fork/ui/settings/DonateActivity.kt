package com.xgram.ui.settings

import android.view.View
import com.xgram.helpers.XgUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.browser.Browser
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class DonateActivity : SettingsPageActivity() {

    private class Method(val icon: Int, val title: String, val value: String, val url: String? = null) {
        val id = XgUtils.generateId()
        val shown get() = if (url != null || value.length <= 26) value else value.take(12) + "…" + value.takeLast(10)
    }

    private val cards = listOf(
        Method(R.drawable.xgram_boosty, "Boosty", "boosty.to/xgram", BOOSTY),
        Method(R.drawable.xgram_patreon, "Patreon", "patreon.com/Xgram", PATREON),
        Method(R.drawable.xgram_monobank, str(R.string.XgDonateMonobankJar), "send.monobank.ua", MONOBANK_JAR),
        Method(R.drawable.xgram_credit_card, str(R.string.XgDonateMonobankCard), "4874 1000 3949 4128"),
    )
    private val crypto = listOf(
        Method(R.drawable.xgram_send, str(R.string.XgDonateDirect), "@xgram · 0.1 GRAM", TELEGRAM_SEND),
        Method(R.drawable.xgram_telegram, "CryptoBot", "t.me/send", CRYPTO_BOT),
    )
    private val usdt = listOf(
        Method(R.drawable.xgram_trx, "USDT · TRON (TRC-20)", TRON),
        Method(R.drawable.xgram_ton, "USDT · TON", TON),
        Method(R.drawable.xgram_solana, "USDT · Solana", SOLANA),
        Method(R.drawable.xgram_tether, "USDT · Ethereum, BSC, Base", EVM),
    )
    private val coins = listOf(
        Method(R.drawable.xgram_ton, "GRAM (TON)", TON),
        Method(R.drawable.xgram_bitcoin, "BTC", BITCOIN),
        Method(R.drawable.xgram_ethereum, "ETH · Ethereum, Base", EVM),
        Method(R.drawable.xgram_bnb_chain, "BNB · BSC", EVM),
        Method(R.drawable.xgram_solana, "SOL", SOLANA),
        Method(R.drawable.xgram_trx, "TRX", TRON),
    )
    private val other = listOf(
        Method(R.drawable.xgram_globe, str(R.string.XgDonateWebsite), "xgram.app/donate", SITE),
    )

    override fun getTitle(): CharSequence = str(R.string.XgDonateSheetTitle)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asShadow(str(R.string.XgDonateSheetInfo)))
        items.add(UItem.asHeader(str(R.string.XgDonateSectionCards)))
        cards.forEach { items.add(mkTwoLineEntry(it.id, it.icon, it.title, it.shown)) }
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(str(R.string.XgDonateSectionCrypto)))
        crypto.forEach { items.add(mkTwoLineEntry(it.id, it.icon, it.title, it.shown)) }
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader("USDT"))
        usdt.forEach { items.add(mkTwoLineEntry(it.id, it.icon, it.title, it.shown)) }
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(str(R.string.XgDonateSectionCoins)))
        coins.forEach { items.add(mkTwoLineEntry(it.id, it.icon, it.title, it.shown)) }
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(str(R.string.XgDonateSectionOther)))
        other.forEach { items.add(mkTwoLineEntry(it.id, it.icon, it.title, it.shown)) }
        items.add(UItem.asShadow(str(R.string.XgDonateThanks)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val method = (cards + crypto + usdt + coins + other).firstOrNull { it.id == item.id } ?: return
        if (method.url != null) {
            Browser.openUrl(context ?: return, method.url)
        } else {
            AndroidUtilities.addToClipboard(method.value.replace(" ", ""))
            BulletinFactory.of(this).createCopyBulletin(str(R.string.XgDonateCopied)).show()
        }
    }

    private fun str(res: Int) = LocaleController.getString(res)

    companion object {
        private const val BOOSTY = "https://boosty.to/xgram/donate"
        private const val PATREON = "https://www.patreon.com/c/Xgram"
        private const val MONOBANK_JAR ="https://send.monobank.ua/jar/RGYa8zo8y"
        private const val CRYPTO_BOT = "https://t.me/send?start=IVncNnKfmByl"
        private const val TELEGRAM_SEND = "https://t.me/sendgrams?to=xgram&amount=0.1&text=thx+for+xgram"
        private const val SITE = "https://xgram.app/donate"
        private const val TON = "UQBVF34OLvKx8trJsMaJfjVOg0kdr75C463c53HfRYav3XyQ"
        private const val EVM = "0x1D0b404e9C2aa1aE18824a2C7f2f428A279edF01"
        private const val SOLANA = "Na3jT5GE73rfSD8RMNUC7VkjWF4jysRjkm8vw93xu94"
        private const val TRON = "TQxoxjRTRe6QZqcyapdA26XaAiaDmt1ZBU"
        private const val BITCOIN = "bc1qh4zs0adawjse4sj75klyp5qs2vlqcsd7y9sp36"
    }
}
