package com.xgram.ui.spoof

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.spoof.DeviceIdentity
import com.xgram.helpers.spoof.DeviceIdentityProvider
import com.xgram.helpers.spoof.DeviceIdentityValidator
import com.xgram.helpers.spoof.DevicePresets
import com.xgram.ui.settings.RadioItemOptions
import com.xgram.ui.settings.SettingsPageActivity
import com.xgram.ui.showInputDialog
import android.os.Build
import org.telegram.messenger.AndroidUtilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.tl.TL_account
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.tlgen.*

class DeviceSpoofSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = getString(R.string.XgDeviceSpoof)

    private val isCustom: Boolean get() = DevicePresets.find(XgConfig.DEVICE_SPOOF_PRESET.value) == null

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(mkTwoLineCheckItem(TOGGLE_SPOOF, R.string.XgDeviceSpoof, R.string.XgDeviceSpoofInfo, XgConfig.DEVICE_SPOOF.value))
        if (!XgConfig.DEVICE_SPOOF.value) {
            items.add(UItem.asShadow(null))
            return
        }
        items.add(UItem.asButton(BUTTON_PRESET, getString(R.string.XgDeviceSpoofPreset), presetLabel()))
        if (isCustom) {
            items.add(UItem.asButton(BUTTON_MODEL, getString(R.string.XgDeviceSpoofModel), valueOrNotSet(XgConfig.DEVICE_SPOOF_MODEL.value)))
            items.add(UItem.asButton(BUTTON_SYSTEM, getString(R.string.XgDeviceSpoofSystem), valueOrNotSet(XgConfig.DEVICE_SPOOF_SYSTEM.value)))
        }
        items.add(UItem.asButton(BUTTON_APP, getString(R.string.XgDeviceSpoofApp), valueOrNotSet(XgConfig.DEVICE_SPOOF_APP.value)))
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(getString(R.string.XgDeviceSpoofExtras)))
        items.add(mkTwoLineCheckItem(TOGGLE_HIDE_TZ, R.string.XgDeviceSpoofHideTz, R.string.XgDeviceSpoofHideTzInfo, XgConfig.DEVICE_SPOOF_HIDE_TZ.value))
        items.add(mkTwoLineCheckItem(TOGGLE_HIDE_INSTALLER, R.string.XgDeviceSpoofHideInstaller, R.string.XgDeviceSpoofHideInstallerInfo, XgConfig.DEVICE_SPOOF_HIDE_INSTALLER.value))
        // xgram: a lone header over a shadow renders as a stray card, so the preview is one captioned shadow instead
        items.add(UItem.asShadow(getString(R.string.XgDeviceSpoofPreview) + ":\n" + previewText()))

        items.add(UItem.asButton(BUTTON_APPLY, R.drawable.msg_retry, getString(R.string.XgDeviceSpoofApply)))
        items.add(UItem.asButton(BUTTON_VERIFY, R.drawable.msg_info, getString(R.string.XgDeviceSpoofVerify)))
        items.add(UItem.asShadow(getString(R.string.XgDeviceSpoofWarning)))
    }

    private fun presetLabel(): String =
        if (XgConfig.DEVICE_SPOOF_PRESET.value == DevicePresets.RANDOM_ID) getString(R.string.XgDeviceSpoofPresetRandom)
        else DevicePresets.find(XgConfig.DEVICE_SPOOF_PRESET.value)?.name ?: getString(R.string.XgDeviceSpoofPresetCustom)

    private fun valueOrNotSet(value: String): String =
        value.ifBlank { getString(R.string.XgDeviceSpoofNotSet) }

    private fun previewText(): String {
        val real = DeviceIdentity(Build.MANUFACTURER + Build.MODEL, "SDK " + Build.VERSION.SDK_INT, null)
        val effective = DeviceIdentityProvider.resolve(real)
        return listOfNotNull(effective.deviceModel, effective.systemVersion, effective.appVersion).joinToString(", ")
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            TOGGLE_SPOOF -> {
                val new = XgConfig.DEVICE_SPOOF.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                listView?.adapter?.update(true)
            }

            BUTTON_PRESET -> {
                val presets = DevicePresets.all
                val labels = presets.map { it.name } + getString(R.string.XgDeviceSpoofPresetRandom) + getString(R.string.XgDeviceSpoofPresetCustom) + getString(R.string.XgDeviceSpoofPresetReal)
                val saved = XgConfig.DEVICE_SPOOF_PRESET.value
                val current = if (saved == DevicePresets.RANDOM_ID) presets.size
                else presets.indexOfFirst { it.id == saved }.let { if (it < 0) presets.size + 1 else it }
                RadioItemOptions.show(this, view, labels, current) { which ->
                    when {
                        which < presets.size -> XgConfig.DEVICE_SPOOF_PRESET.value = presets[which].id
                        which == presets.size -> XgConfig.DEVICE_SPOOF_PRESET.value = DevicePresets.RANDOM_ID
                        which == presets.size + 1 -> XgConfig.DEVICE_SPOOF_PRESET.value = DevicePresets.CUSTOM_ID
                        else -> XgConfig.DEVICE_SPOOF.value = false
                    }
                    listView?.adapter?.update(true)
                }
            }

            BUTTON_MODEL -> edit(R.string.XgDeviceSpoofModel, XgConfig.DEVICE_SPOOF_MODEL, DeviceIdentityValidator.MODEL_MAX, false, DeviceIdentityValidator::model)

            BUTTON_SYSTEM -> edit(R.string.XgDeviceSpoofSystem, XgConfig.DEVICE_SPOOF_SYSTEM, DeviceIdentityValidator.SYSTEM_MAX, false, DeviceIdentityValidator::system)

            BUTTON_APP -> edit(R.string.XgDeviceSpoofApp, XgConfig.DEVICE_SPOOF_APP, DeviceIdentityValidator.APP_MAX, true, DeviceIdentityValidator::app)

            BUTTON_APPLY -> parentActivity?.let { XgUtils.restartApp(it) }

            BUTTON_VERIFY -> verify()

            TOGGLE_HIDE_TZ -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.DEVICE_SPOOF_HIDE_TZ.toggle()
            }

            TOGGLE_HIDE_INSTALLER -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.DEVICE_SPOOF_HIDE_INSTALLER.toggle()
            }
        }
    }

    private fun verify() {
        val ctx = parentActivity ?: return
        ConnectionsManager.getInstance(currentAccount).sendRequest(TLMethod_account_getAuthorizations()) { response, error ->
            AndroidUtilities.runOnUIThread {
                val current = (response as? TLGen_account_Authorizations)?.authorizations?.firstOrNull { it.current }
                if (error != null || current == null) {
                    BulletinFactory.of(this).createErrorBulletin(getString(R.string.XgDeviceSpoofVerifyFailed)).show()
                    return@runOnUIThread
                }
                val real = DeviceIdentity(Build.MANUFACTURER + Build.MODEL, "SDK " + Build.VERSION.SDK_INT, null)
                val expected = DeviceIdentityProvider.resolveFor(currentAccount, real)
                val matches = current.device_model == expected.deviceModel && current.system_version == expected.systemVersion
                val verdict = getString(if (matches) R.string.XgDeviceSpoofVerifyMatch else R.string.XgDeviceSpoofVerifyMismatch)
                val message = LocaleController.formatString(
                    R.string.XgDeviceSpoofVerifyResult,
                    current.device_model, current.system_version, current.app_name, current.app_version,
                    expected.deviceModel, expected.systemVersion, verdict,
                )
                AlertDialog.Builder(ctx, resourceProvider)
                    .setTitle(getString(R.string.XgDeviceSpoofVerify))
                    .setMessage(message)
                    .setPositiveButton(getString(R.string.OK), null)
                    .show()
            }
        }
    }

    private fun edit(titleRes: Int, item: XgConfig.StringItem, max: Int, allowEmpty: Boolean, validate: (String) -> String?) {
        showInputDialog(this, getString(titleRes), initialText = item.value, selectAll = true) { text ->
            val trimmed = text.trim()
            val cleaned = if (trimmed.isEmpty() && allowEmpty) "" else validate(trimmed)
            if (cleaned == null) {
                BulletinFactory.of(this).createErrorBulletin(LocaleController.formatString(R.string.XgDeviceSpoofInvalid, max)).show()
                false
            } else {
                item.value = cleaned
                listView?.adapter?.update(true)
                true
            }
        }
    }

    companion object {
        private val TOGGLE_SPOOF = XgUtils.generateId()
        private val BUTTON_PRESET = XgUtils.generateId()
        private val BUTTON_MODEL = XgUtils.generateId()
        private val BUTTON_SYSTEM = XgUtils.generateId()
        private val BUTTON_APP = XgUtils.generateId()
        private val BUTTON_APPLY = XgUtils.generateId()
        private val BUTTON_VERIFY = XgUtils.generateId()
        private val TOGGLE_HIDE_TZ = XgUtils.generateId()
        private val TOGGLE_HIDE_INSTALLER = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "device-spoof",
            titleRes = R.string.XgDeviceSpoof,
            iconRes = R.drawable.xgram_device_spoof,
            factory = ::DeviceSpoofSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("device-spoof-model", R.string.XgDeviceSpoofModel, BUTTON_MODEL,
                    visible = { XgConfig.DEVICE_SPOOF.value && DevicePresets.find(XgConfig.DEVICE_SPOOF_PRESET.value) == null },
                ),
                SearchRegistry.Entry("device-spoof-system", R.string.XgDeviceSpoofSystem, BUTTON_SYSTEM,
                    visible = { XgConfig.DEVICE_SPOOF.value && DevicePresets.find(XgConfig.DEVICE_SPOOF_PRESET.value) == null },
                ),
                SearchRegistry.Entry("device-spoof-apply", R.string.XgDeviceSpoofApply, BUTTON_APPLY,
                    visible = { XgConfig.DEVICE_SPOOF.value },
                ),
                SearchRegistry.Entry("device-spoof-verify", R.string.XgDeviceSpoofVerify, BUTTON_VERIFY,
                    visible = { XgConfig.DEVICE_SPOOF.value },
                ),
                SearchRegistry.Entry("device-spoof-hide-tz", R.string.XgDeviceSpoofHideTz, TOGGLE_HIDE_TZ,
                    visible = { XgConfig.DEVICE_SPOOF.value },
                ),
                SearchRegistry.Entry("device-spoof-hide-installer", R.string.XgDeviceSpoofHideInstaller, TOGGLE_HIDE_INSTALLER,
                    visible = { XgConfig.DEVICE_SPOOF.value },
                ),
                SearchRegistry.Entry("device-spoof-toggle", R.string.XgDeviceSpoof, TOGGLE_SPOOF),
                SearchRegistry.Entry("device-spoof-preset", R.string.XgDeviceSpoofPreset, BUTTON_PRESET),
                SearchRegistry.Entry("device-spoof-app", R.string.XgDeviceSpoofApp, BUTTON_APP),
            ),
        )
    }
}
