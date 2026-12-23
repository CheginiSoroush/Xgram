package com.xgram.helpers.chat.export

import android.util.JsonWriter
import org.telegram.messenger.MessagesController
import org.telegram.tgnet.TLRPC
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object ExportJson {
    // xgram: used to build the whole document in memory (JSONObject.toString of every message), which
    // peaked at multiple heap copies for long chats; now streams message-by-message to the file
    internal fun write(session: ExportSession, controller: MessagesController, title: String, out: Writer) {
        val writer = JsonWriter(out)
        writer.setIndent("  ")
        writer.beginObject()
        writer.name("xgram_export").value(1L)
        writer.name("type").value("chat_export")
        writer.name("dialog_id").value(session.dialogId)
        writer.name("title").value(title)
        writer.name("export_date").value(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .format(Date())
        )
        writer.name("messages")
        writer.beginArray()
        for (message in session.collected.sortedBy { it.date }) {
            writeMessage(writer, controller, message)
        }
        writer.endArray()
        writer.endObject()
        writer.flush()
    }

    private fun writeMessage(w: JsonWriter, controller: MessagesController, m: TLRPC.Message) {
        w.beginObject()
        w.name("id").value(m.id.toLong())
        w.name("date").value(m.date.toLong())
        m.from_id?.let {
            w.name("from_id").value(ExportPeers.peerId(it))
            w.name("from_name").value(ExportPeers.displayName(controller, it))
        }
        if (!m.message.isNullOrEmpty()) w.name("text").value(m.message)
        if (m.edit_date != 0) w.name("edit_date").value(m.edit_date.toLong())
        if (m.pinned) w.name("pinned").value(true)
        if (m.out) w.name("out").value(true)
        if (m.via_bot_id != 0L) w.name("via_bot_id").value(m.via_bot_id)
        if (m.views != 0) w.name("views").value(m.views.toLong())
        if (m.forwards != 0) w.name("forwards").value(m.forwards.toLong())
        m.reply_to?.let { w.name("reply_to_msg_id").value(it.reply_to_msg_id.toLong()) }
        m.fwd_from?.let { f ->
            w.name("forwarded").value(true)
            f.from_id?.let {
                w.name("forwarded_from_id").value(ExportPeers.peerId(it))
                w.name("forwarded_from_name").value(ExportPeers.displayName(controller, it))
            }
            f.from_name?.takeIf { it.isNotEmpty() }?.let { w.name("forwarded_from_name").value(it) }
            f.post_author?.takeIf { it.isNotEmpty() }?.let { w.name("forwarded_post_author").value(it) }
        }
        mediaType(m.media)?.let { w.name("media").value(it) }
        m.action?.let { w.name("service_action").value(it.javaClass.simpleName.removePrefix("TL_")) }
        w.endObject()
    }

    private fun mediaType(media: TLRPC.MessageMedia?): String? = when (media) {
        null, is TLRPC.TL_messageMediaEmpty -> null
        is TLRPC.TL_messageMediaPhoto -> "photo"
        is TLRPC.TL_messageMediaDocument -> when {
            media.voice -> "voice"
            media.video -> if (media.round) "round" else "video"
            else -> "document"
        }
        is TLRPC.TL_messageMediaGeo -> "location"
        is TLRPC.TL_messageMediaVenue -> "location"
        is TLRPC.TL_messageMediaContact -> "contact"
        is TLRPC.TL_messageMediaPoll -> "poll"
        is TLRPC.TL_messageMediaDice -> "dice"
        is TLRPC.TL_messageMediaWebPage -> "webpage"
        is TLRPC.TL_messageMediaStory -> "story"
        is TLRPC.TL_messageMediaInvoice -> "invoice"
        else -> media.javaClass.simpleName.removePrefix("TL_messageMedia").lowercase(Locale.US)
    }
}
