package com.fengfeng.notebook.data.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface ParseOutcome {
    data class Success(val entries: List<ParsedEntry>) : ParseOutcome
    data class Partial(val entries: List<ParsedEntry>, val failures: List<String>) : ParseOutcome
    data class Failure(val message: String) : ParseOutcome
}

object VoiceEntryParser {

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(
        raw: String,
        options: AiOptions,
        sourceText: String,
        today: Long = System.currentTimeMillis(),
    ): ParseOutcome {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removeSuffix("```")
            .trim()
        val root = runCatching { json.parseToJsonElement(cleaned) }.getOrNull()
            ?: return ParseOutcome.Failure("大模型没有返回有效 JSON")
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> listOf("records", "data", "items")
                .firstNotNullOfOrNull { key -> root[key]?.jsonArray }
            else -> null
        } ?: return ParseOutcome.Failure("大模型没有返回可识别的记录数组")

        val entries = mutableListOf<ParsedEntry>()
        val failures = mutableListOf<String>()
        array.forEachIndexed { index, element ->
            runCatching {
                val obj = element.jsonObject
                parseOne(obj, options, sourceText, today)
            }.onSuccess { entries += it }
                .onFailure { failures += "第 ${index + 1} 条：${it.message ?: "解析失败"}" }
        }

        return when {
            entries.isEmpty() -> ParseOutcome.Failure(
                failures.joinToString("\n").ifBlank { "没有识别到可新增的记录" }
            )
            failures.isEmpty() -> ParseOutcome.Success(entries)
            else -> ParseOutcome.Partial(entries, failures)
        }
    }

    private fun parseOne(
        obj: JsonObject,
        options: AiOptions,
        sourceText: String,
        today: Long,
    ): ParsedEntry {
        return when (obj.str("module")) {
            "记账" -> ParsedEntry.Ledger(
                direction = obj.str("direction").takeIf { it in listOf("支出", "收入", "不计入收支") }
                    ?: throw IllegalArgumentException("收支方向无效"),
                category = obj.str("category")
                    .ifBlank { "其他" }
                    .let { if (it in options.ledgerCategories) it else "其他" },
                amount = obj.amount("amount"),
                date = today,
                detail = obj.str("detail"),
                note = sourceText.trim(),
                payment = obj.str("payment"),
            )

            "运动" -> ParsedEntry.Exercise(
                type = obj.str("type")
                    .ifBlank { "其他" }
                    .let { if (it in options.exerciseTypes) it else "其他" },
                durationMin = obj.int("durationMin").takeIf { it > 0 }
                    ?: throw IllegalArgumentException("时长无效"),
                date = today,
                weightKg = obj.optionalDouble("weightKg"),
                distanceKm = obj.optionalDouble("distanceKm"),
                calories = obj.optionalDouble("calories"),
                note = sourceText.trim(),
            )

            "人情" -> ParsedEntry.Social(
                direction = obj.str("direction").takeIf { it in listOf("送出", "收到") }
                    ?: throw IllegalArgumentException("人情方向无效"),
                person = obj.str("person").ifBlank { throw IllegalArgumentException("对象不能为空") },
                amount = obj.amount("amount"),
                date = today,
                occasion = obj.str("occasion"),
                gift = obj.str("gift"),
                note = sourceText.trim(),
            )

            "钓鱼" -> ParsedEntry.Fishing(
                species = obj.str("species")
                    .ifBlank { "其他" }
                    .let { if (it in options.fishSpecies) it else "其他" },
                weightJin = obj.optionalDouble("weightJin"),
                tailCount = obj.optionalInt("tailCount"),
                date = today,
                place = obj.str("place"),
                weather = obj.str("weather"),
                note = sourceText.trim(),
            )

            "生日" -> ParsedEntry.Birthday(
                name = obj.str("name").ifBlank { throw IllegalArgumentException("姓名不能为空") },
                calendarType = obj.str("calendarType")
                    .takeIf { it == "农历" }
                    ?: "公历",
                month = obj.int("month").takeIf { it in 1..12 }
                    ?: throw IllegalArgumentException("月份无效"),
                day = obj.int("day").takeIf { it in 1..31 }
                    ?: throw IllegalArgumentException("日期无效"),
                note = sourceText.trim(),
            )

            else -> throw IllegalArgumentException("无法识别的记录类型")
        }
    }

    private fun JsonObject.str(name: String): String =
        this[name]?.jsonPrimitive?.content?.trim().orEmpty()

    private fun JsonObject.amount(name: String): Double =
        str(name).toDoubleOrNull()?.takeIf { it > 0 }
            ?: throw IllegalArgumentException("$name 无效")

    private fun JsonObject.int(name: String): Int =
        str(name).toIntOrNull() ?: throw IllegalArgumentException("$name 无效")

    private fun JsonObject.optionalInt(name: String): Int? =
        this[name]?.jsonPrimitive?.content?.toIntOrNull()

    private fun JsonObject.optionalDouble(name: String): Double? =
        this[name]?.jsonPrimitive?.content?.toDoubleOrNull()
}
