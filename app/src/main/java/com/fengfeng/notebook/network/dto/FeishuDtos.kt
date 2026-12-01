package com.fengfeng.notebook.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// ──────────────────────────────────────────────
// 通用响应包装
// ──────────────────────────────────────────────

@Serializable
data class FeishuResponse<T>(
    val code: Int = 0,
    val msg: String = "",
    val data: T? = null,
) {
    val isSuccess: Boolean get() = code == 0
}

// ──────────────────────────────────────────────
// 应用身份 token
// ──────────────────────────────────────────────

@Serializable
data class TenantTokenRequest(
    @SerialName("app_id") val appId: String,
    @SerialName("app_secret") val appSecret: String,
)

/** 注意：这个接口的 token 在**顶层**，不在 data 里 */
@Serializable
data class TenantTokenResponse(
    val code: Int = 0,
    val msg: String = "",
    @SerialName("tenant_access_token") val tenantAccessToken: String = "",
    /** 有效期（秒） */
    val expire: Long = 0,
)

// ──────────────────────────────────────────────
// 用户身份 OAuth（login 用）
// ──────────────────────────────────────────────

@Serializable
data class OAuthTokenRequest(
    @SerialName("grant_type") val grantType: String,
    @SerialName("client_id") val clientId: String,
    @SerialName("client_secret") val clientSecret: String,
    val code: String,
    @SerialName("redirect_uri") val redirectUri: String,
    @SerialName("code_verifier") val codeVerifier: String,
)

/** v2 接口：token 也在顶层 */
@Serializable
data class OAuthTokenResponse(
    val code: Int = 0,
    val msg: String = "",
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("token_type") val tokenType: String = "",
    @SerialName("expires_in") val expiresIn: Long = 0,
    val error: String = "",
    @SerialName("error_description") val errorDescription: String = "",
    /** v2 失败时也可能返回 data，保留原始结构便于排查 */
    val data: JsonElement? = null,
)

@Serializable
data class UserInfoResponse(
    val code: Int = 0,
    val msg: String = "",
    val data: UserInfoData? = null,
)

@Serializable
data class UserInfoData(
    @SerialName("open_id") val openId: String = "",
    val name: String = "",
    @SerialName("en_name") val enName: String = "",
    @SerialName("avatar_url") val avatarUrl: String = "",
    val mobile: String = "",
)

// ──────────────────────────────────────────────
// 多维表格：字段
// ──────────────────────────────────────────────

@Serializable
data class BitableField(
    @SerialName("field_id") val fieldId: String = "",
    @SerialName("field_name") val fieldName: String = "",
    /** 1=文本 2=数字 3=单选 4=多选 5=日期 7=复选框 11=人员 … */
    val type: Int = 0,
    /** 单选字段的 `property.options` 在这里，用于把新选项补进去 */
    val property: JsonObject? = null,
)

@Serializable
data class FieldListData(
    val items: List<BitableField> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("page_token") val pageToken: String? = null,
)

/** 新增字段的请求体（更新单选 options 时用 type=3 + property.options） */
@Serializable
data class FieldUpdateRequest(
    @SerialName("field_name") val fieldName: String,
    val type: Int,
    val property: JsonObject? = null,
)

@Serializable
data class FieldWrapper(
    val field: BitableField? = null,
)

/** 新建字段（表结构不全时由 App 补建） */
@Serializable
data class FieldCreateRequest(
    @SerialName("field_name") val fieldName: String,
    val type: Int,
    /** 单选字段的候选值 */
    val property: JsonObject? = null,
)

// ──────────────────────────────────────────────
// 多维表格：记录
// ──────────────────────────────────────────────

@Serializable
data class RecordItem(
    @SerialName("record_id") val recordId: String = "",
    val fields: Map<String, JsonElement> = emptyMap(),
    /** 飞书记录自带创建时间（毫秒） */
    @SerialName("created_time") val createdTime: Long = 0L,
    /** 飞书记录自带最后修改时间（毫秒） */
    @SerialName("last_modified_time") val lastModifiedTime: Long = 0L,
)

@Serializable
data class RecordListData(
    val items: List<RecordItem> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("page_token") val pageToken: String? = null,
    val total: Int = 0,
)

/** 单条记录结果（新增/更新） */
@Serializable
data class RecordWrapper(
    val record: RecordItem? = null,
)

/** 删除结果 */
@Serializable
data class DeleteRecordData(
    @SerialName("record_id") val recordId: String = "",
    val deleted: Boolean = false,
)

/** 新增/更新记录的请求体 */
@Serializable
data class RecordFieldsRequest(
    val fields: Map<String, JsonElement>,
)

/** 批量新增记录（一次最多 500 条，选项初始化时用） */
@Serializable
data class RecordBatchCreateRequest(
    val records: List<RecordFieldsRequest>,
)

@Serializable
data class RecordBatchCreateData(
    val records: List<RecordItem> = emptyList(),
)

/** 批量更新记录（一次最多 500 条） */
@Serializable
data class RecordBatchUpdateRequest(
    val records: List<RecordItem> = emptyList(),
)

@Serializable
data class RecordBatchUpdateData(
    val records: List<RecordItem> = emptyList(),
)

/** 批量删除记录（一次最多 500 条） */
@Serializable
data class RecordBatchDeleteRequest(
    val records: List<String> = emptyList(),
)

@Serializable
data class RecordBatchDeleteData(
    val records: List<RecordDeleteResult> = emptyList(),
)

/** 批量删除的单条结果：{"deleted":true,"record_id":"rec..."} */
@Serializable
data class RecordDeleteResult(
    @SerialName("record_id") val recordId: String = "",
    val deleted: Boolean = false,
)

/** 搜索记录的请求体：先只发一个空对象，飞书按默认返回全部字段 */
@Serializable
data class SearchRecordRequest(
    @SerialName("automatic_fields") val automaticFields: Boolean = false,
)

// ──────────────────────────────────────────────
// 素材上传（图片 / 视频 → 多维表格附件字段）
// ──────────────────────────────────────────────

@Serializable
data class MediaUploadData(
    @SerialName("file_token") val fileToken: String = "",
)

@Serializable
data class MediaPrepareRequest(
    @SerialName("file_name") val fileName: String,
    /** 多维表格附件固定 bitable_file */
    @SerialName("parent_type") val parentType: String = "bitable_file",
    /** 多维表格 app_token */
    @SerialName("parent_node") val parentNode: String,
    val size: Long,
)

@Serializable
data class MediaPrepareData(
    @SerialName("upload_id") val uploadId: String = "",
    /** 服务端给的分片大小（通常 4MB） */
    @SerialName("block_size") val blockSize: Int = 0,
    @SerialName("block_num") val blockNum: Int = 0,
)

@Serializable
data class MediaFinishRequest(
    @SerialName("upload_id") val uploadId: String,
    @SerialName("block_num") val blockNum: Int,
)

/** 临时下载链接（有效期约 2 小时，够点开看一次） */
@Serializable
data class MediaTmpUrlsData(
    @SerialName("tmp_download_urls") val items: List<MediaTmpUrl> = emptyList(),
)

@Serializable
data class MediaTmpUrl(
    @SerialName("file_token") val fileToken: String = "",
    @SerialName("tmp_download_url") val url: String = "",
)

// ──────────────────────────────────────────────
// 知识库（wiki 链接 → bitable app_token）
// ──────────────────────────────────────────────

@Serializable
data class WikiNodeResponse(
    val code: Int = 0,
    val msg: String = "",
    val data: WikiNodeData? = null,
)

@Serializable
data class WikiNodeData(
    val node: WikiNode? = null,
)

@Serializable
data class WikiNode(
    @SerialName("obj_token") val objToken: String = "",
    @SerialName("obj_type") val objType: String = "",
    val title: String = "",
)

// ──────────────────────────────────────────────
// 消息
// ──────────────────────────────────────────────

@Serializable
data class SendMessageRequest(
    @SerialName("receive_id") val receiveId: String,
    @SerialName("msg_type") val msgType: String,
    /** JSON 字符串 */
    val content: String,
)

@Serializable
data class SendMessageData(
    @SerialName("message_id") val messageId: String = "",
    @SerialName("msg_type") val msgType: String = "",
)
