package com.fengfeng.notebook.data.ai

import kotlinx.serialization.Serializable

enum class LlmPlatform(val label: String, val baseUrl: String) {
    VOLC("火山引擎", "https://ark.cn-beijing.volces.com/api/v3"),
    ALIYUN("阿里云", "https://dashscope.aliyuncs.com/compatible-mode/v1"),
    CUSTOM("自定义", ""),
}

enum class AsrMode(val label: String) {
    NONSTREAM("非流式"),
    STREAM("流式（后续支持）"),
}

@Serializable
data class AiConfig(
    val asrMode: String = "NONSTREAM",
    val asrEndpoint: String = "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_nostream",
    val asrApiKey: String = "",
    val asrResourceId: String = "volc.seedasr.sauc.duration",
    val llmPlatform: String = "VOLC",
    val llmBaseUrl: String = "https://ark.cn-beijing.volces.com/api/v3",
    val llmApiKey: String = "",
    val modelId: String = "",
    val thinkingEnabled: Boolean = false,
)
