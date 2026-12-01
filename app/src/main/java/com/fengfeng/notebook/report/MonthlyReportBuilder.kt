package com.fengfeng.notebook.report

import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.FishingDao
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.SocialDao
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 月度小结文本。手动发送（我的 → 发送本月小结）与定时任务共用。
 *
 * 金额保留两位小数，运动按小时或分钟择一显示，生日取「今年公历生日」落在这个月的。
 */
@Singleton
class MonthlyReportBuilder @Inject constructor(
    private val ledger: LedgerDao,
    private val exercise: ExerciseDao,
    private val social: SocialDao,
    private val fishing: FishingDao,
    private val birthday: BirthdayDao,
) {

    suspend fun build(from: Long, to: Long): String {
        val ledgers = ledger.all().filter { it.date in from..to }
        val exercises = exercise.all().filter { it.date in from..to }
        val socials = social.all().filter { it.date in from..to }
        val fishings = fishing.all().filter { it.date in from..to }

        val expense = ledgers.filter { it.direction == "支出" }.sumOf { it.amount }
        val income = ledgers.filter { it.direction == "收入" }.sumOf { it.amount }
        val sent = socials.filter { it.direction == "送出" }.sumOf { it.amount }
        val received = socials.filter { it.direction == "收到" }.sumOf { it.amount }

        val monthLabel = SimpleDateFormat("M 月", Locale.getDefault()).format(Date(from))
        val month = monthOf(from)

        val birthdayText = birthday.all()
            .mapNotNull { entry -> entry.thisYearSolar?.let { entry to it } }
            .filter { (_, solar) -> monthOf(solar) == month }
            .joinToString("、") { (entry, solar) ->
                val md = SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(solar))
                "${entry.name}($md)"
            }

        return buildString {
            append("**").append(monthLabel).append("小结**\n")
            append("支出 ¥").append(money(expense))
            append(" / 收入 ¥").append(money(income)).append("\n")

            val minutes = exercises.sumOf { it.durationMin }
            append("运动 ").append(exercises.size).append(" 次，共 ")
            if (minutes >= 60) {
                append(String.format(Locale.getDefault(), "%.1f", minutes / 60.0)).append(" 小时")
            } else {
                append(minutes).append(" 分钟")
            }
            append("\n")

            append("人情 送出 ¥").append(money(sent))
            append("（").append(socials.count { it.direction == "送出" }).append(" 笔）")
            append(" / 收到 ¥").append(money(received))
            append("（").append(socials.count { it.direction == "收到" }).append(" 笔）\n")

            if (fishings.isNotEmpty()) {
                append("钓鱼 ").append(fishings.size).append(" 次，共 ")
                append(String.format(Locale.getDefault(), "%.1f", fishings.sumOf { it.weightJin ?: 0.0 }))
                append(" 斤\n")
            }

            if (birthdayText.isNotBlank()) append("本月生日：").append(birthdayText)
        }.trimEnd()
    }

    /** 指定月份过生日的人，按日期升序，形如 `姑姑(9/12)、王磊(9/25)` */
    suspend fun upcomingBirthdays(anchor: Long): String {
        val month = monthOf(anchor)
        return birthday.all()
            .filter { it.syncState != com.fengfeng.notebook.data.db.SyncState.DELETED }
            .mapNotNull { entry -> entry.thisYearSolar?.let { entry to it } }
            .filter { (_, solar) -> monthOf(solar) == month }
            .sortedBy { (_, solar) -> dayOf(solar) }
            .joinToString("、") { (entry, solar) ->
                "${entry.name}(${SimpleDateFormat("M/d", Locale.getDefault()).format(Date(solar))})"
            }
    }

    private fun dayOf(millis: Long): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.DAY_OF_MONTH)

    private fun monthOf(millis: Long): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.MONTH)

    private fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)
}
