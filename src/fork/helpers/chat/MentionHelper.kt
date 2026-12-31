package com.xgram.helpers.chat

import com.xgram.XgConfig
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC

// xgram: separator appended after an inserted @mention; empty config = stock space; bots are opt-in.
object MentionHelper {

    @JvmStatic
    fun separator(user: TLGen_User?): String {
        var sep = XgConfig.MENTION_SEPARATOR.value
        if (user != null && user.bot && !XgConfig.MENTION_SEPARATOR_FOR_BOTS.value) return " "
        if (sep.isEmpty()) return " "
        if (!sep.endsWith(" ")) sep += " "
        return sep
    }
}
