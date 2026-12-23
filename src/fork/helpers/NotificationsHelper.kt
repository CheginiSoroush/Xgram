package com.xgram.helpers

import androidx.collection.LongSparseArray
import androidx.core.content.edit
import com.xgram.XgConfig
import com.xgram.helpers.chat.BlockedMessagesHelper
// #if PLUGINS
import com.xgram.helpers.plugins.platform.PluginNotifications
import com.xgram.helpers.plugins.telegram.PluginMessageFilters
// #endif
import com.xgram.helpers.security.ParanoiaHelper
import com.xgram.helpers.security.PasscodeHelper
import org.telegram.messenger.MessageObject
import org.telegram.messenger.NotificationsController
import org.telegram.messenger.R
import java.util.concurrent.ConcurrentHashMap

object NotificationsHelper {
    private val prefs by lazy {
        XgPrefs.of("xgram_notifications")
    }

    @JvmStatic
    fun keepAliveForeground(): Boolean = XgConfig.UNIFIED_PUSH.value || XgConfig.FOREGROUND_PUSH_SERVICE.value

    @JvmStatic
    fun smallIconRes(): Int = when (XgConfig.NOTIFICATION_ICON.value) {
        XgConfig.NotificationIconItem.TELEGRAM -> R.drawable.notification
        XgConfig.NotificationIconItem.OLD_XGRAM -> R.drawable.icon_notification_old_xg
        else -> R.drawable.icon_notification_xg
    }

    @JvmStatic
    fun shouldSuppressNotifications(account: Int): Boolean =
        PasscodeHelper.isAccountHidden(account) ||
            ParanoiaHelper.shouldSuppressNotifications()
            // #if PLUGINS
            || PluginNotifications.areNotificationsSuppressed(account)
            // #endif

    @JvmStatic
    fun shouldSuppressMessageNotification(messageObject: MessageObject?): Boolean {
        if (messageObject == null) return false
        // #if PLUGINS
        PluginMessageFilters.awaitVerdicts(listOf(messageObject))
        // #endif
        return BlockedMessagesHelper.shouldHide(messageObject)
            || ParanoiaHelper.isHidden(messageObject.currentAccount, messageObject.dialogId)
    }

    // xgram: senders outside the contact list notify without sound, bots and service chats keep theirs
    @JvmStatic
    fun isNonContactSilence(messageObject: MessageObject): Boolean {
        if (!XgConfig.SILENCE_NON_CONTACTS.value) return false
        val owner = messageObject.messageOwner ?: return false
        if (owner.out || owner.silent) return false
        val dialogId = owner.dialog_id
        if (dialogId <= 0 || messageObject.isReactionPush) return false
        if (dialogId == 777000L) return false
        val user = org.telegram.messenger.MessagesController.getInstance(messageObject.currentAccount).getUser(dialogId) ?: return false
        if (user.bot || user.self || user.contact) return false
        return true
    }

    /** drops a message already shown, like a push the full message or an edit now hides */
    @JvmStatic
    fun removeFromNotifications(messageObject: MessageObject) {
        // xgram: pushMessagesDict is keyed by dialogId (see removeDeletedMessagesFromNotifications) —
        // the old channel-only key silently no-oped for private chats and basic groups
        val ids = LongSparseArray<ArrayList<Int>>()
        ids.put(messageObject.dialogId, arrayListOf(messageObject.id))
        NotificationsController.getInstance(messageObject.currentAccount).removeDeletedMessagesFromNotifications(ids, false)
    }

    /**
     * Stock formats the full notification text from the original text, or from the server's own text for a push.
     * [filtered] is the text the message shows, with spoilers masked.
     */
    @JvmStatic
    fun applyFilteredText(messageObject: MessageObject, text: String?, filtered: String?): String? {
        // #if PLUGINS
        val rewrite = messageObject.xg_rewrite?.text
        // #else
        val rewrite: String? = null
        // #endif
        if (text == null || filtered == null || rewrite == null && !BlockedMessagesHelper.shouldSpoil(messageObject)) return text
        val source = listOfNotNull(messageObject.messageOwner.message, rewrite)
            .filter { it.isNotEmpty() && it in text }
            .maxByOrNull { it.length } ?: return text
        val at = text.lastIndexOf(source)
        return text.replaceRange(at, at + source.length, filtered)
    }

    // Stock's `NotificationsController.wearNotificationsIds` (dialogId -> notification id) is the only record of
    // what is on screen, and every cancel path diffs against it вЂ” but it is in-memory only, while posted
    // notifications outlive the process. Mirroring it to disk is what makes those cancel paths survive a restart.
    private fun getWearIdsKey(account: Int) = "wear_ids_$account"

    @JvmStatic
    fun loadWearNotificationIds(account: Int, into: LongSparseArray<Int>) {
        into.clear()
        val stored = prefs.getString(getWearIdsKey(account), null) ?: return
        for (entry in stored.splitToSequence(',')) {
            val separator = entry.indexOf(':')
            if (separator <= 0) continue
            val dialogId = entry.substring(0, separator).toLongOrNull() ?: continue
            val notificationId = entry.substring(separator + 1).toIntOrNull() ?: continue
            into.put(dialogId, notificationId)
        }
    }

    // Every showOrUpdateNotification re-notify()s ALL per-chat notifications, and notification bridges
    // (Mi Fitness etc.) re-forward every onNotificationPosted without deduping by key or respecting
    // FLAG_ONLY_ALERT_ONCE вЂ” so unchanged reposts must be skipped on our side. Signatures are keyed by
    // notification id; per-account maps are only touched from that account's notificationsQueue.
    private val postedSignatures = ConcurrentHashMap<Int, MutableMap<Int, String>>()

    @JvmStatic
    fun computeNotificationSignature(
        channelId: String?,
        name: String?,
        messages: List<MessageObject>?,
        storyCount: Int,
        maxId: Int,
        locked: Boolean,
        hasAvatar: Boolean,
    ): String = buildString {
        append(channelId).append('|').append(name).append('|').append(storyCount).append('|')
        append(maxId).append('|').append(locked).append('|').append(hasAvatar)
        messages?.forEach {
            append('|').append(it.id).append(':').append(it.messageOwner?.edit_date ?: 0)
        }
    }

    @JvmStatic
    fun shouldSkipNotify(account: Int, notificationId: Int, signature: String?): Boolean {
        if (signature == null) return false
        val map = postedSignatures.getOrPut(account) { HashMap() }
        if (map[notificationId] == signature) return true
        map[notificationId] = signature
        return false
    }

    @JvmStatic
    fun removePostedSignature(account: Int, notificationId: Int) {
        postedSignatures[account]?.remove(notificationId)
    }

    @JvmStatic
    fun clearPostedSignatures(account: Int) {
        postedSignatures[account]?.clear()
    }

    @JvmStatic
    fun saveWearNotificationIds(account: Int, ids: LongSparseArray<Int>) {
        val key = getWearIdsKey(account)
        val stored = (0 until ids.size()).joinToString(",") { "${ids.keyAt(it)}:${ids.valueAt(it)}" }
        if (prefs.getString(key, "") == stored) return
        // commit: this races a process death that may come right after posting the notifications
        prefs.edit(commit = true) {
            if (stored.isEmpty()) remove(key) else putString(key, stored)
        }
    }

}
