package com.fengfeng.notebook.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class LlmClient @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun complete(
        text: String,
        config: AiConfig,
        options: AiOptions = AiOptions(),
    ): Result<String> = chat(AiPrompt.systemPrompt(options), text, config)

    /**
     * 发送“你好”测试：用普通对话提示词。
     *
     * 走语音解析器的提示词会被要求“只输出 JSON 数组”，回一句问候就只能得到 []。
     */
    suspend fun greet(config: AiConfig): Result<String> = chat(
        system = "你是锋锋记事簿的智能助手。用户跟你打招呼时，用一句简短自然的中文回应即可，" +
            "不要输出 JSON，也不要解释。",
        text = "你好",
        config = config,
    )

    suspend fun test(config: AiConfig): Result<String> =
        complete("请只回复：测试成功", config)

    private suspend fun chat(
        system: String,
        text: String,
        config: AiConfig,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (config.llmApiKey.isBlank() || config.modelId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("请先配置大模型 API Key 和模型 ID"))
        }
        val body = buildJsonObject {
            put("model", config.modelId)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", system)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", text)
                })
            })
            put("temperature", 0.1)
            if (config.thinkingEnabled && config.llmPlatform == "VOLC") {
                putJsonObject("thinking") { put("type", "enabled") }
            }
        }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(config.llmBaseUrl.trimEnd('/') + "/chat/completions")
            .header("Authorization", "Bearer ${config.llmApiKey}")
            .post(body)
            .build()

        withTimeoutOrNull(60_000) {
            suspendCancellableCoroutine<Result<String>> { cont ->
                var settled = false
                fun finish(result: Result<String>) {
                    if (settled) return
                    settled = true
                    cont.resume(result)
                }
                val call = http.newCall(request)
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) = finish(Result.failure(e))

                    override fun onResponse(call: Call, response: Response) {
                        response.use {
                            val raw = it.body?.string().orEmpty()
                            if (!it.isSuccessful) {
                                finish(Result.failure(IllegalStateException("大模型请求失败：${it.code} $raw")))
                                return
                            }
                            val content = runCatching {
                                json.parseToJsonElement(raw).jsonObject
                                    .get("choices")?.jsonArray
                                    ?.firstOrNull()?.jsonObject
                                    ?.get("message")?.jsonObject
                                    ?.get("content")?.jsonPrimitive?.content
                            }.getOrNull()
                            if (content.isNullOrBlank()) {
                                finish(Result.failure(IllegalStateException("大模型返回为空")))
                            } else {
                                finish(Result.success(content))
                            }
                        }
                    }
                })
                cont.invokeOnCancellation { runCatching { call.cancel() } }
            }
        } ?: Result.failure(IllegalStateException("大模型请求超时"))
    }
}
