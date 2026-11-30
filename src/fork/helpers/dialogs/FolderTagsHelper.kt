package com.xgram.helpers.dialogs

import com.xgram.helpers.XgPrefs
import com.xgram.XgConfig

object FolderTagsHelper {
    private fun prefs() = XgPrefs.of("xgram_folder_tags")

    private fun key(account: Int) = "local_only_$account"

    @JvmStatic
    fun isLocalOnly(account: Int): Boolean = XgConfig.LOCAL_PREMIUM.value && prefs().getBoolean(key(account), false)

    @JvmStatic
    fun onToggleResult(account: Int, failed: Boolean) {
        if (!XgConfig.LOCAL_PREMIUM.value) return
        prefs().edit().putBoolean(key(account), failed).apply()
    }
}
