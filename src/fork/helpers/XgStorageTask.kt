package com.xgram.helpers

import org.telegram.SQLite.SQLiteDatabase
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesStorage

// xgram: any fork runnable that throws on MessagesStorage.storageQueue kills the queue
// thread and the whole process ("Xgram keeps stopping" on every action). The rel.36 boot
// FATAL was exactly this class of failure. Every fork task posted to the storage queue
// must go through this wrapper: on failure it logs and skips the task instead of crashing
// the app. Startup loaders degrade to an empty cache, write paths simply drop the write —
// both self-heal on the next successful pass, nothing is lost beyond the skipped action.
object XgStorageTask {

    /** protected task that needs the database; not run when storage is not open yet */
    @JvmStatic
    fun post(storage: MessagesStorage, what: String, block: (SQLiteDatabase) -> Unit) {
        val run = Runnable {
            val db = storage.database ?: return@Runnable
            try {
                block(db)
            } catch (t: Throwable) {
                FileLog.e("xg storage: $what failed, task skipped", t)
            }
        }
        if (Thread.currentThread() === storage.storageQueue) run.run() else storage.storageQueue.postRunnable(run)
    }

    /** protected task that does not need the database */
    @JvmStatic
    fun postRunnable(storage: MessagesStorage, what: String, block: () -> Unit) {
        val run = Runnable {
            try {
                block()
            } catch (t: Throwable) {
                FileLog.e("xg storage: $what failed, task skipped", t)
            }
        }
        if (Thread.currentThread() === storage.storageQueue) run.run() else storage.storageQueue.postRunnable(run)
    }
}
