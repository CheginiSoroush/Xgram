package com.xgram.ui.settings

import android.content.Context
import com.xgram.XgConfig
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme

/**
 * The consent taken once, before the first plugin is ever installed: the per-plugin sheet lists the
 * permissions that one declared, which is what the sandbox holds it to - but not what granting them
 * amounts to. Answered once and remembered, so it does not turn into a dialog people dismiss
 * without reading.
 */
object PluginTrustSheet {
    /** runs [onAccept] once the warning has been accepted - immediately, if it already was */
    fun requireConsent(context: Context, resourcesProvider: Theme.ResourcesProvider?, onAccept: () -> Unit) {
        if (XgConfig.PLUGINS_TRUSTED.value) {
            onAccept()
            return
        }
        PluginConsentSheet.show(
            context,
            resourcesProvider,
            titleRes = R.string.XgPluginTrustTitle,
            infoRes = R.string.XgPluginTrustInfo,
            features = listOf(
                PluginConsentSheet.Feature(R.drawable.msg_permissions, R.string.XgPluginTrust1Title, R.string.XgPluginTrust1Text),
                PluginConsentSheet.Feature(R.drawable.files_storage, R.string.XgPluginTrust2Title, R.string.XgPluginTrust2Text),
                PluginConsentSheet.Feature(R.drawable.xgram_code, R.string.XgPluginTrust3Title, R.string.XgPluginTrust3Text),
            ),
            warningRes = R.string.XgPluginTrustWarning,
            acceptRes = R.string.XgPluginTrustAccept,
        ) {
            XgConfig.PLUGINS_TRUSTED.value = true
            onAccept()
        }
    }
}
