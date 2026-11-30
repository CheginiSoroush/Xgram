package com.xgram.ui.settings

import com.xgram.XgConfig
import com.xgram.helpers.menu.ProfileInfoMenuConfig
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R

class ProfileInfoMenuOrderActivity : MenuOrderActivity<ProfileInfoMenuConfig.Item>() {
    override val config get() = XgConfig.PROFILE_INFO_ROWS
    override val infoStringRes = R.string.XgProfileInfoRowsOrderInfo
    override val headerStringRes = R.string.XgProfileInfoRowsItems
    override val resetStringRes = R.string.XgProfileInfoRowsReset

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgProfileInfoRowsOrder)
}
