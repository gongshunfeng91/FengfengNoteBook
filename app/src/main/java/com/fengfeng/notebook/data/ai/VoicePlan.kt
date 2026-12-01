package com.fengfeng.notebook.data.ai

sealed interface VoicePlan {
    data class Single(val entry: ParsedEntry) : VoicePlan
    data class Multi(val entries: List<ParsedEntry>) : VoicePlan
}

object VoicePlanResolver {
    fun resolve(entries: List<ParsedEntry>): VoicePlan = when (entries.size) {
        1 -> VoicePlan.Single(entries.first())
        else -> VoicePlan.Multi(entries)
    }
}
