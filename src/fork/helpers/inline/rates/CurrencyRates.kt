// xgram: currency rate source interface, ported from exteraGram (GPLv3)
package com.xgram.helpers.inline.rates

interface CurrencyRates {
    fun supports(code: String): Boolean
    fun rate(from: String, to: String): Double?
}
