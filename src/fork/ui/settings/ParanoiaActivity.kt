package com.xgram.ui.settings

import android.content.Context
import android.os.Bundle
import android.view.View
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ShortcutHelper
import com.xgram.helpers.security.ParanoiaHelper
import com.xgram.ui.showInputDialog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.GroupCreateActivity
import org.telegram.ui.Stories.recorder.ButtonWithCounterView

class ParanoiaActivity : SettingsPageActivity() {
    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgParanoiaMode)

    override fun createView(context: Context): View {
        val view = super.createView(context)
        attachStickyButton(view, buildEnableButton(context))
        return view
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgParanoiaModeInfo)))

        val count = ParanoiaHelper.getHidden(currentAccount).size
        val whitelist = ParanoiaHelper.whitelist
        items.add(
            UItem.asButton(
                SET_CODE,
                R.drawable.xgram_exit_code,
                LocaleController.getString(
                    if (ParanoiaHelper.hasExitCode()) R.string.XgParanoiaExitCodeChange
                    else R.string.XgParanoiaExitCodeSet
                )
            )
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgParanoiaExitCodeInfo)))

        items.add(
            UItem.asCheck(
                TOGGLE_WHITELIST,
                LocaleController.getString(R.string.XgParanoiaWhitelist)
            ).setChecked(whitelist)
        )
        items.add(
            UItem.asButton(
                SELECT_CHATS,
                R.drawable.xgram_hidden_chats,
                LocaleController.getString(
                    if (whitelist) R.string.XgParanoiaSelectWhitelist
                    else R.string.XgParanoiaSelect
                ),
                LocaleController.formatString(R.string.XgParanoiaCount, count)
            )
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgParanoiaSelectInfo)))

        items.add(mkTwoLineCheckItem(TOGGLE_LAUNCHER_SHORTCUT, R.string.XgParanoiaLauncherShortcut, R.string.XgParanoiaLauncherShortcutInfo, ParanoiaHelper.launcherShortcut))

        items.add(
            UItem.asCheck(
                TOGGLE_HIDE_OTHER_ACCOUNTS,
                LocaleController.getString(R.string.XgParanoiaHideOtherAccounts)
            ).setChecked(ParanoiaHelper.hideOtherAccounts)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_HIDE_FOLDERS,
                LocaleController.getString(R.string.XgParanoiaHideFolders)
            ).setChecked(ParanoiaHelper.hideFolders)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_HIDE_MY_STORIES,
                LocaleController.getString(R.string.XgParanoiaHideMyStories)
            ).setChecked(ParanoiaHelper.hideMyStories)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_HIDE_STARS,
                LocaleController.getString(R.string.XgParanoiaHideStars)
            ).setChecked(ParanoiaHelper.hideStars)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_HIDE_GRAM,
                LocaleController.getString(R.string.XgParanoiaHideGram)
            ).setChecked(ParanoiaHelper.hideGram)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_DISABLE_NOTIFICATIONS,
                LocaleController.getString(R.string.XgParanoiaDisableNotifications)
            ).setChecked(ParanoiaHelper.disableNotifications)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_HIDE_SETTINGS,
                LocaleController.getString(R.string.XgHideXgramSettings)
            ).setChecked(ParanoiaHelper.hideSettings)
        )
        items.add(mkTwoLineCheckItem(TOGGLE_DISGUISE, R.string.XgParanoiaDisguise, R.string.XgParanoiaDisguiseInfo, ParanoiaHelper.disguiseIcon))
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            SELECT_CHATS -> openPicker()
            SET_CODE -> showCodeDialog()
            TOGGLE_WHITELIST -> {
                toggleCheck(view, ParanoiaHelper.whitelist) { ParanoiaHelper.whitelist = it }
                listView.adapter.update(true)
            }

            TOGGLE_LAUNCHER_SHORTCUT -> {
                if (!ParanoiaHelper.launcherShortcut && !ParanoiaHelper.canUseLauncherShortcut()) {
                    BulletinFactory.of(this)
                        .createErrorBulletin(LocaleController.getString(R.string.XgParanoiaNeedSetup))
                        .show()
                    return
                }
                toggleCheck(view, ParanoiaHelper.launcherShortcut) { ParanoiaHelper.launcherShortcut = it }
                syncShortcut()
            }

            TOGGLE_DISGUISE -> toggleCheck(view, ParanoiaHelper.disguiseIcon) { ParanoiaHelper.disguiseIcon = it }
            TOGGLE_HIDE_OTHER_ACCOUNTS -> toggleCheck(view, ParanoiaHelper.hideOtherAccounts) { ParanoiaHelper.hideOtherAccounts = it }
            TOGGLE_HIDE_FOLDERS -> toggleCheck(view, ParanoiaHelper.hideFolders) { ParanoiaHelper.hideFolders = it }
            TOGGLE_HIDE_MY_STORIES -> toggleCheck(view, ParanoiaHelper.hideMyStories) { ParanoiaHelper.hideMyStories = it }
            TOGGLE_HIDE_STARS -> toggleCheck(view, ParanoiaHelper.hideStars) { ParanoiaHelper.hideStars = it }
            TOGGLE_HIDE_GRAM -> toggleCheck(view, ParanoiaHelper.hideGram) { ParanoiaHelper.hideGram = it }
            TOGGLE_DISABLE_NOTIFICATIONS -> toggleCheck(view, ParanoiaHelper.disableNotifications) { ParanoiaHelper.disableNotifications = it }
            TOGGLE_HIDE_SETTINGS -> toggleCheck(view, ParanoiaHelper.hideSettings) { ParanoiaHelper.hideSettings = it }
        }
    }

    private fun syncShortcut() {
        parentActivity?.let { ShortcutHelper.sync(it) }
    }

    private inline fun toggleCheck(view: View, current: Boolean, set: (Boolean) -> Unit) {
        val new = !current
        set(new)
        setCellChecked(view, new)
    }

    private fun buildEnableButton(ctx: Context): View =
        ButtonWithCounterView(ctx, true, resourceProvider).setRound().apply {
            setText(LocaleController.getString(R.string.XgParanoiaEnable), false)
            setOnClickListener { tryEnableParanoia() }
        }

    private fun openPicker() {
        val args = Bundle().apply {
            putBoolean("isNeverShare", true)
            putInt("chatAddType", 2)
            putBoolean("xg_allowChannels", true)
        }
        val fragment = GroupCreateActivity(args)
        fragment.select(ArrayList(ParanoiaHelper.getHidden(currentAccount)), false, false)
        fragment.setDelegate { _, _, ids ->
            ParanoiaHelper.setHidden(currentAccount, ids)
            listView.adapter.update(true)
            syncShortcut()
        }
        presentFragment(fragment)
    }

    private fun showCodeDialog() {
        showInputDialog(
            fragment = this,
            title = LocaleController.getString(R.string.XgParanoiaExitCode),
            hint = LocaleController.getString(R.string.XgParanoiaExitCodeHint),
        ) { code ->
            if (code.isEmpty()) {
                BulletinFactory.of(this)
                    .createErrorBulletin(LocaleController.getString(R.string.XgParanoiaExitCodeEmpty))
                    .show()
                return@showInputDialog false
            }
            ParanoiaHelper.setExitCode(code)
            listView.adapter.update(true)
            syncShortcut()
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.XgParanoiaExitCodeSaved))
                .show()
            true
        }
    }

    private fun tryEnableParanoia() {
        if (!ParanoiaHelper.hasExitCode() || ParanoiaHelper.getHidden(currentAccount).isEmpty()) {
            BulletinFactory.of(this)
                .createErrorBulletin(LocaleController.getString(R.string.XgParanoiaNeedSetup))
                .show()
            return
        }
        val ctx = parentActivity ?: return
        val dialog = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(LocaleController.getString(R.string.XgParanoiaEnable))
            .setMessage(LocaleController.getString(R.string.XgParanoiaEnableConfirm))
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .setPositiveButton(LocaleController.getString(R.string.XgParanoiaEnable)) { _, _ ->
                ParanoiaHelper.enableParanoia(this)
            }
            .create()
        showDialog(dialog)
    }

    companion object {
        private val SELECT_CHATS = XgUtils.generateId()
        private val SET_CODE = XgUtils.generateId()
        private val TOGGLE_WHITELIST = XgUtils.generateId()
        private val TOGGLE_LAUNCHER_SHORTCUT = XgUtils.generateId()
        private val TOGGLE_DISGUISE = XgUtils.generateId()
        private val TOGGLE_HIDE_OTHER_ACCOUNTS = XgUtils.generateId()
        private val TOGGLE_HIDE_FOLDERS = XgUtils.generateId()
        private val TOGGLE_HIDE_MY_STORIES = XgUtils.generateId()
        private val TOGGLE_HIDE_STARS = XgUtils.generateId()
        private val TOGGLE_HIDE_GRAM = XgUtils.generateId()
        private val TOGGLE_DISABLE_NOTIFICATIONS = XgUtils.generateId()
        private val TOGGLE_HIDE_SETTINGS = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "paranoia",
            titleRes = R.string.XgParanoiaMode,
            iconRes = R.drawable.xgram_paranoia,
            factory = ::ParanoiaActivity,
            entries = listOf(
                SearchRegistry.Entry("paranoia-hide-stars", R.string.XgParanoiaHideStars, TOGGLE_HIDE_STARS),
                SearchRegistry.Entry("paranoia-hide-gram", R.string.XgParanoiaHideGram, TOGGLE_HIDE_GRAM),
                SearchRegistry.Entry("paranoia-hide-settings", R.string.XgHideXgramSettings, TOGGLE_HIDE_SETTINGS),
                SearchRegistry.Entry("paranoia-whitelist", R.string.XgParanoiaWhitelist, TOGGLE_WHITELIST),
                SearchRegistry.Entry("paranoia-launcher-shortcut", R.string.XgParanoiaLauncherShortcut, TOGGLE_LAUNCHER_SHORTCUT),
                SearchRegistry.Entry("paranoia-disguise", R.string.XgParanoiaDisguise, TOGGLE_DISGUISE),
                SearchRegistry.Entry("paranoia-hide-other-accounts", R.string.XgParanoiaHideOtherAccounts, TOGGLE_HIDE_OTHER_ACCOUNTS),
                SearchRegistry.Entry("paranoia-hide-folders", R.string.XgParanoiaHideFolders, TOGGLE_HIDE_FOLDERS),
                SearchRegistry.Entry("paranoia-hide-my-stories", R.string.XgParanoiaHideMyStories, TOGGLE_HIDE_MY_STORIES),
                SearchRegistry.Entry("paranoia-disable-notifications", R.string.XgParanoiaDisableNotifications, TOGGLE_DISABLE_NOTIFICATIONS),
            ),
        )
    }
}
