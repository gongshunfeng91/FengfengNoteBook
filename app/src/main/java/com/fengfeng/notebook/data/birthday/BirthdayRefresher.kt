package com.fengfeng.notebook.data.birthday

import android.util.Log
import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.BirthdayEntry
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.lunar.LunarApiClient
import com.fengfeng.notebook.sync.SyncEngine
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 生日派生字段的唯一计算入口：今年生日 / 今年公历生日 / 年龄 / 是否已更新。
 *
 * 跨年处理：每条记录用 [BirthdayEntry.derivedYear] 记住「这批派生值是哪一年算的」。
 * 只要与当前年份不一致，就视为需要重算——**不依赖跨年那一刻有没有进程在跑**，
 * 用户明年第一次打开 App（或每日提醒任务第一次执行）时自动补上，
 * 等价于「每年 1 月把是否已更新全部重置为否」，随后公历直接算出「是」、
 * 农历调接口，成功才是「是」，失败保持「否」并清空旧日期。
 */
@Singleton
class BirthdayRefresher @Inject constructor(
    private val dao: BirthdayDao,
    private val lunar: LunarApiClient,
    private val syncer: SyncEngine,
) {

    companion object {
        private const val TAG = "BirthdayRefresher"
    }

    /** 用户选择日期后、请求接口前，先本地带出可计算的派生字段 */
    fun previewLocal(entry: BirthdayEntry, today: Long = System.currentTimeMillis()): BirthdayEntry {
        val year = yearOf(today)
        if (entry.birthDate <= 0) {
            return entry.copy(
                thisYearBirthday = null,
                thisYearSolar = null,
                updatedFlag = BirthdayEntry.NO,
                age = null,
                derivedYear = year,
            )
        }

        val birth = Calendar.getInstance().apply { timeInMillis = entry.birthDate }
        if (entry.isLunar) {
            return entry.copy(
                thisYearBirthday = fakeDate(
                    year,
                    birth.get(Calendar.MONTH) + 1,
                    birth.get(Calendar.DAY_OF_MONTH),
                ),
                thisYearSolar = null,
                updatedFlag = BirthdayEntry.NO,
                age = null,
                derivedYear = year,
            )
        }

        val solar = solarThisYear(entry.birthDate, today)
        return entry.copy(
            thisYearBirthday = solar,
            thisYearSolar = solar,
            updatedFlag = BirthdayEntry.YES,
            age = ageAt(entry.birthDate, solar, today),
            derivedYear = year,
        )
    }

    /** App 启动 / 每日任务时调用；返回是否有改动 */
    suspend fun refreshAll(): Boolean {
        var changed = false
        for (entry in dao.all()) {
            val updated = refresh(entry)
            if (updated != entry) {
                save(entry, updated)
                changed = true
            }
        }
        if (changed) syncer.syncSoon()
        return changed
    }

    /** 一键更新所有农历类型生日：逐条强制重算，返回成功/失败数量 */
    suspend fun refreshLunarBirthdays(): Pair<Int, Int> {
        val lunarEntries = dao.all().filter { it.isLunar && it.birthDate > 0 }
        var success = 0
        var failed = 0

        lunarEntries.forEach { entry ->
            val updated = refresh(entry, force = true)
            if (updated != entry) save(entry, updated)
            if (updated.updatedFlag == BirthdayEntry.YES) success++ else failed++
        }

        if (lunarEntries.isNotEmpty()) syncer.syncSoon()
        return success to failed
    }

    /** 用户点「重新换算」 */
    suspend fun retry(entry: BirthdayEntry): BirthdayEntry {
        val updated = refresh(entry, force = true)
        if (updated != entry) {
            save(entry, updated)
            syncer.syncSoon()
        }
        return updated
    }

    /**
     * 算一条记录。
     * @param force 忽略「今年已算过」的判断，强制重算（手动重试用）
     */
    suspend fun refresh(
        entry: BirthdayEntry,
        today: Long = System.currentTimeMillis(),
        force: Boolean = false,
    ): BirthdayEntry {
        val year = yearOf(today)
        if (entry.birthDate <= 0) {
            return entry.copy(
                thisYearBirthday = null,
                thisYearSolar = null,
                updatedFlag = BirthdayEntry.NO,
                age = null,
                derivedYear = year,
            )
        }
        if (!force && entry.derivedYear == year && entry.updatedFlag == BirthdayEntry.YES) {
            return entry
        }

        val birth = Calendar.getInstance().apply { timeInMillis = entry.birthDate }

        if (entry.isLunar) {
            // 农历类型：今年生日直接按出生月日生成；公历生日走接口换算
            val lunarDisplay = fakeDate(
                year,
                birth.get(Calendar.MONTH) + 1,
                birth.get(Calendar.DAY_OF_MONTH),
            )
            val solar = runCatching {
                lunar.toSolar(
                    year = year,
                    month = birth.get(Calendar.MONTH) + 1,
                    day = birth.get(Calendar.DAY_OF_MONTH),
                )
            }.onFailure { Log.w(TAG, "农历换算异常：${it.message}") }.getOrNull()

            return if (solar != null) {
                entry.copy(
                    thisYearBirthday = lunarDisplay,
                    thisYearSolar = solar,
                    updatedFlag = BirthdayEntry.YES,
                    age = ageAt(entry.birthDate, solar, today),
                    derivedYear = year,
                )
            } else {
                entry.copy(
                    thisYearBirthday = lunarDisplay,
                    thisYearSolar = null,
                    updatedFlag = BirthdayEntry.NO,
                    age = null,
                    derivedYear = year,
                )
            }
        }

        // 公历类型：今年生日与今年公历生日本地算，口径一致
        val solar = solarThisYear(entry.birthDate, today)
        return entry.copy(
            thisYearBirthday = solar,
            thisYearSolar = solar,
            updatedFlag = BirthdayEntry.YES,
            age = ageAt(entry.birthDate, solar, today),
            derivedYear = year,
        )
    }

    /** 用月日生成“今年”的展示日期；农历日期也按普通日期存储，只取月日显示 */
    private fun fakeDate(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis

    private suspend fun save(before: BirthdayEntry, after: BirthdayEntry) {
        dao.upsert(
            after.copy(
                syncState = if (before.remoteId == null) SyncState.PENDING else SyncState.DIRTY,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    // ─────────── 纯计算 ───────────

    fun yearOf(millis: Long = System.currentTimeMillis()): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)

    /** 把「出生月日」搬到今年（2/29 落在平年按 2/28） */
    fun solarThisYear(birthDate: Long, today: Long = System.currentTimeMillis()): Long {
        val birth = Calendar.getInstance().apply { timeInMillis = birthDate }
        val year = yearOf(today)
        val month = birth.get(Calendar.MONTH)
        val day = birth.get(Calendar.DAY_OF_MONTH)

        val calendar = Calendar.getInstance().apply {
            clear()
            set(year, month, day)
        }
        // 平年的 2/29 会滚到 3/1，显式拉回 2/28
        if (month == Calendar.FEBRUARY && day == 29 && calendar.get(Calendar.MONTH) != Calendar.FEBRUARY) {
            calendar.clear()
            calendar.set(year, Calendar.FEBRUARY, 28)
        }
        return startOfDay(calendar.timeInMillis)
    }

    /** 年龄：今年公历生日已过算周岁，否则减一 */
    fun ageAt(birthDate: Long, solarThisYear: Long, today: Long = System.currentTimeMillis()): Int {
        val birth = Calendar.getInstance().apply { timeInMillis = birthDate }
        val diff = yearOf(today) - birth.get(Calendar.YEAR)
        val passed = startOfDay(today) >= startOfDay(solarThisYear)
        return (if (passed) diff else diff - 1).coerceAtLeast(0)
    }

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
