package com.fengfeng.notebook.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEntryParserTest {

    private val options = AiOptions(
        ledgerCategories = listOf("餐饮", "交通"),
        exerciseTypes = listOf("跑步", "健身"),
        fishSpecies = listOf("鲤鱼", "鲫鱼"),
    )

    @Test
    fun unknownCategoryFallsBackToOther() {
        val result = VoiceEntryParser.parse(
            """[{"module":"记账","direction":"支出","category":"不存在的分类","amount":38.5,"date":"2026-11-27"}]""",
            options,
            "今天跳绳30分钟，买菜花了50元",
        )
        val entry = (result as ParseOutcome.Success).entries.single() as ParsedEntry.Ledger
        assertEquals("其他", entry.category)
    }

    @Test
    fun unknownFishSpeciesFallsBackToUnknown() {
        val result = VoiceEntryParser.parse(
            """[{"module":"钓鱼","species":"不存在的鱼","weightJin":2.5,"date":"2026-11-27"}]""",
            options,
            "今天跳绳30分钟，买菜花了50元",
        )
        val entry = (result as ParseOutcome.Success).entries.single() as ParsedEntry.Fishing
        assertEquals("其他", entry.species)
    }

    @Test
    fun emptyArrayExplainsNoRecords() {
        val result = VoiceEntryParser.parse("[]", options, "用户原话")
        assertTrue(result is ParseOutcome.Failure)
        assertEquals("没有识别到可新增的记录", (result as ParseOutcome.Failure).message)
    }

    @Test
    fun objectRecordsArrayIsAccepted() {
        val result = VoiceEntryParser.parse(
            """{"records":[{"module":"记账","direction":"支出","category":"餐饮","amount":10,"date":"2026-11-27"}]}""",
            options,
            "今天跳绳30分钟，买菜花了50元",
        )
        assertTrue((result as ParseOutcome.Success).entries.single() is ParsedEntry.Ledger)
    }

    @Test
    fun invalidAmountIsSkipped() {
        val result = VoiceEntryParser.parse(
            """[{"module":"记账","direction":"支出","category":"餐饮","amount":"abc","date":"2026-11-27"}]""",
            options,
            "今天跳绳30分钟，买菜花了50元",
        )
        assertTrue(result is ParseOutcome.Failure || (result as ParseOutcome.Partial).entries.isEmpty())
    }

    @Test
    fun birthdayDefaultsToSolarCalendar() {
        val result = VoiceEntryParser.parse(
            """[{"module":"生日","name":"小明","month":11,"day":27}]""",
            options,
            "今天跳绳30分钟，买菜花了50元",
        )
        val entry = (result as ParseOutcome.Success).entries.single() as ParsedEntry.Birthday
        assertEquals("公历", entry.calendarType)
    }

    @Test
    fun multipleValidEntriesKeepOrder() {
        val result = VoiceEntryParser.parse(
            """
            [
              {"module":"记账","direction":"支出","category":"餐饮","amount":10,"date":"2026-11-27"},
              {"module":"运动","type":"跑步","durationMin":30,"date":"2026-11-27"}
            ]
            """.trimIndent(),
            options,
            "今天跳绳30分钟，买菜花了50元",
        )
        val entries = (result as ParseOutcome.Success).entries
        assertTrue(entries[0] is ParsedEntry.Ledger)
        assertTrue(entries[1] is ParsedEntry.Exercise)
    }

    @Test
    fun dateIsForcedToTodayAndNoteKeepsSourceText() {
        val today = 1796100000123L
        val source = "今天跳绳30分钟，买菜花了50元"
        val result = VoiceEntryParser.parse(
            """
            [
              {"module":"记账","direction":"支出","category":"餐饮","amount":50,"date":"2026-05-07","note":"买菜"},
              {"module":"运动","type":"跳绳","durationMin":30,"date":"2020-01-01","note":"跳绳"}
            ]
            """.trimIndent(),
            options,
            source,
            today,
        )
        val entries = (result as ParseOutcome.Success).entries
        val ledger = entries[0] as ParsedEntry.Ledger
        val exercise = entries[1] as ParsedEntry.Exercise
        assertEquals(today, ledger.date)
        assertEquals(today, exercise.date)
        assertEquals(source, ledger.note)
        assertEquals(source, exercise.note)
    }
}
