package com.fengfeng.notebook.sync

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * 多维表格字段的读取工具。
 *
 * 飞书返回的字段值形状不统一，同一个「文本」字段可能是：
 *  - `"abc"`（普通文本）
 *  - `[{"text":"abc","type":"text"}]`（富文本分段）
 * 所以统一在这里兜住，业务代码只调 `.textOrEmpty()`。
 */

fun Map<String, JsonElement>.textOrEmpty(key: String): String {
    val v = this[key] ?: return ""
    return when (v) {
        is JsonPrimitive -> v.content
        is JsonArray -> v.joinToString("") { seg ->
            when (seg) {
                is JsonObject -> seg["text"]?.jsonPrimitive?.content ?: ""
                is JsonPrimitive -> seg.content
                else -> ""
            }
        }
        is JsonObject -> v["text"]?.jsonPrimitive?.content ?: ""
        else -> ""
    }
}

fun Map<String, JsonElement>.doubleOrZero(key: String): Double =
    (this[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0

fun Map<String, JsonElement>.longOrZero(key: String): Long =
    (this[key] as? JsonPrimitive)?.longOrNull ?: 0L

fun Map<String, JsonElement>.boolOrFalse(key: String): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: false

fun Map<String, JsonElement>.intOrZero(key: String): Int =
    (this[key] as? JsonPrimitive)?.longOrNull?.toInt() ?: 0

/** 附件字段：`[{"file_token":"boxcnXXX"}]` → token 列表 */
fun Map<String, JsonElement>.attachTokens(key: String): List<String> {
    val arr = this[key] as? JsonArray ?: return emptyList()
    return arr.mapNotNull { seg ->
        (seg as? JsonObject)?.get("file_token")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
    }
}
