package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Stories.recorder.DualCameraView
import org.telegram.utils.recorder.round.RoundVideoSession
import org.telegram.utils.settings.SharedSettings

class CameraSoundSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgCameraSound)

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val newRecorder = SharedSettings.roundVideoCamera2Enabled.get()

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgRoundVideos)))
        items.add(
            UItem.asButton(
                BUTTON_ROUND_DEFAULT_CAMERA,
                R.drawable.xgram_camera,
                LocaleController.getString(R.string.XgRoundDefaultCamera),
                when (XgConfig.ROUND_DEFAULT_CAMERA.value) {
                    2 -> LocaleController.getString(R.string.XgRoundCameraRear)
                    3 -> LocaleController.getString(R.string.XgRoundCameraAsk)
                    else -> LocaleController.getString(R.string.XgRoundCameraFront)
                }
            )
        )
        items.add(
            UItem.asCheck(
                TOGGLE_ROUND_NEW_RECORDER,
                LocaleController.getString(R.string.XgRoundVideoUseNewRecorder),
            ).setChecked(newRecorder)
        )
        // xgram: FPS и битрейт — общая настройка кружочков (SharedSettings), действует на оба рекордера
        items.add(
            UItem.asButton(
                BUTTON_ROUND_FRAME_RATE,
                LocaleController.getString(R.string.RoundVideoFrameRate),
                SharedSettings.roundVideoFrameRate.get().value.toString() + " FPS",
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_ROUND_BITRATE,
                LocaleController.getString(R.string.RoundVideoBitrate),
                formatRoundBitrate(SharedSettings.roundVideoVideoBitrate.get()),
            )
        )
        items.add(
            UItem.asCheck(
                TOGGLE_ROUND_RECORDER_ZOOM_SLIDER,
                LocaleController.getString(R.string.XgRoundRecorderZoomSlider),
            ).setChecked(XgConfig.ROUND_RECORDER_ZOOM_SLIDER.value)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_CAMERA_START_WIDE_ANGLE,
                LocaleController.getString(R.string.XgCameraStartWideAngle),
            ).setChecked(XgConfig.CAMERA_START_WIDE_ANGLE.value)
        )
        if (newRecorder) {
            items.add(
                UItem.asButton(
                    BUTTON_ROUND_VIDEO_RESOLUTION,
                    LocaleController.getString(R.string.RoundVideoOutputResolution),
                    SharedSettings.roundVideoOutputResolution.get().size.toString() + "p",
                )
            )
            items.add(UItem.asButton(BUTTON_ROUND_CAMERA_RESOLUTION, LocaleController.getString(R.string.RoundVideoCameraResolution), roundCameraResolutionLabel(SharedSettings.roundVideoCameraResolution.get())))
            items.add(
                UItem.asCheck(TOGGLE_ROUND_COMPOSITION, LocaleController.getString(R.string.RoundVideoCompositionEnabled))
                    .setChecked(SharedSettings.roundVideoComposition.get())
            )
            items.add(
                UItem.asCheck(
                    TOGGLE_ROUND_EV_SLIDER_RIGHT,
                    LocaleController.getString(R.string.XgRoundRecorderEvSliderRight),
                ).setChecked(XgConfig.ROUND_RECORDER_EV_SLIDER_RIGHT.value)
            )
        } else {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_ROUND_RECORDER_ZOOM_BUTTONS,
                    R.string.XgRoundRecorderZoomButtons,
                    R.string.XgRoundRecorderZoomButtonsInfo,
                    XgConfig.ROUND_RECORDER_ZOOM_BUTTONS.value
                )
            )
            items.add(
                UItem.asCheck(
                    TOGGLE_ROUND_RECORDER_KEEP_ZOOM,
                    LocaleController.getString(R.string.XgRoundRecorderKeepZoom),
                ).setChecked(XgConfig.ROUND_RECORDER_KEEP_ZOOM.value)
            )
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_ROUND_RECORDER_MIRROR_FRONT,
                    R.string.XgRoundRecorderMirrorFront,
                    R.string.XgRoundRecorderMirrorFrontInfo,
                    XgConfig.ROUND_RECORDER_MIRROR_FRONT.value
                )
            )
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_ROUND_RECORDER_EXPONENTIAL_ZOOM,
                    R.string.XgRoundRecorderExponentialZoom,
                    R.string.XgRoundRecorderExponentialZoomInfo,
                    XgConfig.ROUND_RECORDER_EXPONENTIAL_ZOOM.value
                )
            )
            if (DualCameraView.roundDualAvailableStatic(this.context)) {
                items.add(
                    mkTwoLineCheckItem(
                        TOGGLE_ROUND_RECORDER_DUAL_CAMERA,
                        R.string.XgRoundRecorderDualCamera,
                        R.string.XgRoundRecorderDualCameraInfo,
                        XgConfig.ROUND_RECORDER_DUAL_CAMERA.value
                    )
                )
            }
        }
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ROUND_RECORDER_LOCK_EXPOSURE,
                R.string.XgRoundRecorderLockExposure,
                R.string.XgRoundRecorderLockExposureInfo,
                XgConfig.ROUND_RECORDER_LOCK_EXPOSURE.value
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ROUND_RECORDER_EXPOSURE_BUTTON,
                R.string.XgRoundRecorderExposureButton,
                R.string.XgRoundRecorderExposureButtonInfo,
                XgConfig.ROUND_RECORDER_EXPOSURE_BUTTON.value
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ROUND_RECORDER_EXPOSURE_LEVELS,
                R.string.XgRoundRecorderExposureLevels,
                R.string.XgRoundRecorderExposureLevelsInfo,
                XgConfig.ROUND_RECORDER_EXPOSURE_LEVELS.value
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgAttachCamera)))
        items.add(
            UItem.asButton(
                BUTTON_ATTACH_CAMERA_MODE,
                LocaleController.getString(R.string.XgAttachCameraMode),
                attachCameraModeLabel(XgConfig.ATTACH_CAMERA_MODE.value),
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ATTACH_CAMERA_SQUARE,
                R.string.XgAttachCameraSquare,
                R.string.XgAttachCameraSquareInfo,
                XgConfig.ATTACH_CAMERA_SQUARE.value,
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_CAMERA_REAR_FIRST,
                R.string.XgCameraRearFirst,
                R.string.XgCameraRearFirstInfo,
                XgConfig.CAMERA_REAR_FIRST.value,
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ATTACH_CAMERA_MIRROR_FRONT,
                R.string.XgAttachCameraMirrorFront,
                R.string.XgAttachCameraMirrorFrontInfo,
                XgConfig.ATTACH_CAMERA_MIRROR_FRONT.value,
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_ATTACH_CAMERA_RESOLUTION,
                LocaleController.getString(R.string.XgAttachCameraResolution),
                attachResolutionLabel(),
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ATTACH_CAMERA_EXPOSURE_LEVELS,
                R.string.XgAttachCameraExposureLevels,
                R.string.XgAttachCameraExposureLevelsInfo,
                XgConfig.ATTACH_CAMERA_EXPOSURE_LEVELS.value,
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_ATTACH_HIDE_MENU,
                LocaleController.getString(R.string.XgAttachHideMenu),
                LocaleController.getString(R.string.XgAttachHideMenuInfo),
            )
        )
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgVoiceMessages)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_KEEP_SCREEN_ON_RECORDING,
                R.string.XgKeepScreenOnRecording,
                R.string.XgKeepScreenOnRecordingInfo,
                XgConfig.KEEP_SCREEN_ON_RECORDING.value,
            )
        )
        if (XgConfig.ATTACH_CAMERA_MODE.value != XgConfig.AttachCameraModeItem.FAB) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_CHAT_VOICE_IN_ATTACH,
                    R.string.XgChatVoiceInAttach,
                    R.string.XgChatVoiceInAttachInfo,
                    XgConfig.CHAT_VOICE_IN_ATTACH.value,
                    experimental = true,
                )
            )
        }
        items.add(
            UItem.asCheck(
                TOGGLE_CONFIRM_SEND_VOICE,
                LocaleController.getString(R.string.XgConfirmSendVoice),
            ).setChecked(XgConfig.CONFIRM_SEND_VOICE.value)
        )
        items.add(UItem.asButton(BUTTON_ROUND_AUDIO_BITRATE, LocaleController.getString(R.string.XgRoundAudioBitrate), roundAudioBitrateLabel()))
        items.add(UItem.asButton(BUTTON_ROUND_AUDIO_SOURCE, LocaleController.getString(R.string.XgRoundAudioSource), roundAudioSourceLabels()[XgConfig.ROUND_AUDIO_SOURCE.value.coerceIn(0, 4)]))
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            BUTTON_ATTACH_CAMERA_MODE -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgAttachCameraModeInstant),
                    LocaleController.getString(R.string.XgAttachCameraModeStatic),
                    LocaleController.getString(R.string.XgAttachCameraModeFab),
                    LocaleController.getString(R.string.XgAttachCameraModeTab),
                ),
                XgConfig.ATTACH_CAMERA_MODE.value,
            ) { which ->
                XgConfig.ATTACH_CAMERA_MODE.value = which
                listView.adapter.update(true)
            }

            TOGGLE_KEEP_SCREEN_ON_RECORDING -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.KEEP_SCREEN_ON_RECORDING.toggle()
            TOGGLE_CHAT_VOICE_IN_ATTACH -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.CHAT_VOICE_IN_ATTACH.toggle()
            TOGGLE_CONFIRM_SEND_VOICE -> (view as? TextCheckCell)?.isChecked = XgConfig.CONFIRM_SEND_VOICE.toggle()
            TOGGLE_ATTACH_CAMERA_SQUARE -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.ATTACH_CAMERA_SQUARE.toggle()
            TOGGLE_CAMERA_REAR_FIRST -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.CAMERA_REAR_FIRST.toggle()
            TOGGLE_ATTACH_CAMERA_MIRROR_FRONT -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.ATTACH_CAMERA_MIRROR_FRONT.toggle()
            BUTTON_ATTACH_HIDE_MENU -> presentFragment(AttachMenuHideSettingsActivity())
            BUTTON_ATTACH_CAMERA_RESOLUTION -> RadioItemOptions.show(
                this, view,
                listOf(LocaleController.getString(R.string.XgRoundBitrateDefault), "720p", "1080p"),
                XgConfig.ATTACH_CAMERA_RESOLUTION.value.coerceIn(0, 2),
            ) { which ->
                XgConfig.ATTACH_CAMERA_RESOLUTION.value = which
                listView.adapter.update(true)
            }
            TOGGLE_ATTACH_CAMERA_EXPOSURE_LEVELS ->
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.ATTACH_CAMERA_EXPOSURE_LEVELS.toggle()
            BUTTON_ROUND_DEFAULT_CAMERA -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgRoundCameraFront),
                    LocaleController.getString(R.string.XgRoundCameraRear),
                    LocaleController.getString(R.string.XgRoundCameraAsk),
                ),
                (XgConfig.ROUND_DEFAULT_CAMERA.value - 1).coerceIn(0, 2),
            ) { which ->
                XgConfig.ROUND_DEFAULT_CAMERA.value = which + 1
            }

            TOGGLE_ROUND_NEW_RECORDER -> {
                val newRecorder = SharedSettings.roundVideoCamera2Enabled.toggle()
                if (newRecorder) {
                    MessagesController.getGlobalMainSettings().edit().remove("useCamera2Force").apply()
                    MessagesController.getGlobalMainSettings().edit().remove("useCamera2Force_2").apply()
                }
                listView.adapter.update(true)
            }
            TOGGLE_ROUND_COMPOSITION -> (view as? TextCheckCell)?.isChecked = SharedSettings.roundVideoComposition.toggle()
            TOGGLE_ROUND_EV_SLIDER_RIGHT ->
                (view as? TextCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_EV_SLIDER_RIGHT.toggle()
            BUTTON_ROUND_VIDEO_RESOLUTION -> {
                // xgram: порядок в попапе — по убыванию размера; enum не сортируем, чтобы не сдвигать сохранённые ordinal'ы
                val resolutions = RoundVideoSession.OutputResolution.values().sortedByDescending { it.size }
                RadioItemOptions.show(
                    this, view,
                    resolutions.map { it.size.toString() + "p" },
                    resolutions.indexOf(SharedSettings.roundVideoOutputResolution.get()),
                ) { which ->
                    SharedSettings.roundVideoOutputResolution.set(resolutions[which])
                    listView.adapter.update(true)
                }
            }
            BUTTON_ROUND_CAMERA_RESOLUTION -> RadioItemOptions.show(
                this, view,
                RoundVideoSession.CameraResolution.values().map { roundCameraResolutionLabel(it) },
                SharedSettings.roundVideoCameraResolution.get().ordinal,
            ) { which ->
                SharedSettings.roundVideoCameraResolution.set(RoundVideoSession.CameraResolution.values()[which])
                listView.adapter.update(true)
            }
            BUTTON_ROUND_FRAME_RATE -> RadioItemOptions.show(
                this, view, listOf("30 FPS", "60 FPS"),
                if (SharedSettings.roundVideoFrameRate.get() == RoundVideoSession.FrameRate.FPS_30) 0 else 1,
            ) { which ->
                SharedSettings.roundVideoFrameRate.set(if (which == 0) RoundVideoSession.FrameRate.FPS_30 else RoundVideoSession.FrameRate.FPS_60)
                listView.adapter.update(true)
            }
            BUTTON_ROUND_BITRATE -> RadioItemOptions.show(
                this, view, roundBitrates().map { formatRoundBitrate(it) },
                roundBitrates().indexOf(SharedSettings.roundVideoVideoBitrate.get()).coerceAtLeast(0),
            ) { which ->
                SharedSettings.roundVideoVideoBitrate.set(roundBitrates()[which])
                listView.adapter.update(true)
            }
            BUTTON_ROUND_AUDIO_BITRATE -> RadioItemOptions.show(
                this, view, roundAudioBitrates.map { if (it == 0) LocaleController.getString(R.string.XgRoundBitrateDefault) else "$it kbps" },
                roundAudioBitrates.indexOf(XgConfig.ROUND_AUDIO_BITRATE.value).coerceAtLeast(0),
            ) { which ->
                XgConfig.ROUND_AUDIO_BITRATE.value = roundAudioBitrates[which]
                listView.adapter.update(true)
            }
            BUTTON_ROUND_AUDIO_SOURCE -> RadioItemOptions.show(
                this, view, roundAudioSourceLabels(), XgConfig.ROUND_AUDIO_SOURCE.value.coerceIn(0, 4),
            ) { which ->
                XgConfig.ROUND_AUDIO_SOURCE.value = which
                listView.adapter.update(true)
            }
            TOGGLE_ROUND_RECORDER_ZOOM_SLIDER -> (view as? TextCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_ZOOM_SLIDER.toggle()
            TOGGLE_CAMERA_START_WIDE_ANGLE -> (view as? TextCheckCell)?.isChecked = XgConfig.CAMERA_START_WIDE_ANGLE.toggle()
            TOGGLE_ROUND_RECORDER_ZOOM_BUTTONS ->
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_ZOOM_BUTTONS.toggle()
            TOGGLE_ROUND_RECORDER_KEEP_ZOOM -> (view as? TextCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_KEEP_ZOOM.toggle()
            TOGGLE_ROUND_RECORDER_MIRROR_FRONT ->
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_MIRROR_FRONT.toggle()
            TOGGLE_ROUND_RECORDER_EXPONENTIAL_ZOOM ->
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_EXPONENTIAL_ZOOM.toggle()
            TOGGLE_ROUND_RECORDER_DUAL_CAMERA -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_DUAL_CAMERA.toggle()
            TOGGLE_ROUND_RECORDER_LOCK_EXPOSURE ->
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_LOCK_EXPOSURE.toggle()
            TOGGLE_ROUND_RECORDER_EXPOSURE_BUTTON ->
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_EXPOSURE_BUTTON.toggle()
            TOGGLE_ROUND_RECORDER_EXPOSURE_LEVELS ->
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.ROUND_RECORDER_EXPOSURE_LEVELS.toggle()
        }
    }

    private fun attachResolutionLabel(): String = when (XgConfig.ATTACH_CAMERA_RESOLUTION.value) {
        1 -> "720p"
        2 -> "1080p"
        else -> LocaleController.getString(R.string.XgRoundBitrateDefault)
    }

    companion object {
        private val BUTTON_ATTACH_CAMERA_MODE = XgUtils.generateId()
        private val TOGGLE_KEEP_SCREEN_ON_RECORDING = XgUtils.generateId()
        private val TOGGLE_CHAT_VOICE_IN_ATTACH = XgUtils.generateId()
        private val TOGGLE_CONFIRM_SEND_VOICE = XgUtils.generateId()
        private val TOGGLE_ATTACH_CAMERA_SQUARE = XgUtils.generateId()
        private val TOGGLE_CAMERA_REAR_FIRST = XgUtils.generateId()
        private val TOGGLE_ATTACH_CAMERA_MIRROR_FRONT = XgUtils.generateId()
        private val BUTTON_ATTACH_CAMERA_RESOLUTION = XgUtils.generateId()
        private val BUTTON_ATTACH_HIDE_MENU = XgUtils.generateId()
        private val TOGGLE_ATTACH_CAMERA_EXPOSURE_LEVELS = XgUtils.generateId()
        private val BUTTON_ROUND_DEFAULT_CAMERA = XgUtils.generateId()
        private val TOGGLE_ROUND_NEW_RECORDER = XgUtils.generateId()
        private val TOGGLE_ROUND_COMPOSITION = XgUtils.generateId()
        private val BUTTON_ROUND_VIDEO_RESOLUTION = XgUtils.generateId()
        private val BUTTON_ROUND_CAMERA_RESOLUTION = XgUtils.generateId()
        private val BUTTON_ROUND_FRAME_RATE = XgUtils.generateId()
        private val BUTTON_ROUND_BITRATE = XgUtils.generateId()
        private val BUTTON_ROUND_AUDIO_BITRATE = XgUtils.generateId()
        private val BUTTON_ROUND_AUDIO_SOURCE = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_ZOOM_SLIDER = XgUtils.generateId()
        private val TOGGLE_CAMERA_START_WIDE_ANGLE = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_ZOOM_BUTTONS = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_KEEP_ZOOM = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_MIRROR_FRONT = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_EXPONENTIAL_ZOOM = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_DUAL_CAMERA = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_LOCK_EXPOSURE = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_EXPOSURE_BUTTON = XgUtils.generateId()
        private val TOGGLE_ROUND_RECORDER_EXPOSURE_LEVELS = XgUtils.generateId()
        private val TOGGLE_ROUND_EV_SLIDER_RIGHT = XgUtils.generateId()

        private val roundAudioBitrates = listOf(0, 32, 64, 96, 128, 192)

        // расширяет базовый список из RoundVideoSettingsActivity (750k..2M) до 4M; пишет в SharedSettings
        private fun roundBitrates(): List<Int> = listOf(com.xgram.helpers.chat.RoundBitrateBudget.AUTO, 750_000, 1_000_000, 1_200_000, 2_000_000)

        private fun roundAudioBitrateLabel(): String =
            XgConfig.ROUND_AUDIO_BITRATE.value.let { if (it == 0) LocaleController.getString(R.string.XgRoundBitrateDefault) else "$it kbps" }

        private fun roundAudioSourceLabels(): List<String> = listOf(
            LocaleController.getString(R.string.XgRoundBitrateDefault),
            LocaleController.getString(R.string.XgRoundAudioSourceStandard),
            LocaleController.getString(R.string.XgRoundAudioSourceMic),
            LocaleController.getString(R.string.XgRoundAudioSourceCamcorder),
            LocaleController.getString(R.string.XgRoundAudioSourceUnprocessed),
        )

        private fun formatRoundBitrate(bitrate: Int): String = when {
            bitrate == com.xgram.helpers.chat.RoundBitrateBudget.AUTO -> LocaleController.getString(R.string.XgRoundBitrateAuto)
            bitrate % 1_000_000 == 0 -> "${bitrate / 1_000_000} Mbps"
            bitrate > 1_000_000 -> String.format(java.util.Locale.US, "%.1f Mbps", bitrate / 1_000_000f)
            else -> "${bitrate / 1_000} kbps"
        }

        private fun roundCameraResolutionLabel(resolution: RoundVideoSession.CameraResolution): String = LocaleController.getString(
            when (resolution) {
                RoundVideoSession.CameraResolution.HIGH -> R.string.RoundVideoCameraResolutionHigh
                RoundVideoSession.CameraResolution.MEDIUM -> R.string.RoundVideoCameraResolutionMedium
                else -> R.string.RoundVideoCameraResolutionLow
            }
        )

        private fun attachCameraModeLabel(value: Int): String = when (value) {
            XgConfig.AttachCameraModeItem.INSTANT -> LocaleController.getString(R.string.XgAttachCameraModeInstant)
            XgConfig.AttachCameraModeItem.FAB -> LocaleController.getString(R.string.XgAttachCameraModeFab)
            XgConfig.AttachCameraModeItem.TAB -> LocaleController.getString(R.string.XgAttachCameraModeTab)
            else -> LocaleController.getString(R.string.XgAttachCameraModeStatic)
        }

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "camera-sound",
            titleRes = R.string.XgCameraSound,
            iconRes = R.drawable.xgram_camera,
            factory = ::CameraSoundSettingsActivity,
            aliases = listOf("camera", "round video", "voice"),
            entries = listOf(
                SearchRegistry.Entry("attach-camera-mode", R.string.XgAttachCameraMode, BUTTON_ATTACH_CAMERA_MODE),
                SearchRegistry.Entry("keep-screen-on-recording", R.string.XgKeepScreenOnRecording, TOGGLE_KEEP_SCREEN_ON_RECORDING),
                SearchRegistry.Entry("chat-voice-in-attach", R.string.XgChatVoiceInAttach, TOGGLE_CHAT_VOICE_IN_ATTACH),
                SearchRegistry.Entry("confirm-send-voice", R.string.XgConfirmSendVoice, TOGGLE_CONFIRM_SEND_VOICE),
                SearchRegistry.Entry("attach-camera-square", R.string.XgAttachCameraSquare, TOGGLE_ATTACH_CAMERA_SQUARE),
                SearchRegistry.Entry("attach-camera-mirror-front", R.string.XgAttachCameraMirrorFront, TOGGLE_ATTACH_CAMERA_MIRROR_FRONT),
                SearchRegistry.Entry("attach-camera-resolution", R.string.XgAttachCameraResolution, BUTTON_ATTACH_CAMERA_RESOLUTION),
                SearchRegistry.Entry("attach-camera-exposure-levels", R.string.XgAttachCameraExposureLevels, TOGGLE_ATTACH_CAMERA_EXPOSURE_LEVELS),
                SearchRegistry.Entry("round-default-camera", R.string.XgRoundDefaultCamera, BUTTON_ROUND_DEFAULT_CAMERA),
                SearchRegistry.Entry("round-recorder-zoom-slider", R.string.XgRoundRecorderZoomSlider, TOGGLE_ROUND_RECORDER_ZOOM_SLIDER),
                SearchRegistry.Entry("camera-start-wide-angle", R.string.XgCameraStartWideAngle, TOGGLE_CAMERA_START_WIDE_ANGLE),
                SearchRegistry.Entry("round-recorder-zoom-buttons", R.string.XgRoundRecorderZoomButtons, TOGGLE_ROUND_RECORDER_ZOOM_BUTTONS),
                SearchRegistry.Entry("round-recorder-keep-zoom", R.string.XgRoundRecorderKeepZoom, TOGGLE_ROUND_RECORDER_KEEP_ZOOM),
                SearchRegistry.Entry("round-recorder-mirror-front", R.string.XgRoundRecorderMirrorFront, TOGGLE_ROUND_RECORDER_MIRROR_FRONT),
                SearchRegistry.Entry("round-recorder-exponential-zoom", R.string.XgRoundRecorderExponentialZoom, TOGGLE_ROUND_RECORDER_EXPONENTIAL_ZOOM),
                SearchRegistry.Entry("round-recorder-dual-camera", R.string.XgRoundRecorderDualCamera, TOGGLE_ROUND_RECORDER_DUAL_CAMERA),
                SearchRegistry.Entry("round-new-recorder", R.string.XgRoundVideoUseNewRecorder, TOGGLE_ROUND_NEW_RECORDER),
                SearchRegistry.Entry("round-output-resolution", R.string.RoundVideoOutputResolution, BUTTON_ROUND_VIDEO_RESOLUTION),
                SearchRegistry.Entry("round-camera-resolution", R.string.RoundVideoCameraResolution, BUTTON_ROUND_CAMERA_RESOLUTION),
                SearchRegistry.Entry("round-frame-rate", R.string.RoundVideoFrameRate, BUTTON_ROUND_FRAME_RATE),
                SearchRegistry.Entry("round-bitrate", R.string.RoundVideoBitrate, BUTTON_ROUND_BITRATE),
                SearchRegistry.Entry("round-audio-bitrate", R.string.XgRoundAudioBitrate, BUTTON_ROUND_AUDIO_BITRATE),
                SearchRegistry.Entry("round-audio-source", R.string.XgRoundAudioSource, BUTTON_ROUND_AUDIO_SOURCE),
                SearchRegistry.Entry("round-composition", R.string.RoundVideoCompositionEnabled, TOGGLE_ROUND_COMPOSITION),
                SearchRegistry.Entry("round-recorder-lock-exposure", R.string.XgRoundRecorderLockExposure, TOGGLE_ROUND_RECORDER_LOCK_EXPOSURE),
                SearchRegistry.Entry("round-recorder-exposure-button", R.string.XgRoundRecorderExposureButton, TOGGLE_ROUND_RECORDER_EXPOSURE_BUTTON),
                SearchRegistry.Entry("round-recorder-exposure-levels", R.string.XgRoundRecorderExposureLevels, TOGGLE_ROUND_RECORDER_EXPOSURE_LEVELS),
                SearchRegistry.Entry("round-recorder-ev-slider-right", R.string.XgRoundRecorderEvSliderRight, TOGGLE_ROUND_EV_SLIDER_RIGHT),
            ),
        )
    }
}
