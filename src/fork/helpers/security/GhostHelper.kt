package com.xgram.helpers.security

import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.text.SpannableStringBuilder
import android.text.Spanned
import androidx.core.content.ContextCompat
import com.xgram.XgConfig
import com.xgram.ui.settings.RadioDialogBuilder
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.RequestDelegate
import org.telegram.tgnet.RequestDelegateTimestamp
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLMethod
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_account
import org.telegram.tgnet.tl.TL_phone
import org.telegram.tgnet.tl.TL_stories
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.SimpleTextView
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ColoredImageSpan
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

enum class SuppressKind {
    READ,
    TYPING,
    ONLINE,
    VOICE_READ,
    STORY_READ,
    POST_VIEW,
}

object GhostHelper {

    private val temporarilyAllowedDialogs: MutableSet<Long> = Collections.newSetFromMap(ConcurrentHashMap())
    private val allowedRequests: MutableSet<TLObject> = Collections.synchronizedSet(Collections.newSetFromMap(IdentityHashMap()))
    private val pendingOffline: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    private val allowedReadContents = ConcurrentHashMap<Int, Long>()

    // xgram: one-time photo/video view reports are read receipts, not "played" voice markers
    @JvmStatic
    fun allowReadContents(mid: Int) {
        if (mid == 0) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (allowedReadContents.size > 32) allowedReadContents.entries.removeAll { now - it.value > 60_000L }
        allowedReadContents[mid] = now
    }

    // xgram: TL_messages_readMessageContents carries only message ids with no peer, so per-chat
    // read overrides cannot resolve a dialog from the request alone. markMessageContentAsRead
    // notes the dialog of every mid it marks here, right before the read receipt goes out
    private val readContentsDialogs = ConcurrentHashMap<Int, Long>()
    private val readContentsDialogsAt = ConcurrentHashMap<Int, Long>()

    @JvmStatic
    fun noteReadContentsDialog(mid: Int, dialogId: Long) {
        if (mid == 0 || dialogId == 0L) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (readContentsDialogs.size > 32) {
            readContentsDialogsAt.entries.removeAll {
                val stale = now - it.value > 60_000L
                if (stale) readContentsDialogs.remove(it.key)
                stale
            }
        }
        readContentsDialogs[mid] = dialogId
        readContentsDialogsAt[mid] = now
    }

    // xgram: mirrors the 60s freshness window of allowedReadContents
    private fun readContentsDialogFor(mid: Int, now: Long): Long? {
        val dialogId = readContentsDialogs[mid] ?: return null
        val at = readContentsDialogsAt[mid] ?: return null
        return if (now - at < 60_000L) dialogId else null
    }

    @JvmStatic
    fun isGhostActive(): Boolean = XgConfig.GHOST_MODE_ENABLED.value

    @JvmStatic
    fun setGhostMode(enabled: Boolean) {
        XgConfig.GHOST_MODE_ENABLED.value = enabled
        syncPresence(UserConfig.selectedAccount)
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged)
        // xgram: dialogs list rows only rebind their ghost badge on updateInterfaces, not mainUserInfoChanged
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL)
    }

    @JvmStatic
    fun toggleGhostMode(): Boolean {
        val newState = !XgConfig.GHOST_MODE_ENABLED.value
        setGhostMode(newState)
        return newState
    }

    @JvmStatic
    fun applyChatTitleGhost(parentFragment: ChatActivity?, titleTextView: SimpleTextView?) {
        if (titleTextView == null) return
        val dialogId = parentFragment?.dialogId ?: 0L
        if (dialogId != 0L && isGhostActiveForDialog(dialogId) && !XgConfig.GHOST_HIDE_APP_BAR_ICON.value) {
            val ghost = ContextCompat.getDrawable(titleTextView.context, R.drawable.xg_ghost_filled)?.mutate()
            if (ghost != null) {
                ghost.setBounds(0, 0, AndroidUtilities.dp(15f), AndroidUtilities.dp(15f))
                val color = Theme.getColor(Theme.key_actionBarDefaultSubtitle, parentFragment?.resourceProvider)
                ghost.setColorFilter(PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN))
            }
            titleTextView.setLeftDrawable(ghost)
        } else {
            titleTextView.setLeftDrawable(null)
        }
    }

    // xgram: dialogs-list counterpart of applyChatTitleGhost; folded into the name text so the existing
    // ellipsize/measure pass in DialogCell absorbs it without touching its badge-reservation math
    @JvmStatic
    fun applyDialogListGhost(name: CharSequence?, dialogId: Long): CharSequence? {
        if (name == null || dialogId == 0L || XgConfig.GHOST_HIDE_APP_BAR_ICON.value || !isGhostActiveForDialog(dialogId)) return name
        val ssb = SpannableStringBuilder("  ").append(name)
        val span = ColoredImageSpan(R.drawable.xg_ghost_filled, ColoredImageSpan.ALIGN_CENTER).apply {
            setSize(AndroidUtilities.dp(15f))
            setTranslateX(AndroidUtilities.dp(-2f).toFloat())
            setOverrideColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
        }
        ssb.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return ssb
    }

    const val OVERRIDE_DEFAULT = 0
    const val OVERRIDE_ALWAYS = 1
    const val OVERRIDE_NEVER = 2

    class ChatOverride(@JvmField val read: Int, @JvmField val typing: Int) {
        val isDefault: Boolean get() = read == OVERRIDE_DEFAULT && typing == OVERRIDE_DEFAULT
    }

    private val DEFAULT_OVERRIDE = ChatOverride(OVERRIDE_DEFAULT, OVERRIDE_DEFAULT)

    @Volatile
    private var overridesSource: Set<String>? = null

    @Volatile
    private var overridesCache: Map<Long, ChatOverride> = emptyMap()

    // xgram: TypingSpoof loops send fake setTyping for these dialogs. The user explicitly asked for
    // activity in that chat, so the global hide-typing toggle must not silently swallow the spoof.
    // A per-chat override (ALWAYS/NEVER) still wins over this exemption.
    private val typingSpoofDialogs: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    @JvmStatic
    fun setTypingSpoofActive(dialogId: Long, active: Boolean) {
        if (dialogId == 0L) return
        if (active) typingSpoofDialogs.add(dialogId) else typingSpoofDialogs.remove(dialogId)
    }

    // xgram: entries are "dialogId:read:typing" with signed ids, so user 123 and chat -123 never collide
    private fun overrides(): Map<Long, ChatOverride> {
        val source = XgConfig.GHOST_CHAT_OVERRIDES.value
        if (source === overridesSource) return overridesCache
        val parsed = parseOverrides(source)
        overridesCache = parsed
        overridesSource = source
        return parsed
    }

    private fun parseOverrides(source: Set<String>): HashMap<Long, ChatOverride> {
        val parsed = HashMap<Long, ChatOverride>()
        for (entry in source) {
            val parts = entry.split(':')
            if (parts.size != 3) continue
            val id = parts[0].toLongOrNull() ?: continue
            val read = parts[1].toIntOrNull()?.takeIf { it in OVERRIDE_DEFAULT..OVERRIDE_NEVER } ?: continue
            val typing = parts[2].toIntOrNull()?.takeIf { it in OVERRIDE_DEFAULT..OVERRIDE_NEVER } ?: continue
            val o = ChatOverride(read, typing)
            if (id != 0L && !o.isDefault) parsed[id] = o
        }
        return parsed
    }

    private fun saveOverrides(map: Map<Long, ChatOverride>) {
        XgConfig.GHOST_CHAT_OVERRIDES.value =
            map.filterValues { !it.isDefault }.mapTo(HashSet()) { (id, o) -> "$id:${o.read}:${o.typing}" }
    }

    @JvmStatic
    fun getChatOverride(dialogId: Long): ChatOverride =
        if (dialogId == 0L) DEFAULT_OVERRIDE else overrides()[dialogId] ?: DEFAULT_OVERRIDE

    @JvmStatic
    fun setChatOverride(dialogId: Long, read: Int, typing: Int) {
        if (dialogId == 0L) return
        val map = HashMap(overrides())
        map[dialogId] = ChatOverride(read, typing)
        saveOverrides(map)
    }

    @JvmStatic
    fun removeChatOverride(dialogId: Long) {
        val map = HashMap(overrides())
        if (map.remove(dialogId) != null) saveOverrides(map)
    }

    // xgram: never pruned -- dropping a chat that is just not loaded yet would silently change its behaviour
    @JvmStatic
    fun getOverriddenDialogs(): List<Long> = overrides().keys.sorted()

    @JvmStatic
    fun isGhostActiveForDialog(dialogId: Long): Boolean {
        // xgram: Saved Messages is your own dialog -- there is no one to hide from, so no badge
        if (dialogId != 0L && dialogId == UserConfig.getInstance(UserConfig.selectedAccount).clientUserId) return false
        val o = getChatOverride(dialogId)
        if (o.read == OVERRIDE_ALWAYS || o.typing == OVERRIDE_ALWAYS) return true
        if (!isGhostActive() || !isInGlobalScope(dialogId)) return false
        return !(o.read == OVERRIDE_NEVER && o.typing == OVERRIDE_NEVER)
    }

    // xgram: the per-chat menu entry is for users and groups, not broadcast channels
    @JvmStatic
    fun isChannelDialog(dialogId: Long): Boolean {
        if (dialogId >= 0 || DialogObject.isEncryptedDialog(dialogId)) return false
        val chat = findChat(-dialogId) ?: return false
        return ChatObject.isChannelAndNotMegaGroup(chat)
    }

    // xgram: global ghost can skip whole chat types, e.g. channels where hidden reads only pile up unread elsewhere
    @JvmStatic
    fun isInGlobalScope(dialogId: Long): Boolean {
        if (dialogId == 0L) return true
        if (dialogId > 0 || DialogObject.isEncryptedDialog(dialogId)) return XgConfig.GHOST_SCOPE_USERS.value
        val chat = findChat(-dialogId) ?: return XgConfig.GHOST_SCOPE_GROUPS.value
        return if (ChatObject.isChannelAndNotMegaGroup(chat)) XgConfig.GHOST_SCOPE_CHANNELS.value else XgConfig.GHOST_SCOPE_GROUPS.value
    }

    private fun findChat(chatId: Long): TLGen_Chat? {
        MessagesController.getInstance(UserConfig.selectedAccount).getChat(chatId)?.let { return it }
        for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            MessagesController.getInstance(a).getChat(chatId)?.let { return it }
        }
        return null
    }

    @JvmStatic
    fun shouldSuppress(dialogId: Long, kind: SuppressKind): Boolean {
        val o = getChatOverride(dialogId)
        val chatOverride = when (kind) {
            SuppressKind.READ, SuppressKind.VOICE_READ -> o.read
            SuppressKind.TYPING -> o.typing
            SuppressKind.ONLINE, SuppressKind.STORY_READ, SuppressKind.POST_VIEW -> OVERRIDE_DEFAULT
        }
        if (chatOverride == OVERRIDE_NEVER) return false
        // xgram: spoof exemption sits between the override poles and the global toggles, so an
        // explicit per-chat override (ALWAYS suppress / NEVER suppress) still beats the spoof
        if (kind == SuppressKind.TYPING && chatOverride == OVERRIDE_DEFAULT && typingSpoofDialogs.contains(dialogId)) return false
        if (dialogId != 0L && temporarilyAllowedDialogs.contains(dialogId)) return false
        val suppress = if (chatOverride == OVERRIDE_ALWAYS) {
            true
        } else if (!XgConfig.GHOST_MODE_ENABLED.value || !isInGlobalScope(dialogId)) {
            false
        } else when (kind) {
            SuppressKind.READ -> XgConfig.GHOST_HIDE_READ.value
            SuppressKind.TYPING -> XgConfig.GHOST_HIDE_TYPING.value
            SuppressKind.ONLINE -> XgConfig.GHOST_PRESENCE_MODE.value == XgConfig.GhostPresenceModeItem.HIDDEN
            SuppressKind.VOICE_READ -> XgConfig.GHOST_HIDE_VOICE_READ.value || XgConfig.GHOST_HIDE_READ.value
            SuppressKind.STORY_READ -> XgConfig.GHOST_HIDE_STORY_READ.value
            SuppressKind.POST_VIEW -> XgConfig.GHOST_HIDE_POST_VIEWS.value
        }
        if (suppress && org.telegram.messenger.BuildVars.LOGS_ENABLED) {
            android.util.Log.d(
                "GhostMode",
                "suppress dialogId=$dialogId kind=$kind override=${o.read}/${o.typing} read=${XgConfig.GHOST_HIDE_READ.value} " +
                    "voiceRead=${XgConfig.GHOST_HIDE_VOICE_READ.value} storyRead=${XgConfig.GHOST_HIDE_STORY_READ.value} " +
                    "postViews=${XgConfig.GHOST_HIDE_POST_VIEWS.value} " +
                    "typing=${XgConfig.GHOST_HIDE_TYPING.value} presence=${XgConfig.GHOST_PRESENCE_MODE.value}"
            )
        }
        return suppress
    }

    @JvmStatic
    fun overrideLabel(state: Int): String = LocaleController.getString(
        when (state) {
            OVERRIDE_ALWAYS -> R.string.XgGhostOverrideAlways
            OVERRIDE_NEVER -> R.string.XgGhostOverrideNever
            else -> R.string.XgGhostOverrideDefault
        }
    )

    @JvmStatic
    fun overrideSummary(dialogId: Long): String {
        val o = getChatOverride(dialogId)
        return LocaleController.formatString(R.string.XgGhostOverrideRead, overrideLabel(o.read)) + ", " +
            LocaleController.formatString(R.string.XgGhostOverrideTyping, overrideLabel(o.typing))
    }

    // xgram: chat/profile menu entry -- per-chat read and typing overrides plus mark-as-read when reads are hidden
    @JvmStatic
    @JvmOverloads
    fun showChatOverridesDialog(fragment: BaseFragment, account: Int, dialogId: Long, onChanged: Runnable? = null) {
        val context = fragment.parentActivity ?: return
        if (dialogId == 0L) return
        val o = getChatOverride(dialogId)
        val rows = arrayListOf<CharSequence>(
            LocaleController.formatString(R.string.XgGhostOverrideRead, overrideLabel(o.read)),
            LocaleController.formatString(R.string.XgGhostOverrideTyping, overrideLabel(o.typing)),
        )
        if (shouldSuppress(dialogId, SuppressKind.READ)) rows.add(LocaleController.getString(R.string.XgMarkChatAsRead))
        fragment.showDialog(
            AlertDialog.Builder(context, fragment.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgGhostMode))
                .setItems(rows.toTypedArray()) { _, which ->
                    when (which) {
                        0, 1 -> pickOverrideState(fragment, dialogId, which == 0, onChanged)
                        2 -> {
                            markDialogAsRead(account, dialogId)
                            BulletinFactory.of(fragment)
                                .createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.XgMarkChatAsReadDone))
                                .show()
                        }
                    }
                }
                .create()
        )
    }

    private fun pickOverrideState(fragment: BaseFragment, dialogId: Long, read: Boolean, onChanged: Runnable?) {
        val context = fragment.parentActivity ?: return
        val o = getChatOverride(dialogId)
        val states = intArrayOf(OVERRIDE_DEFAULT, OVERRIDE_ALWAYS, OVERRIDE_NEVER)
        val current = if (read) o.read else o.typing
        fragment.showDialog(
            RadioDialogBuilder(context, fragment.resourceProvider)
                .setTitle(LocaleController.getString(if (read) R.string.XgGhostOverrideReadTitle else R.string.XgGhostOverrideTypingTitle))
                .setSubtitle(LocaleController.getString(if (read) R.string.XgGhostOverrideReadInfo else R.string.XgGhostOverrideTypingInfo))
                .setItems(states.map { RadioDialogBuilder.Item(overrideLabel(it)) }, states.indexOf(current)) { _, which ->
                    val state = states[which]
                    val latest = getChatOverride(dialogId)
                    if (read) setChatOverride(dialogId, state, latest.typing) else setChatOverride(dialogId, latest.read, state)
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged)
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL)
                    onChanged?.run()
                }
                .create()
        )
    }

    @JvmStatic
    fun shouldSuppressRead(dialogId: Long): Boolean = shouldSuppress(dialogId, SuppressKind.READ)

    // xgram: hidden = unread the server still counts at or below localMax, valid while its read max equals serverMax
    private class LocalRead(val localMax: Int, val serverMax: Int, val hidden: Int)

    private fun localReadKey(dialogId: Long, topicId: Long): String =
        if (topicId == 0L) "xg_ghost_read_$dialogId" else "xg_ghost_read_${dialogId}_$topicId"

    private fun loadLocalRead(account: Int, dialogId: Long, topicId: Long): LocalRead? {
        val prefs = UserConfig.getInstance(account).preferences
        val parts = prefs.getString(localReadKey(dialogId, topicId), null)?.split(',')?.mapNotNull { it.toIntOrNull() }
        if (parts != null && parts.size == 3) return LocalRead(parts[0], parts[1], parts[2])
        if (topicId == 0L) return null
        val legacy = prefs.getInt("xg_ghost_topic_read_${dialogId}_$topicId", 0)
        return if (legacy > 0) LocalRead(legacy, 0, 0) else null
    }

    private fun clearLocalRead(account: Int, dialogId: Long, topicId: Long, maxId: Int) {
        val r = loadLocalRead(account, dialogId, topicId) ?: return
        if (maxId < r.localMax) return
        val edit = UserConfig.getInstance(account).preferences.edit().remove(localReadKey(dialogId, topicId))
        if (topicId != 0L) edit.remove("xg_ghost_topic_read_${dialogId}_$topicId")
        edit.apply()
    }

    private fun storeLocalRead(account: Int, dialogId: Long, topicId: Long, maxId: Int, topMessage: Int, serverReadMax: Int, unreadBefore: Int, countDiff: Int) {
        val prev = loadLocalRead(account, dialogId, topicId)?.takeIf { serverReadMax <= it.localMax }
        if (prev != null && maxId <= prev.localMax) return
        val floor = prev?.localMax ?: serverReadMax
        val cleared = (if (countDiff == 0 || maxId >= topMessage) unreadBefore else minOf(unreadBefore, countDiff))
            .coerceIn(0, (maxId - floor).coerceAtLeast(0))
        val hidden = (prev?.hidden ?: 0) + cleared
        UserConfig.getInstance(account).preferences.edit()
            .putString(localReadKey(dialogId, topicId), "$maxId,${prev?.serverMax?.takeIf { it > 0 } ?: serverReadMax},$hidden")
            .apply()
    }

    private fun localUnread(r: LocalRead, topMessage: Int, readMax: Int, unread: Int, isChannel: Boolean): Int {
        if (topMessage <= r.localMax) return 0
        var count = if (readMax == r.serverMax) unread - r.hidden else unread
        if (isChannel) count = minOf(count, topMessage - r.localMax)
        return count.coerceAtLeast(0)
    }

    @JvmStatic
    fun rememberLocalRead(account: Int, dialogId: Long, topicId: Long, maxId: Int, countDiff: Int) {
        if (maxId <= 0 || maxId == Int.MAX_VALUE || DialogObject.isEncryptedDialog(dialogId)) return
        if (!shouldSuppressRead(dialogId)) {
            clearLocalRead(account, dialogId, topicId, maxId)
            return
        }
        if (!XgConfig.GHOST_MARK_READ_LOCALLY.value) return
        val controller = MessagesController.getInstance(account)
        if (topicId == 0L) {
            val dialog = controller.dialogs_dict.get(dialogId) ?: return
            val knownMax = maxOf(controller.dialogs_read_inbox_max[dialogId] ?: 0, dialog.read_inbox_max_id)
            storeLocalRead(account, dialogId, 0L, maxId, dialog.top_message, knownMax, dialog.unread_count, countDiff)
            dialog.read_inbox_max_id = maxOf(dialog.read_inbox_max_id, maxId)
            return
        }
        if (topicId < 0 || !ChatObject.isForum(account, dialogId) || ChatObject.isMonoForum(account, dialogId)) return
        val topics = controller.topicsController
        val topic = topics.findTopic(-dialogId, topicId) ?: return
        storeLocalRead(account, dialogId, topicId, maxId, topic.top_message, topic.read_inbox_max_id, topic.unread_count, countDiff)
        MessagesStorage.getInstance(account).updateRepliesMaxReadId(-dialogId, topicId, maxId, -1, true)
        if (topic.top_message in 1..maxId) {
            topics.updateMaxReadId(-dialogId, topicId, maxId, 0, 0)
        } else {
            topic.read_inbox_max_id = maxOf(topic.read_inbox_max_id, maxId)
        }
    }

    @JvmStatic
    fun preserveDialogRead(account: Int, dialog: TLGen_Dialog?) {
        if (dialog == null || dialog.id == 0L || dialog is TLGen_Dialog_dialogFolder || DialogObject.isEncryptedDialog(dialog.id) ||
            !XgConfig.GHOST_MARK_READ_LOCALLY.value) return
        val r = loadLocalRead(account, dialog.id, 0L) ?: return
        if (dialog.read_inbox_max_id >= r.localMax) return
        dialog.unread_count = localUnread(r, dialog.top_message, dialog.read_inbox_max_id, dialog.unread_count, DialogObject.isChannel(dialog))
        dialog.read_inbox_max_id = r.localMax
        if (dialog.unread_count == 0) {
            dialog.unread_mentions_count = 0
            if (dialog.top_message <= r.localMax) dialog.unread_mark = false
        } else {
            dialog.unread_mentions_count = minOf(dialog.unread_mentions_count, dialog.unread_count)
        }
    }

    @JvmStatic
    fun preserveTopicRead(account: Int, dialogId: Long, topic: TLRPC.TL_forumTopic) {
        if (!XgConfig.GHOST_MARK_READ_LOCALLY.value) return
        val r = loadLocalRead(account, dialogId, topic.id.toLong()) ?: return
        if (topic.read_inbox_max_id >= r.localMax) return
        topic.unread_count = localUnread(r, topic.top_message, topic.read_inbox_max_id, topic.unread_count, true)
        topic.read_inbox_max_id = r.localMax
        topic.unread_mentions_count = minOf(topic.unread_mentions_count, topic.unread_count)
    }

    @JvmStatic
    fun shouldSuppressLocalRead(dialogId: Long): Boolean {
        return !XgConfig.GHOST_MARK_READ_LOCALLY.value && shouldSuppress(dialogId, SuppressKind.READ)
    }

    private fun applySilent(request: TLObject, dialogId: Long) {
        val mode = XgConfig.GHOST_SILENT_SEND.value
        if (mode == XgConfig.GhostSilentModeItem.OFF) return
        if (mode == XgConfig.GhostSilentModeItem.GHOST && !(if (dialogId != 0L) isGhostActiveForDialog(dialogId) else isGhostActive())) return
        when (request) {
            is TLRPC.TL_messages_sendMessage -> request.silent = true
            is TLRPC.TL_messages_sendMedia -> request.silent = true
            is TLMethod_messages_sendMultiMedia -> request.silent = true
            is TLMethod_messages_sendInlineBotResult -> request.silent = true
            is TLMethod_messages_forwardMessages -> request.silent = true
            else -> {}
        }
    }

    @JvmStatic
    fun processSendRequest(
        request: TLObject,
        account: Int,
        onComplete: RequestDelegate?,
        onCompleteTimestamp: RequestDelegateTimestamp?,
    ): Boolean {
        if (allowedRequests.remove(request)) return false
        val dialogId = extractDialogId(request)

        return when (request) {
            is TLMethod_messages_setTyping,
            is TLMethod_messages_setEncryptedTyping -> {
                if (shouldSuppress(dialogId, SuppressKind.TYPING)) {
                    if (onComplete != null) onComplete.run(null, null)
                    else onCompleteTimestamp?.run(null, null, 0L)
                    true
                } else {
                    false
                }
            }
            is TLMethod_channels_readHistory,
            is TLMethod_messages_readHistory,
            is TLMethod_messages_readEncryptedHistory,
            is TLMethod_messages_readDiscussion,
            is TLMethod_messages_readSavedHistory,
            is TLMethod_messages_readMentions,
            is TLMethod_messages_markDialogUnread -> {
                shouldSuppress(dialogId, SuppressKind.READ)
            }
            is TLMethod_messages_readMessageContents,
            is TLMethod_channels_readMessageContents -> {
                val ids = when (request) {
                    is TLMethod_messages_readMessageContents -> request.id
                    else -> (request as TLMethod_channels_readMessageContents).id
                }
                val now = android.os.SystemClock.elapsedRealtime()
                val mediaView = ids.isNotEmpty() && ids.all { id ->
                    val allowedAt = allowedReadContents.remove(id)
                    allowedAt != null && now - allowedAt < 60_000L
                }
                if (mediaView) {
                    false
                } else if (request is TLMethod_messages_readMessageContents && ids.isNotEmpty()) {
                    // xgram: the private variant has no peer, so extractDialogId returns 0L and the
                    // per-chat overrides were silently ignored. Resolve each mid's dialog from the
                    // markMessageContentAsRead registry: any known dialog that suppresses takes the
                    // whole request down, when none of the known ones does the receipt passes, and
                    // with nothing resolved the old 0L behaviour stays
                    val known = ids.mapNotNull { readContentsDialogFor(it, now) }.distinct()
                    if (known.isEmpty()) {
                        shouldSuppress(dialogId, SuppressKind.VOICE_READ)
                    } else {
                        known.any { shouldSuppress(it, SuppressKind.VOICE_READ) }
                    }
                } else {
                    shouldSuppress(dialogId, SuppressKind.VOICE_READ)
                }
            }
            is TLMethod_stories_readStories,
            is TLMethod_stories_incrementStoryViews -> {
                shouldSuppress(dialogId, SuppressKind.STORY_READ)
            }
            is TLMethod_messages_getMessagesViews -> {
                if (shouldSuppress(dialogId, SuppressKind.POST_VIEW)) request.increment = false
                false
            }
            is TLMethod_account_updateStatus -> {
                if (shouldSuppress(0L, SuppressKind.ONLINE)) {
                    request.offline = true
                }
                false
            }
            is TLRPC.TL_messages_sendMessage,
            is TLRPC.TL_messages_sendMedia,
            is TLMethod_messages_sendMultiMedia,
            is TLMethod_messages_sendInlineBotResult,
            is TLMethod_messages_sendReaction,
            is TLMethod_messages_forwardMessages,
            is TLMethod_messages_sendVote,
            is TLMethod_messages_sendQuickReplyMessages -> {
                applySilent(request, dialogId)
                if (dialogId != 0L && XgConfig.GHOST_READ_ON_SEND.value && shouldSuppress(dialogId, SuppressKind.READ)) {
                    AndroidUtilities.runOnUIThread {
                        markDialogAsRead(account, dialogId)
                    }
                }
                false
            }
            else -> false
        }
    }

    // xgram: server flips the account online after these; offline goes out once the server has confirmed them
    @JvmStatic
    fun onResponse(request: TLObject, account: Int, error: TLRPC.TL_error?) {
        if (error != null || !XgConfig.GHOST_MODE_ENABLED.value) return
        val mode = presenceMode()
        if (mode == XgConfig.GhostPresenceModeItem.NORMAL) return
        if (request is TLMethod_account_updateStatus) {
            if (!request.offline && mode == XgConfig.GhostPresenceModeItem.DELAYED) scheduleOffline(account)
            return
        }
        if (!isActivityRequest(request)) return
        val dialogId = extractDialogId(request)
        if (dialogId != 0L && getChatOverride(dialogId).typing == OVERRIDE_NEVER) return
        scheduleOffline(account)
    }

    private fun isActivityRequest(request: TLObject): Boolean = when (request) {
        is TLRPC.TL_messages_sendMessage,
        is TLRPC.TL_messages_sendMedia,
        is TLMethod_messages_sendMultiMedia,
        is TLMethod_messages_sendInlineBotResult,
        is TLMethod_messages_sendReaction,
        is TLMethod_messages_sendPaidReaction,
        is TLMethod_messages_forwardMessages,
        is TLMethod_messages_sendVote,
        is TLMethod_messages_sendQuickReplyMessages,
        is TLMethod_messages_sendScreenshotNotification,
        is TLMethod_messages_sendEncrypted,
        is TLMethod_messages_sendEncryptedFile,
        is TLMethod_messages_sendEncryptedService,
        is TLMethod_messages_readHistory,
        is TLMethod_channels_readHistory,
        is TLMethod_messages_readDiscussion,
        is TLMethod_messages_readEncryptedHistory,
        is TLMethod_messages_updatePinnedMessage,
        is TLMethod_messages_createChat,
        is TLMethod_channels_createChannel,
        is TLMethod_phone_requestCall,
        is TLMethod_phone_acceptCall,
        is TLMethod_stories_sendStory,
        is TLMethod_stories_sendReaction,
        is TLMethod_stories_readStories -> true
        else -> false
    }

    private fun extractDialogId(request: TLObject): Long {
        return when (request) {
            is TLMethod_messages_setTyping -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_setEncryptedTyping -> request.peer?.chat_id?.toLong() ?: 0L
            is TLMethod_messages_readHistory -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_readDiscussion -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_readMentions -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_getMessagesViews -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_channels_readHistory -> {
                val channelId = request.channel?.channel_id ?: 0L
                if (channelId != 0L) -channelId else 0L
            }
            is TLMethod_channels_readMessageContents -> {
                val channelId = request.channel?.channel_id ?: 0L
                if (channelId != 0L) -channelId else 0L
            }
            is TLRPC.TL_messages_sendMessage -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLRPC.TL_messages_sendMedia -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_sendMultiMedia -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_sendInlineBotResult -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_sendReaction -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_sendPaidReaction -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_sendScreenshotNotification -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_updatePinnedMessage -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_forwardMessages -> request.to_peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_sendVote -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_messages_sendQuickReplyMessages -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_stories_readStories -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            is TLMethod_stories_incrementStoryViews -> request.peer?.let { DialogObject.getPeerDialogId(it) } ?: 0L
            else -> 0L
        }
    }

    @JvmStatic
    fun effectiveMentions(unread: Int, mentions: Int): Int {
        if (mentions <= 0 || !XgConfig.GHOST_HIDE_SEEN_MENTIONS.value || !XgConfig.GHOST_MODE_ENABLED.value) return mentions
        return if (unread <= 0) 0 else minOf(mentions, unread)
    }

    @JvmStatic
    fun effectiveMentions(dialog: TLGen_Dialog?): Int =
        if (dialog == null) 0 else effectiveMentions(dialog.unread_count, dialog.unread_mentions_count)

    @JvmStatic
    fun effectiveMentions(topic: TLRPC.TL_forumTopic?): Int =
        if (topic == null) 0 else effectiveMentions(topic.unread_count, topic.unread_mentions_count)

    @JvmStatic
    fun onLocalRead(account: Int, dialog: TLGen_Dialog) {
        if (dialog.unread_mentions_count > 0 && effectiveMentions(dialog) == 0) {
            if (shouldSuppressRead(dialog.id)) dialog.unread_mentions_count = 0
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateMentionsCount, dialog.id, 0L, 0)
        }
    }

    @JvmStatic
    fun areMentionsSeen(account: Int, dialogId: Long, topicId: Long): Boolean {
        if (!XgConfig.GHOST_HIDE_SEEN_MENTIONS.value || !XgConfig.GHOST_MODE_ENABLED.value) return false
        val controller = MessagesController.getInstance(account)
        val unread = if (topicId != 0L) {
            controller.topicsController.findTopic(-dialogId, topicId)?.unread_count
        } else {
            controller.dialogs_dict.get(dialogId)?.unread_count
        } ?: return false
        return unread <= 0
    }

    @JvmStatic
    fun markDialogAsRead(account: Int, dialogId: Long, maxId: Int = 0) {
        val controller = MessagesController.getInstance(account) ?: return
        val effectiveMaxId = if (maxId > 0) maxId else {
            // xgram: right after a send the top message is our own local one (negative id); 0 makes the server read everything
            (controller.dialogs_dict.get(dialogId)?.top_message ?: 0).coerceAtLeast(0)
        }

        val chat = if (DialogObject.isChatDialog(dialogId)) controller.getChat(-dialogId) else null
        val req: TLMethod<*> = if (chat != null && ChatObject.isChannel(chat)) {
            val inputChannel = controller.getInputChannel(-dialogId) ?: return
            TLMethod_channels_readHistory().apply {
                channel = inputChannel
                max_id = effectiveMaxId
            }
        } else {
            val inputPeer = controller.getInputPeer(dialogId) ?: return
            TLMethod_messages_readHistory().apply {
                peer = inputPeer
                max_id = effectiveMaxId
            }
        }

        allowedRequests.add(req)
        try {
            ConnectionsManager.getInstance(account).sendRequest(req) { _, error ->
                if (error == null) {
                    AndroidUtilities.runOnUIThread {
                        temporarilyAllowedDialogs.add(dialogId)
                        try {
                            controller.markDialogAsRead(dialogId, effectiveMaxId, 0, 0, false, 0, 0, true, 0)
                        } finally {
                            temporarilyAllowedDialogs.remove(dialogId)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            allowedRequests.remove(req)
        }
    }

    // xgram: do not touch MessagesController.ignoreSetOnline because ChatActivity uses it to gate local read marking
    @JvmStatic
    fun syncPresence(account: Int) {
        if (!XgConfig.GHOST_MODE_ENABLED.value || presenceMode() == XgConfig.GhostPresenceModeItem.NORMAL) return
        sendStatus(account, offline = true)
    }

    @JvmStatic
    fun sendStatus(account: Int, offline: Boolean) {
        val req = TLMethod_account_updateStatus()
        req.offline = offline
        try {
            ConnectionsManager.getInstance(account).sendRequest(req) { _, _ -> }
        } catch (_: Exception) {
        }
    }

    private fun presenceMode(): Int {
        return XgConfig.GHOST_PRESENCE_MODE.value
    }

    // xgram: an already pending offline is never pushed back, so a burst of actions cannot keep the account online
    private fun scheduleOffline(account: Int) {
        if (!pendingOffline.add(account)) return
        Utilities.stageQueue.postRunnable({
            pendingOffline.remove(account)
            if (XgConfig.GHOST_MODE_ENABLED.value && presenceMode() != XgConfig.GhostPresenceModeItem.NORMAL) {
                sendStatus(account, offline = true)
            }
        }, OFFLINE_REASSERT_DELAY_MS)
    }

    private const val OFFLINE_REASSERT_DELAY_MS = 2500L
}
