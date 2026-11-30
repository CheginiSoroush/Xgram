package com.xgram.helpers.dialogs

import com.xgram.XgConfig

object ChatListAvatarHelper {
    // xgram: the avatar shrinks inside its original slot, so text, badges and row height keep their places
    @JvmStatic
    fun inset(slotPx: Int): Float = slotPx * (1f - scale()) / 2f

    @JvmStatic
    fun radius(radiusPx: Int): Int = Math.round(radiusPx * scale())

    private fun scale(): Float = XgConfig.CHAT_LIST_AVATAR_PERCENT.value.coerceIn(60, 100) / 100f
}
