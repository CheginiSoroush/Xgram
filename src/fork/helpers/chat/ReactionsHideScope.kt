// xgram: per-chat-type scope shared by the hide-reactions suite (display/set/badges/entry)
package com.xgram.helpers.chat

import android.view.View

import com.xgram.XgConfig

import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.ui.Cells.ChatActionCell
import org.telegram.ui.Cells.ChatMessageCell

object ReactionsHideScope {

    private const val SCOPE_USERS = 0
    private const val SCOPE_GROUPS = 1
    private const val SCOPE_CHANNELS = 2

    // xgram: mirrors GhostHelper's dialog-type mapping — encrypted chats count as private
    @JvmStatic
    fun scopeOf(dialogId: Long): Int {
        if (dialogId > 0 || DialogObject.isEncryptedDialog(dialogId)) return SCOPE_USERS
        val chat = findChat(-dialogId)
        return if (chat != null && ChatObject.isChannelAndNotMegaGroup(chat)) SCOPE_CHANNELS else SCOPE_GROUPS
    }

    @JvmStatic
    fun enabledFor(configured: Boolean, dialogId: Long): Boolean {
        if (!configured) return false
        return when (scopeOf(dialogId)) {
            SCOPE_USERS -> XgConfig.HIDE_REACTIONS_SCOPE_USERS.value
            SCOPE_GROUPS -> XgConfig.HIDE_REACTIONS_SCOPE_GROUPS.value
            else -> XgConfig.HIDE_REACTIONS_SCOPE_CHANNELS.value
        }
    }

    // xgram: entry animations only know the overlay's cell — resolve the dialog from it;
    // unknown cell types keep the unscoped behavior
    @JvmStatic
    fun enabledForEntry(configured: Boolean, cell: View?): Boolean {
        if (!configured) return false
        val mo = when (cell) {
            is ChatMessageCell -> cell.messageObject
            is ChatActionCell -> cell.messageObject
            else -> null
        } ?: return true
        return enabledFor(configured, mo.getDialogId())
    }

    private fun findChat(chatId: Long): TLGen_Chat? {
        MessagesController.getInstance(UserConfig.selectedAccount).getChat(chatId)?.let { return it }
        for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            MessagesController.getInstance(a).getChat(chatId)?.let { return it }
        }
        return null
    }
}
