package com.fengfeng.notebook.data

/**
 * 一个模块对应飞书多维表格里的一张表：5 张业务表 + 3 张选项表。
 *
 * `key` 只用于日志/调试，不参与同步；表 ID 由用户在向导里填写。
 * `option = true` 表示这是选项表（只有「序号/名称/排序号」三列，不加技术字段）。
 */
enum class NoteTable(
    val label: String,
    val key: String,
    val option: Boolean = false,
) {
    LEDGER("记账", "ledger"),
    EXERCISE("运动", "exercise"),
    SOCIAL("人情", "social_gift"),
    BIRTHDAY("生日", "birthday"),
    FISHING("钓鱼", "fish"),

    LEDGER_CATEGORY("记账分类", "ledger_category", option = true),
    EXERCISE_TYPE("运动类型", "exercise_type", option = true),
    FISH_SPECIES("鱼的种类", "fish_species", option = true),
    ;

    /** 配置串 / config.json 里的字段名 */
    val configKey: String
        get() = when (this) {
            LEDGER -> "ledger_table_id"
            EXERCISE -> "exercise_table_id"
            SOCIAL -> "social_gift_table_id"
            BIRTHDAY -> "birthday_table_id"
            FISHING -> "fish_table_id"
            LEDGER_CATEGORY -> "ledger_category_table_id"
            EXERCISE_TYPE -> "exercise_type_table_id"
            FISH_SPECIES -> "fish_species_table_id"
        }

    companion object {
        /** 有「唯一ID / 更新时间」技术字段、参与双向合并的 5 张表 */
        val business: List<NoteTable> = entries.filter { !it.option }

        /** 只有「序号 / 名称 / 排序号」、按名称匹配合并的 3 张表 */
        val options: List<NoteTable> = entries.filter { it.option }
    }
}
