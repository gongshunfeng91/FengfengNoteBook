package com.fengfeng.notebook.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AiConfigTest {

    @Test
    fun defaultsMatchSpec() {
        assertEquals("NONSTREAM", AiConfig().asrMode)
        assertEquals(
            "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_nostream",
            AiConfig().asrEndpoint,
        )
        assertEquals("volc.seedasr.sauc.duration", AiConfig().asrResourceId)
        assertEquals(
            "https://ark.cn-beijing.volces.com/api/v3",
            LlmPlatform.VOLC.baseUrl,
        )
        assertFalse(AiConfig().thinkingEnabled)
    }
}
