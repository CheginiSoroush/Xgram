package com.xgram.helpers.chat

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.BitmapDrawable
import android.hardware.Camera
import android.util.Log
import android.util.Range
import android.util.Rational
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.xgram.XgConfig
import com.xgram.XgConfig.AttachCameraModeItem.Companion.FAB
import com.xgram.XgConfig.AttachCameraModeItem.Companion.INSTANT
import com.xgram.XgConfig.AttachCameraModeItem.Companion.STATIC
import com.xgram.XgConfig.AttachCameraModeItem.Companion.TAB
import com.xgram.core.camera.ExposureEv
import com.xgram.core.camera.FrameSize
import com.xgram.core.camera.RecordingSizePicker
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ImageLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.messenger.camera.CameraSession
import org.telegram.messenger.camera.CameraView
import org.telegram.messenger.camera.Size
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.ChatAttachAlert
import org.telegram.ui.Components.ChatAttachAlertPhotoLayout
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.util.Locale

object AttachCameraHelper {
    private var pendingOpen: WeakReference<ChatAttachAlert>? = null

    @JvmStatic
    fun shouldMirrorFront(isFrontface: Boolean): Boolean =
        isFrontface && XgConfig.ATTACH_CAMERA_MIRROR_FRONT.value

    @JvmStatic
    fun mirrorPhotoFile(file: File): Boolean {
        try {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return false
            val matrix = Matrix().apply { postScale(-1f, 1f) }
            val mirrored = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (mirrored !== bitmap) bitmap.recycle()
            FileOutputStream(file).use { out ->
                mirrored.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.flush()
                out.fd.sync()
            }
            val size = (AndroidUtilities.getPhotoSize() / AndroidUtilities.density).toInt()
            val key = String.format(Locale.US, "%s@%d_%d", Utilities.MD5(file.absolutePath), size, size)
            ImageLoader.getInstance().putImageToCache(BitmapDrawable(mirrored), key, false)
            return true
        } catch (t: Throwable) {
            Log.d("XgMirror", "mirrorPhotoFile failed", t)
            return false
        }
    }

    @JvmStatic
    fun isInstant(): Boolean = XgConfig.ATTACH_CAMERA_MODE.value == INSTANT

    @JvmStatic
    fun isSquareTile(): Boolean = XgConfig.ATTACH_CAMERA_SQUARE.value

    @JvmStatic
    fun cameraTileHeight(itemSize: Int, gap: Int): Int =
        if (isSquareTile()) itemSize else itemSize * 2 + gap

    fun isFab(): Boolean = XgConfig.ATTACH_CAMERA_MODE.value == FAB

    fun isTab(): Boolean = XgConfig.ATTACH_CAMERA_MODE.value == TAB

    @JvmStatic
    fun hasCameraOutsideGrid(alert: ChatAttachAlert): Boolean {
        val mode = XgConfig.ATTACH_CAMERA_MODE.value
        if (mode == INSTANT || mode == STATIC) return false
        val chatActivity = alert.baseFragment as? ChatActivity ?: return false
        return chatActivity.chatActivityEnterView != null
    }

    @JvmStatic
    fun hasCameraTab(alert: ChatAttachAlert): Boolean =
        isTab() && alert.photoLayout?.xg_cameraOutsideGrid == true

    @JvmStatic
    fun addFab(alert: ChatAttachAlert, container: FrameLayout, resourcesProvider: Theme.ResourcesProvider?) {
        if (!isFab() || alert.photoLayout?.xg_cameraOutsideGrid != true) return

        val fab = ImageView(container.context).apply {
            setImageResource(R.drawable.camera)
            colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = LocaleController.getString(R.string.XgAttachCamera)
            AttachFabHelper.applyFabStyle(this, resourcesProvider)
            setOnClickListener { openCamera(alert) }
            setOnLongClickListener { openSystemCamera(alert); true }
        }

        AttachFabHelper.install(alert, container, fab, AttachFabHelper.createLayoutParams())
    }

    @JvmStatic
    fun openCamera(alert: ChatAttachAlert) {
        val layout = alert.photoLayout ?: return
        if (alert.currentAttachLayout !== layout) {
            pendingOpen = WeakReference(alert)
            alert.showLayout(layout)
            return
        }
        openCameraNow(alert, layout)
    }

    @JvmStatic
    fun onLayoutShown(layout: ChatAttachAlertPhotoLayout) {
        val alert = pendingOpen?.get() ?: return
        if (alert.photoLayout !== layout) return
        pendingOpen = null
        openCameraNow(alert, layout)
    }

    @JvmStatic
    fun onLongClickTab(alert: ChatAttachAlert, view: View): Boolean {
        if (view.tag != ChatAttachAlert.xg_TAG_CAMERA) return false
        openSystemCamera(alert)
        return true
    }

    @JvmStatic
    fun openSystemCamera(alert: ChatAttachAlert) {
        alert.delegate?.didPressedButton(0, false, true, 0, 0, 0L, alert.isCaptionAbove, false, 0L)
    }

    private fun openCameraNow(alert: ChatAttachAlert, layout: ChatAttachAlertPhotoLayout) {
        if (ContextCompat.checkSelfPermission(layout.context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            openSystemCamera(alert)
            return
        }
        layout.openCameraByClick()
    }

    // xgram: attach CameraView is hard-wired to Camera1, so exposure goes through Camera.Parameters only
    @JvmStatic
    fun attachExposureButtons(parent: FrameLayout, onLevel: Utilities.Callback<Float>): ExposureLevelButtonsView? {
        if (!XgConfig.ATTACH_CAMERA_EXPOSURE_LEVELS.value) return null
        return RoundRecorderHelper.addExposureButtons(parent, onLevel, 134f)
    }

    @JvmStatic
    fun hideExposureButtons(buttons: ExposureLevelButtonsView?) {
        RoundRecorderHelper.setExposureButtonsVisible(buttons, false)
    }

    @JvmStatic
    fun syncExposureButtons(buttons: ExposureLevelButtonsView?, cameraView: CameraView?, visible: Boolean) {
        if (buttons == null) return
        val session = if (visible) cameraView?.getCameraSession()?.camera1Session else null
        if (session == null) {
            RoundRecorderHelper.setExposureButtonsVisible(buttons, false)
            return
        }
        val info = session.cameraInfo
        val item = exposureItem(info)
        session.xg_setExposureEv(item.value)
        val step = info.xg_exposureStep
        val range = if (step != null && (info.xg_exposureMin < 0 || info.xg_exposureMax > 0)) {
            Range(info.xg_exposureMin, info.xg_exposureMax)
        } else {
            null
        }
        buttons.setLevels(RoundRecorderHelper.exposureLevelsFor(range, step))
        buttons.setActiveLevel(item.value)
        RoundRecorderHelper.setExposureButtonsVisible(buttons, true)
    }

    @JvmStatic
    fun onExposureSelected(cameraView: CameraView?, ev: Float) {
        val session = cameraView?.getCameraSession()?.camera1Session ?: return
        exposureItem(session.cameraInfo).value = ev
        session.xg_setExposureEv(ev)
    }

    private fun exposureItem(info: org.telegram.messenger.camera.CameraInfo) =
        if (info.isFrontface()) XgConfig.ATTACH_CAMERA_EXPOSURE_FRONT else XgConfig.ATTACH_CAMERA_EXPOSURE_BACK

    // xgram: Camera1 gives the step as a float, so a Rational is fitted and stored in CameraInfo
    @JvmStatic
    fun applyExposure(params: Camera.Parameters, info: org.telegram.messenger.camera.CameraInfo, ev: Float) {
        if (!XgConfig.ATTACH_CAMERA_EXPOSURE_LEVELS.value) return
        try {
            val step = params.exposureCompensationStep
            if (step <= 0f) return
            val (num, den) = ExposureEv.stepFraction(step) ?: return
            info.xg_exposureStep = Rational(num, den)
            info.xg_exposureMin = params.minExposureCompensation
            info.xg_exposureMax = params.maxExposureCompensation
            params.exposureCompensation = ExposureEv.evToSteps(ev, num, den, info.xg_exposureMin, info.xg_exposureMax)
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun markAttachRecorder(sessionObject: Any?) {
        if (sessionObject is CameraSession) {
            sessionObject.xg_attachRecorder = XgConfig.ATTACH_CAMERA_RESOLUTION.value > 0
        }
    }

    @JvmStatic
    fun pickRecorderVideoSize(sizes: ArrayList<Size>?, session: CameraSession): Size? {
        if (!session.xg_attachRecorder) return null
        val target = when (XgConfig.ATTACH_CAMERA_RESOLUTION.value) {
            2 -> 1080
            1 -> 720
            else -> return null
        }
        if (sizes.isNullOrEmpty()) return null
        val picker = RecordingSizePicker(16f / 9f, floor = 480, ceiling = target * 3 / 2, target = target)
        val chosen = picker.pick(sizes.map { FrameSize(it.width, it.height) }) ?: return null
        return sizes.firstOrNull { it.width == chosen.width && it.height == chosen.height }
    }
}
