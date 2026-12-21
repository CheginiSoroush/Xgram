package com.xgram.helpers.plugins.telegram

import java.io.File
import org.telegram.messenger.FileLoader
import org.telegram.messenger.MessageObject
import org.telegram.messenger.NotificationCenter
import org.telegram.tgnet.TLRPC

/**
 * Stock moves a sent photo, video or document out of its media cache but leaves a gif where it was sent
 * from, so the bubble and viewer would download it again. Gifs are moved like the rest.
 * A failed send keeps its file and entry: stock retries from it, and a failed send the user deletes
 * releases both, since there is nothing left to retry from. Not per plugin, since a send outlives
 * its plugin. ui thread only.
 */
internal object PluginSentFiles {
    private val tracked = HashMap<Long, File>()
    private val observers = HashMap<Int, NotificationCenter.NotificationCenterDelegate>()

    fun track(accountId: Int, localId: Int, file: File) {
        tracked[packFileKey(accountId, localId)] = file
        if (observers.containsKey(accountId)) return
        val observer = NotificationCenter.NotificationCenterDelegate { id, _, args ->
            if (id == NotificationCenter.messagesDeleted) onDeleted(accountId, args) else onSent(accountId, args)
        }
        observers[accountId] = observer
        val center = NotificationCenter.getInstance(accountId)
        center.addObserver(observer, NotificationCenter.messageReceivedByServer)
        center.addObserver(observer, NotificationCenter.messagesDeleted)
    }

    private fun onSent(accountId: Int, args: Array<Any?>) {
        val localId = args.getOrNull(0) as? Int ?: return
        val message = args.getOrNull(2) as? TLRPC.Message ?: return
        val file = tracked.remove(packFileKey(accountId, localId)) ?: return
        relocate(accountId, file, message)
        release(accountId)
    }

    /** args[0] is the deleted messages' ids; a failed send never reaches the server, so it keeps its local id */
    private fun onDeleted(accountId: Int, args: Array<Any?>) {
        @Suppress("UNCHECKED_CAST")
        val ids = args.getOrNull(0) as? ArrayList<Int> ?: return
        for (id in ids) {
            tracked.remove(packFileKey(accountId, id)) ?: continue
        }
        release(accountId)
    }

    /** the observer watches both ends of a send's life, and lives only while its account still tracks a file */
    private fun release(accountId: Int) {
        if (tracked.keys.any { unpackAccountId(it) == accountId }) return
        observers.remove(accountId)?.let {
            val center = NotificationCenter.getInstance(accountId)
            center.removeObserver(it, NotificationCenter.messageReceivedByServer)
            center.removeObserver(it, NotificationCenter.messagesDeleted)
        }
    }

    private fun relocate(accountId: Int, file: File, message: TLRPC.Message) {
        val document = message.media?.document ?: return
        if (!MessageObject.isGifDocument(document) || !file.exists()) return
        val target = FileLoader.getInstance(accountId).getPathToAttach(document, false) ?: return
        if (target.exists()) file.delete() else file.renameTo(target)
    }

    private fun packFileKey(accountId: Int, localId: Int): Long = (accountId.toLong() shl 32) or (localId.toLong() and 0xffffffffL)

    private fun unpackAccountId(key: Long): Int = (key ushr 32).toInt()
}
