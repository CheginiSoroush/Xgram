package com.xgram.helpers.security

import android.util.SparseArray
import android.widget.Toast
import com.xgram.XgConfig
import com.xgram.helpers.XgDatabaseHelper
import com.xgram.helpers.XgStorageTask
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun newTimeFormat() = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

object PresenceHelper {
    private const val POLL_MS = 45_000L

    private val watched = SparseArray<MutableSet<Long>>()
    private val lastType = HashMap<Pair<Int, Long>, String>()
    private val polling = HashSet<Int>()

    @JvmStatic
    fun load(account: Int) {
        val storage = MessagesStorage.getInstance(account) ?: return
        // xgram: startup loader on the storage queue — degrade to empty watchlist instead of boot FATAL
        XgStorageTask.post(storage, "load presence watchlist") { db ->
            val loaded = XgDatabaseHelper.loadWatchedUsers(db)
            synchronized(watched) {
                watched.put(account, HashSet(loaded))
            }
            startPolling(account)
        }
    }

    // xgram: the server only pushes status updates for contacts and open chats, so everyone else has to be asked
    private fun startPolling(account: Int) {
        synchronized(polling) { if (!polling.add(account)) return }
        AndroidUtilities.runOnUIThread({ poll(account) }, POLL_MS)
    }

    private fun poll(account: Int) {
        // xgram: a logged-out account must not keep its timer, watchers or cached statuses alive
        if (!UserConfig.getInstance(account).isClientActivated) {
            purgeAccount(account)
            return
        }
        val users = getWatchedUsers(account)
        if (users.isEmpty()) {
            synchronized(polling) { polling.remove(account) }
            return
        }
        if (!ApplicationLoader.mainInterfacePaused) {
            val controller = MessagesController.getInstance(account)
            for (id in users) {
                val user = controller.getUser(id) ?: continue
                controller.loadFullUser(user, 0, true) { _ -> noteStatus(account, id) }
            }
        }
        AndroidUtilities.runOnUIThread({ poll(account) }, POLL_MS)
    }

    // xgram: drop every trace of a logged-out account so re-login (onAuthSuccess -> load) starts clean;
    // returning without reschedule lets the self-rescheduling timer die
    private fun purgeAccount(account: Int) {
        synchronized(watched) { watched.remove(account) }
        synchronized(lastType) { lastType.keys.removeAll { it.first == account } }
        synchronized(polling) { polling.remove(account) }
    }

    private fun noteStatus(account: Int, userId: Long) {
        if (!UserConfig.getInstance(account).isClientActivated) return
        val type = statusTypeOf(MessagesController.getInstance(account).getUser(userId)?.status)
        val previous = synchronized(lastType) { lastType.put(account to userId, type) }
        if (previous != null && previous != type) record(account, userId, type)
    }

    @JvmStatic
    fun isWatched(account: Int, userId: Long): Boolean {
        synchronized(watched) {
            return watched.get(account)?.contains(userId) == true
        }
    }

    @JvmStatic
    fun getWatchedUsers(account: Int): List<Long> {
        synchronized(watched) {
            return watched.get(account)?.toList().orEmpty()
        }
    }

    @JvmStatic
    fun toggleWatch(account: Int, userId: Long): Boolean {
        val storage = MessagesStorage.getInstance(account) ?: return false
        val nowWatched: Boolean
        synchronized(watched) {
            val set = watched.get(account) ?: HashSet<Long>().also { watched.put(account, it) }
            nowWatched = if (set.remove(userId)) false else { set.add(userId); true }
        }
        if (!nowWatched) synchronized(lastType) { lastType.remove(account to userId) }
        XgStorageTask.post(storage, "write presence watch") {
            if (nowWatched) XgDatabaseHelper.saveWatch(it, userId) else XgDatabaseHelper.removeWatch(it, userId)
        }
        if (nowWatched) startPolling(account)
        return nowWatched
    }

    @JvmStatic
    fun onStatusUpdate(update: TLGen_Update_updateUserStatus, account: Int) {
        if (!UserConfig.getInstance(account).isClientActivated) return
        if (!isWatched(account, update.user_id)) return
        val statusType = statusTypeOf(update.status)
        synchronized(lastType) { lastType[account to update.user_id] = statusType }
        record(account, update.user_id, statusType)
    }

    private fun record(account: Int, userId: Long, statusType: String) {
        if (!UserConfig.getInstance(account).isClientActivated) return
        val nowSeconds = (System.currentTimeMillis() / 1000L).toInt()
        val storage = MessagesStorage.getInstance(account) ?: return
        XgStorageTask.post(storage, "append presence log") {
            XgDatabaseHelper.appendPresenceLog(it, userId, statusType, nowSeconds)
        }
        if (!XgConfig.PRESENCE_LOGGER_NOTIFY.value) return
        val user = MessagesController.getInstance(account).getUser(userId) ?: return
        val name = UserObject.getFirstName(user)
        AndroidUtilities.runOnUIThread {
            val time = newTimeFormat().format(Date(nowSeconds * 1000L))
            val text = if (statusType == "online") "$name online [$time]" else "$name offline [$time]"
            Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_SHORT).show()
        }
    }

    @JvmStatic
    fun clearLog(account: Int, userId: Long, onDone: Runnable? = null) = clearLogs(account, listOf(userId), onDone)

    @JvmStatic
    fun clearLogs(account: Int, userIds: Collection<Long>? = null, onDone: Runnable? = null) {
        val storage = MessagesStorage.getInstance(account) ?: return
        XgStorageTask.post(storage, "clear presence logs") {
            XgDatabaseHelper.clearPresenceLogs(it, userIds)
            onDone?.let { AndroidUtilities.runOnUIThread(it) }
        }
    }

    @JvmStatic
    fun pruneIfNeeded(account: Int) {
        val ttlDays = XgConfig.PRESENCE_LOGS_TTL.value
        if (ttlDays == 0) return
        val cutoff = System.currentTimeMillis() / 1000L - ttlDays * 86400L
        val storage = MessagesStorage.getInstance(account) ?: return
        // xgram: scheduled on the startup path — a failed prune must not kill the queue
        XgStorageTask.post(storage, "prune presence logs") {
            XgDatabaseHelper.prunePresenceLogs(it, cutoff)
        }
    }

    @JvmStatic
    fun getLogsStatsByUser(account: Int, callback: (List<XgDatabaseHelper.DialogCacheStat>) -> Unit) {
        val storage = MessagesStorage.getInstance(account) ?: return
        XgStorageTask.post(storage, "presence log stats") {
            val stats = XgDatabaseHelper.getPresenceLogsStatsByUser(it)
            AndroidUtilities.runOnUIThread { callback(stats) }
        }
    }

    private fun statusTypeOf(status: TLGen_UserStatus?): String = when (status) {
        is TLGen_UserStatus_userStatusOnline -> "online"
        is TLGen_UserStatus_userStatusOffline -> "offline"
        is TLGen_UserStatus_userStatusRecently -> "recently"
        is TLGen_UserStatus_userStatusLastWeek -> "last_week"
        is TLGen_UserStatus_userStatusLastMonth -> "last_month"
        else -> "unknown"
    }
}
