package com.xgram.ui.settings

import com.xgram.XgConfig
import com.xgram.helpers.menu.ProfileRow
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R

class ProfileSettingsMenuOrderActivity : MenuOrderActivity<ProfileRow>() {
    override val config get() = XgConfig.PROFILE_SETTINGS_ROWS
    override val infoStringRes = R.string.XgProfileSettingsRowsOrderInfo
    override val headerStringRes = R.string.XgProfileSettingsRowsItems
    override val resetStringRes = R.string.XgProfileSettingsRowsReset

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgProfileSettingsRowsOrder)
}
