package com.xgram.ui.settings

import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import com.xgram.XgConfig
import com.xgram.helpers.XgUtils
import com.xgram.helpers.dialogs.DialogsFabHelper
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.UItem

object DialogsSettingsHelper {
    private val KEY_FILTER_PREVIEW = XgUtils.generateId()

    fun filterPreview(page: SchemaPageActivity): FilterTabsPreviewCell? = page.peek(KEY_FILTER_PREVIEW)

    fun filterPreviewItem(page: SchemaPageActivity, id: Int): UItem {
        val existing = filterPreview(page)
        val cell = existing ?: page.remember(KEY_FILTER_PREVIEW) { FilterTabsPreviewCell(page.context) }
        if (existing != null) cell.refresh()
        return UItem.asCustom(id, cell)
    }

    fun resetUnreadCounters() {
        // xgram: resetAllUnreadCounters dispatches updateInterfaces so DialogsActivity and MainTabsActivity update
        for (i in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            if (!UserConfig.getInstance(i).isClientActivated) continue
            val storage = MessagesStorage.getInstance(i)
            storage.storageQueue.postRunnable {
                try {
                    storage.resetAllUnreadCounters(false)
                } catch (t: Throwable) {
                    org.telegram.messenger.FileLog.e("xg dialogs: reset unread counters failed", t)
                }
            }
        }
    }

    fun foldersDisplayLabel(): String = LocaleController.getString(
        when (XgConfig.FOLDERS_DISPLAY_MODE.value) {
            XgConfig.FoldersDisplayModeItem.TITLES_AND_ICONS -> R.string.XgShowOnTabsMix
            XgConfig.FoldersDisplayModeItem.ICONS_ONLY -> R.string.XgShowOnTabsIcons
            else -> R.string.XgShowOnTabsTitles
        }
    )

    fun showFoldersDisplayMode(page: SchemaPageActivity, view: View) {
        RadioItemOptions.show(
            page, view,
            listOf(
                LocaleController.getString(R.string.XgShowOnTabsTitles),
                LocaleController.getString(R.string.XgShowOnTabsIcons),
                LocaleController.getString(R.string.XgShowOnTabsMix),
            ),
            when (XgConfig.FOLDERS_DISPLAY_MODE.value) {
                XgConfig.FoldersDisplayModeItem.ICONS_ONLY -> 1
                XgConfig.FoldersDisplayModeItem.TITLES_AND_ICONS -> 2
                else -> 0
            },
        ) { which ->
            XgConfig.FOLDERS_DISPLAY_MODE.value = when (which) {
                1 -> XgConfig.FoldersDisplayModeItem.ICONS_ONLY
                2 -> XgConfig.FoldersDisplayModeItem.TITLES_AND_ICONS
                else -> XgConfig.FoldersDisplayModeItem.TITLES
            }
            filterPreview(page)?.refresh()
            page.rebuildAll()
        }
    }

    fun titleTextLabel(value: Int): String = when (value) {
        XgConfig.DialogsTitleTextItem.USERNAME -> LocaleController.getString(R.string.Username)
        XgConfig.DialogsTitleTextItem.FIRST_NAME -> LocaleController.getString(R.string.FirstNameSmall)
        XgConfig.DialogsTitleTextItem.CHATS -> LocaleController.getString(R.string.FilterChats)
        XgConfig.DialogsTitleTextItem.FOLDER -> LocaleController.getString(R.string.XgTitleTextFolder)
        XgConfig.DialogsTitleTextItem.CUSTOM -> XgConfig.DIALOGS_TITLE_TEXT_CUSTOM_TEXT.value.ifBlank {
            LocaleController.getString(R.string.XgTitleTextCustom)
        }

        else -> LocaleController.getString(R.string.AppName)
    }

    fun showTitleText(page: SchemaPageActivity, view: View) {
        RadioItemOptions.show(
            page, view,
            listOf(
                LocaleController.getString(R.string.AppName),
                LocaleController.getString(R.string.Username),
                LocaleController.getString(R.string.FirstNameSmall),
                LocaleController.getString(R.string.FilterChats),
                LocaleController.getString(R.string.XgTitleTextFolder),
                LocaleController.getString(R.string.XgTitleTextCustom),
            ),
            XgConfig.DIALOGS_TITLE_TEXT.value - 1,
        ) { which ->
            if (which + 1 == XgConfig.DialogsTitleTextItem.CUSTOM) {
                showCustomTitleTextDialog(page)
            } else {
                XgConfig.DIALOGS_TITLE_TEXT.value = which + 1
                page.rebuildAll()
            }
        }
    }

    private fun showCustomTitleTextDialog(page: SchemaPageActivity) {
        val ctx = page.context ?: return
        val input = EditTextBoldCursor(ctx).apply {
            background = Theme.createEditTextDrawable(ctx, true)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            setHintTextColor(Theme.getColor(Theme.key_dialogTextHint))
            setCursorColor(Theme.getColor(Theme.key_dialogTextBlack))
            setCursorSize(dp(20f))
            setCursorWidth(1.5f)
            hint = LocaleController.getString(R.string.AppName)
            setText(XgConfig.DIALOGS_TITLE_TEXT_CUSTOM_TEXT.value)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isSingleLine = true
            textSize = 16f
        }
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24f), dp(8f), dp(24f), 0)
            addView(input, LinearLayout.LayoutParams(-1, -2))
        }
        page.showDialog(
            AlertDialog.Builder(ctx, page.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgTitleTextCustom))
                .setView(container)
                .setPositiveButton(LocaleController.getString(R.string.OK)) { _, _ ->
                    XgConfig.DIALOGS_TITLE_TEXT_CUSTOM_TEXT.value = input.text.toString().trim()
                    XgConfig.DIALOGS_TITLE_TEXT.value = XgConfig.DialogsTitleTextItem.CUSTOM
                    page.refresh()
                    page.rebuildAll()
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create()
        )
    }

    fun pullDownActionLabel(value: Int): String = when (value) {
        XgConfig.PullDownActionItem.DISABLED -> LocaleController.getString(R.string.XgPullDownActionDisabled)
        XgConfig.PullDownActionItem.OPEN_ARCHIVE -> LocaleController.getString(R.string.XgPullDownActionOpenArchive)
        XgConfig.PullDownActionItem.SAVED_MESSAGES -> LocaleController.getString(R.string.SavedMessages)
        XgConfig.PullDownActionItem.SEARCH -> LocaleController.getString(R.string.Search)
        else -> LocaleController.getString(R.string.XgPullDownActionRevealArchive)
    }

    fun showPullDownAction(page: SchemaPageActivity) {
        val context = page.context ?: return
        val values = intArrayOf(
            XgConfig.PullDownActionItem.DISABLED,
            XgConfig.PullDownActionItem.REVEAL_ARCHIVE,
            XgConfig.PullDownActionItem.OPEN_ARCHIVE,
            XgConfig.PullDownActionItem.SAVED_MESSAGES,
            XgConfig.PullDownActionItem.SEARCH,
        )
        val items = values.map { value ->
            if (value == XgConfig.PullDownActionItem.DISABLED) {
                RadioDialogBuilder.Item(pullDownActionLabel(value), LocaleController.getString(R.string.XgPullDownActionDisabledInfo))
            } else {
                RadioDialogBuilder.Item(pullDownActionLabel(value))
            }
        }
        page.showDialog(
            RadioDialogBuilder(context, page.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgPullDownAction))
                .setItems(items, values.indexOf(XgConfig.PULL_DOWN_ACTION.value).coerceAtLeast(0)) { _, which ->
                    val newValue = values[which]
                    if (XgConfig.PULL_DOWN_ACTION.value == newValue) return@setItems
                    XgConfig.PULL_DOWN_ACTION.value = newValue
                    page.refresh()
                    page.rebuildAll()
                }.create()
        )
    }

    fun communityDisplayModeLabel(value: Int): String = when (value) {
        XgConfig.CommunityDisplayModeItem.LONG_TAP -> LocaleController.getString(R.string.XgCommunityDisplayModeLongTap)
        XgConfig.CommunityDisplayModeItem.INVISIBLE -> LocaleController.getString(R.string.XgCommunityDisplayModeInvisible)
        else -> LocaleController.getString(R.string.XgCommunityDisplayModeRegular)
    }

    fun showCommunityDisplayMode(page: SchemaPageActivity) {
        val context = page.context ?: return
        val values = intArrayOf(
            XgConfig.CommunityDisplayModeItem.REGULAR,
            XgConfig.CommunityDisplayModeItem.LONG_TAP,
            XgConfig.CommunityDisplayModeItem.INVISIBLE,
        )
        val items = listOf(
            RadioDialogBuilder.Item(LocaleController.getString(R.string.XgCommunityDisplayModeRegular)),
            RadioDialogBuilder.Item(
                LocaleController.getString(R.string.XgCommunityDisplayModeLongTap),
                LocaleController.getString(R.string.XgCommunityDisplayModeLongTapInfo),
            ),
            RadioDialogBuilder.Item(
                LocaleController.getString(R.string.XgCommunityDisplayModeInvisible),
                LocaleController.getString(R.string.XgCommunityDisplayModeInvisibleInfo),
            ),
        )
        page.showDialog(
            RadioDialogBuilder(context, page.resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgCommunityDisplayMode))
                .setItems(items, values.indexOf(XgConfig.COMMUNITY_DISPLAY_MODE.value).coerceAtLeast(0)) { _, which ->
                    val newValue = values[which]
                    if (XgConfig.COMMUNITY_DISPLAY_MODE.value == newValue) return@setItems
                    XgConfig.COMMUNITY_DISPLAY_MODE.value = newValue
                    page.refresh()
                    page.rebuildAll()
                }.create()
        )
    }

    fun showFabAction(page: SchemaPageActivity, anchor: View, item: XgConfig.IntItem) {
        val options = DialogsFabHelper.Action.entries.filter {
            item !== XgConfig.DIALOGS_FAB_MAIN_ACTION || it != DialogsFabHelper.Action.NONE
        }
        RadioItemOptions.show(
            page, anchor,
            options.map { it.label() },
            options.indexOfFirst { it.value == item.value }.coerceAtLeast(0),
        ) { which ->
            item.value = options[which].value
            page.rebuildAll()
        }
    }
}
