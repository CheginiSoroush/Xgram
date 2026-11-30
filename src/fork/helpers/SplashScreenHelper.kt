package com.xgram.helpers

import android.app.Activity
import org.telegram.ui.LaunchActivity

object SplashScreenHelper {
    // xgram: upstream icon set differs from ours, so splash themes come from SplashThemeHelper
    @JvmStatic
    fun sync(activity: Activity?) {
        SplashThemeHelper.apply(activity as? LaunchActivity)
    }
}
