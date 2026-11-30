package com.xgram.helpers.chat

import com.xgram.XgConfig

object AttachHideHelper {
    @JvmStatic
    fun isHidden(key: String): Boolean = key in XgConfig.ATTACH_HIDDEN.value
}
