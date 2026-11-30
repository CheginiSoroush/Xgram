package com.xgram.ui.settings

import android.content.ClipboardManager
import android.content.Context
import android.view.View
import com.xgram.XgConfig
import com.xgram.helpers.DialogPicker
import com.xgram.helpers.XgUtils
import com.xgram.helpers.chat.LocalEditHelper
import com.xgram.helpers.profile.LocalNameHelper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class LocalNamesSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgLocalNames)

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            UItem.asCheck(TOGGLE_ENABLED, LocaleController.getString(R.string.XgLocalNames))
                .setChecked(XgConfig.LOCAL_NAMES.value)
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgLocalNamesInfo)))

        items.add(
            mkTwoLineCheckItem(
                TOGGLE_LOCAL_MESSAGE_EDIT,
                R.string.XgLocalMessageEdit,
                R.string.XgLocalMessageEditInfo,
                XgConfig.LOCAL_MESSAGE_EDIT.value
            )
        )
        if (LocalEditHelper.count() > 0) {
            items.add(UItem.asButton(BUTTON_CLEAR_EDITS, R.drawable.msg_delete, LocaleController.getString(R.string.XgLocalEditsClear)))
        }
        items.add(UItem.asShadow(null))

        val ids = LocalNameHelper.entries(currentAccount)
        if (ids.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgLocalNamesList)))
            ids.forEachIndexed { index, dialogId ->
                items.add(
                    UItem.asButton(
                        ENTRY_BASE + index,
                        LocalNameHelper.displayName(currentAccount, dialogId),
                        LocalNameHelper.summary(currentAccount, dialogId),
                    )
                )
            }
            items.add(UItem.asShadow(null))
        }
        items.add(UItem.asButton(BUTTON_ADD, R.drawable.msg_add, LocaleController.getString(R.string.XgLocalNamesAdd)))
        items.add(UItem.asButton(BUTTON_EXPORT, R.drawable.msg_share, LocaleController.getString(R.string.XgLocalNamesExport)))
        items.add(UItem.asButton(BUTTON_IMPORT, R.drawable.msg_copy, LocaleController.getString(R.string.XgLocalNamesImport)))
        if (ids.isNotEmpty()) {
            items.add(UItem.asButton(BUTTON_CLEAR, R.drawable.msg_delete, LocaleController.getString(R.string.XgLocalNamesClear)))
        }
    }

    private fun refresh() {
        listView?.adapter?.update(true)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == TOGGLE_ENABLED -> {
                val new = XgConfig.LOCAL_NAMES.toggle()
                (view as? TextCheckCell)?.isChecked = new
                LocalNameHelper.onToggle()
            }

            item.id == TOGGLE_LOCAL_MESSAGE_EDIT -> {
                val new = XgConfig.LOCAL_MESSAGE_EDIT.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
            }

            item.id == BUTTON_CLEAR_EDITS -> parentActivity?.let { ctx ->
                showDialog(
                    AlertDialog.Builder(ctx, resourceProvider)
                        .setTitle(LocaleController.getString(R.string.XgLocalEditsClear))
                        .setMessage(LocaleController.getString(R.string.XgLocalEditsClearConfirm))
                        .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                        .setPositiveButton(LocaleController.getString(R.string.Delete)) { _, _ ->
                            LocalEditHelper.clearAll()
                            refresh()
                        }
                        .create()
                )
            }

            item.id == BUTTON_ADD -> DialogPicker.pick(this) { dialogId ->
                // xgram: wait for the picker to close before showing the dialog on this page
                AndroidUtilities.runOnUIThread({
                    LocalNameHelper.showEditor(this, currentAccount, dialogId) { refresh() }
                }, 300)
            }

            item.id == BUTTON_EXPORT -> LocalNameHelper.shareExport(this, currentAccount)

            item.id == BUTTON_IMPORT -> importFromClipboard()

            item.id == BUTTON_CLEAR -> parentActivity?.let { ctx ->
                showDialog(
                    AlertDialog.Builder(ctx, resourceProvider)
                        .setTitle(LocaleController.getString(R.string.XgLocalNamesClear))
                        .setMessage(LocaleController.getString(R.string.XgLocalNamesClearConfirm))
                        .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                        .setPositiveButton(LocaleController.getString(R.string.Delete)) { _, _ ->
                            LocalNameHelper.clear(currentAccount)
                            refresh()
                        }
                        .create()
                )
            }

            item.id >= ENTRY_BASE -> {
                val dialogId = LocalNameHelper.entries(currentAccount).getOrNull(item.id - ENTRY_BASE) ?: return
                val opts = ItemOptions.makeOptions(this, view)
                opts.add(R.drawable.msg_edit, LocaleController.getString(R.string.Edit)) {
                    LocalNameHelper.showEditor(this, currentAccount, dialogId) { refresh() }
                }
                opts.add(R.drawable.msg_delete, LocaleController.getString(R.string.Delete)) {
                    LocalNameHelper.remove(currentAccount, dialogId)
                    refresh()
                    BulletinFactory.of(this)
                        .createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.XgLocalNameRemoved))
                        .show()
                }
                opts.show()
            }
        }
    }

    private fun importFromClipboard() {
        val clipboard = ApplicationLoader.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ApplicationLoader.applicationContext)?.toString()
        val count = try {
            if (text.isNullOrBlank()) -1 else LocalNameHelper.importJson(currentAccount, text)
        } catch (e: Throwable) {
            -1
        }
        val message = if (count < 0) {
            LocaleController.getString(R.string.XgLocalNamesImportFailed)
        } else {
            LocaleController.formatString(R.string.XgLocalNamesImported, count)
        }
        BulletinFactory.of(this).createSimpleBulletin(if (count < 0) R.raw.error else R.raw.contact_check, message).show()
        refresh()
    }

    companion object {
        private val TOGGLE_ENABLED = XgUtils.generateId()
        private val BUTTON_ADD = XgUtils.generateId()
        private val BUTTON_EXPORT = XgUtils.generateId()
        private val BUTTON_IMPORT = XgUtils.generateId()
        private val BUTTON_CLEAR = XgUtils.generateId()
        private val TOGGLE_LOCAL_MESSAGE_EDIT = XgUtils.generateId()
        private val BUTTON_CLEAR_EDITS = XgUtils.generateId()
        private const val ENTRY_BASE = 25000
    }
}
