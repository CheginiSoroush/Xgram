// xgram: inline results master switch + option assembly, ported from exteraGram (GPLv3)
package com.xgram.helpers.inline

import com.xgram.XgConfig
import com.xgram.helpers.inline.math.MathOptions
import com.xgram.helpers.inline.time.TimeZoneOptions

import org.telegram.messenger.LocaleController

import java.time.ZoneId

object InlineResults {

    private val imperialRegions = setOf("US", "LR", "MM")

    // xgram: AngleUnit 0 = degrees, 1 = radians; MeasureSystem 0 = auto, 1 = metric, 2 = imperial
    fun isImperial(): Boolean = when (XgConfig.INLINE_MEASURE_SYSTEM.value) {
        2 -> true
        1 -> false
        else -> LocaleController.getInstance().systemDefaultLocale?.country in imperialRegions
    }

    fun isEnabled(): Boolean =
        XgConfig.INLINE_RESULTS.value && (
            XgConfig.INLINE_MATH_RESULT.value ||
            XgConfig.INLINE_CURRENCY_RATES.value ||
            XgConfig.INLINE_UNIT_CONVERSION.value ||
            XgConfig.INLINE_TIME_ZONES.value
        )

    fun timeZonesEnabled(): Boolean =
        XgConfig.INLINE_RESULTS.value && XgConfig.INLINE_TIME_ZONES.value

    fun options(rates: InlineRates, decimalSeparator: Char, allFeatures: Boolean = false): MathOptions {
        val currencies = allFeatures || XgConfig.INLINE_CURRENCY_RATES.value
        return MathOptions(
            decimalSeparator,
            if (currencies) rates else null,
            if (currencies) rates.localCurrency() else null,
            allFeatures || XgConfig.INLINE_MATH_RESULT.value,
            allFeatures || XgConfig.INLINE_UNIT_CONVERSION.value,
            XgConfig.INLINE_ANGLE_UNIT.value == 0,
            XgConfig.INLINE_DIGIT_GROUPING.value,
            if (allFeatures || XgConfig.INLINE_TIME_ZONES.value) {
                TimeZoneOptions(ZoneId.systemDefault(), places = InlineZonePlaces::lookup)
            } else {
                null
            },
            isImperial()
        )
    }
}
