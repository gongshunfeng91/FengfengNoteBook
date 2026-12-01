package com.fengfeng.notebook.sync

import android.util.Log
import com.fengfeng.notebook.data.NoteTable
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.db.OptionSeeds
import com.fengfeng.notebook.network.FeishuAuthException
import com.fengfeng.notebook.network.FeishuClient
import com.fengfeng.notebook.network.FeishuPermissionException
import javax.inject.Inject
import javax.inject.Singleton

/** 表结构自检结果 */
data class TableCheckResult(
    val missingTables: List<String> = emptyList(),
    /** `记账 · 分类` */
    val missingFields: List<String> = emptyList(),
    /** `记账 · 金额（类型 1，应为 2）` */
    val typeMismatch: List<String> = emptyList(),
    /** 本次自动补建成功的字段（`repair = true` 时才有） */
    val created: List<String> = emptyList(),
    /** 本次自动修复类型的字段（`repair = true` 时才有） */
    val repaired: List<String> = emptyList(),
    val fatal: String? = null,
) {
    val ok: Boolean
        get() = fatal == null && missingTables.isEmpty() && missingFields.isEmpty() && typeMismatch.isEmpty()

    fun summary(): String = when {
        fatal != null -> fatal
        ok && repaired.isNotEmpty() && created.isNotEmpty() ->
            "结构已修复：转换 ${repaired.size} 处类型，新建 ${created.size} 个字段，去同步一次吧"
        ok && repaired.isNotEmpty() -> "结构已修复：转换 ${repaired.size} 处类型，去同步一次吧"
        ok && created.isNotEmpty() -> "结构已补齐：新建 ${created.size} 个字段，去同步一次吧"
        ok -> "8 张表结构都正确"
        else -> "发现 ${missingTables.size + missingFields.size + typeMismatch.size} 处问题"
    }
}

/**
 * 表结构自检 / 补建。
 *
 * - 业务表：`repair = true` 时**缺字段就补建**（单选字段会带上预置候选值），
 *   单选字段类型不符会尝试修复为单选；其他类型不符仍只报告，避免误改丢数据
 * - 选项表：缺 `名称` / `排序号` 总是自动补建
 * - 表 ID 没填的跳过并列出
 * - 没有编辑权限（403 / 91403）直接作为致命错误返回，避免刷出一堆同样的失败
 */
@Singleton
class TableChecker @Inject constructor(
    private val client: FeishuClient,
    private val config: ConfigRepository,
) {

    suspend fun check(repair: Boolean = false): TableCheckResult {
        val missingTables = mutableListOf<String>()
        val missingFields = mutableListOf<String>()
        val typeIssues = mutableListOf<String>()
        val created = mutableListOf<String>()
        val repaired = mutableListOf<String>()

        try {
            for (table in NoteTable.entries) {
                if (config.tableIdNow(table).isBlank()) {
                    missingTables += table.label
                    continue
                }

                // 每张表只查一次字段；缺什么补什么，不再逐字段重复查询
                val byName = client.listFields(table).associateBy { it.fieldName }

                for ((name, type) in expectedFields(table)) {
                    val field = byName[name]
                    if (field == null) {
                        if (repair) {
                            client.createField(table, name, type, optionsFor(name))
                            created += "${table.label} · $name"
                        } else {
                            missingFields += "${table.label} · $name"
                        }
                        continue
                    }
                    if (type != TYPE_ANY && field.type != type) {
                        val actual = "${typeName(field.type)}(${field.type})"
                        val expected = "${typeName(type)}($type)"
                        val issue = "${table.label} · $name（实际 $actual，应为 $expected）"
                        if (repair && type == TYPE_SELECT) {
                            runCatching {
                                client.updateFieldType(table, field.fieldId, name, type, optionsFor(name))
                            }.onSuccess {
                                repaired += "${table.label} · $name：$actual → $expected"
                                Log.i("TableChecker", "已修复字段类型：$issue")
                            }.onFailure { e ->
                                val failed = "$issue，修复失败：${e.message}"
                                typeIssues += failed
                                Log.e("TableChecker", failed, e)
                            }
                        } else {
                            typeIssues += issue
                            Log.w("TableChecker", "类型不符：$issue")
                        }
                    }
                }

                if (repair && table in OPTION_TABLES) {
                    // 运动类型、鱼的种类表不需要分类归属列
                    if (table != NoteTable.LEDGER_CATEGORY &&
                        byName.containsKey(Fields.OPTION_USAGE)
                    ) {
                        client.deleteField(table, Fields.OPTION_USAGE)
                    }
                    // 图标完全由 App 内置映射维护，云端多余列删掉
                    if (byName.containsKey(Fields.OPTION_ICON)) {
                        client.deleteField(table, Fields.OPTION_ICON)
                    }
                }
            }
        } catch (e: FeishuAuthException) {
            return TableCheckResult(fatal = e.message)
        } catch (e: FeishuPermissionException) {
            return TableCheckResult(fatal = e.message)
        } catch (e: Exception) {
            return TableCheckResult(fatal = "检测中断：${e.message}")
        }

        return TableCheckResult(
            missingTables = missingTables,
            missingFields = missingFields,
            typeMismatch = typeIssues,
            created = created,
            repaired = repaired,
        )
    }

    /** 单选字段新建时带的候选值 */
    private fun optionsFor(fieldName: String): List<String> = when (fieldName) {
        Fields.LEDGER_CATEGORY -> OptionSeeds.LEDGER_CATEGORIES
        Fields.EXERCISE_TYPE -> OptionSeeds.EXERCISE_TYPES
        Fields.FISH_SPECIES -> OptionSeeds.FISH_SPECIES
        Fields.OPTION_USAGE -> listOf("支出", "入账", "不计入收支")
        else -> OptionSeeds.FIXED[fieldName].orEmpty()
    }

    /** 每张表应有字段；`TYPE_ANY` 表示不校验类型 */
    private fun expectedFields(table: NoteTable): List<Pair<String, Int>> = when (table) {
        NoteTable.LEDGER -> listOf(
            Fields.DATE to TYPE_DATE,
            Fields.LEDGER_DIRECTION to TYPE_SELECT,
            Fields.AMOUNT to TYPE_NUMBER,
            Fields.LEDGER_CATEGORY to TYPE_SELECT,
            Fields.LEDGER_DETAIL to TYPE_TEXT,
            Fields.LEDGER_PAYMENT to TYPE_SELECT,
            Fields.NOTE to TYPE_TEXT,
            Fields.UUID to TYPE_TEXT,
            Fields.UPDATED_AT to TYPE_NUMBER,
        )

        NoteTable.EXERCISE -> listOf(
            Fields.DATE to TYPE_DATE,
            Fields.EXERCISE_TYPE to TYPE_SELECT,
            Fields.EXERCISE_DURATION to TYPE_NUMBER,
            Fields.EXERCISE_WEIGHT to TYPE_NUMBER,
            Fields.EXERCISE_DISTANCE to TYPE_NUMBER,
            Fields.EXERCISE_CALORIES to TYPE_NUMBER,
            Fields.NOTE to TYPE_TEXT,
            Fields.UUID to TYPE_TEXT,
            Fields.UPDATED_AT to TYPE_NUMBER,
        )

        NoteTable.SOCIAL -> listOf(
            Fields.DATE to TYPE_DATE,
            Fields.SOCIAL_PERSON to TYPE_TEXT,
            Fields.SOCIAL_DIRECTION to TYPE_SELECT,
            Fields.AMOUNT to TYPE_NUMBER,
            Fields.SOCIAL_OCCASION to TYPE_TEXT,
            Fields.SOCIAL_GIFT to TYPE_TEXT,
            Fields.NOTE to TYPE_TEXT,
            Fields.UUID to TYPE_TEXT,
            Fields.UPDATED_AT to TYPE_NUMBER,
        )

        NoteTable.FISHING -> listOf(
            Fields.DATE to TYPE_DATE,
            Fields.FISH_SPECIES to TYPE_SELECT,
            Fields.FISH_WEIGHT to TYPE_NUMBER,
            Fields.FISH_TAIL to TYPE_NUMBER,
            Fields.FISH_IMAGES to TYPE_ATTACHMENT,
            Fields.FISH_VIDEO to TYPE_ATTACHMENT,
            Fields.FISH_TEMP_MIN to TYPE_NUMBER,
            Fields.FISH_TEMP_MAX to TYPE_NUMBER,
            Fields.FISH_WEATHER to TYPE_TEXT,
            Fields.FISH_PLACE to TYPE_TEXT,
            Fields.NOTE to TYPE_TEXT,
            Fields.UUID to TYPE_TEXT,
            Fields.UPDATED_AT to TYPE_NUMBER,
        )

        NoteTable.BIRTHDAY -> listOf(
            Fields.BIRTHDAY_NAME to TYPE_TEXT,
            Fields.BIRTHDAY_TYPE to TYPE_SELECT,
            Fields.BIRTH_DATE to TYPE_DATE,
            Fields.BIRTHDAY_THIS_YEAR to TYPE_DATE,
            Fields.BIRTHDAY_THIS_SOLAR to TYPE_DATE,
            Fields.BIRTHDAY_UPDATED to TYPE_SELECT,
            Fields.BIRTHDAY_ID_CARD to TYPE_TEXT,
            Fields.BIRTHDAY_ADDRESS to TYPE_TEXT,
            // 用户表里的「手机号码」是电话字段（13），不强制改成文本
            Fields.BIRTHDAY_PHONE to TYPE_ANY,
            Fields.BIRTHDAY_AGE to TYPE_NUMBER,
            Fields.NOTE to TYPE_TEXT,
            Fields.UUID to TYPE_TEXT,
            Fields.UPDATED_AT to TYPE_NUMBER,
        )

        NoteTable.LEDGER_CATEGORY -> listOf(
            Fields.UUID to TYPE_TEXT,
            Fields.OPTION_NAME to TYPE_TEXT,
            Fields.OPTION_SORT to TYPE_NUMBER,
            Fields.OPTION_USAGE to TYPE_SELECT,
        )

        NoteTable.EXERCISE_TYPE, NoteTable.FISH_SPECIES -> listOf(
            Fields.UUID to TYPE_TEXT,
            Fields.OPTION_NAME to TYPE_TEXT,
            Fields.OPTION_SORT to TYPE_NUMBER,
        )
    }

    private val OPTION_TABLES = setOf(
        NoteTable.LEDGER_CATEGORY,
        NoteTable.EXERCISE_TYPE,
        NoteTable.FISH_SPECIES,
    )

    companion object {
        /** 飞书字段类型：1 文本 / 2 数字 / 3 单选 / 5 日期 / 17 附件 */
        const val TYPE_TEXT = 1
        const val TYPE_NUMBER = 2
        const val TYPE_SELECT = 3
        const val TYPE_DATE = 5
        const val TYPE_ATTACHMENT = 17

        /** 不校验类型 */
        const val TYPE_ANY = 0

        /** 把飞书字段类型码转成可读名称，用于日志和提示 */
        fun typeName(type: Int): String = when (type) {
            TYPE_ANY -> "不校验"
            TYPE_TEXT -> "文本"
            TYPE_NUMBER -> "数字"
            TYPE_SELECT -> "单选"
            4 -> "多选"
            TYPE_DATE -> "日期"
            7 -> "复选框"
            11 -> "人员"
            13 -> "电话"
            15 -> "超链接"
            TYPE_ATTACHMENT -> "附件"
            else -> "未知类型"
        }
    }
}
