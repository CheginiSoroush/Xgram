package com.xgram.helpers.chat

import com.xgram.XgConfig
import java.util.concurrent.ConcurrentHashMap

object WidgetAutoplayHelper {
    private val allowed = ConcurrentHashMap.newKeySet<String>()

    @JvmStatic
    fun mayRun(storageKey: String): Boolean = !XgConfig.DONT_AUTOPLAY_WIDGETS.value || storageKey in allowed

    @JvmStatic
    fun allow(storageKey: String) {
        allowed.add(storageKey)
    }
}
