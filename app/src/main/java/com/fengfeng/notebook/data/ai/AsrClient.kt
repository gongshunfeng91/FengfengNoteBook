package com.fengfeng.notebook.data.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class AsrClient @Inject constructor() {

    suspend fun recognize(audio: File, config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        if (config.asrApiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("请先配置语音识别 API Key"))
        }
        if (!audio.exists()) {
            return@withContext Result.failure(IllegalStateException("没有找到录音文件"))
        }
        Log.d(TAG, "recognize start\n${debugContext(config, audio)}")
        when {
            config.asrEndpoint.startsWith("http", ignoreCase = true) ->
                recognizeHttp(audio, config)
            config.asrEndpoint.startsWith("ws", ignoreCase = true) ->
                recognizeWebSocket(audio, config)
            else -> Result.failure(
                IllegalStateException("不支持的 ASR 端点协议：${config.asrEndpoint}"),
            )
        }
    }

    suspend fun test(audio: File, config: AiConfig): Result<String> = recognize(audio, config)

    suspend fun test(config: AiConfig): Result<String> =
        Result.failure(IllegalStateException("请先录一段测试语音"))

    private suspend fun recognizeHttp(audio: File, config: AiConfig): Result<String> {
        val debug = debugContext(config, audio)
        val bytes = audio.readBytes()
        val payload = AsrProtocol.buildFlashRequest(bytes, FORMAT, MODEL)
        val body = Json.encodeToString(JsonObject.serializer(), payload)
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val http = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
        val requestId = UUID.randomUUID().toString().replace("-", "")
        val request = Request.Builder()
            .url(config.asrEndpoint)
            .header("X-Api-Key", config.asrApiKey)
            .header("X-Api-Resource-Id", config.asrResourceId)
            .header("X-Api-Request-Id", requestId)
            .header("X-Api-Sequence", "-1")
            .header("Content-Type", "application/json")
            .post(body)
            .build()

        var lastError: Throwable? = null
        repeat(RETRIES) { attempt ->
            val attemptNo = attempt + 1
            try {
                Log.d(TAG, "HTTP ASR attempt=$attemptNo/$RETRIES requestId=$requestId")
                http.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    val statusCode = response.header("X-Api-Status-Code")
                    val apiMessage = response.header("X-Api-Message")
                    Log.d(
                        TAG,
                        "HTTP ASR response attempt=$attemptNo http=${response.code} " +
                            "status=$statusCode apiMessage=$apiMessage body=${truncate(raw)}\n$debug",
                    )
                    if (!statusCode.isNullOrBlank() && statusCode !in OK_HTTP_STATUS) {
                        return Result.failure(
                            IllegalStateException(
                                "ASR 鉴权/参数错误：status=$statusCode message=$apiMessage\n" +
                                    "响应：${truncate(raw)}\n$debug",
                            )
                        )
                    }
                    if (!response.isSuccessful) {
                        return Result.failure(
                            IllegalStateException(
                                "ASR HTTP 错误：${response.code} ${response.message}\n" +
                                    "响应：${truncate(raw)}\n$debug",
                            )
                        )
                    }
                    val code = AsrProtocol.statusCode(raw)
                    if (code != null && code !in OK_CODES) {
                        return Result.failure(
                            IllegalStateException(
                                "ASR 业务错误：code=$code message=${AsrProtocol.errorMessage(raw)}\n" +
                                    "响应：${truncate(raw)}\n$debug",
                            )
                        )
                    }
                    val text = AsrProtocol.parseFlashResponse(raw)
                    if (text.isBlank()) {
                        return Result.failure(
                            IllegalStateException("语音识别结果为空\n响应：${truncate(raw)}\n$debug"),
                        )
                    }
                    Log.d(TAG, "recognize success: $text\n$debug")
                    return Result.success(text)
                }
            } catch (e: IOException) {
                lastError = e
                Log.w(TAG, "HTTP ASR 连接异常 attempt=$attemptNo: ${e.message}", e)
                if (attempt < RETRIES - 1) delay(600L * attemptNo)
            } catch (e: Exception) {
                lastError = e
                Log.e(TAG, "HTTP ASR 异常 attempt=$attemptNo: ${e.message}", e)
            }
        }
        return Result.failure(
            IllegalStateException(
                "语音识别连接失败：${lastError?.javaClass?.simpleName}: ${lastError?.message}\n" +
                    "堆栈=${truncate(lastError?.stackTraceToString().orEmpty())}\n$debug",
            )
        )
    }

    private suspend fun recognizeWebSocket(audio: File, config: AiConfig): Result<String> {
        val debug = debugContext(config, audio)
        val http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(config.asrEndpoint)
            .header("X-Api-Key", config.asrApiKey)
            .header("X-Api-Resource-Id", config.asrResourceId)
            .build()

        return withTimeoutOrNull(30_000) {
            suspendCancellableCoroutine<Result<String>> { cont ->
                var settled = false
                var socket: WebSocket? = null
                var frameCount = 0

                fun finish(result: Result<String>) {
                    if (settled) return
                    settled = true
                    result.fold(
                        onSuccess = { Log.d(TAG, "recognize success: $it\n$debug") },
                        onFailure = { Log.e(TAG, "recognize failed: ${it.message}\n$debug", it) },
                    )
                    cont.resume(result)
                }

                socket = http.newWebSocket(request, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        Log.d(TAG, "websocket opened http=${response.code} ${response.message}\n$debug")
                        val raw = audio.readBytes()
                        val pcm = if (raw.size > 44 &&
                            raw.copyOfRange(0, 4).contentEquals("RIFF".toByteArray(Charsets.US_ASCII))
                        ) {
                            raw.copyOfRange(44, raw.size)
                        } else {
                            raw
                        }
                        val chunks = pcm.asSequence().chunked(3200).toList()
                        frameCount = chunks.size
                        Log.d(TAG, "audio prepared raw=${raw.size} pcm=${pcm.size} frames=$frameCount")
                        runCatching {
                            if (!webSocket.send(
                                    AsrProtocol.fullRequest(
                                        AsrProtocol.buildRequestJson(config.asrResourceId),
                                    )
                                )
                            ) {
                                throw IllegalStateException("发送握手包失败")
                            }
                            // 最后一包带上剩余音频，并用 flags=0b0010 标记结束
                            val plain = chunks.dropLast(1)
                            val tail = chunks.lastOrNull()
                            plain.forEachIndexed { index, chunk ->
                                if (!webSocket.send(AsrProtocol.audioFrame(chunk.toByteArray()))) {
                                    throw IllegalStateException("发送音频帧 ${index + 2} 失败")
                                }
                            }
                            if (!webSocket.send(AsrProtocol.lastFrame(tail?.toByteArray() ?: ByteArray(0)))) {
                                throw IllegalStateException("发送结束包失败")
                            }
                        }.onFailure { finish(Result.failure(it)) }
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        val response = AsrProtocol.parseResponse(bytes)
                        if (response == null) {
                            Log.w(TAG, "无法解析 ASR 响应 bytes=${bytes.size}")
                            return
                        }
                        Log.d(
                            TAG,
                            "ASR response code=${response.code} last=${response.isLast} " +
                                "message=${response.message} text=${response.text} " +
                                "raw=${truncate(response.raw)}",
                        )
                        when {
                            // 火山把 20000000 也算成功码，兼容一下
                            response.code !in OK_CODES -> finish(
                                Result.failure(
                                    IllegalStateException(
                                        "语音识别失败：code=${response.code} " +
                                            "message=${response.message}\n" +
                                            "服务端返回：${truncate(response.raw)}\n$debug",
                                    )
                                )
                            )
                            response.isLast -> {
                                if (response.text.isBlank()) {
                                    finish(
                                        Result.failure(
                                            IllegalStateException(
                                                "语音识别结果为空\n服务端返回：${truncate(response.raw)}\n$debug",
                                            )
                                        )
                                    )
                                } else {
                                    finish(Result.success(response.text))
                                }
                            }
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        Log.e(
                            TAG,
                            "websocket failed type=${t.javaClass.name} message=${t.message} " +
                                "http=${response?.code} ${response?.message} frames=$frameCount\n$debug",
                            t,
                        )
                        finish(
                            Result.failure(
                                IllegalStateException(
                                    "语音识别连接失败：${t.javaClass.simpleName}: ${t.message}\n" +
                                        "HTTP=${response?.code} ${response?.message ?: ""}\n" +
                                        "已发送音频帧=$frameCount\n" +
                                        "堆栈=${truncate(t.stackTraceToString())}\n$debug",
                                )
                            )
                        )
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        Log.w(TAG, "websocket closed code=$code reason=$reason frames=$frameCount")
                        if (code != 1000 && !settled) {
                            finish(
                                Result.failure(
                                    IllegalStateException(
                                        "语音连接已关闭：code=$code reason=$reason\n" +
                                            "已发送音频帧=$frameCount\n$debug",
                                    )
                                )
                            )
                        }
                    }
                })
                cont.invokeOnCancellation { socket?.close(1000, "cancel") }
            }
        } ?: Result.failure(IllegalStateException("语音识别超时（30秒）\n$debug"))
    }

    private fun debugContext(config: AiConfig, audio: File): String =
        "端点=${config.asrEndpoint}\n" +
            "资源ID=${config.asrResourceId}\n" +
            "API Key=${if (config.asrApiKey.isNotBlank()) "已配置" else "未配置"}\n" +
            "音频文件=${audio.name}\n" +
            "音频大小=${audio.length()} bytes\n" +
            "时间=${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}"

    private fun truncate(value: String, limit: Int = 1200): String =
        if (value.length <= limit) value else value.take(limit) + "\n…已截断"

    private companion object {
        const val TAG = "AsrClient"
        const val FORMAT = "wav"
        const val MODEL = "bigmodel"
        const val RETRIES = 3
        val OK_HTTP_STATUS = setOf("20000000", "OK")
        val OK_CODES = setOf(0, 20000000)
    }
}
