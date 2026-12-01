package com.fengfeng.notebook.data.ai

import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AsrProtocolTest {

    @Test
    fun flashRequestUsesBase64AudioAndBigmodel() {
        val json = AsrProtocol.buildFlashRequest(
            audioBytes = byteArrayOf(1, 2, 3),
            format = "wav",
            model = "bigmodel",
        )
        assertEquals("AQID", json["audio"]!!.jsonObject["data"]!!.jsonPrimitive.content)
        assertEquals("wav", json["audio"]!!.jsonObject["format"]!!.jsonPrimitive.content)
        assertEquals("bigmodel", json["request"]!!.jsonObject["model_name"]!!.jsonPrimitive.content)
        assertTrue(json["request"]!!.jsonObject["show_utterances"]!!.jsonPrimitive.boolean)
        assertTrue(json["request"]!!.jsonObject["show_speaker_info"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun parseFlashResponseReadsUtteranceText() {
        val text = AsrProtocol.parseFlashResponse(
            """{"code":0,"result":{"utterances":[{"text":"今天"},{"text":"花了十元"}]}}"""
        )
        assertEquals("今天\n花了十元", text)
    }

    @Test
    fun parseFlashResponseFallsBackToPlainText() {
        val text = AsrProtocol.parseFlashResponse(
            """{"code":0,"result":{"text":"运动三十分钟"}}"""
        )
        assertEquals("运动三十分钟", text)
    }

    @Test
    fun websocketFramesUseOfficialHeaderWithoutSequence() {
        val full = AsrProtocol.fullRequest(
            AsrProtocol.buildRequestJson("volc.seedasr.sauc.duration"),
        ).toByteArray()
        assertArrayEquals(byteArrayOf(0x11, 0x10, 0x10, 0x00), full.copyOfRange(0, 4))
        assertEquals(full.size - 8, intAt(full, 4))

        // audio only request：type 0b0010
        val audio = AsrProtocol.audioFrame(byteArrayOf(1, 2, 3)).toByteArray()
        assertArrayEquals(byteArrayOf(0x11, 0x20, 0x00, 0x00), audio.copyOfRange(0, 4))
        assertEquals(3, intAt(audio, 4))

        // 最后一包：type 仍是 0b0010，flags=0b0010
        val last = AsrProtocol.lastFrame(byteArrayOf(9, 9)).toByteArray()
        assertArrayEquals(byteArrayOf(0x11, 0x22, 0x00, 0x00), last.copyOfRange(0, 4))
        assertEquals(2, intAt(last, 4))
        assertEquals(9, last[8].toInt())
    }

    @Test
    fun fullRequestDeclaresRawPcm() {
        val json = AsrProtocol.buildRequestJson("volc.seedasr.sauc.duration")
        assertEquals("pcm", json["audio"]!!.jsonObject["format"]!!.jsonPrimitive.content)
        assertEquals("raw", json["audio"]!!.jsonObject["codec"]!!.jsonPrimitive.content)
    }

    @Test
    fun websocketResponseSkipsSequenceAndReadsResult() {
        val payload = """
            {"audio_info":{"duration":1000},"result":{"text":"你好","utterances":[{"text":"你好"}]}}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val frame = byteArrayOf(0x11, 0x91.toByte(), 0x10, 0x00) +
            intBytes(1) + intBytes(payload.size) + payload
        val response = AsrProtocol.parseResponse(frame.toByteString())
        assertNotNull(response)
        assertEquals(0, response!!.code)
        assertEquals("你好", response.text)
        assertFalse(response.isLast)
    }

    @Test
    fun websocketFinalResponseIsLastByFlags() {
        val payload = """{"result":{"text":"运动三十分钟"}}""".toByteArray(Charsets.UTF_8)
        val frame = byteArrayOf(0x11, 0x93.toByte(), 0x10, 0x00) +
            intBytes(-1) + intBytes(payload.size) + payload
        val response = AsrProtocol.parseResponse(frame.toByteString())!!
        assertTrue(response.isLast)
        assertEquals("运动三十分钟", response.text)
    }

    @Test
    fun websocketGzipResponseIsDecompressed() {
        val payload = """{"result":{"text":"hello"}}""".toByteArray(Charsets.UTF_8)
        val gz = gzip(payload)
        val frame = byteArrayOf(0x11, 0x91.toByte(), 0x11, 0x00) +
            intBytes(1) + intBytes(gz.size) + gz
        val response = AsrProtocol.parseResponse(frame.toByteString())!!
        assertEquals("hello", response.text)
    }

    @Test
    fun websocketErrorFrameReadsCodeAndMessage() {
        val message = """{"error":"bad request"}"""
        val payload = message.toByteArray(Charsets.UTF_8)
        val frame = byteArrayOf(0x11, 0xF0.toByte(), 0x10, 0x00) +
            intBytes(45000000) + intBytes(payload.size) + payload
        val response = AsrProtocol.parseResponse(frame.toByteString())!!
        assertEquals(45000000, response.code)
        assertEquals(message, response.message)
        assertTrue(response.isLast)
    }

    @Test
    fun websocketAckFrameIsIgnored() {
        val payload = """{"sequence":2}""".toByteArray(Charsets.UTF_8)
        val frame = byteArrayOf(0x11, 0xB1.toByte(), 0x10, 0x00) +
            intBytes(2) + intBytes(payload.size) + payload
        val response = AsrProtocol.parseResponse(frame.toByteString())!!
        assertEquals(0, response.code)
        assertFalse(response.isLast)
    }

    private fun intAt(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int

    private fun intBytes(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    private fun gzip(bytes: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(out).use { it.write(bytes) }
        return out.toByteArray()
    }
}
