package com.xgram.helpers

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.core.content.edit
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.SharedConfig
import org.telegram.tgnet.ConnectionsManager

object ProxyVpnHelper {
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var applying = false

    fun init(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        connectivityManager = cm
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = reconcile()
            override fun onLost(network: Network) = reconcile()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = reconcile()
        }
        networkCallback = callback
        try {
            cm.registerDefaultNetworkCallback(callback)
        } catch (_: Throwable) {
        }
        reconcile()
    }

    fun reconcile() {
        if (!XgConfig.AUTO_DISABLE_PROXY_ON_VPN.value && !XgConfig.PROXY_SUPPRESSED_BY_VPN.value) return
        AndroidUtilities.runOnUIThread { doReconcile() }
    }

    private fun doReconcile() {
        if (applying) return
        if (!XgConfig.AUTO_DISABLE_PROXY_ON_VPN.value) {
            if (XgConfig.PROXY_SUPPRESSED_BY_VPN.value) restoreProxy()
            return
        }
        if (isVpnActive()) {
            if (SharedConfig.isProxyEnabled()) suppressProxy()
        } else if (XgConfig.PROXY_SUPPRESSED_BY_VPN.value) {
            restoreProxy()
        }
    }

    private fun isVpnActive(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    private fun suppressProxy() {
        applying = true
        try {
            prefs().edit {
                putBoolean("calls_before", MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled_calls", false))
                putBoolean("enabled_before", MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled", false))
            }
            MessagesController.getGlobalMainSettings().edit {
                putBoolean("proxy_enabled", false)
                putBoolean("proxy_enabled_calls", false)
            }
            ConnectionsManager.setProxySettings(false, null)
            XgConfig.PROXY_SUPPRESSED_BY_VPN.value = true
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
        } finally {
            applying = false
        }
    }

    private fun restoreProxy() {
        applying = true
        try {
            XgConfig.PROXY_SUPPRESSED_BY_VPN.value = false
            val callsBefore = prefs().getBoolean("calls_before", true)
            // xgram: the pre-suppression proxy_enabled used to be hardcoded back to true, so a
            // proxy the user switched OFF while a VPN was up came back to life on VPN-down.
            val enabledBefore = prefs().getBoolean("enabled_before", false)
            prefs().edit { remove("calls_before"); remove("enabled_before") }
            val proxy = SharedConfig.currentProxy ?: return
            MessagesController.getGlobalMainSettings().edit {
                putBoolean("proxy_enabled", enabledBefore)
                putBoolean("proxy_enabled_calls", if (enabledBefore) callsBefore else false)
            }
            ConnectionsManager.setProxySettings(enabledBefore, if (enabledBefore) proxy.settings else null)
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
        } finally {
            applying = false
        }
    }

    private fun prefs() =
        ApplicationLoader.applicationContext.getSharedPreferences("xgram_proxy_vpn", Context.MODE_PRIVATE)
}
