package com.xgram.helpers

import org.telegram.SQLite.SQLiteDatabase
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesStorage

// xgram: bump VERSION after any change; new columns go last, nullable or with a constant default; a changed index takes a new name and the old one goes to REMOVED_INDEXES
object XgramDatabase {
    private const val VERSION = "33"

    private val TABLES = mapOf(
        "xg_kv" to listOf("key TEXT PRIMARY KEY", "value TEXT"),
        "xg_folder_meta" to listOf("filter_id INTEGER PRIMARY KEY", "emoticon TEXT"),
        "xg_deleted_messages" to listOf(
            "dialog_id INTEGER", "msg_id INTEGER", "from_id INTEGER", "text TEXT", "date INTEGER",
            "media_path TEXT", "message BLOB", "deleted_at INTEGER",
            "PRIMARY KEY(dialog_id, msg_id)",
        ),
        "xg_edit_history" to listOf(
            "id INTEGER PRIMARY KEY AUTOINCREMENT", "dialog_id INTEGER", "msg_id INTEGER", "text TEXT", "date INTEGER",
            "media_path TEXT", "entities BLOB", "media BLOB", "archived_at INTEGER", "from_id INTEGER DEFAULT 0",
        ),
        "xg_archive_media_tasks" to listOf(
            "dialog_id INTEGER NOT NULL", "msg_id INTEGER NOT NULL", "attempts INTEGER NOT NULL DEFAULT 0",
            "PRIMARY KEY(dialog_id, msg_id)",
        ),
        "xg_kept_media" to listOf(
            "dialog_id INTEGER NOT NULL", "msg_id INTEGER NOT NULL", "name TEXT NOT NULL", "path TEXT",
            "PRIMARY KEY(dialog_id, msg_id, name)",
        ),
        "xg_local_pins" to listOf(
            "scope INTEGER NOT NULL", "dialog_id INTEGER NOT NULL", "pin_order INTEGER NOT NULL",
            "PRIMARY KEY(scope, dialog_id)",
        ),
        "xg_local_folder_chats" to listOf(
            "filter_id INTEGER NOT NULL", "dialog_id INTEGER NOT NULL",
            "PRIMARY KEY(filter_id, dialog_id)",
        ),
        "xg_hidden_dialogs" to listOf("dialog_id INTEGER PRIMARY KEY"),
        "xg_recent_dialogs" to listOf("dialog_id INTEGER PRIMARY KEY", "opened_at INTEGER NOT NULL"),
        "xg_bookmarks" to listOf(
            "dialog_id INTEGER NOT NULL", "msg_id INTEGER NOT NULL", "added_at INTEGER NOT NULL",
            "PRIMARY KEY(dialog_id, msg_id)",
        ),
        "xg_read_times" to listOf(
            "dialog_id INTEGER NOT NULL", "max_id INTEGER NOT NULL", "read_at INTEGER NOT NULL",
            "PRIMARY KEY(dialog_id, max_id)",
        ),
        "xg_contact_changes" to listOf(
            "user_id INTEGER NOT NULL", "field TEXT NOT NULL", "old_value TEXT", "new_value TEXT", "date INTEGER NOT NULL",
        ),
        "xg_presence_watch" to listOf("user_id INTEGER PRIMARY KEY"),
        "xg_presence_logs" to listOf("user_id INTEGER NOT NULL", "status_type TEXT NOT NULL", "timestamp INTEGER NOT NULL"),
        "xg_auto_forward_rules" to listOf(
            "id INTEGER PRIMARY KEY AUTOINCREMENT", "source_dialog INTEGER NOT NULL", "target_dialog INTEGER NOT NULL",
            "media_only INTEGER NOT NULL DEFAULT 0", "enabled INTEGER NOT NULL DEFAULT 1",
        ),
    )

    private val INDEXES = listOf(
        "idx_xg_deleted_messages_dialog_date ON xg_deleted_messages(dialog_id, date, msg_id)",
        "idx_xg_deleted_messages_date ON xg_deleted_messages(date)",
        "idx_xg_deleted_messages_deleted_at ON xg_deleted_messages(deleted_at)",
        "idx_xg_deleted_messages_media ON xg_deleted_messages(media_path)",
        "idx_xg_edit_history_message ON xg_edit_history(dialog_id, msg_id, date)",
        "idx_xg_edit_history_dialog_date ON xg_edit_history(dialog_id, date)",
        "idx_xg_edit_history_date ON xg_edit_history(date)",
        "idx_xg_edit_history_archived_at ON xg_edit_history(archived_at)",
        "idx_xg_edit_history_media ON xg_edit_history(media_path)",
        "idx_xg_recent_dialogs_opened ON xg_recent_dialogs(opened_at)",
        "idx_xg_contact_changes_user ON xg_contact_changes(user_id)",
        "idx_xg_presence_logs_user ON xg_presence_logs(user_id)",
        "idx_xg_presence_logs_ts ON xg_presence_logs(timestamp)",
    )

    private val REMOVED_TABLES = listOf("xg_deleted_reactions", "xg_feed_cache", "xg_last_seen", "xg_preserved_messages")
    private val REMOVED_INDEXES = listOf("idx_xg_deleted_messages_dialog", "idx_xg_edit_history", "idx_xg_edit_history_revision")

    fun needsMigration(storage: MessagesStorage): Boolean {
        val db = storage.database ?: return false
        // xgram: a cache4.db from a pre-xg_kv release (or a brand-new install) has no version
        // marker — readKv would throw "no such table: xg_kv", migrate() would die before sync()
        // created anything and every launch ended in FATAL on the first fork loader. An unreadable
        // marker means the schema is behind, i.e. migration is due.
        return try {
            XgDatabaseHelper.readKv(db, "version") != VERSION
        } catch (e: Exception) {
            FileLog.e("xg db: version marker unreadable, forcing migration", e)
            true
        }
    }

    /** `true` when real migration work ran (the caller may show the stock updating-database overlay) */
    fun sync(storage: MessagesStorage): Boolean {
        val db = storage.database
        createTable(db, "xg_kv")
        if (XgDatabaseHelper.readKv(db, "version") == VERSION) {
            // xgram: the marker alone is not proof the schema is whole — an external tool (a
            // "cleaner" app, a botched manual sqlite session) can drop xg_ tables while leaving
            // xg_kv untouched. Every statement below is idempotent, so treat any missing table
            // as migration due and rebuild it; whole-and-current stays a no-op.
            val missing = TABLES.keys.firstOrNull { !tableExists(db, it) }
            if (missing == null) return false
            FileLog.e("xg db: version marker present but table $missing missing, re-running sync")
        }

        // xgram: the rebuild predates every other table — one odd old-schema shape must not abort
        // the whole pass or the device keeps no fork tables at all (launch FATAL on first loader)
        try {
            addEditHistoryId(db)
        } catch (e: Exception) {
            FileLog.e("xg db: edit-history id rebuild failed, continuing", e)
        }
        for ((table, definitions) in TABLES) {
            // xgram: one un-creatable table (corrupt file, disk full) must not skip the remaining
            // ones — they would all be missing and every loader touching them would degrade at
            // runtime. Log and continue; the marker is only written at the end, so the next sync
            // retries whatever failed here.
            try {
                createTable(db, table)
            } catch (e: Exception) {
                FileLog.e("xg db: cannot create table $table", e)
            }
            val existing = columnNames(db, table)
            definitions
                .filter { !it.startsWith("PRIMARY KEY") && it.substringBefore(' ') !in existing }
                .forEach { def ->
                    // xgram: sqlite rejects ADD COLUMN for NOT NULL without DEFAULT. Nothing in the
                    // current schema trips this, but one future definition that violates the file's
                    // own "nullable or constant default" rule would throw on every launch and brick
                    // MessagesStorage open for every upgrading user. Skip and log instead.
                    try {
                        db.exec("ALTER TABLE $table ADD COLUMN $def")
                    } catch (e: Exception) {
                        FileLog.e("xg db: cannot add column $def to $table", e)
                    }
                }
        }
        // xgram: CREATE INDEX on a table that failed creation above throws "no such table" —
        // one bad index must not abort the pass either
        INDEXES.forEach { index ->
            try {
                db.exec("CREATE INDEX IF NOT EXISTS $index")
            } catch (e: Exception) {
                FileLog.e("xg db: cannot create index $index", e)
            }
        }
        REMOVED_TABLES.forEach { db.exec("DROP TABLE IF EXISTS $it") }
        REMOVED_INDEXES.forEach { db.exec("DROP INDEX IF EXISTS $it") }
        // xgram: the backfills reference fork tables — a table that failed creation above must
        // not abort the pass here either
        try {
            db.exec("UPDATE xg_deleted_messages SET deleted_at = date WHERE deleted_at IS NULL")
            db.exec("UPDATE xg_edit_history SET archived_at = date WHERE archived_at IS NULL")
        } catch (e: Exception) {
            FileLog.e("xg db: backfill updates failed, continuing", e)
        }

        XgDatabaseHelper.writeKv(db, "version", VERSION)
        return true
    }

    /** xgram: non-throwing single-table create-if-missing, for loaders that must self-heal a schema the version marker skipped */
    fun ensureTable(db: SQLiteDatabase, table: String) {
        try {
            createTable(db, table)
        } catch (e: Exception) {
            FileLog.e("xg db: ensureTable $table failed", e)
        }
    }

    // xgram: releases up to 2026-10-09 made edit history without the id key, sqlite cannot add one so the rows move to a new table
    private fun addEditHistoryId(db: SQLiteDatabase) {
        val existing = columnNames(db, "xg_edit_history")
        if (existing.isEmpty() || "id" in existing) return
        val columns = existing.joinToString(", ")
        db.savepoint {
            db.exec("ALTER TABLE xg_edit_history RENAME TO xg_edit_history_old")
            createTable(db, "xg_edit_history")
            db.exec("INSERT INTO xg_edit_history(id, $columns) SELECT rowid, $columns FROM xg_edit_history_old")
            db.exec("DROP TABLE xg_edit_history_old")
        }
    }

    private fun createTable(db: SQLiteDatabase, table: String) {
        db.exec("CREATE TABLE IF NOT EXISTS $table(${TABLES.getValue(table).joinToString(", ")})")
    }

    private fun columnNames(db: SQLiteDatabase, table: String): Set<String> {
        val names = HashSet<String>()
        val cursor = db.queryFinalized("PRAGMA table_info($table)")
        try {
            while (cursor.next()) names.add(cursor.stringValue(1))
        } finally {
            cursor.dispose()
        }
        return names
    }

    private fun tableExists(db: SQLiteDatabase, table: String): Boolean {
        val cursor = db.queryFinalized("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", table)
        try {
            return cursor.next()
        } finally {
            cursor.dispose()
        }
    }
}

internal fun SQLiteDatabase.exec(sql: String, vararg args: Any?) {
    val statement = executeFast(sql)
    try {
        statement.query(args)
        statement.step()
    } finally {
        statement.dispose()
    }
}

internal fun SQLiteDatabase.savepoint(block: () -> Unit) {
    exec("SAVEPOINT xg")
    try {
        block()
    } catch (e: Throwable) {
        exec("ROLLBACK TO xg")
        throw e
    } finally {
        exec("RELEASE xg")
    }
}
