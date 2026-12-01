package com.fengfeng.notebook.data.ai

sealed interface ParsedEntry {
    data class Ledger(
        val direction: String,
        val category: String,
        val amount: Double,
        val date: Long,
        val detail: String = "",
        val note: String = "",
        val payment: String = "",
    ) : ParsedEntry

    data class Exercise(
        val type: String,
        val durationMin: Int,
        val date: Long,
        val weightKg: Double? = null,
        val distanceKm: Double? = null,
        val calories: Double? = null,
        val note: String = "",
    ) : ParsedEntry

    data class Social(
        val direction: String,
        val person: String,
        val amount: Double,
        val date: Long,
        val occasion: String = "",
        val gift: String = "",
        val note: String = "",
    ) : ParsedEntry

    data class Fishing(
        val species: String,
        val weightJin: Double? = null,
        val tailCount: Int? = null,
        val date: Long,
        val place: String = "",
        val weather: String = "",
        val note: String = "",
    ) : ParsedEntry

    data class Birthday(
        val name: String,
        val calendarType: String = "公历",
        val month: Int,
        val day: Int,
        val note: String = "",
    ) : ParsedEntry
}
