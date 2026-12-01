package com.fengfeng.notebook.lunar

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Calendar
import java.util.regex.Pattern
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 农历 → 公历换算，只走「蛙蛙工具」的开放接口。
 *
 * 接口：`GET https://www.iamwawa.cn/nongli/api/?type=lunar&year=&month=&day=`
 *  - 必须带 `User-Agent: iamwawa-open-api`
 *  - 限频 60 次/小时
 *  - 返回 `data.solar`，形如 `2020年10月1日`
 *
 * 设计取舍：**不做本地兜底**。接口失败就返回 null，调用方保持「是否已更新=否」，
 * 宁可缺值也不写一个猜出来的日期。结果按 (年,月,日) 缓存在内存里，避免重复调用。
 */
@Singleton
class LunarApiClient @Inject constructor(
    private val okHttp: OkHttpClient,
    private val json: Json,
) {

    companion object {
        private const val TAG = "LunarApiClient"
        private const val ENDPOINT = "https://www.iamwawa.cn/nongli/api/"
        private const val USER_AGENT = "iamwawa-open-api"

        /** 两次请求的最小间隔，配合 60 次/小时的上限 */
        private const val MIN_GAP_MS = 1_200L
    }

    private val mutex = Mutex()
    private val cache = HashMap<String, Long>()
    private val lunarCache = HashMap<String, String>()
    private var lastCallAt = 0L

    /** 农历 [year]/[month]/[day] → 公历当天 00:00 的毫秒；失败返回 null */
    suspend fun toSolar(year: Int, month: Int, day: Int): Long? = mutex.withLock {
        val key = "$year-$month-$day"
        cache[key]?.let { return@withLock it }

        val gap = System.currentTimeMillis() - lastCallAt
        if (gap in 0 until MIN_GAP_MS) delay(MIN_GAP_MS - gap)
        lastCallAt = System.currentTimeMillis()

        val result = runCatching { request(year, month, day) }
            .onFailure { Log.w(TAG, "农历换算失败：${it.message}") }
            .getOrNull()

        if (result != null) cache[key] = result
        result
    }

    /** 公历 [year]/[month]/[day] → 农历文本；失败返回 null */
    suspend fun toLunar(year: Int, month: Int, day: Int): String? = mutex.withLock {
        val key = "$year-$month-$day"
        lunarCache[key]?.let { return@withLock it }

        val gap = System.currentTimeMillis() - lastCallAt
        if (gap in 0 until MIN_GAP_MS) delay(MIN_GAP_MS - gap)
        lastCallAt = System.currentTimeMillis()

        val result = runCatching { requestLunar(year, month, day) }
            .onFailure { Log.w(TAG, "公历转农历失败：${it.message}") }
            .getOrNull()

        if (result != null) lunarCache[key] = result
        result
    }

    private suspend fun request(year: Int, month: Int, day: Int): Long? =
        withContext(Dispatchers.IO) {
            val url = "$ENDPOINT?type=lunar&year=$year&month=$month&day=$day"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null

                val parsed = json.decodeFromString<LunarResponse>(body)
                if (parsed.status != 1) {
                    Log.w(TAG, "接口返回错误：${parsed.info}")
                    return@use null
                }
                parsed.data?.solar?.let { parseSolar(it) }
            }
        }

    private suspend fun requestLunar(year: Int, month: Int, day: Int): String? =
        withContext(Dispatchers.IO) {
            val url = "$ENDPOINT?type=solar&year=$year&month=$month&day=$day"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null

                val parsed = json.decodeFromString<LunarResponse>(body)
                if (parsed.status != 1) {
                    Log.w(TAG, "接口返回错误：${parsed.info}")
                    return@use null
                }
                parsed.data?.lunar?.takeIf { it.isNotBlank() }
            }
        }

    /** `2020年8月15日` / `8月15日` → 用月日生成的展示日期 */
    fun parseLunarDate(text: String, fallbackYear: Int): Long? {
        val numbers = Regex("\\d+").findAll(text).map { it.value }.toList()
        if (numbers.isEmpty()) return null

        val year: Int
        val month: Int
        val day: Int
        if (numbers.size >= 3 && numbers[0].length == 4) {
            year = numbers[0].toIntOrNull() ?: fallbackYear
            month = numbers[1].toIntOrNull() ?: return null
            day = numbers[2].toIntOrNull() ?: return null
        } else if (numbers.size >= 2) {
            year = fallbackYear
            month = numbers[0].toIntOrNull() ?: return null
            day = numbers[1].toIntOrNull() ?: return null
        } else {
            return null
        }

        return Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis
    }

    /** `2020年10月1日` → 当天 00:00 毫秒 */
    private fun parseSolar(text: String): Long? {
        val matcher = SOLAR_PATTERN.matcher(text)
        if (!matcher.find()) return null

        val year = matcher.group(1)?.toIntOrNull() ?: return null
        val month = matcher.group(2)?.toIntOrNull() ?: return null
        val day = matcher.group(3)?.toIntOrNull() ?: return null

        val calendar = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day)
        }
        return calendar.timeInMillis
    }

    private val SOLAR_PATTERN: Pattern =
        Pattern.compile("(\\d{4})\\s*年\\s*(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*日")
}

@Serializable
private data class LunarResponse(
    val status: Int = 0,
    val info: String = "",
    val data: LunarData? = null,
)

@Serializable
private data class LunarData(
    /** 公历日期，如 `2020年10月1日` */
    val solar: String = "",
    /** 农历日期，如 `2020年8月15日` */
    val lunar: String = "",
)
