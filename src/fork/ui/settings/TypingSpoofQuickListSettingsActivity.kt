package com.xgram.ui.settings

import android.view.View
import com.xgram.helpers.DialogPicker
import com.xgram.helpers.XgUtils
import com.xgram.helpers.chat.TypingSpoofHelper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLObject
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.tlgen.*

class TypingSpoofQuickListSettingsActivity : SettingsPageActivity() {
    private var shown: List<Long> = emptyList()

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgTypingSpoof)

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            mkTwoLineEntry(
                BUTTON_ADD,
                R.drawable.msg_contact_add,
                LocaleController.getString(R.string.XgTypingSpoofAddChat),
                LocaleController.getString(R.string.XgTypingSpoofAddChatInfo),
            )
        )
        items.add(UItem.asShadow(null))
        val chats = TypingSpoofHelper.savedChats(currentAccount)
            .sortedWith(compareBy({ !TypingSpoofHelper.isActive(it) }, { dialogName(it).lowercase() }))
        shown = chats
        if (chats.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgTypingSpoofEmpty)))
            return
        }
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgTypingSpoofChats)))
        chats.forEachIndexed { index, dialogId ->
            items.add(
                TypingSpoofChatCell.Factory.of(
                    ROW_BASE + index,
                    dialogObject(dialogId),
                    dialogName(dialogId),
                    modeLabel(dialogId),
                    TypingSpoofHelper.isActive(dialogId),
                )
            )
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgTypingSpoofListInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == BUTTON_ADD -> DialogPicker.pick(this) { dialogId -> onPicked(dialogId) }

            item.id >= ROW_BASE -> {
                val dialogId = shown.getOrNull(item.id - ROW_BASE) ?: return
                presentFragment(TypingSpoofChatSettingsActivity(dialogId))
            }
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        if (item.id < ROW_BASE) return false
        val dialogId = shown.getOrNull(item.id - ROW_BASE) ?: return false
        val opts = ItemOptions.makeOptions(this, view)
        opts.add(R.drawable.msg_delete, LocaleController.getString(R.string.Remove), true) {
            TypingSpoofHelper.forgetChat(currentAccount, dialogId)
            listView?.adapter?.update(true)
        }
        opts.show()
        return true
    }

    private fun onPicked(dialogId: Long) {
        val selfId = UserConfig.getInstance(currentAccount).getClientUserId()
        if (dialogId == selfId || !TypingSpoofHelper.canSpoofTyping(currentAccount, dialogId)) {
            // xgram: wait for the picker close transition, a bulletin shown during it is dropped
            AndroidUtilities.runOnUIThread({
                BulletinFactory.of(this)
                    .createErrorBulletin(LocaleController.getString(R.string.XgTypingSpoofUnsupportedChannel))
                    .show()
            }, 300)
            return
        }
        TypingSpoofHelper.saveChat(currentAccount, dialogId)
        // xgram: presenting during the picker close transition is refused
        AndroidUtilities.runOnUIThread({ presentFragment(TypingSpoofChatSettingsActivity(dialogId)) }, 300)
    }

    private fun modeLabel(dialogId: Long): String {
        val action = TypingSpoofHelper.activeAction(dialogId)
        val res = TypingSpoofHelper.modes.firstOrNull { it.action == action }?.labelRes ?: R.string.XgTypingSpoofOff
        return LocaleController.getString(res)
    }

    private fun dialogObject(dialogId: Long): TLObject? {
        val controller = MessagesController.getInstance(currentAccount)
        return if (dialogId >= 0) controller.getUser(dialogId) else controller.getChat(-dialogId)
    }

    private fun dialogName(dialogId: Long): String = when (val obj = dialogObject(dialogId)) {
        is org.telegram.tlgen.TLGen_User -> UserObject.getUserName(obj)
        is org.telegram.tlgen.TLGen_Chat -> obj.title ?: "ID $dialogId"
        else -> "ID $dialogId"
    }

    companion object {
        private val BUTTON_ADD = XgUtils.generateId()
        private const val ROW_BASE = 27000
    }
}
