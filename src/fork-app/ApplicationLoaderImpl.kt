package com.xgram

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import com.xgram.helpers.update.ApkInstaller
import com.xgram.helpers.update.UpdateHelper
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.ApplicationLoaderImpl as BaseApplicationLoaderImpl
import org.telegram.messenger.BetaUpdate
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.GoogleMapsProvider
import org.telegram.messenger.IMapsProvider
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import org.telegram.tlgen.TLGen_help_AppUpdate_appUpdate
import org.telegram.ui.Components.AlertsCreator
import org.telegram.ui.IUpdateLayout
import com.xgram.helpers.maps.MapsHelper

class ApplicationLoaderImpl : BaseApplicationLoaderImpl() {
    override fun isStandalone(): Boolean = true

    override fun isCustomUpdate(): Boolean = true

    override fun checkUpdate(force: Boolean, whenDone: Runnable?) {
        UpdateHelper.checkForCustomUpdate(force, whenDone)
    }

    override fun getUpdate(): BetaUpdate? = UpdateHelper.pendingBetaUpdate

    override fun showCustomUpdateAppPopup(context: Context, update: BetaUpdate, account: Int): Boolean {
        val tl = SharedConfig.pendingAppUpdate ?: return false
        if (UpdateHelper.isSnoozed(update.versionCode)) return false
        return showUpdateAppPopup(context, tl, account)
    }

    private var popup: UpdateAppAlertDialog? = null

    override fun checkApkInstallPermissions(context: Context): Boolean {
        if (!ApplicationLoader.applicationContext.packageManager.canRequestPackageInstalls()) {
            AlertsCreator.createApkRestrictedDialog(context, null).show()
            return false
        }
        return true
    }

    override fun openApkInstall(activity: Activity, document: TLRPC.Document): Boolean {
        val file = FileLoader.getInstance(UserConfig.selectedAccount).getPathToAttach(document, true)
        if (file == null || !file.exists()) return false
        ApkInstaller.installUpdate(activity, document)
        return true
    }

    override fun showUpdateAppPopup(context: Context, update: TLGen_help_AppUpdate_appUpdate, account: Int): Boolean {
        if (popup?.isShowing == true) return true
        try {
            // xgram: ApplicationLoaderImpl lives as long as the process — a dismissed dialog kept
            // here pinned the Activity it was shown from for the whole session
            popup = UpdateAppAlertDialog(context, update, account).also {
                it.setOnDismissListener { dialog -> if (dialog === popup) popup = null }
                it.show()
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
        return true
    }

    override fun takeUpdateLayout(activity: Activity, sideMenuContainer: ViewGroup): IUpdateLayout {
        return UpdateLayout(activity, sideMenuContainer)
    }

    override fun onCreateMapsProvider(): IMapsProvider? {
        if (XgConfig.MAP_PROVIDER.value == XgConfig.MapProviderItem.OSM_LITE && MapsHelper.hasOsmdroid) {
            return MapsHelper.newOsmdroidProvider()
        }
        return GoogleMapsProvider()
    }
}
