package com.xgram.helpers.chat

import android.hardware.camera2.CameraCharacteristics
import android.media.MediaCodecList
import android.media.MediaFormat
import org.telegram.utils.recorder.round.RoundVideoSession
import org.telegram.utils.settings.SharedSettings
import android.util.Range
import android.util.Rational
import android.view.Gravity
import com.xgram.helpers.vibration.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.xgram.XgConfig
import com.xgram.core.camera.ExposureEv
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.ZoomControlView
import org.telegram.ui.Stories.recorder.FlashViews

object RoundRecorderHelper {
    // xgram: 3x finger ratio comfortably reaches container edge-to-edge
    private const val MAX_PINCH_RATIO = 3f

    @JvmStatic
    fun shouldMirrorFront(isFrontface: Boolean): Boolean =
        isFrontface && XgConfig.ROUND_RECORDER_MIRROR_FRONT.value

    @JvmStatic
    fun mirroredVertexMatrix(m: FloatArray): FloatArray {
        val out = m.clone()
        out[0] = -out[0]
        out[4] = -out[4]
        out[8] = -out[8]
        out[12] = -out[12]
        return out
    }

    @JvmStatic
    fun pinchDeltaT(fingerRatio: Float): Float {
        val dR = fingerRatio - 1f
        val magnitude = minOf(1f, kotlin.math.abs(dR) / (MAX_PINCH_RATIO - 1f))
        return kotlin.math.sign(dR) * magnitude * magnitude
    }

    @JvmStatic
    fun mapZoomT(t: Float, min: Float, max: Float): Float =
        if (XgConfig.ROUND_RECORDER_EXPONENTIAL_ZOOM.value && min > 0f) {
            (min * Math.pow((max / min).toDouble(), t.toDouble())).toFloat()
        } else {
            min + t * (max - min)
        }

    private fun tFromZoom(zoom: Float, min: Float, max: Float): Float {
        if (max <= min) return 0f
        val t = if (XgConfig.ROUND_RECORDER_EXPONENTIAL_ZOOM.value && min > 0f) {
            (Math.log((zoom / min).toDouble()) / Math.log((max / min).toDouble())).toFloat()
        } else {
            (zoom - min) / (max - min)
        }
        return t.coerceIn(0f, 1f)
    }

    @JvmStatic
    fun zoomToT(zoom: Float, min: Float, max: Float): Float = tFromZoom(zoom, min, max)

    private val ZOOM_BUTTON_CANDIDATES = floatArrayOf(1f, 2f, 3f, 5f, 10f)

    @JvmStatic
    fun zoomLevelsFor(maxZoom: Float): List<Float> =
        ZOOM_BUTTON_CANDIDATES.filter { it <= maxZoom + 0.01f }.ifEmpty { listOf(1f) }

    // new recorder's setZoom takes linear progress over [1, maxRatio]
    @JvmStatic
    fun zoomTToProgress(t: Float, maxRatio: Float): Float =
        if (maxRatio <= 1f) 0f else (mapZoomT(t.coerceIn(0f, 1f), 1f, maxRatio) - 1f) / (maxRatio - 1f)

    @JvmStatic
    fun zoomProgressToT(progress: Float, maxRatio: Float): Float =
        tFromZoom(1f + progress * (maxRatio - 1f), 1f, maxRatio)

    @JvmStatic
    fun attachZoomSlider(parent: FrameLayout, onZoom: Utilities.Callback<Float>): ZoomControlView? {
        if (!XgConfig.ROUND_RECORDER_ZOOM_SLIDER.value) return null
        val view = ZoomControlView(parent.context)
        view.alpha = 0f
        view.visibility = View.GONE
        view.setZoom(0f, false)
        view.setDelegate { z -> onZoom.run(z) }
        parent.addView(
            view,
            LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT, 50f,
                Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM,
                24f, 0f, 24f, 70f,
            ),
        )
        return view
    }

    @JvmStatic
    fun setSliderVisible(slider: ZoomControlView?, visible: Boolean) {
        if (slider == null) return
        slider.animate().cancel()
        if (visible) {
            slider.visibility = View.VISIBLE
            slider.animate().alpha(1f).setDuration(180).start()
        } else {
            slider.animate().alpha(0f).setDuration(180)
                .withEndAction { slider.visibility = View.GONE }
                .start()
        }
    }

    @JvmStatic
    fun attachZoomButtons(parent: FrameLayout, onLevel: Utilities.Callback<Float>): ZoomLevelButtonsView? {
        if (!XgConfig.ROUND_RECORDER_ZOOM_BUTTONS.value) return null
        val view = ZoomLevelButtonsView(parent.context)
        view.alpha = 0f
        view.visibility = View.GONE
        view.setDelegate(onLevel)
        parent.addView(
            view,
            LayoutHelper.createFrame(
                LayoutHelper.WRAP_CONTENT, 30f,
                Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM,
                24f, 0f, 24f, 110f,
            ),
        )
        return view
    }

    @JvmStatic
    fun setButtonsVisible(buttons: ZoomLevelButtonsView?, visible: Boolean) {
        if (buttons == null) return
        buttons.animate().cancel()
        if (visible) {
            buttons.visibility = View.VISIBLE
            buttons.animate().alpha(1f).setDuration(180).start()
        } else {
            buttons.animate().alpha(0f).setDuration(180)
                .withEndAction { buttons.visibility = View.GONE }
                .start()
        }
    }

    @JvmStatic
    fun selectFpsRange(characteristics: CameraCharacteristics?, request60Fps: Boolean): Range<Int> {
        if (!request60Fps || characteristics == null) return Range(30, 30)
        val availableRanges = characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?: return Range(30, 30)

        // xgram: require strict 60 FPS range; variable ranges cause encoder stalls and send failures
        val fixed60 = availableRanges.firstOrNull { it.lower == 60 && it.upper == 60 }
        if (fixed60 != null) return fixed60

        return Range(30, 30)
    }

@JvmStatic
    fun videoBitrate(defaultBps: Int): Int = SharedSettings.roundVideoVideoBitrate.get().let { if (it == RoundBitrateBudget.AUTO) RoundBitrateBudget.START_BPS else it.takeIf { v -> v > 0 } ?: defaultBps }

    @JvmStatic
    fun outputResolution(default: RoundVideoSession.OutputResolution): RoundVideoSession.OutputResolution {
        // xgram: 512p — максимум, который сервер Telegram принимает как кружок (720p и выше конвертирует в обычное видео)
        if ((default == RoundVideoSession.OutputResolution.P720 || default == RoundVideoSession.OutputResolution.P512)
            && !avcEncoderSupports(default.size, 30)
        ) {
            return RoundVideoSession.OutputResolution.P480
        }
        return default
    }

    @JvmStatic
    fun frameRate(
        resolution: RoundVideoSession.OutputResolution,
        default: RoundVideoSession.FrameRate,
    ): RoundVideoSession.FrameRate {
        if ((resolution == RoundVideoSession.OutputResolution.P720 || resolution == RoundVideoSession.OutputResolution.P512)
            && default == RoundVideoSession.FrameRate.FPS_60
            && !avcEncoderSupports(resolution.size, 60)
        ) return RoundVideoSession.FrameRate.FPS_30
        return default
    }

    private fun avcEncoderSupports(size: Int, fps: Int): Boolean = runCatching {
        val info = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { codec ->
            codec.isEncoder && codec.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) }
        } ?: return@runCatching false
        info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
            .areSizeAndRateSupported(size, size, fps.toDouble())
    }.getOrDefault(false)

    @JvmStatic
    fun audioBitrate(defaultBps: Int): Int =
        XgConfig.ROUND_AUDIO_BITRATE.value.takeIf { it > 0 }?.times(1000) ?: defaultBps

    @JvmStatic
    fun audioSource(defaultSource: Int): Int = when (XgConfig.ROUND_AUDIO_SOURCE.value) {
        1 -> android.media.MediaRecorder.AudioSource.DEFAULT
        2 -> android.media.MediaRecorder.AudioSource.MIC
        3 -> android.media.MediaRecorder.AudioSource.CAMCORDER
        4 -> if (android.os.Build.VERSION.SDK_INT >= 24) android.media.MediaRecorder.AudioSource.UNPROCESSED else android.media.MediaRecorder.AudioSource.MIC
        else -> defaultSource
    }

    private fun updateAeButtonIcon(button: FlashViews.ImageViewInvertable, locked: Boolean) {
        val resId = if (locked) R.drawable.xg_camera_ae_locked else R.drawable.xg_camera_ae_unlocked
        button.setImageResource(resId)
    }

    private val EXPOSURE_EV_CANDIDATES = floatArrayOf(-2f, -1f, 0f, 1f, 2f)

    @JvmStatic
    fun exposureLevelsFor(range: Range<Int>?, step: Rational?): List<Float> {
        if (range == null || step == null) return listOf(0f)
        return EXPOSURE_EV_CANDIDATES
            .filter { ev -> ExposureEv.isRepresentable(ev, step.numerator, step.denominator, range.lower, range.upper) }
            .ifEmpty { listOf(0f) }
    }

    @JvmStatic
    fun attachExposureButtons(parent: FrameLayout, onLevel: Utilities.Callback<Float>): ExposureLevelButtonsView? {
        if (!XgConfig.ROUND_RECORDER_EXPOSURE_LEVELS.value) return null
        return addExposureButtons(parent, onLevel, 150f)
    }

    fun addExposureButtons(parent: FrameLayout, onLevel: Utilities.Callback<Float>, bottomMargin: Float): ExposureLevelButtonsView {
        val view = ExposureLevelButtonsView(parent.context)
        view.alpha = 0f
        view.visibility = View.GONE
        view.setDelegate(onLevel)
        parent.addView(
            view,
            LayoutHelper.createFrame(
                LayoutHelper.WRAP_CONTENT, 30f,
                Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM,
                24f, 0f, 24f, bottomMargin,
            ),
        )
        return view
    }

    @JvmStatic
    fun setExposureButtonsVisible(buttons: ExposureLevelButtonsView?, visible: Boolean) {
        if (buttons == null) return
        buttons.animate().cancel()
        if (visible) {
            buttons.visibility = View.VISIBLE
            buttons.animate().alpha(1f).setDuration(180).start()
        } else {
            buttons.animate().alpha(0f).setDuration(180)
                .withEndAction { buttons.visibility = View.GONE }
                .start()
        }
    }

    fun interface RoundSessionProvider {
        fun get(): RoundVideoSession?
    }

    @JvmStatic
    fun isAeLocked(session: RoundVideoSession?): Boolean =
        session?.isAeLocked() ?: XgConfig.ROUND_RECORDER_LOCK_EXPOSURE.value

    // separate name, not an overload: a lambda body valid for both SAM return types (() -> null) makes Java call sites ambiguous
    @JvmStatic
    fun attachRoundAeLockButton(
        parent: LinearLayout,
        provider: RoundSessionProvider,
    ): FlashViews.ImageViewInvertable? {
        if (!XgConfig.ROUND_RECORDER_EXPOSURE_BUTTON.value) return null
        val button = FlashViews.ImageViewInvertable(parent.context)
        button.scaleType = ImageView.ScaleType.CENTER
        button.contentDescription = LocaleController.getString(R.string.XgRoundRecorderLockExposure)
        updateAeButtonIcon(button, isAeLocked(provider.get()))
        button.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val session = provider.get() ?: return@setOnClickListener
            session.setAeLocked(!session.isAeLocked())
            updateAeButtonIcon(button, session.isAeLocked())
        }
        parent.addView(button, LayoutHelper.createLinear(44, 44))
        return button
    }

    @JvmStatic
    fun syncAeButton(button: FlashViews.ImageViewInvertable?, session: RoundVideoSession?) {
        if (button == null) return
        updateAeButtonIcon(button, isAeLocked(session))
    }
}
