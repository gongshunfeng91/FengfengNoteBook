package com.fengfeng.notebook.ui.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
private val monthDayFormat = SimpleDateFormat("MM-dd", Locale.getDefault())
private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.getDefault())

fun formatDay(millis: Long): String = dayFormat.format(Date(millis))

fun formatMonthDay(millis: Long): String = monthDayFormat.format(Date(millis))

fun formatMonth(millis: Long): String = monthFormat.format(Date(millis))

/**
 * 把时间归一到当天 00:00。
 *
 * 记账/运动/生日只关心"哪一天"，统一用当天零点做存储，
 * 免得同一天的两条记录因为时分秒不同而排不在一起。
 */
fun startOfDay(millis: Long): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = millis
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

/**
 * 按“天”分组，天数倒序（最新的在前）。
 *
 * 记录里的 date 带着创建时的时分秒，直接 groupBy 会把同一天拆成多张卡片，
 * 所以统一先归一到当天零点再分组。
 */
fun <T> groupByDayDesc(items: List<T>, dateOf: (T) -> Long): List<Pair<Long, List<T>>> =
    items.groupBy { startOfDay(dateOf(it)) }
        .toSortedMap(compareByDescending { it })
        .map { (day, rows) -> day to rows }

/** 当天 23:59:59.999，闭区间筛选结束时间 */
fun endOfDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

/**
 * Material DatePicker 用 UTC 零点表示“某一天”；
 * 本地存的是本地零点，直接传进去在东八区会显示成前一天。
 */
fun datePickerInitialMillis(localDayMillis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localDayMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(Calendar.YEAR, local.get(Calendar.YEAR))
        set(Calendar.MONTH, local.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** 把 DatePicker 选中的 UTC 零点转回本地零点 */
fun localDayFromPicker(utcDayMillis: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcDayMillis
    }
    return Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, utc.get(Calendar.YEAR))
        set(Calendar.MONTH, utc.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** 保留当前时分秒毫秒，只替换日期部分，用于表单保存毫秒级时间戳 */
fun withCurrentTimeOfDay(dayMillis: Long, now: Long = System.currentTimeMillis()): Long {
    val current = Calendar.getInstance().apply { timeInMillis = now }
    return Calendar.getInstance().apply {
        timeInMillis = dayMillis
        set(Calendar.HOUR_OF_DAY, current.get(Calendar.HOUR_OF_DAY))
        set(Calendar.MINUTE, current.get(Calendar.MINUTE))
        set(Calendar.SECOND, current.get(Calendar.SECOND))
        set(Calendar.MILLISECOND, current.get(Calendar.MILLISECOND))
    }.timeInMillis
}

fun startOfMonth(millis: Long = System.currentTimeMillis()): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = millis
    c.set(Calendar.DAY_OF_MONTH, 1)
    return startOfDay(c.timeInMillis)
}

fun endOfMonth(millis: Long = System.currentTimeMillis()): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = startOfMonth(millis)
    c.add(Calendar.MONTH, 1)
    return c.timeInMillis - 1
}

/**
 * 距离下一次生日还有多少天（按「今年公历生日」的月日算）。
 *
 * 传 null（农历还没换算出来）时返回 [Int.MAX_VALUE]，排序自然沉底。
 */
fun daysUntilNextBirthday(solarThisYear: Long?, today: Long = System.currentTimeMillis()): Int {
    if (solarThisYear == null) return Int.MAX_VALUE

    val b = Calendar.getInstance().apply { timeInMillis = solarThisYear }
    val t = Calendar.getInstance().apply {
        timeInMillis = today
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    val next = Calendar.getInstance().apply {
        timeInMillis = t.timeInMillis
        set(Calendar.MONTH, b.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, b.get(Calendar.DAY_OF_MONTH))
    }
    if (next.timeInMillis < t.timeInMillis) next.add(Calendar.YEAR, 1)

    return ((next.timeInMillis - t.timeInMillis) / 86_400_000L).toInt()
}

/** 生日展示：公历生日显示 MM-dd；农历未换算时显示占位 */
fun birthdayLabel(solarThisYear: Long?): String =
    solarThisYear?.let {
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(it))
    } ?: "待换算"

fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)
