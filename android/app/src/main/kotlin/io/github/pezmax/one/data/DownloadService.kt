package io.github.pezmax.one.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import io.github.pezmax.one.R
import io.github.pezmax.one.ServiceLocator
import io.github.pezmax.one.ui.i18n.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 下载前台服务（dataSync）。字节的搬运本来就在 [DownloadManager] 自己的 scope 里，
 * 这里只做两件事：把进程钉在前台（退到桌面 / 锁屏后下载不中断），以及在通知栏报进度。
 *
 * 生命周期是观察驱动的：items 里没有 Queued / Running 就自停；新任务入队时
 * DownloadManager 会再 [ensureRunning]，不存在「停了没人重启」的窗口——
 * 服务看到的列表就是下载队列的真值，不靠两边各自记账。
 *
 * 文案直接实例化 [Strings]（运行时字符串表，LocalStrings 只是给组合作用域用的透传），
 * 服务没有组合作用域，这是 i18n 规则允许的取用方式。
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val strings = Strings()

    /** 本次服务运行前就已完成的项：完成通知只数这一次新完成的。 */
    private var preexistingDone: Set<String>? = null
    private var observing = false
    private var finishing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, strings.downloadQueue, NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // startForegroundService 之后必须在 5 秒内 startForeground，先占位再观察。
        ServiceCompat.startForeground(this, NOTIF_ID, progressNotification(emptyList()), SERVICE_TYPE)
        if (!observing) {
            observing = true
            scope.launch { observe() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun observe() {
        var lastPost = 0L
        ServiceLocator.downloads.items.collect { items ->
            if (finishing) return@collect
            if (preexistingDone == null) {
                preexistingDone = items
                    .filter { it.status == DownloadManager.Status.Done }
                    .mapTo(mutableSetOf()) { it.key }
            }
            val active = items.filter { it.status == DownloadManager.Status.Queued || it.status == DownloadManager.Status.Running }
            if (active.isEmpty()) {
                finish(items)
                return@collect
            }
            // items 每 64KB 发一次，通知栏 400ms 一刷就够；空闲→完成的收尾不受节流影响。
            val now = SystemClock.elapsedRealtime()
            if (now - lastPost >= POST_INTERVAL_MS) {
                lastPost = now
                NotificationManagerCompat.from(this).notify(NOTIF_ID, progressNotification(active))
            }
        }
    }

    private fun finish(items: List<DownloadManager.Item>) {
        finishing = true
        val done = items.count { it.status == DownloadManager.Status.Done && it.key !in (preexistingDone ?: emptySet()) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (done > 0 && NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            NotificationManagerCompat.from(this).notify(
                COMPLETE_NOTIF_ID,
                NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_download)
                    .setContentTitle(strings.downloadsDone.format(done))
                    .setAutoCancel(true)
                    .setContentIntent(launchIntent())
                    .build(),
            )
        }
        stopSelf()
    }

    private fun progressNotification(active: List<DownloadManager.Item>): Notification {
        val current = active.firstOrNull { it.status == DownloadManager.Status.Running } ?: active.firstOrNull()
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(strings.downloading)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(launchIntent())
        if (current == null) return builder.build()
        builder.setContentText(current.name)
        if (active.size > 1) builder.setSubText(active.size.toString())
        return if (current.total > 0) {
            builder.setProgress(100, (current.progress * 100).toInt(), false).build()
        } else {
            builder.setProgress(0, 0, true).build()
        }
    }

    private fun launchIntent(): PendingIntent? =
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

    companion object {
        private const val CHANNEL_ID = "pezmax.download"
        private const val NOTIF_ID = 1001
        private const val COMPLETE_NOTIF_ID = 1002
        private const val POST_INTERVAL_MS = 400L

        /** API 29+ 用 dataSync 类型（清单里已声明）；老版本没有类型概念，ServiceCompat 会退化成无类型。 */
        private val SERVICE_TYPE =
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0

        /** 有任务要跑时把服务拉起来；服务已在跑时重复调用只是重复投递 onStartCommand，幂等。 */
        fun ensureRunning(context: Context) {
            val intent = Intent(context, DownloadService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
        }
    }
}
