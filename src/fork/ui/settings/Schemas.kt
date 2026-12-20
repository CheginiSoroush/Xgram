package com.xgram.ui.settings

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.core.content.edit
import com.xgram.XgConfig
import com.xgram.XgHooks
import com.xgram.helpers.XgUtils
import com.xgram.helpers.account.export.AccountTakeoutHelper
import com.xgram.helpers.icons.IconPackHelper
import com.xgram.helpers.pillstack.ExchangeRates
import com.xgram.ui.settings.fonts.FontsSettingsActivity
import com.xgram.helpers.LocalPremiumHelper
import com.xgram.helpers.ProxyVpnHelper
import com.xgram.helpers.proxy.CensorshipHelper
import com.xgram.helpers.proxy.V2RayHelper
import com.xgram.helpers.proxy.ProxyRotationHelper
import com.xgram.helpers.push.UnifiedPushHelper
import com.xgram.helpers.UrlCleanerHelper
import com.xgram.helpers.security.BiometricHelper
import com.xgram.helpers.security.ParanoiaHelper
import com.xgram.helpers.security.PasscodeHelper
import com.xgram.helpers.security.SystemAccountHelper
import com.xgram.helpers.chat.BlockedMessagesHelper
import com.xgram.helpers.chat.DoubleTapAction
import com.xgram.helpers.chat.DoubleTapActionHelper
import com.xgram.helpers.chat.DoubleTapContext
import com.xgram.helpers.chat.SideButtonAction
import com.xgram.helpers.profile.LocalNameHelper
import com.xgram.helpers.ShortcutHelper
import com.xgram.helpers.chat.WebPreviewHelper
import com.xgram.helpers.dialogs.DialogPreviewHelper
import com.xgram.helpers.dialogs.DialogsFabHelper
import com.xgram.helpers.dialogs.DrawerHelper
import com.xgram.helpers.dialogs.FolderHelper
import com.xgram.helpers.dialogs.MainTabsHelper
import com.xgram.helpers.dialogs.UnreadFirstHelper
import com.xgram.helpers.dialogs.RecentChatsHelper
import com.xgram.helpers.maps.MapsHelper
import com.xgram.ui.BookmarksManagerActivity
import com.xgram.ui.showInputDialog
import com.xgram.ui.spoof.DeviceSpoofSettingsActivity
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.Utilities
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.utils.twidget.WidgetMedia
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextDetailSettingsCell
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.HintsController
import org.telegram.ui.Components.UItem
import org.telegram.ui.GroupCreateActivity
import org.telegram.ui.ProxyListActivity

object Schemas {
    // xgram: pre-schema deeplink slugs (tg://xgramSettings/<slug>) that must keep resolving
    val LEGACY_ENTRY_SLUGS: Map<String, List<String>> = mapOf(
        "always-show-downloads" to listOf("hide-downloads-button"),
        "allow-screenshots" to listOf("disable-flag-secure"),
        "anticensor-ws-tunnel" to listOf("ws-tunnel"),
        "blocked-messages-hide-replies" to listOf("blocked-messages-replies"),
        "chat-presence-dots" to listOf("chat-online-dots"),
        "confirm-before-sending" to listOf("confirm-send-sticker", "confirm-send-gif"),
        "disable-call-proximity" to listOf("call-proximity"),
        "dialogs-fab-hide-on-scroll" to listOf("dialogs-fab-offset-for-bottom-bar"),
        "hide-bottom-bar-non-joined" to listOf("hide-join-bar"),
        "hide-reactions-entry" to listOf("hide-reaction-entry"),
        "mention-separator-for-bots" to listOf("mention-separator-bots"),
        "presence-color-dots" to listOf("online-dots"),
        "recent-chats-enabled" to listOf("recent-chats-open", "recent-chats-toggle"),
        "save-read-time" to listOf("save-last-seen"),
        "strip-tracking-params-on-paste" to listOf("strip-tracking-params-paste"),
        "hide-archive-from-chat-list" to listOf("hide-archive"),
        "dialogs-title-text" to listOf("title-text"),
        "dialogs-title-text-override-archive" to listOf("title-text-override-archive"),
        "chat-remember-all-replies" to listOf("forward-pro", "forward-pro-replace"),
        "force-no-vibration" to listOf("mask-server-app-name"),
        "bottom-tabs-open" to listOf("dialogs-bottom-tabs-open"),
        "snowflakes" to listOf("chat-snowflakes", "action-bar-snowflakes"),
        "unlimited-pinned-chats" to listOf("unlimited-pinned-chats-count"),
        "bottom-tabs-style" to listOf("bottom-tabs-v2", "m3-bottom-tabs", "ios-bottom-bar", "ios-bottom-navigation-bar"),
        "ios-chats-tab-returns-to-first-folder" to listOf("ios-chats-tab-first-folder"),
        "bottom-tabs-hide-compact-mode" to listOf("compact-mode"),
        "bottom-tabs-show-titles" to listOf("show-tab-titles"),
        "bottom-tabs-search-separate" to listOf("separate-search-tab"),
        "bottom-tabs-reset" to listOf("customize-bottom-tabs"),
        "fab-main-action" to listOf("dialogs-fab-main-action"),
        "fab-secondary-action" to listOf("dialogs-fab-secondary-action"),
        "unified-avatar-radius" to listOf("unified-corner-radius"),
        "optimized-attachment-menu" to listOf("lightweight-attachment-animation"),
        "center-titles" to listOf("center-title-chats", "center-title-dialogs", "center-title-pages"),
        "non-island-ui" to listOf("non-island-folders-bar", "non-island-shared-media-tabs", "non-island-global-search", "non-island-chat-elements", "hide-fade-view", "disable-profile-avatar-blur"),
        "hide-stories" to listOf("hide-story-avatars", "disable-overscroll-story", "hide-repost-to-story", "hide-profile-story-button", "hide-profile-stories-tab", "hide-profile-menu-archived-stories"),
        "hide-profile" to listOf("hide-stars-rating", "hide-verification-badge", "hide-profile-colorful-background", "hide-gifts-around-avatar", "hide-profile-icons", "hide-profile-live-actions-button"),
        "hide-gifts" to listOf("hide-profile-gifts-tab", "hide-profile-gift-button", "hide-profile-menu-send-gift", "hide-gift-button-input", "hide-gift-cards-in-chat", "hide-gift-auctions-hint", "hide-giveaways"),
        "hide-premium" to listOf("hide-premium-badge", "hide-collectible-status", "hide-attach-premium-badges", "hide-emoji-premium-upsell", "hide-caption-limit-upsell", "hide-paid-reaction-upsell"),
        "hide-interface" to listOf("hide-trending-stickers", "hide-group-sticker-pack", "hide-hashtag-suggestions", "hide-rich-editor-button"),
        "hide-channels" to listOf("hide-similar-channels-tab", "hide-channel-recommendations", "hide-channel-share-button", "hide-psa-promo-chat"),
        "allow-forward-restricted" to listOf("restricted-content", "allow-copy-restricted"),
        "customize-messages" to listOf("hide-reply-background", "disable-reply-custom-colors", "hide-reply-background-emoji"),
    )

    val LEGACY_PAGE_SLUGS: Map<String, List<String>> = mapOf(
        "bottom-tabs" to listOf("ios-bottom-tabs-open", "material3-bottom-tabs-open"),
        "chats-messages" to listOf("chats", "behavior", "messages", "messages-open"),
        "home" to listOf("main-screen", "side-menu", "menus", "recent-chats"),
        "privacy-freedom" to listOf("tos", "stalker-pack", "anti-censorship", "privacy-security"),
        "profile-accounts" to listOf("user-profile"),
    )

    private val DOWNLOAD_DIRECTORIES = listOf("Xgram", "Telegram")

    val CHATS = schema("chats-messages", R.string.XgChatsAndMessages, R.drawable.xgram_message_menu) {
        section(R.string.XgMessageInput) {
            custom(
                "formatting-popup", R.string.XgFormattingPopup,
                build = { page, id ->
                    page.splitCheck(id, R.string.XgFormattingPopup, R.string.XgFormattingPopupInfo, XgConfig.FORMATTING_POPUP.value)
                },
                clickAt = { page, view, x ->
                    val isSwitch = if (LocaleController.isRTL) x < AndroidUtilities.dp(76f) else x > view.measuredWidth - AndroidUtilities.dp(76f)
                    if (isSwitch) {
                        val new = XgConfig.FORMATTING_POPUP.toggle()
                        (view as? NotificationsCheckCell)?.isChecked = new
                    } else {
                        page.presentFragment(FormattingPopupActivity())
                    }
                },
            )
            slider(XgConfig.CHAT_INPUT_MAX_LINES, R.string.XgChatInputMaxLines, 5f, 15f)
            toggle(XgConfig.CALCULATOR, R.string.XgCalculator, R.string.XgCalculatorInfo)
            toggle(XgConfig.INLINE_RESULTS, R.string.XgInlineResults, R.string.XgInlineResultsInfo)
            toggle(XgConfig.INLINE_MATH_RESULT, R.string.XgInlineMath, visible = { XgConfig.INLINE_RESULTS.value })
            toggle(XgConfig.INLINE_CURRENCY_RATES, R.string.XgInlineCurrency, visible = { XgConfig.INLINE_RESULTS.value })
            toggle(XgConfig.INLINE_UNIT_CONVERSION, R.string.XgInlineUnits, visible = { XgConfig.INLINE_RESULTS.value })
            toggle(XgConfig.INLINE_DIGIT_GROUPING, R.string.XgInlineDigitGrouping, visible = { XgConfig.INLINE_RESULTS.value })
            toggle(XgConfig.INLINE_TIME_ZONES, R.string.XgInlineTimeZones, visible = { XgConfig.INLINE_RESULTS.value })
            choice(
                XgConfig.INLINE_ANGLE_UNIT, R.string.XgInlineAngleUnit,
                options = listOf(R.string.XgInlineAngleUnitDegrees, R.string.XgInlineAngleUnitRadians),
                visible = { XgConfig.INLINE_RESULTS.value },
            )
            choice(
                XgConfig.INLINE_MEASURE_SYSTEM, R.string.XgInlineMeasureSystem,
                options = listOf(R.string.XgInlineMeasureSystemAuto, R.string.XgInlineMeasureSystemMetric, R.string.XgInlineMeasureSystemImperial),
                visible = { XgConfig.INLINE_RESULTS.value },
            )
            custom(
                "inline-target-currency", R.string.XgInlineTargetCurrency,
                visible = { XgConfig.INLINE_RESULTS.value },
                build = { _, id ->
                    val current = XgConfig.INLINE_TARGET_CURRENCY.value
                    UItem.asButton(
                        id,
                        LocaleController.getString(R.string.XgInlineTargetCurrency),
                        if (current.isEmpty()) LocaleController.getString(R.string.XgInlineTargetCurrencyAuto) else current,
                    )
                },
                click = { page, view ->
                    val codes = ExchangeRates.allSupportedCodes() + "XTR"
                    val current = XgConfig.INLINE_TARGET_CURRENCY.value
                    val options = listOf(LocaleController.getString(R.string.XgInlineTargetCurrencyAuto)) + codes
                    val selected = if (current.isEmpty()) 0 else codes.indexOf(current) + 1
                    RadioItemOptions.show(
                        page, view,
                        options,
                        selected.coerceAtLeast(0),
                    ) { which ->
                        XgConfig.INLINE_TARGET_CURRENCY.value = if (which == 0) "" else codes[which - 1]
                        page.refresh()
                    }
                },
            )
            toggle(XgConfig.HIDE_KEYBOARD_ON_SCROLL, R.string.XgHideKeyboardOnScroll)
            toggle(XgConfig.QUICK_ADMIN_SHORTCUTS, R.string.XgAdminShortcuts, R.string.XgAdminShortcutsInfo)
            toggle(XgConfig.KEEP_KEYBOARD_WHILE_TYPING, R.string.XgKeepKeyboardWhileTyping, R.string.XgKeepKeyboardWhileTypingInfo)
            toggle(XgConfig.DISABLE_BOT_DRAFT_TOP, R.string.XgDisableBotDraftTop)
            toggle(XgConfig.DISABLE_LINK_PREVIEWS, R.string.XgDisableLinkPreviews, R.string.XgDisableLinkPreviewsInfo)
            toggle(XgConfig.KEEP_CAPTIONS_WITH_PHOTOS, R.string.XgKeepCaptionsWithPhotos, R.string.XgKeepCaptionsWithPhotosInfo)
            toggle(XgConfig.NORMAL_PASTE, R.string.XgNormalPaste, R.string.XgNormalPasteInfo)
            toggle(XgConfig.MENTION_BY_ID, R.string.XgMentionById, R.string.XgMentionByIdInfo)
            toggle(XgConfig.TEXT_DIRECTION, R.string.XgTextDirection, R.string.XgTextDirectionInfo)
        }
        section(R.string.XgMenus) {
            link(R.string.XgChatMenuOrder, R.drawable.xgram_options_menu, slug = "chat-menu-order") { ChatMenuOrderActivity() }
            link(R.string.XgMessageMenuOrder, R.drawable.xgram_message_menu, slug = "message-menu-order") { MessageMenuOrderActivity() }
        }
        section(R.string.XgChatNavigation) {
            toggle(XgConfig.DISABLE_PULL_TO_NEXT, R.string.XgDisablePullToNext)
            toggle(XgConfig.CHAT_ALWAYS_SHOW_DOWN, R.string.XgChatAlwaysShowDown, R.string.XgChatAlwaysShowDownInfo)
            toggle(XgConfig.PINNED_JUMP_RETURN, R.string.XgPinnedJumpReturn, R.string.XgPinnedJumpReturnInfo)
            toggle(XgConfig.CHAT_TWO_FINGER_SELECT, R.string.XgChatTwoFingerSelect, R.string.XgChatTwoFingerSelectInfo)
            toggle(XgConfig.SELECTION_BOTTOM_NO_QUOTE, R.string.XgSelectionBottomNoQuote, R.string.XgSelectionBottomNoQuoteInfo)
            toggle(XgConfig.SHORTER_SWIPE_GESTURES, R.string.XgShorterSwipeGestures, R.string.XgShorterSwipeGesturesInfo)
            link(R.string.XgSwipeActions, R.drawable.xgram_arrow_left_right, slug = "swipe-actions-open") { SwipeActionsSettingsActivity() }
            toggle(XgConfig.KEEP_CHATS_IN_STACK, R.string.XgKeepChatsInStack, R.string.XgKeepChatsInStackInfo)
            toggle(XgConfig.DISABLE_INTRO_STICKER, R.string.XgDisableIntroSticker, R.string.XgDisableIntroStickerInfo)
            toggle(XgConfig.HIDE_TRANSLATE_BAR, R.string.XgHideTranslateBar, R.string.XgHideTranslateBarInfo)
        }
        section(R.string.XgMentionsAndSearch) {
            toggle(XgConfig.HIDE_POPULAR_APPS, R.string.XgHidePopularApps, R.string.XgHidePopularAppsInfo)
            custom(
                "mention-separator", R.string.XgMentionSeparator,
                build = { _, id ->
                    UItem.asButton(id, LocaleController.getString(R.string.XgMentionSeparator), mentionSeparatorLabel(XgConfig.MENTION_SEPARATOR.value))
                },
                click = { page, view ->
                    RadioItemOptions.show(
                        page, view,
                        listOf(
                            LocaleController.getString(R.string.XgMentionSepComma),
                            LocaleController.getString(R.string.XgMentionSepPeriod),
                            LocaleController.getString(R.string.XgMentionSepColon),
                            LocaleController.getString(R.string.XgMentionSepSpace),
                            LocaleController.getString(R.string.XgMentionSepCustom),
                        ),
                        MENTION_SEPARATORS.indexOf(XgConfig.MENTION_SEPARATOR.value).let { if (it < 0) 4 else it },
                    ) { which ->
                        if (which == 4) {
                            showInputDialog(
                                page,
                                LocaleController.getString(R.string.XgMentionSeparator),
                                LocaleController.getString(R.string.XgMentionSepCustomHint),
                                XgConfig.MENTION_SEPARATOR.value.ifEmpty { null },
                            ) { text ->
                                XgConfig.MENTION_SEPARATOR.value = if (text.isEmpty() || text == " ") "" else text
                                page.refresh()
                                true
                            }
                        } else {
                            XgConfig.MENTION_SEPARATOR.value = MENTION_SEPARATORS[which]
                            page.refresh()
                        }
                    }
                },
            )
            toggle(
                XgConfig.MENTION_SEPARATOR_FOR_BOTS, R.string.XgMentionSeparatorBots, R.string.XgMentionSeparatorBotsInfo,
                visible = { XgConfig.MENTION_SEPARATOR.value.isNotEmpty() },
            )
            toggle(XgConfig.SEARCH_FROM_GLOBAL, R.string.XgSearchFromGlobal, R.string.XgSearchFromGlobalInfo)
            toggle(XgConfig.SEND_TO_DISCUSS_WITHOUT_JOIN, R.string.XgSendToDiscussWithoutJoin, R.string.XgSendToDiscussWithoutJoinInfo)
        }
        section(R.string.XgStickers) {
            slider(XgConfig.STICKER_SIZE_SCALE, R.string.XgStickerSizeScale, 50f, 200f, 5f, format = { "${it.toInt()}%" })
            toggle(XgConfig.SHOW_ALL_RECENT_STICKERS, R.string.XgShowAllRecentStickers)
            toggle(XgConfig.SUGGEST_CUSTOM_EMOJI_AFTER, R.string.XgSuggestCustomEmojiAfter, R.string.XgSuggestCustomEmojiAfterInfo)
            toggle(XgConfig.SORT_ALBUMS_BY_SIZE, R.string.XgSortAlbumsBySize, R.string.XgSortAlbumsBySizeInfo)
            toggle(
                XgConfig.USE_SYSTEM_EMOJI, R.string.XgUseSystemEmoji, R.string.XgUseSystemEmojiInfo,
                onChange = { _, value ->
                    SharedConfig.useSystemEmoji = value
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.emojiLoaded)
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                },
            )
        }
        section(R.string.CompactMode) {
            group("compact-mode-chat-types", R.string.CompactMode) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.CompactMode),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgCompactModeChannels, XgConfig.COMPACT_MODE_CHANNELS),
                        ExpandableBoolGroup.Option(R.string.XgCompactModeGroups, XgConfig.COMPACT_MODE_GROUPS),
                        ExpandableBoolGroup.Option(R.string.XgCompactModeDms, XgConfig.COMPACT_MODE_DMS),
                    ),
                    sectionId = id,
                ).apply { expanded = true }
            }
        }
        section(R.string.XgChatBackgroundSection) {
            toggle(XgConfig.DISABLE_CHAT_BACKGROUNDS, R.string.XgDisableChatBackgrounds)
            toggle(XgConfig.DISABLE_CHAT_THEMES, R.string.XgDisableChatThemes)
            toggle(XgConfig.DISABLE_BG_PARALLAX, R.string.XgDisableBgParallax)
        }
        section(R.string.XgLinksAndBrowser) {
            toggle(XgConfig.CONFIRM_INTERNAL_LINKS, R.string.XgConfirmInternalLinks, R.string.XgConfirmInternalLinksInfo)
            toggle(XgConfig.SKIP_LINK_CONFIRM, R.string.XgSkipLinkConfirm, R.string.XgSkipLinkConfirmInfo)
            toggle(XgConfig.DISABLE_BROWSER_SWIPE_COLLAPSE, R.string.XgDisableBrowserSwipeCollapse)
            link(
                R.string.XgWebPreviewReplacements,
                badge = {
                    if (XgConfig.WEB_PREVIEW_REPLACEMENTS_ENABLED.value) WebPreviewHelper.load().size.toString()
                    else null
                },
                value = {
                    if (XgConfig.WEB_PREVIEW_REPLACEMENTS_ENABLED.value) null
                    else LocaleController.getString(R.string.SlowmodeOff)
                },
                slug = "web-preview-replacements",
            ) { WebPreviewReplacementsActivity() }
        }
        section(R.string.XgMapsHeader) {
            val providers = buildList {
                add(XgConfig.MapProviderItem.GOOGLE to R.string.XgMapProviderGoogle)
                if (MapsHelper.hasOsmdroid) add(XgConfig.MapProviderItem.OSM_LITE to R.string.XgMapProviderOsmLite)
            }
            choice(
                XgConfig.MAP_PROVIDER, R.string.XgMapProvider,
                providers.map { it.second },
                providers.map { it.first }.toIntArray(),
                visible = { providers.size > 1 },
            ) { ApplicationLoader.xg_resetMapsProvider() }
            choice(
                XgConfig.MAP_PREVIEW_PROVIDER, R.string.XgMapPreviewProvider,
                listOf(R.string.Default, R.string.XgMapPreviewProviderTelegram, R.string.XgMapPreviewProviderGoogle, R.string.Disable),
                intArrayOf(
                    XgConfig.MapPreviewProviderItem.DEFAULT,
                    XgConfig.MapPreviewProviderItem.TELEGRAM,
                    XgConfig.MapPreviewProviderItem.GOOGLE,
                    XgConfig.MapPreviewProviderItem.DISABLED,
                ),
            ) { page -> MapsHelper.syncMapProvider(page.messagesController) }
        }
        section(R.string.XgReactions) {
            link(R.string.XgPinnedReactions, R.drawable.xgram_smile, slug = "pinned-reactions") { PinnedReactionsActivity() }
            toggle(XgConfig.INSTANT_MARK_REACTIONS_READ, R.string.XgInstantMarkReactionsRead)
            toggle(XgConfig.HIDE_REACTIONS_DISPLAY, R.string.XgHideReactionsDisplay, R.string.XgHideReactionsDisplayInfo)
            toggle(XgConfig.HIDE_REACTIONS_SET, R.string.XgHideReactionsSet, R.string.XgHideReactionsSetInfo)
            toggle(XgConfig.HIDE_REACTIONS_BADGES, R.string.XgHideReactionsBadges, R.string.XgHideReactionsBadgesInfo)
            group("hide-reactions-scope", R.string.XgHideReactionsScope, R.string.XgHideReactionsScopeInfo) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgHideReactionsScope),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideReactionsScopeUsers, XgConfig.HIDE_REACTIONS_SCOPE_USERS),
                        ExpandableBoolGroup.Option(R.string.XgHideReactionsScopeGroups, XgConfig.HIDE_REACTIONS_SCOPE_GROUPS),
                        ExpandableBoolGroup.Option(R.string.XgHideReactionsScopeChannels, XgConfig.HIDE_REACTIONS_SCOPE_CHANNELS),
                    ),
                    sectionId = id,
                )
            }
            toggle(XgConfig.CONFIRM_REACTION_NON_MEMBER, R.string.XgConfirmReactionNonMember, R.string.XgConfirmReactionNonMemberInfo)
        }
        section(R.string.XgPolls) {
            toggle(XgConfig.SHOW_POLL_RESULTS_BEFORE_VOTING, R.string.XgShowPollResultsBeforeVoting, R.string.XgShowPollResultsBeforeVotingInfo)
        }
        section(R.string.XgConfirmationsSection) {
            group("confirm-before-sending", R.string.XgConfirmBeforeSending) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgConfirmBeforeSending),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgConfirmSendSticker, XgConfig.CONFIRM_SEND_STICKER),
                        ExpandableBoolGroup.Option(R.string.XgConfirmSendGif, XgConfig.CONFIRM_SEND_GIF),
                    ),
                    sectionId = id,
                ).apply { expanded = true }
            }
        }
        section(R.string.XgSpoilers) {
            toggle(
                XgConfig.SHOW_SPOILERS_DIRECTLY, R.string.XgShowSpoilersDirectly, R.string.XgShowSpoilersDirectlyInfo,
                onChange = { page, _ ->
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                    page.refresh()
                },
            )
            choice(
                XgConfig.TEXT_SPOILER_MODE, R.string.XgTextSpoilerMode,
                listOf(R.string.XgTextSpoilerModeDefault, R.string.XgTextSpoilerModeSimple, R.string.XgTextSpoilerModeEpstein),
                visible = { !XgConfig.SHOW_SPOILERS_DIRECTLY.value },
            )
            toggle(
                XgConfig.SPOILER_EXTEND_TO_LINE_END, R.string.XgSpoilerExtendToLineEnd, R.string.XgSpoilerExtendToLineEndInfo,
                visible = { !XgConfig.SHOW_SPOILERS_DIRECTLY.value },
            )
            choice(
                XgConfig.MEDIA_SPOILER_MODE, R.string.XgMediaSpoilerMode,
                listOf(R.string.XgMediaSpoilerModeTelegram, R.string.XgMediaSpoilerModePill, R.string.XgMediaSpoilerModeCircle),
                visible = { !XgConfig.SHOW_SPOILERS_DIRECTLY.value },
            )
            toggle(
                XgConfig.LINK_PREVIEW_SPOILER, R.string.XgLinkPreviewSpoiler, R.string.XgLinkPreviewSpoilerInfo,
                visible = { !XgConfig.SHOW_SPOILERS_DIRECTLY.value },
            )
        }
        section(R.string.XgBlockedMessagesSection) {
            choice(
                XgConfig.BLOCKED_MESSAGES_MODE, R.string.XgBlockedMessagesMode,
                listOf(R.string.XgBlockedMessagesModeOff, R.string.XgBlockedMessagesModeSpoiler, R.string.XgBlockedMessagesModeHide),
                onChange = { page -> page.refresh() },
            )
            custom(
                "blocked-messages-extra", R.string.XgBlockedMessagesExtra,
                visible = { BlockedMessagesHelper.isEnabled() },
                build = { page, id ->
                    UItem.asButton(
                        id,
                        R.drawable.xgram_user_x,
                        LocaleController.getString(R.string.XgBlockedMessagesExtra),
                        LocaleController.formatString(R.string.XgBlockedMessagesExtraCount, BlockedMessagesHelper.getExtraHidden(page.currentAccount).size),
                    )
                },
                click = { page, _ -> openBlockedExtraPicker(page) },
            )
            toggle(
                XgConfig.BLOCKED_MESSAGES_HIDE_REPLIES, R.string.XgBlockedMessagesHideReplies, R.string.XgBlockedMessagesHideRepliesInfo,
                visible = { BlockedMessagesHelper.isEnabled() },
                onChange = { page, _ -> BlockedMessagesHelper.notifyChanged(page.currentAccount) },
            )
        }
        section(R.string.XgClownAvatarsSection) {
            toggle(XgConfig.CLOWN_AVATAR_BLOCKED, R.string.XgClownAvatarBlocked, R.string.XgClownAvatarBlockedInfo)
            toggle(XgConfig.CLOWN_AVATAR_BLOCKED_ME, R.string.XgClownAvatarBlockedMe, R.string.XgClownAvatarBlockedMeInfo)
            choice(
                XgConfig.CLOWN_AVATAR_EMOJI, R.string.XgClownAvatarEmoji,
                listOf(R.string.XgClownAvatarEmojiClown, R.string.XgClownAvatarEmojiPoop, R.string.XgClownAvatarEmojiSkull),
                onChange = { page -> page.refresh() },
            )
        }
        section(R.string.XgForwardAndReplies) {
            toggle(XgConfig.CHAT_REMEMBER_ALL_REPLIES, R.string.XgChatRememberAllReplies)
            toggle(XgConfig.AUTO_FORWARD, R.string.XgAutoForward, R.string.XgAutoForwardInfo)
            link(R.string.XgAutoForwardRules, R.drawable.xgram_forward, slug = "auto-forward-rules") { AutoForwardRulesActivity() }
        }
        section(R.string.XgDoubleTapActions, R.string.XgDoubleTapInfo) {
            custom(
                "double-tap-incoming", R.string.XgIncomingMessages,
                build = { _, id ->
                    UItem.asButton(id, LocaleController.getString(R.string.XgIncomingMessages), DoubleTapAction.fromValue(XgConfig.DOUBLE_TAP_ACTION_INCOMING.value, DoubleTapContext.INCOMING).label())
                },
                click = { page, view -> showDoubleTapSelector(page, view, DoubleTapContext.INCOMING) },
            )
            custom(
                "double-tap-outgoing", R.string.XgOutgoingMessages,
                build = { _, id ->
                    UItem.asButton(id, LocaleController.getString(R.string.XgOutgoingMessages), DoubleTapAction.fromValue(XgConfig.DOUBLE_TAP_ACTION_OUTGOING.value, DoubleTapContext.OUTGOING).label())
                },
                click = { page, view -> showDoubleTapSelector(page, view, DoubleTapContext.OUTGOING) },
            )
            custom(
                "double-tap-channel", R.string.XgChannelMessages,
                build = { _, id ->
                    UItem.asButton(id, LocaleController.getString(R.string.XgChannelMessages), channelActionLabel())
                },
                click = { page, view -> showDoubleTapSelector(page, view, DoubleTapContext.CHANNEL) },
            )
            slider(
                XgConfig.DOUBLE_TAP_DELAY, R.string.XgDelay, 75f, 300f,
                format = { "${it.toInt()} ms" },
                onChanged = { XgHooks.syncDoubleTapDelay() },
            )
        }
        section(R.string.XgSideButtonAction, R.string.XgSideButtonActionInfo) {
            custom(
                "side-button-action", R.string.XgSideButtonAction,
                build = { _, id ->
                    UItem.asButton(id, LocaleController.getString(R.string.XgSideButtonAction), SideButtonAction.fromValue(XgConfig.SIDE_BUTTON_ACTION.value).label())
                },
                click = { page, view ->
                    val actions = SideButtonAction.entries
                    RadioItemOptions.show(
                        page, view,
                        actions.map { it.label() },
                        actions.indexOfFirst { it.value == XgConfig.SIDE_BUTTON_ACTION.value }.coerceAtLeast(0),
                    ) { which ->
                        XgConfig.SIDE_BUTTON_ACTION.value = actions.getOrNull(which)?.value ?: return@show
                        page.refresh()
                    }
                },
            )
        }
        section(R.string.XgChatActions) {
            group("delete-for-both", R.string.XgDeleteForBoth) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgDeleteForBoth),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgDeleteForBothMessages, XgConfig.DELETE_FOR_BOTH_MESSAGES),
                        ExpandableBoolGroup.Option(R.string.XgDeleteForBothDms, XgConfig.DELETE_FOR_BOTH_DMS),
                        ExpandableBoolGroup.Option(R.string.XgDeleteForBothGroups, XgConfig.DELETE_FOR_BOTH_GROUPS),
                    ),
                    sectionId = id,
                )
            }
            toggle(XgConfig.CHAT_EXPORT, R.string.XgChatExport, R.string.XgChatExportInfo, experimental = true)
            toggle(XgConfig.NOTIFY_BELL_IN_MENU, R.string.XgNotifyBellInMenu, R.string.XgNotifyBellInMenuInfo)
        }
        section(R.string.XgFormatting) {
            choice(
                XgConfig.CLOCK_FORMAT, R.string.XgClockFormat,
                listOf(R.string.XgClockFormatSystem, R.string.XgClockFormat12Hour, R.string.XgClockFormat24Hour),
            ) { page ->
                XgHooks.syncClockFormat()
                page.refresh()
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            toggle(XgConfig.SHOW_SECONDS, R.string.XgShowSeconds)
            toggle(XgConfig.DISABLE_ROUNDING, R.string.XgDisableRounding, R.string.XgDisableRoundingInfo)
            toggle(
                XgConfig.ZALGO_FILTER, R.string.XgZalgoFilter, R.string.XgZalgoFilterInfo,
                onChange = { _, _ -> NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface) },
            )
        }
    }

    val MEDIA = schema("media-calls", R.string.XgMediaAndCalls, R.drawable.xgram_phone) {
        section {
            link(R.string.XgCameraSound, R.drawable.xgram_camera_sound, slug = "camera-sound-open") { CameraSoundSettingsActivity() }
        }
        section(R.string.XgMediaVideoGif) {
            toggle(XgConfig.GIF_SEEKBAR, R.string.XgGifSeekbar, R.string.XgGifSeekbarInfo)
            toggle(XgConfig.ALTERNATIVE_GIF_BEHAVIOR, R.string.XgAlternativeGifBehavior, R.string.XgAlternativeGifBehaviorInfo)
            toggle(XgConfig.PLAY_ORIGINAL_VIDEO, R.string.XgPlayOriginalVideo, R.string.XgPlayOriginalVideoInfo)
            toggle(
                XgConfig.PLAY_ORIGINAL_VIDEO_INLINE,
                R.string.XgPlayOriginalVideoInline, R.string.XgPlayOriginalVideoInlineInfo,
                visible = { XgConfig.PLAY_ORIGINAL_VIDEO.value },
            )
            toggle(XgConfig.SEND_MP4_DOCUMENT_AS_VIDEO, R.string.XgSendMp4DocumentAsVideo, R.string.XgSendMp4DocumentAsVideoInfo)
            toggle(XgConfig.DISABLE_MOTION_PHOTOS, R.string.XgDisableMotionPhotos, R.string.XgDisableMotionPhotosInfo)
            toggle(XgConfig.DISABLE_VOLUME_PLAY_VIDEO, R.string.XgDisableVolumePlayVideo, R.string.XgDisableVolumePlayVideoInfo)
            toggle(XgConfig.UNMUTE_VIDEOS_WITH_VOLUME, R.string.XgUnmuteVideosWithVolume, R.string.XgUnmuteVideosWithVolumeInfo)
            toggle(XgConfig.UNMUTE_CHATS_WITH_VOLUME, R.string.XgUnmuteChatsWithVolume, R.string.XgUnmuteChatsWithVolumeInfo)
            toggle(
                XgConfig.HDR_IMAGES, R.string.XgHdrImages, R.string.XgHdrImagesInfo,
                visible = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE },
            )
        }
        section(R.string.XgMediaBackground) {
            toggle(XgConfig.PAUSE_ON_MINIMIZE_VIDEO, R.string.XgPauseOnMinimizeVideo, R.string.XgPauseOnMinimizeVideoInfo)
            toggle(XgConfig.PAUSE_ON_MINIMIZE_VOICE, R.string.XgPauseOnMinimizeVoice, R.string.XgPauseOnMinimizeVoiceInfo)
            toggle(XgConfig.PAUSE_ON_MINIMIZE_ROUND, R.string.XgPauseOnMinimizeRound, R.string.XgPauseOnMinimizeRoundInfo)
        }
        section(R.string.XgMediaVoice) {
            toggle(XgConfig.QUIET_VOICE_WHEN_LOCKED, R.string.XgQuietVoiceWhenLocked, R.string.XgQuietVoiceWhenLockedInfo)
            toggle(XgConfig.DISABLE_PROFILE_MUSIC_AUTOPLAY, R.string.XgDisableProfileMusicAutoplay, R.string.XgDisableProfileMusicAutoplayInfo)
            toggle(XgConfig.DISABLE_NEXT_AUDIO_PRELOAD, R.string.XgDisableNextAudioPreload, R.string.XgDisableNextAudioPreloadInfo)
            toggle(XgConfig.DISABLE_NEXT_MUSIC_AUTOPLAY, R.string.XgDisableNextMusicAutoplay, R.string.XgDisableNextMusicAutoplayInfo)
            toggle(XgConfig.DISABLE_NEXT_VOICE_AUTOPLAY, R.string.XgDisableNextVoiceAutoplay, R.string.XgDisableNextVoiceAutoplayInfo)
            toggle(XgConfig.VOICE_SKIP_IN_SESSION, R.string.XgVoiceSkipInSession, R.string.XgVoiceSkipInSessionInfo)
            toggle(XgConfig.REMEMBER_SHORT_POSITION, R.string.XgRememberShortPosition, R.string.XgRememberShortPositionInfo)
            toggle(XgConfig.STREAM_VOICE_MESSAGES, R.string.XgStreamVoiceMessages)
            toggle(XgConfig.VOICE_ENHANCE, R.string.XgVoiceEnhance, R.string.XgVoiceEnhanceInfo)
        }
        section(R.string.XgMediaSaving) {
            toggle(XgConfig.SAVE_SELECTED_FILES, R.string.XgSaveSelectedFiles, R.string.XgSaveSelectedFilesInfo)
            toggle(XgConfig.DISABLE_QUICK_SHARE, R.string.XgDisableQuickShare, R.string.XgDisableQuickShareInfo)
        }
        section(R.string.XgCallsSection) {
            toggle(XgConfig.CALL_CONFIRMATION, R.string.XgCallConfirmation)
            toggle(XgConfig.HD_BLUETOOTH_CALL_AUDIO, R.string.XgHdBluetoothCallAudio, R.string.XgHdBluetoothCallAudioInfo)
            toggle(XgConfig.CALL_ROTATION, R.string.XgCallRotation, R.string.XgCallRotationInfo)
            toggle(XgConfig.DISABLE_CALL_PROXIMITY, R.string.XgDisableCallProximity, R.string.XgDisableCallProximityInfo)
        }
    }

    val PROFILE = schema("profile-accounts", R.string.XgProfileAndAccounts, R.drawable.xgram_profile_accounts) {
        section(R.string.XgUserProfile) {
            toggle(XgConfig.PROFILE_PHOTO_GRADIENT_FADE, R.string.XgProfilePhotoGradientFade)
            toggle(XgConfig.REDUCE_PROFILE_MOTION, R.string.XgReduceProfileMotion)
            toggle(XgConfig.DISABLE_PROFILE_SCROLL_SNAP, R.string.XgDisableProfileScrollSnap)
            toggle(XgConfig.PROFILE_PREFER_MEDIA_TAB, R.string.XgProfilePreferMediaTab)
            toggle(XgConfig.SHOW_PROFILE_GIFT_BUTTON, R.string.XgShowProfileGiftButton)
            toggle(XgConfig.HIDE_PROFILE_BALANCE, R.string.XgHideProfileBalance)
            choice(
                XgConfig.PROFILE_ID_MODE, R.string.XgProfileIdMode,
                listOf(R.string.XgProfileIdModeOff, R.string.XgProfileIdModeTelegram, R.string.XgProfileIdModeBotApi),
            )
            toggle(XgConfig.SHOW_PROFILE_REG_DATE, R.string.XgShowProfileRegDate)
            toggle(XgConfig.DISABLE_CHAT_TITLE_PHONE, R.string.XgDisableChatTitlePhone)
            toggle(XgConfig.OPEN_BY_USER_ID, R.string.XgOpenByUserId, R.string.XgOpenByUserIdInfo)
            link(
                R.string.XgLocalNames,
                badge = {
                    if (XgConfig.LOCAL_NAMES.value) LocalNameHelper.count(UserConfig.selectedAccount).toString()
                    else null
                },
                value = {
                    if (XgConfig.LOCAL_NAMES.value) null
                    else LocaleController.getString(R.string.PasswordOff)
                },
                slug = "local-names",
            ) { LocalNamesSettingsActivity() }
        }
        section(R.string.XgMenus) {
            toggle(XgConfig.ACCENT_ICONS, R.string.XgAccentIcons) { page, _ -> page.rebuildAll() }
            toggle(XgConfig.COMPACT_SETTINGS, R.string.XgCompactSettings) { page, _ -> page.rebuildAll() }
            link(R.string.XgProfileSettingsRowsOrder, R.drawable.xgram_profile_settings_order, slug = "profile-settings-rows-order") { ProfileSettingsMenuOrderActivity() }
            link(R.string.XgProfileInfoRowsOrder, R.drawable.xgram_profile_info_order, slug = "profile-info-rows-order") { ProfileInfoMenuOrderActivity() }
        }
        section(R.string.XgAccountsSection) {
            toggle(XgConfig.SETTINGS_SHOW_ACCOUNTS, R.string.XgSettingsShowAccounts)
            toggle(
                XgConfig.ACCOUNT_SWITCH_SHORTCUT, R.string.XgAccountSwitchShortcut, R.string.XgAccountSwitchShortcutInfo,
                visible = { UserConfig.getActivatedAccountsCount() > 1 },
                onChange = { page, _ -> page.parentActivity?.let { ShortcutHelper.sync(it) } },
            )
        }
    }

    val PRIVACY = schema("privacy-freedom", R.string.XgPrivacyAndFreedom, R.drawable.xgram_privacy) {
        section {
            link(R.string.XgPerAccountPasscode, R.drawable.xgram_account_passcode, visible = { !PasscodeHelper.isSettingsHidden() }, slug = "account-passcode-open") { PasscodeSettingsActivity() }
            link(R.string.XgParanoiaMode, R.drawable.xgram_paranoia, visible = { !ParanoiaHelper.isParanoia() }, slug = "paranoia-open") { ParanoiaActivity() }
        }
        section(R.string.PrivacyTitle) {
            toggle(XgConfig.HIDE_MY_PHONE_NUMBER, R.string.XgHideMyPhoneNumber)
            toggle(
                XgConfig.HIDE_SYSTEM_ACCOUNT, R.string.XgHideSystemAccount, R.string.XgHideSystemAccountInfo,
                onChange = { _, _ -> SystemAccountHelper.onToggled() },
            )
            toggle(XgConfig.NO_JOINED_NOTIFICATIONS, R.string.XgNoJoinedNotifications, R.string.XgNoJoinedNotificationsInfo)
            toggle(XgConfig.DISABLE_DRAFT_UPLOAD, R.string.XgDisableDraftUpload, R.string.XgDisableDraftUploadInfo)
            toggle(XgConfig.DISABLE_SENSITIVE, R.string.XgDisableSensitive, R.string.XgDisableSensitiveInfo)
            toggle(
                XgConfig.DONT_AUTOPLAY_WIDGETS, R.string.XgDontAutoplayWidgets, R.string.XgDontAutoplayWidgetsInfo,
                onChange = { _, new -> if (new) WidgetMedia.xg_onAutoplayDisabled() },
            )
            toggle(XgConfig.FORCE_RELAY_CALLS, R.string.XgForceRelayCalls, R.string.XgForceRelayCallsInfo)
        }
        section(R.string.XgAccountExport, R.string.XgAccountExportInfo) {
            custom(
                "account-export-open", R.string.XgAccountExport,
                build = { _, id -> UItem.asButton(id, LocaleController.getString(R.string.XgChatExportGo)) },
                click = { page, _ -> AccountTakeoutHelper.start(page, page.currentAccount) },
            )
        }
        section(R.string.XgStripTrackingParams) {
            toggle(XgConfig.STRIP_TRACKING_PARAMS_ON_OPEN, R.string.XgStripTrackingParamsOnOpen, onChange = { page, _ -> page.refresh() })
            toggle(XgConfig.STRIP_TRACKING_PARAMS_ON_PASTE, R.string.XgStripTrackingParamsOnPaste, onChange = { page, _ -> page.refresh() })
            toggle(
                XgConfig.RESOLVE_TRACKABLE_REDIRECTS, R.string.XgResolveTrackableRedirects, R.string.XgResolveTrackableRedirectsInfo,
                visible = { XgConfig.STRIP_TRACKING_PARAMS_ON_OPEN.value || XgConfig.STRIP_TRACKING_PARAMS_ON_PASTE.value },
            )
            custom(
                "strip-tracking-params-source", R.string.XgStripTrackingParamsSourceRow,
                build = { page, id -> trackingSourceRow(page, id)?.let { UItem.asCustom(id, it) } ?: UItem.asHeader(0, "") },
            )
        }
        section(R.string.XgBiometricConfirm, visible = { BiometricHelper.isSupported() }) {
            toggle(XgConfig.BIOMETRIC_CONFIRM_DELETE_CHAT, R.string.XgBiometricConfirmDeleteChat, R.string.XgBiometricConfirmDeleteChatInfo)
            toggle(XgConfig.BIOMETRIC_CONFIRM_LOGOUT, R.string.XgBiometricConfirmLogout, R.string.XgBiometricConfirmLogoutInfo)
            toggle(XgConfig.BIOMETRIC_ALLOW_DEVICE_CREDENTIAL, R.string.XgBiometricAllowDeviceCredential, R.string.XgBiometricAllowDeviceCredentialInfo)
            toggle(
                XgConfig.BIOMETRIC_LOCK_ARCHIVE, R.string.XgBiometricLockArchive, R.string.XgBiometricLockArchiveInfo,
                onChange = { page, _ -> page.refresh() },
            )
            toggle(
                XgConfig.BIOMETRIC_LOCK_ARCHIVE_EVERY_TIME, R.string.XgBiometricLockArchiveEveryTime, R.string.XgBiometricLockArchiveEveryTimeInfo,
                visible = { XgConfig.BIOMETRIC_LOCK_ARCHIVE.value },
            )
        }
        section(0, R.string.XgBiometricExplicitConfirmationInfo, visible = { BiometricHelper.isSupported() && BiometricHelper.hasPassiveBiometricSensor() }) {
            group("biometric-require-confirmation", R.string.XgBiometricExplicitConfirmation) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgBiometricExplicitConfirmation),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgBiometricRequireConfirmationPasscode, XgConfig.BIOMETRIC_REQUIRE_CONFIRMATION_PASSCODE),
                        ExpandableBoolGroup.Option(R.string.XgBiometricRequireConfirmationBots, XgConfig.BIOMETRIC_REQUIRE_CONFIRMATION_BOTS),
                        ExpandableBoolGroup.Option(R.string.XgBiometricRequireConfirmationActions, XgConfig.BIOMETRIC_REQUIRE_CONFIRMATION_ACTIONS),
                    ),
                    sectionId = id,
                )
            }
        }
    }

    val RESTRICTED = schema("restricted-features", R.string.XgRestrictedFeatures, R.drawable.xgram_ghost) {
        section {
            link(R.string.XgGhostMode, R.drawable.xgram_ghost, slug = "ghost-mode-open") { GhostModeSettingsActivity() }
            link(R.string.XgAntiDeletion, R.drawable.xgram_saved_messages, slug = "anti-deletion-open") { AntiDeletionSettingsActivity() }
            link(R.string.XgDeviceSpoof, R.drawable.xgram_device_spoof, slug = "device-spoof-open") { DeviceSpoofSettingsActivity() }
            link(R.string.XgTypingSpoof, R.drawable.xgram_typing_status, slug = "typing-spoof-open") { TypingSpoofQuickListSettingsActivity() }
        }
        section(R.string.XgContentProtectionBypass) {
            toggle(XgConfig.SAVE_ANY_STORY, R.string.XgSaveAnyStory, R.string.XgSaveAnyStoryInfo)
            toggle(XgConfig.AUTO_SAVE_STORIES, R.string.XgAutoSaveStories, R.string.XgAutoSaveStoriesInfo)
            toggle(
                XgConfig.ALLOW_FORWARD_RESTRICTED, R.string.XgRestrictedContentMode, R.string.XgAllowForwardRestrictedInfo,
                onChange = { page, on ->
                    val ctx = page.parentActivity
                    if (on && ctx != null) {
                        page.showDialog(
                            AlertDialog.Builder(ctx, page.resourceProvider)
                                .setTitle(LocaleController.getString(R.string.XgRestrictedContentMode))
                                .setMessage(LocaleController.getString(R.string.XgAllowForwardRestrictedWarning))
                                .setPositiveButton(LocaleController.getString(R.string.OK), null)
                                .create()
                        )
                    }
                },
            )
            toggle(XgConfig.ALLOW_SCREENSHOTS, R.string.XgDisableFlagSecure, R.string.XgDisableFlagSecureInfo, onChange = { page, _ -> page.rebuildSoft() })
            toggle(XgConfig.SUPPRESS_SCREENSHOT_NOTIFICATION, R.string.XgSuppressScreenshotNotification, R.string.XgSuppressScreenshotNotificationInfo, visible = { XgConfig.ALLOW_SCREENSHOTS.value })
            toggle(XgConfig.BYPASS_GIF_RESTRICTIONS, R.string.XgBypassGifRestrictions, R.string.XgBypassGifRestrictionsInfo)
            toggle(XgConfig.BYPASS_INTEGRITY_CHECK, R.string.XgBypassIntegrityCheck, R.string.XgBypassIntegrityCheckInfo)
            toggle(XgConfig.DISABLE_CALL_DEBUG_UPLOAD, R.string.XgDisableCallDebugUpload, R.string.XgDisableCallDebugUploadInfo)
            toggle(XgConfig.GALLERY_CAMERA_ON_TAP, R.string.XgGalleryCameraOnTap, R.string.XgGalleryCameraOnTapInfo)
            toggle(XgConfig.DISABLE_ANALYTICS, R.string.XgDisableAnalytics, R.string.XgDisableAnalyticsInfo)
        }
        section(R.string.XgStalkerSaved) {
            toggle(XgConfig.SAVE_USER_INFO, R.string.XgSaveUserInfo, R.string.XgSaveUserInfoInfo, experimental = true)
            toggle(XgConfig.SAVE_READ_TIME, R.string.XgSaveReadTime, R.string.XgSaveReadTimeInfo, experimental = true)
        }
        section(R.string.XgStalkerPresence) {
            link(R.string.XgPresenceWatchList, R.drawable.xgram_watch_list, slug = "presence-watch-list-open") { PresenceWatchListSettingsActivity() }
            toggle(XgConfig.PRESENCE_LOGGER_NOTIFY, R.string.XgPresenceLoggerNotify, R.string.XgPresenceLoggerNotifyInfo)
        }
        section(R.string.XgPremiumUnlock) {
            toggle(
                XgConfig.LOCAL_PREMIUM, R.string.XgLocalPremium, R.string.XgLocalPremiumInfo,
                onChange = { page, on ->
                    val account = page.currentAccount
                    val userConfig = UserConfig.getInstance(account)
                    if (on) {
                        LocalPremiumHelper.seedRealPremium(userConfig.getCurrentUser(), account)
                        LocalPremiumHelper.applyToSelfUser(userConfig.getCurrentUser(), account)
                    } else {
                        LocalPremiumHelper.clearSelfUser(userConfig.getCurrentUser(), account)
                    }
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.currentUserPremiumStatusChanged)
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.premiumStatusChangedGlobal)
                },
            )
            toggle(XgConfig.LOCAL_CUSTOM_EMOJI, R.string.XgLocalCustomEmoji, R.string.XgLocalCustomEmojiInfo)
            toggle(XgConfig.LOCAL_REACTIONS, R.string.XgLocalReactions, R.string.XgLocalReactionsInfo)
        }
        section(R.string.XgUnlimitedLimits) {
            toggle(XgConfig.UNLIMITED_PINNED_CHATS, R.string.XgUnlimitedPinnedChats, R.string.XgUnlimitedPinnedChatsInfo)
            toggle(XgConfig.UNLIMITED_FAVORITE_STICKERS, R.string.XgUnlimitedFavoriteStickers, R.string.XgUnlimitedFavoriteStickersInfo)
            toggle(XgConfig.UNLIMITED_FOLDER_CHATS, R.string.XgUnlimitedFolderChats, R.string.XgUnlimitedFolderChatsInfo)
            toggle(XgConfig.LOCAL_FOLDERS, R.string.XgLocalFolders, R.string.XgLocalFoldersInfo)
        }
        section(R.string.XgAdBlockSection) {
            toggle(XgConfig.HIDE_SPONSORED_MESSAGES, R.string.XgHideSponsoredMessages, R.string.XgHideSponsoredMessagesInfo)
            toggle(XgConfig.HIDE_PROXY_SPONSOR_CHAT, R.string.XgHideProxySponsorChat, R.string.XgHideProxySponsorChatInfo)
            toggle(XgConfig.HIDE_BUSINESS_BOT_BANNER, R.string.XgHideBusinessBotBanner, R.string.XgHideBusinessBotBannerInfo)
        }
    }

    val DIALOGS = schema("dialogs", R.string.XgChatList, R.drawable.xgram_chat_list) {
        section(R.string.XgFolders) {
            custom(
                "folders-preview", R.string.XgFolders,
                build = { page, id -> DialogsSettingsHelper.filterPreviewItem(page, id) },
            )
            custom(
                "folders-display-mode", R.string.XgShowOnTabs,
                build = { _, id -> UItem.asButton(id, LocaleController.getString(R.string.XgShowOnTabs), DialogsSettingsHelper.foldersDisplayLabel()) },
                click = { page, view -> DialogsSettingsHelper.showFoldersDisplayMode(page, view) },
            )
            toggle(
                XgConfig.TAB_INDICATOR_STROKE, R.string.XgTabIndicatorStroke,
                onChange = { page, _ ->
                    DialogsSettingsHelper.filterPreview(page)?.refreshVisuals()
                    page.notifyAllAccounts(NotificationCenter.dialogFiltersUpdated)
                },
            )
            choice(
                XgConfig.FOLDERS_UNREAD_COUNTER_MODE, R.string.XgFoldersUnreadCounter,
                listOf(
                    R.string.XgFoldersUnreadCounterHide,
                    R.string.XgFoldersUnreadCounterRegular,
                    R.string.XgFoldersUnreadCounterExcludeMuted,
                    R.string.XgFoldersUnreadCounterExcludeMutedNonDms,
                ),
                onChange = { page ->
                    DialogsSettingsHelper.filterPreview(page)?.refreshCounters()
                    DialogsSettingsHelper.filterPreview(page)?.refresh()
                    DialogsSettingsHelper.resetUnreadCounters()
                    page.rebuildAll()
                },
            )
            toggle(
                XgConfig.HIDE_ALL_CHATS_TAB, R.string.XgHideAllChatsTab, R.string.XgHideAllChatsTabInfo,
                onChange = { page, enabled ->
                    DialogsSettingsHelper.filterPreview(page)?.refresh()
                    page.notifyAllAccounts(NotificationCenter.dialogFiltersUpdated)
                    if (enabled && !FolderHelper.shouldSkipDefaultTab(MessagesController.getInstance(UserConfig.selectedAccount).dialogFilters.size)) {
                        BulletinFactory.of(page)
                            .createSimpleBulletin(R.raw.chats_infotip, LocaleController.getString(R.string.XgHideAllChatsTabKept))
                            .show()
                    }
                },
            )
            toggle(
                XgConfig.FOLDER_TABS_AT_BOTTOM, R.string.XgFolderTabsAtBottom,
                visible = { FolderHelper.canShowTabsAtBottom() },
                onChange = { page, _ -> page.rebuildAll() },
            )
            toggle(XgConfig.REMEMBER_SELECTED_FOLDER, R.string.XgRememberSelectedFolder, R.string.XgRememberSelectedFolderInfo)
            toggle(XgConfig.FOLDERS_INFINITE_SWIPE, R.string.XgFoldersInfiniteSwipe, R.string.XgFoldersInfiniteSwipeInfo)
            toggle(XgConfig.ADD_TO_FOLDER_IN_FOLDER, R.string.XgAddToFolderInFolder, R.string.XgAddToFolderInFolderInfo)
            toggle(XgConfig.ADD_TO_FOLDER_IN_CHAT, R.string.XgAddToFolderInChat, R.string.XgAddToFolderInChatInfo)
            toggle(XgConfig.HIDE_ARCHIVE_FROM_CHAT_LIST, R.string.XgHideArchive, onChange = { page, _ -> page.rebuildAll() })
        }
        section(R.string.XgUnreadSection) {
            toggle(XgConfig.UNREAD_CHATS_FIRST, R.string.XgUnreadChatsFirst, onChange = { _, _ -> UnreadFirstHelper.refresh() })
            toggle(XgConfig.UNREAD_CHATS_FIRST_PINNED, R.string.XgUnreadChatsFirstPinned, onChange = { _, _ -> UnreadFirstHelper.refresh() })
            toggle(XgConfig.UNREAD_CHATS_ALPHABETICAL, R.string.XgUnreadChatsAlphabetical, R.string.XgUnreadChatsAlphabeticalInfo, onChange = { _, _ -> UnreadFirstHelper.refresh() })
        }
        section(R.string.XgChatList) {
            custom(
                "dialogs-title-text", R.string.XgTitleText,
                build = { _, id -> UItem.asButton(id, LocaleController.getString(R.string.XgTitleText), DialogsSettingsHelper.titleTextLabel(XgConfig.DIALOGS_TITLE_TEXT.value)) },
                click = { page, view -> DialogsSettingsHelper.showTitleText(page, view) },
            )
            toggle(XgConfig.DIALOGS_TITLE_TEXT_OVERRIDE_ARCHIVE, R.string.XgTitleTextOverrideArchive, R.string.XgTitleTextOverrideArchiveInfo)
            slider(XgConfig.CHAT_LIST_AVATAR_PERCENT, R.string.XgChatListAvatarSize, 60f, 100f, 5f, format = { "${it.toInt()}%" })
            toggle(XgConfig.OLD_MENTION_INDICATOR, R.string.XgOldMentionIndicator, onChange = { page, _ -> page.rebuildAll() })
            custom(
                "pull-down-action", R.string.XgPullDownAction,
                build = { _, id -> UItem.asButton(id, LocaleController.getString(R.string.XgPullDownAction), DialogsSettingsHelper.pullDownActionLabel(XgConfig.PULL_DOWN_ACTION.value)) },
                click = { page, _ -> DialogsSettingsHelper.showPullDownAction(page) },
            )
            toggle(XgConfig.DISABLE_SWIPE_TO_UNARCHIVE, R.string.XgDisableSwipeToUnarchive)
            toggle(XgConfig.DISABLE_CHAT_SWIPE, R.string.XgDisableChatSwipe, R.string.XgDisableChatSwipeInfo)
            toggle(XgConfig.HIDE_CONTACTS_ON_TELEGRAM, R.string.XgHideContactsOnTelegram, R.string.XgHideContactsOnTelegramInfo)
            toggle(XgConfig.DISABLE_SWIPE_TO_HIDE_GENERAL_TOPIC, R.string.XgDisableSwipeToHideGeneralTopic)
            toggle(XgConfig.HIDE_BOT_WEBVIEW_DIALOGS, R.string.XgHideBotWebView, onChange = { page, _ -> page.rebuildAll() })
            toggle(XgConfig.INTERACTIVE_CHAT_PREVIEW, R.string.XgDisableChatPreviewExpand, R.string.XgDisableChatPreviewExpandInfo)
            toggle(XgConfig.CHAT_PREVIEW_BUTTONS, R.string.XgChatPreviewButtons, R.string.XgChatPreviewButtonsInfo)
            custom(
                "community-display-mode", R.string.XgCommunityDisplayMode,
                build = { _, id ->
                    UItem.asButton(
                        id,
                        R.drawable.xgram_profile_accounts,
                        LocaleController.getString(R.string.XgCommunityDisplayMode),
                        DialogsSettingsHelper.communityDisplayModeLabel(XgConfig.COMMUNITY_DISPLAY_MODE.value),
                    )
                },
                click = { page, _ -> DialogsSettingsHelper.showCommunityDisplayMode(page) },
            )
            toggle(XgConfig.LINKED_CHATS, R.string.XgLinkedChats, R.string.XgLinkedChatsInfo, experimental = true, onChange = { page, _ -> page.rebuildAll() })
            toggle(XgConfig.DIALOG_AVATAR_OPENS_PROFILE, R.string.XgDialogAvatarOpensProfile, R.string.XgDialogAvatarOpensProfileInfo)
            custom(
                "always-show-downloads", R.string.XgAlwaysShowDownloads,
                build = { _, id ->
                    val mode = if (XgConfig.HIDE_DOWNLOADS_BUTTON.value) 2 else if (XgConfig.ALWAYS_SHOW_DOWNLOADS.value) 1 else 0
                    val labels = listOf(R.string.XgMonetThemeAuto, R.string.XgAlwaysShowDownloadsInfo, R.string.XgHideDownloadsButtonInfo)
                    UItem.asButton(id, R.drawable.xg_download_arrow, LocaleController.getString(R.string.XgAlwaysShowDownloads), LocaleController.getString(labels[mode]))
                },
                click = { page, view ->
                    val mode = if (XgConfig.HIDE_DOWNLOADS_BUTTON.value) 2 else if (XgConfig.ALWAYS_SHOW_DOWNLOADS.value) 1 else 0
                    RadioItemOptions.show(page, view, listOf(R.string.XgMonetThemeAuto, R.string.XgAlwaysShowDownloadsInfo, R.string.XgHideDownloadsButtonInfo).map { LocaleController.getString(it) }, mode) { which ->
                        XgConfig.ALWAYS_SHOW_DOWNLOADS.value = which == 1
                        XgConfig.HIDE_DOWNLOADS_BUTTON.value = which == 2
                        page.refresh()
                    }
                },
            )
            toggle(
                XgConfig.HIDE_DIALOG_PREVIEW, R.string.XgHideDialogPreview, R.string.XgHideDialogPreviewInfo,
                onChange = { _, _ -> DialogPreviewHelper.refresh() },
            )
        }
        section(R.string.XgDialogsFab) {
            toggle(XgConfig.DIALOGS_FAB_HIDE, R.string.XgDialogsFabHide, onChange = { page, _ -> page.rebuildAll() })
            custom(
                "fab-main-action", R.string.XgDialogsFabMainAction,
                build = { _, id ->
                    UItem.asButton(
                        id,
                        R.drawable.xgram_add,
                        LocaleController.getString(R.string.XgDialogsFabMainAction),
                        DialogsFabHelper.Action.fromValue(XgConfig.DIALOGS_FAB_MAIN_ACTION.value).label(),
                    )
                },
                click = { page, view -> DialogsSettingsHelper.showFabAction(page, view, XgConfig.DIALOGS_FAB_MAIN_ACTION) },
            )
            custom(
                "fab-secondary-action", R.string.XgDialogsFabSecondaryAction,
                build = { _, id ->
                    UItem.asButton(
                        id,
                        LocaleController.getString(R.string.XgDialogsFabSecondaryAction),
                        DialogsFabHelper.Action.fromValue(XgConfig.DIALOGS_FAB_SECONDARY_ACTION.value).label(),
                    )
                },
                click = { page, view -> DialogsSettingsHelper.showFabAction(page, view, XgConfig.DIALOGS_FAB_SECONDARY_ACTION) },
            )
            toggle(XgConfig.DIALOGS_FAB_HIDE_ON_SCROLL, R.string.XgDialogsFabHideOnScroll)
            toggle(XgConfig.DIALOGS_FAB_LEFT_SIDE, R.string.XgDialogsFabLeftSide, onChange = { page, _ -> page.rebuildAll() })
        }

        section(R.string.XgLoginSection) {
            toggle(XgConfig.BOT_TOKEN_SIGNIN, R.string.XgBotTokenSignIn, R.string.XgBotTokenSignInInfo)
            toggle(XgConfig.TEST_SERVER_SIGNIN, R.string.XgTestServerSignIn, R.string.XgTestServerSignInInfo)
        }
    }

    val BOTTOM_TABS = schema("bottom-tabs", R.string.XgBottomTabs, R.drawable.xgram_dock_bottom) {
        section {
            custom(
                null, R.string.XgBottomTabs,
                build = BottomTabsSettings::previewItem,
            )
            toggle(
                XgConfig.BOTTOM_TABS_HIDE, R.string.XgBottomTabsHide, R.string.XgBottomTabsHideInfo,
                onChange = { page, _ ->
                    page.refresh()
                    page.rebuildAll()
                },
            )
        }
        section(visible = { !XgConfig.BOTTOM_TABS_HIDE.value }) {
            custom(
                "bottom-tabs-style", R.string.XgBottomTabsStyle,
                build = { _, id -> UItem.asButton(id, LocaleController.getString(R.string.XgBottomTabsStyle), BottomTabsSettings.styleLabel()) },
                click = BottomTabsSettings::showStyle,
            )
        }
        section(footerRes = R.string.XgBottomTabsOrderInfo, visible = { !XgConfig.BOTTOM_TABS_HIDE.value }) {
            reorder(
                "bottom-tabs-preview", R.string.XgBottomTabsOrder,
                build = { BottomTabsSettings.orderRows(it).build() },
                save = { page, entries -> BottomTabsSettings.orderRows(page).save(entries) },
            )
        }
        section(R.string.XgCategoryAppearance, visible = { !XgConfig.BOTTOM_TABS_HIDE.value }) {
            toggle(
                XgConfig.BOTTOM_TABS_COMPACT_MODE, R.string.XgCompactMode, R.string.XgCompactModeInfo,
                visible = { !MainTabsHelper.isV2 },
                onChange = { page, _ -> BottomTabsSettings.changed(page) },
            )
            slider(
                XgConfig.BOTTOM_TABS_LIFT, R.string.XgBottomTabsLift, 0f, 48f,
                format = { "${it.toInt()} dp" },
                visible = { MainTabsHelper.isCompact && !MainTabsHelper.isMaterial },
                onChanged = BottomTabsSettings::refreshPreview,
                onReleased = { page -> page.showRestart() },
            )
            toggle(
                XgConfig.BOTTOM_TABS_SHOW_TITLES, R.string.XgShowTabTitles,
                visible = { !MainTabsHelper.isCompact },
                onChange = { page, _ ->
                    BottomTabsSettings.refreshPreview(page)
                    page.showRestart()
                },
            )
            choice(
                XgConfig.BOTTOM_TABS_WIDTH, R.string.XgBottomTabsWidth,
                listOf(R.string.XgMonetThemeAuto, R.string.XgForwardHeaderModeCompact, R.string.XgBottomTabsWidthStandard, R.string.XgBottomTabsWidthWide),
                visible = { !MainTabsHelper.isMaterial },
                onChange = { page -> BottomTabsSettings.changed(page) },
            )
            toggle(
                XgConfig.BOTTOM_TABS_HIDE_BADGES, R.string.XgBottomTabsHideBadges,
                onChange = { page, _ -> BottomTabsSettings.changed(page) },
            )
            toggle(
                XgConfig.BOTTOM_TABS_HIDE_PROFILE_AVATAR, R.string.XgBottomTabsHideProfileAvatar,
                onChange = { page, _ -> BottomTabsSettings.changed(page) },
            )
            toggle(
                XgConfig.BOTTOM_TABS_HIDE_FADE, R.string.XgBottomTabsHideFade,
                onChange = { page, _ -> BottomTabsSettings.changed(page) },
            )
            slider(
                XgConfig.IOS_BOTTOM_BAR_TRANSPARENCY, R.string.XgIosBottomBarTransparency,
                0f, XgConfig.IOS_BOTTOM_BAR_MAX_TRANSPARENCY.toFloat(),
                format = { "${it.toInt()}%" },
                visible = { MainTabsHelper.isIos },
                onChanged = BottomTabsSettings::refreshPreview,
                onReleased = { com.xgram.helpers.theme.GlassGlareHelper.invalidateLiquidGlass() },
            )
        }
        section(visible = { !XgConfig.BOTTOM_TABS_HIDE.value }) {
            toggle(
                XgConfig.BOTTOM_TABS_SEARCH_SEPARATE, R.string.XgBottomTabsSeparateSearch, R.string.XgBottomTabsSeparateSearchInfo,
                visible = { !MainTabsHelper.isMaterial },
                onChange = BottomTabsSettings::onSeparateSearchChanged,
            )
            toggle(
                XgConfig.BOTTOM_TABS_HIDE_ON_SCROLL, R.string.XgBottomTabsHideOnScroll, R.string.XgBottomTabsHideOnScrollInfo,
                onChange = { page, _ -> BottomTabsSettings.refreshPreview(page) },
            )
            toggle(
                XgConfig.BOTTOM_TABS_DISABLE_PROFILE_SWIPE, R.string.XgBottomTabsDisableProfileSwipe, R.string.XgBottomTabsDisableProfileSwipeInfo,
            )
            custom(
                "start-tab", R.string.XgStartTab,
                build = { _, id -> UItem.asButton(id, LocaleController.getString(R.string.XgStartTab), BottomTabsSettings.startTabLabel()) },
                click = { page, _ -> BottomTabsSettings.showStartTab(page) },
            )
            toggle(
                XgConfig.BOTTOM_TABS_HIDE_TOP_SEARCH, R.string.XgBottomTabsHideTopSearch, R.string.XgBottomTabsHideTopSearchInfo,
                onChange = { page, _ -> page.showRestart() },
            )
            toggle(
                XgConfig.IOS_CHATS_TAB_RETURNS_TO_FIRST_FOLDER, R.string.XgIosChatsTabFirstFolder, R.string.XgIosChatsTabFirstFolderInfo,
                visible = { MainTabsHelper.isIos },
            )
        }
        section(visible = { !XgConfig.BOTTOM_TABS_HIDE.value }) {
            custom(
                "bottom-tabs-reset", R.string.XgMainTabsCustomizeReset,
                build = { _, id -> UItem.asButton(id, R.drawable.xgram_backup_reset, LocaleController.getString(R.string.XgMainTabsCustomizeReset)) },
                click = { page, _ -> BottomTabsSettings.resetMainTabs(page) },
            )
        }
    }

    val HOME = schema("home", R.string.XgHomeAndChatList, R.drawable.xgram_home) {
        section {
            link(R.string.XgChatList, R.drawable.xgram_chat_list, slug = "chat-list-open") { SchemaPageActivity(DIALOGS) }
            link(R.string.XgPillStack, R.drawable.xgram_layers, slug = "pill-stack-open") { PillStackSettingsActivity() }
            link(R.string.XgBookmarks, R.drawable.xgram_bookmarks, slug = "bookmarks-open") { BookmarksManagerActivity() }
            link(R.string.XgFeed, R.drawable.xgram_feed, slug = "feed-open") { FeedExcludedChannelsSettingsActivity() }
            link(R.string.XgBottomTabs, R.drawable.xgram_dock_bottom, slug = "bottom-tabs-open") { SchemaPageActivity(BOTTOM_TABS) }
        }
        section(R.string.XgMenus) {
            link(R.string.XgSideMenu, R.drawable.xgram_side_menu, slug = "drawer-menu-open") { DrawerMenuOrderActivity() }
            link(R.string.XgDialogsMenuOrder, R.drawable.xgram_compact_view, slug = "dialogs-menu-order") { DialogsMenuOrderActivity() }
        }
        section(R.string.XgRecentChats, R.string.XgRecentChatsStyleInfo) {
            toggle(
                XgConfig.RECENT_CHATS_ENABLED, R.string.XgRecentChats,
                onChange = { page, on ->
                    if (on) RecentChatsHelper.showInMenus()
                    page.refresh()
                    RecentChatsHelper.notifyChanged()
                },
            )
            choice(
                XgConfig.RECENT_CHATS_STYLE, R.string.XgRecentChatsStyle,
                listOf(
                    R.string.XgRecentChatsStylePopup,
                    R.string.XgRecentChatsStyleSidebar,
                    R.string.XgRecentChatsStylePage,
                    R.string.XgRecentChatsStyleStrip,
                ),
                visible = { XgConfig.RECENT_CHATS_ENABLED.value },
                onChange = { RecentChatsHelper.notifyChanged() },
            )
            custom(
                "recent-chats-limit", R.string.XgRecentChatsLimit,
                visible = { XgConfig.RECENT_CHATS_ENABLED.value },
                build = { _, id ->
                    UItem.asButton(id, LocaleController.getString(R.string.XgRecentChatsLimit), recentLimitLabel(XgConfig.RECENT_CHATS_LIMIT.value))
                },
                click = { page, view ->
                    RadioItemOptions.show(
                        page, view,
                        RECENT_LIMITS.map { recentLimitLabel(it) },
                        RECENT_LIMITS.indexOf(XgConfig.RECENT_CHATS_LIMIT.value).coerceAtLeast(0),
                    ) { which -> XgConfig.RECENT_CHATS_LIMIT.value = RECENT_LIMITS[which] }
                },
            )
            toggle(
                XgConfig.HIDE_RECENT_CHATS_SHORTCUTS, R.string.XgHideRecentChatsShortcuts, R.string.XgHideRecentChatsShortcutsInfo,
                visible = { XgConfig.RECENT_CHATS_ENABLED.value },
                onChange = { page, _ -> MediaDataController.getInstance(page.currentAccount).buildShortcuts() },
            )
            custom(
                "clear-recent-chats", R.string.XgClearRecentChats,
                visible = { XgConfig.RECENT_CHATS_ENABLED.value },
                build = { _, id ->
                    UItem.asButton(id, R.drawable.xgram_clear_recent_chats, LocaleController.getString(R.string.XgClearRecentChats)).also { it.red = true }
                },
                click = { page, _ ->
                    val ctx = page.parentActivity
                    if (ctx != null) {
                        AlertDialog.Builder(ctx, page.resourceProvider)
                            .setTitle(LocaleController.getString(R.string.XgClearRecentChats))
                            .setMessage(LocaleController.getString(R.string.XgClearRecentChatsAlert))
                            .setPositiveButton(LocaleController.getString(R.string.ClearButton).uppercase()) { _, _ ->
                                RecentChatsHelper.clearRecentDialogs(page.currentAccount)
                            }
                            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                            .makeRed(AlertDialog.BUTTON_POSITIVE)
                            .show()
                    }
                },
            )
        }
        section(R.string.XgOnlineDotsSection) {
            toggle(XgConfig.SHOW_ONLINE_INDICATOR, R.string.XgShowOnlineIndicator, R.string.XgShowOnlineIndicatorInfo)
            toggle(
                XgConfig.PRESENCE_COLOR_DOTS, R.string.XgOnlineDots, R.string.XgOnlineDotsInfo,
                visible = { XgConfig.SHOW_ONLINE_INDICATOR.value },
            )
            toggle(
                XgConfig.CHAT_PRESENCE_DOTS, R.string.XgChatOnlineDots, R.string.XgChatOnlineDotsInfo,
                visible = { XgConfig.SHOW_ONLINE_INDICATOR.value && XgConfig.PRESENCE_COLOR_DOTS.value },
            )
        }
        section(R.string.XgMutualContactSection) {
            toggle(XgConfig.SHOW_MUTUAL_CONTACT_ICON, R.string.XgShowMutualContactIcon, R.string.XgShowMutualContactIconInfo)
            toggle(
                XgConfig.SHOW_MUTUAL_CONTACT_IN_CHATS, R.string.XgShowMutualContactInChats, R.string.XgShowMutualContactInChatsInfo,
                visible = { XgConfig.SHOW_MUTUAL_CONTACT_ICON.value },
            )
            toggle(
                XgConfig.MUTUAL_CONTACT_ICON_LEFT, R.string.XgMutualContactIconLeft, R.string.XgMutualContactIconLeftInfo,
                visible = { XgConfig.SHOW_MUTUAL_CONTACT_ICON.value },
            )
        }
        section(R.string.XgSideMenu) {
            toggle(
                XgConfig.NAVIGATION_DRAWER, R.string.XgNavigationDrawer, R.string.XgNavigationDrawerInfo,
                onChange = { page, _ ->
                    page.refresh()
                    page.showRestart()
                },
            )
            toggle(
                XgConfig.DRAWER_BACK_GESTURE, R.string.XgDrawerBackGesture, R.string.XgDrawerBackGestureInfo,
                visible = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && XgConfig.NAVIGATION_DRAWER.value },
                onChange = { page, _ -> page.showRestart() },
            )
            toggle(
                XgConfig.DRAWER_KEEP_OPTIONS_MENU, R.string.XgDrawerKeepOptionsMenu, R.string.XgDrawerKeepOptionsMenuInfo,
                visible = { XgConfig.NAVIGATION_DRAWER.value },
                onChange = { page, _ -> page.showRestart() },
            )
            toggle(
                XgConfig.SHOW_DRAWER_ACCOUNTS, R.string.XgShowDrawerAccounts, R.string.XgShowDrawerAccountsInfo,
                visible = { XgConfig.NAVIGATION_DRAWER.value },
                onChange = { _, _ -> DrawerHelper.reloadItems() },
            )
            toggle(
                XgConfig.DRAWER_SHOW_BADGE, R.string.XgDrawerShowBadge, R.string.XgDrawerShowBadgeInfo,
                visible = { XgConfig.NAVIGATION_DRAWER.value },
                onChange = { _, _ -> NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged) },
            )
        }
    }

    val SYSTEM = schema("system", R.string.XgRootSystem, R.drawable.xgram_app_controls) {
        section {
            link(R.string.XgBackupSettings, R.drawable.xgram_cloud, slug = "backup-settings-open") { BackupSettingsActivity() }
            toggle(XgConfig.SYSTEM_MESSAGE_FONT_SCALE, R.string.XgSystemMessageFontScale, R.string.XgSystemMessageFontScaleInfo)
            link(R.string.XgCacheManagement, R.drawable.xgram_trash, slug = "additional-cache-management") { CacheManagementSettingsActivity() }
        }
        section(R.string.XgDeviceSection) {
            toggle(XgConfig.FORCE_NO_VIBRATION, R.string.XgForceNoVibration, R.string.XgForceNoVibrationInfo)
            toggle(XgConfig.DISABLE_CHAT_BUBBLES, R.string.XgDisableChatBubbles)
            toggle(XgConfig.MEMORY_TRIM, R.string.XgMemoryTrim, R.string.XgMemoryTrimInfo)
            toggle(
                XgConfig.LOCK_MAX_REFRESH_RATE, R.string.XgLockMaxRefreshRate, R.string.XgLockMaxRefreshRateInfo,
                onChange = { _, _ -> com.xgram.helpers.RefreshRateHelper.sync(org.telegram.ui.LaunchActivity.instance) },
            )
            custom(
                "performance-class", R.string.XgPerformanceClass,
                build = { _, id ->
                    UItem.asButton(
                        id,
                        LocaleController.getString(R.string.XgPerformanceClass),
                        performanceClassLabel(SharedConfig.getDevicePerformanceClass()),
                    )
                },
                click = { page, _ -> showPerformanceClassSelector(page) },
            )
            custom(
                "text-classifier-mode", R.string.XgTextClassifierMode,
                visible = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.P },
                build = { _, id ->
                    UItem.asButton(
                        id,
                        LocaleController.getString(R.string.XgTextClassifierMode),
                        textClassifierModeLabel(XgConfig.TEXT_CLASSIFIER_MODE.value),
                    )
                },
                click = { page, _ -> showTextClassifierModeSelector(page) },
            )
            custom(
                "selection-process-text", R.string.XgSelectionProcessText,
                build = { page, id ->
                    page.splitCheck(id, R.string.XgSelectionProcessText, R.string.XgSelectionProcessTextInfo, XgConfig.SELECTION_PROCESS_TEXT.value)
                },
                clickAt = { page, view, x ->
                    val isSwitch = if (LocaleController.isRTL) x < AndroidUtilities.dp(76f) else x > view.measuredWidth - AndroidUtilities.dp(76f)
                    if (isSwitch) {
                        val new = XgConfig.SELECTION_PROCESS_TEXT.toggle()
                        (view as? NotificationsCheckCell)?.isChecked = new
                    } else {
                        page.presentFragment(ProcessTextActivity())
                    }
                },
            )
        }
        section(R.string.XgMotion, R.string.XgAnimationSpeedInfo) {
            toggle(XgConfig.DISABLE_SCRIM_BLUR, R.string.XgDisableScrimBlur, R.string.XgDisableScrimBlurInfo, onChange = { page, _ -> page.refresh() })
            slider(
                XgConfig.SCRIM_BLUR_STRENGTH, R.string.XgScrimBlurStrength, 20f, 150f, 5f,
                format = { "${it.toInt()}%" },
                visible = { !XgConfig.DISABLE_SCRIM_BLUR.value },
            )
            toggle(XgConfig.REDUCE_MENU_MOTION, R.string.XgReduceMenuMotion, R.string.XgReduceMenuMotionInfo)
            toggle(XgConfig.SIMPLE_ATTACH_POPUP_ANIMATION, R.string.XgSimpleAttachPopupAnimation)
            toggle(XgConfig.OPTIMIZED_ATTACHMENT_MENU, R.string.XgOptimizedAttachmentMenu, R.string.XgOptimizedAttachmentMenuInfo)
            choice(
                XgConfig.PREDICTIVE_BACK_MODE, R.string.XgPredictiveBack,
                listOf(R.string.XgPredictiveBackOff, R.string.XgPredictiveBackStock, R.string.XgPredictiveBackMaterial3),
                visible = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE },
                onChange = { page -> page.showRestart() },
            )
            custom(
                "animation-speed", R.string.XgAnimationSpeed,
                build = build@{ page, id ->
                    val context = page.context ?: return@build UItem.asHeader(0, "")
                    val cell = page.remember(id) {
                        SliderCell(
                            context, min = 0.5f, max = 3f,
                            defaultValue = XgConfig.ANIMATION_SPEED.default,
                            initialValue = if (XgConfig.ANIMATION_SPEED.value >= 3f) 3f else XgConfig.ANIMATION_SPEED.value,
                            step = 0.05f,
                            title = LocaleController.getString(R.string.XgAnimationSpeed),
                            format = {
                                if (it >= 3f) LocaleController.getString(R.string.XgAnimationSpeedInstant)
                                else String.format("%.2fx", it)
                            },
                            onChanged = {
                                XgConfig.ANIMATION_SPEED.value = if (it >= 3f) 9999f else it
                                XgHooks.syncAnimationSpeed()
                            },
                        )
                    }
                    cell.updateColors()
                    UItem.asCustom(id, cell)
                },
            )
        }
    }

    val NETWORK = schema("network-notifications", R.string.XgNetworkAndNotifications, R.drawable.xgram_network_notifications) {
        section(R.string.XgPushHeader) {
            toggle(XgConfig.SILENCE_NON_CONTACTS, R.string.XgSilenceNonContacts, R.string.XgSilenceNonContactsInfo)
            toggle(XgConfig.IGNORE_MUTED_MENTIONS, R.string.XgIgnoreMutedMentions, R.string.XgIgnoreMutedMentionsInfo)
            custom(
                "additional-unified-push", R.string.XgUnifiedPush,
                build = { page, id ->
                    page.twoLineCheck(id, R.string.XgUnifiedPush, R.string.XgUnifiedPushInfo, UnifiedPushHelper.isEnabled(), true)
                },
                click = { page, _ -> PushSettingsHelper.toggleUnifiedPush(page) },
            )
            custom(
                "additional-background-service", R.string.XgBackgroundService,
                build = { page, id ->
                    page.twoLineCheck(id, R.string.XgBackgroundService, R.string.XgBackgroundServiceInfo, XgConfig.FOREGROUND_PUSH_SERVICE.value, false)
                },
                click = { page, view -> PushSettingsHelper.toggleBackgroundService(page, view) },
            )
            custom(
                "background-service-channel", R.string.XgBackgroundServiceHideNotification,
                visible = { XgConfig.FOREGROUND_PUSH_SERVICE.value && Build.VERSION.SDK_INT >= 26 },
                build = { _, id ->
                    UItem.asButton(
                        id,
                        R.drawable.xgram_service_notification,
                        LocaleController.getString(R.string.XgBackgroundServiceHideNotification),
                        LocaleController.getString(R.string.XgBackgroundServiceHideNotificationInfo),
                    )
                },
                click = { page, _ -> PushSettingsHelper.openServiceChannelSettings(page) },
            )
            custom(
                "unified-push-distributor", R.string.XgUnifiedPushDistributor,
                visible = { UnifiedPushHelper.isEnabled() },
                build = { _, id ->
                    UItem.asButton(
                        id,
                        R.drawable.xgram_push_distributor,
                        LocaleController.getString(R.string.XgUnifiedPushDistributor),
                        UnifiedPushHelper.currentDistributor()?.let(PushSettingsHelper::appLabel)
                            ?: LocaleController.getString(R.string.XgUnifiedPushNoDistributor),
                    )
                },
                click = { page, view -> PushSettingsHelper.pickDistributor(page, view) },
            )
            custom(
                "additional-unified-push-gateway", R.string.XgUnifiedPushGateway,
                visible = { UnifiedPushHelper.isEnabled() },
                build = { _, id ->
                    val gw = UnifiedPushHelper.getGateway()
                    val subtitle = when {
                        gw.isEmpty() -> LocaleController.getString(R.string.XgUnifiedPushGatewayDirect)
                        gw == UnifiedPushHelper.DEFAULT_GATEWAY -> "${LocaleController.getString(R.string.XgUnifiedPushGatewayDefault)} ($gw)"
                        else -> gw
                    }
                    UItem.asButton(id, R.drawable.xgram_push_gateway, LocaleController.getString(R.string.XgUnifiedPushGateway), subtitle)
                },
                click = { page, _ -> PushSettingsHelper.editGateway(page) },
            )

        }
        section(R.string.XgFasterDownloadsSection) {
            toggle(XgConfig.FASTER_DOWNLOADS, R.string.XgFasterDownloads)
            toggle(XgConfig.FASTER_UPLOADS, R.string.XgFasterUploads)
        }
        section(R.string.XgDownloadsAndNetwork) {
            toggle(
                XgConfig.AUTO_DISABLE_PROXY_ON_VPN, R.string.XgAutoDisableProxyOnVpn,
                onChange = { _, _ -> ProxyVpnHelper.reconcile() },
            )
            toggle(XgConfig.ALWAYS_SEND_VIDEOS_HD, R.string.XgAlwaysSendVideosHd, R.string.XgAlwaysSendVideosHdInfo)
            toggle(XgConfig.SEND_VIDEO_2K, R.string.XgSendVideo2k, R.string.XgSendVideo2kInfo)
            custom(
                "download-directory", R.string.XgDownloadDirectory,
                build = { _, id ->
                    UItem.asButton(id, R.drawable.xgram_download_folder, LocaleController.getString(R.string.XgDownloadDirectory), XgConfig.DOWNLOAD_DIRECTORY.value)
                },
                click = { page, view ->
                    RadioItemOptions.show(
                        page, view, DOWNLOAD_DIRECTORIES,
                        DOWNLOAD_DIRECTORIES.indexOf(XgConfig.DOWNLOAD_DIRECTORY.value),
                    ) { which ->
                        XgConfig.DOWNLOAD_DIRECTORY.value = DOWNLOAD_DIRECTORIES[which]
                        org.telegram.messenger.ImageLoader.getInstance().checkMediaPaths()
                        BulletinFactory.of(page)
                            .createSimpleBulletin(R.raw.chats_infotip, LocaleController.getString(R.string.XgDownloadDirectoryApplied))
                            .show()
                    }
                },
            )
            toggle(XgConfig.SAVE_FILENAME_DATE, R.string.XgSaveFilenameDate, R.string.XgSaveFilenameDateInfo)
        }
    }

    val PROXY = schema("proxy", R.string.XgProxyPage, R.drawable.xgram_proxy) {
        notice(R.string.XgProxyDisclaimer)
        section(R.string.XgProxyListHeader) {
            toggle(XgConfig.PROXY_LIST_TOOLS, R.string.XgProxyListTools, R.string.XgProxyListToolsInfo)
            toggle(XgConfig.PROXY_LIST_MENU, R.string.XgProxyListMenu, R.string.XgProxyListMenuInfo)
            toggle(XgConfig.PROXY_CONNECT_CHOICE, R.string.XgProxyConnectChoice, R.string.XgProxyConnectChoiceInfo)
            toggle(
                XgConfig.FREE_PROXIES, R.string.XgFreeProxies, R.string.XgFreeProxiesInfo,
                onChange = { _, on -> com.xgram.helpers.proxy.FreeProxiesHelper.setEnabled(on) },
            )
            toggle(XgConfig.PROXY_MENU_ROW, R.string.XgProxyMenuRow, R.string.XgProxyMenuRowInfo)
        }
        section(R.string.XgProxySubscriptionsHeader) {
            toggle(
                XgConfig.PROXY_SUBSCRIPTIONS, R.string.XgProxySubscriptions, R.string.XgProxySubscriptionsInfo,
                onChange = { _, on -> com.xgram.helpers.proxy.ProxySubscriptionsHelper.setEnabled(on) },
            )
            link(R.string.XgProxySubList, R.drawable.xgram_proxy_list, slug = "proxy-subscriptions") { ProxySubscriptionsScreen() }
        }
        section(R.string.XgProxyLinksHeader) {
            toggle(XgConfig.PROXY_LINK_ALERT, R.string.XgProxyLinkAlert, R.string.XgProxyLinkAlertInfo)
        }
        section(R.string.XgProxyRotationHeader) {
            toggle(
                XgConfig.PROXY_AGGRESSIVE_ROTATION, R.string.XgProxyAggressiveRotation, R.string.XgProxyAggressiveRotationInfo,
                onChange = { _, _ -> ProxyRotationHelper.onToggle() },
            )
        }
        section(R.string.XgProxyTunnelHeader) {
            toggle(
                XgConfig.ANTICENSOR_WS_TUNNEL, R.string.XgWsTunnel, R.string.XgWsTunnelInfo,
                onChange = { _, on -> CensorshipHelper.setTunnelEnabled(on) },
            )
            toggle(
                XgConfig.V2RAY_ENABLED, R.string.XgV2Ray, R.string.XgV2RayInfo,
                onChange = { _, on -> V2RayHelper.setEnabled(on) },
            )
            link(R.string.XgV2RayServers, R.drawable.xgram_proxy_vpn, slug = "v2ray-servers") { V2RayServersScreen() }
            toggle(
                XgConfig.LEAK_GUARD, R.string.XgLeakGuard, R.string.XgLeakGuardInfo,
                onChange = { _, on -> CensorshipHelper.setLeakGuardEnabled(on) },
            )
        }
        section(R.string.XgProxyRelatedHeader) {
            custom(
                "proxy-list-open", R.string.ProxySettings,
                build = { _, id -> UItem.asButton(id, R.drawable.xgram_proxy_list, LocaleController.getString(R.string.ProxySettings)) },
                click = { page, _ -> page.presentFragment(ProxyListActivity()) },
            )
            link(R.string.XgAutoDisableProxyOnVpn, R.drawable.xgram_proxy_vpn, slug = "proxy-vpn-open") {
                SchemaPageActivity(NETWORK).withHighlight(toggleId(NETWORK, XgConfig.AUTO_DISABLE_PROXY_ON_VPN))
            }
            link(R.string.XgHideProxySponsorChat, R.drawable.xgram_proxy_sponsor, slug = "proxy-sponsor-open") {
                SchemaPageActivity(RESTRICTED).withHighlight(toggleId(RESTRICTED, XgConfig.HIDE_PROXY_SPONSOR_CHAT))
            }
        }
    }

    private fun toggleId(schema: Schema, item: XgConfig.BoolItem): Int =
        schema.rows.firstOrNull { it is Row.Toggle && it.item === item }?.id ?: -1

    private val AVATAR_PREVIEW_KEY = XgUtils.generateId()

    val APPEARANCE = schema("appearance", R.string.XgCategoryAppearance, R.drawable.xgram_appearance) {
        section(R.string.XgTypographyAndIcons) {
            link(R.string.XgFonts, R.drawable.xgram_fonts, slug = "font") { FontsSettingsActivity() }
            link(R.string.XgIconReplacement, R.drawable.xgram_icon_pack, value = { IconPackHelper.getActivePacksSummary() }, slug = "icon-replacement") { IconPacksActivity() }
            custom(
                "notification-icon", R.string.XgNotificationIcon,
                build = build@{ page, id ->
                    val context = page.context ?: return@build UItem.asHeader(0, "")
                    UItem.asCustom(page.remember(id) { NotificationIconCell(context) { page.showRestart() } }).also { it.id = id }
                },
            )
        }
        section(R.string.XgDesignStyle) {
            link(R.string.XgIosSettings, R.drawable.xgram_ios_settings, value = { LocaleController.getString(R.string.XgIosSettingsInfo) }, slug = "ios-style-open") { IosStyleSettingsActivity() }
            link(R.string.XgMaterial3, R.drawable.xgram_material_three, value = { LocaleController.getString(R.string.XgMaterial3SettingsInfo) }, slug = "material3-open") { Material3SettingsActivity() }
            link(R.string.XgChatHeaderSettings, R.drawable.xgram_chat_header, slug = "chat-header-settings") { ChatHeaderSettingsActivity() }
            link(R.string.XgMessageDesign, R.drawable.xgram_message_design, slug = "message-design-open") { MessageDesignSettingsActivity() }
            group("center-titles", R.string.XgCenterTitles, onChange = { page, changed ->
                if (XgConfig.CENTER_TITLE_CHATS in changed && !XgConfig.CENTER_TITLE_CHATS.value) XgConfig.IOS_CHAT_HEADER.value = false
                if (XgConfig.CENTER_TITLE_PAGES in changed) page.rebuildAll()
                else if (XgConfig.CENTER_TITLE_DIALOGS in changed) page.rebuildSoft()
            }) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgCenterTitles),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgCenterTitleDialogs, XgConfig.CENTER_TITLE_DIALOGS),
                        ExpandableBoolGroup.Option(R.string.XgCenterTitleChats, XgConfig.CENTER_TITLE_CHATS),
                        ExpandableBoolGroup.Option(R.string.XgCenterTitlePages, XgConfig.CENTER_TITLE_PAGES),
                    ),
                    sectionId = id,
                )
            }
            group("non-island-ui", R.string.XgNonIslandUI, infoRes = R.string.XgNonIslandHint, onChange = { page, changed ->
                if (XgConfig.NON_ISLAND_HEADERS in changed) page.rebuildAll()
                else if (XgConfig.NON_ISLAND_FOLDERS_BAR in changed || XgConfig.NON_ISLAND_GLOBAL_SEARCH in changed || XgConfig.HIDE_FADE_VIEW in changed) page.rebuildSoft()
                if (XgConfig.NON_ISLAND_CHAT_ELEMENTS in changed) {
                    if (XgConfig.NON_ISLAND_CHAT_ELEMENTS.value) XgConfig.IOS_INPUT_APPEARANCE.value = false
                    XgHooks.syncChatInputRowHeight()
                }
            }) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgNonIslandUI),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgNonIslandFoldersBar, XgConfig.NON_ISLAND_FOLDERS_BAR),
                        ExpandableBoolGroup.Option(R.string.XgNonIslandSharedMediaTabs, XgConfig.NON_ISLAND_SHARED_MEDIA_TABS),
                        ExpandableBoolGroup.Option(R.string.XgNonIslandGlobalSearch, XgConfig.NON_ISLAND_GLOBAL_SEARCH),
                        ExpandableBoolGroup.Option(R.string.XgNonIslandChatElements, XgConfig.NON_ISLAND_CHAT_ELEMENTS),
                        ExpandableBoolGroup.Option(R.string.XgNonIslandHeaders, XgConfig.NON_ISLAND_HEADERS),
                        ExpandableBoolGroup.Option(R.string.XgHideFadeView, XgConfig.HIDE_FADE_VIEW),
                        ExpandableBoolGroup.Option(R.string.XgDisableProfileAvatarBlur, XgConfig.DISABLE_PROFILE_AVATAR_BLUR),
                    ),
                    sectionId = id,
                )
            }
            group("snowflakes", R.string.XgSnowflakes, onChange = { page, _ -> page.showRestartBulletin() }) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgSnowflakes),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgChatSnowflakes, XgConfig.CHAT_SNOWFLAKES),
                        ExpandableBoolGroup.Option(R.string.XgActionBarSnowflakes, XgConfig.ACTION_BAR_SNOWFLAKES),
                    ),
                    sectionId = id,
                )
            }
        }
        section(R.string.XgGlassAndEffects) {
            toggle(XgConfig.GLASS_MESSAGE_MENU, R.string.XgGlassMessageMenu, R.string.XgGlassMessageMenuInfo)
            toggle(XgConfig.GOOEY_AVATAR_ANIMATION, R.string.XgGooeyAvatar)
            custom(
                "glass-outline-style", R.string.XgGlassOutlineStyle,
                build = { _, id ->
                    UItem.asButton(
                        id,
                        LocaleController.getString(R.string.XgGlassOutlineStyle),
                        glassOutlineStyleLabel(XgConfig.GLASS_OUTLINE_STYLE.value),
                    )
                },
                click = { page, _ -> showGlassOutlineStyleSelector(page) },
            )
            custom(
                "header-blur-style", R.string.XgHeaderBlurStyle,
                build = { _, id ->
                    UItem.asButton(
                        id,
                        LocaleController.getString(R.string.XgHeaderBlurStyle),
                        headerBlurStyleLabel(XgConfig.HEADER_BLUR_STYLE.value),
                    )
                },
                click = { page, _ -> showHeaderBlurStyleSelector(page) },
            )
        }
        section {
            custom(
                null, 0,
                build = build@{ page, _ ->
                    val context = page.context ?: return@build UItem.asHeader(0, "")
                    UItem.asCustom(page.remember(AVATAR_PREVIEW_KEY) { AvatarCornerPreviewCell(context) }.also { it.updatePreview() })
                },
            )
            toggle(
                XgConfig.UNIFIED_AVATAR_RADIUS, R.string.XgUnifiedCornerRadius, R.string.XgUnifiedCornerRadiusInfo,
                onChange = { page, _ -> page.peek<AvatarCornerPreviewCell>(AVATAR_PREVIEW_KEY)?.updatePreview() },
            )
            toggle(
                XgConfig.HIDE_DIVIDERS, R.string.XgHideDividers, R.string.XgHideDividersInfo,
                onChange = { page, _ ->
                    page.rebuildAll()
                    page.rebuildSoft()
                },
            )
            toggle(XgConfig.ALLOW_CHAT_BLUR, R.string.XgAllowChatBlur, R.string.XgAllowChatBlurInfo)
            toggle(XgConfig.HIDE_CHANNEL_BAR_BUTTONS, R.string.XgHideChannelBarButtons, R.string.XgHideChannelBarButtonsInfo)
            toggle(XgConfig.PROFILE_SWIPE_BACK, R.string.XgProfileSwipeBack, R.string.XgProfileSwipeBackInfo)
        }
        section(R.string.XgLayout, R.string.XgTabletModeInfo) {
            choice(
                XgConfig.TABLET_MODE, R.string.XgTabletMode,
                listOf(R.string.XgTabletModeAuto, R.string.XgTabletModeOn, R.string.XgTabletModeOff),
                onChange = { page ->
                    page.refresh()
                    page.showRestart()
                },
            )
        }
    }

    val ANNOYANCES = schema("annoyances", R.string.XgAnnoyances, R.drawable.xgram_hide_clutter) {
        section {
            link(R.string.XgRegexFilter, R.drawable.xgram_regex_filter, slug = "regex-filter-open") { RegexFilterSettingsActivity() }
        }
        section(R.string.XgAnnoyancesChats) {
            group("hide-bottom-bar", R.string.XgHideBottomBar) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgHideBottomBar),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideBottomBarJoined, XgConfig.HIDE_BOTTOM_BAR_JOINED),
                        ExpandableBoolGroup.Option(R.string.XgHideBottomBarNonJoinedGroups, XgConfig.HIDE_BOTTOM_BAR_NON_JOINED_GROUPS),
                        ExpandableBoolGroup.Option(R.string.XgHideBottomBarReplies, XgConfig.HIDE_BOTTOM_BAR_REPLIES),
                        ExpandableBoolGroup.Option(R.string.XgHideBottomBarPinned, XgConfig.HIDE_BOTTOM_BAR_PINNED),
                    ),
                    sectionId = id,
                )
            }
            toggle(XgConfig.HIDE_BOTTOM_BAR_NON_JOINED, R.string.XgHideJoinBar, R.string.XgHideJoinBarInfo)
            group("hide-bot-slash", R.string.XgHideBotSlash) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgHideBotSlash),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideBotSlashGroups, XgConfig.HIDE_BOT_SLASH_GROUPS),
                        ExpandableBoolGroup.Option(R.string.XgHideBotSlashBots, XgConfig.HIDE_BOT_SLASH_BOTS),
                    ),
                    sectionId = id,
                )
            }
            toggle(XgConfig.HIDE_BOT_WEBVIEW_INPUT, R.string.XgHideBotWebView)
            toggle(XgConfig.HIDE_SEND_AS_PICKER, R.string.XgHideSendAsPicker, R.string.XgHideSendAsPickerInfo)
            toggle(XgConfig.HIDE_CALL_ACTION_BUTTON, R.string.XgHideCallActionButton)
            toggle(XgConfig.HIDE_REACTIONS_ENTRY, R.string.XgHideReactionEntry, R.string.XgHideReactionEntryInfo)
        }
        section {
            group("customize-messages", R.string.XgCustomizeMessages) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgCustomizeMessages),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideReplyBackground, XgConfig.HIDE_REPLY_BACKGROUND),
                        ExpandableBoolGroup.Option(R.string.XgDisableReplyCustomColors, XgConfig.DISABLE_REPLY_CUSTOM_COLORS),
                        ExpandableBoolGroup.Option(R.string.XgHideReplyBackgroundEmoji, XgConfig.HIDE_REPLY_BACKGROUND_EMOJI),
                    ),
                    sectionId = id,
                )
            }
            group("hide-stories", R.string.XgAnnoyancesStories, onChange = { page, _ -> page.notifyAllAccounts(NotificationCenter.storiesUpdated) }) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgAnnoyancesStories),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideStories, XgConfig.HIDE_STORIES),
                        ExpandableBoolGroup.Option(R.string.XgHideStoryAvatars, XgConfig.HIDE_STORY_AVATARS),
                        ExpandableBoolGroup.Option(R.string.XgDisableOverscrollStory, XgConfig.DISABLE_OVERSCROLL_STORY),
                        ExpandableBoolGroup.Option(R.string.XgHideRepostToStory, XgConfig.HIDE_REPOST_TO_STORY),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileStoryButton, XgConfig.HIDE_PROFILE_STORY_BUTTON),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileStoriesTab, XgConfig.HIDE_PROFILE_STORIES_TAB),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileMenuArchivedStories, XgConfig.HIDE_PROFILE_MENU_ARCHIVED_STORIES),
                    ),
                    sectionId = id,
                )
            }
            group("hide-profile", R.string.XgAnnoyancesProfile) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgAnnoyancesProfile),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideStarsRating, XgConfig.HIDE_STARS_RATING),
                        ExpandableBoolGroup.Option(R.string.XgHideVerificationBadge, XgConfig.HIDE_VERIFICATION_BADGE),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileColorfulBackground, XgConfig.HIDE_PROFILE_COLORFUL_BACKGROUND),
                        ExpandableBoolGroup.Option(R.string.XgHideGiftsAroundAvatar, XgConfig.HIDE_GIFTS_AROUND_AVATAR),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileIcons, XgConfig.HIDE_PROFILE_ICONS),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileLiveActionsButton, XgConfig.HIDE_PROFILE_LIVE_ACTIONS_BUTTON),
                    ),
                    sectionId = id,
                )
            }
            group("hide-gifts", R.string.XgAnnoyancesGifts, onChange = { page, changed -> if (XgConfig.HIDE_GIFT_CARDS_IN_CHAT in changed || XgConfig.HIDE_GIVEAWAYS in changed) page.showRestart() }) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgAnnoyancesGifts),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideProfileGiftsTab, XgConfig.HIDE_PROFILE_GIFTS_TAB),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileGiftButton, XgConfig.HIDE_PROFILE_GIFT_BUTTON),
                        ExpandableBoolGroup.Option(R.string.XgHideProfileMenuSendGift, XgConfig.HIDE_PROFILE_MENU_SEND_GIFT),
                        ExpandableBoolGroup.Option(R.string.XgHideGiftButtonInput, XgConfig.HIDE_GIFT_BUTTON_INPUT),
                        ExpandableBoolGroup.Option(R.string.XgHideGiftCardsInChat, XgConfig.HIDE_GIFT_CARDS_IN_CHAT),
                        ExpandableBoolGroup.Option(R.string.XgHideGiftAuctionsHint, XgConfig.HIDE_GIFT_AUCTIONS_HINT),
                        ExpandableBoolGroup.Option(R.string.XgHideGiveaways, XgConfig.HIDE_GIVEAWAYS),
                    ),
                    sectionId = id,
                )
            }
            group("hide-premium", R.string.XgAnnoyancesPremium) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgAnnoyancesPremium),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHidePremiumBadge, XgConfig.HIDE_PREMIUM_BADGE),
                        ExpandableBoolGroup.Option(R.string.XgHideCollectibleStatus, XgConfig.HIDE_COLLECTIBLE_STATUS),
                        ExpandableBoolGroup.Option(R.string.XgHideAttachPremiumBadges, XgConfig.HIDE_ATTACH_PREMIUM_BADGES),
                        ExpandableBoolGroup.Option(R.string.XgHideEmojiPremiumUpsell, XgConfig.HIDE_EMOJI_PREMIUM_UPSELL),
                        ExpandableBoolGroup.Option(R.string.XgHideCaptionLimitUpsell, XgConfig.HIDE_CAPTION_LIMIT_UPSELL),
                        ExpandableBoolGroup.Option(R.string.XgHidePaidReactionUpsell, XgConfig.HIDE_PAID_REACTION_UPSELL),
                    ),
                    sectionId = id,
                )
            }
            group("hide-interface", R.string.XgAnnoyancesInterface) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgAnnoyancesInterface),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideTrendingStickers, XgConfig.HIDE_TRENDING_STICKERS),
                        ExpandableBoolGroup.Option(R.string.XgHideGroupStickerPack, XgConfig.HIDE_GROUP_STICKER_PACK),
                        ExpandableBoolGroup.Option(R.string.XgHideHashtagSuggestions, XgConfig.HIDE_HASHTAG_SUGGESTIONS),
                        ExpandableBoolGroup.Option(R.string.XgHideRichEditorButton, XgConfig.HIDE_RICH_EDITOR_BUTTON),
                    ),
                    sectionId = id,
                )
            }
            group("hide-channels", R.string.XgAnnoyancesChannels, onChange = { page, changed -> if (XgConfig.HIDE_CHANNEL_RECOMMENDATIONS in changed) page.showRestart() }) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgAnnoyancesChannels),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideSimilarChannelsTab, XgConfig.HIDE_SIMILAR_CHANNELS_TAB),
                        ExpandableBoolGroup.Option(R.string.XgHideChannelRecommendations, XgConfig.HIDE_CHANNEL_RECOMMENDATIONS),
                        ExpandableBoolGroup.Option(R.string.XgHideChannelShareButton, XgConfig.HIDE_CHANNEL_SHARE_BUTTON),
                        ExpandableBoolGroup.Option(R.string.XgHidePsaPromoChat, XgConfig.HIDE_PSA_PROMO_CHAT),
                    ),
                    sectionId = id,
                )
            }
        }
        section(R.string.XgAnnoyancesAi) {
            group("hide-ai-features", R.string.XgHideAiFeatures) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgHideAiFeatures),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideMessageSummary, XgConfig.HIDE_MESSAGE_SUMMARY),
                        ExpandableBoolGroup.Option(R.string.XgHideIvSummary, XgConfig.HIDE_IV_SUMMARY),
                    ),
                    sectionId = id,
                )
            }
        }
        section(R.string.XgAnnoyancesHints) {
            group("hide-suggestions", R.string.XgHideSuggestions) { id ->
                ExpandableBoolGroup(
                    LocaleController.getString(R.string.XgHideSuggestions),
                    listOf(
                        ExpandableBoolGroup.Option(R.string.XgHideSuggestionBirthdaySetup, XgConfig.HIDE_SUGGESTION_BIRTHDAY_SETUP),
                        ExpandableBoolGroup.Option(R.string.XgHideSuggestionBirthdayContacts, XgConfig.HIDE_SUGGESTION_BIRTHDAY_CONTACTS),
                        ExpandableBoolGroup.Option(R.string.XgHideSuggestionPassword, XgConfig.HIDE_SUGGESTION_PASSWORD),
                        ExpandableBoolGroup.Option(R.string.XgHideSuggestionPhone, XgConfig.HIDE_SUGGESTION_PHONE),
                        ExpandableBoolGroup.Option(R.string.XgHideSuggestionPremium, XgConfig.HIDE_SUGGESTION_PREMIUM),
                        ExpandableBoolGroup.Option(R.string.XgHideSuggestionCustom, XgConfig.HIDE_SUGGESTION_CUSTOM),
                    ),
                    sectionId = id,
                )
            }
            toggle(XgConfig.HIDE_CACHE_HINT, R.string.XgHideCacheHint)
            toggle(XgConfig.DISABLE_CONTACTS_PERMISSION_NAG, R.string.XgDisableContactsPermissionNag, R.string.XgDisableContactsPermissionNagInfo)
            toggle(XgConfig.DISABLE_LOCKSCREEN_PERMISSION_NAG, R.string.XgDisableLockscreenPermissionNag, R.string.XgDisableLockscreenPermissionNagInfo)
            toggle(XgConfig.DISABLE_CALL_RATING, R.string.XgDisableCallRating, R.string.XgDisableCallRatingInfo)
            custom(
                "clear-hints", R.string.XgClearHints,
                build = { _, id -> UItem.asButton(id, LocaleController.getString(R.string.XgClearHints)) },
                click = { page, _ -> clearHints(page) },
            )
        }
    }

    private fun clearHints(page: SchemaPageActivity) {
        SharedConfig.dayNightWallpaperSwitchHint = 99
        SharedConfig.increaseTextSelectionHintShowed()
        SharedConfig.increaseDayNightWallpaperSiwtchHint()
        SharedConfig.increaseScheduledOrNoSoundHintShowed()
        SharedConfig.increaseScheduledHintShowed()
        SharedConfig.incrementCallEncryptionHintDisplayed(99)
        SharedConfig.forwardingOptionsHintHintShowed()
        SharedConfig.setStickersReorderingHintUsed(true)
        SharedConfig.removeTextSelectionHint()
        SharedConfig.replyingOptionsHintHintShowed()
        SharedConfig.removeScheduledOrNoSoundHint()
        SharedConfig.removeScheduledHint()
        SharedConfig.removeLockRecordAudioVideoHint()
        SharedConfig.setStoriesReactionsLongPressHintUsed(true)
        SharedConfig.setStoriesIntroShown(true)
        SharedConfig.updateMessageSeenHintCount(0)
        SharedConfig.updateEmojiInteractionsHintCount(0)
        SharedConfig.updateDayNightThemeSwitchHintCount(0)
        SharedConfig.updateStealthModeSendMessageConfirm(0)
        MessagesController.getGlobalMainSettings().edit {
            putInt("channelsuggesthint2", 99)
            putInt("hidecallshint", 99)
            putInt("savedsearchhint", 99)
            putInt("savedhint", 99)
            putInt("voicepausehint", 99)
            putInt("aihintshown", 99)
            putInt("voiceoncehint", 99)
            putInt("viewoncehint", 99)
            putInt("multistorieshint", 99)
            putInt("taptostoryhighlighthint", 99)
            putInt("searchpostsnew", 99)
            putInt("storydualhint", 99)
            putInt("storysvddualhint", 99)
            putInt("storyhint2", 99)
            putInt("proximityhint", 99)
            putInt("transcribeButtonPressed", 99)
            putInt("taptostorysoundhint", 99)
            putInt("showchattagsinfo", 0)
            putInt("speedhint", -15)
            putBoolean("monetizationadshint", true)
            putBoolean("groupEmojiPackHintShown", true)
            putBoolean("seekSpeedHintShowed", true)
            putBoolean("storyprvhint", true)
            putBoolean("gifhint", true)
            putBoolean("archivehint_l", true)
            putBoolean("reminderhint", true)
            putBoolean("bganimationhint", true)
            putBoolean("themehint", true)
            putBoolean("filterhint", true)
            putBoolean("bizbothint", true)
            putBoolean("privacyAlertShowed", true)
            putBoolean("archivehint", false)
            putBoolean("storyhint", false)
            putBoolean("trimvoicehint", false)
        }
        HintsController.Hint.ChannelGiftHint.doNotShowAgain()
        HintsController.Hint.AccountSwitchHint.doNotShowAgain()
        HintsController.Hint.RoundHintChannel2.doNotShowAgain()
        HintsController.Hint.ChannelSuggestHint.doNotShowAgain()
        HintsController.Hint.GroupEmojiPackHintShown.doNotShowAgain()
        HintsController.Hint.RoundHint2.doNotShowAgain()
        XgConfig.VOICE_HINT_SHOWN.value = true;
        BulletinFactory.of(page)
            .createSimpleBulletin(
                R.raw.chats_infotip,
                LocaleController.getString(R.string.XgClearHintsDone)
            )
            .show()

    }

    private val MENTION_SEPARATORS = listOf(", ", ". ", ": ", "")

    private fun mentionSeparatorLabel(value: String): String = when (value) {
        ", " -> LocaleController.getString(R.string.XgMentionSepComma)
        ". " -> LocaleController.getString(R.string.XgMentionSepPeriod)
        ": " -> LocaleController.getString(R.string.XgMentionSepColon)
        "" -> LocaleController.getString(R.string.XgMentionSepSpace)
        else -> value.trim()
    }

    private fun openBlockedExtraPicker(page: SchemaPageActivity) {
        val args = Bundle().apply {
            putBoolean("isNeverShare", true)
            putInt("chatAddType", 2)
            putBoolean("xg_allowChannels", true)
        }
        val fragment = GroupCreateActivity(args)
        fragment.select(ArrayList(BlockedMessagesHelper.getExtraHidden(page.currentAccount)), false, false)
        fragment.setDelegate { _, _, ids ->
            BlockedMessagesHelper.setExtraHidden(page.currentAccount, ids)
            page.refresh()
        }
        page.presentFragment(fragment)
    }

    private fun showDoubleTapSelector(page: SchemaPageActivity, anchor: View, context: DoubleTapContext) {
        val actions = DoubleTapAction.available(context)
        val config = when (context) {
            DoubleTapContext.INCOMING -> XgConfig.DOUBLE_TAP_ACTION_INCOMING
            DoubleTapContext.OUTGOING -> XgConfig.DOUBLE_TAP_ACTION_OUTGOING
            DoubleTapContext.CHANNEL -> XgConfig.DOUBLE_TAP_ACTION_CHANNEL
        }
        val inheritable = context == DoubleTapContext.CHANNEL
        val offset = if (inheritable) 1 else 0
        val labels = ArrayList<CharSequence>()
        if (inheritable) labels.add(LocaleController.getString(R.string.XgSameAsIncoming))
        actions.mapTo(labels) { it.label() }
        val selected = if (inheritable && config.value == DoubleTapActionHelper.INHERIT_INCOMING) {
            0
        } else {
            actions.indexOfFirst { it.value == config.value }.coerceAtLeast(0) + offset
        }
        RadioItemOptions.show(page, anchor, labels, selected) { which ->
            config.value = if (inheritable && which == 0) {
                DoubleTapActionHelper.INHERIT_INCOMING
            } else {
                actions.getOrNull(which - offset)?.value ?: return@show
            }
        }
    }

    private fun channelActionLabel(): CharSequence {
        val value = XgConfig.DOUBLE_TAP_ACTION_CHANNEL.value
        if (value == DoubleTapActionHelper.INHERIT_INCOMING) return LocaleController.getString(R.string.XgSameAsIncoming)
        return DoubleTapAction.fromValue(value, DoubleTapContext.CHANNEL).label()
    }

    private fun trackingSourceRow(page: SchemaPageActivity, key: Int): TextDetailSettingsCell? {
        val context = page.context ?: return null
        val cell = page.remember(key) {
            TextDetailSettingsCell(context).also { c ->
                c.setBackground(
                    Theme.createSelectorWithBackgroundDrawable(
                        Theme.getColor(Theme.key_windowBackgroundWhite),
                        Theme.getColor(Theme.key_listSelector),
                    )
                )
                c.setOnClickListener { showStripTrackingParamsOptions(page, key, it) }
                c.setOnLongClickListener { showStripTrackingParamsOptions(page, key, it); true }
            }
        }
        cell.setTextAndValue(
            LocaleController.getString(R.string.XgStripTrackingParamsSourceRow),
            LocaleController.formatString(R.string.XgStripTrackingParamsSource, UrlCleanerHelper.lastUpdated ?: "?"),
            false,
        )
        return cell
    }

    private fun showStripTrackingParamsOptions(page: SchemaPageActivity, key: Int, anchor: View) {
        val scrim = (anchor.parent as? View) ?: anchor
        val opts = ItemOptions.makeOptions(page, scrim)
            .setLongPressSelectionEnabled(false)
            .add(R.drawable.msg_download, LocaleController.getString(R.string.XgStripTrackingParamsUpdate)) {
                fetchLatestStripTrackingParams(page)
            }
        if (UrlCleanerHelper.isUsingOverride) {
            opts.add(R.drawable.msg_delete, LocaleController.getString(R.string.XgStripTrackingParamsRevert)) {
                UrlCleanerHelper.resetToBundled()
                Utilities.globalQueue.postRunnable {
                    UrlCleanerHelper.preload()
                    AndroidUtilities.runOnUIThread { page.refresh() }
                }
            }
        }
        opts.show()
    }

    private fun fetchLatestStripTrackingParams(page: SchemaPageActivity) {
        Utilities.globalQueue.postRunnable {
            val result = runCatching { UrlCleanerHelper.fetchLatest() }
            UrlCleanerHelper.preload()
            AndroidUtilities.runOnUIThread {
                page.refresh()
                val bulletin = BulletinFactory.of(page)
                result.fold(
                    onSuccess = { updated ->
                        val msg = if (updated) R.string.XgStripTrackingParamsUpdated else R.string.XgStripTrackingParamsAlreadyLatest
                        bulletin.createSimpleBulletin(R.raw.contact_check, LocaleController.getString(msg)).show()
                    },
                    onFailure = { err ->
                        bulletin.createSimpleBulletin(
                            R.raw.error,
                            LocaleController.getString(R.string.XgStripTrackingParamsUpdateFailed),
                            err.message ?: "",
                        ).show()
                    },
                )
            }
        }
    }

    private val RECENT_LIMITS = listOf(25, 100, 500, 0)

    private fun recentLimitLabel(limit: Int): String =
        if (limit <= 0) LocaleController.getString(R.string.XgRecentChatsLimitUnlimited) else limit.toString()

    private fun performanceClassLabel(value: Int): String = when (value) {
        SharedConfig.PERFORMANCE_CLASS_HIGH -> LocaleController.getString(R.string.XgPerformanceClassHigh)
        SharedConfig.PERFORMANCE_CLASS_AVERAGE -> LocaleController.getString(R.string.XgPerformanceClassAverage)
        else -> LocaleController.getString(R.string.XgPerformanceClassLow)
    }

    private fun textClassifierModeLabel(value: Int): String = when (value) {
        XgConfig.TextClassifierModeItem.NATIVE -> LocaleController.getString(R.string.XgTextClassifierModeNative)
        XgConfig.TextClassifierModeItem.OFF -> LocaleController.getString(R.string.XgTextClassifierModeOff)
        else -> LocaleController.getString(R.string.XgTextClassifierModeImproved)
    }

    private fun showPerformanceClassSelector(page: SchemaPageActivity) {
        val context = page.context ?: return
        val measuredClass = SharedConfig.measureDevicePerformanceClass()
        val values = intArrayOf(
            SharedConfig.PERFORMANCE_CLASS_HIGH,
            SharedConfig.PERFORMANCE_CLASS_AVERAGE,
            SharedConfig.PERFORMANCE_CLASS_LOW,
        )
        page.showDialog(
            RadioDialogBuilder(context, page.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgPerformanceClass))
                .setSubtitle(LocaleController.getString(R.string.XgPerformanceClassInfo))
                .setItems(
                    values.map {
                        RadioDialogBuilder.Item(
                            performanceClassLabel(it),
                            if (it == measuredClass) LocaleController.getString(R.string.XgPerformanceClassMeasured) else null,
                        )
                    },
                    values.indexOf(SharedConfig.getDevicePerformanceClass()),
                ) { _, which ->
                    val newClass = values[which]
                    SharedConfig.overrideDevicePerformanceClass(if (newClass == measuredClass) -1 else newClass)
                    page.refresh()
                }.create()
        )
    }

    private fun glassOutlineStyleLabel(style: Int): String = when (style) {
        XgConfig.GLASS_OUTLINE_SOLID -> LocaleController.getString(R.string.XgGlassOutlineSolid)
        XgConfig.GLASS_OUTLINE_HIDDEN -> LocaleController.getString(R.string.XgGlassOutlineHidden)
        else -> LocaleController.getString(R.string.XgGlassOutlineGlare)
    }

    private fun headerBlurStyleLabel(style: Int): String = when (style) {
        XgConfig.HEADER_BLUR_PROGRESSIVE -> LocaleController.getString(R.string.XgHeaderBlurProgressive)
        XgConfig.HEADER_BLUR_FADE -> LocaleController.getString(R.string.XgHeaderBlurFade)
        else -> LocaleController.getString(R.string.XgHeaderBlurDefault)
    }

    private fun showGlassOutlineStyleSelector(page: SchemaPageActivity) {
        val context = page.context ?: return
        val values = intArrayOf(
            XgConfig.GLASS_OUTLINE_GLARE,
            XgConfig.GLASS_OUTLINE_SOLID,
            XgConfig.GLASS_OUTLINE_HIDDEN,
        )
        val items = listOf(
            RadioDialogBuilder.Item(LocaleController.getString(R.string.XgGlassOutlineGlare)),
            RadioDialogBuilder.Item(LocaleController.getString(R.string.XgGlassOutlineSolid)),
            RadioDialogBuilder.Item(LocaleController.getString(R.string.XgGlassOutlineHidden)),
        )
        page.showDialog(
            RadioDialogBuilder(context, page.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgGlassOutlineStyle))
                .setItems(items, values.indexOf(XgConfig.GLASS_OUTLINE_STYLE.value).coerceAtLeast(0)) { _, which ->
                    val newValue = values[which]
                    if (XgConfig.GLASS_OUTLINE_STYLE.value == newValue) return@setItems
                    XgConfig.GLASS_OUTLINE_STYLE.value = newValue
                    page.refresh()
                    page.showRestart()
                }.create()
        )
    }

    private fun showHeaderBlurStyleSelector(page: SchemaPageActivity) {
        val context = page.context ?: return
        val values = intArrayOf(
            XgConfig.HEADER_BLUR_DEFAULT,
            XgConfig.HEADER_BLUR_PROGRESSIVE,
            XgConfig.HEADER_BLUR_FADE,
        )
        val items = listOf(
            RadioDialogBuilder.Item(LocaleController.getString(R.string.XgHeaderBlurDefault)),
            RadioDialogBuilder.Item(
                LocaleController.getString(R.string.XgHeaderBlurProgressive),
                LocaleController.getString(R.string.XgHeaderBlurProgressiveInfo),
            ),
            RadioDialogBuilder.Item(
                LocaleController.getString(R.string.XgHeaderBlurFade),
                LocaleController.getString(R.string.XgHeaderBlurFadeInfo),
            ),
        )
        page.showDialog(
            RadioDialogBuilder(context, page.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgHeaderBlurStyle))
                .setItems(items, values.indexOf(XgConfig.HEADER_BLUR_STYLE.value).coerceAtLeast(0)) { _, which ->
                    val newValue = values[which]
                    if (XgConfig.HEADER_BLUR_STYLE.value == newValue) return@setItems
                    XgConfig.HEADER_BLUR_STYLE.value = newValue
                    page.refresh()
                    page.showRestart()
                }.create()
        )
    }

    private fun showTextClassifierModeSelector(page: SchemaPageActivity) {
        val context = page.context ?: return
        val values = intArrayOf(
            XgConfig.TextClassifierModeItem.NATIVE,
            XgConfig.TextClassifierModeItem.IMPROVED,
            XgConfig.TextClassifierModeItem.OFF,
        )
        val items = listOf(
            RadioDialogBuilder.Item(LocaleController.getString(R.string.XgTextClassifierModeNative)),
            RadioDialogBuilder.Item(
                LocaleController.getString(R.string.XgTextClassifierModeImproved),
                LocaleController.getString(R.string.XgTextClassifierModeImprovedInfo),
            ),
            RadioDialogBuilder.Item(
                LocaleController.getString(R.string.XgTextClassifierModeOff),
                LocaleController.getString(R.string.XgTextClassifierModeOffInfo),
            ),
        )
        page.showDialog(
            RadioDialogBuilder(context, page.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgTextClassifierMode))
                .setSubtitle(LocaleController.getString(R.string.XgTextClassifierModeInfo))
                .setItems(items, values.indexOf(XgConfig.TEXT_CLASSIFIER_MODE.value).coerceAtLeast(0)) { _, which ->
                    val newValue = values[which]
                    if (XgConfig.TEXT_CLASSIFIER_MODE.value == newValue) return@setItems
                    XgConfig.TEXT_CLASSIFIER_MODE.value = newValue
                    page.refresh()
                    page.showRestart()
                }.create()
        )
    }
}
