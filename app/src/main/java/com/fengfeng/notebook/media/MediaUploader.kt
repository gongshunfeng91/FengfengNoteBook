package com.fengfeng.notebook.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.fengfeng.notebook.data.db.Attachment
import com.fengfeng.notebook.data.db.MediaJob
import com.fengfeng.notebook.data.db.MediaJobDao
import com.fengfeng.notebook.data.db.MediaState
import com.fengfeng.notebook.network.FeishuClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 图片 / 视频上传。
 *
 * 流程：相册选中的 Uri → 复制到 cacheDir（图片顺带压缩）→ 落 [MediaJob]
 * → 上传（≤20MB 一次性，超过走分片）→ 拿到 file_token 并入记录 → 删临时文件。
 *
 * 本地不留存：临时文件只活到上传成功；分片进度落库，进程被杀后可按 upload_id 续传。
 */
@Singleton
class MediaUploader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: FeishuClient,
    private val jobs: MediaJobDao,
) {

    companion object {
        private const val TAG = "MediaUploader"
        private const val IMAGE_MAX_EDGE = 1600
        private const val JPEG_QUALITY = 85
    }

    /** 把选中的文件落到 cacheDir 并登记上传任务 */
    suspend fun enqueue(recordUuid: String, uri: Uri, kind: String): MediaJob? =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = copyToCache(uri, kind)
                val file = if (kind == Attachment.IMAGE) compressImage(raw) else raw
                val job = MediaJob(
                    recordUuid = recordUuid,
                    kind = kind,
                    localPath = file.absolutePath,
                    sizeBytes = file.length(),
                )
                job.copy(id = jobs.upsert(job))
            }.onFailure {
                Log.w(TAG, "准备附件失败：${it.message}")
            }.getOrNull()
        }

    /**
     * 依次上传待处理任务。
     * @param onUploaded 成功一片/一个文件后回调，由调用方把 file_token 写回业务记录
     */
    suspend fun processPending(onUploaded: suspend (MediaJob, String) -> Unit) {
        val pendingJobs = jobs.pending()
        if (pendingJobs.isEmpty()) return

        for (job in pendingJobs) {
            val file = File(job.localPath)
            if (!file.exists()) {
                // 临时文件早被清掉（比如重启后系统清了 cache），只能让用户重选
                jobs.deleteById(job.id)
                continue
            }
            try {
                val token = upload(job, file)
                onUploaded(job, token)
                file.delete()
                jobs.deleteById(job.id)
            } catch (e: Exception) {
                Log.w(TAG, "附件上传失败：${e.message}")
                jobs.upsert(job.copy(state = MediaState.FAILED, error = e.message ?: "上传失败"))
            }
        }
    }

    suspend fun uploadNow(job: MediaJob): String = withContext(Dispatchers.IO) {
        upload(job, File(job.localPath))
    }

    private suspend fun upload(job: MediaJob, file: File): String {
        jobs.upsert(job.copy(state = MediaState.UPLOADING, error = null))

        if (file.length() <= FeishuClient.MAX_SIMPLE_UPLOAD) {
            return client.uploadMediaAll(file, file.name)
        }

        var current = job.copy(state = MediaState.UPLOADING, error = null)
        if (current.uploadId.isNullOrBlank() || (current.blockSize ?: 0) <= 0) {
            val (uploadId, blockSize, _) = client.mediaPrepare(file.name, file.length())
            current = current.copy(uploadId = uploadId, blockSize = blockSize, uploadedSeq = -1)
        }
        jobs.upsert(current)

        val uploadId = current.uploadId!!
        val blockSize = current.blockSize!!
        val blockNum = ((file.length() + blockSize - 1) / blockSize).toInt()
        var seq = current.uploadedSeq + 1

        withContext(Dispatchers.IO) {
            RandomAccessFile(file, "r").use { raf ->
                while (seq < blockNum) {
                    val start = seq.toLong() * blockSize
                    val len = minOf(blockSize.toLong(), file.length() - start).toInt()
                    val buffer = ByteArray(len)
                    raf.seek(start)
                    raf.readFully(buffer)

                    client.mediaUploadPart(uploadId, seq, buffer)
                    current = current.copy(uploadedSeq = seq)
                    jobs.upsert(current)
                    seq++
                }
            }
        }

        return client.mediaFinish(uploadId, blockNum)
    }

    // ─────────── 本地文件处理 ───────────

    private fun copyToCache(uri: Uri, kind: String): File {
        val dir = File(context.cacheDir, "media").apply { mkdirs() }
        val rawName = queryDisplayName(uri)
        val fallbackExt = if (kind == Attachment.IMAGE) "jpg" else "mp4"
        val name = rawName?.takeIf { it.isNotBlank() }
            ?: "upload_${System.currentTimeMillis()}.$fallbackExt"
        val target = File(dir, name)

        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法读取所选文件")

        return target
    }

    /** 长边压到 1600、JPEG 85；压完反而更大就保留原图 */
    private fun compressImage(src: File): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return src

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > IMAGE_MAX_EDGE) sample *= 2

        val bitmap = BitmapFactory.decodeFile(
            src.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return src

        val dst = File(src.parentFile, src.nameWithoutExtension + "_c.jpg")
        dst.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()

        return if (dst.length() in 1 until src.length()) {
            src.delete()
            dst
        } else {
            dst.delete()
            src
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()
}
