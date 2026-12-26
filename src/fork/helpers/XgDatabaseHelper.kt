package com.xgram.helpers

import org.telegram.SQLite.SQLiteDatabase
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesStorage

object XgDatabaseHelper {
    @JvmStatic
    fun migrate(messagesStorage: MessagesStorage) {
        // xgram: this hook runs inside MessagesStorage.openDatabase right before
        // `databaseCreated = true`. Any throw here aborts the stock open path — the flag never
        // gets set and every launch becomes a crash loop (rel.33-36 regression: a db without the
        // xg_kv marker made needsMigration throw "no such table: xg_kv" before sync could run,
        // and the first fork loader then died on "no such table: xg_local_pins"). A fork
        // migration failure must degrade to the stock schema — fork features self-heal on the
        // next sync — never kill openDatabase.
        try {
            // xgram: patch misc/database restores the stock end-of-migration signal in updateDb and adds
            // xg_start/finishDatabaseMigration — bracket our own schema sync with them (only when real
            // work is due) so the stock "updating database" overlay covers the fork phase too, and a
            // throw mid-sync can never leave the overlay stuck
            val needs = try {
                XgramDatabase.needsMigration(messagesStorage)
            } catch (e: Exception) {
                FileLog.e("xg db: needsMigration failed, assuming migration is due", e)
                true
            }
            if (needs) messagesStorage.xg_startDatabaseMigration()
            try {
                XgramDatabase.sync(messagesStorage)
            } finally {
                if (needs) messagesStorage.xg_finishDatabaseMigration()
            }
        } catch (t: Throwable) {
            FileLog.e("xg db: fork migration failed, continuing on the stock schema", t)
        }
    }

    fun loadBookmarks(db: SQLiteDatabase): List<Pair<Long, Int>> {
        val list = ArrayList<Pair<Long, Int>>()
        val cursor = db.queryFinalized("SELECT dialog_id, msg_id FROM xg_bookmarks ORDER BY added_at, msg_id")
        try {
            while (cursor.next()) list.add(cursor.longValue(0) to cursor.intValue(1))
        } finally {
            cursor.dispose()
        }
        return list
    }

    fun addBookmarks(db: SQLiteDatabase, dialogId: Long, msgIds: List<Int>) {
        val now = (System.currentTimeMillis() / 1000).toInt()
        for (id in msgIds) db.exec("INSERT OR IGNORE INTO xg_bookmarks(dialog_id, msg_id, added_at) VALUES(?, ?, ?)", dialogId, id, now)
    }

    fun removeBookmarks(db: SQLiteDatabase, dialogId: Long, msgIds: List<Int>) {
        db.exec("DELETE FROM xg_bookmarks WHERE dialog_id = $dialogId AND msg_id IN (${msgIds.joinToString(",")})")
    }

    fun clearBookmarks(db: SQLiteDatabase) {
        db.exec("DELETE FROM xg_bookmarks")
    }

    fun saveReadTime(db: SQLiteDatabase, dialogId: Long, maxId: Int, readAt: Int) {
        db.exec("INSERT OR REPLACE INTO xg_read_times(dialog_id, max_id, read_at) VALUES(?, ?, ?)", dialogId, maxId, readAt)
    }

    fun deleteReadTime(db: SQLiteDatabase, dialogId: Long, maxId: Int) {
        db.exec("DELETE FROM xg_read_times WHERE dialog_id = ? AND max_id = ?", dialogId, maxId)
    }

    fun loadReadTimesForDialog(db: SQLiteDatabase, dialogId: Long): List<Pair<Int, Int>> {
        val list = ArrayList<Pair<Int, Int>>()
        val cursor = db.queryFinalized("SELECT max_id, read_at FROM xg_read_times WHERE dialog_id = ? ORDER BY max_id", dialogId)
        try {
            while (cursor.next()) list.add(cursor.intValue(0) to cursor.intValue(1))
        } finally {
            cursor.dispose()
        }
        return list
    }

    fun saveContactChange(db: SQLiteDatabase, userId: Long, field: String, oldValue: String?, newValue: String?, date: Int) {
        db.exec("INSERT INTO xg_contact_changes(user_id, field, old_value, new_value, date) VALUES(?, ?, ?, ?, ?)", userId, field, oldValue, newValue, date)
    }

    fun loadContactChanges(db: SQLiteDatabase, userId: Long, limit: Int = 200): List<ContactChangeRow> {
        val list = ArrayList<ContactChangeRow>()
        val cursor = db.queryFinalized(
            "SELECT field, old_value, new_value, date FROM xg_contact_changes WHERE user_id = ? ORDER BY date DESC LIMIT ?",
            userId, limit,
        )
        try {
            while (cursor.next()) {
                list.add(ContactChangeRow(cursor.stringValue(0), cursor.stringValue(1), cursor.stringValue(2), cursor.intValue(3)))
            }
        } finally {
            cursor.dispose()
        }
        return list
    }

    data class ContactChangeRow(val field: String, val oldValue: String?, val newValue: String?, val date: Int)

    fun saveLocalFolderChat(db: SQLiteDatabase, filterId: Int, dialogId: Long) {
        db.exec("INSERT OR IGNORE INTO xg_local_folder_chats(filter_id, dialog_id) VALUES(?, ?)", filterId, dialogId)
    }

    fun removeLocalFolderChat(db: SQLiteDatabase, filterId: Int, dialogId: Long) {
        db.exec("DELETE FROM xg_local_folder_chats WHERE filter_id = ? AND dialog_id = ?", filterId, dialogId)
    }

    fun loadLocalFolderChats(db: SQLiteDatabase): Map<Int, Set<Long>> {
        val map = HashMap<Int, HashSet<Long>>()
        val cursor = db.queryFinalized("SELECT filter_id, dialog_id FROM xg_local_folder_chats")
        try {
            while (cursor.next()) {
                map.getOrPut(cursor.intValue(0)) { HashSet() }.add(cursor.longValue(1))
            }
        } finally {
            cursor.dispose()
        }
        return map
    }

    fun saveWatch(db: SQLiteDatabase, userId: Long) {
        db.exec("INSERT OR IGNORE INTO xg_presence_watch(user_id) VALUES(?)", userId)
    }

    fun removeWatch(db: SQLiteDatabase, userId: Long) {
        db.exec("DELETE FROM xg_presence_watch WHERE user_id = ?", userId)
    }

    fun loadWatchedUsers(db: SQLiteDatabase): Set<Long> {
        val set = HashSet<Long>()
        val cursor = db.queryFinalized("SELECT user_id FROM xg_presence_watch")
        try {
            while (cursor.next()) set.add(cursor.longValue(0))
        } finally {
            cursor.dispose()
        }
        return set
    }

    fun appendPresenceLog(db: SQLiteDatabase, userId: Long, statusType: String, timestamp: Int) {
        db.exec("INSERT INTO xg_presence_logs(user_id, status_type, timestamp) VALUES(?, ?, ?)", userId, statusType, timestamp)
    }

    fun loadPresenceLogs(db: SQLiteDatabase, userId: Long, limit: Int = 200): List<Triple<Long, String, Int>> {
        val list = ArrayList<Triple<Long, String, Int>>()
        val cursor = db.queryFinalized("SELECT user_id, status_type, timestamp FROM xg_presence_logs WHERE user_id = ? ORDER BY timestamp DESC LIMIT ?", userId, limit)
        try {
            while (cursor.next()) {
                list.add(Triple(cursor.longValue(0), cursor.stringValue(1), cursor.intValue(2)))
            }
        } finally {
            cursor.dispose()
        }
        return list
    }

    fun getPresenceLogsStatsByUser(db: SQLiteDatabase): List<DialogCacheStat> {
        val list = ArrayList<DialogCacheStat>()
        val cursor = db.queryFinalized("SELECT user_id, COUNT(*), SUM(LENGTH(status_type)) FROM xg_presence_logs GROUP BY user_id")
        try {
            while (cursor.next()) {
                val userId = cursor.longValue(0)
                val count = cursor.intValue(1)
                val textLen = cursor.longValue(2)
                list.add(DialogCacheStat(userId, count, count * 24L + textLen))
            }
        } finally {
            cursor.dispose()
        }
        return list.sortedByDescending { it.estimatedSize }
    }

    fun clearPresenceLogs(db: SQLiteDatabase, userIds: Collection<Long>? = null) {
        if (userIds == null) {
            db.exec("DELETE FROM xg_presence_logs")
        } else if (userIds.isNotEmpty()) {
            db.exec("DELETE FROM xg_presence_logs WHERE user_id IN (${userIds.joinToString(",")})")
        }
    }

    fun prunePresenceLogs(db: SQLiteDatabase, cutoffUnixSec: Long) {
        db.exec("DELETE FROM xg_presence_logs WHERE timestamp < ?", cutoffUnixSec)
    }

    fun getTableStat(db: SQLiteDatabase, table: String, textColumn: String?, rowBytes: Long): DialogCacheStat {
        // xgram: try/finally alone would let "no such table" escape onto the storage queue when a
        // degraded migration left this table behind — report an empty stat so the stats screen
        // renders zeros instead of killing the queue thread
        try {
            val sum = if (textColumn != null) "SUM(LENGTH($textColumn))" else "0"
            val cursor = db.queryFinalized("SELECT COUNT(*), $sum FROM $table")
            try {
                if (cursor.next()) {
                    val count = cursor.intValue(0)
                    return DialogCacheStat(0L, count, count * rowBytes + cursor.longValue(1))
                }
            } finally {
                cursor.dispose()
            }
        } catch (e: Exception) {
            FileLog.e("xg db: table stat failed for $table", e)
        }
        return DialogCacheStat(0L, 0, 0L)
    }

    fun saveLocalPin(db: SQLiteDatabase, scope: Int, dialogId: Long, order: Int) {
        // xgram: self-heal a schema the version marker skipped instead of crashing the pin action
        XgramDatabase.ensureTable(db, "xg_local_pins")
        db.exec("REPLACE INTO xg_local_pins(scope, dialog_id, pin_order) VALUES(?, ?, ?)", scope, dialogId, order)
    }

    fun removeLocalPin(db: SQLiteDatabase, scope: Int, dialogId: Long) {
        XgramDatabase.ensureTable(db, "xg_local_pins")
        db.exec("DELETE FROM xg_local_pins WHERE scope = ? AND dialog_id = ?", scope, dialogId)
    }

    fun saveHiddenDialog(db: SQLiteDatabase, dialogId: Long) {
        db.exec("REPLACE INTO xg_hidden_dialogs(dialog_id) VALUES(?)", dialogId)
    }

    fun removeHiddenDialog(db: SQLiteDatabase, dialogId: Long) {
        db.exec("DELETE FROM xg_hidden_dialogs WHERE dialog_id = ?", dialogId)
    }

    fun loadHiddenDialogs(db: SQLiteDatabase): Set<Long> {
        val set = HashSet<Long>()
        val cursor = db.queryFinalized("SELECT dialog_id FROM xg_hidden_dialogs")
        try {
            while (cursor.next()) set.add(cursor.longValue(0))
        } finally {
            cursor.dispose()
        }
        return set
    }

    fun loadLocalPins(db: SQLiteDatabase): Map<Int, LinkedHashMap<Long, Int>> {
        val map = HashMap<Int, LinkedHashMap<Long, Int>>()
        // xgram: startup loaders run on the storage queue — an uncaught throw here is a boot FATAL
        // ("Xgram keeps stopping" on every launch). Create the table if the version marker lied and
        // degrade to an empty pin cache instead of crashing; pins reload on the next launch.
        try {
            XgramDatabase.ensureTable(db, "xg_local_pins")
            val cursor = db.queryFinalized("SELECT scope, dialog_id, pin_order FROM xg_local_pins ORDER BY pin_order ASC")
            try {
                while (cursor.next()) {
                    map.getOrPut(cursor.intValue(0)) { LinkedHashMap() }[cursor.longValue(1)] = cursor.intValue(2)
                }
            } finally {
                cursor.dispose()
            }
        } catch (e: Exception) {
            FileLog.e("xg db: loadLocalPins failed, continuing without local pins", e)
        }
        return map
    }

    fun saveRecentDialog(db: SQLiteDatabase, dialogId: Long, openedAt: Long) {
        db.exec("REPLACE INTO xg_recent_dialogs(dialog_id, opened_at) VALUES(?, ?)", dialogId, openedAt)
    }

    fun trimRecentDialogs(db: SQLiteDatabase, keep: Int) {
        db.exec(
            "DELETE FROM xg_recent_dialogs WHERE dialog_id NOT IN " +
                "(SELECT dialog_id FROM xg_recent_dialogs ORDER BY opened_at DESC LIMIT ?)",
            keep,
        )
    }

    fun deleteRecentDialog(db: SQLiteDatabase, dialogId: Long) {
        db.exec("DELETE FROM xg_recent_dialogs WHERE dialog_id = ?", dialogId)
    }

    fun clearRecentDialogs(db: SQLiteDatabase) {
        db.exec("DELETE FROM xg_recent_dialogs")
    }

    fun loadRecentDialogs(db: SQLiteDatabase): List<Long> {
        val list = ArrayList<Long>()
        val cursor = db.queryFinalized("SELECT dialog_id FROM xg_recent_dialogs ORDER BY opened_at DESC")
        try {
            while (cursor.next()) {
                list.add(cursor.longValue(0))
            }
        } finally {
            cursor.dispose()
        }
        return list
    }

    data class DialogCacheStat(
        val dialogId: Long,
        val count: Int,
        val estimatedSize: Long,
        val mediaSize: Long = 0L,
        val lastDate: Long = 0L,
        val preview: String = "",
        val latestFromId: Long = 0L,
    )

    fun readKv(db: SQLiteDatabase, key: String): String? {
        val cursor = db.queryFinalized("select value from xg_kv where key = ?", key);
        try {
            if (!cursor.next()) {
                return null;
            }
            return cursor.stringValue(0);
        } finally {
            cursor.dispose();
        }
    }

    fun readKvByPrefix(db: SQLiteDatabase, prefix: String): Map<String, String> {
        val map = HashMap<String, String>()
        val cursor = db.queryFinalized("select key, value from xg_kv where key like ?", "$prefix%")
        try {
            while (cursor.next()) {
                map[cursor.stringValue(0)] = cursor.stringValue(1)
            }
        } finally {
            cursor.dispose()
        }
        return map
    }

    fun writeKv(db: SQLiteDatabase, key: String, value: String) {
        db.exec("INSERT OR REPLACE INTO xg_kv(key, value) VALUES(?, ?)", key, value)
    }

    class AutoForwardRule(
        val id: Long,
        val sourceDialog: Long,
        val targetDialog: Long,
        @JvmField var mediaOnly: Boolean,
        @JvmField var enabled: Boolean,
    )

    fun loadAutoForwardRules(db: SQLiteDatabase): List<AutoForwardRule> {
        val list = ArrayList<AutoForwardRule>()
        val cursor = db.queryFinalized("SELECT id, source_dialog, target_dialog, media_only, enabled FROM xg_auto_forward_rules ORDER BY id")
        try {
            while (cursor.next()) {
                list.add(AutoForwardRule(cursor.longValue(0), cursor.longValue(1), cursor.longValue(2), cursor.intValue(3) != 0, cursor.intValue(4) != 0))
            }
        } finally {
            cursor.dispose()
        }
        return list
    }

    fun addAutoForwardRule(db: SQLiteDatabase, sourceDialog: Long, targetDialog: Long): Long {
        db.exec("INSERT INTO xg_auto_forward_rules(source_dialog, target_dialog, media_only, enabled) VALUES(?, ?, 0, 1)", sourceDialog, targetDialog)
        val cursor = db.queryFinalized("SELECT last_insert_rowid()")
        return try {
            cursor.next()
            cursor.longValue(0)
        } finally {
            cursor.dispose()
        }
    }

    fun updateAutoForwardRule(db: SQLiteDatabase, id: Long, mediaOnly: Boolean, enabled: Boolean) {
        db.exec("UPDATE xg_auto_forward_rules SET media_only = ?, enabled = ? WHERE id = ?", if (mediaOnly) 1 else 0, if (enabled) 1 else 0, id)
    }

    fun removeAutoForwardRule(db: SQLiteDatabase, id: Long) {
        db.exec("DELETE FROM xg_auto_forward_rules WHERE id = ?", id)
    }
}
