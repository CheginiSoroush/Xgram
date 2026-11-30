package com.xgram.helpers.media

import com.xgram.XgConfig

object NextAudioHelper {
    @JvmStatic
    fun skipPreload(): Boolean = XgConfig.DISABLE_NEXT_AUDIO_PRELOAD.value

    @JvmStatic
    fun stopAfterMusic(): Boolean = XgConfig.DISABLE_NEXT_MUSIC_AUTOPLAY.value

    @JvmStatic
    fun stopAfterVoice(): Boolean = XgConfig.DISABLE_NEXT_VOICE_AUTOPLAY.value
}
