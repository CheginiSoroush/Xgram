@file:Suppress("DEPRECATION")

package com.xgram.helpers.media

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.TextUtils
import androidx.media3.extractor.jpeg.MotionPhotoDescription
import androidx.media3.extractor.jpeg.XmpMotionPhotoDescriptionParser
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.ImageLoader
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.MediaController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.Utilities
import org.telegram.ui.PhotoViewer
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object GalleryHelper {
    private class Entry(val dateModified: Long, val description: MotionPhotoDescription?)

    private val cache = ConcurrentHashMap<Int, Entry>()

    private val MOTION_SIGNATURES = arrayOf(
        "MotionPhoto".toByteArray(Charsets.US_ASCII),
        "MicroVideo".toByteArray(Charsets.US_ASCII),
    )

    @JvmStatic
    fun lookupXmp(imageId: Int, dateModified: Long, xmpBlob: ByteArray): MotionPhotoDescription? {
        val cached = cache[imageId]
        if (cached != null && cached.dateModified == dateModified) {
            return cached.description
        }
        if (!containsSignature(xmpBlob)) {
            put(imageId, Entry(dateModified, null))
            return null
        }
        val description = try {
            XmpMotionPhotoDescriptionParser.parse(String(xmpBlob))
        } catch (_: Exception) {
            null
        }
        put(imageId, Entry(dateModified, description))
        return description
    }

    private fun put(imageId: Int, entry: Entry) {
        if (cache.size >= 5000) cache.clear()
        cache[imageId] = entry
    }

    private fun containsSignature(blob: ByteArray): Boolean {
        for (sig in MOTION_SIGNATURES) {
            if (findSequence(blob, sig) >= 0) return true
        }
        return false
    }

    private fun findSequence(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        val end = haystack.size - needle.size
        outer@ for (i in 0..end) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private val pendingInserts = HashSet<Long>()
    private val pendingUpdates = HashSet<Long>()
    private val pendingLock = Any()
    @Volatile
    private var forceFullRescan = false
    private var incrementalRetryScheduled = false
    private val invalidatedThumbIds = HashSet<Int>()
    @Volatile
    private var cachedCameraAlbumId: Int? = null

    private val IMAGE_URI_RE = Regex("""^content://media/[^/]+/images/media/(\d+)$""")
    private val VIDEO_URI_RE = Regex("""^content://media/[^/]+/video/media/(\d+)$""")

    @JvmStatic
    fun invalidateThumbnailIfChanged(
        receiver: ImageReceiver,
        previous: MediaController.PhotoEntry?,
        current: MediaController.PhotoEntry,
    ) {
        val invalidated = if (previous === current) {
            invalidatedThumbIds.remove(current.imageId)
        } else {
            hasMediaChanged(previous, current)
        }
        if (!invalidated) return
        receiver.imageKey?.let { ImageLoader.getInstance().removeImage(it) }
        receiver.clearImage()
    }

    @JvmStatic
    fun refreshPhotoViewer(album: MediaController.AlbumEntry?) {
        if (album == null || !PhotoViewer.hasInstance()) return
        val viewer = PhotoViewer.getInstance()
        if (!viewer.isVisible) return
        val index = viewer.currentIndex
        val photos = viewer.imagesArrLocals
        if (index !in photos.indices) return
        val previous = photos[index] as? MediaController.PhotoEntry ?: return
        val current = album.photos.firstOrNull { it.imageId == previous.imageId } ?: return
        if (previous === current) return
        android.util.Log.d("xg-gallery", "refreshPhotoViewer id=${previous.imageId} changed=${hasMediaChanged(previous, current)} editing=${viewer.xg_isInEditMode()}")
        viewer.xg_reloadCurrentPhoto(current, hasMediaChanged(previous, current))
    }

    @JvmStatic
    fun isPhotoViewerEditing(): Boolean {
        return PhotoViewer.hasInstance() && PhotoViewer.getInstance().xg_isInEditMode()
    }

    @JvmStatic
    fun reconcileSendEntry(index: Int, resolved: MediaController.PhotoEntry?): MediaController.PhotoEntry? {
        if (!PhotoViewer.hasInstance()) return resolved
        val viewer = PhotoViewer.getInstance()
        if (!viewer.isVisible) return resolved
        val photos = viewer.imagesArrLocals
        if (index !in photos.indices) return resolved
        val shown = photos[index] as? MediaController.PhotoEntry ?: return resolved
        if (shown === resolved) return resolved
        android.util.Log.e("xg-gallery", "reconcileSendEntry: mismatch at index=$index shown=${shown.imageId} resolved=${resolved?.imageId}")
        if (resolved != null && resolved.imageId == shown.imageId) {
            resolved.copyFrom(shown)
            return resolved
        }
        return shown
    }

    private fun hasMediaChanged(
        previous: MediaController.PhotoEntry?,
        current: MediaController.PhotoEntry,
    ): Boolean {
        if (previous == null || previous.imageId != current.imageId) return false
        return previous.dateTaken != current.dateTaken ||
            previous.size != current.size ||
            previous.width != current.width ||
            previous.height != current.height ||
            previous.orientation != current.orientation ||
            previous.path != current.path
    }

    @JvmStatic
    fun recordEvent(uri: Uri?, flags: Int) {
        // xgram: the fork-side MediaStore diffing targeted the 13.3.1 gallery scan; 13.4.6 moved
        // to GalleryStore/GalleryUpdater which watches MediaStore and updates incrementally on
        // its own, so this observer hook is kept only for the patched call sites.
        android.util.Log.d("xg-gallery", "recordEvent uri=$uri flags=$flags (handled by GalleryStore)")
    }

    @JvmStatic
    fun markFullScanComplete(cameraAlbumId: Int?) {
        cachedCameraAlbumId = cameraAlbumId
        invalidatedThumbIds.clear()
        android.util.Log.d("xg-gallery", "markFullScanComplete")
    }

    @JvmStatic
    fun tryConsumeIncremental(guid: Int): Boolean {
        // xgram: 13.4.6 owns incremental gallery updates through GalleryStore, so every change
        // falls through to a (now cheap) GalleryStore reload instead of the fork-side diff.
        return false
    }
}
