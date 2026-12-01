package com.fengfeng.notebook.data.ai

object VoiceOptionResolver {

    fun resolve(
        initial: String?,
        options: List<String>,
        fallback: () -> String,
    ): String = when {
        options.isEmpty() -> initial.orEmpty()
        !initial.isNullOrBlank() && initial in options -> initial
        else -> fallback()
    }
}
