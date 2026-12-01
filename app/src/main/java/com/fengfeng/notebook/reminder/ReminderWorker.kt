package com.fengfeng.notebook.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fengfeng.notebook.MainActivity
import com.fengfeng.notebook.R
import com.fengfeng.notebook.data.birthday.BirthdayRefresher
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.network.FeishuMessageSender
import com.fengfeng.notebook.notification.NotificationService
import com.fengfeng.notebook.report.MonthlyReportBuilder
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * 每日提醒任务，一天跑两次（早 8 点 / 晚 18 点），用 [SLOT] 区分时段。
 *
 * 1. 先刷新生日派生字段：`derivedYear` 与今年不一致就重算，
 *    等价于「每年 1 月把是否已更新全部重置为否」——用户明年第一次打开/任务第一次跑时补上。
 * 2. 生日当天：早、晚各提醒一次（本地通知 + 飞书私信），按 (姓名 + 年份 + 时段) 去重。
 * 3. 月初 1~7 日的早场：发一条当月提醒，内容 = 上月小结 + 本月过生日的人。
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val config: ConfigRepository,
    private val birthday: BirthdayDao,
    private val refresher: BirthdayRefresher,
    private val report: MonthlyReportBuilder,
    private val sender: FeishuMessageSender,
    private val notifications: NotificationService,
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "ReminderWorker"
        private const val CHANNEL_ID = "birthday_reminder"
        private const val NOTIFICATION_ID = 2002

        /** 工作输入：时段 */
        const val SLOT = "slot"
        const val SLOT_MORNING = "morning"
        const val SLOT_EVENING = "evening"
    }

    override suspend fun doWork(): Result {
        val slot = inputData.getString(SLOT) ?: SLOT_MORNING

        // 跨年后第一次运行时自动补算（农历会走接口）
        runCatching { refresher.refreshAll() }
            .onFailure { Log.w(TAG, "生日重算失败：${it.message}") }

        runCatching { notifyBirthdays(slot) }
            .onFailure { Log.w(TAG, "生日提醒失败：${it.message}") }

        if (slot == SLOT_MORNING) {
            runCatching { sendMonthlyReportIfDue() }
                .onFailure { Log.w(TAG, "月报发送失败：${it.message}") }
        }
        return Result.success()
    }

    // ─────────── 生日当天（早晚各一次） ───────────

    private suspend fun notifyBirthdays(slot: String) {
        val today = startOfDay(System.currentTimeMillis())
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val todays = birthday.all().filter {
            val solar = it.thisYearSolar ?: return@filter false
            startOfDay(solar) == today
        }
        if (todays.isEmpty()) return

        val notified = config.notifiedKeysNow()
        val openId = config.openIdNow()
        val greeting = if (slot == SLOT_MORNING) "早上好，" else "晚上好，"

        for (entry in todays) {
            val key = "birthday:${entry.name}:$year:$slot"
            if (key in notified) continue

            val text = buildString {
                append(greeting).append("今天是 ").append(entry.name).append(" 的生日")
                entry.age?.let { append("（").append(it).append(" 岁）") }
                append("，别忘了祝福 🎂")
            }
            notifyLocal("生日快乐", text)
            notifications.record("生日提醒", text, isError = false)

            config.markNotified(key)
        }
    }

    // ─────────── 月初：上月小结 + 本月生日 ───────────

    private suspend fun sendMonthlyReportIfDue() {
        val now = Calendar.getInstance()
        // 只在月初几天发（周期任务可能因为省电策略推迟）
        if (now.get(Calendar.DAY_OF_MONTH) > 7) return

        val monthKey = monthKeyOf(now.timeInMillis)
        if (config.lastReportMonthNow() == monthKey) return

        val openId = config.openIdNow()
        if (openId.isBlank()) return

        val lastMonthEnd = startOfMonth(now.timeInMillis) - 1
        val text = buildString {
            append(report.build(startOfMonth(lastMonthEnd), lastMonthEnd))
            val upcoming = report.upcomingBirthdays(now.timeInMillis)
            if (upcoming.isNotBlank()) append("\n\n本月生日：").append(upcoming)
        }

        val delivery = notifications.record("月度账单", text, isError = false)
        val error = delivery.feishuError
        if (error == null) {
            config.setLastReportMonth(monthKey)
        } else {
            Log.w(TAG, "月报发送失败：$error")
        }
    }

    // ─────────── 工具 ───────────

    private fun notifyLocal(title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "生日提醒", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "亲友生日当天的提醒" }
            )
        }

        val intent = Intent(applicationContext, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // 没有通知权限就只发飞书私信
        }
    }

    private fun monthKeyOf(millis: Long): String =
        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.getDefault())
            .format(java.util.Date(millis))

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun startOfMonth(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/**
 * 注册每日提醒。
 *
 * WorkManager 不能精确定时，只能「首次延迟到目标时刻，之后每 24 小时跑一次」，
 * 省电模式下会被推迟；这是系统限制，不是实现问题。
 */
object ReminderScheduler {

    private const val MORNING_WORK = "fengfengnote_reminder_morning"
    private const val EVENING_WORK = "fengfengnote_reminder_evening"

    fun schedule(context: Context) {
        enqueue(context, MORNING_WORK, ReminderWorker.SLOT_MORNING, 8, 0)
        enqueue(context, EVENING_WORK, ReminderWorker.SLOT_EVENING, 18, 0)
    }

    private fun enqueue(context: Context, name: String, slot: String, hour: Int, minute: Int) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(millisUntil(hour, minute), TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString(ReminderWorker.SLOT, slot).build())
            .addTag(name)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            name,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    private fun millisUntil(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis) target.add(Calendar.DAY_OF_MONTH, 1)
        return target.timeInMillis - now.timeInMillis
    }
}
