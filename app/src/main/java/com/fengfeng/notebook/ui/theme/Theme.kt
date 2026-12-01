package com.fengfeng.notebook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 设计系统（iOS 极简工具风，参考 Linear / Apple Health）
 *
 * 颜色：
 *   主色 #2563EB · 背景 #F7F8FA · 卡片 #FFFFFF
 *   文字主色 #111827 · 次色 #6B7280 · 分隔线 #E5E7EB
 * 字号：22 / 17 / 15 / 13，四级别再细分
 * 间距：4 / 8 / 12 / 16 / 24 / 32，页面左右边距 16
 * 圆角：卡片 12 · 按钮 10 · 输入框 10
 */
/** 微信记账簿同款绿 */
val BrandBlue = Color(0xFF07C160)
val BrandBlueDark = Color(0xFF059A4C)

/** 头部绿色区（比主色浅一档） */
val HeaderGreen = Color(0xFF3EB575)

val InkPrimary = Color(0xFF111827)
val InkSecondary = Color(0xFF6B7280)
val LineColor = Color(0xFFEDEFF2)
val PageBackground = Color(0xFFF7F8FA)

/** 状态色（语义固定，不随主色变） */
val StatusSynced = Color(0xFF07C160)
val StatusSyncing = Color(0xFF3EB575)
val StatusPending = Color(0xFF9CA3AF)
val StatusFailed = Color(0xFFDC2626)

/**
 * 金额语义色：
 * 支出 #63B37B（柔绿）· 入账 #F0B73C（琥珀）· 不计入收支 #7888AA（灰蓝）
 */
val AmountExpense = Color(0xFF63B37B)
val AmountIncome = Color(0xFFF0B73C)
val AmountNeutral = Color(0xFF7888AA)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EFFE),
    onPrimaryContainer = BrandBlueDark,
    secondary = InkPrimary,
    onSecondary = Color.White,
    background = PageBackground,
    onBackground = InkPrimary,
    surface = Color.White,
    onSurface = InkPrimary,
    surfaceVariant = PageBackground,
    onSurfaceVariant = InkSecondary,
    outline = LineColor,
    outlineVariant = LineColor,
    error = StatusFailed,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6B9BF5),
    onPrimary = Color(0xFF0B1B3A),
    primaryContainer = Color(0xFF1D4ED8),
    onPrimaryContainer = Color(0xFFE8EFFE),
    secondary = Color(0xFFE5E7EB),
    onSecondary = Color(0xFF0B1B3A),
    background = Color(0xFF0F1115),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF181B21),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF22262E),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF2E3338),
    outlineVariant = Color(0xFF2E3338),
    error = Color(0xFFF87171),
)

/** 只有四档字号：22 大标题 / 17 标题 / 15 正文 / 13 辅助 */
private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
)

@Composable
fun FengfengTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
