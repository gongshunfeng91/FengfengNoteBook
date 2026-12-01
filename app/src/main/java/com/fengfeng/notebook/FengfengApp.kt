package com.fengfeng.notebook

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.fengfeng.notebook.data.birthday.BirthdayRefresher
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.mail.MailBackupService
import com.fengfeng.notebook.reminder.ReminderScheduler
import com.fengfeng.notebook.sync.SyncNotifier
import com.fengfeng.notebook.sync.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class FengfengApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var config: ConfigRepository

    @Inject
    lateinit var birthdayRefresher: BirthdayRefresher

    @Inject
    lateinit var mailBackup: MailBackupService

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()

        // 崩溃日志：正式包没有 logcat，留个文件方便排查
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                File(filesDir, "last_crash.txt").writeText(
                    "time=${System.currentTimeMillis()}\n" +
                        "thread=${thread.name}\n" +
                        throwable.stackTraceToString()
                )
            } catch (_: Exception) {
            }
            Log.e("FengfengApp", "未捕获异常", throwable)
            android.os.Process.killProcess(android.os.Process.myPid())
        }

        SyncNotifier(this).ensureChannel()

        // 每日提醒（生日当天 + 月初月报）
        ReminderScheduler.schedule(this)

        // 恢复周期同步任务
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val enabled = config.autoSync.first()
                val interval = config.syncIntervalMin.first()
                SyncScheduler.schedule(this@FengfengApp, interval, enabled)
            }
            // 跨年后第一次打开 App：把生日派生字段按今年重算（农历会走接口）
            runCatching { birthdayRefresher.refreshAll() }
                .onFailure { Log.w("FengfengApp", "生日重算失败：${it.message}") }
            // 每天打开 App 自动把数据库发到邮箱一次
            runCatching { mailBackup.backupIfNeededToday() }
                .onFailure { Log.w("FengfengApp", "邮箱备份失败：${it.message}") }
        }
    }
}
