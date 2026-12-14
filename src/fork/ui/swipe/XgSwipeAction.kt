package com.xgram.ui.swipe

import com.xgram.XgConfig
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.R

// xgram: message swipe actions (ported from exteraGram's swipe system; action ids kept
// compatible with their DoubleTapUtils constants so a config backup maps cleanly)
enum class XgSwipeAction(
    val actionId: Int,
    val iconRes: Int,
    val titleRes: Int,
    val iconTrim: Float,
) {
    REACTION(1, R.drawable.msg_reactions2, R.string.DoubleTapSetting, 1f),
    REPLY(2, R.drawable.menu_reply, R.string.Reply, 1.09f),
    COPY(3, R.drawable.msg_copy, R.string.Copy, 1f),
    FORWARD(4, R.drawable.msg_forward, R.string.Forward, 1.09f),
    EDIT(5, R.drawable.msg_edit, R.string.Edit, 1f),
    SAVE(6, R.drawable.msg_saved, R.string.Save, 1f),
    REPEAT(7, R.drawable.msg_retry, R.string.XgSwipeRepeat, 1.09f),
    DELETE(8, R.drawable.msg_delete, R.string.Delete, 1.09f),
    TRANSLATE(9, R.drawable.msg_translate, R.string.TranslateMessage, 1.09f);

    val isEnabled: Boolean
        get() = enabled().contains(this)

    fun setEnabled(enabled: Boolean) {
        val actions = enabled().toMutableList()
        if (enabled == actions.contains(this)) return
        if (enabled) {
            var position = 0
            for (candidate in entries) {
                if (candidate == this) break
                if (actions.contains(candidate)) position++
            }
            actions.add(position, this)
        } else {
            actions.remove(this)
        }
        setEnabled(actions)
    }

    companion object {

        @JvmStatic
        fun of(actionId: Int): XgSwipeAction? = entries.firstOrNull { it.actionId == actionId }

        @JvmStatic
        fun quickReactionEmoticon(account: Int): String? {
            val controller = MediaDataController.getInstance(account)
            val setting = controller.doubleTapReaction ?: return null
            if (setting.startsWith("animated_")) return setting
            return controller.reactionsMap[setting]?.reaction
        }

        @JvmStatic
        fun enabled(): List<XgSwipeAction> {
            val result = ArrayList<XgSwipeAction>()
            for (part in XgConfig.SWIPE_ACTIONS.value.split(",")) {
                val action = part.trim().toIntOrNull()?.let { of(it) } ?: continue
                if (!result.contains(action)) result.add(action)
            }
            return result
        }

        @JvmStatic
        fun disabled(): List<XgSwipeAction> {
            val result = ArrayList(entries.toList())
            result.removeAll(enabled())
            return result
        }

        @JvmStatic
        fun setEnabled(actions: List<XgSwipeAction>) {
            val raw = StringBuilder()
            for (action in actions) {
                if (raw.isNotEmpty()) raw.append(',')
                raw.append(action.actionId)
            }
            XgConfig.SWIPE_ACTIONS.value = raw.toString()
        }
    }
}
