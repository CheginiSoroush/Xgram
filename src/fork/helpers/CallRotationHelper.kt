package com.xgram.helpers

import android.content.pm.ActivityInfo
import com.xgram.XgConfig

object CallRotationHelper {
    @JvmStatic
    fun orientation(): Int =
        if (XgConfig.CALL_ROTATION.value) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
}
