package com.xgram.helpers.profile

import com.xgram.XgConfig
import com.xgram.helpers.XgDatabaseHelper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.R
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment

object ContactChangesHelper {
    const val FIELD_FIRST_NAME = "first_name"
    const val FIELD_LAST_NAME = "last_name"
    const val FIELD_USERNAME = "username"
    const val FIELD_BIO = "bio"
    const val FIELD_PHOTO = "photo"

    @JvmStatic
    fun onUserChanged(account: Int, old: TLGen_User?, new: TLGen_User) {
        if (!XgConfig.SAVE_USER_INFO.value || old == null || old === new || old is TLGen_User_userEmpty || new is TLGen_User_userEmpty) return
        val date = (System.currentTimeMillis() / 1000L).toInt()
        val changes = ArrayList<Triple<String, String?, String?>>()
        if (old.first_name.orEmpty() != new.first_name.orEmpty()) changes.add(Triple(FIELD_FIRST_NAME, old.first_name, new.first_name))
        if (old.last_name.orEmpty() != new.last_name.orEmpty()) changes.add(Triple(FIELD_LAST_NAME, old.last_name, new.last_name))
        if (old.username.orEmpty() != new.username.orEmpty()) changes.add(Triple(FIELD_USERNAME, old.username, new.username))
        if ((old.photo?.photo_id ?: 0L) != (new.photo?.photo_id ?: 0L)) changes.add(Triple(FIELD_PHOTO, null, null))
        write(account, new.id, changes, date)
    }

    @JvmStatic
    fun onFullUserChanged(account: Int, userId: Long, old: TLGen_UserFull?, new: TLGen_UserFull?) {
        if (!XgConfig.SAVE_USER_INFO.value || old == null || new == null) return
        if (old.about.orEmpty() == new.about.orEmpty()) return
        val date = (System.currentTimeMillis() / 1000L).toInt()
        write(account, userId, listOf(Triple(FIELD_BIO, old.about, new.about)), date)
    }

    private fun write(account: Int, userId: Long, changes: List<Triple<String, String?, String?>>, date: Int) {
        if (changes.isEmpty()) return
        val storage = MessagesStorage.getInstance(account) ?: return
        storage.storageQueue.postRunnable {
            val db = storage.database ?: return@postRunnable
            try {
                for ((field, oldValue, newValue) in changes) {
                    XgDatabaseHelper.saveContactChange(db, userId, field, oldValue, newValue, date)
                }
            } catch (t: Throwable) {
                org.telegram.messenger.FileLog.e("xg contacts: saveContactChange failed, skipped", t)
            }
        }
    }

    @JvmStatic
    fun showLog(fragment: BaseFragment, account: Int, userId: Long) {
        val storage = MessagesStorage.getInstance(account) ?: return
        storage.storageQueue.postRunnable {
            val db = storage.database ?: return@postRunnable
            try {
                val rows = XgDatabaseHelper.loadContactChanges(db, userId)
                AndroidUtilities.runOnUIThread {
                    val activity = fragment.parentActivity ?: return@runOnUIThread
                    val text = if (rows.isEmpty()) {
                        LocaleController.getString(R.string.XgContactChangesEmpty)
                    } else {
                        rows.joinToString("\n\n") { formatRow(it) }
                    }
                    AlertDialog.Builder(activity)
                        .setTitle(LocaleController.getString(R.string.XgContactChanges))
                        .setMessage(text)
                        .setPositiveButton(LocaleController.getString(R.string.OK), null)
                        .show()
                }
            } catch (t: Throwable) {
                org.telegram.messenger.FileLog.e("xg contacts: loadContactChanges failed, skipped", t)
            }
        }
    }

    private fun formatRow(row: XgDatabaseHelper.ContactChangeRow): String {
        val date = LocaleController.formatDateTime(row.date.toLong(), false)
        val body = when (row.field) {
            FIELD_PHOTO -> LocaleController.getString(R.string.XgContactChangePhoto)
            else -> LocaleController.formatString(
                R.string.XgContactChangeLine,
                LocaleController.getString(fieldLabel(row.field)),
                row.oldValue.orEmpty(),
                row.newValue.orEmpty(),
            )
        }
        return "$date\n$body"
    }

    private fun fieldLabel(field: String): Int = when (field) {
        FIELD_FIRST_NAME -> R.string.XgContactFieldFirstName
        FIELD_LAST_NAME -> R.string.XgContactFieldLastName
        FIELD_USERNAME -> R.string.XgContactFieldUsername
        else -> R.string.XgContactFieldBio
    }
}
