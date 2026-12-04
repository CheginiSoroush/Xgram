package com.xgram.helpers

import android.app.Activity
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.ChatObject
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.AlertDialog

/**
 * Reminds the user, at most once every [INTERVAL_MS], to join the Xgram release channel.
 * Members never see the popup — the account's own chat list is the source of truth.
 */
object ChannelReminderHelper {
    const val CHANNEL_USERNAME = "Xgram_hub"
    const val CHANNEL_URL = "https://t.me/Xgram_hub"

    private const val TAG = "XgChannelReminder"
    private const val PREFS = "xg_channel_reminder"
    private const val KEY_LAST_SHOWN = "last_shown_ms"
    private const val KEY_DISABLED = "disabled"
    private const val INTERVAL_MS = 7L * 24 * 3600 * 1000

    @Volatile
    private var shownThisSession = false

    fun maybeShow(activity: Activity) {
        if (XgConfig.DISABLE_CHANNEL_POPUP.value) return
        if (shownThisSession) return
        val account = UserConfig.selectedAccount
        if (account < 0 || !UserConfig.getInstance(account).isClientActivated) return
        val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DISABLED, false)) return
        if (System.currentTimeMillis() - prefs.getLong(KEY_LAST_SHOWN, 0L) < INTERVAL_MS) return
        if (isMember(account)) return
        shownThisSession = true
        // xgram: give the first fragment a moment to settle before a dialog lands on top of it
        AndroidUtilities.runOnUIThread({
            if (activity.isFinishing || activity.isDestroyed) return@runOnUIThread
            show(activity, prefs)
        }, 1500)
    }

    // xgram: a joined channel always has a dialog once the chat list loads; until then stay silent
    private fun isMember(account: Int): Boolean {
        return try {
            val mc = MessagesController.getInstance(account)
            if (!mc.dialogsLoaded) return true
            val chat = mc.getChats().values.firstOrNull {
                ChatObject.isChannel(it) && !it.left && CHANNEL_USERNAME.equals(it.username, ignoreCase = true)
            } ?: return false
            !ChatObject.isNotInChat(chat)
        } catch (e: Throwable) {
            FileLog.e("$TAG: membership check failed", e)
            false
        }
    }

    private fun show(activity: Activity, prefs: android.content.SharedPreferences) {
        val dialog = AlertDialog.Builder(activity)
            .setTitle(LocaleController.getString(R.string.XgChannelPopupTitle))
            .setMessage(LocaleController.getString(R.string.XgChannelPopupText))
            .setPositiveButton(LocaleController.getString(R.string.XgChannelPopupJoin)) { _, _ ->
                markShown(prefs)
                Browser.openUrl(activity, CHANNEL_URL)
            }
            .setNegativeButton(LocaleController.getString(R.string.XgChannelPopupLater)) { _, _ ->
                markShown(prefs)
            }
            .setNeutralButton(LocaleController.getString(R.string.XgChannelPopupNever)) { _, _ ->
                markShown(prefs)
                prefs.edit().putBoolean(KEY_DISABLED, true).apply()
            }
            .create()
        dialog.show()
        FileLog.d("$TAG: reminder shown")
    }

    private fun markShown(prefs: android.content.SharedPreferences) {
        prefs.edit().putLong(KEY_LAST_SHOWN, System.currentTimeMillis()).apply()
    }
}
