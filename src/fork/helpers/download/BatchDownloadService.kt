package com.xgram.helpers.download

import android.app.Service
import android.content.Intent
import android.os.IBinder

class BatchDownloadService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(BatchDownloadQueue.NOTIFICATION_ID, BatchDownloadQueue.buildNotification(this))
        when (intent?.action) {
            BatchDownloadQueue.ACTION_PAUSE -> BatchDownloadQueue.pause()
            BatchDownloadQueue.ACTION_RESUME -> BatchDownloadQueue.resume()
            BatchDownloadQueue.ACTION_CANCEL -> BatchDownloadQueue.cancelFromUser()
            else -> BatchDownloadQueue.onServiceStarted()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        BatchDownloadQueue.onServiceStopped()
        super.onDestroy()
    }
}
