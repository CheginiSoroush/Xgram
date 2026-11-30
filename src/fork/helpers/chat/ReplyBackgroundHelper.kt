package com.xgram.helpers.chat

import com.xgram.XgConfig

object ReplyBackgroundHelper {

    @JvmStatic
    fun shouldDrawBackground(): Boolean = !XgConfig.HIDE_REPLY_BACKGROUND.value

    @JvmStatic
    fun shouldDrawEmoji(): Boolean = !XgConfig.HIDE_REPLY_BACKGROUND_EMOJI.value

    @JvmStatic
    fun shouldAllowCustomColors(): Boolean = !XgConfig.DISABLE_REPLY_CUSTOM_COLORS.value
}

