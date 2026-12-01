package com.fengfeng.notebook.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.fengfeng.notebook.R

/** 鱼种图标。没有素材时使用底部菜单的钓鱼图标。 */
@DrawableRes
fun fishIconRes(
    name: String,
    selected: Boolean = false,
    iconKey: String = "",
): Int {
    val key = iconKey.ifBlank { name }
    return when (key) {
        "鲤鱼" -> if (selected) R.drawable.ic_fish_00_on else R.drawable.ic_fish_00_off
        "青鱼" -> if (selected) R.drawable.ic_fish_01_on else R.drawable.ic_fish_01_off
        "草鱼" -> if (selected) R.drawable.ic_fish_02_on else R.drawable.ic_fish_02_off
        "鲫鱼" -> if (selected) R.drawable.ic_fish_03_on else R.drawable.ic_fish_03_off
        "鲢鱼" -> if (selected) R.drawable.ic_fish_04_on else R.drawable.ic_fish_04_off
        "翘嘴" -> if (selected) R.drawable.ic_fish_05_on else R.drawable.ic_fish_05_off
        "鲈鱼" -> if (selected) R.drawable.ic_fish_06_on else R.drawable.ic_fish_06_off
        "鳊鱼" -> if (selected) R.drawable.ic_fish_07_on else R.drawable.ic_fish_07_off
        "鳙鱼" -> if (selected) R.drawable.ic_fish_08_on else R.drawable.ic_fish_08_off
        "鳜鱼" -> if (selected) R.drawable.ic_fish_09_on else R.drawable.ic_fish_09_off
        "黄颡鱼" -> if (selected) R.drawable.ic_fish_10_on else R.drawable.ic_fish_10_off
        "黑鱼" -> if (selected) R.drawable.ic_fish_11_on else R.drawable.ic_fish_11_off
        else -> if (selected) R.drawable.ic_menu_fishing_on else R.drawable.ic_menu_fishing_off
    }
}

/** 可选鱼种图标名称（按云表排序号，没有素材的使用默认图标） */
val FISH_ICON_NAMES: List<String> = listOf(
    "默认",
    "鲤鱼",
    "青鱼",
    "草鱼",
    "鲫鱼",
    "鲢鱼",
    "翘嘴",
    "鲈鱼",
    "鳊鱼",
    "鳙鱼",
    "鳜鱼",
    "黄颡鱼",
    "黑鱼",
)

/** 直接绘制鱼种图标，保留 PNG 原色 */
@Composable
fun FishIcon(
    name: String = "",
    selected: Boolean = false,
    iconKey: String = "",
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(fishIconRes(name, selected, iconKey)),
        contentDescription = null,
        modifier = modifier,
        tint = Color.Unspecified,
    )
}
