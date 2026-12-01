package com.fengfeng.notebook.ui.common

import kotlin.math.round

/** 输入时只允许数字与最多两位小数 */
fun filterDecimal2(input: String): String {
    val cleaned = input.filter { it.isDigit() || it == '.' }
    val firstDot = cleaned.indexOf('.')
    if (firstDot < 0) return cleaned
    val intPart = cleaned.substring(0, firstDot)
    val decimals = cleaned.substring(firstDot + 1).filter(Char::isDigit).take(2)
    return "$intPart.$decimals"
}

/** 保存前四舍五入到两位小数 */
fun round2(value: Double?): Double? =
    value?.let { round(it * 100) / 100 }

/** 统一展示：两位小数 */
fun two(value: Double?): String =
    value?.let { String.format(java.util.Locale.getDefault(), "%.2f", it) } ?: "—"
