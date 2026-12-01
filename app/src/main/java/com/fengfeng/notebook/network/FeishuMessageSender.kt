package com.fengfeng.notebook.network

import com.fengfeng.notebook.network.dto.SendMessageRequest
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 飞书私信通知。
 *
 * 前提（缺一不可，见文档 §11.6）：
 *  1. 应用开通 `im:message:send_as_bot`
 *  2. 应用开启「机器人」能力
 *  3. 接收者在该应用的「可用范围」内（否则报 230013）
 *
 * 设计原则：**通知失败绝不影响同步**。所有异常都被吞掉并记录，由调用方决定是否提示。
 */
@Singleton
class FeishuMessageSender @Inject constructor(
    private val api: FeishuApi,
    private val tokens: TenantTokenManager,
) {

    /**
     * 给指定用户发消息。
     *
     * @param useMarkdownCard true 时用 interactive 卡片（支持完整 Markdown 排版）；
     *        false 时用纯文本消息
     * @return 成功返回 null；失败返回可直接展示的中文原因
     */
    suspend fun sendText(
        openId: String,
        text: String,
        useMarkdownCard: Boolean = false,
    ): String? {
        if (openId.isBlank()) return "缺少 open_id"

        return try {
            val body = if (useMarkdownCard) {
                // 飞书 rich 卡片：content 必须是「JSON 字符串」
                SendMessageRequest(
                    receiveId = openId,
                    msgType = "interactive",
                    content = buildMarkdownCard(text),
                )
            } else {
                SendMessageRequest(
                    receiveId = openId,
                    msgType = "text",
                    content = buildJsonObject { put("text", text) }.toString(),
                )
            }

            val resp = api.sendMessage(
                bearer = tokens.bearer(tokens.getToken()),
                receiveIdType = "open_id",
                body = body,
            )

            if (resp.code != 0) {
                mapError(resp.code, resp.msg)
            } else {
                null
            }
        } catch (e: Exception) {
            e.message ?: "发送失败"
        }
    }

    /**
     * 构造 Markdown 卡片。
     *
     * 飞书卡片的结构：
     * ```
     * { "config": {...}, "elements": [ { "tag": "markdown", "content": "..." } ] }
     * ```
     * 用 `markdown` 元素而不是 `div`，才能渲染 **粗体**、列表、链接等语法。
     */
    private fun buildMarkdownCard(markdown: String): String {
        return buildJsonObject {
            putJsonObject("config") {
                put("wide_screen_mode", true)
            }
            putJsonObject("header") {
                putJsonObject("title") {
                    put("tag", "plain_text")
                    put("content", "锋锋记事簿")
                }
                put("template", "green")
            }
            putJsonArray("elements") {
                addJsonObject {
                    put("tag", "markdown")
                    put("content", markdown)
                }
            }
        }.toString()
    }

    /**
     * 把飞书错误码翻译成可操作的中文提示。
     * 这些错误 90% 是配置问题，提示必须够具体，否则用户完全无从下手。
     */
    private fun mapError(code: Int, msg: String): String = when (code) {
        230006 -> "应用未开启「机器人」能力：开发者后台 → 应用能力 → 添加「机器人」"
        230013 -> "接收者不在应用「可用范围」内：应用发布 → 可用范围 → 把成员加进去"
        230027 -> "缺少发送消息权限（im:message:send_as_bot），或用户未授权"
        230035 -> "发送被拒绝：可能被对方屏蔽、群已禁言，或受租户沟通权限管控"
        99991400 -> "请求频率超限，稍后再试"
        else -> "飞书消息发送失败（$code）：$msg"
    }
}
