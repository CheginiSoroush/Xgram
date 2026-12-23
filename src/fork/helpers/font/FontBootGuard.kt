package com.xgram.helpers.font

import android.content.Context
import android.widget.Toast
import com.xgram.helpers.CrashReporter
import com.xgram.helpers.font.FontConfig.FontMode
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.Utilities

object FontBootGuard {
    private const val TAG = "XgFonts"
    private const val PREFS = "xg_font_guard"
    private const val SURVIVE_MS = 8000L
    private const val MAX_FAILS = 2

    // xgram: a custom font that kills startup would also block the settings page that turns it off
    fun begin(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!isCustomFontActive()) {
            if (prefs.getInt("fails", 0) != 0) prefs.edit().putInt("fails", 0).apply()
            return
        }
        val fails = prefs.getInt("fails", 0)
        val stamp = prefs.getLong("stamp", 0L)
        val javaCrashed = fails > 0 && runCatching { CrashReporter.getLogFile().lastModified() >= stamp }.getOrDefault(false)
        if (fails >= MAX_FAILS || javaCrashed) {
            FileLog.e("$TAG: startup did not survive $fails time(s) with a custom font (java crash=$javaCrashed), resetting fonts")
            FontHelper.resetAppFont()
            FontHelper.resetMonoFont()
            prefs.edit().putInt("fails", 0).apply()
            AndroidUtilities.runOnUIThread({
                try {
                    Toast.makeText(
                        ApplicationLoader.applicationContext,
                        LocaleController.getString(R.string.XgFontResetAfterCrash),
                        Toast.LENGTH_LONG,
                    ).show()
                } catch (_: Throwable) {
                }
            }, 2500)
            return
        }
        // xgram: apply, not commit — the crash we are detecting happens well after this write lands
        prefs.edit().putInt("fails", fails + 1).putLong("stamp", System.currentTimeMillis()).apply()
        Utilities.globalQueue.postRunnable({ prefs.edit().putInt("fails", 0).apply() }, SURVIVE_MS)
    }

    private fun isCustomFontActive(): Boolean =
        FontConfig.FONT.value is FontMode.Custom || FontConfig.MONO_FONT.value.isNotEmpty()
}
