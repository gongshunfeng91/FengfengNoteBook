package com.fengfeng.notebook.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.fengfeng.notebook.R

/** 运动类型图标；未匹配的类型使用「其他」。 */
@DrawableRes
fun sportIconRes(name: String, selected: Boolean = false): Int = when (name.trim()) {
    "跑步" -> if (selected) R.drawable.ic_sport_00_on else R.drawable.ic_sport_00_off
    "跳绳" -> if (selected) R.drawable.ic_sport_01_on else R.drawable.ic_sport_01_off
    "动感单车" -> if (selected) R.drawable.ic_sport_02_on else R.drawable.ic_sport_02_off
    "健走" -> if (selected) R.drawable.ic_sport_03_on else R.drawable.ic_sport_03_off
    "骑行" -> if (selected) R.drawable.ic_sport_04_on else R.drawable.ic_sport_04_off
    "游泳" -> if (selected) R.drawable.ic_sport_05_on else R.drawable.ic_sport_05_off
    "力量" -> if (selected) R.drawable.ic_sport_06_on else R.drawable.ic_sport_06_off
    "球类" -> if (selected) R.drawable.ic_sport_07_on else R.drawable.ic_sport_07_off
    "其他" -> if (selected) R.drawable.ic_sport_08_on else R.drawable.ic_sport_08_off
    else -> if (selected) R.drawable.ic_sport_08_on else R.drawable.ic_sport_08_off
}

/** 可选的运动类型图标名称（按云表排序号） */
val SPORT_ICON_NAMES: List<String> = listOf(
    "跑步",
    "跳绳",
    "动感单车",
    "健走",
    "骑行",
    "游泳",
    "力量",
    "球类",
    "其他",
)

/** 直接绘制运动类型图标，保留 PNG 原色 */
@Composable
fun SportIcon(
    name: String,
    selected: Boolean = false,
    iconKey: String = "",
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(sportIconRes(iconKey.ifBlank { name }, selected)),
        contentDescription = null,
        modifier = modifier,
        tint = Color.Unspecified,
    )
}
