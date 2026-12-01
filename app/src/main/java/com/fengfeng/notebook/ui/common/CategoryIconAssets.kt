package com.fengfeng.notebook.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.fengfeng.notebook.R

/**
 * 分类图标（按支出 / 入账 / 不计入收支分组）。
 * 没有对应素材、或用户新增的分类统一使用「其他」图标。
 */
@DrawableRes
fun categoryIconRes(
    name: String,
    selected: Boolean = false,
    usage: String = "",
    iconKey: String = "",
): Int {
    val effectiveName = iconKey.ifBlank { name }
    val group = when (usage) {
        "入账", "收入" -> "入账"
        "不计入", "不计入收支", "通用" -> "不计入收支"
        else -> "支出"
    }
    return when ("$group|$effectiveName") {
        "支出|餐饮" -> if (selected) R.drawable.ic_g0_0001_on else R.drawable.ic_g0_0001_off
        "支出|买菜" -> if (selected) R.drawable.ic_g0_0002_on else R.drawable.ic_g0_0002_off
        "支出|垂钓" -> if (selected) R.drawable.ic_g0_0003_on else R.drawable.ic_g0_0003_off
        "支出|交通" -> if (selected) R.drawable.ic_g0_0004_on else R.drawable.ic_g0_0004_off
        "支出|生活缴费" -> if (selected) R.drawable.ic_g0_0005_on else R.drawable.ic_g0_0005_off
        "支出|购物" -> if (selected) R.drawable.ic_g0_0006_on else R.drawable.ic_g0_0006_off
        "支出|工作" -> if (selected) R.drawable.ic_g0_0007_on else R.drawable.ic_g0_0007_off
        "支出|水果" -> if (selected) R.drawable.ic_g0_0008_on else R.drawable.ic_g0_0008_off
        "支出|育儿" -> if (selected) R.drawable.ic_g0_0009_on else R.drawable.ic_g0_0009_off
        "支出|人情往来" -> if (selected) R.drawable.ic_g0_0010_on else R.drawable.ic_g0_0010_off
        "支出|娱乐" -> if (selected) R.drawable.ic_g0_0011_on else R.drawable.ic_g0_0011_off
        "支出|旅行" -> if (selected) R.drawable.ic_g0_0012_on else R.drawable.ic_g0_0012_off
        "支出|还款" -> if (selected) R.drawable.ic_g0_0013_on else R.drawable.ic_g0_0013_off
        "支出|医疗" -> if (selected) R.drawable.ic_g0_0014_on else R.drawable.ic_g0_0014_off
        "支出|服务" -> if (selected) R.drawable.ic_g0_0015_on else R.drawable.ic_g0_0015_off
        "支出|宠物" -> if (selected) R.drawable.ic_g0_0016_on else R.drawable.ic_g0_0016_off
        "支出|转账" -> if (selected) R.drawable.ic_g0_0017_on else R.drawable.ic_g0_0017_off
        "支出|保险" -> if (selected) R.drawable.ic_g0_0018_on else R.drawable.ic_g0_0018_off
        "支出|服饰" -> if (selected) R.drawable.ic_g0_0019_on else R.drawable.ic_g0_0019_off
        "支出|发红包" -> if (selected) R.drawable.ic_g0_0020_on else R.drawable.ic_g0_0020_off
        "支出|公益" -> if (selected) R.drawable.ic_g0_0021_on else R.drawable.ic_g0_0021_off
        "支出|教育" -> if (selected) R.drawable.ic_g0_0022_on else R.drawable.ic_g0_0022_off
        "支出|退还" -> if (selected) R.drawable.ic_g0_0023_on else R.drawable.ic_g0_0023_off
        "支出|亲属卡" -> if (selected) R.drawable.ic_g0_0024_on else R.drawable.ic_g0_0024_off
        "支出|运动" -> if (selected) R.drawable.ic_g0_0025_on else R.drawable.ic_g0_0025_off
        "支出|其他" -> if (selected) R.drawable.ic_g0_0026_on else R.drawable.ic_g0_0026_off
        "入账|工资" -> if (selected) R.drawable.ic_g1_0027_on else R.drawable.ic_g1_0027_off
        "入账|奖金" -> if (selected) R.drawable.ic_g1_0028_on else R.drawable.ic_g1_0028_off
        "入账|收转账" -> if (selected) R.drawable.ic_g1_0029_on else R.drawable.ic_g1_0029_off
        "入账|收红包" -> if (selected) R.drawable.ic_g1_0030_on else R.drawable.ic_g1_0030_off
        "入账|退款" -> if (selected) R.drawable.ic_g1_0031_on else R.drawable.ic_g1_0031_off
        "入账|商家转账" -> if (selected) R.drawable.ic_g1_0032_on else R.drawable.ic_g1_0032_off
        "入账|生意" -> if (selected) R.drawable.ic_g1_0033_on else R.drawable.ic_g1_0033_off
        "入账|还款" -> if (selected) R.drawable.ic_g1_0034_on else R.drawable.ic_g1_0034_off
        "入账|人情往来" -> if (selected) R.drawable.ic_g1_0035_on else R.drawable.ic_g1_0035_off
        "入账|其他" -> if (selected) R.drawable.ic_g1_0036_on else R.drawable.ic_g1_0036_off
        "不计入收支|转媳妇" -> if (selected) R.drawable.ic_g2_0037_on else R.drawable.ic_g2_0037_off
        "不计入收支|转老公" -> if (selected) R.drawable.ic_g2_0038_on else R.drawable.ic_g2_0038_off
        "不计入收支|借还款" -> if (selected) R.drawable.ic_g2_0039_on else R.drawable.ic_g2_0039_off
        "不计入收支|理财" -> if (selected) R.drawable.ic_g2_0040_on else R.drawable.ic_g2_0040_off
        "不计入收支|其他" -> if (selected) R.drawable.ic_g2_0041_on else R.drawable.ic_g2_0041_off
        else -> if (selected) R.drawable.ic_cat_other_on else R.drawable.ic_cat_other_off
    }
}

/** 直接绘制分类图标；tint 传 Color.Unspecified 保留 PNG 原色 */
@Composable
fun CategoryIcon(
    name: String,
    selected: Boolean = false,
    usage: String = "",
    iconKey: String = "",
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    Icon(
        painter = painterResource(categoryIconRes(name, selected, usage, iconKey)),
        contentDescription = null,
        modifier = modifier,
        tint = tint,
    )
}

/** 图标候选顺序：云表排序号优先，新增图标排在后面 */
val CATEGORY_ICON_CANDIDATES = mapOf(
    "支出" to listOf("餐饮", "买菜", "垂钓", "交通", "生活缴费", "购物", "工作", "水果", "育儿", "人情往来", "娱乐", "旅行", "还款", "医疗", "服务", "宠物", "转账", "保险", "服饰", "发红包", "公益", "教育", "退还", "亲属卡", "运动", "其他"),
    "入账" to listOf("工资", "奖金", "收转账", "收红包", "退款", "商家转账", "生意", "还款", "人情往来", "其他"),
    "不计入收支" to listOf("转媳妇", "转老公", "借还款", "理财", "其他"),
)
