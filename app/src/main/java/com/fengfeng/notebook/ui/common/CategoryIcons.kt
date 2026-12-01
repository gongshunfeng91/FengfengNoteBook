package com.fengfeng.notebook.ui.common

import androidx.compose.material.icons.Icons
import com.fengfeng.notebook.data.db.OptionSeeds
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.fengfeng.notebook.R
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 分类 → 图标。
 *
 * 没匹配到的分类统一用「记账本」图标（`MenuBook`），保证每行都有图标，
 * 不会出现空位或 emoji。
 */
fun categoryIcon(name: String): ImageVector {
    val key = name.trim()
    return when {
        key.contains("餐") || key.contains("饭") || key.contains("早") ||
            key.contains("午") || key.contains("晚") || key.contains("夜宵") -> Icons.Outlined.Restaurant

        key.contains("菜") || key.contains("水果") || key.contains("超市") ||
            key.contains("购物") || key.contains("日用") -> Icons.Outlined.ShoppingCart

        key.contains("交通") || key.contains("地铁") || key.contains("公交") ||
            key.contains("打车") || key.contains("车") || key.contains("油") -> Icons.Outlined.DirectionsBus

        key.contains("房") || key.contains("租") || key.contains("水") ||
            key.contains("电") || key.contains("物业") || key.contains("家") -> Icons.Outlined.Home

        key.contains("医") || key.contains("药") || key.contains("保健") -> Icons.Outlined.LocalHospital

        key.contains("学") || key.contains("书") || key.contains("教育") -> Icons.Outlined.School

        key.contains("娱乐") || key.contains("游戏") || key.contains("电影") -> Icons.Outlined.SportsEsports

        key.contains("宠物") || key.contains("猫") || key.contains("狗") -> Icons.Outlined.Pets

        key.contains("礼") || key.contains("人情") || key.contains("红包") -> Icons.Outlined.CardGiftcard

        key.contains("旅") || key.contains("机") || key.contains("酒店") -> Icons.Outlined.Flight

        key.contains("通讯") || key.contains("话费") || key.contains("手机") -> Icons.Outlined.PhoneAndroid

        key.contains("衣") || key.contains("服") || key.contains("鞋") -> Icons.Outlined.Checkroom

        key.contains("理发") || key.contains("美容") -> Icons.Outlined.ContentCut

        key.contains("洗衣") || key.contains("清洁") -> Icons.Outlined.LocalLaundryService

        key.contains("工资") || key.contains("奖金") || key.contains("收入") -> Icons.Outlined.Payments

        key.contains("运动") || key.contains("健身") -> Icons.Outlined.FitnessCenter

        key.contains("其他") || key.contains("杂") -> Icons.Outlined.Receipt

        else -> Icons.Outlined.MenuBook
    }
}

/** 默认分类图标：记账本 */
val DefaultCategoryIcon: ImageVector = Icons.Outlined.MenuBook

/** 支付方式品牌色 */
fun paymentColor(name: String): Color = when {
    name.contains("微信") -> Color(0xFF07C160)
    name.contains("支付宝") -> Color(0xFF1677FF)
    name.contains("抖音") -> Color(0xFFFE2C55)
    name.contains("云闪付") -> Color(0xFFE60012)
    name.contains("银行卡") || name.contains("卡") -> Color(0xFF1F2937)
    name.contains("现金") -> Color(0xFFE6A23C)
    else -> Color(0xFF6B7280)
}

/**
 * 支付方式图标：微信 / 支付宝用官方标志（矢量导入），其余用 Material 图标。
 * 单色 path 会被 tint 着色，所以选中态可以直接反白。
 */
@Composable
fun PaymentLogo(name: String, tint: Color, modifier: Modifier = Modifier) {
    when {
        name.contains("微信") -> Icon(
            painter = painterResource(R.drawable.ic_payment_wechat),
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )

        name.contains("支付宝") -> Icon(
            painter = painterResource(R.drawable.ic_payment_alipay),
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )

        name.contains("抖音") -> Icon(
            painter = painterResource(R.drawable.ic_payment_douyin),
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )

        else -> Icon(
            imageVector = paymentIcon(name),
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )
    }
}

/** 支付方式图标（非品牌项） */
fun paymentIcon(name: String): ImageVector = when {
    name.contains("微信") -> Icons.Outlined.ChatBubbleOutline
    name.contains("支付宝") -> Icons.Outlined.AccountBalanceWallet
    name.contains("银行卡") || name.contains("卡") -> Icons.Outlined.CreditCard
    name.contains("现金") -> Icons.Outlined.Payments
    name.contains("云闪付") -> Icons.Outlined.Nfc
    else -> Icons.Outlined.MoreHoriz
}

/** 分类的三种归属：支出 / 入账 / 通用 */
const val USAGE_EXPENSE = "支出"
const val USAGE_INCOME = "入账"
const val USAGE_BOTH = "不计入收支"

/**
 * 分类归属。选项表暂时没有「类型」列，先按名称规则判断；
 * 以后给选项表加一列「类型」后，这里改为读字段即可。
 */
fun categoryUsage(name: String): String = when (
    OptionSeeds.defaultUsage(name)
) {
    "入账" -> USAGE_INCOME
    "不计入收支" -> USAGE_BOTH
    else -> USAGE_EXPENSE
}
