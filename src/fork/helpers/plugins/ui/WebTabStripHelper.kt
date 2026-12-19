package com.xgram.helpers.plugins.ui

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity

/**
 * C.2 host tab strip: a row of chips under the chat header showing every registered `xg.web`
 * persistent tab. Scope wiring per the design doc — `scope: {type:'bot'|'chat'}` pins the tab to
 * the matching dialog id, `global` (or no scope) shows it in every chat. A tap opens the tab
 * through the owning plugin's live session ([PluginWeb.openTabByKey]), so the bridge stays
 * attached exactly like a plugin-initiated open.
 *
 * The strip reads only the live registry ([PluginWeb.liveTabs]): the engine re-registers on
 * every boot, so a session that is not current simply does not contribute chips yet. Refresh
 * happens on attach and every [ChatActivity.onResume].
 */
class WebTabStripHelper(
    private val chat: ChatActivity,
    private val parent: ViewGroup,
) {

    private val strip: HorizontalScrollView
    private val row: LinearLayout

    init {
        val context = parent.context
        row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(AndroidUtilities.dp(8f), 0, AndroidUtilities.dp(8f), 0)
        strip = HorizontalScrollView(context)
        strip.addView(
            row,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        strip.visibility = View.GONE
        strip.isHorizontalScrollBarEnabled = false
        strip.contentDescription = LocaleController.getString(R.string.XgPluginWebTabStrip)
        // stack under the chat header, in the same panel row family as pinned messages / translate
        parent.addView(strip, org.telegram.ui.Components.LayoutHelper.createLinear(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }

    /** call once after the chat view is built, then again on every resume */
    fun refresh() {
        val dialogId = chat.getDialogId()
        val provider = chat.themeDelegate
        val visible = try {
            val chips = PluginWeb.liveTabs().filter { matchesDialog(it.scope, dialogId) }
            rebuild(chips, provider)
            chips.isNotEmpty()
        } catch (e: Exception) {
            org.telegram.messenger.FileLog.e(e)
            false
        }
        val next = if (visible) View.VISIBLE else View.GONE
        if (strip.visibility != next) strip.visibility = next
    }

    fun destroy() {
        (strip.parent as? ViewGroup)?.removeView(strip)
    }

    private fun matchesDialog(scope: String?, dialogId: Long): Boolean {
        if (scope.isNullOrEmpty()) return true
        val obj = try {
            org.json.JSONObject(scope)
        } catch (_: Exception) {
            return true
        }
        return when (obj.optString("type")) {
            "bot" -> obj.optLong("botId") == dialogId
            "chat" -> obj.optLong("chatId") == dialogId
            else -> true
        }
    }

    private fun rebuild(chips: List<PluginWeb.LiveTab>, provider: Theme.ResourcesProvider?) {
        row.removeAllViews()
        if (chips.isEmpty()) return
        val context = row.context
        val bg = Theme.getColor(Theme.key_chat_messagePanelBackground, provider)
        val fg = Theme.getColor(Theme.key_chat_messagePanelText, provider)
        for (chip in chips) {
            val view = TextView(context)
            view.text = chip.title.ifEmpty { chip.url }
            view.setSingleLine(true)
            view.ellipsize = android.text.TextUtils.TruncateAt.END
            view.maxWidth = AndroidUtilities.dp(180f)
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f)
            view.setTextColor(fg)
            view.setPadding(AndroidUtilities.dp(14f), 0, AndroidUtilities.dp(14f), 0)
            view.gravity = Gravity.CENTER_VERTICAL
            view.isAllCaps = false
            val pill = GradientDrawable()
            pill.shape = GradientDrawable.RECTANGLE
            pill.cornerRadius = AndroidUtilities.dp(14f).toFloat()
            pill.setColor(ColorUtils.setAlphaComponent(bg, 210))
            view.background = pill
            view.contentDescription = chip.title.ifEmpty { chip.url }
            view.setOnClickListener {
                try {
                    PluginWeb.openTabByKey(chip.session.plugin.id, chip.tabKey)
                } catch (e: Exception) {
                    org.telegram.messenger.FileLog.e(e)
                }
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                AndroidUtilities.dp(30f)
            )
            lp.setMargins(AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(4f))
            row.addView(view, lp)
        }
    }
}
