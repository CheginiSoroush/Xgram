package com.xgram.helpers

import android.os.Build
import com.xgram.helpers.theme.MonetHelper
import com.xgram.ui.appicons.AppIcons
import org.telegram.messenger.R
import org.telegram.ui.LaunchActivity
import org.telegram.ui.LauncherIconController.LauncherIcon

object SplashThemeHelper {
    @JvmStatic
    fun apply(activity: LaunchActivity?) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val mode = MonetHelper.getThemeMode()
        val icon = AppIcons.current()
        // xgram: monet recolors only our own dish icons; every other launcher icon keeps its own splash
        val theme = if (mode != MonetHelper.ThemeMode.DISABLED && (icon == LauncherIcon.DEFAULT || icon == LauncherIcon.OLD)) {
            monetTheme(mode, icon == LauncherIcon.OLD)
        } else {
            iconTheme(icon)
        }
        try {
            activity.splashScreen.setSplashScreenTheme(theme)
        } catch (_: Throwable) {
        }
    }

    private fun iconTheme(icon: LauncherIcon): Int = when (icon) {
        LauncherIcon.DEFAULT -> R.style.Theme_TMessages_Start
        LauncherIcon.OLD -> R.style.Theme_TMessages_Start_Old
        LauncherIcon.XG_VIOLET -> R.style.Theme_TMessages_Start_Violet
        LauncherIcon.STOCK, LauncherIcon.DISGUISE -> R.style.XgSplashStock
        LauncherIcon.VINTAGE -> R.style.XgSplashVintage
        LauncherIcon.AQUA -> R.style.XgSplashAqua
        LauncherIcon.PREMIUM -> R.style.XgSplashPremium
        LauncherIcon.TURBO -> R.style.XgSplashTurbo
        LauncherIcon.NOX -> R.style.XgSplashNox
            LauncherIcon.RADAR -> R.style.XgSplashConceptRadar
            LauncherIcon.CONSTELLATION -> R.style.XgSplashConceptConstellation
            LauncherIcon.ORBIT -> R.style.XgSplashConceptOrbit
            LauncherIcon.AVATAR -> R.style.XgSplashConceptAvatar
            LauncherIcon.NOTHING -> R.style.XgSplashConceptNothing
            LauncherIcon.MONO -> R.style.XgSplashConceptMono
            LauncherIcon.SUNSET -> R.style.XgSplashConceptSunset
            LauncherIcon.AMETHYST -> R.style.XgSplashConceptAmethyst
            LauncherIcon.AURORA -> R.style.XgSplashConceptAurora
            LauncherIcon.GOOGLE26 -> R.style.XgSplashConceptGoogle26
            LauncherIcon.LUNAR -> R.style.XgSplashConceptLunar
            LauncherIcon.MATHBOOK -> R.style.XgSplashConceptMathbook
            LauncherIcon.JUNGLE -> R.style.XgSplashConceptJungle
            LauncherIcon.GOLD -> R.style.XgSplashConceptGold
            LauncherIcon.DISH -> R.style.XgSplashConceptDish
            LauncherIcon.BLUSH -> R.style.XgSplashConceptBlush
            LauncherIcon.NOX_SKY -> R.style.XgSplashConceptNoxSky
            LauncherIcon.INVERSE -> R.style.XgSplashConceptInverse
            LauncherIcon.OSU -> R.style.XgSplashConceptOsu
            LauncherIcon.AMONG_US -> R.style.XgSplashConceptAmongUs
            LauncherIcon.CRIMSON -> R.style.XgSplashConceptCrimson
            LauncherIcon.PRISM -> R.style.XgSplashConceptPrism
    }

    private fun monetTheme(mode: MonetHelper.ThemeMode, old: Boolean): Int = when (mode) {
        MonetHelper.ThemeMode.LIGHT -> if (old) R.style.XgSplashOldMonetIconLight else R.style.XgSplashMonetIconLight
        MonetHelper.ThemeMode.DARK -> if (old) R.style.XgSplashOldMonetIconDark else R.style.XgSplashMonetIconDark
        MonetHelper.ThemeMode.AMOLED -> if (old) R.style.XgSplashOldMonetIconAmoled else R.style.XgSplashMonetIconAmoled
        MonetHelper.ThemeMode.AUTO -> if (old) R.style.XgSplashOldMonetIconAuto else R.style.XgSplashMonetIconAuto
        MonetHelper.ThemeMode.AUTO_AMOLED -> if (old) R.style.XgSplashOldMonetIconAutoAmoled else R.style.XgSplashMonetIconAutoAmoled
        else -> if (old) R.style.XgSplashOldMonetIcon else R.style.XgSplashMonetIcon
    }
}
