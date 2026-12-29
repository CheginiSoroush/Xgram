package com.xgram.helpers.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.SparseArray
import com.xgram.XgConfig
import com.xgram.helpers.archive.ArchiveStore
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MediaController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.io.File

object BatchDownloadQueue {
    const val ACTION_RUN = "com.xgram.batch.RUN"
    const val ACTION_PAUSE = "com.xgram.batch.PAUSE"
    const val ACTION_RESUME = "com.xgram.batch.RESUME"
    const val ACTION_CANCEL = "com.xgram.batch.CANCEL"
    const val NOTIFICATION_ID = 985120
    // xgram: the summary lives on its own id so stopping the foreground service cannot wipe it
    private const val SUMMARY_NOTIFICATION_ID = 985121

    private const val CHANNEL_ID = "xg_batch_download"
    private const val STATE_PENDING = 0
    private const val STATE_DOWNLOADING = 1
    private const val STATE_DONE = 2
    private const val STATE_FAILED = 3
    private const val STALL_CHECK_MS = 15_000L
    private const val STALL_TIMEOUT_MS = 180_000L
    private const val MAX_RETRIES = 2
    private const val PROGRESS_MIN_INTERVAL_MS = 400L

    class Item internal constructor(
        @JvmField var account: Int,
        @JvmField var dialogId: Long,
        @JvmField var messageId: Int,
        @JvmField var name: String,
        @JvmField var size: Long,
        @JvmField var state: Int,
    ) {
        @JvmField var attachName: String? = null
        @JvmField var message: TLRPC.Message? = null
        @JvmField var resolved = false
        @JvmField var retries = 0
        @JvmField var lastActivity = SystemClock.elapsedRealtime()
    }

    private val items = ArrayList<Item>()
    private var current: Item? = null
    private var paused = false
    private var serviceRunning = false
    private var loadedFromDisk = false
    private var doneCount = 0
    private var failedCount = 0
    private var observer: NotificationCenter.NotificationCenterDelegate? = null
    private var observedAccounts = HashSet<Int>()
    private var watchdogScheduled = false
    private var lastProgressAt = 0L

    // xgram: all state here is touched on the main thread; background callbacks are re-posted
    @JvmStatic
    fun save(fragment: BaseFragment?, files: Array<SparseArray<MessageObject>>): Boolean {
        if (fragment == null) return false
        val list = ArrayList<MessageObject>()
        for (array in files) for (i in 0 until array.size()) list.add(array.valueAt(i))
        return enqueue(fragment, list)
    }

    @JvmStatic
    fun enqueue(fragment: BaseFragment?, messages: Collection<MessageObject>): Boolean {
        if (fragment == null) return false
        val context = fragment.parentActivity ?: return false
        val added = ArrayList<Item>()
        for (m in messages) {
            if (m == null || m.storyItem != null || m.id <= 0) continue
            val media = m.messageOwner.media ?: continue
            if (media.document == null && media.photo == null) continue
            if (contains(m.currentAccount, m.getDialogId(), m.id)) continue
            val doc = media.document
            val name = doc?.let { FileLoader.getDocumentFileName(it) }
                ?.takeUnless { it.isNullOrEmpty() }
                ?: "photo_${m.id}.jpg"
            val size = doc?.size ?: media.photo?.sizes?.maxOfOrNull { it.size.toLong() } ?: 0L
            added.add(Item(m.currentAccount, m.getDialogId(), m.id, name, size, STATE_PENDING))
        }
        if (added.isEmpty()) return false
        items.addAll(added)
        persist()
        BulletinFactory.of(fragment).createDownloadBulletin(
            BulletinFactory.FileType.UNKNOWNS,
            added.size,
            fragment.resourceProvider
        ).show()
        startService(context)
        return true
    }

    @JvmStatic
    fun resumeIfNeeded() {
        loadFromDisk()
        if (items.any { it.state == STATE_PENDING || it.state == STATE_DOWNLOADING }) {
            startService(ApplicationLoader.applicationContext)
        }
    }

    /**
     * xgram: one-line state for the diagnostic report (AppSections). The queue state lives on
     * the main thread; the report thread only reads torn-free primitives here, so no lock is
     * taken and a slightly stale snapshot is perfectly fine for diagnostics.
     */
    @JvmStatic
    fun diagnosticState(): String = try {
        val parts = mutableListOf<String>()
        parts.add("items=${items.size}")
        parts.add("current=${if (current != null) "yes" else "no"}")
        parts.add("paused=${if (paused) "yes" else "no"}")
        parts.add("service=${if (serviceRunning) "yes" else "no"}")
        parts.add("done=$doneCount failed=$failedCount")
        if (items.isNotEmpty()) {
            val pending = items.count { it.state == STATE_PENDING }
            val downloading = items.count { it.state == STATE_DOWNLOADING }
            parts.add("pending=$pending downloading=$downloading")
        }
        parts.joinToString(" ")
    } catch (t: Throwable) {
        "state unavailable (${t.javaClass.simpleName})"
    }

    /**
     * xgram: structured counts for AppSections findings — same torn-free contract as
     * [diagnosticState]: no lock, primitives only, a slightly stale value is fine.
     */
    data class Counts(val total: Int, val pending: Int, val downloading: Int, val failed: Int, val paused: Boolean)

    @JvmStatic
    fun diagnosticCounts(): Counts = try {
        Counts(
            items.size,
            items.count { it.state == STATE_PENDING },
            items.count { it.state == STATE_DOWNLOADING },
            failedCount,
            paused,
        )
    } catch (t: Throwable) {
        Counts(0, 0, 0, 0, false)
    }

    private fun contains(account: Int, dialogId: Long, messageId: Int): Boolean =
        items.any { it.account == account && it.dialogId == dialogId && it.messageId == messageId }

    private fun startService(context: Context) {
        val intent = Intent(context, BatchDownloadService::class.java).setAction(ACTION_RUN)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Throwable) {
            // xgram: background start can be rejected; the persisted queue resumes on the next app open
        }
    }

    // ---- service lifecycle ----
    internal fun onServiceStarted() {
        serviceRunning = true
        loadFromDisk()
        ensureObservers()
        scheduleWatchdog()
        pump()
    }

    internal fun onServiceStopped() {
        serviceRunning = false
        removeObservers()
        if (watchdogScheduled) {
            watchdogScheduled = false
            AndroidUtilities.cancelRunOnUIThread(watchdogRunnable)
        }
    }

    @JvmStatic
    fun pause() {
        paused = true
        val item = current
        if (item != null) {
            cancelCurrentLoad(item)
            item.state = STATE_PENDING
            current = null
        }
        persist()
        updateNotification()
    }

    @JvmStatic
    fun resume() {
        paused = false
        updateNotification()
        pump()
    }

    @JvmStatic
    fun cancelFromUser() {
        current?.let { cancelCurrentLoad(it) }
        current = null
        items.clear()
        persist()
        postSummary(LocaleController.getString(R.string.XgBatchQueueCancelled), "")
        stopService()
    }

    private fun stopService() {
        val context = ApplicationLoader.applicationContext
        context.stopService(Intent(context, BatchDownloadService::class.java))
    }

    // ---- engine ----
    private val watchdogRunnable = Runnable { watchdogTick() }

    private fun scheduleWatchdog() {
        if (watchdogScheduled) return
        watchdogScheduled = true
        AndroidUtilities.runOnUIThread(watchdogRunnable, STALL_CHECK_MS)
    }

    private fun watchdogTick() {
        if (!serviceRunning) {
            watchdogScheduled = false
            return
        }
        val item = current
        if (item != null && !paused && SystemClock.elapsedRealtime() - item.lastActivity > STALL_TIMEOUT_MS) {
            item.retries++
            if (item.retries <= MAX_RETRIES) {
                cancelCurrentLoad(item)
                requestLoad(item)
            } else {
                failCurrent()
            }
        }
        AndroidUtilities.runOnUIThread(watchdogRunnable, STALL_CHECK_MS)
    }

    private fun pump() {
        if (!serviceRunning || paused) {
            updateNotification()
            return
        }
        if (current != null) return
        val next = items.firstOrNull { it.state == STATE_PENDING }
        if (next == null) {
            if (items.isEmpty() || (doneCount == 0 && failedCount == 0)) {
                stopService()
            } else {
                finishQueue()
            }
            return
        }
        current = next
        next.state = STATE_DOWNLOADING
        next.retries = 0
        persist()
        updateNotification()
        if (next.resolved) {
            val existing = resolveFile(next)
            if (existing != null) {
                saveAndFinish(next, existing)
            } else {
                requestLoad(next)
            }
            return
        }
        resolveMessage(next)
    }

    private fun resolveMessage(item: Item) {
        val storage = MessagesStorage.getInstance(item.account)
        val dialogId = item.dialogId
        val mid = item.messageId
        storage.storageQueue.postRunnable {
            var msg: TLRPC.Message? = null
            try {
                val db = storage.database
                if (db != null) {
                    msg = ArchiveStore.storedMessages(db, dialogId, listOf(mid))[mid]
                }
            } catch (_: Throwable) {
            }
            AndroidUtilities.runOnUIThread {
                if (current !== item || !serviceRunning) return@runOnUIThread
                item.message = msg
                item.resolved = true
                val media = msg?.media
                if (media == null || (media.document == null && media.photo == null)) {
                    failCurrent()
                    return@runOnUIThread
                }
                val existing = resolveFile(item)
                if (existing != null) {
                    saveAndFinish(item, existing)
                } else {
                    requestLoad(item)
                }
            }
        }
    }

    private fun requestLoad(item: Item) {
        val media = item.message?.media ?: run { failCurrent(); return }
        val loader = FileLoader.getInstance(item.account)
        try {
            val doc = media.document
            if (doc != null) {
                item.attachName = FileLoader.getAttachFileName(doc)
                loader.loadFile(doc, item.message, FileLoader.PRIORITY_NORMAL, 0)
            } else {
                val photo = media.photo ?: run { failCurrent(); return }
                val size = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize())
                    ?: run { failCurrent(); return }
                item.attachName = FileLoader.getAttachFileName(size)
                loader.loadFile(ImageLocation.getForPhoto(size, photo), item.message, "jpg", FileLoader.PRIORITY_NORMAL, 0)
            }
            item.lastActivity = SystemClock.elapsedRealtime()
        } catch (_: Throwable) {
            failCurrent()
        }
    }

    private fun cancelCurrentLoad(item: Item) {
        val media = item.message?.media ?: return
        val loader = FileLoader.getInstance(item.account)
        try {
            val doc = media.document
            if (doc != null) {
                loader.cancelLoadFile(doc)
            } else {
                val size = media.photo?.sizes?.let { FileLoader.getClosestPhotoSizeWithSize(it, AndroidUtilities.getPhotoSize()) }
                if (size != null) loader.cancelLoadFile(size)
            }
        } catch (_: Throwable) {
        }
    }

    private fun resolveFile(item: Item): File? {
        val media = item.message?.media ?: return null
        val loader = FileLoader.getInstance(item.account)
        val doc = media.document
        if (doc != null) {
            return listOf(false, true)
                .mapNotNull { loader.getPathToAttach(doc, it) }
                .firstOrNull { it.exists() && it.length() > 0 }
        }
        val photo = media.photo ?: return null
        for (i in photo.sizes.indices.reversed()) {
            val found = listOf(false, true)
                .mapNotNull { loader.getPathToAttach(photo.sizes[i], it) }
                .firstOrNull { it.exists() && it.length() > 0 }
            if (found != null) return found
        }
        return null
    }

    private fun saveAndFinish(item: Item, file: File) {
        val doc = item.message?.media?.document
        val type = when {
            doc == null -> 0
            doc.attributes.any { it is TLRPC.TL_documentAttributeVideo } -> 1
            doc.attributes.any { it is TLRPC.TL_documentAttributeAudio } -> 3
            else -> 2
        }
        val saved = try {
            MediaController.saveFileInternal(type, file, item.name) != null
        } catch (_: Throwable) {
            false
        }
        if (saved) {
            item.state = STATE_DONE
            doneCount++
        } else {
            item.state = STATE_FAILED
            failedCount++
        }
        current = null
        persist()
        updateNotification()
        pump()
    }

    private fun failCurrent() {
        val item = current ?: return
        item.state = STATE_FAILED
        failedCount++
        current = null
        persist()
        updateNotification()
        pump()
    }

    private fun finishQueue() {
        // xgram: count from the items themselves so the numbers survive a process restart mid-queue
        val done = items.count { it.state == STATE_DONE }
        val failed = items.count { it.state == STATE_FAILED }
        val summary = LocaleController.formatString(R.string.XgBatchQueueDoneText, done, failed)
        items.clear()
        doneCount = 0
        failedCount = 0
        persist()
        stopService()
        postSummary(LocaleController.getString(R.string.XgBatchQueueDoneTitle), summary)
    }

    // ---- events ----
    private fun ensureObservers() {
        val delegate = observer ?: object : NotificationCenter.NotificationCenterDelegate {
            override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
                handleEvent(id, account, args)
            }
        }.also { observer = it }
        for (account in distinctAccounts()) {
            if (observedAccounts.add(account)) {
                val center = NotificationCenter.getInstance(account)
                center.addObserver(delegate, NotificationCenter.fileLoaded)
                center.addObserver(delegate, NotificationCenter.fileLoadFailed)
                center.addObserver(delegate, NotificationCenter.fileLoadProgressChanged)
            }
        }
    }

    private fun distinctAccounts(): Set<Int> {
        val set = HashSet<Int>()
        for (item in items) set.add(item.account)
        return set
    }

    private fun removeObservers() {
        val delegate = observer ?: return
        for (account in observedAccounts) {
            val center = NotificationCenter.getInstance(account)
            center.removeObserver(delegate, NotificationCenter.fileLoaded)
            center.removeObserver(delegate, NotificationCenter.fileLoadFailed)
            center.removeObserver(delegate, NotificationCenter.fileLoadProgressChanged)
        }
        observedAccounts.clear()
    }

    private fun handleEvent(id: Int, account: Int, args: Array<out Any?>) {
        AndroidUtilities.runOnUIThread {
            if (!serviceRunning) return@runOnUIThread
            val item = current ?: return@runOnUIThread
            if (account != item.account) return@runOnUIThread
            when (id) {
                NotificationCenter.fileLoadProgressChanged -> {
                    val name = args.getOrNull(0) as? String ?: return@runOnUIThread
                    if (name != item.attachName) return@runOnUIThread
                    item.lastActivity = SystemClock.elapsedRealtime()
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastProgressAt > PROGRESS_MIN_INTERVAL_MS) {
                        lastProgressAt = now
                        updateNotification((args.getOrNull(1) as? Long) ?: 0L, (args.getOrNull(2) as? Long) ?: item.size)
                    }
                }
                NotificationCenter.fileLoaded -> {
                    val name = args.getOrNull(0) as? String
                    val hint = args.getOrNull(1) as? File
                    if (name != null && name == item.attachName) {
                        val file = hint?.takeIf { it.exists() && it.length() > 0 } ?: resolveFile(item)
                        if (file != null) saveAndFinish(item, file)
                    } else if (name == null && item.attachName == null) {
                        val file = resolveFile(item)
                        if (file != null) saveAndFinish(item, file)
                    }
                }
                NotificationCenter.fileLoadFailed -> {
                    val name = args.getOrNull(0) as? String ?: return@runOnUIThread
                    if (name != item.attachName || paused) return@runOnUIThread
                    item.retries++
                    if (item.retries <= MAX_RETRIES) {
                        AndroidUtilities.runOnUIThread({ requestLoad(item) }, 1000)
                    } else {
                        failCurrent()
                    }
                }
            }
        }
    }

    // ---- persistence ----
    private fun loadFromDisk() {
        if (loadedFromDisk) return
        loadedFromDisk = true
        val json = XgConfig.BATCH_QUEUE_DATA.value
        if (json.isNullOrEmpty()) return
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val state = o.optInt("t", STATE_PENDING)
                // xgram: only work that is still pending resumes, finished or failed entries drop
                if (state == STATE_DONE || state == STATE_FAILED) continue
                items.add(
                    Item(
                        o.optInt("a"),
                        o.optLong("d"),
                        o.optInt("m"),
                        o.optString("n", "file"),
                        o.optLong("s"),
                        if (state == STATE_DOWNLOADING) STATE_PENDING else state
                    )
                )
            }
            if (items.isNotEmpty()) paused = array.getJSONObject(0).optBoolean("p", false)
        } catch (_: Throwable) {
            items.clear()
        }
    }

    private fun persist() {
        try {
            val array = JSONArray()
            for (item in items) {
                val o = JSONObject()
                o.put("a", item.account)
                o.put("d", item.dialogId)
                o.put("m", item.messageId)
                o.put("n", item.name)
                o.put("s", item.size)
                o.put("t", item.state)
                o.put("p", paused)
                array.put(o)
            }
            XgConfig.BATCH_QUEUE_DATA.value = array.toString()
        } catch (_: Throwable) {
        }
    }

    // ---- notification ----
    internal fun buildNotification(context: Context): Notification = buildBuilder(context).build()

    private fun buildBuilder(context: Context): Notification.Builder {
        ensureChannel(context)
        val total = items.size
        val processed = items.count { it.state == STATE_DONE || it.state == STATE_FAILED }
        val downloading = items.firstOrNull { it.state == STATE_DOWNLOADING }
        val waiting = items.any { it.state == STATE_PENDING }
        val shown = (processed + if (downloading != null) 1 else 0).coerceAtMost(total)
        val idle = downloading == null && (!waiting || paused)
        val title = if (idle) {
            LocaleController.getString(R.string.XgBatchQueuePaused)
        } else {
            LocaleController.formatString(R.string.XgBatchQueueDownloading, shown, total)
        }
        val builder = builder(context)
            .setSmallIcon(R.drawable.msg_download)
            .setContentTitle(title)
            .setContentText(downloading?.name ?: "")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent(context))
            .addAction(
                0,
                LocaleController.getString(if (paused) R.string.XgBatchQueueResume else R.string.XgBatchQueuePause),
                action(context, if (paused) ACTION_RESUME else ACTION_PAUSE, 1)
            )
            .addAction(0, LocaleController.getString(R.string.XgBatchQueueCancel), action(context, ACTION_CANCEL, 2))
        if (total > 0) {
            builder.setProgress(total, shown, false)
        }
        return builder
    }

    internal fun updateNotification() {
        if (!serviceRunning) return
        post(ApplicationLoader.applicationContext, buildNotification(ApplicationLoader.applicationContext))
    }

    private fun updateNotification(loaded: Long, total: Long) {
        if (!serviceRunning) return
        val context = ApplicationLoader.applicationContext
        val builder = buildBuilder(context)
        val item = current
        if (item != null && total > 0) {
            builder.setContentText("${item.name} · ${AndroidUtilities.formatFileSize(loaded)} / ${AndroidUtilities.formatFileSize(total)}")
            builder.setProgress(100, ((loaded * 100) / total).toInt().coerceIn(0, 100), false)
        }
        post(context, builder.build())
    }

    private fun postSummary(title: String, text: String) {
        val context = ApplicationLoader.applicationContext
        ensureChannel(context)
        val notification = builder(context)
            .setSmallIcon(R.drawable.msg_download)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context))
            .build()
        post(context, notification, SUMMARY_NOTIFICATION_ID)
    }

    private fun post(context: Context, notification: Notification, id: Int = NOTIFICATION_ID) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(id, notification)
    }

    private fun builder(context: Context): Notification.Builder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }

    private fun contentIntent(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(
            context,
            3,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun action(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, BatchDownloadService::class.java).setAction(action)
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            LocaleController.getString(R.string.XgBatchQueueChannel),
            NotificationManager.IMPORTANCE_LOW
        )
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }
}
