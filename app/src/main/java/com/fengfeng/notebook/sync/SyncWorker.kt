package com.fengfeng.notebook.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fengfeng.notebook.MainActivity
import com.fengfeng.notebook.R
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.notification.NotificationService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * 定时同步。
 *
 * WorkManager 周期任务最小间隔 15 分钟；Doze 下还会被推迟，
 * 所以「打开 App 时同步一次」仍然是必要的补充。
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val engine: SyncEngine,
    private val config: ConfigRepository,
    private val notifications: NotificationService,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!config.autoSyncNow()) return Result.success()

        return try {
            val report = engine.syncToCloud(checkStructure = false)
            // 只在出问题时提醒，正常同步不打扰
            if (report.fatalError != null || report.failed > 0) {
                SyncNotifier(applicationContext).notifyProblem(report)
                notifications.record("同步失败", report.summary(), isError = true)
            }
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

/** 注册/取消周期同步任务 */
object SyncScheduler {

    private const val PERIODIC_WORK = "fengfengnote_periodic_sync"
    private const val ONE_TIME_WORK = "fengfengnote_one_time_sync"

    fun schedule(context: Context, intervalMinutes: Int, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK)
            return
        }
        val interval = intervalMinutes.coerceAtLeast(ConfigRepository.MIN_INTERVAL_MIN).toLong()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(interval, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .addTag(PERIODIC_WORK)
            .build()

        wm.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** 立刻跑一次（后台，不阻塞 UI） */
    fun syncNow(context: Context) {
        val request = androidx.work.OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .addTag(ONE_TIME_WORK)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }
}

/** 同步出问题时发一条通知（没权限就静默失败） */
class SyncNotifier(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "sync_result"
        private const val NOTIFICATION_ID = 2001
    }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "同步结果", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "云端同步失败时的提醒" }
        )
    }

    fun notifyProblem(report: SyncReport) {
        ensureChannel()
        val intent = Intent(context, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = report.fatalError ?: "有 ${report.failed} 条记录同步失败，打开 App 查看原因"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("锋锋记事簿同步失败")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // 用户没给通知权限，忽略
        }
    }
}
