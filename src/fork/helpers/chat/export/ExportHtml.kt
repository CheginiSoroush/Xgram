package com.xgram.helpers.chat.export

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.tgnet.TLRPC
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object ExportHtml {
    private const val PREVIEW_MAX_SIDE = 640

    // xgram: inline base64 previews used to be unlimited — every photo/sticker was decoded, re-compressed
    // and embedded, so media-heavy chats OOM'd the heap (and spent minutes re-encoding). The preview
    // budget caps how many get embedded; later media just links to the file next to the HTML.
    private const val MAX_INLINE_PREVIEWS = 200

    internal fun write(
        session: ExportSession,
        controller: MessagesController,
        title: String,
        items: List<ExportItem>,
        out: Writer,
    ) {
        val byMessage = HashMap<Int, ExportItem>()
        for (item in items) byMessage[item.message.id] = item
        out.write("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
        out.write("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        out.write("<title>")
        writeEsc(out, title)
        out.write("</title><style>")
        out.write(":root{color-scheme:light dark}")
        out.write("body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;margin:0;background:#f1f3f5;color:#17242d}")
        out.write(".chat{max-width:760px;margin:0 auto;padding:16px 12px 48px}")
        out.write("h1{font-size:20px;margin:8px 4px 2px}.sub{color:#6a7786;font-size:13px;margin:0 4px 16px}")
        out.write(".msg{background:#fff;border-radius:12px;padding:8px 12px;margin:6px 0;box-shadow:0 1px 1px rgba(0,0,0,.06)}")
        out.write(".msg.out{background:#e3fee0}")
        out.write(".info{display:flex;gap:8px;align-items:baseline;font-size:12px;margin-bottom:2px}")
        out.write(".from{font-weight:600;color:#d94b4b}.date{color:#8a97a3;margin-left:auto}")
        out.write(".fwd,.reply{font-size:12px;color:#6a7786;margin:2px 0}")
        out.write(".text{white-space:normal;word-wrap:break-word;font-size:15px;line-height:1.35}")
        out.write(".service{text-align:center;color:#8a97a3;font-size:13px;margin:10px 0;font-style:italic}")
        out.write(".media img,.media video{max-width:100%;max-height:420px;border-radius:8px;display:block;margin:6px 0}")
        out.write("audio{width:100%}.media img.sticker{max-width:180px;max-height:180px}")
        out.write("a.file{display:inline-block;font-size:14px;color:#3a6df0;text-decoration:none;margin:4px 0}")
        out.write(".missing{font-size:13px;color:#b04a4a}")
        out.write("a[href^=\"#m\"]{color:#3a6df0;text-decoration:none}")
        out.write("@media (prefers-color-scheme:dark){body{background:#0f1419;color:#e9eef2}")
        out.write(".msg{background:#1c2733;box-shadow:none}.msg.out{background:#2b4d3a}")
        out.write(".sub,.fwd,.reply{color:#8a97a3}}")
        out.write("</style></head><body><div class=\"chat\">")
        out.write("<h1>")
        writeEsc(out, title)
        out.write("</h1>")
        val exported = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        out.write("<div class=\"sub\">")
        out.write(session.collected.size.toString())
        out.write(" messages · ")
        writeEsc(out, LocaleController.getString(R.string.XgChatExportExported))
        out.write(" ")
        writeEsc(out, exported)
        out.write(" · Xgram</div>")
        val timeFmt = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
        val previewBudget = intArrayOf(MAX_INLINE_PREVIEWS)
        for (m in session.collected.sortedBy { it.date }) {
            if (m.action != null || m is TLRPC.TL_messageService) {
                out.write("<div class=\"service\">")
                writeEsc(out, serviceLabel(m))
                out.write("</div>")
                continue
            }
            out.write("<div class=\"msg")
            if (m.out) out.write(" out")
            out.write("\" id=\"m")
            out.write(m.id.toString())
            out.write("\"><div class=\"info\">")
            m.from_id?.let {
                out.write("<span class=\"from\">")
                writeEsc(out, ExportPeers.displayName(controller, it))
                out.write("</span>")
            }
            out.write("<span class=\"date\">")
            out.write(timeFmt.format(Date(m.date * 1000L)))
            out.write("</span></div>")
            m.fwd_from?.let { f ->
                val name = f.from_name?.takeIf { it.isNotEmpty() }
                    ?: f.from_id?.let { ExportPeers.displayName(controller, it) }
                    ?: f.post_author
                if (!name.isNullOrEmpty()) {
                    out.write("<div class=\"fwd\">")
                    writeEsc(out, name)
                    out.write("</div>")
                }
            }
            m.reply_to?.reply_to_msg_id?.takeIf { it != 0 }?.let {
                out.write("<div class=\"reply\"><a href=\"#m")
                out.write(it.toString())
                out.write("\">&8617;</a></div>")
            }
            if (!m.message.isNullOrEmpty()) {
                out.write("<div class=\"text\">")
                writeEsc(out, m.message)
                out.write("</div>")
            }
            byMessage[m.id]?.let { out.write(mediaHtml(it, previewBudget)) }
            out.write("</div>")
        }
        out.write("</div></body></html>")
    }

    private fun mediaHtml(item: ExportItem, previewBudget: IntArray): String {
        val label = kindLabel(item.kind)
        if (item.overLimit) {
            return "<div class=\"media\"><span class=\"missing\">$label · over size limit</span></div>"
        }
        if (item.file == null) {
            val why = if (item.failed) "download failed" else "not found"
            return "<div class=\"media\"><span class=\"missing\">$label · $why</span></div>"
        }
        val href = item.entryName.split('/').joinToString("/") { esc(Uri.encode(it)) }
        val canPreview = item.kind == ExportMediaKind.PHOTO || item.kind == ExportMediaKind.STICKER
        // xgram: viewers opened via content:// can't resolve sibling files and may run no scripts, so images show the inline preview and link to the full file
        val preview = if (canPreview && previewBudget[0] > 0) inlinePreview(item.file) else null
        if (preview != null) previewBudget[0]--
        val shown = preview ?: href
        if (item.kind == ExportMediaKind.STICKER) {
            return "<div class=\"media\"><img class=\"sticker\" loading=\"lazy\" src=\"$shown\" alt=\"$label\"></div>"
        }
        return when (item.kind) {
            ExportMediaKind.PHOTO ->
                "<div class=\"media\"><a href=\"$href\"><img loading=\"lazy\" src=\"$shown\" alt=\"$label\"></a></div>"
            ExportMediaKind.VIDEO, ExportMediaKind.ROUND ->
                "<div class=\"media\"><video controls preload=\"none\" src=\"$href\"></video></div>"
            ExportMediaKind.VOICE ->
                "<div class=\"media\"><audio controls preload=\"none\" src=\"$href\"></audio></div>"
            else ->
                "<div class=\"media\"><a class=\"file\" href=\"$href\">$label · ${item.entryName.substringAfterLast('/')}</a></div>"
        }
    }

    private fun writeEsc(out: Writer, s: String?) {
        out.write(esc(s))
    }

    private fun inlinePreview(file: File?): String? {
        if (file == null) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PREVIEW_MAX_SIDE) sample *= 2
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            val out = ByteArrayOutputStream()
            val alpha = bitmap.hasAlpha()
            bitmap.compress(if (alpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 70, out)
            bitmap.recycle()
            "data:image/${if (alpha) "png" else "jpeg"};base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (e: Throwable) {
            FileLog.e("ChatExportHelper: preview ${file.name}: ${e.message}")
            null
        }
    }

    private fun kindLabel(kind: ExportMediaKind): String = when (kind) {
        ExportMediaKind.PHOTO -> "photo"
        ExportMediaKind.VIDEO -> "video"
        ExportMediaKind.VOICE -> "voice"
        ExportMediaKind.ROUND -> "video message"
        ExportMediaKind.STICKER -> "sticker"
        ExportMediaKind.GIF -> "gif"
        ExportMediaKind.DOCUMENT -> "file"
    }

    private fun serviceLabel(m: TLRPC.Message): String {
        val action = m.action?.javaClass?.simpleName?.removePrefix("TL_") ?: return ""
        return action.replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase(Locale.getDefault())
    }

    private fun esc(s: String?): String = s
        ?.replace("&", "&amp;")
        ?.replace("<", "&lt;")
        ?.replace(">", "&gt;")
        ?.replace("\"", "&quot;")
        ?: ""
}
