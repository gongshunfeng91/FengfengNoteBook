package com.fengfeng.notebook.data.ai

data class AiOptions(
    val ledgerCategories: List<String> = emptyList(),
    val ledgerExpenseCategories: List<String> = emptyList(),
    val ledgerIncomeCategories: List<String> = emptyList(),
    val ledgerOtherCategories: List<String> = emptyList(),
    val exerciseTypes: List<String> = emptyList(),
    val fishSpecies: List<String> = emptyList(),
)
