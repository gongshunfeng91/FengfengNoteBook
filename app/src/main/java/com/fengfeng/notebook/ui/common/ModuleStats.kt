package com.fengfeng.notebook.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengfeng.notebook.ui.theme.HeaderGreen

/** 四个模块共用的「明细/统计」绿色头部 */
@Composable
fun ModuleHeader(
    title: String,
    summary: String,
    tab: Int,
    onTabChange: (Int) -> Unit,
    monthLabel: String = "",
    onMonthClick: (() -> Unit)? = null,
    headerColor: Color = HeaderGreen,
    filterLabel: String? = null,
    onFilterClick: (() -> Unit)? = null,
    showFilter: Boolean = false,
    summaryContent: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerColor),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showFilter && filterLabel != null && onFilterClick != null) {
                Surface(
                    onClick = onFilterClick,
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
                            text = filterLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.Apps,
                            contentDescription = "筛选类型",
                            modifier = Modifier.size(18.dp),
                            tint = Color.White,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
            }

            if (onMonthClick != null) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onMonthClick() },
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
        }

        if (summaryContent != null || summary.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (summaryContent != null) {
                    summaryContent()
                } else {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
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

/** 通用环形图：只画环，排行在下面单独列 */
@Composable
fun StatsDonutChart(
    data: List<Pair<String, Double>>,
    accent: Color,
    centerText: String,
) {
    val total = data.sumOf { it.second }
    val palette = listOf(
        accent,
        accent.copy(alpha = 0.78f),
        accent.copy(alpha = 0.58f),
        accent.copy(alpha = 0.42f),
        accent.copy(alpha = 0.28f),
        Color(0xFFD9DEE5),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(150.dp)) {
            val stroke = 20.dp.toPx()
            val radius = 55.dp.toPx()
            val topLeft = Offset(center.x - radius, center.y - radius)
            val size = Size(radius * 2, radius * 2)
            var start = -90f

            if (total <= 0) {
                drawArc(
                    color = Color(0xFFE5E7EB),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = size,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
            } else {
                data.take(6).forEachIndexed { index, (_, value) ->
                    val sweep = (value / total * 360).toFloat()
                    drawArc(
                        color = palette[index % palette.size],
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = size,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                    )
                    start += sweep
                }
            }
        }
        Text(
            text = centerText,
            style = if (centerText.length > 8) {
                MaterialTheme.typography.labelSmall
            } else {
                MaterialTheme.typography.titleSmall
            },
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(88.dp),
        )
    }
}

/**
 * 图表 X 轴标签行。
 *
 * [rotate] 为 true 时标签逆时针转 45°（自左下往右上）并缩小字号，
 * 避免 “2026-01-01” 这类长日期挤在一起。
 *
 * 用 Canvas 自己量文字、自己画，不走 Text 的宽度约束，
 * 否则标签会被三四十 dp 的槽位宽度截断甚至看不见。
 */
@Composable
fun StatsXAxisLabels(
    labels: List<String>,
    width: Dp,
    rotate: Boolean = true,
) {
    if (labels.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = if (rotate) 9.sp else 13.sp,
        lineHeight = if (rotate) 12.sp else 18.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Canvas(
        modifier = Modifier
            .width(width)
            .height(if (rotate) 48.dp else 18.dp),
    ) {
        val slot = size.width / labels.size
        labels.forEachIndexed { index, text ->
            val layout = measurer.measure(
                text = AnnotatedString(text),
                style = textStyle,
                maxLines = 1,
                softWrap = false,
            )
            if (rotate) {
                val cx = slot * (index + 0.5f)
                val cy = size.height / 2f
                rotate(degrees = -45f, pivot = Offset(cx, cy)) {
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(
                            cx - layout.size.width / 2f,
                            cy - layout.size.height / 2f,
                        ),
                    )
                }
            } else {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(
                        slot * index + (slot - layout.size.width) / 2f,
                        (size.height - layout.size.height) / 2f,
                    ),
                )
            }
        }
    }
}

/** 通用柱状图：带 X/Y 轴；柱数超过 5 时不显示柱顶数值 */
@Composable
fun StatsBarChart(
    values: List<Double>,
    accent: Color,
    label: (Int) -> String,
    valueText: (Double) -> String,
    showValuesAlways: Boolean = false,
    rotateLabels: Boolean = true,
) {
    if (values.isEmpty()) {
        Text(
            text = "暂无数据",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        return
    }

    val maxValue = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val measurer = rememberTextMeasurer()
    val valueStyle = TextStyle(fontSize = 9.sp, color = accent)
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val showBarValue = showValuesAlways || values.size <= 5
    val chartHeight = 150.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val yAxisWidth = 38.dp
        val chartWidth = maxOf(
            (maxWidth - yAxisWidth).coerceAtLeast(120.dp),
            (values.size * 34).dp,
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .width(yAxisWidth)
                    .height(chartHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("${maxValue.toInt()}", style = MaterialTheme.typography.labelSmall)
                Text("${(maxValue / 2).toInt()}", style = MaterialTheme.typography.labelSmall)
                Text("0", style = MaterialTheme.typography.labelSmall)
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
                        .coerceAtMost(28.dp.toPx())
                        .coerceAtLeast(2.dp.toPx())

                    listOf(maxValue, maxValue / 2, 0.0).forEachIndexed { index, tick ->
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

                    values.forEachIndexed { index, value ->
                        val h = (value / maxValue * (baseline - top))
                            .toFloat()
                            .coerceAtLeast(1f)
                        val x = index * step + (step - barWidth) / 2
                        drawRect(
                            color = if (index == values.lastIndex) {
                                accent
                            } else {
                                accent.copy(alpha = 0.65f)
                            },
                            topLeft = Offset(x, baseline - h),
                            size = Size(barWidth, h),
                        )
                        if (showBarValue) {
                            val text = measurer.measure(
                                AnnotatedString(valueText(value)),
                                style = valueStyle,
                            )
                            drawText(
                                textLayoutResult = text,
                                topLeft = Offset(
                                    x = (x + (barWidth - text.size.width) / 2)
                                        .coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f)),
                                    y = (baseline - h - text.size.height - 2.dp.toPx())
                                        .coerceAtLeast(0f),
                                ),
                            )
                        }
                    }
                }

                StatsXAxisLabels(
                    labels = List(values.size) { label(it) },
                    width = chartWidth,
                    rotate = rotateLabels,
                )
            }
        }
    }
}

/** 通用折线图：带 X/Y 轴，点位上方显示数值 */
@Composable
fun StatsLineChart(
    values: List<Pair<Long, Double>>,
    accent: Color,
    label: (Int) -> String,
    valueText: (Double) -> String,
    rotateLabels: Boolean = true,
) {
    if (values.isEmpty()) {
        Text(
            text = "暂无数据",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        return
    }

    val maxValue = values.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
    val measurer = rememberTextMeasurer()
    val valueStyle = TextStyle(fontSize = 8.sp, color = accent)
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val chartHeight = 160.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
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
                Text(valueText(maxValue), fontSize = 8.sp, maxLines = 1)
                Text(valueText(maxValue / 2), fontSize = 8.sp, maxLines = 1)
                Text(valueText(0.0), fontSize = 8.sp, maxLines = 1)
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

                    listOf(maxValue, maxValue / 2, 0.0).forEachIndexed { index, _ ->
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
                            y = baseline - (value / maxValue * (baseline - top)).toFloat(),
                        )
                    }
                    if (points.size > 1) {
                        val path = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(path = path, color = accent, style = Stroke(width = 2.dp.toPx()))
                    }
                    points.forEach { point ->
                        drawCircle(color = accent, radius = 3.dp.toPx(), center = point)
                    }
                    values.forEachIndexed { index, (_, value) ->
                        val text = measurer.measure(AnnotatedString(valueText(value)), style = valueStyle)
                        val point = points[index]
                        drawText(
                            textLayoutResult = text,
                            topLeft = Offset(
                                x = (point.x - text.size.width / 2)
                                    .coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f)),
                                y = (point.y - text.size.height - 6.dp.toPx()).coerceAtLeast(0f),
                            ),
                        )
                    }
                }

                StatsXAxisLabels(
                    labels = List(values.size) { label(it) },
                    width = chartWidth,
                    rotate = rotateLabels,
                )
            }
        }
    }
}

/** 通用排行行 */
@Composable
fun StatsRankRow(
    name: String,
    value: String,
    ratio: Float,
    accent: Color,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    Column(modifier = rowModifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio.coerceIn(0.02f, 1f))
                        .height(8.dp)
                        .background(accent, CircleShape),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = accent,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/** 通用统计空态 */
fun LazyListScope.statsEmpty(text: String = "本月还没有记录") {
    item(key = "stats_empty") {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            textAlign = TextAlign.Center,
        )
    }
}

/** 通用统计块容器 */
@Composable
fun StatsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        Column { content() }
    }
}
