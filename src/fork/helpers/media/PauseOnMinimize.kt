package com.xgram.helpers.media

import android.app.Activity
import android.os.Build
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MediaController

/**
 * Pause-on-minimize rules. Base behavior: only PhotoViewer videos stop when the app leaves the
 * foreground; voice/round keep playing behind their media notification. The three toggles make
 * each media type's background behavior explicit. PiP and multiwindow stay exempt for every rule —
 * same conditions PhotoViewer.onStop already honors.
 */
object PauseOnMinimize {
    @JvmStatic
    fun onAppBackgrounded(activity: Activity?) {
        if (activity != null && AndroidUtilities.isInPictureInPictureMode(activity)) return
        if (AndroidUtilities.isInMultiwindow || Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity != null && activity.isInMultiWindowMode()) return
        val mc = MediaController.getInstance()
        val mo = mc.playingMessageObject ?: return
        val pause = mo.isVoice() && XgConfig.PAUSE_ON_MINIMIZE_VOICE.value ||
            mo.isRoundVideo() && XgConfig.PAUSE_ON_MINIMIZE_ROUND.value
        if (pause && mc.isPlayingMessage(mo) && !mc.isMessagePaused()) {
            mc.pauseMessage(mo)
        }
    }

    /** PhotoViewer.onStop gates its unconditional background pause with this */
    @JvmStatic
    fun shouldPauseVideo(): Boolean = XgConfig.PAUSE_ON_MINIMIZE_VIDEO.value
}
