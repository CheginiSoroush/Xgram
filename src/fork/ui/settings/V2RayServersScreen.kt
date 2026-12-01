package com.xgram.ui.settings

import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import com.xgram.helpers.proxy.V2RayHelper
import com.xgram.helpers.proxy.v2ray.V2RayLinks
import com.xgram.helpers.proxy.v2ray.V2RayServer
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class V2RayServersScreen : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgV2RayServers)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val servers = V2RayHelper.servers()
        val activeId = V2RayHelper.active()?.id
        if (servers.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgV2RayEmpty)))
        } else {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgV2RayServers)))
            servers.forEachIndexed { index, server ->
                items.add(
                    UItem.asButton(
                        SERVER_BASE + index,
                        server.name.ifEmpty { server.host },
                        rowSubtitle(server, server.id == activeId),
                    )
                )
            }
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgV2RayServersInfo)))
        }
        items.add(UItem.asButton(BUTTON_ADD, LocaleController.getString(R.string.XgV2RayAdd)))
        items.add(UItem.asButton(BUTTON_PASTE, LocaleController.getString(R.string.XgV2RayPaste)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == BUTTON_ADD -> showLinkDialog("")
            item.id == BUTTON_PASTE -> {
                val ctx = context ?: return
                val clip = (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.primaryClip
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                if (text.isBlank()) return
                showLinkDialog(text.trim())
            }

            item.id >= SERVER_BASE -> {
                val server = V2RayHelper.servers().getOrNull(item.id - SERVER_BASE) ?: return
                showServerOptions(server)
            }
        }
    }

    private fun rowSubtitle(server: V2RayServer, active: Boolean): String {
        val state = if (active) " · ${LocaleController.getString(R.string.XgV2RayActive)}" else ""
        return V2RayLinks.describe(server) + state
    }

    private fun showLinkDialog(prefill: String) {
        val ctx = context ?: return
        val input = EditTextBoldCursor(ctx).apply {
            background = Theme.createEditTextDrawable(ctx, true)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            setHintTextColor(Theme.getColor(Theme.key_dialogTextHint))
            setCursorColor(Theme.getColor(Theme.key_dialogTextBlack))
            hint = LocaleController.getString(R.string.XgV2RayAddHint)
            setText(prefill)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            isSingleLine = false
            minLines = 2
            textSize = 15f
        }
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AndroidUtilities.dp(24f), AndroidUtilities.dp(8f), AndroidUtilities.dp(24f), 0)
            addView(input, LinearLayout.LayoutParams(-1, -2))
        }
        showDialog(
            AlertDialog.Builder(ctx, resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgV2RayAdd))
                .setView(container)
                .setPositiveButton(LocaleController.getString(R.string.Save)) { _, _ ->
                    addFromLink(input.text.toString())
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel)) { _, _ -> }
                .create()
        )
    }

    private fun addFromLink(text: String) {
        val server = V2RayLinks.parseAny(text)
        if (server == null) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgV2RayInvalidLink)).show()
            return
        }
        if (!V2RayHelper.add(server)) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgV2RayLimitReached)).show()
            return
        }
        refresh()
    }

    private fun showServerOptions(server: V2RayServer) {
        val activeId = V2RayHelper.active()?.id
        val items = ArrayList<CharSequence>()
        val setActive = server.id != activeId
        if (setActive) items.add(LocaleController.getString(R.string.XgV2RaySetActive))
        items.add(LocaleController.getString(R.string.XgV2RayTest))
        items.add(LocaleController.getString(R.string.XgV2RayEditLink))
        items.add(LocaleController.getString(R.string.XgV2RayShare))
        items.add(LocaleController.getString(R.string.Delete))
        val builder = AlertDialog.Builder(context)
        builder.setItems(items.toTypedArray()) { _, which ->
            var at = 0
            if (setActive && which == at++) {
                V2RayHelper.setActive(server.id)
                refresh()
                return@setItems
            }
            when (items[which]) {
                LocaleController.getString(R.string.XgV2RayTest) -> runTest(server)
                LocaleController.getString(R.string.XgV2RayEditLink) -> {
                    V2RayHelper.remove(server.id)
                    showLinkDialog(V2RayLinks.toLink(server))
                }

                LocaleController.getString(R.string.XgV2RayShare) -> {
                    AndroidUtilities.addToClipboard(V2RayLinks.toLink(server))
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.copy, LocaleController.getString(R.string.LinkCopied)).show()
                }

                LocaleController.getString(R.string.Delete) -> {
                    V2RayHelper.remove(server.id)
                    refresh()
                }
            }
        }
        showDialog(builder.create())
    }

    private fun runTest(server: V2RayServer) {
        val bulletin = BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.XgV2RayTesting))
        bulletin.show()
        Thread {
            val result = try {
                val ms = V2RayHelper.test(server)
                LocaleController.formatString(R.string.XgV2RayTestMs, ms.toInt())
            } catch (_: Throwable) {
                LocaleController.getString(R.string.XgV2RayTestFailed)
            }
            AndroidUtilities.runOnUIThread {
                bulletin.hide()
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.done, LocaleController.getString(R.string.XgV2RayTest), result)
                    .show()
            }
        }.start()
    }

    private fun refresh() {
        listView?.adapter?.update(true)
    }

    companion object {
        private const val SERVER_BASE = 10
        private const val BUTTON_ADD = 1
        private const val BUTTON_PASTE = 2
    }
}
