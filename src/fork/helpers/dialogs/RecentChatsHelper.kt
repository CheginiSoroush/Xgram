package com.xgram.helpers.dialogs

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.TextUtils
import android.util.SparseArray
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.xgram.XgConfig
import com.xgram.helpers.XgDatabaseHelper
import com.xgram.ui.RecentChatsActivity
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.Emoji
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.R
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.ActionBarPopupWindow
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.ProfileActivity
import org.telegram.ui.TopicsFragment
import java.util.LinkedList
import java.util.concurrent.atomic.AtomicReference

object RecentChatsHelper {

    private val cache = SparseArray<LinkedList<Long>>()
    private val listeners = ArrayList<Runnable>()

    // xgram: the storage limit can be "unlimited", but the popup UI builds one row per chat
    private const val MAX_RENDERED_ROWS = 100

    private fun limit(): Int = XgConfig.RECENT_CHATS_LIMIT.value.let { if (it <= 0) Int.MAX_VALUE else it }

    fun addListener(r: Runnable) { synchronized(listeners) { listeners.add(r) } }

    fun removeListener(r: Runnable) { synchronized(listeners) { listeners.remove(r) } }

    fun notifyChanged() {
        val copy = synchronized(listeners) { ArrayList(listeners) }
        AndroidUtilities.runOnUIThread { copy.forEach { it.run() } }
    }

    fun entries(account: Int): List<Long> = synchronized(cache) { ArrayList(listFor(account)) }

    @JvmStatic
    fun load(account: Int) {
        val storage = MessagesStorage.getInstance(account) ?: return
        storage.storageQueue.postRunnable {
            val db = storage.database ?: return@postRunnable
            val loaded = LinkedList(XgDatabaseHelper.loadRecentDialogs(db))
            synchronized(cache) {
                cache.put(account, loaded)
            }
            notifyChanged()
        }
    }

    private fun listFor(account: Int): LinkedList<Long> {
        synchronized(cache) {
            return cache.get(account) ?: LinkedList<Long>().also { cache.put(account, it) }
        }
    }

    @JvmStatic
    fun isEnabled(): Boolean = XgConfig.RECENT_CHATS_ENABLED.value

    // xgram: the entry is off by default in both menus, so enabling the feature has to switch it on
    fun showInMenus() {
        val drawer = XgConfig.DRAWER_MENU_ITEMS.value
        if (drawer.any { it.item == com.xgram.helpers.menu.DrawerMenuConfig.Item.RECENT_CHATS && !it.enabled }) {
            XgConfig.DRAWER_MENU_ITEMS.value = drawer.map {
                if (it.item == com.xgram.helpers.menu.DrawerMenuConfig.Item.RECENT_CHATS) it.copy(enabled = true) else it
            }
        }
        val dialogs = XgConfig.DIALOGS_MENU_ITEMS.value
        if (dialogs.any { it.item == com.xgram.helpers.menu.DialogsMenuConfig.Item.RECENT_CHATS && !it.enabled }) {
            XgConfig.DIALOGS_MENU_ITEMS.value = dialogs.map {
                if (it.item == com.xgram.helpers.menu.DialogsMenuConfig.Item.RECENT_CHATS) it.copy(enabled = true) else it
            }
        }
    }

    @JvmStatic
    fun addToRecentDialogs(account: Int, dialogId: Long) {
        if (!isEnabled() || dialogId == 0L) {
            return
        }
        synchronized(cache) {
            val list = listFor(account)
            list.remove(dialogId)
            list.addFirst(dialogId)
            val max = limit()
            while (list.size > max) list.removeLast()
        }
        notifyChanged()
        val storage = MessagesStorage.getInstance(account) ?: return
        val openedAt = System.currentTimeMillis()
        storage.storageQueue.postRunnable {
            val db = storage.database ?: return@postRunnable
            XgDatabaseHelper.saveRecentDialog(db, dialogId, openedAt)
            XgDatabaseHelper.trimRecentDialogs(db, limit())
        }
    }

    @JvmStatic
    fun clearRecentDialogs(account: Int) {
        synchronized(cache) {
            listFor(account).clear()
        }
        val storage = MessagesStorage.getInstance(account) ?: return
        storage.storageQueue.postRunnable {
            val db = storage.database ?: return@postRunnable
            XgDatabaseHelper.clearRecentDialogs(db)
        }
        notifyChanged()
    }

    fun removeRecentDialog(account: Int, dialogId: Long) {
        synchronized(cache) {
            listFor(account).remove(dialogId)
        }
        val storage = MessagesStorage.getInstance(account) ?: return
        storage.storageQueue.postRunnable {
            val db = storage.database ?: return@postRunnable
            XgDatabaseHelper.deleteRecentDialog(db, dialogId)
        }
        notifyChanged()
    }

    fun openChat(fragment: BaseFragment, dialogId: Long) {
        val bundle = Bundle()
        if (dialogId < 0) {
            bundle.putLong("chat_id", -dialogId)
            if (MessagesController.getInstance(fragment.currentAccount).isForum(dialogId)) {
                fragment.presentFragment(TopicsFragment(bundle))
            } else {
                fragment.presentFragment(ChatActivity(bundle))
            }
        } else {
            bundle.putLong("user_id", dialogId)
            fragment.presentFragment(ChatActivity(bundle))
        }
    }

    fun openProfile(fragment: BaseFragment, dialogId: Long) {
        val bundle = Bundle()
        if (dialogId < 0) bundle.putLong("chat_id", -dialogId) else bundle.putLong("user_id", dialogId)
        fragment.presentFragment(ProfileActivity(bundle))
    }

    @JvmStatic
    fun show(fragment: BaseFragment, anchor: View) {
        if (!isEnabled()) return
        when (XgConfig.RECENT_CHATS_STYLE.value) {
            XgConfig.RecentChatsStyleItem.POPUP -> showPopup(fragment, anchor)
            XgConfig.RecentChatsStyleItem.SIDEBAR -> if (!RecentChatsSidebar.toggleSidebar(fragment)) showPopup(fragment, anchor)
            XgConfig.RecentChatsStyleItem.STRIP -> if (!RecentChatsSidebar.toggleStrip(fragment)) showPopup(fragment, anchor)
            else -> fragment.presentFragment(RecentChatsActivity())
        }
    }

    private fun showPopup(fragment: BaseFragment, anchor: View) {
        val currentAccount = fragment.currentAccount
        val context = fragment.parentActivity ?: return
        val fragmentView = fragment.fragmentView ?: return
        // xgram: "unlimited" recents still gets a UI cap — the popup builds one row per chat on the UI thread
        val dialogs = synchronized(cache) { ArrayList(listFor(currentAccount)).take(MAX_RENDERED_ROWS) }
        if (dialogs.isEmpty()) return

        val layout = object : ActionBarPopupWindow.ActionBarPopupWindowLayout(context, R.drawable.popup_fixed_alert4, fragment.getResourceProvider()) {
            val clipPath = Path()
            override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
                canvas.save()
                clipPath.rewind()
                AndroidUtilities.rectTmp.set(child.left.toFloat(), child.top.toFloat(), child.right.toFloat(), child.bottom.toFloat())
                clipPath.addRoundRect(AndroidUtilities.rectTmp, dp(12f).toFloat(), dp(12f).toFloat(), Path.Direction.CW)
                canvas.clipPath(clipPath)
                val draw = super.drawChild(canvas, child, drawingTime)
                canvas.restore()
                return draw
            }
        }
        val backgroundPaddings = Rect()
        val shadowDrawable: Drawable = context.getDrawable(R.drawable.popup_fixed_alert4)!!.mutate()
        shadowDrawable.getPadding(backgroundPaddings)
        layout.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground))

        val scrimPopupWindowRef = AtomicReference<ActionBarPopupWindow?>()

        val headerView = FrameLayout(context)
        headerView.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground))

        val titleTextView = TextView(context)
        titleTextView.setTextColor(Theme.getColor(Theme.key_dialogTextBlue))
        titleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
        titleTextView.text = getString(R.string.XgRecentChats)
        titleTextView.typeface = AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM)
        titleTextView.setOnClickListener {
            scrimPopupWindowRef.getAndSet(null)?.dismiss()
            fragment.presentFragment(RecentChatsActivity())
        }
        val headerRtl = LocaleController.isRTL
        headerView.addView(titleTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 24, if (headerRtl) Gravity.RIGHT else Gravity.LEFT))

        val clearImageView = ImageView(context)
        clearImageView.scaleType = ImageView.ScaleType.CENTER
        clearImageView.setColorFilter(Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon))
        clearImageView.setImageResource(R.drawable.msg_close)
        clearImageView.background = Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector))
        clearImageView.setOnClickListener {
            AlertDialog.Builder(context, fragment.getResourceProvider())
                .setTitle(getString(R.string.XgClearRecentChats))
                .setMessage(getString(R.string.XgClearRecentChatsAlert))
                .setPositiveButton(getString(R.string.ClearButton).uppercase()) { _, _ ->
                    scrimPopupWindowRef.getAndSet(null)?.dismiss()
                    clearRecentDialogs(currentAccount)
                }
                .setNegativeButton(getString(R.string.Cancel), null)
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .show()
        }
        headerView.addView(clearImageView, LayoutHelper.createFrame(24, 24, (if (headerRtl) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL))

        headerView.setPadding(dp(9f), dp(8f), dp(8f), dp(8f))
        layout.addView(headerView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0f, 0f, 0f, 0f))

        val controller = MessagesController.getInstance(currentAccount)
        var unresolved = 0
        for (dialogId in dialogs) {
            val chat: TLRPC.Chat?
            val user: TLRPC.User?
            if (dialogId < 0) {
                chat = controller.getChat(-dialogId)
                user = null
            } else {
                chat = null
                user = controller.getUser(dialogId)
            }
            if (chat == null && user == null) {
                unresolved++
                continue
            }

            val cell = FrameLayout(context)
            cell.minimumWidth = dp(200f)

            val imageView = BackupImageView(context)
            imageView.setRoundRadius(if (chat != null && chat.forum) dp(8f) else dp(16f))
            cell.addView(imageView, LayoutHelper.createFrameRelatively(32f, 32f, Gravity.START or Gravity.CENTER_VERTICAL, 13f, 0f, 0f, 0f))

            val titleView = TextView(context)
            titleView.setLines(1)
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            titleView.setTextColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem))
            titleView.ellipsize = TextUtils.TruncateAt.END
            cell.addView(titleView, LayoutHelper.createFrameRelatively(LayoutHelper.MATCH_PARENT.toFloat(), LayoutHelper.WRAP_CONTENT.toFloat(), Gravity.START or Gravity.CENTER_VERTICAL, 59f, 0f, 12f, 0f))

            val avatarDrawable = AvatarDrawable()
            avatarDrawable.setScaleSize(.8f)
            var thumb: Drawable = avatarDrawable

            if (chat != null) {
                avatarDrawable.setInfo(chat)
                chat.photo?.strippedBitmap?.let { thumb = it }
                imageView.setImage(ImageLocation.getForChat(chat, ImageLocation.TYPE_SMALL), "50_50", thumb, chat)
                titleView.text = Emoji.replaceEmoji(chat.title, titleView.paint.fontMetricsInt, false)
            } else if (user != null) {
                val name: String
                user.photo?.strippedBitmap?.let { thumb = it }
                if (UserObject.isReplyUser(user)) {
                    name = getString(R.string.RepliesTitle)
                    avatarDrawable.avatarType = AvatarDrawable.AVATAR_TYPE_REPLIES
                    imageView.setImageDrawable(avatarDrawable)
                } else if (UserObject.isDeleted(user)) {
                    name = getString(R.string.HiddenName)
                    avatarDrawable.setInfo(user)
                    imageView.setImage(ImageLocation.getForUser(user, ImageLocation.TYPE_SMALL), "50_50", avatarDrawable, user)
                } else {
                    name = UserObject.getUserName(user)
                    avatarDrawable.setInfo(user)
                    imageView.setImage(ImageLocation.getForUser(user, ImageLocation.TYPE_SMALL), "50_50", thumb, user)
                }
                titleView.text = Emoji.replaceEmoji(name, titleView.paint.fontMetricsInt, false)
            }

            cell.background = Theme.getSelectorDrawable(Theme.getColor(Theme.key_listSelector), false)
            cell.setOnClickListener {
                scrimPopupWindowRef.getAndSet(null)?.dismiss()
                openChat(fragment, dialogId)
            }
            cell.setOnLongClickListener {
                scrimPopupWindowRef.getAndSet(null)?.dismiss()
                openProfile(fragment, dialogId)
                true
            }
            layout.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48))
        }

        val scrimPopupWindow = ActionBarPopupWindow(layout, LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT)
        scrimPopupWindowRef.set(scrimPopupWindow)
        scrimPopupWindow.setPauseNotifications(true)
        scrimPopupWindow.setDismissAnimationDuration(220)
        scrimPopupWindow.isOutsideTouchable = true
        scrimPopupWindow.isClippingEnabled = true
        scrimPopupWindow.animationStyle = R.style.PopupContextAnimation
        scrimPopupWindow.isFocusable = true
        layout.measure(View.MeasureSpec.makeMeasureSpec(dp(1000f), View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(dp(1000f), View.MeasureSpec.AT_MOST))
        scrimPopupWindow.inputMethodMode = ActionBarPopupWindow.INPUT_METHOD_NOT_NEEDED
        scrimPopupWindow.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        scrimPopupWindow.contentView.isFocusableInTouchMode = true
        layout.setFitItems(true)

        var popupX = dp(8f) - backgroundPaddings.left
        if (AndroidUtilities.isTablet()) {
            val location = IntArray(2)
            fragmentView.getLocationInWindow(location)
            popupX += location[0]
        }
        val popupY = anchor.bottom - backgroundPaddings.top - dp(8f)
        // xgram: the popup is pinned 8dp from the leading screen edge — mirror for RTL (tablet offset stays left-based)
        scrimPopupWindow.showAtLocation(fragmentView, (if (LocaleController.isRTL && !AndroidUtilities.isTablet()) Gravity.RIGHT else Gravity.LEFT) or Gravity.TOP, popupX, popupY)
        scrimPopupWindow.dimBehind()
    }
}
