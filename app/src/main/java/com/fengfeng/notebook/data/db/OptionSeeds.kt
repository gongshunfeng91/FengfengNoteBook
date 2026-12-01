package com.fengfeng.notebook.data.db

/**
 * 选项预置项。名称和顺序与当前飞书三张选项表一致。
 */
object OptionSeeds {

    /** 记账分类：严格按飞书表「排序号」排列，同名分类按类型区分 */
    val LEDGER_CATEGORY_ROWS: List<Triple<String, String, Int>> = listOf(
        Triple("餐饮", "支出", 1),
        Triple("买菜", "支出", 2),
        Triple("垂钓", "支出", 3),
        Triple("交通", "支出", 4),
        Triple("生活缴费", "支出", 5),
        Triple("购物", "支出", 6),
        Triple("工作", "支出", 7),
        Triple("水果", "支出", 8),
        Triple("育儿", "支出", 9),
        Triple("人情往来", "支出", 10),
        Triple("娱乐", "支出", 11),
        Triple("旅行", "支出", 12),
        Triple("还款", "支出", 13),
        Triple("医疗", "支出", 14),
        Triple("服务", "支出", 15),
        Triple("宠物", "支出", 16),
        Triple("转账", "支出", 17),
        Triple("保险", "支出", 18),
        Triple("服饰", "支出", 19),
        Triple("发红包", "支出", 20),
        Triple("公益", "支出", 21),
        Triple("教育", "支出", 22),
        Triple("退还", "支出", 23),
        Triple("亲属卡", "支出", 24),
        Triple("运动", "支出", 25),
        Triple("其他", "支出", 26),
        Triple("工资", "入账", 27),
        Triple("奖金", "入账", 28),
        Triple("收转账", "入账", 29),
        Triple("收红包", "入账", 30),
        Triple("退款", "入账", 31),
        Triple("商家转账", "入账", 32),
        Triple("生意", "入账", 33),
        Triple("还款", "入账", 34),
        Triple("人情往来", "入账", 35),
        Triple("其他", "入账", 36),
        Triple("转媳妇", "不计入收支", 37),
        Triple("转老公", "不计入收支", 38),
        Triple("借还款", "不计入收支", 39),
        Triple("理财", "不计入收支", 40),
        Triple("其他", "不计入收支", 41),
    )

    val LEDGER_CATEGORIES: List<String> = LEDGER_CATEGORY_ROWS.map { it.first }.distinct()

    val EXERCISE_TYPES = listOf(
        "跑步", "跳绳", "动感单车", "健走", "骑行", "游泳", "力量", "球类", "其他",
    )

    val FISH_SPECIES = listOf(
        "鲤鱼", "青鱼", "草鱼", "土凤", "鲫鱼", "小鱼", "三角峰", "大口鲶",
        "钳鱼", "船丁鱼", "白条", "麻杆", "太阳鱼", "螃蟹", "泥鳅", "裸斑",
        "鲶鱼", "黄辣丁", "川丁鱼", "茶鲤", "串子", "鲢鱼", "白鲢", "金鱼",
        "桃花", "其他", "空军", "翘嘴", "鲈鱼", "鳊鱼", "鳙鱼", "鳜鱼",
        "黄颡鱼", "黑鱼",
    )

    /** 选项类型 → 预置项 */
    val presets: Map<String, List<String>> = mapOf(
        OptionKind.LEDGER_CATEGORY to LEDGER_CATEGORIES,
        OptionKind.EXERCISE_TYPE to EXERCISE_TYPES,
        OptionKind.FISH_SPECIES to FISH_SPECIES,
    )

    /** 旧数据别名统一到当前口径 */
    fun normalizeUsage(value: String): String = when (value.trim()) {
        "通用", "不计入" -> "不计入收支"
        "收入" -> "入账"
        else -> value.trim()
    }

    /** 分类归属：优先按当前云表行，新增分类才按名称猜 */
    fun defaultUsage(name: String): String =
        LEDGER_CATEGORY_ROWS.firstOrNull { it.first == name.trim() }?.second
            ?: guessUsage(name)

    fun isPreset(kind: String, name: String, usageType: String = ""): Boolean = when (kind) {
        OptionKind.LEDGER_CATEGORY -> LEDGER_CATEGORY_ROWS.any {
            it.first == name.trim() && (usageType.isBlank() || it.second == usageType)
        }
        OptionKind.EXERCISE_TYPE -> EXERCISE_TYPES.contains(name.trim())
        OptionKind.FISH_SPECIES -> FISH_SPECIES.contains(name.trim())
        else -> false
    }

    fun sortOrderOf(kind: String, name: String, usageType: String = ""): Int = when (kind) {
        OptionKind.LEDGER_CATEGORY -> LEDGER_CATEGORY_ROWS.firstOrNull {
            it.first == name.trim() && (usageType.isBlank() || it.second == usageType)
        }?.third ?: 0
        OptionKind.EXERCISE_TYPE -> EXERCISE_TYPES.indexOf(name.trim()) + 1
        OptionKind.FISH_SPECIES -> FISH_SPECIES.indexOf(name.trim()) + 1
        else -> 0
    }

    private fun guessUsage(name: String): String = when {
        name.contains("工资") || name.contains("奖金") || name.contains("收入") ||
            name.contains("利息") || name.contains("分红") || name.contains("红包收") ||
            name.contains("退款") || name.contains("报销") -> "入账"

        name.contains("转账") || name.contains("还款") || name.contains("借") ||
            name.contains("不计入") || name.contains("其他") -> "不计入收支"

        else -> "支出"
    }

    /** 固定单选值（不走选项表，写入前回写到对应字段的 options） */
    val FIXED = mapOf(
        "收支" to listOf("支出", "收入", "不计入"),
        "支付方式" to listOf("微信", "支付宝", "抖音", "云闪付", "银行卡", "现金", "其他"),
        "方向" to listOf("送出", "收到"),
        "生日类型" to listOf(BirthdayEntry.SOLAR, BirthdayEntry.LUNAR),
        "是否已更新" to listOf(BirthdayEntry.YES, BirthdayEntry.NO),
    )
}
