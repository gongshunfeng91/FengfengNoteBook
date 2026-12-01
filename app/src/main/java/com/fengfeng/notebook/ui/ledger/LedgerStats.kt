package com.fengfeng.notebook.ui.ledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fengfeng.notebook.data.db.LedgerEntry
import com.fengfeng.notebook.ui.common.GroupCard
import com.fengfeng.notebook.ui.common.GroupHeader
import com.fengfeng.notebook.ui.common.CategoryIcon
import com.fengfeng.notebook.ui.common.categoryIcon
import com.fengfeng.notebook.ui.common.StatsXAxisLabels
import com.fengfeng.notebook.ui.common.money
import com.fengfeng.notebook.ui.theme.AmountExpense
import com.fengfeng.notebook.ui.theme.AmountIncome
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun fmtDay(millis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

/** 统计 tab：构成 / 每日对比 / 月度对比 / 排行 */
fun LazyListScope.statsItems(
    items: List<LedgerEntry>,
    mode: Int,
    onModeChange: (Int) -> Unit,
    monthLabel: String,
    onOpenCategory: (String) -> Unit,
    onOpenAllRanking: () -> Unit,
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    onEdit: (LedgerEntry) -> Unit,
) {
    val isExpense = mode == 0
    val accent = if (isExpense) AmountExpense else AmountIncome
    val source = items.filter {
        if (isExpense) it.direction == "支出" else it.direction == "收入"
    }
    val total = source.sumOf { it.amount }
    val byCategory = source
        .groupBy { it.category }
        .map { (name, list) -> name to list.sumOf { it.amount } }
        .sortedByDescending { it.second }

    // 模式切换
    item(key = "stats-switch") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isExpense) "支出构成" else "入账构成",
                style = MaterialTheme.typography.bodySmall,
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

    if (byCategory.isEmpty()) {
        item {
            Text(
                text = "${monthLabel}还没有${if (isExpense) "支出" else "入账"}记录",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }

    // 1. 构成 + 分类汇总
    item(key = "stats-donut") {
        GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
            Column(modifier = Modifier.background(accent.copy(alpha = 0.05f))) {
                DonutChartSimple(byCategory, total, isExpense)

                val shownCategories = if (expanded) byCategory else byCategory.take(5)
                shownCategories.forEachIndexed { index, (name, amount) ->
                    CategorySummaryRow(
                        name = name,
                        amount = amount,
                        ratio = if (total > 0) (amount / total).toFloat() else 0f,
                        accent = accent,
                        showDivider = true,
                        onClick = { onOpenCategory(name) },
                    )
                }
                if (byCategory.size > 5) {
                    TextButton(
                        onClick = { onToggleExpanded(!expanded) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    ) {
                        Text(
                            text = if (expanded) "收起 ↑" else "展开更多 ↓",
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                        )
                    }
                }
            }
        }
    }

    // 2. 每日对比：折线图，显示全部日期
    val daily = source.groupBy { dayStart(it.date) }
        .map { (day, list) -> day to list.sumOf { it.amount } }
        .sortedBy { it.first }
    item(key = "stats-daily") {
        GroupHeader("每日对比")
        GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                LineChartSimple(daily, accent)
            }
        }
    }

    // 3. 月度对比：显示当前筛选范围内全部月份
    val monthly = items.filter {
        if (isExpense) it.direction == "支出" else it.direction == "收入"
    }.groupBy { monthStartOf(it.date) }
        .map { (month, list) -> month to list.sumOf { it.amount } }
        .sortedBy { it.first }
    item(key = "stats-monthly") {
        GroupHeader("月度对比")
        GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                BarChartSimple(monthly, accent, showYAxis = true, monthly = true)
            }
        }
    }

    // 4. 年度对比
    val yearly = items.filter {
        if (isExpense) it.direction == "支出" else it.direction == "收入"
    }.groupBy { yearStartOf(it.date) }
        .map { (year, list) -> year to list.sumOf { it.amount } }
        .sortedBy { it.first }
    item(key = "stats-yearly") {
        GroupHeader("年度对比")
        GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                BarChartSimple(yearly, accent, showYAxis = true, yearly = true)
            }
        }
    }

    // 4. 本月排行 Top10
    val ranked = source.sortedByDescending { it.amount }.take(10)
    item(key = "stats-rank") {
        Text(
            text = "${monthLabel}${if (isExpense) "支出" else "入账"}排行",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
        )
        GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
            Column(modifier = Modifier.background(accent.copy(alpha = 0.05f))) {
                ranked.forEachIndexed { index, entry ->
                    RankingRow(
                        rank = index + 1,
                        entry = entry,
                        accent = accent,
                        showDivider = index != ranked.lastIndex,
                        onClick = { onEdit(entry) },
                    )
                }
                TextButton(
                    onClick = onOpenAllRanking,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                ) {
                    Text("全部排行 >", color = accent)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun dayStart(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun monthStartOf(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun yearStartOf(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun axisValue(value: Double): String =
    if (value >= 10_000) {
        String.format(Locale.getDefault(), "%.1f万", value / 10_000)
    } else {
        value.toInt().toString()
    }

private data class PieLabel(
    val text: String,
    val color: Color,
    val cos: Float,
    val sin: Float,
    val layout: androidx.compose.ui.text.TextLayoutResult,
    var y: Float,
)

@Composable
fun DonutChartSimple(
    data: List<Pair<String, Double>>,
    total: Double,
    isExpense: Boolean,
) {
    val palette = if (isExpense) {
        listOf(0xFF63B37B, 0xFF7FC594, 0xFF9AD3AC, 0xFFB6E0C1, 0xFF4C9F66, 0xFFCFE9D6)
    } else {
        listOf(0xFFF0B73C, 0xFFF5C865, 0xFFE3A323, 0xFFF8D88B, 0xFFD68F16, 0xFFFBE9BC)
    }.map { Color(it) }

    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = Color(0xFF6B7280))
    val cardColor = MaterialTheme.colorScheme.surface

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp),
    ) {
        val stroke = 18.dp.toPx()
        val radius = 58.dp.toPx()
        val cx = size.width / 2
        val cy = size.height / 2
        val topLeft = Offset(cx - radius, cy - radius)
        val arcSize = Size(radius * 2, radius * 2)

        if (total <= 0) {
            drawArc(
                color = Color(0xFFE5E7EB),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
            )
            return@Canvas
        }

        val slices = if (data.size > 8) {
            data.take(7) + listOf("其他" to data.drop(7).sumOf { it.second })
        } else {
            data
        }
        val sliceTotal = slices.sumOf { it.second }
        val labelOffset = radius + stroke / 2 + 28.dp.toPx()
        val labels = mutableListOf<PieLabel>()
        var start = -90f

        slices.forEachIndexed { index, (name, value) ->
            val color = palette[index % palette.size]
            val sweep = if (sliceTotal > 0) (value / sliceTotal * 360).toFloat() else 0f

            drawArc(
                color = color,
                startAngle = start,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
            )

            val mid = Math.toRadians((start + sweep / 2).toDouble())
            val cos = kotlin.math.cos(mid).toFloat()
            val sin = kotlin.math.sin(mid).toFloat()
            val percent = if (sliceTotal > 0) value / sliceTotal * 100 else 0.0
            val text = "$name ${String.format(Locale.getDefault(), "%.2f%%", percent)}"
            val layout = measurer.measure(AnnotatedString(text), style = labelStyle)
            labels += PieLabel(
                text = text,
                color = color,
                cos = cos,
                sin = sin,
                layout = layout,
                y = cy + sin * labelOffset - layout.size.height / 2,
            )
            start += sweep
        }

        val gap = 6.dp.toPx()
        val topLimit = 4.dp.toPx()
        val bottomLimit = size.height - 4.dp.toPx()

        // 左右两列分别按目标 Y 排序，再强制拉开行距，避免文字互相压住
        listOf(-1, 1).forEach { side ->
            val sideLabels = labels
                .filter { if (side < 0) it.cos < 0 else it.cos >= 0 }
                .sortedBy { it.y }
            var cursor = topLimit
            sideLabels.forEach { label ->
                val height = label.layout.size.height.toFloat()
                val desired = label.y.coerceAtLeast(cursor)
                label.y = desired.coerceAtMost(bottomLimit - height)
                cursor = label.y + height + gap
            }
            val overflow = cursor - gap - bottomLimit
            if (overflow > 0f) {
                sideLabels.forEach { label ->
                    label.y = (label.y - overflow).coerceAtLeast(topLimit)
                }
            }
        }

        labels.forEach { label ->
            val layout = label.layout
            val labelWidth = layout.size.width.toFloat()
            val labelX = if (label.cos >= 0) {
                (cx + labelOffset + 4.dp.toPx()).coerceAtMost(size.width - labelWidth - 2.dp.toPx())
            } else {
                (cx - labelOffset - labelWidth - 4.dp.toPx()).coerceAtLeast(2.dp.toPx())
            }

            val arcX = cx + label.cos * (radius + stroke / 2 + 2.dp.toPx())
            val arcY = cy + label.sin * (radius + stroke / 2 + 2.dp.toPx())
            val lineEndX = if (label.cos >= 0) {
                labelX - 4.dp.toPx()
            } else {
                labelX + labelWidth + 4.dp.toPx()
            }
            val bendX = arcX + (lineEndX - arcX) * 0.55f
            val labelCenterY = label.y + layout.size.height / 2

            drawLine(
                color = label.color.copy(alpha = 0.45f),
                start = Offset(arcX, arcY),
                end = Offset(bendX, arcY),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = label.color.copy(alpha = 0.45f),
                start = Offset(bendX, arcY),
                end = Offset(lineEndX, labelCenterY),
                strokeWidth = 1.dp.toPx(),
            )
            drawText(layout, topLeft = Offset(labelX, label.y))
        }

        drawArc(
            color = cardColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = true,
            topLeft = Offset(cx - radius + stroke / 2, cy - radius + stroke / 2),
            size = Size((radius - stroke / 2) * 2, (radius - stroke / 2) * 2),
        )
    }
}

@Composable
private fun CategorySummaryRow(
    name: String,
    usage: String = "",
    amount: Double,
    ratio: Float,
    accent: Color,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(28.dp).background(accent.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                CategoryIcon(
                    name = name,
                    selected = true,
                    usage = usage,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .weight(2f)
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(ratio.coerceIn(0.02f, 1f)).height(8.dp)
                        .background(accent, CircleShape),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "¥${money(amount)} >",
                style = MaterialTheme.typography.bodyMedium,
                color = accent,
            )
        }
        if (showDivider) {
            androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

@Composable
private fun BarChartSimple(
    values: List<Pair<Long, Double>>,
    color: Color,
    showYAxis: Boolean,
    monthly: Boolean = false,
    yearly: Boolean = false,
) {
    if (values.isEmpty()) {
        Text(
            text = "暂无数据",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val max = values.maxOf { it.second }.coerceAtLeast(1.0)
    val measurer = rememberTextMeasurer()
    val valueStyle = TextStyle(fontSize = 8.sp, color = color)
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val chartHeight = 160.dp
    val labelFormat = when {
        yearly -> SimpleDateFormat("yyyy", Locale.getDefault())
        monthly -> SimpleDateFormat("yyyy-MM", Locale.getDefault())
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val yAxisWidth = 32.dp
        val chartWidth = maxOf(
            (maxWidth - yAxisWidth).coerceAtLeast(120.dp),
            (values.size * 46).dp,
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            if (showYAxis) {
                Column(
                    modifier = Modifier
                        .width(yAxisWidth)
                        .height(chartHeight),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(axisValue(max), fontSize = 8.sp, maxLines = 1)
                    Text(axisValue(max / 2), fontSize = 8.sp, maxLines = 1)
                    Text("0", fontSize = 8.sp, maxLines = 1)
                }
            }

            val scrollState = rememberScrollState()
            // 默认滚到最右，先看到最新日期
            LaunchedEffect(scrollState.maxValue) {
                scrollState.scrollTo(scrollState.maxValue)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
            ) {
                Canvas(
                    modifier = Modifier
                        .width(chartWidth)
                        .height(chartHeight),
                ) {
                    val top = 14.dp.toPx()
                    val baseline = size.height - 24.dp.toPx()
                    val step = size.width / values.size
                    val barWidth = (step * 0.55f)
                        .coerceAtLeast(2.dp.toPx())
                        .coerceAtMost(30.dp.toPx())

                    listOf(max, max / 2, 0.0).forEachIndexed { index, _ ->
                        val y = top + (baseline - top) * index / 2f
                        drawLine(
                            color = axisColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 0.5.dp.toPx(),
                        )
                    }
                    drawLine(
                        color = axisColor,
                        start = Offset(0f, top),
                        end = Offset(0f, baseline),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = axisColor,
                        start = Offset(0f, baseline),
                        end = Offset(size.width, baseline),
                        strokeWidth = 1.dp.toPx(),
                    )

                    values.forEachIndexed { index, (_, value) ->
                        val barHeight = (value / max * (baseline - top))
                            .toFloat()
                            .coerceAtLeast(1f)
                        val x = index * step + (step - barWidth) / 2
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, baseline - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                        if (values.size <= 5) {
                            val layout = measurer.measure(
                                AnnotatedString(axisValue(value)),
                                style = valueStyle,
                            )
                            drawText(
                                textLayoutResult = layout,
                                topLeft = Offset(
                                    x = (x + (barWidth - layout.size.width) / 2)
                                        .coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)),
                                    y = (baseline - barHeight - layout.size.height - 2.dp.toPx())
                                        .coerceAtLeast(0f),
                                ),
                            )
                        }
                    }
                }

                StatsXAxisLabels(
                    labels = values.map { labelFormat.format(Date(it.first)) },
                    width = chartWidth,
                )
            }
        }
    }
}

@Composable
private fun LineChartSimple(
    values: List<Pair<Long, Double>>,
    color: Color,
) {
    if (values.isEmpty()) {
        Text(
            text = "暂无数据",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val max = values.maxOf { it.second }.coerceAtLeast(1.0)
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val chartHeight = 160.dp
    val labelFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val yAxisWidth = 32.dp
        val chartWidth = maxOf(
            (maxWidth - yAxisWidth).coerceAtLeast(120.dp),
            (values.size * 42).dp,
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .width(yAxisWidth)
                    .height(chartHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(axisValue(max), fontSize = 8.sp, maxLines = 1)
                Text(axisValue(max / 2), fontSize = 8.sp, maxLines = 1)
                Text("0", fontSize = 8.sp, maxLines = 1)
            }

            val scrollState = rememberScrollState()
            // 默认滚到最右，先看到最新日期
            LaunchedEffect(scrollState.maxValue) {
                scrollState.scrollTo(scrollState.maxValue)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
            ) {
                Canvas(
                    modifier = Modifier
                        .width(chartWidth)
                        .height(chartHeight),
                ) {
                    val top = 14.dp.toPx()
                    val baseline = size.height - 24.dp.toPx()
                    val step = size.width / values.size

                    listOf(max, max / 2, 0.0).forEachIndexed { index, _ ->
                        val y = top + (baseline - top) * index / 2f
                        drawLine(
                            color = axisColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 0.5.dp.toPx(),
                        )
                    }
                    drawLine(
                        color = axisColor,
                        start = Offset(0f, top),
                        end = Offset(0f, baseline),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = axisColor,
                        start = Offset(0f, baseline),
                        end = Offset(size.width, baseline),
                        strokeWidth = 1.dp.toPx(),
                    )

                    val points = values.mapIndexed { index, (_, value) ->
                        Offset(
                            x = step * (index + 0.5f),
                            y = baseline - (value / max * (baseline - top)).toFloat(),
                        )
                    }
                    if (points.size > 1) {
                        val path = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    points.forEach {
                        drawCircle(color = color, radius = 3.dp.toPx(), center = it)
                    }
                }

                StatsXAxisLabels(
                    labels = values.map { labelFormat.format(Date(it.first)) },
                    width = chartWidth,
                )
            }
        }
    }
}

@Composable
private fun RankingRow(
    rank: Int,
    usage: String = "",
    entry: LedgerEntry,
    accent: Color,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                modifier = Modifier.width(22.dp),
            )
            Box(
                modifier = Modifier.size(28.dp).background(accent.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                CategoryIcon(
                    name = entry.category,
                    selected = true,
                    usage = usage,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.category,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
                Text(
                    text = entry.detail.ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (entry.direction == "支出") "-" else "") + money(entry.amount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                )
                Text(
                    text = dateTimeLabel(entry.date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showDivider) {
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/** 二级页：分类明细 / 全部排行 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerRankingScreen(
    title: String,
    total: Double,
    entries: List<LedgerEntry>,
    accent: Color,
    onDismiss: () -> Unit,
    onEdit: (LedgerEntry) -> Unit,
) {
    var sortMode by remember { mutableIntStateOf(0) }

    // 0 = 按金额（默认排第一），1 = 按时间
    val sorted = if (sortMode == 0) {
        entries.sortedByDescending { it.amount }
    } else {
        entries.sortedByDescending { it.date }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.padding(start = 4.dp, top = 8.dp)) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronLeft,
                            contentDescription = "返回",
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "¥${money(total)}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = accent,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    textAlign = TextAlign.Center,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Start,
                ) {
                    listOf("按金额", "按时间").forEachIndexed { index, label ->
                        val selected = sortMode == index
                        Surface(
                            onClick = { sortMode = index },
                            color = if (selected) {
                                accent.copy(alpha = 0.15f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    items(sorted, key = { it.id }) { entry ->
                        GroupCard(modifier = Modifier.padding(vertical = 4.dp)) {
                            RankingRow(
                                rank = sorted.indexOf(entry) + 1,
                                entry = entry,
                                accent = accent,
                                showDivider = false,
                                onClick = { onEdit(entry) },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}
