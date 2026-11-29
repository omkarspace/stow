package com.cleansaver.app.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.cleansaver.app.R
import com.cleansaver.app.service.DownloadCancelReceiver
import com.cleansaver.app.ui.home.MainActivity
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object NotificationHelper {

    const val CHANNEL_ID = "stow_downloads"
    const val NOTIFICATION_ID = 1001
    const val SERVICE_NOTIFICATION_ID = 1000
    const val COMPLETE_NOTIFICATION_ID = 1002

    private val lastProgressTime = ConcurrentHashMap<String, Long>()
    private val lastProgressPct = ConcurrentHashMap<String, Int>()
    @Volatile
    private var channelCreated = false

    private fun progressIdFor(taskId: String): Int = 2000 + (abs(taskId.hashCode()) % 10000)
    private fun completeIdFor(taskId: String): Int = 12000 + (abs(taskId.hashCode()) % 10000)

    fun createNotificationChannel(context: Context) {
        if (channelCreated) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Downloads"
            val descriptionText = "Displays progress for active media downloads"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.createNotificationChannel(channel)
            channelCreated = true
        }
    }

    fun buildServiceNotification(context: Context, activeCount: Int): Notification {
        createNotificationChannel(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (activeCount <= 1) {
            "Downloading media in background…"
        } else {
            "Downloading $activeCount items in background…"
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Stow")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun createForegroundInfo(context: Context, progressText: String): ForegroundInfo {
        createNotificationChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Stow")
            .setContentText(progressText)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    fun notifyTaskProgress(
        context: Context,
        taskId: String,
        fileName: String,
        percent: Int,
        speed: String = ""
    ) {
        try {
            val now = System.currentTimeMillis()
            val prevTime = lastProgressTime[taskId] ?: 0L
            val prevPct = lastProgressPct[taskId] ?: -10
            val clamped = percent.coerceIn(0, 100)
            // Throttle notifications to at most every 500ms or 5% step so Android never drops updates
            if (clamped < 100 && (now - prevTime < 500L) && abs(clamped - prevPct) < 5) {
                return
            }
            lastProgressTime[taskId] = now
            lastProgressPct[taskId] = clamped

            createNotificationChannel(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val detail = buildString {
                append(fileName)
                append(" · ")
                append(clamped)
                append("%")
                if (speed.isNotBlank()) {
                    append(" · ")
                    append(speed)
                }
            }
            val notifId = progressIdFor(taskId)
            val cancelIntent = Intent(context, DownloadCancelReceiver::class.java).apply {
                action = DownloadCancelReceiver.ACTION_CANCEL_DOWNLOAD
                putExtra(DownloadCancelReceiver.EXTRA_TASK_ID, taskId)
            }
            val cancelPending = PendingIntent.getBroadcast(
                context,
                notifId,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("Stowing media")
                .setContentText(detail)
                .setSmallIcon(R.drawable.ic_notification)
                .setProgress(100, clamped, clamped <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, "Cancel", cancelPending)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            nm.notify(notifId, notification)
        } catch (_: Exception) {}
    }

    fun notifyTaskCompleted(
        context: Context,
        taskId: String,
        fileName: String,
        mediaStoreUri: String,
        mimeType: String
    ) {
        try {
            lastProgressTime.remove(taskId)
            lastProgressPct.remove(taskId)
            createNotificationChannel(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.cancel(progressIdFor(taskId))

            val reqBase = completeIdFor(taskId)
            val uri = Uri.parse(mediaStoreUri)
            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openPending = PendingIntent.getActivity(
                context,
                reqBase,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val shareIntent = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Share Media"
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

            val sharePending = PendingIntent.getActivity(
                context,
                reqBase + 1,
                shareIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("Stowed to Gallery")
                .setContentText(fileName)
                .setSmallIcon(R.drawable.ic_notification)
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .addAction(0, "Open", openPending)
                .addAction(0, "Share", sharePending)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()

            nm.notify(reqBase, notification)
        } catch (_: Exception) {}
    }

    fun cancelTaskProgress(context: Context, taskId: String) {
        try {
            lastProgressTime.remove(taskId)
            lastProgressPct.remove(taskId)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(progressIdFor(taskId))
        } catch (_: Exception) {}
    }

    fun notifyProgress(context: Context, fileName: String, percent: Int) {
        notifyTaskProgress(context, "legacy", fileName, percent)
    }

    fun notifyCompleted(context: Context, fileName: String, mediaStoreUri: String, mimeType: String) {
        notifyTaskCompleted(context, "legacy_${fileName.hashCode()}", fileName, mediaStoreUri, mimeType)
    }

    fun cancelProgress(context: Context) {
        cancelTaskProgress(context, "legacy")
    }
}
