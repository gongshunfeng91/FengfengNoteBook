package com.fengfeng.notebook.ui.voice

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavRecorder(private val context: Context) {
    private var recorder: AudioRecord? = null
    private var thread: Thread? = null
    private var output: File? = null
    @Volatile private var running = false

    fun start(): File {
        stop()
        runCatching {
            context.cacheDir.listFiles { file ->
                file.name.startsWith("voice-") && file.name.endsWith(".wav")
            }?.forEach { runCatching { it.delete() } }
        }
        val rate = 16000
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuffer = AudioRecord.getMinBufferSize(rate, channel, encoding)
        val bufferSize = maxOf(minBuffer, rate / 2)
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, channel, encoding, bufferSize)
        val file = File(context.cacheDir, "voice-${System.currentTimeMillis()}.wav")
        rec.startRecording()
        recorder = rec
        output = file
        running = true
        thread = Thread {
            val buffer = ByteArray(bufferSize)
            file.outputStream().use { out ->
                out.write(ByteArray(44))
                while (running) {
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read > 0) out.write(buffer, 0, read)
                }
            }
        }.also { it.start() }
        return file
    }

    fun stop(): File? {
        if (!running) return null
        running = false
        try {
            thread?.join(1000)
        } catch (_: InterruptedException) {
        }
        recorder?.runCatching {
            stop()
            release()
        }
        recorder = null
        thread = null
        val file = output ?: return null
        output = null
        runCatching { writeWavHeader(file) }
        return file
    }

    private fun writeWavHeader(file: File) {
        val dataSize = (file.length() - 44).coerceAtLeast(0)
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write("RIFF".toByteArray(Charsets.US_ASCII))
            raf.write(intLE((36 + dataSize).toInt()))
            raf.write("WAVE".toByteArray(Charsets.US_ASCII))
            raf.write("fmt ".toByteArray(Charsets.US_ASCII))
            raf.write(intLE(16))
            raf.write(shortLE(1))
            raf.write(shortLE(1))
            raf.write(intLE(16000))
            raf.write(intLE(32000))
            raf.write(shortLE(2))
            raf.write(shortLE(16))
            raf.write("data".toByteArray(Charsets.US_ASCII))
            raf.write(intLE(dataSize.toInt()))
        }
    }

    private fun intLE(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun shortLE(value: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
}
