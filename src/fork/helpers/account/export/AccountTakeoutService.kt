package com.xgram.helpers.account.export

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationsController
import org.telegram.messenger.R

// xgram: keeps a long takeout export (stories/music archives can be large) alive in the
// background with an updatable progress notification and a partial wake lock
class AccountTakeoutService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xgram:accountExport")
            wakeLock?.setReferenceCounted(false)
        } catch (e: Throwable) {
            FileLog.e(e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null && ACTION_STOP == intent.action) {
            AccountTakeoutHelper.cancel()
            stopSelf()
            return Service.START_NOT_STICKY
        }
        val notification = NotificationCompat.Builder(ApplicationLoader.applicationContext, channel())
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setWhen(System.currentTimeMillis())
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentTitle(LocaleController.getString(R.string.XgAccountExport))
            .setContentText(LocaleController.getString(R.string.XgAccountExportPreparing))
        try {
            val stopIntent = Intent(ApplicationLoader.applicationContext, AccountTakeoutService::class.java).setAction(ACTION_STOP)
            notification.addAction(
                0,
                LocaleController.getString(R.string.Cancel),
                PendingIntent.getService(
                    ApplicationLoader.applicationContext,
                    NOTIFICATION_ID,
                    stopIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        } catch (e: Throwable) {
            FileLog.e(e)
        }
        try {
            startForeground(NOTIFICATION_ID, notification.build())
        } catch (e: Throwable) {
            FileLog.e(e)
        }
        try {
            wakeLock?.acquire(WAKE_LOCK_TIMEOUT)
        } catch (e: Throwable) {
            FileLog.e(e)
        }
        return Service.START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        FileLog.d("AccountTakeoutService timeout, type = $fgsType")
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (wakeLock != null && wakeLock!!.isHeld) {
            try {
                wakeLock!!.release()
            } catch (_: Throwable) {
            }
        }
        wakeLock = null
    }

    private fun channel(): String {
        NotificationsController.checkOtherNotificationsChannel()
        return NotificationsController.OTHER_NOTIFICATIONS_CHANNEL
    }

    companion object {
        private const val NOTIFICATION_ID = 43
        private const val ACTION_STOP = "com.xgram.account.export.STOP"
        private const val WAKE_LOCK_TIMEOUT = 10 * 60 * 1000L

        private var lastNotifyTime: Long = 0
        private var lastText: String? = null

        @JvmStatic
        fun start() {
            try {
                ApplicationLoader.applicationContext.startService(
                    Intent(ApplicationLoader.applicationContext, AccountTakeoutService::class.java)
                )
            } catch (e: Throwable) {
                FileLog.e(e)
            }
        }

        @JvmStatic
        fun stop() {
            try {
                ApplicationLoader.applicationContext.stopService(
                    Intent(ApplicationLoader.applicationContext, AccountTakeoutService::class.java)
                )
            } catch (e: Throwable) {
                FileLog.e(e)
            }
        }

        // xgram: called by the helper on progress changes; throttled so the notification is not rebuilt every item
        @JvmStatic
        internal fun update(text: String, done: Int, total: Int) {
            val now = SystemClock.elapsedRealtime()
            if (text == lastText && now - lastNotifyTime < 500) {
                return
            }
            lastNotifyTime = now
            lastText = text
            val context = ApplicationLoader.applicationContext
            val notification = NotificationCompat.Builder(context, NotificationsController.OTHER_NOTIFICATIONS_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setWhen(System.currentTimeMillis())
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setContentTitle(LocaleController.getString(R.string.XgAccountExport))
                .setContentText(text)
                .setProgress(1000, if (total > 0) Math.round(done * 1000f / total) else 0, total == 0)
            try {
                val stopIntent = Intent(context, AccountTakeoutService::class.java).setAction(ACTION_STOP)
                notification.addAction(
                    0,
                    LocaleController.getString(R.string.Cancel),
                    PendingIntent.getService(
                        context,
                        NOTIFICATION_ID,
                        stopIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            } catch (_: Throwable) {
            }
            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification.build())
            } catch (e: Throwable) {
                FileLog.e(e)
            }
        }
    }
}
