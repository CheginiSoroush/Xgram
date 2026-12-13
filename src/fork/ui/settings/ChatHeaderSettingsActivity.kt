package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class ChatHeaderSettingsActivity : SettingsPageActivity() {

    private var previewCell: ChatHeaderPreviewCell? = null

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgChatHeaderSettings)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val ctx = context ?: return
        if (previewCell == null) {
            previewCell = ChatHeaderPreviewCell(ctx, this)
        }
        items.add(UItem.asCustom(previewCell))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgChatHeaderSettingsInfo)))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgChatHeaderSettings)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_HIDE_CHAT_AVATAR,
                R.string.XgHideChatAvatar,
                R.string.XgHideChatAvatarInfo,
                XgConfig.HIDE_CHAT_AVATAR.value,
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_IOS_CHAT_HEADER,
                R.string.XgIosChatHeader,
                R.string.XgIosChatHeaderInfo,
                XgConfig.IOS_CHAT_HEADER.value,
            )
        )
        if (XgUtils.centerChatTitle()) {
            if (XgUtils.compactChatPill() && !XgUtils.hideChatAvatar()) {
                items.add(
                    mkTwoLineCheckItem(
                        TOGGLE_IOS_CHAT_HEADER_AVATAR_SLOT,
                        R.string.XgIosChatHeaderAvatarSlot,
                        R.string.XgIosChatHeaderAvatarSlotInfo,
                        XgConfig.IOS_CHAT_HEADER_AVATAR_SLOT.value,
                    )
                )
                if (XgConfig.IOS_CHAT_HEADER_AVATAR_SLOT.value) {
                    items.add(
                        mkTwoLineCheckItem(
                            TOGGLE_IOS_CHAT_HEADER_AVATAR_SWAP,
                            R.string.XgIosChatHeaderAvatarSwap,
                            R.string.XgIosChatHeaderAvatarSwapInfo,
                            XgConfig.IOS_CHAT_HEADER_AVATAR_SWAP.value,
                        )
                    )
                } else {
                    items.add(
                        mkTwoLineCheckItem(
                            TOGGLE_IOS_CHAT_HEADER_AVATAR_STATIC,
                            R.string.XgIosChatHeaderAvatarStatic,
                            R.string.XgIosChatHeaderAvatarStaticInfo,
                            XgConfig.IOS_CHAT_HEADER_AVATAR_STATIC.value,
                        )
                    )
                }
            }
            if (!XgConfig.HIDE_CHAT_AVATAR.value && (!XgConfig.IOS_CHAT_HEADER.value ||
                (!XgConfig.IOS_CHAT_HEADER_AVATAR_SLOT.value && !XgConfig.IOS_CHAT_HEADER_AVATAR_STATIC.value))
            ) {
                items.add(
                    UItem.asCheck(
                        TOGGLE_CENTER_TITLE_RIGHT_AVATAR,
                        LocaleController.getString(R.string.XgCenterTitleRightAvatar),
                    ).setChecked(XgConfig.CENTER_TITLE_RIGHT_AVATAR.value)
                )
            }
        }
        if (!XgConfig.NON_ISLAND_CHAT_ELEMENTS.value) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_CHAT_HEADER_NO_PILL,
                    R.string.XgChatHeaderNoPill,
                    R.string.XgChatHeaderNoPillInfo,
                    XgConfig.CHAT_HEADER_NO_PILL.value,
                )
            )
        }
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_HIDE_ACTION_BAR_STATUS,
                R.string.XgHideActionBarStatus,
                R.string.XgHideActionBarStatusInfo,
                XgConfig.HIDE_ACTION_BAR_STATUS.value,
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgTitleText)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_CHAT_TITLE_MARQUEE,
                R.string.XgChatTitleMarquee,
                R.string.XgChatTitleMarqueeInfo,
                XgConfig.CHAT_TITLE_MARQUEE.value,
                experimental = true,
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgFoldersUnreadCounter)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON,
                R.string.XgUnreadBadgeOnBackButton,
                R.string.XgUnreadBadgeOnBackButtonInfo,
                XgConfig.UNREAD_BADGE_ON_BACK_BUTTON.value,
            )
        )
        if (XgConfig.UNREAD_BADGE_ON_BACK_BUTTON.value) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON_IOS,
                    R.string.XgUnreadBadgeOnBackButtonIos,
                    0,
                    XgConfig.UNREAD_BADGE_ON_BACK_BUTTON_IOS.value,
                )
            )
        }
        items.add(UItem.asShadow(null))


    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            TOGGLE_HIDE_CHAT_AVATAR -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.HIDE_CHAT_AVATAR.toggle()
                refreshAll()
            }

            TOGGLE_IOS_CHAT_HEADER -> {
                val enabled = XgConfig.IOS_CHAT_HEADER.toggle()
                if (enabled) XgConfig.CENTER_TITLE_CHATS.value = true
                (view as? NotificationsCheckCell)?.isChecked = enabled
                refreshAll()
            }

            TOGGLE_IOS_CHAT_HEADER_AVATAR_SLOT -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.IOS_CHAT_HEADER_AVATAR_SLOT.toggle()
                refreshAll()
            }

            TOGGLE_IOS_CHAT_HEADER_AVATAR_STATIC -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.IOS_CHAT_HEADER_AVATAR_STATIC.toggle()
                refreshAll()
            }

            TOGGLE_IOS_CHAT_HEADER_AVATAR_SWAP -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.IOS_CHAT_HEADER_AVATAR_SWAP.toggle()
                refreshAll()
            }

            TOGGLE_CENTER_TITLE_RIGHT_AVATAR -> {
                (view as? TextCheckCell)?.isChecked = XgConfig.CENTER_TITLE_RIGHT_AVATAR.toggle()
                refreshAll()
            }

            TOGGLE_CHAT_HEADER_NO_PILL -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.CHAT_HEADER_NO_PILL.toggle()
                refreshAll()
            }

            TOGGLE_HIDE_ACTION_BAR_STATUS -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.HIDE_ACTION_BAR_STATUS.toggle()
                refreshAll()
            }

            TOGGLE_CHAT_TITLE_MARQUEE -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.CHAT_TITLE_MARQUEE.toggle()
                refreshAll()
            }

            TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.UNREAD_BADGE_ON_BACK_BUTTON.toggle()
                refreshAll()
            }

            TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON_IOS -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.UNREAD_BADGE_ON_BACK_BUTTON_IOS.toggle()
                refreshAll()
            }
        }
    }

    private fun refreshAll() {
        previewCell?.refresh()
        listView.adapter.update(true)
    }

    companion object {
        private val TOGGLE_CENTER_TITLE_RIGHT_AVATAR = XgUtils.generateId()
        private val TOGGLE_HIDE_CHAT_AVATAR = XgUtils.generateId()
        private val TOGGLE_IOS_CHAT_HEADER = XgUtils.generateId()
        private val TOGGLE_IOS_CHAT_HEADER_AVATAR_SLOT = XgUtils.generateId()
        private val TOGGLE_IOS_CHAT_HEADER_AVATAR_SWAP = XgUtils.generateId()
        private val TOGGLE_IOS_CHAT_HEADER_AVATAR_STATIC = XgUtils.generateId()
        private val TOGGLE_CHAT_HEADER_NO_PILL = XgUtils.generateId()
        private val TOGGLE_HIDE_ACTION_BAR_STATUS = XgUtils.generateId()
        private val TOGGLE_CHAT_TITLE_MARQUEE = XgUtils.generateId()
        private val TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON = XgUtils.generateId()
        private val TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON_IOS = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "chat-header",
            titleRes = R.string.XgChatHeaderSettings,
            iconRes = R.drawable.xgram_chat_header,
            factory = ::ChatHeaderSettingsActivity,
            entries = listOf(
                // xgram: slugs kept verbatim from AppearanceSettingsActivity so old deeplinks keep resolving
                SearchRegistry.Entry("hide-chat-avatar", R.string.XgHideChatAvatar, TOGGLE_HIDE_CHAT_AVATAR),
                SearchRegistry.Entry("center-title-right-avatar", R.string.XgCenterTitleRightAvatar, TOGGLE_CENTER_TITLE_RIGHT_AVATAR),
                SearchRegistry.Entry("ios-chat-header", R.string.XgIosChatHeader, TOGGLE_IOS_CHAT_HEADER),
                SearchRegistry.Entry("ios-chat-header-avatar-slot", R.string.XgIosChatHeaderAvatarSlot, TOGGLE_IOS_CHAT_HEADER_AVATAR_SLOT),
                SearchRegistry.Entry("ios-chat-header-avatar-swap", R.string.XgIosChatHeaderAvatarSwap, TOGGLE_IOS_CHAT_HEADER_AVATAR_SWAP),
                SearchRegistry.Entry("ios-chat-header-avatar-static", R.string.XgIosChatHeaderAvatarStatic, TOGGLE_IOS_CHAT_HEADER_AVATAR_STATIC),
                SearchRegistry.Entry("chat-header-no-pill", R.string.XgChatHeaderNoPill, TOGGLE_CHAT_HEADER_NO_PILL),
                SearchRegistry.Entry("chat-title-marquee", R.string.XgChatTitleMarquee, TOGGLE_CHAT_TITLE_MARQUEE),
                SearchRegistry.Entry("unread-badge-on-back-button", R.string.XgUnreadBadgeOnBackButton, TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON),
                SearchRegistry.Entry("unread-badge-on-back-button-ios", R.string.XgUnreadBadgeOnBackButtonIos, TOGGLE_UNREAD_BADGE_ON_BACK_BUTTON_IOS),
            ),
        )
    }
}
