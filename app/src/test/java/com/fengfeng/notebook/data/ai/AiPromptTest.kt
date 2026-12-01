package com.fengfeng.notebook.data.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class AiPromptTest {

    @Test
    fun promptContainsModulesFallbackAndJsonArrayRule() {
        val prompt = AiPrompt.systemPrompt()
        listOf("记账", "运动", "人情", "钓鱼", "生日").forEach {
            assertTrue(prompt.contains(it))
        }
        assertTrue(prompt.contains("其他"))
        assertTrue(prompt.contains("公历"))
        assertTrue(prompt.contains("JSON 数组"))
    }

    @Test
    fun promptIncludesCurrentSystemOptions() {
        val prompt = AiPrompt.systemPrompt(
            AiOptions(
                ledgerExpenseCategories = listOf("餐饮", "买菜"),
                ledgerIncomeCategories = listOf("工资", "奖金"),
                ledgerOtherCategories = listOf("借还款", "理财"),
                exerciseTypes = listOf("跑步", "跳绳"),
                fishSpecies = listOf("鲤鱼", "鲫鱼"),
            ),
        )
        assertTrue(prompt.contains("买菜"))
        assertTrue(prompt.contains("奖金"))
        assertTrue(prompt.contains("理财"))
        assertTrue(prompt.contains("跳绳"))
        assertTrue(prompt.contains("鲫鱼"))
    }
}
