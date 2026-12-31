package com.xgram.helpers.chat

import android.util.SparseArray
import com.xgram.XgConfig
import com.xgram.helpers.XgDatabaseHelper
import com.xgram.helpers.XgStorageTask
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC

object AutoForwardHelper {
    private const val RATE_WINDOW_MS = 60_000L
    private const val RATE_MAX_PER_WINDOW = 20

    private val rulesCache = SparseArray<List<XgDatabaseHelper.AutoForwardRule>>()
    private val recentSends = ArrayDeque<Long>()

    @JvmStatic
    fun load(account: Int) {
        val storage = MessagesStorage.getInstance(account) ?: return
        // xgram: startup loader on the storage queue — degrade to empty rules instead of boot FATAL
        XgStorageTask.postRunnable(storage, "load auto-forward rules") {
            reloadInternal(storage, account)
        }
    }

    @JvmStatic
    fun getRules(account: Int): List<XgDatabaseHelper.AutoForwardRule> =
        synchronized(rulesCache) { rulesCache.get(account) ?: emptyList() }

    @JvmStatic
    fun onNewMessage(account: Int, message: MessageObject) {
        if (!XgConfig.AUTO_FORWARD.value) return
        val owner = message.messageOwner ?: return
        if (owner.out) return
        if (DialogObject.isEncryptedDialog(owner.dialog_id)) return

        val dialogId = owner.dialog_id
        val sender = MessageObject.getFromChatId(owner)
        if (sender > 0 && sender in ownAccountUserIds()) return

        val rules = synchronized(rulesCache) { rulesCache.get(account) } ?: return
        val now = System.currentTimeMillis()
        val targets = ArrayList<XgDatabaseHelper.AutoForwardRule>()
        for (rule in rules) {
            if (!rule.enabled || rule.sourceDialog != dialogId || rule.targetDialog == dialogId) continue
            if (rule.mediaOnly && !message.mediaExists) continue
            targets.add(rule)
        }
        if (targets.isEmpty()) return

        synchronized(recentSends) {
            while (recentSends.isNotEmpty() && now - recentSends.first() > RATE_WINDOW_MS) recentSends.removeFirst()
            if (recentSends.size + targets.size > RATE_MAX_PER_WINDOW) return
            repeat(targets.size) { recentSends.addLast(now) }
        }

        val controller = MessagesController.getInstance(account)
        val peer = controller.getInputPeer(dialogId)
        for (rule in targets) {
            val req = TLMethod_messages_forwardMessages()
            req.from_peer = peer
            req.to_peer = controller.getInputPeer(rule.targetDialog)
            req.id.add(owner.id)
            req.random_id.add(Utilities.random.nextLong())
            ConnectionsManager.getInstance(account).sendRequest(req) { res, _ ->
                if (res is TLGen_Updates) controller.processUpdates(res, false)
            }
        }
    }

    private fun ownAccountUserIds(): Set<Long> {
        val ids = HashSet<Long>()
        for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            val user = UserConfig.getInstance(a).getCurrentUser()
            if (user != null) ids.add(user.id)
        }
        return ids
    }

    fun addRule(account: Int, source: Long, target: Long, done: (Boolean) -> Unit) {
        runOnStorage(account, done) { db ->
            XgDatabaseHelper.addAutoForwardRule(db, source, target)
        }
    }

    fun updateRule(account: Int, id: Long, mediaOnly: Boolean, enabled: Boolean, done: (Boolean) -> Unit) {
        runOnStorage(account, done) { db ->
            XgDatabaseHelper.updateAutoForwardRule(db, id, mediaOnly, enabled)
        }
    }

    fun removeRule(account: Int, id: Long, done: (Boolean) -> Unit) {
        runOnStorage(account, done) { db ->
            XgDatabaseHelper.removeAutoForwardRule(db, id)
        }
    }

    private fun runOnStorage(account: Int, done: (Boolean) -> Unit, write: (org.telegram.SQLite.SQLiteDatabase) -> Unit) {
        val storage = MessagesStorage.getInstance(account)
        if (storage == null) {
            done(false)
            return
        }
        // xgram: settings write path on the storage queue — a failed write must not kill the
        // queue; surface the failure through the callback instead
        val run = Runnable {
            val db = storage.database
            if (db == null) {
                AndroidUtilities.runOnUIThread { done(false) }
                return@Runnable
            }
            try {
                write(db)
                reloadInternal(storage, account)
                AndroidUtilities.runOnUIThread { done(true) }
            } catch (t: Throwable) {
                org.telegram.messenger.FileLog.e("xg storage: auto-forward rule write failed", t)
                AndroidUtilities.runOnUIThread { done(false) }
            }
        }
        if (Thread.currentThread() === storage.storageQueue) run.run() else storage.storageQueue.postRunnable(run)
    }

    private fun reloadInternal(storage: MessagesStorage, account: Int) {
        val db = storage.database ?: return
        val loaded = XgDatabaseHelper.loadAutoForwardRules(db)
        synchronized(rulesCache) { rulesCache.put(account, loaded) }
    }
}
