package com.fengfeng.notebook.ui.ledger

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.commandiron.wheel_picker_compose.core.WheelPickerDefaults
import com.commandiron.wheel_picker_compose.core.WheelTextPicker
import com.fengfeng.notebook.data.db.LedgerEntry
import com.fengfeng.notebook.ui.common.GroupCard
import com.fengfeng.notebook.ui.common.GroupHeader
import com.fengfeng.notebook.ui.common.USAGE_BOTH
import com.fengfeng.notebook.ui.common.USAGE_EXPENSE
import com.fengfeng.notebook.ui.common.USAGE_INCOME
import com.fengfeng.notebook.ui.common.CategoryIcon
import com.fengfeng.notebook.ui.common.datePickerInitialMillis
import com.fengfeng.notebook.ui.common.endOfDay
import com.fengfeng.notebook.ui.common.formatDay
import com.fengfeng.notebook.ui.common.localDayFromPicker
import com.fengfeng.notebook.ui.common.startOfDay
import com.fengfeng.notebook.ui.common.startOfMonth
import com.fengfeng.notebook.ui.common.categoryIcon
import com.fengfeng.notebook.ui.common.categoryUsage
import com.fengfeng.notebook.ui.common.money
import com.fengfeng.notebook.ui.theme.AmountExpense
import com.fengfeng.notebook.ui.theme.AmountIncome
import com.fengfeng.notebook.ui.theme.HeaderGreen
import com.fengfeng.notebook.ui.theme.InkSecondary
import com.fengfeng.notebook.ui.theme.LineColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ─────────── 日期工具 ───────────

/** `2026年11月22日 星期日` */
fun dayWithWeek(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val week = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> "星期一"
        Calendar.TUESDAY -> "星期二"
        Calendar.WEDNESDAY -> "星期三"
        Calendar.THURSDAY -> "星期四"
        Calendar.FRIDAY -> "星期五"
        Calendar.SATURDAY -> "星期六"
        else -> "星期日"
    }
    return "${year}年${month}月${day}日 $week"
}

/** `2026年11月` */
fun yearMonthLabel(millis: Long): String =
    SimpleDateFormat("yyyy年M月", Locale.getDefault()).format(Date(millis))

/** `11月`，生日只按月份看 */
fun monthOnlyLabel(millis: Long): String =
    SimpleDateFormat("M月", Locale.getDefault()).format(Date(millis))

fun monthFilterLabel(millis: Long?): String =
    millis?.let(::yearMonthLabel) ?: "全部记录"

fun birthdayMonthFilterLabel(millis: Long?): String =
    millis?.let(::monthOnlyLabel) ?: "全部记录"

/** 自由日期区间文案 */
fun customDateRangeLabel(start: Long, end: Long): String =
    "${formatDay(start)} ~ ${formatDay(end)}"

/** 头部两行显示的区间文案：开始日期~ / 结束日期 */
fun customDateRangeHeaderLabel(start: Long, end: Long): String =
    "${formatDay(start)}~\n${formatDay(end)}"

/** 按月 / 自由区间 / 全部 的统一筛选文案 */
fun dateFilterLabel(
    monthStart: Long?,
    customStart: Long?,
    customEnd: Long?,
): String = if (customStart != null && customEnd != null) {
    customDateRangeLabel(customStart, customEnd)
} else {
    monthFilterLabel(monthStart)
}

fun dateFilterHeaderLabel(
    monthStart: Long?,
    customStart: Long?,
    customEnd: Long?,
): String = if (customStart != null && customEnd != null) {
    customDateRangeHeaderLabel(customStart, customEnd)
} else {
    monthFilterLabel(monthStart)
}

fun birthdayDateFilterHeaderLabel(
    monthStart: Long?,
    customStart: Long?,
    customEnd: Long?,
): String = if (customStart != null && customEnd != null) {
    customDateRangeHeaderLabel(customStart, customEnd)
} else {
    birthdayMonthFilterLabel(monthStart)
}

/** 统一日期过滤：自由区间按开始日 00:00 到结束日 23:59:59.999 */
fun matchesDateFilter(
    date: Long,
    monthStart: Long?,
    customStart: Long?,
    customEnd: Long?,
): Boolean = if (customStart != null && customEnd != null) {
    date >= startOfDay(customStart) && date <= endOfDay(customEnd)
} else if (monthStart != null) {
    date >= startOfMonth(monthStart) && date < nextMonthStart(monthStart)
} else {
    true
}

/** `10:01:05`：取自业务 date 字段；旧数据没有时分秒时显示 00:00:00 */
fun timeOfDay(millis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))

/** `11月8日 07:49:05`：取自业务 date 字段，不依赖创建时间 */
fun dateTimeLabel(millis: Long): String =
    SimpleDateFormat("M\u6708d\u65e5 HH:mm:ss", Locale.getDefault()).format(Date(millis))

/** 下个月 1 号 0 点 */
fun nextMonthStart(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    add(Calendar.MONTH, 1)
}.timeInMillis

// ─────────── 头部 ───────────

/** 顶部绿色区：筛选入口 + 本月收支 + 明细/统计 tab */
@Composable
fun LedgerHeader(
    monthLabel: String,
    categoryLabel: String,
    expense: Double,
    income: Double,
    tab: Int,
    onTabChange: (Int) -> Unit,
    onMonthClick: () -> Unit,
    onCategoryClick: () -> Unit,
    headerColor: Color = HeaderGreen,
    showCategoryFilter: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerColor),
    ) {
        Text(
            text = "记账本",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            textAlign = TextAlign.Center,
        )

        // 第一行：分类筛选 + 日期选择
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showCategoryFilter) {
                Surface(
                    onClick = onCategoryClick,
                    color = Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .widthIn(min = 96.dp)
                        .height(36.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Text(
                            text = categoryLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(14.dp)
                                .background(Color.White.copy(alpha = 0.5f)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.Apps,
                            contentDescription = "筛选分类",
                            modifier = Modifier.size(18.dp),
                            tint = Color.White,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onMonthClick),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 2,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "选择月份",
                    modifier = Modifier.size(18.dp),
                    tint = Color.White,
                )
            }
        }

        // 第二行：总支出 + 总入账，居左
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "总支出¥${money(expense)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "总入账¥${money(income)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("明细", "统计").forEachIndexed { index, label ->
                val selected = tab == index
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabChange(index) }
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier.width(IntrinsicSize.Max),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // 选中用实心图标，未选中用描边图标
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = when {
                                    index == 0 && selected -> Icons.Filled.Description
                                    index == 0 -> Icons.Outlined.Description
                                    selected -> Icons.Filled.PieChart
                                    else -> Icons.Outlined.PieChart
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(if (selected) Color.White else Color.Transparent),
                        )
                    }
                }
            }
        }
    }
}

/** 每日卡片头：日期 + 星期 + 出/入小计 */
@Composable
fun DayHeader(date: Long, out: Double, income: Double, isFirst: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = if (isFirst) 12.dp else 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = dayWithWeek(date),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        OutlinedTag("出")
        Spacer(Modifier.width(4.dp))
        Text(
            text = money(out),
            style = MaterialTheme.typography.bodySmall,
            color = AmountExpense,
        )
        Spacer(Modifier.width(10.dp))
        OutlinedTag("入")
        Spacer(Modifier.width(4.dp))
        Text(
            text = money(income),
            style = MaterialTheme.typography.bodySmall,
            color = AmountIncome,
        )
    }
}

/** 带细边框的小标签（出/入） */
@Composable
private fun OutlinedTag(text: String) {
    Surface(
        color = Color.Transparent,
        border = BorderStroke(0.5.dp, LineColor),
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

// ─────────── 筛选弹层 ───────────

/** 日期筛选：按月选择 / 自由日期区间 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthPickerSheet(
    currentMonthStart: Long?,
    availableMonths: List<Long>,
    customStart: Long? = null,
    customEnd: Long? = null,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
    onPickRange: (Long, Long) -> Unit,
    onPickAll: (() -> Unit)? = null,
    showYear: Boolean = true,
) {
    val baseMonth = startOfMonth(currentMonthStart ?: startOfMonth())
    val cal = Calendar.getInstance().apply { timeInMillis = baseMonth }

    val dataMonths = remember(availableMonths) {
        availableMonths.map(::startOfMonth).distinct().sorted()
    }
    val hasData = dataMonths.isNotEmpty()
    val allMonths = remember(dataMonths, baseMonth) {
        (dataMonths + baseMonth).distinct().sorted()
    }
    val firstMonth = allMonths.firstOrNull() ?: baseMonth
    val lastMonth = allMonths.lastOrNull() ?: baseMonth
    val firstCal = Calendar.getInstance().apply { timeInMillis = firstMonth }
    val lastCal = Calendar.getInstance().apply { timeInMillis = lastMonth }
    val firstYear = firstCal.get(Calendar.YEAR)
    val lastYear = lastCal.get(Calendar.YEAR)
    val firstMonthValue = firstCal.get(Calendar.MONTH) + 1
    val lastMonthValue = lastCal.get(Calendar.MONTH) + 1
    val currentYear = cal.get(Calendar.YEAR)

    val years = remember(firstYear, lastYear, hasData, currentYear) {
        if (hasData) (firstYear..lastYear).toList() else listOf(currentYear)
    }
    fun monthsForYear(targetYear: Int): List<Int> = when {
        !hasData -> (1..12).toList()
        targetYear == firstYear && targetYear == lastYear ->
            (firstMonthValue..lastMonthValue).toList()
        targetYear == firstYear -> (firstMonthValue..12).toList()
        targetYear == lastYear -> (1..lastMonthValue).toList()
        else -> (1..12).toList()
    }

    var year by remember {
        mutableStateOf(currentYear.takeIf { it in years } ?: years.first())
    }
    val months = remember(year, showYear, firstMonth, lastMonth, hasData) {
        if (showYear) {
            monthsForYear(year)
        } else {
            dataMonths
                .map {
                    Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.MONTH) + 1
                }
                .distinct()
                .sorted()
                .ifEmpty { (1..12).toList() }
        }
    }
    var month by remember { mutableStateOf(cal.get(Calendar.MONTH) + 1) }
    LaunchedEffect(months) {
        if (month !in months) month = months.lastOrNull() ?: month
    }

    var mode by remember {
        mutableStateOf(if (customStart != null && customEnd != null) 1 else 0)
    }
    var draftStart by remember { mutableStateOf(customStart ?: firstMonth) }
    var draftEnd by remember { mutableStateOf(customEnd ?: lastMonth) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    // 倒序展示：当前最新日期在列表开头，避免初始停在末尾导致上滑无效
    val yearOptions = remember(years) { years.reversed() }
    val monthOptions = remember(months) { months.reversed() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(onClick = onDismiss),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.86f)
                    .widthIn(max = 420.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        "选择日期",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        textAlign = TextAlign.Center,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("按月选择", "自由选择").forEachIndexed { index, label ->
                            val active = mode == index
                            Surface(
                                onClick = { mode = index },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    if (mode == 0) {
                        Box(modifier = Modifier.fillMaxWidth().height(240.dp)) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                if (showYear) {
                                    WheelTextPicker(
                                        modifier = Modifier.weight(1f),
                                        startIndex = yearOptions.indexOf(year).coerceAtLeast(0),
                                        size = DpSize(120.dp, 240.dp),
                                        texts = yearOptions.map { "${it}年" },
                                        rowCount = 5,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        selectorProperties = WheelPickerDefaults.selectorProperties(enabled = false),
                                        onScrollFinished = { index ->
                                            yearOptions.getOrNull(index)?.let { pickedYear ->
                                                year = pickedYear
                                                val allowed = monthsForYear(pickedYear)
                                                if (month !in allowed) month = allowed.lastOrNull() ?: month
                                            }
                                            null
                                        },
                                    )
                                }
                                WheelTextPicker(
                                    modifier = Modifier.weight(1f),
                                    startIndex = monthOptions.indexOf(month).coerceAtLeast(0),
                                    size = DpSize(120.dp, 240.dp),
                                    texts = monthOptions.map { "${it}月" },
                                    rowCount = 5,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    selectorProperties = WheelPickerDefaults.selectorProperties(enabled = false),
                                    onScrollFinished = { index ->
                                        monthOptions.getOrNull(index)?.let { month = it }
                                        null
                                    },
                                )
                            }

                            Surface(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            ) {}
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            DateRangeField(
                                label = "开始日期",
                                value = draftStart,
                                onClick = { showStartPicker = true },
                            )
                            Spacer(Modifier.height(10.dp))
                            DateRangeField(
                                label = "结束日期",
                                value = draftEnd,
                                onClick = { showEndPicker = true },
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val outlinedColors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                        val outlinedBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        if (onPickAll != null) {
                            OutlinedButton(
                                onClick = onPickAll,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = outlinedBorder,
                                colors = outlinedColors,
                            ) {
                                Text("全部", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                            }
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = outlinedBorder,
                            colors = outlinedColors,
                        ) {
                            Text("取消", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                        Surface(
                            onClick = {
                                if (mode == 0) {
                                    val picked = Calendar.getInstance().apply {
                                        clear()
                                        set(year, month - 1, 1)
                                    }.timeInMillis
                                    onPick(picked)
                                } else {
                                    onPickRange(
                                        minOf(draftStart, draftEnd),
                                        maxOf(draftStart, draftEnd),
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                "确定",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStartPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = datePickerInitialMillis(draftStart),
            yearRange = firstYear..lastYear,
        )
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        draftStart = localDayFromPicker(it)
                        if (draftEnd < draftStart) draftEnd = draftStart
                    }
                    showStartPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state)
        }
    }

    if (showEndPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = datePickerInitialMillis(draftEnd),
            yearRange = firstYear..lastYear,
        )
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        draftEnd = localDayFromPicker(it)
                        if (draftStart > draftEnd) draftStart = draftEnd
                    }
                    showEndPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showEndPicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun DateRangeField(
    label: String,
    value: Long,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatDay(value),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = "选择日期",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 通用类型筛选：全部类型 + 选项网格（3 列） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypePickerSheet(
    title: String,
    options: List<String>,
    selected: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(vertical = 12.dp),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    PickerTile(
                        text = "全部类型",
                        selected = selected == null,
                        onClick = {
                            onPick(null)
                            onDismiss()
                        },
                    )
                }
                items(options) { name ->
                    PickerTile(
                        text = name,
                        selected = name == selected,
                        onClick = {
                            onPick(name)
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

/** 分类筛选：全部类型 + 分类网格（3 列） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerSheet(
    categories: List<String>,
    selected: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    // 半屏展示、内容可滚动；后面仍能看到列表
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "请选择类型",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(vertical = 12.dp),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    PickerTile(
                        text = "全部类型",
                        selected = selected == null,
                        onClick = {
                            onPick(null)
                            onDismiss()
                        },
                    )
                }

                listOf(USAGE_EXPENSE, USAGE_INCOME, USAGE_BOTH).forEach { group ->
                    val names = categories.filter { categoryUsage(it) == group }
                    if (names.isEmpty()) return@forEach

                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = group,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(names) { name ->
                        PickerTile(
                            text = name,
                            selected = name == selected,
                            onClick = {
                                onPick(name)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerTile(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
        )
    }
}

// ─────────── 胶囊按钮 ───────────

/** 胶囊主按钮：左下角，滚动时降低透明度 */
@Composable
fun CapsuleFab(
    text: String,
    scrollAlpha: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.EditNote,
) {
    val alpha by animateFloatAsState(targetValue = scrollAlpha, label = "fabAlpha")

    Surface(
        onClick = onClick,
        modifier = modifier.alpha(alpha),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = tint,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = tint,
            )
        }
    }
}

// ─────────── 统计 ───────────

/** 统计 tab：构成（环形）+ 分类排行；mode 0=支出 1=入账 */
fun LazyListScope.statsItems(
    items: List<LedgerEntry>,
    mode: Int,
    onModeChange: (Int) -> Unit,
) {
    val isExpense = mode == 0
    val accent = if (isExpense) AmountExpense else AmountIncome
    val source = items.filter { if (isExpense) it.direction == "支出" else it.direction == "收入" }
    val total = source.sumOf { it.amount }
    val byCategory = source
        .groupBy { it.category }
        .map { (name, list) -> name to list.sumOf { it.amount } }
        .sortedByDescending { it.second }

    item(key = "stats-switch") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isExpense) "支出构成" else "入账构成",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            listOf("支出", "入账").forEachIndexed { index, label ->
                val selected = mode == index
                Surface(
                    onClick = { onModeChange(index) },
                    color = if (selected) {
                        (if (index == 0) AmountExpense else AmountIncome).copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.padding(start = 4.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            if (index == 0) AmountExpense else AmountIncome
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    item(key = "stats-empty") {
        if (byCategory.isEmpty()) {
            Text(
                text = if (isExpense) "本月还没有支出记录" else "本月还没有入账记录",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    if (byCategory.isNotEmpty()) {
        item(key = "stats-donut-card") {
            GroupCard {
                Column(
                    modifier = Modifier
                        .background(accent.copy(alpha = 0.05f))
                        .padding(16.dp),
                ) {
                    DonutChart(byCategory, total, isExpense)
                }
            }
        }

        item(key = "stats-rank") { GroupHeader("分类排行") }
        item(key = "stats-rank-card") {
            GroupCard {
                Column(
                    modifier = Modifier.background(accent.copy(alpha = 0.05f)),
                ) {
                    byCategory.forEachIndexed { index, (name, amount) ->
                        CategoryBarRow(
                            name = name,
                            amount = amount,
                            ratio = if (total > 0) (amount / total).toFloat() else 0f,
                            accent = accent,
                            isLast = index == byCategory.lastIndex,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutChart(data: List<Pair<String, Double>>, total: Double, isExpense: Boolean) {
    // 支出用柔绿系、入账用琥珀系，切换时整块统计区一起变色
    val palette = if (isExpense) {
        listOf(0xFF63B37B, 0xFF7FC594, 0xFF9AD3AC, 0xFFB6E0C1, 0xFF4C9F66, 0xFFCFE9D6)
    } else {
        listOf(0xFFF0B73C, 0xFFF5C865, 0xFFE3A323, 0xFFF8D88B, 0xFFD68F16, 0xFFFBE9BC)
    }.map { Color(it) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(120.dp)) {
            val stroke = 22.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            var start = -90f

            data.forEachIndexed { index, (_, value) ->
                val sweep = if (total > 0) (value / total * 360).toFloat() else 0f
                drawArc(
                    color = palette[index % palette.size],
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke),
                )
                start += sweep
            }
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            data.take(6).forEachIndexed { index, (name, value) ->
                val percent = if (total > 0) value / total * 100 else 0.0
                Row(
                    modifier = Modifier.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(palette[index % palette.size], CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    Text(
                        text = String.format("%.0f%%", percent),
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryBarRow(
    name: String,
    amount: Double,
    ratio: Float,
    accent: Color,
    isLast: Boolean,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(accent.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                CategoryIcon(
                    name = name,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Text(
                text = money(amount),
                style = MaterialTheme.typography.bodyMedium,
                color = accent,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio.coerceIn(0.02f, 1f))
                    .height(4.dp)
                    .background(accent, CircleShape),
            )
        }
    }
}
