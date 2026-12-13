// xgram: inline rates source over our ExchangeRates (Coinbase + Wallex) and Telegram Stars,
// ported from exteraGram's InlineRates (GPLv3)
package com.xgram.helpers.inline

import android.os.SystemClock

import com.xgram.XgConfig
import com.xgram.helpers.inline.rates.Currencies
import com.xgram.helpers.inline.rates.CurrencyRates
import com.xgram.helpers.pillstack.ExchangeRates

import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities

class InlineRates(private val onUpdated: Runnable) : CurrencyRates {

    companion object {
        private const val RETRY_INTERVAL = 30 * 1000L
        private const val REFRESH_INTERVAL = 5 * 60 * 1000L
        private const val STARS_RATE_SCALE = 100_000.0
    }

    private var requesting = false
    private var requestedAt = 0L

    private var localCurrencyResolved = false
    private var localCurrency: String? = null

    override fun supports(code: String): Boolean =
        code == Currencies.STARS || ExchangeRates.isSupportedCurrency(code)

    override fun rate(from: String, to: String): Double? {
        val fromUsd = usdRate(from) ?: return null
        val toUsd = usdRate(to) ?: return null
        return if (toUsd == 0.0) null else fromUsd / toUsd
    }

    private fun usdRate(code: String): Double? {
        if (code == Currencies.STARS) {
            // xgram: the upstream property is a star-projected generic, box it before comparing
            val rate = try {
                (MessagesController.getInstance(UserConfig.selectedAccount).config.starsUsdSellRate1000.get() as? Number)?.toInt()
            } catch (e: Exception) {
                null
            } ?: 0
            return if (rate > 0) rate / STARS_RATE_SCALE else null
        }
        val state = ExchangeRates.getCached()
        val rate = state?.getUsdRate(code)
        if (rate == null || rate.signum() == 0) {
            request(RETRY_INTERVAL)
            return null
        }
        request(REFRESH_INTERVAL)
        return rate.toDouble()
    }

    fun localCurrency(): String? {
        if (localCurrencyResolved) {
            return localCurrency
        }
        val target = XgConfig.INLINE_TARGET_CURRENCY.value
        localCurrency = if (target.isNotEmpty() && supports(target)) {
            target
        } else {
            ExchangeRates.resolveTargetCurrency(null)
        }
        localCurrencyResolved = true
        return localCurrency
    }

    private fun request(interval: Long) {
        val now = SystemClock.elapsedRealtime()
        if (requesting || requestedAt != 0L && now - requestedAt < interval) {
            return
        }
        requesting = true
        requestedAt = now
        Utilities.globalQueue.postRunnable {
            AndroidUtilities.runOnUIThread {
                ExchangeRates.fetch { state ->
                    requesting = false
                    if (state != null) {
                        onUpdated.run()
                    }
                }
            }
        }
    }
}
