package com.fengfeng.notebook.data.ai

import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.BirthdayEntry
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.ExerciseRecord
import com.fengfeng.notebook.data.db.FishingDao
import com.fengfeng.notebook.data.db.FishingDiary
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.LedgerEntry
import com.fengfeng.notebook.data.db.SocialDao
import com.fengfeng.notebook.data.db.SocialGift
import java.util.Calendar

data class SaveSummary(val saved: Int, val failed: Int)

class VoiceEntryRepository(
    private val writer: suspend (ParsedEntry) -> Result<Unit>,
    private val reporter: AiFailureReporter,
) {

    suspend fun save(entries: List<ParsedEntry>): SaveSummary {
        var saved = 0
        var failed = 0
        entries.forEach { entry ->
            runCatching { writer(entry).getOrThrow() }
                .onSuccess { saved++ }
                .onFailure { error ->
                    failed++
                    reporter.report(
                        "语音新增失败",
                        "有一条记录未能保存：${error.message ?: "未知错误"}",
                    )
                }
        }
        return SaveSummary(saved, failed)
    }

    companion object {
        fun create(
            ledgerDao: LedgerDao,
            exerciseDao: ExerciseDao,
            socialDao: SocialDao,
            fishingDao: FishingDao,
            birthdayDao: BirthdayDao,
            reporter: AiFailureReporter,
        ): VoiceEntryRepository = VoiceEntryRepository(
            writer = { entry ->
                runCatching {
                    when (entry) {
                        is ParsedEntry.Ledger -> ledgerDao.upsert(
                            LedgerEntry(
                                date = entry.date,
                                direction = entry.direction,
                                amount = entry.amount,
                                category = entry.category,
                                detail = entry.detail,
                                payment = entry.payment,
                                note = entry.note,
                            )
                        )
                        is ParsedEntry.Exercise -> exerciseDao.upsert(
                            ExerciseRecord(
                                date = entry.date,
                                type = entry.type,
                                durationMin = entry.durationMin,
                                weightKg = entry.weightKg,
                                distanceKm = entry.distanceKm,
                                calories = entry.calories,
                                note = entry.note,
                            )
                        )
                        is ParsedEntry.Social -> socialDao.upsert(
                            SocialGift(
                                date = entry.date,
                                person = entry.person,
                                direction = entry.direction,
                                amount = entry.amount,
                                occasion = entry.occasion,
                                gift = entry.gift,
                                note = entry.note,
                            )
                        )
                        is ParsedEntry.Fishing -> fishingDao.upsert(
                            FishingDiary(
                                date = entry.date,
                                species = entry.species,
                                weightJin = entry.weightJin,
                                tailCount = entry.tailCount,
                                weather = entry.weather,
                                place = entry.place,
                                note = entry.note,
                            )
                        )
                        is ParsedEntry.Birthday -> birthdayDao.upsert(
                            BirthdayEntry(
                                name = entry.name,
                                calendarType = entry.calendarType,
                                birthDate = Calendar.getInstance().apply {
                                    set(Calendar.YEAR, 2000)
                                    set(Calendar.MONTH, entry.month - 1)
                                    set(Calendar.DAY_OF_MONTH, entry.day)
                                    set(Calendar.HOUR_OF_DAY, 0)
                                    set(Calendar.MINUTE, 0)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis,
                                note = entry.note,
                            )
                        )
                    }
                    Unit
                }
            },
            reporter = reporter,
        )
    }
}
