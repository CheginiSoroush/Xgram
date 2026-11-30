package com.xgram.helpers.pillstack.pills

import android.annotation.SuppressLint
import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.xgram.helpers.pillstack.PillType
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme

// xgram: free space on the device's data partition -- distinct from CachePill, which shows Telegram's own cache size.
@SuppressLint("ViewConstructor")
class StoragePill(context: Context, resourcesProvider: Theme.ResourcesProvider?) :
    TelemetryPill(context, resourcesProvider, R.drawable.xgram_server) {

    override fun getPillId(): Int = PillType.STORAGE.id

    override fun getRefreshInterval(): Long = 60_000L

    override fun measureText(): String? = try {
        val stat = StatFs(Environment.getDataDirectory().path)
        AndroidUtilities.formatFileSize(stat.availableBytes)
    } catch (e: Exception) {
        null
    }
}
