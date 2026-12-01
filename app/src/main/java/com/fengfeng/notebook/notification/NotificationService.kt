package com.fengfeng.notebook.notification

import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.db.NotificationDao
import com.fengfeng.notebook.data.db.NotificationEvent
import com.fengfeng.notebook.network.FeishuMessageSender
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class NotificationDelivery(
    val eventId: Long,
    val feishuError: String? = null,
    val forwarded: Boolean = false,
)

/** 本地通知留痕；按配置转发到飞书私信，不同步到多维表格。 */
@Singleton
class NotificationService @Inject constructor(
    private val dao: NotificationDao,
    private val config: ConfigRepository,
    private val sender: FeishuMessageSender,
) {

    suspend fun record(
        title: String,
        message: String,
        isError: Boolean,
        forward: Boolean = true,
    ): NotificationDelivery {
        val event = NotificationEvent(
            title = title.trim().ifBlank { "通知" },
            message = message.trim(),
            isError = isError,
        )
        dao.insert(event)
        val id = event.id

        if (!forward) return NotificationDelivery(id)

        val enabled = if (isError) config.notifyOnErrorNow() else config.notifyOnSuccessNow()
        if (!enabled) return NotificationDelivery(id)

        val openId = config.openIdNow()
        if (openId.isBlank()) return NotificationDelivery(id)

        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val body = buildString {
            append("**[").append(if (isError) "错误" else "通知").append("]** ")
            append(title.trim().ifBlank { "通知" }).append('\n')
            append(message.trim()).append('\n')
            append("时间：").append(time)
        }
        val error = sender.sendText(
            openId = openId,
            text = body,
            useMarkdownCard = true,
        )

        if (error != null) {
            // 发送失败也记录，但不再转发，避免递归
            dao.insert(
                NotificationEvent(
                    title = "飞书通知发送失败",
                    message = "原通知：$title\n失败原因：$error",
                    isError = true,
                )
            )
        }
        return NotificationDelivery(id, error, true)
    }

    /**
     * 把一次失败写进通知：主消息 + 最多三层原因链。
     *
     * AI 测试这类“当场只弹一句提示”的失败，事后也能在通知中心翻到具体原因。
     */
    suspend fun recordFailure(title: String, error: Throwable): NotificationDelivery {
        val detail = buildString {
            append(error.message?.takeIf { it.isNotBlank() } ?: error.toString())
            var cause = error.cause
            var depth = 0
            while (cause != null && depth < 3) {
                append("\n原因：").append(cause.message?.takeIf { it.isNotBlank() } ?: cause.toString())
                cause = cause.cause
                depth++
            }
        }.take(1000)
        return record(title, detail, isError = true)
    }

    suspend fun markRead(id: Long) = dao.markRead(id)

    suspend fun markAllRead() = dao.markAllRead()
}
