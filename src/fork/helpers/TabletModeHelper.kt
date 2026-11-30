package com.xgram.helpers

import com.xgram.XgConfig

object TabletModeHelper {
    @Volatile
    private var forced: Boolean? = null

    @JvmStatic
    fun sync() {
        forced = when (XgConfig.TABLET_MODE.value) {
            XgConfig.TabletModeItem.ON -> true
            XgConfig.TabletModeItem.OFF -> false
            else -> null
        }
    }

    @JvmStatic
    fun apply(real: Boolean): Boolean = forced ?: real
}
