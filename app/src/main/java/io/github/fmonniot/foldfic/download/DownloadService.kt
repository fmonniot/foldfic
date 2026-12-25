package io.github.fmonniot.foldfic.download

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import io.github.fmonniot.foldfic.FoldficApp
import io.github.fmonniot.foldfic.MainActivity
import io.github.fmonniot.foldfic.R
import io.github.fmonniot.foldfic.data.Story
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps the process alive while stories are being saved. The saving itself happens in [Downloads]. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_saving), NotificationManager.IMPORTANCE_LOW),
        )
        startForeground(NOTIFICATION, notification(emptyList()), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        watcher?.cancel()
        watcher = scope.launch {
            (application as FoldficApp).dao.pending().collect { pending ->
                if (pending.isEmpty()) {
                    stopSelf(startId)
                } else {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(pending))
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Android limits how long this kind of service runs per day. What is left resumes on next open. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() = scope.cancel()

    private fun notification(pending: List<Story>): Notification {
        val current = pending.firstOrNull()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_save)
            .setContentTitle(current?.title ?: getString(R.string.channel_saving))
            .setContentIntent(open)
            .setOngoing(true)
            .apply {
                if (current != null) {
                    val waiting = pending.size - 1
                    setContentText(
                        listOfNotNull(
                            "Chapter ${current.savedChapters} of ${current.chapterCount} saved".takeIf { current.chapterCount > 0 },
                            "$waiting more waiting".takeIf { waiting > 0 },
                        ).joinToString(" · "),
                    )
                    setProgress(current.chapterCount, current.savedChapters, current.chapterCount == 0)
                }
            }
            .build()
    }

    companion object {
        private const val CHANNEL = "saving"
        private const val NOTIFICATION = 1

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, DownloadService::class.java))
            } catch (_: ForegroundServiceStartNotAllowedException) {
                // Saving still runs while the app is open.
            }
        }
    }
}
