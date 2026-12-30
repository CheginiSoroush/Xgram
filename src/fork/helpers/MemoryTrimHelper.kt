package com.xgram.helpers

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ImageLoader

object MemoryTrimHelper {
    private const val BACKGROUND_DELAY_MS = 45_000L
    private const val MIN_INTERVAL_MS = 10_000L

    private var started = 0
    private var lastPurge = 0L
    private val delayedPurge = Runnable { purge() }

    @JvmStatic
    fun init(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                started++
                AndroidUtilities.cancelRunOnUIThread(delayedPurge)
            }

            override fun onActivityStopped(activity: Activity) {
                started = (started - 1).coerceAtLeast(0)
                if (started == 0) AndroidUtilities.runOnUIThread(delayedPurge, BACKGROUND_DELAY_MS)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
        app.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                    level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                    level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                ) purge()
            }

            override fun onConfigurationChanged(newConfig: Configuration) {}
            override fun onLowMemory() {}
        })
    }

    private fun purge() {
        trimNow()
    }

    /**
     * xgram: one guarded manual trim for the diagnostics auto-reaction — honors the user's
     * MEMORY_TRIM toggle and the anti-storm interval, and reports whether it actually ran.
     */
    @JvmStatic
    fun trimNow(): Boolean {
        if (!XgConfig.MEMORY_TRIM.value) return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastPurge < MIN_INTERVAL_MS) return false
        lastPurge = now
        ImageLoader.getInstance().clearMemory()
        return true
    }
}
