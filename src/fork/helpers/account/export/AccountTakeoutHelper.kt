package com.xgram.helpers.account.export

import android.media.MediaScannerConnection
import android.os.Environment
import android.os.SystemClock
import com.xgram.XgConfig
import com.xgram.helpers.chat.export.ExportPeers
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.Vector
import org.telegram.tgnet.tl.TL_account
import org.telegram.tgnet.tl.TL_stories
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// xgram: account-wide data export over a real Telegram takeout session (init/invokeWithTakeout/finish).
// Covers the categories a per-chat export cannot reach: personal info, server-side contacts, sessions,
// the dialogs index, the stories archive, profile music and profile photos. Messages themselves stay
// with the per-chat exporter; media downloads reuse the battle-tested FileLoader pump pattern.
object AccountTakeoutHelper {

    const val TYPE_PERSONAL_INFO = 1
    const val TYPE_DIALOGS = 2
    const val TYPE_CONTACTS = 4
    const val TYPE_SESSIONS = 8
    const val TYPE_USERPICS = 16
    const val TYPE_STORIES = 32
    const val TYPE_MUSIC = 64

    const val DEFAULT_TYPES = TYPE_PERSONAL_INFO or TYPE_DIALOGS or TYPE_CONTACTS or TYPE_SESSIONS or TYPE_USERPICS

    private const val SLICE_LIMIT = 100
    private const val MAX_DIALOGS = 5000
    private const val MAX_CONCURRENT_DOWNLOADS = 6
    private const val STALL_TIMEOUT_MS = 30_000L
    private const val STALL_CHECK_INTERVAL_MS = 5_000L
    private const val SLICE_DELAY_MS = 250L
    private val OBSERVED_FILE_EVENTS = intArrayOf(
        NotificationCenter.fileLoaded,
        NotificationCenter.fileLoadFailed,
        NotificationCenter.fileLoadProgressChanged,
    )

    private const val MAX_FILE_SIZE = 4000L * 1024 * 1024

    private var current: Session? = null

    fun start(fragment: BaseFragment, account: Int) {
        if (current != null) {
            BulletinFactory.of(fragment).createErrorBulletin(
                LocaleController.getString(R.string.XgAccountExportRunning)
            ).show()
            return
        }
        val context = fragment.parentActivity ?: return
        val user = UserConfig.getInstance(account).currentUser
        val subtitle = if (user != null) org.telegram.messenger.UserObject.getUserName(user) else "ID ${UserConfig.getInstance(account).clientUserId}"
        AccountTakeoutSheet(context, subtitle, DEFAULT_TYPES) { types -> begin(fragment, account, types) }.show()
    }

    fun cancel() {
        val session = current ?: return
        session.aborted = true
        cleanupObservers(session)
        session.dialog?.dismiss()
        session.dialog = null
        finishSession(session, success = false)
        current = null
        AccountTakeoutService.stop()
    }

    private fun begin(fragment: BaseFragment, account: Int, types: Int) {
        if (current != null) return
        val session = Session(account, fragment)
        session.types = types
        session.startedAt = SystemClock.elapsedRealtime()
        current = session
        val context = fragment.parentActivity
        if (context != null) {
            session.dialog = AlertDialog.Builder(context)
                .setTitle(LocaleController.getString(R.string.XgAccountExport))
                .setMessage(LocaleController.getString(R.string.XgAccountExportPreparing))
                .setNegativeButton(LocaleController.getString(R.string.Cancel)) { _, _ ->
                    cancel()
                }
                .create()
                .apply {
                    setCancelable(false)
                    show()
                }
        }
        AccountTakeoutService.start()
        initTakeoutSession(session)
    }

    private class Session(val account: Int, val fragment: BaseFragment?) {
        var types = 0
        @Volatile var aborted = false
        var finished = false
        var takeoutId = 0L
        var startedAt = 0L
        var root: File? = null
        var dialog: AlertDialog? = null
        var observer: NotificationCenter.NotificationCenterDelegate? = null
        var stallRunnable: Runnable? = null
        var lastActivityAt = 0L

        // fetched counts per type bit
        val counts = HashMap<Int, Int>()
        val skipped = intArrayOf(0)
        val items = ArrayList<DownloadItem>()

        // cursors
        var userpicsMaxId = 0L
        var storiesOffsetId = 0
        var musicOffset = 0
        var dialogsTotal = 0
        var mediaDone = 0
        var takeoutClosed = false

        // resolved names, rebuilt from responses of each slice
        var lastDialogsOffsetDate = 0
        var lastDialogsOffsetId = 0
        var lastDialogsPeer: TLGen_InputPeer? = null

        fun has(type: Int) = (types and type) != 0
    }

    private class DownloadItem(val dir: String, val baseName: String) {
        var photo: TLRPC.Photo? = null
        var photoSize: TLRPC.PhotoSize? = null
        var document: TLRPC.Document? = null
        var parentMedia: TLRPC.MessageMedia? = null
        var attachName: String? = null
        var requested = false
        var done = false
        var failed = false
        var file: File? = null
        val entryName: String get() = "$dir/$baseName"
    }

    private fun initTakeoutSession(session: Session) {
        updateProgress(session)
        val req = TakeoutSessionInit()
        req.contacts = session.has(TYPE_CONTACTS)
        req.files = session.has(TYPE_USERPICS) || session.has(TYPE_STORIES) || session.has(TYPE_MUSIC)
        req.fileMaxSize = MAX_FILE_SIZE
        send(session, req) { response ->
            if (session.aborted || session.finished) return@send
            if (response !is TakeoutSessionRef) {
                // handled by the error callback (delay or failure)
                return@send
            }
            session.takeoutId = response.id
            FileLog.d("AccountTakeout: session ${response.id} started")
            runNextStep(session, 0)
        }
    }

    // sequential category fetcher; steps are filtered by the selected types
    private fun runNextStep(session: Session, index: Int) {
        if (session.aborted || session.finished) return
        val steps = ArrayList<(Session, () -> Unit) -> Unit>()
        if (session.has(TYPE_PERSONAL_INFO)) steps.add(::fetchPersonalInfo)
        if (session.has(TYPE_DIALOGS)) steps.add(::fetchDialogsIndex)
        if (session.has(TYPE_CONTACTS)) steps.add(::fetchContacts)
        if (session.has(TYPE_SESSIONS)) steps.add(::fetchSessions)
        if (session.has(TYPE_USERPICS)) steps.add(::fetchUserpics)
        if (session.has(TYPE_STORIES)) steps.add(::fetchStories)
        if (session.has(TYPE_MUSIC)) steps.add(::fetchMusic)
        if (index >= steps.size) {
            startMediaPhase(session)
            return
        }
        updateProgress(session)
        val step = steps[index]
        step(session) {
            AndroidUtilities.runOnUIThread({ runNextStep(session, index + 1) }, SLICE_DELAY_MS)
        }
    }

    private fun send(session: Session, request: TLMethod<*>, onResult: (TLObject) -> Unit) {
        val wrapped: TLMethod<*> = if (session.takeoutId != 0L && request !is TakeoutSessionFinish) {
            TakeoutInvoke(session.takeoutId, request)
        } else {
            request
        }
        ConnectionsManager.getInstance(session.account).sendRequest(wrapped) { response, error ->
            AndroidUtilities.runOnUIThread {
                if (session.aborted || session.finished) return@runOnUIThread
                if (error != null) {
                    handleRequestError(session, request, error)
                    return@runOnUIThread
                }
                if (response is Vector<*>) {
                    FileLog.d("AccountTakeout: ${request} -> ${response.objects.size} items")
                } else {
                    FileLog.d("AccountTakeout: ${request} ok")
                }
                onResult(response)
            }
        }
    }

    private fun handleRequestError(session: Session, request: TLObject, error: TLRPC.TL_error) {
        FileLog.e("AccountTakeout: ${request} failed: ${error.code} ${error.text}")
        if (request is TakeoutSessionInit && error.text.startsWith("TAKEOUT_INIT_DELAY_")) {
            val seconds = error.text.substring("TAKEOUT_INIT_DELAY_".length).toIntOrNull() ?: 0
            val until = System.currentTimeMillis() + seconds * 1000L
            fail(session, LocaleController.formatString(
                R.string.XgAccountExportDelay,
                SimpleDateFormat.getDateTimeInstance(SimpleDateFormat.MEDIUM, SimpleDateFormat.SHORT).format(Date(until)),
            ))
            return
        }
        // category-level errors skip the category; init errors abort everything
        if (request is TakeoutSessionInit) {
            fail(session, LocaleController.getString(R.string.XgChatExportFailed))
        } else {
            runNextStep(session, nextStepAfterError(session, request))
        }
    }

    // xgram: a failed category must not stop the remaining ones; resume with the step after the one that owns this request
    private fun nextStepAfterError(session: Session, failedRequest: TLObject): Int {
        val owner = when (failedRequest) {
            is TLMethod_users_getFullUser -> TYPE_PERSONAL_INFO
            is TLMethod_messages_getDialogs -> TYPE_DIALOGS
            is TakeoutGetSavedContacts -> TYPE_CONTACTS
            is TLMethod_account_getAuthorizations -> TYPE_SESSIONS
            is TLMethod_photos_getUserPhotos -> TYPE_USERPICS
            is TLMethod_stories_getStoriesArchive -> TYPE_STORIES
            is TLMethod_users_getSavedMusic -> TYPE_MUSIC
            else -> 0
        }
        val order = intArrayOf(TYPE_PERSONAL_INFO, TYPE_DIALOGS, TYPE_CONTACTS, TYPE_SESSIONS, TYPE_USERPICS, TYPE_STORIES, TYPE_MUSIC)
        val steps = order.filter { session.has(it) }
        val index = steps.indexOf(owner)
        return if (index >= 0) index + 1 else steps.size
    }

    private fun fail(session: Session, message: String) {
        session.finished = true
        cleanupObservers(session)
        session.dialog?.dismiss()
        session.dialog = null
        current = null
        AccountTakeoutService.stop()
        val fragment = session.fragment
        if (fragment != null && fragment.parentActivity != null) {
            BulletinFactory.of(fragment).createErrorBulletin(message).show()
        }
        finishSession(session, success = false)
    }

    // ---------------------------------------------------------------- personal info

    private fun fetchPersonalInfo(session: Session, done: () -> Unit) {
        val req = TLMethod_users_getFullUser()
        req.id = TLGen_InputUser_inputUserSelf()
        send(session, req) { response ->
            if (session.aborted || session.finished) return@send
            if (response !is TLGen_users_UserFull) {
                done()
                return@send
            }
            val controller = MessagesController.getInstance(session.account)
            controller.putUsers(response.users, false)
            val full = response.full_user
            val user = full.user ?: UserConfig.getInstance(session.account).currentUser
            val json = JSONObject()
            json.put("generated", isoTime(System.currentTimeMillis() / 1000))
            if (user != null) {
                json.put("id", user.id)
                json.put("first_name", user.first_name ?: JSONObject.NULL)
                json.put("last_name", user.last_name ?: JSONObject.NULL)
                json.put("username", user.username ?: JSONObject.NULL)
                json.put("phone", user.phone ?: JSONObject.NULL)
                json.put("bot", user.bot)
                json.put("verified", user.verified)
                json.put("premium", user.premium)
            }
            if (full.about != null) json.put("about", full.about)
            full.profile_photo?.let { photo ->
                val size = largestPhotoSize(photo)
                if (size != null) {
                    json.put("profile_photo", JSONObject()
                        .put("id", photo.id)
                        .put("date", photo.date)
                        .put("size_hint", size.w.toString() + "x" + size.h)
                    )
                }
            }
            writeJson(session, "personal_info.json", json)
            bump(session, TYPE_PERSONAL_INFO, 1)
            done()
        }
    }

    // ---------------------------------------------------------------- dialogs index

    private fun fetchDialogsIndex(session: Session, done: () -> Unit) {
        fetchDialogsSlice(session, ArrayList(), done)
    }

    private fun fetchDialogsSlice(session: Session, collected: ArrayList<JSONObject>, done: () -> Unit) {
        if (session.aborted || session.finished) return
        if (session.dialogsTotal >= MAX_DIALOGS) {
            writeJson(session, "dialogs.json", jsonIndex("dialogs", session.dialogsTotal, collected))
            bump(session, TYPE_DIALOGS, session.dialogsTotal)
            done()
            return
        }
        val controller = MessagesController.getInstance(session.account)
        val req = TLMethod_messages_getDialogs()
        req.exclude_pinned = true
        req.folder_id = 0
        req.offset_date = session.lastDialogsOffsetDate
        req.offset_id = session.lastDialogsOffsetId
        req.offset_peer = session.lastDialogsPeer ?: TLGen_InputPeer_inputPeerEmpty()
        req.limit = SLICE_LIMIT
        req.hash = 0L
        send(session, req) { response ->
            if (session.aborted || session.finished) return@send
            if (response !is TLGen_messages_Dialogs) {
                writeJson(session, "dialogs.json", jsonIndex("dialogs", session.dialogsTotal, collected))
                bump(session, TYPE_DIALOGS, session.dialogsTotal)
                done()
                return@send
            }
            controller.putUsers(response.users, false)
            controller.putChats(response.chats, false)
            if (response.dialogs.isEmpty()) {
                writeJson(session, "dialogs.json", jsonIndex("dialogs", session.dialogsTotal, collected))
                bump(session, TYPE_DIALOGS, session.dialogsTotal)
                done()
                return@send
            }
            var lastDialog: TLGen_Dialog_dialog? = null
            for (dialog in response.dialogs) {
                if (dialog !is TLGen_Dialog_dialog) continue
                val dialogId = peerDialogId(dialog.peer)
                val entry = JSONObject()
                entry.put("id", dialogId)
                entry.put("title", ExportPeers.dialogTitle(controller, dialogId))
                entry.put("type", peerTypeName(dialogId))
                if (dialog.pinned) entry.put("pinned", true)
                entry.put("unread_count", dialog.unread_count)
                val top = response.messages.firstOrNull { it.id == dialog.top_message && peerDialogId(it.peer_id) == dialogId }
                if (top != null) {
                    entry.put("last_message_date", top.date)
                    entry.put("last_message_out", top.out)
                }
                collected.add(entry)
                lastDialog = dialog
            }
            session.dialogsTotal += response.dialogs.size
            updateProgress(session)
            if (lastDialog != null && response.dialogs.size >= SLICE_LIMIT) {
                val lastId = lastDialog.top_message
                val lastDialogId = peerDialogId(lastDialog.peer)
                val topMsg = response.messages.firstOrNull { it.id == lastId && peerDialogId(it.peer_id) == lastDialogId }
                session.lastDialogsOffsetId = if (topMsg != null) lastId else 0
                session.lastDialogsOffsetDate = topMsg?.date ?: 0
                session.lastDialogsPeer = controller.getInputPeer(lastDialogId) ?: TLGen_InputPeer_inputPeerEmpty()
                AndroidUtilities.runOnUIThread({ fetchDialogsSlice(session, collected, done) }, SLICE_DELAY_MS)
            } else {
                writeJson(session, "dialogs.json", jsonIndex("dialogs", session.dialogsTotal, collected))
                bump(session, TYPE_DIALOGS, session.dialogsTotal)
                done()
            }
        }
    }

    // ---------------------------------------------------------------- contacts

    private fun fetchContacts(session: Session, done: () -> Unit) {
        send(session, TakeoutGetSavedContacts()) { response ->
            if (session.aborted || session.finished) return@send
            val contacts = (response as? Vector<TakeoutSavedPhoneContact>)?.objects ?: ArrayList()
            val array = JSONArray()
            for (contact in contacts) {
                val entry = JSONObject()
                entry.put("phone", contact.phone ?: JSONObject.NULL)
                entry.put("first_name", contact.firstName ?: JSONObject.NULL)
                entry.put("last_name", contact.lastName ?: JSONObject.NULL)
                entry.put("date", contact.date)
                array.put(entry)
            }
            writeJson(session, "contacts.json", JSONObject()
                .put("generated", isoTime(System.currentTimeMillis() / 1000))
                .put("count", contacts.size)
                .put("contacts", array)
            )
            bump(session, TYPE_CONTACTS, contacts.size)
            done()
        }
    }

    // ---------------------------------------------------------------- sessions

    private fun fetchSessions(session: Session, done: () -> Unit) {
        send(session, TLMethod_account_getAuthorizations()) { response ->
            if (session.aborted || session.finished) return@send
            val authorizations = (response as? TLGen_account_Authorizations)?.authorizations ?: ArrayList()
            val array = JSONArray()
            for (auth in authorizations) {
                val entry = JSONObject()
                entry.put("hash", auth.hash)
                entry.put("device_model", auth.device_model ?: JSONObject.NULL)
                entry.put("platform", auth.platform ?: JSONObject.NULL)
                entry.put("system_version", auth.system_version ?: JSONObject.NULL)
                entry.put("app_name", auth.app_name ?: JSONObject.NULL)
                entry.put("app_version", auth.app_version ?: JSONObject.NULL)
                entry.put("api_id", auth.api_id)
                entry.put("ip", auth.ip ?: JSONObject.NULL)
                entry.put("country", auth.country ?: JSONObject.NULL)
                entry.put("date_created", auth.date_created)
                entry.put("date_active", auth.date_active)
                entry.put("current", auth.current)
                entry.put("official_app", auth.official_app)
                entry.put("unconfirmed", auth.unconfirmed)
                entry.put("password_pending", auth.password_pending)
                array.put(entry)
            }
            writeJson(session, "sessions.json", JSONObject()
                .put("generated", isoTime(System.currentTimeMillis() / 1000))
                .put("authorization_ttl_days", (response as? TLGen_account_Authorizations)?.authorization_ttl_days ?: 0)
                .put("count", authorizations.size)
                .put("sessions", array)
            )
            bump(session, TYPE_SESSIONS, authorizations.size)
            done()
        }
    }

    // ---------------------------------------------------------------- userpics

    private fun fetchUserpics(session: Session, done: () -> Unit) {
        fetchUserpicsSlice(session, done)
    }

    private fun fetchUserpicsSlice(session: Session, done: () -> Unit) {
        if (session.aborted || session.finished) return
        val req = TLMethod_photos_getUserPhotos()
        req.user_id = TLGen_InputUser_inputUserSelf()
        req.offset = 0
        req.max_id = session.userpicsMaxId
        req.limit = SLICE_LIMIT
        send(session, req) { response ->
            if (session.aborted || session.finished) return@send
            if (response !is TLGen_photos_Photos) {
                done()
                return@send
            }
            MessagesController.getInstance(session.account).putUsers(response.users, false)
            if (response.photos.isEmpty()) {
                bump(session, TYPE_USERPICS, session.counts[TYPE_USERPICS] ?: 0)
                done()
                return@send
            }
            var collected = session.counts[TYPE_USERPICS] ?: 0
            for (photo in response.photos) {
                collected++
                val size = largestPhotoSize(photo) ?: continue
                val item = DownloadItem("userpics", String.format(Locale.US, "photo_%03d_%s.jpg", collected, stamp(photo.date)))
                item.photo = photo
                item.photoSize = size
                item.attachName = FileLoader.getAttachFileName(size)
                session.items.add(item)
            }
            session.counts[TYPE_USERPICS] = collected
            val last = response.photos[response.photos.size - 1]
            updateProgress(session)
            if (response.photos.size >= SLICE_LIMIT && last.id > 0 && last.id != session.userpicsMaxId) {
                session.userpicsMaxId = last.id
                AndroidUtilities.runOnUIThread({ fetchUserpicsSlice(session, done) }, SLICE_DELAY_MS)
            } else {
                bump(session, TYPE_USERPICS, collected)
                done()
            }
        }
    }

    // ---------------------------------------------------------------- stories

    private fun fetchStories(session: Session, done: () -> Unit) {
        fetchStoriesSlice(session, done)
    }

    private fun fetchStoriesSlice(session: Session, done: () -> Unit) {
        if (session.aborted || session.finished) return
        val req = TLMethod_stories_getStoriesArchive()
        req.peer = TLGen_InputPeer_inputPeerSelf()
        req.offset_id = session.storiesOffsetId
        req.limit = SLICE_LIMIT
        send(session, req) { response ->
            if (session.aborted || session.finished) return@send
            if (response !is TLGen_stories_Stories) {
                done()
                return@send
            }
            MessagesController.getInstance(session.account).putUsers(response.users, false)
            MessagesController.getInstance(session.account).putChats(response.chats, false)
            if (response.stories.isEmpty()) {
                mergeStoriesIndex(session)
                bump(session, TYPE_STORIES, session.counts[TYPE_STORIES] ?: 0)
                done()
                return@send
            }
            var collected = session.counts[TYPE_STORIES] ?: 0
            val index = ArrayList<JSONObject>()
            for (story in response.stories) {
                collected++
                val entry = JSONObject()
                entry.put("id", story.id)
                entry.put("date", story.date)
                entry.put("expire_date", story.expire_date)
                if (story.caption != null) entry.put("caption", story.caption)
                entry.put("pinned", story.pinned)
                val media = story.media
                if (media?.photo != null) {
                    val size = largestPhotoSize(media.photo)
                    if (size != null) {
                        entry.put("type", "photo")
                        entry.put("file", downloadStoriesPhoto(session, collected, story, size))
                    }
                } else if (media?.document != null) {
                    entry.put("type", "video")
                    entry.put("file", downloadStoriesVideo(session, collected, story))
                } else {
                    entry.put("type", "unsupported")
                }
                index.add(entry)
            }
            session.counts[TYPE_STORIES] = collected
            writeJson(session, "stories_index_" + collected + ".json", JSONObject()
                .put("generated", isoTime(System.currentTimeMillis() / 1000))
                .put("stories", JSONArray(index))
            )
            val last = response.stories[response.stories.size - 1]
            updateProgress(session)
            if (response.stories.size >= SLICE_LIMIT && last.id != session.storiesOffsetId) {
                session.storiesOffsetId = last.id
                AndroidUtilities.runOnUIThread({ fetchStoriesSlice(session, done) }, SLICE_DELAY_MS)
            } else {
                mergeStoriesIndex(session)
                bump(session, TYPE_STORIES, collected)
                done()
            }
        }
    }

    private fun downloadStoriesPhoto(session: Session, index: Int, story: TL_stories.StoryItem, size: TLRPC.PhotoSize): String {
        val item = DownloadItem("stories", String.format(Locale.US, "story_%03d_%s.jpg", index, stamp(story.date)))
        item.photo = story.media?.photo
        item.photoSize = size
        item.attachName = FileLoader.getAttachFileName(size)
        session.items.add(item)
        return item.entryName
    }

    private fun downloadStoriesVideo(session: Session, index: Int, story: TL_stories.StoryItem): String {
        val document = story.media?.document
        val ext = when (document?.mime_type) {
            "video/mp4", "video/quicktime" -> "mp4"
            "image/webp" -> "webp"
            else -> "mp4"
        }
        val item = DownloadItem("stories", String.format(Locale.US, "story_%03d_%s.%s", index, stamp(story.date), ext))
        item.document = document
        item.parentMedia = story.media
        item.attachName = document?.let { FileLoader.getAttachFileName(it) }
        session.items.add(item)
        return item.entryName
    }

    // xgram: each slice writes stories_index_<n>.json; the final index must be one file
    private fun mergeStoriesIndex(session: Session) {
        val root = session.root ?: return
        val merged = JSONArray()
        val files = root.listFiles { f -> f.name.startsWith("stories_index_") } ?: return
        files.sortedBy { it.name }.forEach { f ->
            try {
                val array = JSONObject(f.readText(Charsets.UTF_8)).getJSONArray("stories")
                for (i in 0 until array.length()) merged.put(array.get(i))
                f.delete()
            } catch (e: Exception) {
                FileLog.e("AccountTakeout: merge ${f.name}: ${e.message}")
            }
        }
        writeJson(session, "stories.json", JSONObject()
            .put("generated", isoTime(System.currentTimeMillis() / 1000))
            .put("count", merged.length())
            .put("stories", merged)
        )
    }

    // ---------------------------------------------------------------- profile music

    private fun fetchMusic(session: Session, done: () -> Unit) {
        fetchMusicSlice(session, done)
    }

    private fun fetchMusicSlice(session: Session, done: () -> Unit) {
        if (session.aborted || session.finished) return
        val req = TLMethod_users_getSavedMusic()
        req.id = TLGen_InputUser_inputUserSelf()
        req.offset = session.musicOffset
        req.limit = SLICE_LIMIT
        req.hash = 0L
        send(session, req) { response ->
            if (session.aborted || session.finished) return@send
            if (response !is TLGen_users_SavedMusic) {
                done()
                return@send
            }
            val documents = response.documents ?: ArrayList()
            if (documents.isEmpty()) {
                bump(session, TYPE_MUSIC, session.counts[TYPE_MUSIC] ?: 0)
                done()
                return@send
            }
            var collected = session.counts[TYPE_MUSIC] ?: 0
            val array = ArrayList<JSONObject>()
            for (document in documents) {
                collected++
                // xgram: audio metadata lives on the unified DocumentAttribute base in 13.4.6, not on Document
                val audio = document.attributes.firstOrNull { it is TLRPC.TL_documentAttributeAudio }
                val title = audio?.title?.takeIf { it.isNotEmpty() }
                    ?: FileLoader.getDocumentFileName(document).ifEmpty { "track_$collected" }
                val item = DownloadItem("music", String.format(Locale.US, "music_%03d_%s", collected, safeFileName(title, "mp3")))
                item.document = document
                item.attachName = FileLoader.getAttachFileName(document)
                session.items.add(item)
                val entry = JSONObject()
                entry.put("file", item.entryName)
                entry.put("title", title)
                entry.put("performer", audio?.performer ?: JSONObject.NULL)
                entry.put("duration", audio?.duration ?: 0.0)
                entry.put("size", document.size)
                entry.put("date", document.date)
                array.add(entry)
            }
            session.counts[TYPE_MUSIC] = collected
            session.musicOffset += documents.size
            updateProgress(session)
            val totalCount = (response as? TLGen_users_SavedMusic_savedMusic)?.count ?: 0
            if (documents.size >= SLICE_LIMIT && (totalCount <= 0 || session.musicOffset < totalCount)) {
                AndroidUtilities.runOnUIThread({ fetchMusicSlice(session, done) }, SLICE_DELAY_MS)
            } else {
                writeJson(session, "music.json", JSONObject()
                    .put("generated", isoTime(System.currentTimeMillis() / 1000))
                    .put("count", collected)
                    .put("tracks", JSONArray(array))
                )
                bump(session, TYPE_MUSIC, collected)
                done()
            }
        }
    }

    // ---------------------------------------------------------------- media phase

    private fun startMediaPhase(session: Session) {
        if (session.aborted || session.finished) return
        updateProgress(session)
        Utilities.globalQueue.postRunnable {
            if (session.aborted || session.finished) return@postRunnable
            AndroidUtilities.runOnUIThread {
                if (session.aborted || session.finished) return@runOnUIThread
                if (session.items.isEmpty()) {
                    finalizeExport(session)
                    return@runOnUIThread
                }
                val center = NotificationCenter.getInstance(session.account)
                val observer = object : NotificationCenter.NotificationCenterDelegate {
                    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
                        if (account != session.account || session.finished) return
                        session.lastActivityAt = SystemClock.elapsedRealtime()
                        when (id) {
                            NotificationCenter.fileLoadProgressChanged -> return
                            // xgram: a failed load never reaches disk, so mark it here or the export blocks forever
                            NotificationCenter.fileLoadFailed -> {
                                val name = args.getOrNull(0) as? String
                                session.items.forEach { if (it.requested && !it.done && it.attachName == name) it.failed = true }
                            }
                        }
                        resolveExistingFiles(session)
                        pumpDownloads(session)
                    }
                }
                session.observer = observer
                for (event in OBSERVED_FILE_EVENTS) center.addObserver(observer, event)
                session.lastActivityAt = SystemClock.elapsedRealtime()
                scheduleStallCheck(session)
                resolveExistingFiles(session)
                pumpDownloads(session)
            }
        }
    }

    private fun scheduleStallCheck(session: Session) {
        val check = Runnable {
            if (session.finished || session.aborted) return@Runnable
            resolveExistingFiles(session)
            if (SystemClock.elapsedRealtime() - session.lastActivityAt > STALL_TIMEOUT_MS) {
                session.items.forEach { if (it.requested && !it.done) it.failed = true }
                session.lastActivityAt = SystemClock.elapsedRealtime()
            }
            pumpDownloads(session)
            scheduleStallCheck(session)
        }
        session.stallRunnable = check
        AndroidUtilities.runOnUIThread(check, STALL_CHECK_INTERVAL_MS)
    }

    private fun resolveExistingFiles(session: Session) {
        val loader = FileLoader.getInstance(session.account)
        for (item in session.items) {
            if (item.done || item.file != null) continue
            val file = if (item.photoSize != null) {
                listOf(false, true)
                    .mapNotNull { loader.getPathToAttach(item.photoSize, it) }
                    .firstOrNull { it.exists() && it.length() > 0 }
            } else {
                val doc = item.document ?: continue
                listOf(false, true)
                    .mapNotNull { loader.getPathToAttach(doc, it) }
                    .firstOrNull { it.exists() && it.length() > 0 }
            }
            if (file != null) item.file = file
        }
    }

    private fun pumpDownloads(session: Session) {
        if (session.finished) return
        val loader = FileLoader.getInstance(session.account)
        for (item in session.items) {
            if (!item.requested && !item.done && !item.failed && item.attachName == null) {
                item.failed = true // nothing to download, counts as skipped
            }
        }
        var outstanding = 0
        for (item in session.items) {
            if (item.requested) {
                if (!item.done && !item.failed) outstanding++
                continue
            }
            if (item.failed || item.done) continue
            if (outstanding >= MAX_CONCURRENT_DOWNLOADS) break
            item.requested = true
            outstanding++
            triggerDownload(loader, item)
        }
        session.mediaDone = session.items.count { it.done || it.failed }
        updateProgress(session)
        val anyPending = session.items.any { it.requested && !it.done && !it.failed }
        if (!anyPending) finalizeExport(session)
    }

    private fun triggerDownload(loader: FileLoader, item: DownloadItem) {
        try {
            if (item.photoSize != null) {
                val photo = item.photo ?: run { item.failed = true; return }
                val size = item.photoSize ?: run { item.failed = true; return }
                loader.loadFile(ImageLocation.getForPhoto(size, photo), photo, "jpg", FileLoader.PRIORITY_NORMAL, 1)
            } else {
                val doc = item.document ?: run { item.failed = true; return }
                loader.loadFile(doc, item.parentMedia, FileLoader.PRIORITY_NORMAL, 1)
            }
        } catch (e: Exception) {
            item.failed = true
        }
    }

    // ---------------------------------------------------------------- finalize

    private fun finalizeExport(session: Session) {
        if (session.finished || session.aborted) return
        session.finished = true
        cleanupObservers(session)
        session.dialog?.setMessage(LocaleController.getString(R.string.XgChatExportPacking))
        AccountTakeoutService.update(LocaleController.getString(R.string.XgChatExportPacking), 0, 0)
        val root = session.root
        Utilities.globalQueue.postRunnable {
            var error: String? = null
            if (root != null) {
                try {
                    copyDownloadedFiles(session)
                    writeSummary(session)
                } catch (e: Exception) {
                    FileLog.e("AccountTakeout: save failed: ${e.message}")
                    error = e.message ?: e.javaClass.simpleName
                }
            } else {
                error = "no root"
            }
            finishSession(session, success = error == null)
            val skipped = session.skipped[0]
            val finalRoot = root
            AndroidUtilities.runOnUIThread {
                current = null
                session.dialog?.dismiss()
                session.dialog = null
                AccountTakeoutService.stop()
                val fragment = session.fragment
                val context = fragment?.parentActivity
                if (error != null) {
                    if (fragment != null && context != null) {
                        BulletinFactory.of(fragment).createErrorBulletin(error).show()
                    }
                    return@runOnUIThread
                }
                if (context != null && finalRoot != null) {
                    val path = relativeDownloadsPath(finalRoot)
                    val message = LocaleController.formatString(R.string.XgChatExportSaved, path)
                    AlertDialog.Builder(context)
                        .setTitle(LocaleController.getString(R.string.XgAccountExport))
                        .setMessage(if (skipped > 0) message + "\n" + LocaleController.formatString(R.string.XgChatExportSkipped, skipped) else message)
                        .setPositiveButton(LocaleController.getString(R.string.XgChatExportShowFolder)) { _, _ ->
                            openFolder(context, finalRoot)
                        }
                        .setNegativeButton(LocaleController.getString(R.string.OK), null)
                        .create()
                        .show()
                }
            }
        }
    }

    private fun copyDownloadedFiles(session: Session) {
        val root = session.root ?: return
        var skipped = 0
        for (item in session.items) {
            val src = item.file
            if (src == null) {
                if (item.attachName != null) skipped++
                continue
            }
            try {
                val dst = File(root, item.entryName)
                dst.parentFile?.mkdirs()
                FileInputStream(src).use { input -> FileOutputStream(dst).use { input.copyTo(it, 64 * 1024) } }
                MediaScannerConnection.scanFile(ApplicationLoader.applicationContext, arrayOf(dst.absolutePath), null, null)
            } catch (e: Exception) {
                FileLog.e("AccountTakeout: copy ${item.entryName}: ${e.message}")
                skipped++
            }
        }
        session.skipped[0] = skipped
    }

    private fun writeSummary(session: Session) {
        val root = session.root ?: return
        val user = UserConfig.getInstance(session.account).currentUser
        val json = JSONObject()
        json.put("generated", isoTime(System.currentTimeMillis() / 1000))
        json.put("duration_seconds", (SystemClock.elapsedRealtime() - session.startedAt) / 1000)
        if (user != null) {
            json.put("account_id", user.id)
            json.put("first_name", user.first_name ?: JSONObject.NULL)
            json.put("last_name", user.last_name ?: JSONObject.NULL)
            json.put("username", user.username ?: JSONObject.NULL)
        }
        val categories = JSONObject()
        categories.put("personal_info", session.counts[TYPE_PERSONAL_INFO] ?: 0)
        categories.put("dialogs", session.counts[TYPE_DIALOGS] ?: 0)
        categories.put("contacts", session.counts[TYPE_CONTACTS] ?: 0)
        categories.put("sessions", session.counts[TYPE_SESSIONS] ?: 0)
        categories.put("userpics", session.counts[TYPE_USERPICS] ?: 0)
        categories.put("stories", session.counts[TYPE_STORIES] ?: 0)
        categories.put("music", session.counts[TYPE_MUSIC] ?: 0)
        json.put("categories", categories)
        writeJson(session, "summary.json", json)
    }

    private fun finishSession(session: Session, success: Boolean) {
        if (session.takeoutId == 0L || session.takeoutClosed) return
        session.takeoutClosed = true
        val req = TakeoutSessionFinish(success)
        ConnectionsManager.getInstance(session.account).sendRequest(req) { response, error ->
            if (error != null) {
                FileLog.e("AccountTakeout: finish failed: ${error.text}")
            } else {
                FileLog.d("AccountTakeout: session closed (success=$success)")
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun updateProgress(session: Session) {
        if (session.aborted) return
        val text = progressText(session)
        session.dialog?.setMessage(text)
        AccountTakeoutService.update(text, session.mediaDone, session.items.size)
    }

    private fun progressText(session: Session): String {
        val media = session.items.size
        if (media > 0) {
            return LocaleController.formatString(
                R.string.XgChatExportMediaProgress,
                session.mediaDone,
                media,
            )
        }
        val collected = session.counts.values.sum()
        return if (collected > 0) {
            LocaleController.formatString(R.string.XgAccountExportCollected, collected)
        } else {
            LocaleController.getString(R.string.XgAccountExportPreparing)
        }
    }

    private fun cleanupObservers(session: Session) {
        session.observer?.let { observer ->
            val center = NotificationCenter.getInstance(session.account)
            for (event in OBSERVED_FILE_EVENTS) center.removeObserver(observer, event)
        }
        session.observer = null
        session.stallRunnable?.let { AndroidUtilities.cancelRunOnUIThread(it) }
        session.stallRunnable = null
    }

    private fun bump(session: Session, type: Int, count: Int) {
        session.counts[type] = count
    }

    private fun writeJson(session: Session, name: String, json: JSONObject) {
        val root = session.root ?: ensureRoot(session) ?: return
        try {
            File(root, name).writeText(json.toString(2), Charsets.UTF_8)
        } catch (e: Exception) {
            FileLog.e("AccountTakeout: write $name: ${e.message}")
        }
    }

    private fun jsonIndex(kind: String, count: Int, entries: List<JSONObject>): JSONObject = JSONObject()
        .put("generated", isoTime(System.currentTimeMillis() / 1000))
        .put(kind, count)
        .put("items", JSONArray(entries))

    private fun ensureRoot(session: Session): File? {
        if (session.root != null) return session.root
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val base = File(File(downloads, XgConfig.DOWNLOAD_DIRECTORY.value), "Account Export")
        val user = UserConfig.getInstance(session.account).currentUser
        val name = if (user != null && user.username != null && user.username.isNotEmpty()) user.username else user?.id?.toString() ?: "account"
        val folder = uniqueFolder(base, "$name-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}")
        try {
            if (!folder.mkdirs() && !folder.isDirectory) throw Exception("cannot create $folder")
            session.root = folder
            return folder
        } catch (e: Exception) {
            FileLog.e("AccountTakeout: root failed: ${e.message}")
            return null
        }
    }

    private fun uniqueFolder(dir: File, name: String): File {
        var candidate = File(dir, name)
        var n = 2
        while (candidate.exists()) {
            candidate = File(dir, "$name($n)")
            n++
        }
        return candidate
    }

    private fun relativeDownloadsPath(folder: File): String {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return downloads.name + "/" + folder.absolutePath.removePrefix(downloads.absolutePath).trimStart('/')
    }

    private fun openFolder(context: android.content.Context, folder: File) {
        val storageRoot = Environment.getExternalStorageDirectory().absolutePath
        val relative = folder.absolutePath.removePrefix(storageRoot).trimStart('/')
        val docUri = android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$relative")
        val attempts = listOf(
            android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(docUri, android.provider.DocumentsContract.Document.MIME_TYPE_DIR),
            android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(android.net.Uri.fromFile(folder), "resource/folder"),
        )
        for (intent in attempts) {
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
        AndroidUtilities.addToClipboard(folder.absolutePath)
    }

    private fun largestPhotoSize(photo: TLRPC.Photo): TLRPC.PhotoSize? =
        photo.sizes?.lastOrNull()

    private fun stamp(date: Int): String =
        SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
            .apply { timeZone = TimeZone.getDefault() }
            .format(Date(date * 1000L))

    private fun isoTime(epochSeconds: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(epochSeconds * 1000L))

    private fun safeFileName(name: String, fallbackExt: String): String {
        val cleaned = name
            .replace(Regex("[^\\p{L}\\p{N} ._-]"), "")
            .trim()
            .ifEmpty { "file" }
            .take(100)
        return if (cleaned.contains('.')) cleaned else "$cleaned.$fallbackExt"
    }

    private fun peerTypeName(dialogId: Long): String = when {
        dialogId > 0 -> "user"
        else -> "group/channel"
    }

    private fun peerDialogId(peer: TLGen_Peer?): Long = when (peer) {
        is TLGen_Peer_peerUser -> peer.user_id
        is TLGen_Peer_peerChat -> -peer.chat_id
        is TLGen_Peer_peerChannel -> -peer.channel_id
        else -> 0L
    }
}
