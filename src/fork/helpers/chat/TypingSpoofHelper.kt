package com.xgram.helpers.chat

import com.xgram.XgConfig
import com.xgram.helpers.security.GhostHelper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ChatObject
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment

object TypingSpoofHelper {
    const val ACTION_TYPING = 0
    const val ACTION_RECORD_AUDIO = 1
    const val ACTION_RECORD_ROUND = 7
    const val ACTION_UPLOAD_DOCUMENT = 3
    const val ACTION_UPLOAD_PHOTO = 4
    const val ACTION_UPLOAD_VIDEO = 5
    const val ACTION_GAME_PLAY = 6
    const val ACTION_UPLOAD_ROUND = 8
    const val ACTION_UPLOAD_AUDIO = 9
    const val ACTION_CHOOSE_STICKER = 10

    class Mode(val action: Int, val labelRes: Int)

    @JvmField
    val modes = listOf(
        Mode(ACTION_TYPING, R.string.XgTypingSpoofTyping),
        Mode(ACTION_RECORD_AUDIO, R.string.XgTypingSpoofRecordVoice),
        Mode(ACTION_RECORD_ROUND, R.string.XgTypingSpoofRecordRound),
        Mode(ACTION_UPLOAD_PHOTO, R.string.XgTypingSpoofUploadPhoto),
        Mode(ACTION_UPLOAD_VIDEO, R.string.XgTypingSpoofUploadVideo),
        Mode(ACTION_UPLOAD_DOCUMENT, R.string.XgTypingSpoofUploadDocument),
        Mode(ACTION_UPLOAD_AUDIO, R.string.XgTypingSpoofUploadAudio),
        Mode(ACTION_UPLOAD_ROUND, R.string.XgTypingSpoofUploadRound),
        Mode(ACTION_CHOOSE_STICKER, R.string.XgTypingSpoofChooseSticker),
        Mode(ACTION_GAME_PLAY, R.string.XgTypingSpoofGamePlay),
    )

    @JvmStatic
    fun savedChats(account: Int): List<Long> = XgConfig.TYPING_SPOOF_CHATS.value.mapNotNull {
        val parts = it.split(':')
        if (parts.size == 2 && parts[0].toIntOrNull() == account) parts[1].toLongOrNull() else null
    }

    @JvmStatic
    fun saveChat(account: Int, dialogId: Long) {
        XgConfig.TYPING_SPOOF_CHATS.value = XgConfig.TYPING_SPOOF_CHATS.value + "$account:$dialogId"
    }

    @JvmStatic
    fun forgetChat(account: Int, dialogId: Long) {
        stop(dialogId)
        XgConfig.TYPING_SPOOF_CHATS.value = XgConfig.TYPING_SPOOF_CHATS.value - "$account:$dialogId"
    }

    private const val RESEND_DELAY_MS = 4000L

    // xgram: safety cap auto-stops loop if cleanup is missed
    private const val MAX_DURATION_MS = 10 * 60 * 1000L

    private class Loop(val account: Int, val dialogId: Long, val threadId: Long, val action: Int) {
        private var elapsedMs = 0L
        val runnable: Runnable = Runnable {
            MessagesController.getInstance(account).sendTyping(dialogId, threadId, action, 0)
            elapsedMs += RESEND_DELAY_MS
            if (elapsedMs < MAX_DURATION_MS) {
                AndroidUtilities.runOnUIThread(this@Loop.runnable, RESEND_DELAY_MS)
            } else {
                stop(dialogId)
            }
        }
    }

    private val active = HashMap<Long, Loop>()

    // xgram: stock silently no-ops sendTyping for broadcast channels
    @JvmStatic
    fun canSpoofTyping(account: Int, dialogId: Long): Boolean {
        if (dialogId >= 0) return true
        val chat = MessagesController.getInstance(account).getChat(-dialogId) ?: return true
        return !ChatObject.isChannel(chat) || chat.megagroup
    }

    @JvmStatic
    fun start(account: Int, dialogId: Long, threadId: Long, action: Int) {
        if (!canSpoofTyping(account, dialogId)) return
        stop(dialogId)
        val loop = Loop(account, dialogId, threadId, action)
        active[dialogId] = loop
        // xgram: exempt this dialog's typing from ghost suppression while the spoof loop runs,
        // otherwise GhostHelper.processSendRequest silently drops every fake setTyping request
        GhostHelper.setTypingSpoofActive(dialogId, true)
        AndroidUtilities.runOnUIThread(loop.runnable)
    }

    @JvmStatic
    fun stop(dialogId: Long) {
        val loop = active.remove(dialogId) ?: return
        AndroidUtilities.cancelRunOnUIThread(loop.runnable)
        // cancel goes out while the exemption is still armed so the ghost toggle cannot swallow it
        MessagesController.getInstance(loop.account).sendTyping(dialogId, loop.threadId, 2, 0)
        GhostHelper.setTypingSpoofActive(dialogId, false)
    }

    @JvmStatic
    fun isActive(dialogId: Long): Boolean = active.containsKey(dialogId)

    @JvmStatic
    fun activeAction(dialogId: Long): Int = active[dialogId]?.action ?: -1

    @JvmStatic
    @JvmOverloads
    fun showPicker(fragment: BaseFragment, account: Int, dialogId: Long, threadId: Long, onChanged: (() -> Unit)? = null) {
        val parent = fragment.parentActivity ?: return
        if (!canSpoofTyping(account, dialogId)) {
            org.telegram.ui.Components.BulletinFactory.of(fragment)
                .createErrorBulletin(LocaleController.getString(R.string.XgTypingSpoofUnsupportedChannel))
                .show()
            return
        }
        val entries = listOf(-1 to R.string.XgTypingSpoofOff) + modes.map { it.action to it.labelRes }
        val values = entries.map { it.first }.toIntArray()
        val items = entries.map { com.xgram.ui.settings.RadioDialogBuilder.Item(LocaleController.getString(it.second)) }
        val current = if (isActive(dialogId)) activeAction(dialogId) else -1
        fragment.showDialog(
            com.xgram.ui.settings.RadioDialogBuilder(parent, fragment.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgTypingSpoof))
                .setItems(items, values.indexOf(current).coerceAtLeast(0)) { _, which ->
                    val action = values[which]
                    if (action == -1) stop(dialogId) else start(account, dialogId, threadId, action)
                    onChanged?.invoke()
                }.create()
        )
    }
}
