package com.xgram.helpers.dialogs

import android.util.SparseArray
import com.xgram.helpers.XgDatabaseHelper
import com.xgram.helpers.XgStorageTask
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC

// xgram: dialogs the server refuses to delete (deleted accounts) stay hidden locally so they do not return on restart
object HiddenDialogsHelper {
    private val cache = SparseArray<MutableSet<Long>>()

    @JvmStatic
    fun load(account: Int) {
        val storage = MessagesStorage.getInstance(account) ?: return
        // xgram: startup loader on the storage queue — degrade to empty cache instead of boot FATAL
        XgStorageTask.post(storage, "load hidden dialogs") { db ->
            val loaded = XgDatabaseHelper.loadHiddenDialogs(db)
            synchronized(cache) { cache.put(account, HashSet(loaded)) }
            if (loaded.isNotEmpty()) AndroidUtilities.runOnUIThread {
                MessagesController.getInstance(account)?.sortDialogs(null)
            }
        }
    }

    @JvmStatic
    fun hide(account: Int, dialogId: Long) {
        val storage = MessagesStorage.getInstance(account) ?: return
        synchronized(cache) {
            val set = cache.get(account) ?: HashSet<Long>().also { cache.put(account, it) }
            if (!set.add(dialogId)) return
        }
        XgStorageTask.post(storage, "save hidden dialog") {
            XgDatabaseHelper.saveHiddenDialog(it, dialogId)
        }
        AndroidUtilities.runOnUIThread { MessagesController.getInstance(account)?.sortDialogs(null) }
    }

    @JvmStatic
    fun unhide(account: Int, dialogId: Long) {
        val storage = MessagesStorage.getInstance(account) ?: return
        var removed = false
        var loaded = true
        synchronized(cache) {
            val set = cache.get(account)
            if (set == null) loaded = false else removed = set.remove(dialogId)
        }
        if (loaded && !removed) return
        XgStorageTask.post(storage, "remove hidden dialog") {
            XgDatabaseHelper.removeHiddenDialog(it, dialogId)
        }
        if (removed) AndroidUtilities.runOnUIThread { MessagesController.getInstance(account)?.sortDialogs(null) }
    }

    @JvmStatic
    fun filter(controller: MessagesController, account: Int) {
        val hidden = synchronized(cache) { cache.get(account)?.takeIf { it.isNotEmpty() }?.toSet() } ?: return
        val pred = { d: TLGen_Dialog -> hidden.contains(d.id) }
        controller.allDialogs.removeAll(pred)
        for (i in 0 until controller.dialogsByFolder.size()) {
            controller.dialogsByFolder.valueAt(i)?.removeAll(pred)
        }
        for (filter in controller.selectedDialogFilter) {
            filter?.dialogs?.removeAll(pred)
        }
    }
}
