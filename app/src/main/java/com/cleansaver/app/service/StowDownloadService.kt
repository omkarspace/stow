package com.cleansaver.app.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.cleansaver.app.CleanSaverApplication
import com.cleansaver.app.data.engine.QueueTaskStatus
import com.cleansaver.app.util.ExtractionLogger
import com.cleansaver.app.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground Service keeping active yt-dlp/FFmpeg downloads alive when the user leaves Stow.
 * Implements Android 15 (API 35) onTimeout() so dataSync FGS never crashes past the 6h quota.
 */
class StowDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observing = false
    @Volatile
    private var latestStartId: Int = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val notification = NotificationHelper.buildServiceNotification(this, activeCount = 1)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.SERVICE_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NotificationHelper.SERVICE_NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            ExtractionLogger.log("FGS", "Could not start foreground: ${t.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        if (!observing) {
            observing = true
            val app = application as? CleanSaverApplication
            if (app == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            serviceScope.launch {
                app.container.downloadQueueManager.tasks
                    .map { tasks ->
                        tasks.count {
                            it.status == QueueTaskStatus.QUEUED || it.status == QueueTaskStatus.DOWNLOADING
                        }
                    }
                    .distinctUntilChanged()
                    .collect { activeCount ->
                        if (activeCount == 0) {
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            if (latestStartId >= 0) stopSelf(latestStartId) else stopSelf()
                        } else {
                            nm?.notify(
                                NotificationHelper.SERVICE_NOTIFICATION_ID,
                                NotificationHelper.buildServiceNotification(this@StowDownloadService, activeCount)
                            )
                        }
                    }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        ExtractionLogger.log("FGS", "Android 15 dataSync timeout reached; pausing active tasks and stopping service")
        (application as? CleanSaverApplication)?.container?.downloadQueueManager?.pauseAll()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            try {
                val intent = Intent(context.applicationContext, StowDownloadService::class.java)
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (t: Throwable) {
                ExtractionLogger.log("FGS", "Start skipped: ${t.message}")
            }
        }
    }
}
