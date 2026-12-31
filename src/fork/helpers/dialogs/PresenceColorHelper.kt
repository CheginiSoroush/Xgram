package com.xgram.helpers.dialogs

import com.xgram.XgConfig
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC

// xgram: color-codes dots from exact last-seen freshness without exposing hidden activity
object PresenceColorHelper {
    private const val COLOR_ONLINE = 0xFF2196F3.toInt()
    private const val COLOR_RECENT_20M = 0xFFFFC107.toInt()
    private const val COLOR_RECENT_1H = 0xFFF44336.toInt()

    private const val TIER_20M_SECONDS = 20 * 60
    private const val TIER_1H_SECONDS = 60 * 60

    @JvmStatic
    fun colorFor(status: TLGen_UserStatus?, isOnlineOverride: Boolean): Int {
        if (!XgConfig.SHOW_ONLINE_INDICATOR.value) return 0
        if (isOnlineOverride || status is TLGen_UserStatus_userStatusOnline) return COLOR_ONLINE
        when (status) {
            is TLGen_UserStatus_userStatusRecently,
            is TLGen_UserStatus_userStatusLastWeek,
            is TLGen_UserStatus_userStatusLastMonth -> return 0
            else -> {}
        }
        val lastSeen = (status as? TLGen_UserStatus_userStatusOffline)?.expires ?: return 0
        val elapsed = (System.currentTimeMillis() / 1000L).toInt() - lastSeen
        return when {
            elapsed < 0 -> COLOR_ONLINE
            elapsed <= TIER_20M_SECONDS -> COLOR_RECENT_20M
            elapsed <= TIER_1H_SECONDS -> COLOR_RECENT_1H
            else -> 0
        }
    }
}
