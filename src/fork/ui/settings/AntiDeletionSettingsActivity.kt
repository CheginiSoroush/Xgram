package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.archive.ArchiveScope
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AntiDeletionSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAntiDeletion)

    private var deletedPreview: DeletedMessagePreviewCell? = null
    private var deletedMarkCell: DeletedMarkCell? = null

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    private val keepGroup = ExpandableBoolGroup(
        LocaleController.getString(R.string.XgSelfDestructKeep),
        listOf(
            ExpandableBoolGroup.Option(R.string.XgSaveViewOnceMedia, XgConfig.SAVE_VIEW_ONCE_MEDIA, TOGGLE_SAVE_VIEW_ONCE_MEDIA),
            ExpandableBoolGroup.Option(R.string.XgSaveTimedMessages, XgConfig.SAVE_TIMED_MESSAGES, TOGGLE_SAVE_TIMED_MESSAGES),
            ExpandableBoolGroup.Option(R.string.XgSaveSelfDestructMedia, XgConfig.SAVE_SELF_DESTRUCT_MEDIA, TOGGLE_SAVE_SELF_DESTRUCT_MEDIA),
            ExpandableBoolGroup.Option(R.string.XgSaveSelfDestructText, XgConfig.SAVE_SELF_DESTRUCT_TEXT, TOGGLE_SAVE_SELF_DESTRUCT_TEXT),
        ),
        sectionId = SECTION_SELF_DESTRUCT_SAVE,
    ).apply { expanded = true }

    private val oneTimeToggles = listOf(
        ExpandableBoolGroup.Option(R.string.XgAutoSaveOneTime, XgConfig.AUTO_SAVE_ONE_TIME, TOGGLE_AUTO_SAVE_ONE_TIME),
        ExpandableBoolGroup.Option(R.string.XgViewOnceShowNormal, XgConfig.VIEW_ONCE_SHOW_NORMAL, TOGGLE_VIEW_ONCE_SHOW_NORMAL),
    )

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        // search auto-collection runs fillItems on a detached factory fragment: its context is
        // null and a custom-cell NPE would be swallowed by SearchRegistry, silently dropping
        // every auto-collected entry of this page
        val ctx = context ?: return
        if (XgConfig.SAVE_DELETED_MESSAGES.value) {
            if (deletedPreview == null) deletedPreview = DeletedMessagePreviewCell(ctx, this)
            items.add(UItem.asCustom(deletedPreview))
        }
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgSaveDeletedMessages)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_SAVE_DELETED_MESSAGES,
                R.string.XgSaveDeletedMessages,
                R.string.XgSaveDeletedMessagesInfo,
                XgConfig.SAVE_DELETED_MESSAGES.value,
            )
        )
        if (XgConfig.SAVE_DELETED_MESSAGES.value) {
            if (deletedMarkCell == null) {
                deletedMarkCell = DeletedMarkCell(ctx) {
                    deletedPreview?.refresh()
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
                }
            }
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_DELETED_MESSAGES_TRANSPARENT,
                    R.string.XgDeletedMessagesTransparent,
                    R.string.XgDeletedMessagesTransparentInfo,
                    XgConfig.DELETED_MESSAGES_TRANSPARENT.value,
                )
            )
            items.add(UItem.asCustom(deletedMarkCell).apply { id = CELL_DELETED_MARK })
            items.add(UItem.asButton(BUTTON_ARCHIVE_SCOPE, R.drawable.xgram_search, LocaleController.getString(R.string.XgArchiveScope), ArchiveScopeActivity.summary(ArchiveScope.Kind.DELETED)))
            items.add(UItem.asCheck(TOGGLE_SAVE_DELETED_OWN, LocaleController.getString(R.string.XgSaveDeletedOwn)).setChecked(XgConfig.SAVE_DELETED_OWN.value))
            items.add(mkSplitCheckItem(TOGGLE_ARCHIVE_MEDIA_ENABLED, R.string.XgArchiveAttachmentsSave, R.string.XgArchiveAttachmentsInfo, XgConfig.ARCHIVE_MEDIA_ENABLED.value))
        }
        items.add(mkTwoLineCheckItem(TOGGLE_KEEP_REMOVED_CHATS, R.string.XgKeepRemovedChats, R.string.XgKeepRemovedChatsInfo, XgConfig.KEEP_REMOVED_CHATS.value))

        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgEditHistory)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_SAVE_EDITED_MESSAGES,
                R.string.XgSaveEditedMessages,
                R.string.XgSaveEditedMessagesInfo,
                XgConfig.SAVE_EDITED_MESSAGES.value,
            )
        )
        if (XgConfig.SAVE_EDITED_MESSAGES.value) {
            items.add(UItem.asButton(BUTTON_SCOPE_EDITED, R.drawable.xgram_search, LocaleController.getString(R.string.XgArchiveScope), ArchiveScopeActivity.summary(ArchiveScope.Kind.EDITED)))
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_EDIT_HISTORY_DIFF,
                    R.string.XgEditHistoryDiff,
                    R.string.XgEditHistoryDiffInfo,
                    XgConfig.SHOW_EDIT_HISTORY_DIFF.value,
                )
            )
        }

        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgOneTimeHeader)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ONE_TIME_PEEK,
                R.string.XgOneTimePeek,
                R.string.XgOneTimePeekInfo,
                XgConfig.ONE_TIME_PEEK.value,
            )
        )
        keepGroup.addTo(items) { listView?.adapter?.update(true) }
        for (option in oneTimeToggles) {
            items.add(UItem.asCheck(option.id, LocaleController.getString(option.labelRes)).setChecked(option.config.value))
        }
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (keepGroup.handleClick(item, view) { listView?.adapter?.update(true) }) return
        val toggle = oneTimeToggles.firstOrNull { it.id == item.id }
        if (toggle != null) {
            toggle.config.toggle()
            listView?.adapter?.update(true)
            return
        }
        when (item.id) {
            TOGGLE_ONE_TIME_PEEK -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.ONE_TIME_PEEK.toggle()
            TOGGLE_SAVE_DELETED_MESSAGES -> {
                val new = XgConfig.SAVE_DELETED_MESSAGES.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                listView?.adapter?.update(true)
            }
            TOGGLE_SAVE_EDITED_MESSAGES -> {
                val new = XgConfig.SAVE_EDITED_MESSAGES.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                listView?.adapter?.update(true)
            }
            TOGGLE_EDIT_HISTORY_DIFF -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.SHOW_EDIT_HISTORY_DIFF.toggle()
            }
            TOGGLE_DELETED_MESSAGES_TRANSPARENT -> {
                val new = XgConfig.DELETED_MESSAGES_TRANSPARENT.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                deletedPreview?.refresh()
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            BUTTON_ARCHIVE_SCOPE -> presentFragment(ArchiveScopeActivity(ArchiveScope.Kind.DELETED))
            BUTTON_SCOPE_EDITED -> presentFragment(ArchiveScopeActivity(ArchiveScope.Kind.EDITED))
            TOGGLE_ARCHIVE_MEDIA_ENABLED -> {
                val isSwitch = if (LocaleController.isRTL) x < AndroidUtilities.dp(76f) else x > view.measuredWidth - AndroidUtilities.dp(76f)
                if (isSwitch) (view as? NotificationsCheckCell)?.isChecked = XgConfig.ARCHIVE_MEDIA_ENABLED.toggle()
                else presentFragment(ArchiveLimitsActivity())
            }
            TOGGLE_SAVE_DELETED_OWN -> {
                XgConfig.SAVE_DELETED_OWN.toggle()
                listView?.adapter?.update(true)
            }
            TOGGLE_KEEP_REMOVED_CHATS -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.KEEP_REMOVED_CHATS.toggle()
        }
    }

    companion object {
        private val TOGGLE_SAVE_DELETED_MESSAGES = XgUtils.generateId()
        private val TOGGLE_DELETED_MESSAGES_TRANSPARENT = XgUtils.generateId()
        private val CELL_DELETED_MARK = XgUtils.generateId()
        private val BUTTON_ARCHIVE_SCOPE = XgUtils.generateId()
        private val BUTTON_SCOPE_EDITED = XgUtils.generateId()
        private val TOGGLE_ARCHIVE_MEDIA_ENABLED = XgUtils.generateId()
        private val TOGGLE_SAVE_DELETED_OWN = XgUtils.generateId()
        private val TOGGLE_KEEP_REMOVED_CHATS = XgUtils.generateId()
        private val TOGGLE_SAVE_EDITED_MESSAGES = XgUtils.generateId()
        private val TOGGLE_EDIT_HISTORY_DIFF = XgUtils.generateId()
        private val TOGGLE_SAVE_SELF_DESTRUCT_MEDIA = XgUtils.generateId()
        private val TOGGLE_SAVE_SELF_DESTRUCT_TEXT = XgUtils.generateId()
        private val TOGGLE_SAVE_VIEW_ONCE_MEDIA = XgUtils.generateId()
        private val TOGGLE_SAVE_TIMED_MESSAGES = XgUtils.generateId()
        private val TOGGLE_VIEW_ONCE_SHOW_NORMAL = XgUtils.generateId()
        private val TOGGLE_ONE_TIME_PEEK = XgUtils.generateId()
        private val TOGGLE_AUTO_SAVE_ONE_TIME = XgUtils.generateId()
        private val SECTION_SELF_DESTRUCT_SAVE = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "anti-deletion",
            titleRes = R.string.XgAntiDeletion,
            iconRes = R.drawable.xgram_saved_messages,
            factory = ::AntiDeletionSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("archive-scope", R.string.XgArchiveScope, BUTTON_ARCHIVE_SCOPE),
                SearchRegistry.Entry("archive-scope-edited", R.string.XgArchiveScope, BUTTON_SCOPE_EDITED),
                SearchRegistry.Entry("archive-media-enabled", R.string.XgArchiveAttachmentsSave, TOGGLE_ARCHIVE_MEDIA_ENABLED, listOf("archive-scope-media")),
                SearchRegistry.Entry("save-deleted-messages", R.string.XgSaveDeletedMessages, TOGGLE_SAVE_DELETED_MESSAGES),
                SearchRegistry.Entry("deleted-transparent", R.string.XgDeletedMessagesTransparent, TOGGLE_DELETED_MESSAGES_TRANSPARENT),
                SearchRegistry.Entry("deleted-mark", R.string.XgDeletedMark, CELL_DELETED_MARK),
                SearchRegistry.Entry("save-deleted-own", R.string.XgSaveDeletedOwn, TOGGLE_SAVE_DELETED_OWN),
                SearchRegistry.Entry("keep-removed-chats", R.string.XgKeepRemovedChats, TOGGLE_KEEP_REMOVED_CHATS),
                SearchRegistry.Entry("save-edited-messages", R.string.XgSaveEditedMessages, TOGGLE_SAVE_EDITED_MESSAGES),
                SearchRegistry.Entry("edit-history-diff", R.string.XgEditHistoryDiff, TOGGLE_EDIT_HISTORY_DIFF),
                SearchRegistry.Entry("self-destruct-save", R.string.XgSelfDestructMedia, SECTION_SELF_DESTRUCT_SAVE),
                SearchRegistry.Entry("save-view-once-media", R.string.XgSaveViewOnceMedia, TOGGLE_SAVE_VIEW_ONCE_MEDIA),
                SearchRegistry.Entry("save-timed-messages", R.string.XgSaveTimedMessages, TOGGLE_SAVE_TIMED_MESSAGES),
                SearchRegistry.Entry("save-self-destruct-media", R.string.XgSaveSelfDestructMedia, TOGGLE_SAVE_SELF_DESTRUCT_MEDIA),
                SearchRegistry.Entry("save-self-destruct-text", R.string.XgSaveSelfDestructText, TOGGLE_SAVE_SELF_DESTRUCT_TEXT),
                SearchRegistry.Entry("view-once-show-normal", R.string.XgViewOnceShowNormal, TOGGLE_VIEW_ONCE_SHOW_NORMAL),
                SearchRegistry.Entry("one-time-peek", R.string.XgOneTimePeek, TOGGLE_ONE_TIME_PEEK),
                SearchRegistry.Entry("auto-save-one-time", R.string.XgAutoSaveOneTime, TOGGLE_AUTO_SAVE_ONE_TIME),
            ),
        )
    }
}
