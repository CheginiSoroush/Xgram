package com.xgram.helpers.security

import android.os.SystemClock
import org.telegram.messenger.DialogObject
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import java.util.concurrent.ConcurrentHashMap

object TimedProfileMedia {
    private const val COUNTS_TTL_MS = 30_000L

    // xgram: counts() is a full messages_v2 scan per dialog, but stock re-queries it for every
    // media-counts load; a short-lived cache keeps repeated calls off the storage queue
    private val countCache = ConcurrentHashMap<String, Pair<IntArray, Long>>()

    @JvmStatic
    fun enabled(dialogId: Long, topicId: Long) =
        topicId == 0L && DialogObject.isUserDialog(dialogId) && SelfDestructHelper.shouldPreserveMedia(dialogId)

    private fun read(account: Int, dialogId: Long, low: Int, high: Int): List<TLRPC.Message> {
        val result = ArrayList<TLRPC.Message>()
        try {
            val db = MessagesStorage.getInstance(account).database ?: return result
            val loader = FileLoader.getInstance(account)
            val self = UserConfig.getInstance(account).clientUserId
            val cursor = db.queryFinalized(
                "SELECT data, mid FROM messages_v2 WHERE uid = ? AND out = 0 AND media = 1 AND mid BETWEEN ? AND ?",
                dialogId, low, high,
            )
            try {
                while (cursor.next()) {
                    val data = cursor.byteBufferValue(0) ?: continue
                    val message = try {
                        TLRPC.Message.TLdeserialize(data, data.readInt32(false), false)?.also { it.readAttachPath(data, self) }
                    } finally {
                        data.reuse()
                    } ?: continue
                    if ((MessageObject.getMedia(message)?.ttl_seconds ?: 0) == 0 ||
                        MediaDataController.getMediaType(message) != MediaDataController.MEDIA_PHOTOVIDEO) continue
                    message.id = cursor.intValue(1)
                    message.dialog_id = dialogId
                    if (loader.getPathToMessage(message).isFile || loader.getPathToMessage(message, true, true).isFile) result.add(message)
                }
            } finally {
                cursor.dispose()
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
        return result
    }

    @JvmStatic
    fun counts(account: Int, dialogId: Long, topicId: Long): IntArray? {
        if (!enabled(dialogId, topicId)) return null
        val key = "$account:$dialogId"
        val cached = countCache[key]
        val now = SystemClock.elapsedRealtime()
        if (cached != null && now - cached.second < COUNTS_TTL_MS) return cached.first.copyOf()
        val messages = read(account, dialogId, 1, Int.MAX_VALUE)
        val videos = messages.count { MessageObject.isVideoMessage(it) }
        val result = IntArray(MediaDataController.MEDIA_TYPES_COUNT).apply {
            this[MediaDataController.MEDIA_PHOTOVIDEO] = messages.size
            this[MediaDataController.MEDIA_PHOTOS_ONLY] = messages.size - videos
            this[MediaDataController.MEDIA_VIDEOS_ONLY] = videos
        }
        // store a defensive copy so a mutated return value can never poison the cache
        countCache[key] = result.copyOf() to now
        return result
    }

    // xgram: call when the underlying messages change (e.g. after delete) to drop the 30s cache early
    @JvmStatic
    fun invalidate(account: Int, dialogId: Long) {
        countCache.remove("$account:$dialogId")
    }

    // xgram: receive hook — an incoming timed media row changes the preserved set once it lands, so the
    // 30s cache must not outlive it. Cheap scan over the batch; only incoming timed media shift the count
    @JvmStatic
    fun maybeInvalidate(account: Int, messages: List<TLRPC.Message>?) {
        if (messages.isNullOrEmpty()) return
        for (message in messages) {
            if (message.out || (MessageObject.getMedia(message)?.ttl_seconds ?: 0) == 0) continue
            val dialogId = MessageObject.getDialogId(message)
            if (dialogId != 0L && enabled(dialogId, 0L)) {
                invalidate(account, dialogId)
                break
            }
        }
    }

    @JvmStatic
    fun addCounts(counts: IntArray, local: IntArray?): IntArray = if (local == null) counts else counts.copyOf().apply {
        for (i in indices) if (local[i] > 0) this[i] = this[i].coerceAtLeast(0) + local[i]
    }

    @JvmStatic
    fun merge(account: Int, dialogId: Long, type: Int, maxId: Int, minId: Int, endReached: Boolean, page: ArrayList<TLRPC.Message>) {
        if (type != MediaDataController.MEDIA_PHOTOVIDEO && type != MediaDataController.MEDIA_PHOTOS_ONLY && type != MediaDataController.MEDIA_VIDEOS_ONLY) return
        val newest = page.maxOfOrNull { it.id }
        val oldest = page.minOfOrNull { it.id }
        val low = if (minId > 0) minId + 1 else if (endReached) 1 else oldest ?: return
        val high = if (minId > 0 && !endReached) newest ?: return else if (maxId > 0) maxId - 1 else Int.MAX_VALUE
        val ids = page.mapTo(HashSet()) { it.id }
        val added = read(account, dialogId, low, high).filter {
            it.id !in ids && when (type) {
                MediaDataController.MEDIA_PHOTOS_ONLY -> !MessageObject.isVideoMessage(it)
                MediaDataController.MEDIA_VIDEOS_ONLY -> MessageObject.isVideoMessage(it)
                else -> true
            }
        }
        if (added.isNotEmpty()) {
            page.addAll(added)
            page.sortByDescending { it.id }
        }
    }
}
