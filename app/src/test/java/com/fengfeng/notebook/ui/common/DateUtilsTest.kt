package com.fengfeng.notebook.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class DateUtilsTest {

    private fun at(year: Int, month: Int, dayOfMonth: Int, hour: Int = 0, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, dayOfMonth, hour, minute)
        }.timeInMillis

    @Test
    fun groupByDayMergesSameDayButDifferentTimes() {
        // 同一天：一条带时分秒，一条零点 —— 不能拆成两个卡片
        val items = listOf(
            at(2026, 12, 1, 16, 41),
            at(2026, 12, 1),
            at(2026, 11, 30, 9, 30),
        )

        val groups = groupByDayDesc(items) { it }

        assertEquals(2, groups.size)
        assertEquals(startOfDay(at(2026, 12, 1)), groups[0].first)
        assertEquals(2, groups[0].second.size)
        assertEquals(startOfDay(at(2026, 11, 30)), groups[1].first)
    }

    @Test
    fun groupByDayKeepsOriginalOrderInsideGroup() {
        val first = at(2026, 12, 1, 16, 41)
        val second = at(2026, 12, 1, 8, 0)
        val groups = groupByDayDesc(listOf(first, second)) { it }
        assertEquals(listOf(first, second), groups.single().second)
    }
}
