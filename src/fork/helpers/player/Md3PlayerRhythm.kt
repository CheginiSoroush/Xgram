package com.xgram.helpers.player

import android.view.View
import com.xgram.XgConfig
import java.lang.ref.WeakReference
import kotlin.math.abs

/**
 * Sits on the shared exoplayer waveform pipeline (MediaController's audioPlayer delegate, the same
 * hook IosProfileMusic uses) and feeds the MD3 player sheet: a glow around the artwork plus blob
 * intensity when the canvas is on. values are [band0..band5, rms] produced by VideoPlayer's FFT —
 * bands 0-5 all cover the bass region, so only the rms (index 6) really matters here.
 *
 * Smoothing lives here (attack faster than release); the sheet calls [advance] on every draw and
 * keeps animating while it returns true, so the pulse settles instead of snapping to zero.
 *
 * The gate is deliberately time-independent (unlike IosProfileMusic's recent-draw window): a gate
 * that expires while nothing invalidates the sheet would starve the pipeline — onVisualizer is the
 * only thing that refreshes it, so it could never re-arm after 2s of quiet playback. While the
 * sheet is open the FFT cost is negligible; closed, isAlive() cuts it off completely.
 */
object Md3PlayerRhythm {
    private const val ATTACK = 0.45f
    private const val RELEASE = 0.12f

    private var targetLevel = 0f
    private var shownLevel = 0f

    private val views = ArrayList<WeakReference<View>>()

    /** 0..1 smoothed overall level; read on draw */
    @JvmStatic
    val level: Float
        get() = shownLevel.coerceIn(0f, 1f)

    @JvmStatic
    fun needsVisualizer(): Boolean =
        XgConfig.MD3_PLAYER_RHYTHM.value && Md3PlayerSheet.isAlive()

    @JvmStatic
    fun onVisualizer(playing: Boolean, values: FloatArray?) {
        if (!XgConfig.MD3_PLAYER_RHYTHM.value) return
        // the raw rms peaks around 0.4 on loud passages; stretch so quiet tracks still pulse visibly
        targetLevel = if (playing && values != null && values.size >= 7) (values[6] * 1.8f).coerceIn(0f, 1f) else 0f
        invalidateViews()
    }

    /** lerps shown level toward the latest target; true while the pulse is still settling */
    fun advance(): Boolean {
        val k = if (targetLevel > shownLevel) ATTACK else RELEASE
        shownLevel += (targetLevel - shownLevel) * k
        return abs(targetLevel - shownLevel) > 0.004f
    }

    /** the sheet registers itself so visualizer updates land as invalidations */
    fun track(view: View) {
        views.removeAll { it.get() == null }
        if (views.none { it.get() === view }) views.add(WeakReference(view))
    }

    fun untrack(view: View) {
        views.removeAll { it.get() === view }
    }

    private fun invalidateViews() {
        for (ref in views) ref.get()?.invalidate()
    }
}
