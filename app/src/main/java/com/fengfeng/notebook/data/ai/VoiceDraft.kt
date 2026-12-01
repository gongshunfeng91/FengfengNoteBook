package com.fengfeng.notebook.data.ai

import com.fengfeng.notebook.data.db.BirthdayEntry
import com.fengfeng.notebook.data.db.ExerciseRecord
import com.fengfeng.notebook.data.db.FishingDiary
import com.fengfeng.notebook.data.db.LedgerEntry
import com.fengfeng.notebook.data.db.SocialGift
import java.util.Calendar

sealed interface VoiceDraft {
    data class Ledger(val entry: ParsedEntry.Ledger) : VoiceDraft
    data class Exercise(val entry: ParsedEntry.Exercise) : VoiceDraft
    data class Social(val entry: ParsedEntry.Social) : VoiceDraft
    data class Fishing(val entry: ParsedEntry.Fishing) : VoiceDraft
    data class Birthday(val entry: ParsedEntry.Birthday) : VoiceDraft

    companion object {
        fun from(entry: ParsedEntry): VoiceDraft = when (entry) {
            is ParsedEntry.Ledger -> Ledger(entry)
            is ParsedEntry.Exercise -> Exercise(entry)
            is ParsedEntry.Social -> Social(entry)
            is ParsedEntry.Fishing -> Fishing(entry)
            is ParsedEntry.Birthday -> Birthday(entry)
        }
    }
}

fun ParsedEntry.Ledger.toEntity(): LedgerEntry = LedgerEntry(
    date = date,
    direction = direction,
    amount = amount,
    category = category,
    detail = detail,
    payment = payment,
    note = note,
)

fun ParsedEntry.Exercise.toEntity(): ExerciseRecord = ExerciseRecord(
    date = date,
    type = type,
    durationMin = durationMin,
    weightKg = weightKg,
    distanceKm = distanceKm,
    calories = calories,
    note = note,
)

fun ParsedEntry.Social.toEntity(): SocialGift = SocialGift(
    date = date,
    person = person,
    direction = direction,
    amount = amount,
    occasion = occasion,
    gift = gift,
    note = note,
)

fun ParsedEntry.Fishing.toEntity(): FishingDiary = FishingDiary(
    date = date,
    species = species,
    weightJin = weightJin,
    tailCount = tailCount,
    weather = weather,
    place = place,
    note = note,
)

fun ParsedEntry.Birthday.toEntity(): BirthdayEntry = BirthdayEntry(
    name = name,
    calendarType = calendarType,
    birthDate = Calendar.getInstance().apply {
        set(Calendar.YEAR, 2000)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis,
    note = note,
)
