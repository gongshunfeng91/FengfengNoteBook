package com.fengfeng.notebook.data.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.GZIPInputStream

data class AsrResponse(
    val code: Int,
    val isLast: Boolean,
    val text: String,
    val message: String,
    val raw: String,
)

object AsrProtocol {
    private val json = Json { ignoreUnknownKeys = true }

    // 帧头：version=1、header=4 字节、序列化/压缩见各自定义
    // byte1 = 消息类型(高4位) + flags(低4位)
    //   0x10 完整客户端请求（JSON）
    //   0x20 纯音频请求
    //   0x22 纯音频请求 + 最后一包(flags=0b0010)
    private val fullRequestHeader = byteArrayOf(0x11, 0x10, 0x10, 0x00)
    private val audioHeader = byteArrayOf(0x11, 0x20, 0x00, 0x00)
    private val lastHeader = byteArrayOf(0x11, 0x22, 0x00, 0x00)

    // ───────── WebSocket 未压缩 JSON + raw PCM ─────────

    fun buildRequestJson(resourceId: String): JsonObject = buildJsonObject {
        putJsonObject("user") {
            put("uid", "demo_uid")
        }
        putJsonObject("audio") {
            // 发上去的是去掉 RIFF 头的裸 PCM（pcm_s16le），所以容器格式写 pcm
            put("format", "pcm")
            put("codec", "raw")
            put("rate", 16000)
            put("bits", 16)
            put("channel", 1)
        }
        putJsonObject("request") {
            put("model_name", "bigmodel")
            put("enable_itn", true)
            put("enable_punc", true)
            put("enable_ddc", true)
            put("show_utterances", true)
            put("resource_id", resourceId)
        }
    }

    fun fullRequest(payload: JsonObject): ByteString =
        frame(
            fullRequestHeader,
            json.encodeToString(JsonObject.serializer(), payload).toByteArray(Charsets.UTF_8),
        )

    fun audioFrame(audio: ByteArray): ByteString = frame(audioHeader, audio)

    /** 最后一包：type 仍是 audio only request，靠 flags=0b0010 表示结束 */
    fun lastFrame(audio: ByteArray = ByteArray(0)): ByteString = frame(lastHeader, audio)

    private fun frame(header: ByteArray, payload: ByteArray): ByteString =
        (header + intBytes(payload.size) + payload).toByteString()

    fun parseResponse(bytes: ByteString): AsrResponse? {
        val data = bytes.toByteArray()
        if (data.size < 4) return null

        val headerSize = ((data[0].toInt() and 0x0F) * 4).coerceIn(4, data.size)
        val messageType = (data[1].toInt() and 0xF0) ushr 4
        val flags = data[1].toInt() and 0x0F
        val compression = data[2].toInt() and 0x0F

        // 错误包：header + code(4) + size(4) + message
        if (messageType == 0x0F) {
            if (data.size < headerSize + 8) return null
            val code = intAt(data, headerSize)
            val size = intAt(data, headerSize + 4)
                .coerceIn(0, (data.size - headerSize - 8).coerceAtLeast(0))
            val message = String(data, headerSize + 8, size, Charsets.UTF_8)
            return AsrResponse(code, true, "", message, message)
        }

        // 服务端确认包：没有识别内容
        if (messageType == 0x0B) return AsrResponse(0, false, "", "", "")

        val hasSequence = flags and 0x01 != 0 || flags and 0x04 != 0
        val sizeOffset = headerSize + if (hasSequence) 4 else 0
        if (data.size < sizeOffset + 4) return null
        val size = intAt(data, sizeOffset)
            .coerceIn(0, (data.size - sizeOffset - 4).coerceAtLeast(0))
        val rawPayload = data.copyOfRange(sizeOffset + 4, sizeOffset + 4 + size)
        val payloadBytes = if (compression == 0x01) gunzip(rawPayload) ?: rawPayload else rawPayload
        val payload = String(payloadBytes, Charsets.UTF_8)
        val obj = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
            ?: return null

        val resultObj = runCatching { obj["result"]?.jsonObject }.getOrNull()
            ?: runCatching {
                obj["payload_msg"]?.jsonObject?.get("result")?.jsonObject
            }.getOrNull()
        val text = runCatching { resultObj?.get("text")?.jsonPrimitive?.content }.getOrNull()
            ?: runCatching {
                resultObj?.get("utterances")?.jsonArray
                    ?.joinToString(separator = "") {
                        it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty()
                    }
            }.getOrNull()
            ?: ""
        val code = runCatching { obj["code"]?.jsonPrimitive?.int }.getOrNull() ?: 0
        val sequence = if (hasSequence) intAt(data, headerSize) else 0
        val isLast = (flags and 0x02 != 0) || (flags and 0x04 != 0) || sequence < 0 ||
            runCatching {
                obj["is_last_package"]?.jsonPrimitive?.content?.toBooleanStrictOrNull()
            }.getOrNull() == true
        val message = runCatching { obj["message"]?.jsonPrimitive?.content }.getOrNull()
            ?: runCatching {
                obj["payload_msg"]?.jsonObject?.get("message")?.jsonPrimitive?.content
            }.getOrNull()
            ?: ""
        return AsrResponse(code, isLast, text.trim(), message, payload)
    }

    private fun gunzip(bytes: ByteArray): ByteArray? = runCatching {
        GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
    }.getOrNull()

    // ───────── HTTP base64 极速版 ─────────

    fun buildFlashRequest(
        audioBytes: ByteArray,
        format: String,
        model: String,
        uid: String = "fengfeng-notebook",
    ): JsonObject = buildJsonObject {
        putJsonObject("user") {
            put("uid", uid)
        }
        putJsonObject("audio") {
            put("data", Base64.getEncoder().encodeToString(audioBytes))
            put("format", format)
        }
        putJsonObject("request") {
            put("model_name", model)
            put("show_utterances", true)
            put("show_speaker_info", true)
        }
    }

    fun statusCode(raw: String): Int? = runCatching {
        val obj = json.parseToJsonElement(raw).jsonObject
        obj["status_code"]?.jsonPrimitive?.int
            ?: obj["code"]?.jsonPrimitive?.int
            ?: obj["header"]?.jsonObject?.get("code")?.jsonPrimitive?.int
    }.getOrNull()

    fun errorMessage(raw: String): String? = runCatching {
        val obj = json.parseToJsonElement(raw).jsonObject
        obj["message"]?.jsonPrimitive?.content
            ?: obj["header"]?.jsonObject?.get("message")?.jsonPrimitive?.content
    }.getOrNull()

    fun parseFlashResponse(raw: String): String {
        val obj = json.parseToJsonElement(raw).jsonObject
        val result = obj["result"]?.jsonObject ?: obj
        val utterances = result["utterances"]?.jsonArray.orEmpty()
        val texts = utterances.mapNotNull { element ->
            val utterance = element.jsonObject
            val text = utterance["text"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (text.isBlank()) {
                null
            } else {
                val speaker = utterance["speaker"]?.jsonPrimitive?.content
                    ?: utterance["spk"]?.jsonPrimitive?.content
                if (speaker.isNullOrBlank()) text else "[说话人$speaker]$text"
            }
        }
        if (texts.isNotEmpty()) return texts.joinToString("\n")
        return result["text"]?.jsonPrimitive?.content?.trim().orEmpty()
    }

    private fun intAt(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int

    private fun intBytes(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()
}
