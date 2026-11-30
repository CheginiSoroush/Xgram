package com.xgram.helpers.chat

import com.xgram.XgConfig
import org.telegram.messenger.MessageObject

object VideoMessageHelper {
    @JvmStatic
    fun shouldAutoplayRoundVideo(playingMessage: MessageObject?): Boolean {
        if (XgConfig.DISABLE_VIDEO_MESSAGE_AUTOPLAY.value) return false
        return playingMessage == null || !playingMessage.isRoundVideo
    }

    @JvmStatic
    fun shouldAutoplayRoundPreview(): Boolean =
        !XgConfig.DISABLE_VIDEO_MESSAGE_AUTOPLAY.value
}
