package com.fengfeng.notebook.data.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceOptionResolverTest {

    @Test
    fun keepsInitialOptionWhileOptionsAreLoading() {
        assertEquals(
            "餐饮",
            VoiceOptionResolver.resolve("餐饮", emptyList()) { "交通" },
        )
    }

    @Test
    fun appliesInitialOptionWhenOptionsArrive() {
        assertEquals(
            "餐饮",
            VoiceOptionResolver.resolve("餐饮", listOf("交通", "餐饮")) { "交通" },
        )
    }

    @Test
    fun fallsBackWhenInitialOptionIsUnavailable() {
        assertEquals(
            "交通",
            VoiceOptionResolver.resolve("不存在", listOf("交通", "餐饮")) { "交通" },
        )
    }
}
