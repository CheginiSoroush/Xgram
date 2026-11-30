package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.security.GhostHelper
import com.xgram.helpers.XgUtils
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class GhostModeSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgGhostMode)

    private val ghostGroup = ExpandableBoolGroup(
        LocaleController.getString(R.string.XgGhostFeatures),
        listOf(
            ExpandableBoolGroup.Option(R.string.XgGhostHideRead, XgConfig.GHOST_HIDE_READ, TOGGLE_HIDE_READ),
            ExpandableBoolGroup.Option(R.string.XgGhostHideVoiceRead, XgConfig.GHOST_HIDE_VOICE_READ, TOGGLE_HIDE_VOICE_READ),
            ExpandableBoolGroup.Option(R.string.XgGhostHideStoryRead, XgConfig.GHOST_HIDE_STORY_READ, TOGGLE_HIDE_STORY_READ),
            ExpandableBoolGroup.Option(R.string.XgGhostHidePostViews, XgConfig.GHOST_HIDE_POST_VIEWS, TOGGLE_HIDE_POST_VIEWS),
            ExpandableBoolGroup.Option(R.string.XgGhostHideTyping, XgConfig.GHOST_HIDE_TYPING, TOGGLE_HIDE_TYPING),
        ),
        sectionId = SECTION_GHOST_MODE,
    ).apply { expanded = true }

    // xgram: global ghost per chat type; per-chat overrides ignore these
    private val scopeGroup = ExpandableBoolGroup(
        LocaleController.getString(R.string.XgGhostScope),
        listOf(
            ExpandableBoolGroup.Option(R.string.XgGhostScopeUsers, XgConfig.GHOST_SCOPE_USERS),
            ExpandableBoolGroup.Option(R.string.XgGhostScopeGroups, XgConfig.GHOST_SCOPE_GROUPS),
            ExpandableBoolGroup.Option(R.string.XgGhostScopeChannels, XgConfig.GHOST_SCOPE_CHANNELS),
        ),
    )

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            UItem.asCheck(TOGGLE_MASTER, LocaleController.getString(R.string.XgGhostModeMaster))
                .setChecked(GhostHelper.isGhostActive())
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgGhostModeInfo)))
        val masterOn = GhostHelper.isGhostActive()
        ghostGroup.enabled = masterOn
        scopeGroup.enabled = masterOn
        ghostGroup.addTo(items) {
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged)
            listView?.adapter?.update(true)
        }
        scopeGroup.addTo(items) { listView?.adapter?.update(true) }
        items.add(
            UItem.asButton(
                BUTTON_PRESENCE_MODE,
                LocaleController.getString(R.string.XgGhostPresenceMode),
                presenceModeLabel(),
            ).setEnabled(masterOn)
        )
        items.add(
            UItem.asButton(
                BUTTON_SILENT_SEND,
                LocaleController.getString(R.string.XgGhostSilentSend),
                silentSendLabel(),
            )
        )
        items.add(mkTwoLineCheckItem(TOGGLE_SCHEDULE_SEND, R.string.XgGhostScheduleSend, R.string.XgGhostScheduleSendInfo, XgConfig.GHOST_SCHEDULE_SEND.value))
        items.add(mkTwoLineCheckItem(TOGGLE_STORY_ALERT, R.string.XgGhostStoryAlert, R.string.XgGhostStoryAlertInfo, XgConfig.GHOST_STORY_ALERT.value))
        items.add(mkTwoLineCheckItem(TOGGLE_HIDE_APP_BAR_ICON, R.string.XgGhostHideAppBarIcon, R.string.XgGhostHideAppBarIconInfo, XgConfig.GHOST_HIDE_APP_BAR_ICON.value))
        items.add(mkTwoLineCheckItem(TOGGLE_LAUNCHER_SHORTCUT, R.string.XgGhostModeLauncherShortcut, R.string.XgGhostModeLauncherShortcutInfo, XgConfig.GHOST_MODE_LAUNCHER_SHORTCUT.value))
        items.add(mkSubPageButton(BUTTON_MANAGE_OVERRIDES, LocaleController.getString(R.string.XgGhostOverrides)))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgGhostOverridesHint)))
        items.add(
            UItem.asCheck(
                TOGGLE_READ_ON_SEND,
                LocaleController.getString(R.string.XgGhostReadOnSend),
            ).setChecked(XgConfig.GHOST_READ_ON_SEND.value)
        )
        items.add(mkTwoLineCheckItem(TOGGLE_MARK_READ_LOCALLY, R.string.XgGhostMarkReadLocally, R.string.XgGhostMarkReadLocallyInfo, XgConfig.GHOST_MARK_READ_LOCALLY.value))
        items.add(mkTwoLineCheckItem(TOGGLE_HIDE_SEEN_MENTIONS, R.string.XgGhostHideSeenMentions, R.string.XgGhostHideSeenMentionsInfo, XgConfig.GHOST_HIDE_SEEN_MENTIONS.value))
        items.add(UItem.asShadow(null))
    }

    private fun presenceModeLabel(): String = when (XgConfig.GHOST_PRESENCE_MODE.value) {
        XgConfig.GhostPresenceModeItem.HIDDEN -> LocaleController.getString(R.string.XgGhostPresenceModeHidden)
        XgConfig.GhostPresenceModeItem.DELAYED -> LocaleController.getString(R.string.XgGhostPresenceModeDelayed)
        else -> LocaleController.getString(R.string.XgGhostPresenceModeNormal)
    }

    private fun silentSendLabel(): String = when (XgConfig.GHOST_SILENT_SEND.value) {
        XgConfig.GhostSilentModeItem.GHOST -> LocaleController.getString(R.string.XgGhostSilentSendGhost)
        XgConfig.GhostSilentModeItem.ALWAYS -> LocaleController.getString(R.string.XgGhostSilentSendAlways)
        else -> LocaleController.getString(R.string.XgGhostSilentSendOff)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (ghostGroup.handleClick(item, view) { _ ->
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged)
            listView?.adapter?.update(true)
        }) return
        if (scopeGroup.handleClick(item, view) { _ -> listView?.adapter?.update(true) }) return
        when (item.id) {
            TOGGLE_MASTER -> {
                val new = GhostHelper.toggleGhostMode()
                setCellChecked(view, new)
                listView?.adapter?.update(true)
            }
            BUTTON_PRESENCE_MODE -> if (GhostHelper.isGhostActive()) RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgGhostPresenceModeNormal),
                    LocaleController.getString(R.string.XgGhostPresenceModeHidden),
                    LocaleController.getString(R.string.XgGhostPresenceModeDelayed),
                ),
                XgConfig.GHOST_PRESENCE_MODE.value,
            ) { which ->
                XgConfig.GHOST_PRESENCE_MODE.value = which
                GhostHelper.syncPresence(currentAccount)
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged)
                listView?.adapter?.update(true)
            }
            BUTTON_SILENT_SEND -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgGhostSilentSendOff),
                    LocaleController.getString(R.string.XgGhostSilentSendGhost),
                    LocaleController.getString(R.string.XgGhostSilentSendAlways),
                ),
                XgConfig.GHOST_SILENT_SEND.value,
            ) { which ->
                XgConfig.GHOST_SILENT_SEND.value = which
                listView?.adapter?.update(true)
            }
            TOGGLE_SCHEDULE_SEND -> {
                val new = XgConfig.GHOST_SCHEDULE_SEND.toggle()
                setCellChecked(view, new)
            }
            TOGGLE_STORY_ALERT -> {
                val new = XgConfig.GHOST_STORY_ALERT.toggle()
                setCellChecked(view, new)
            }
            BUTTON_MANAGE_OVERRIDES -> presentFragment(GhostChatOverridesSettingsActivity())
            TOGGLE_READ_ON_SEND -> {
                val new = XgConfig.GHOST_READ_ON_SEND.toggle()
                setCellChecked(view, new)
            }
            TOGGLE_MARK_READ_LOCALLY -> {
                val new = XgConfig.GHOST_MARK_READ_LOCALLY.toggle()
                setCellChecked(view, new)
            }
            TOGGLE_HIDE_SEEN_MENTIONS -> {
                val new = XgConfig.GHOST_HIDE_SEEN_MENTIONS.toggle()
                setCellChecked(view, new)
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL)
            }
            TOGGLE_HIDE_APP_BAR_ICON -> {
                val new = XgConfig.GHOST_HIDE_APP_BAR_ICON.toggle()
                setCellChecked(view, new)
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged)
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL)
            }
            TOGGLE_LAUNCHER_SHORTCUT -> {
                val new = XgConfig.GHOST_MODE_LAUNCHER_SHORTCUT.toggle()
                setCellChecked(view, new)
                parentActivity?.let { com.xgram.helpers.ShortcutHelper.sync(it) }
            }
        }
    }

    companion object {
        private val TOGGLE_MASTER = XgUtils.generateId()
        private val SECTION_GHOST_MODE = XgUtils.generateId()
        private val TOGGLE_HIDE_READ = XgUtils.generateId()
        private val TOGGLE_READ_ON_SEND = XgUtils.generateId()
        private val TOGGLE_MARK_READ_LOCALLY = XgUtils.generateId()
        private val TOGGLE_HIDE_SEEN_MENTIONS = XgUtils.generateId()
        private val TOGGLE_HIDE_VOICE_READ = XgUtils.generateId()
        private val TOGGLE_HIDE_STORY_READ = XgUtils.generateId()
        private val TOGGLE_HIDE_POST_VIEWS = XgUtils.generateId()
        private val TOGGLE_HIDE_TYPING = XgUtils.generateId()
        private val BUTTON_PRESENCE_MODE = XgUtils.generateId()
        private val TOGGLE_HIDE_APP_BAR_ICON = XgUtils.generateId()
        private val TOGGLE_LAUNCHER_SHORTCUT = XgUtils.generateId()
        private val BUTTON_MANAGE_OVERRIDES = XgUtils.generateId()
        private val BUTTON_SILENT_SEND = XgUtils.generateId()
        private val TOGGLE_STORY_ALERT = XgUtils.generateId()
        private val TOGGLE_SCHEDULE_SEND = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "ghost-mode",
            titleRes = R.string.XgGhostMode,
            iconRes = R.drawable.xgram_ghost,
            factory = ::GhostModeSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ghost-mode-master", R.string.XgGhostModeMaster, TOGGLE_MASTER),
                SearchRegistry.Entry("ghost-mode-section", R.string.XgGhostMode, SECTION_GHOST_MODE),
                SearchRegistry.Entry("ghost-hide-read", R.string.XgGhostHideRead, TOGGLE_HIDE_READ),
                SearchRegistry.Entry("ghost-read-on-send", R.string.XgGhostReadOnSend, TOGGLE_READ_ON_SEND),
                SearchRegistry.Entry("ghost-mark-read-locally", R.string.XgGhostMarkReadLocally, TOGGLE_MARK_READ_LOCALLY),
                SearchRegistry.Entry("ghost-hide-seen-mentions", R.string.XgGhostHideSeenMentions, TOGGLE_HIDE_SEEN_MENTIONS),
                SearchRegistry.Entry("ghost-hide-voice-read", R.string.XgGhostHideVoiceRead, TOGGLE_HIDE_VOICE_READ),
                SearchRegistry.Entry("ghost-hide-story-read", R.string.XgGhostHideStoryRead, TOGGLE_HIDE_STORY_READ),
                SearchRegistry.Entry("ghost-hide-post-views", R.string.XgGhostHidePostViews, TOGGLE_HIDE_POST_VIEWS),
                SearchRegistry.Entry("ghost-hide-typing", R.string.XgGhostHideTyping, TOGGLE_HIDE_TYPING),
                SearchRegistry.Entry("ghost-presence-mode", R.string.XgGhostPresenceMode, BUTTON_PRESENCE_MODE),
                SearchRegistry.Entry("ghost-auto-offline", R.string.XgGhostPresenceModeDelayed, BUTTON_PRESENCE_MODE),
                SearchRegistry.Entry("ghost-silent-send", R.string.XgGhostSilentSend, BUTTON_SILENT_SEND),
                SearchRegistry.Entry("ghost-schedule-send", R.string.XgGhostScheduleSend, TOGGLE_SCHEDULE_SEND),
                SearchRegistry.Entry("ghost-story-alert", R.string.XgGhostStoryAlert, TOGGLE_STORY_ALERT),
                SearchRegistry.Entry("ghost-hide-app-bar-icon", R.string.XgGhostHideAppBarIcon, TOGGLE_HIDE_APP_BAR_ICON),
                SearchRegistry.Entry("ghost-launcher-shortcut", R.string.XgGhostModeLauncherShortcut, TOGGLE_LAUNCHER_SHORTCUT),
                SearchRegistry.Entry("ghost-chat-overrides", R.string.XgGhostOverrides, BUTTON_MANAGE_OVERRIDES),
            ),
        )
    }
}
