package com.xgram.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.xgram.helpers.proxy.V2RayHelper
import com.xgram.helpers.proxy.v2ray.V2RayLinks
import com.xgram.helpers.proxy.v2ray.V2RayServer
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.Utilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class V2RayServersScreen : SettingsPageActivity() {

    private val rowIds = ArrayList<String>()

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgV2RayServers)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val servers = V2RayHelper.servers()
        val activeId = V2RayHelper.active()?.id
        rowIds.clear()
        if (servers.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgV2RayEmpty)))
        } else {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgV2RayServers)))
            servers.forEachIndexed { index, server ->
                rowIds.add(server.id)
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
        items.add(UItem.asButton(BUTTON_COPY_ALL, LocaleController.getString(R.string.XgV2RayCopyAll)))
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
            item.id == BUTTON_COPY_ALL -> {
                val servers = V2RayHelper.servers()
                if (servers.isEmpty()) return
                val links = servers.joinToString("\n\n") { V2RayLinks.toLink(it) }
                if (AndroidUtilities.addToClipboard(links) && AndroidUtilities.shouldShowClipboardToast()) {
                    BulletinFactory.of(this).createCopyLinkBulletin().show()
                }
            }

            item.id >= SERVER_BASE -> {
                val id = rowIds.getOrNull(item.id - SERVER_BASE)
                val server = id?.let { wanted -> V2RayHelper.servers().firstOrNull { it.id == wanted } } ?: return
                showServerOptions(server)
            }
        }
    }

    private fun rowSubtitle(server: V2RayServer, active: Boolean): String {
        val state = if (active) " · ${LocaleController.getString(R.string.XgV2RayActive)}" else ""
        return V2RayLinks.describe(server) + state
    }

    private fun showLinkDialog(prefill: String) {
        showLinkDialog(LocaleController.getString(R.string.XgV2RayAdd), prefill) { addFromLink(it) }
    }

    private fun showEditDialog(server: V2RayServer) {
        showLinkDialog(LocaleController.getString(R.string.XgV2RayEditLink), V2RayLinks.toLink(server)) { saveEdit(server, it) }
    }

    private fun showLinkDialog(title: CharSequence, prefill: String, onSave: (String) -> Unit) {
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
                .setTitle(title)
                .setView(container)
                .setPositiveButton(LocaleController.getString(R.string.Save)) { _, _ ->
                    onSave(input.text.toString())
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
        if (V2RayHelper.findSame(server) != null) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgV2RayAlreadyExists)).show()
            return
        }
        confirmInsecureThen(server) {
            if (V2RayHelper.add(server)) refresh()
            else BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgV2RayLimitReached)).show()
        }
    }

    private fun saveEdit(server: V2RayServer, text: String) {
        val parsed = V2RayLinks.parseAny(text)
        if (parsed == null) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgV2RayInvalidLink)).show()
            return
        }
        val same = V2RayHelper.findSame(parsed)
        if (same != null && same.id != server.id) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgV2RayAlreadyExists)).show()
            return
        }
        confirmInsecureThen(parsed) {
            if (V2RayHelper.replace(server.id, parsed)) refresh()
        }
    }

    /** Insecure links ask to skip TLS certificate verification, so adding one is confirmed here rather than silently honored; ordinary links apply right away. */
    private fun confirmInsecureThen(server: V2RayServer, apply: () -> Unit) {
        if (!server.allowInsecure) {
            apply()
            return
        }
        val ctx = context ?: return
        showDialog(
            AlertDialog.Builder(ctx, resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgV2RayInsecureTitle))
                .setMessage(LocaleController.getString(R.string.XgV2RayInsecureMessage))
                .setPositiveButton(LocaleController.getString(R.string.Continue)) { _, _ -> apply() }
                .setNegativeButton(LocaleController.getString(R.string.Cancel)) { _, _ -> }
                .create()
        )
    }

    private fun showServerOptions(server: V2RayServer) {
        val actions = ArrayList<Int>()
        if (server.id != V2RayHelper.active()?.id) actions.add(ACTION_SET_ACTIVE)
        actions.add(ACTION_TEST)
        actions.add(ACTION_EDIT)
        actions.add(ACTION_SHARE)
        actions.add(ACTION_QR)
        actions.add(ACTION_DELETE)
        val items = actions.map { action ->
            when (action) {
                ACTION_SET_ACTIVE -> LocaleController.getString(R.string.XgV2RaySetActive)
                ACTION_TEST -> LocaleController.getString(R.string.XgV2RayTest)
                ACTION_EDIT -> LocaleController.getString(R.string.XgV2RayEditLink)
                ACTION_SHARE -> LocaleController.getString(R.string.XgV2RayShare)
                ACTION_QR -> LocaleController.getString(R.string.XgV2RayShowQr)
                else -> LocaleController.getString(R.string.Delete)
            }
        }
        val builder = AlertDialog.Builder(context)
        builder.setItems(items.toTypedArray()) { _, which ->
            when (actions.getOrNull(which)) {
                ACTION_SET_ACTIVE -> {
                    V2RayHelper.setActive(server.id)
                    refresh()
                }
                ACTION_TEST -> runTest(server)
                ACTION_EDIT -> showEditDialog(server)
                ACTION_SHARE -> {
                    AndroidUtilities.addToClipboard(V2RayLinks.toLink(server))
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.copy, LocaleController.getString(R.string.LinkCopied)).show()
                }
                ACTION_QR -> showQr(server)
                ACTION_DELETE -> {
                    V2RayHelper.remove(server.id)
                    refresh()
                }
            }
        }
        showDialog(builder.create())
    }

    /** A QR of the server link that another phone can scan to add the same server. */
    private fun showQr(server: V2RayServer) {
        val ctx = context ?: return
        val link = V2RayLinks.toLink(server)
        // encode + 262k-iteration pixel loop ran synchronously in the click handler
        Utilities.globalQueue.postRunnable {
            val bitmap = try {
                val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 512, 512)
                val width = matrix.width
                val height = matrix.height
                val pixels = IntArray(width * height)
                for (y in 0 until height) {
                    val offset = y * width
                    for (x in 0 until width) {
                        pixels[offset + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                    }
                }
                Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            } catch (t: Throwable) {
                FileLog.e(t)
                null
            }
            AndroidUtilities.runOnUIThread {
                if (bitmap == null) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgV2RayQrFail)).show()
                    return@runOnUIThread
                }
                if (context == null || isFinished) return@runOnUIThread
                showQrDialog(ctx, link, bitmap)
            }
        }
    }

    private fun showQrDialog(ctx: Context, link: String, bitmap: Bitmap) {
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(AndroidUtilities.dp(20f), AndroidUtilities.dp(12f), AndroidUtilities.dp(20f), AndroidUtilities.dp(8f))
        }
        container.addView(
            ImageView(ctx).apply {
                setImageBitmap(bitmap)
                contentDescription = LocaleController.getString(R.string.XgV2RayShowQr)
            },
            LayoutHelper.createLinear(280, 280, Gravity.CENTER_HORIZONTAL, 0, 12, 0, 12),
        )
        container.addView(
            TextView(ctx).apply {
                text = link
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                textSize = 13f
                gravity = Gravity.CENTER
                setTextIsSelectable(true)
            },
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 6),
        )
        container.addView(
            TextView(ctx).apply {
                text = LocaleController.getString(R.string.XgV2RayShowQrInfo)
                setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                textSize = 12f
                gravity = Gravity.CENTER
            },
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL),
        )
        showDialog(
            BottomSheet.Builder(ctx)
                .setTitle(LocaleController.getString(R.string.XgV2RayShowQr))
                .setCustomView(container)
                .create()
        )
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
                if (parentActivity == null) return@runOnUIThread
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
        private const val BUTTON_COPY_ALL = 3
        private const val ACTION_SET_ACTIVE = 10
        private const val ACTION_TEST = 11
        private const val ACTION_EDIT = 12
        private const val ACTION_SHARE = 13
        private const val ACTION_DELETE = 14
        private const val ACTION_QR = 15
    }
}
