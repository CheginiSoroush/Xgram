package com.xgram.helpers.pillstack

import com.xgram.helpers.menu.MenuOrderItem
import org.telegram.messenger.R

// xgram: the fixed pill types (id < RateInstances.FIRST_ID); rate pairs are dynamic, see RateInstances.
enum class PillType(
    val id: Int,
    override val key: String,
    override val labelRes: Int,
    override val iconRes: Int,
) : MenuOrderItem {
    CLOCK(1, "clock", R.string.XgPillStackClock, R.drawable.xgram_clock),
    WEATHER(2, "weather", R.string.XgPillStackWeather, R.drawable.xgram_sun),
    CACHE(3, "cache", R.string.StorageUsage, R.drawable.msg_filled_storageusage),
    PROXY(4, "proxy", R.string.XgPillStackProxy, R.drawable.proxy_on_solar),
    GHOST(5, "ghost", R.string.XgGhostMode, R.drawable.xg_ghost),
    RAM(6, "ram", R.string.XgPillStackRam, R.drawable.xgram_microchip),
    NET_SPEED(8, "net_speed", R.string.XgPillStackNetSpeed, R.drawable.xgram_activity),
    DC_PING(9, "dc_ping", R.string.XgPillStackDcPing, R.drawable.xgram_signal),
    BATTERY(10, "battery", R.string.XgPillStackBattery, R.drawable.xgram_battery_charging),
    STORAGE(11, "storage", R.string.XgPillStackStorage, R.drawable.xgram_server),
    LAST_SEEN(12, "last_seen", R.string.XgPillStackLastSeen, R.drawable.xgram_eye),
}
