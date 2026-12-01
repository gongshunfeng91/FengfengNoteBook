package com.fengfeng.notebook.network

import com.fengfeng.notebook.data.NoteTable
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.sync.Fields
import com.fengfeng.notebook.network.dto.BitableField
import com.fengfeng.notebook.network.dto.FieldCreateRequest
import com.fengfeng.notebook.network.dto.FieldUpdateRequest
import com.fengfeng.notebook.network.dto.MediaFinishRequest
import com.fengfeng.notebook.network.dto.MediaPrepareRequest
import com.fengfeng.notebook.network.dto.RecordBatchCreateRequest
import com.fengfeng.notebook.network.dto.RecordBatchDeleteRequest
import com.fengfeng.notebook.network.dto.RecordBatchUpdateRequest
import com.fengfeng.notebook.network.dto.RecordFieldsRequest
import com.fengfeng.notebook.network.dto.RecordItem
import com.fengfeng.notebook.network.dto.RecordListData
import com.fengfeng.notebook.network.dto.SearchRecordRequest
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 飞书多维表格客户端。
 *
 * 设计要点：
 *  1. **限频**：飞书多维表格接口约 5 QPS，每次写操作后 sleep 260ms
 *  2. **异常映射**：`wrap {}` 把底层异常统一成三种业务异常，上层只处理这三种
 *  3. **错误码翻译**：把常见飞书错误码翻成"去飞书后台做什么"，而不是干巴巴的数字
 */
@Singleton
class FeishuClient @Inject constructor(
    private val api: FeishuApi,
    private val tokens: TenantTokenManager,
    private val config: ConfigRepository,
) {

    companion object {
        /** 每次写操作后的间隔，规避 5 QPS 限频 */
        const val REQUEST_GAP_MS = 260L

        /** 单页拉取上限（飞书限制 500） */
        const val PAGE_SIZE = 500

        /** 塞进 fields 里的飞书记录自带修改时间 */
        const val RECORD_UPDATED_AT = "__record_updated_at__"

        /** 超过这个大小走分片上传 */
        const val MAX_SIMPLE_UPLOAD = 20L * 1024 * 1024

        /** 飞书字段类型 */
        const val FIELD_TYPE_TEXT = 1
        const val FIELD_TYPE_NUMBER = 2
        const val FIELD_TYPE_SELECT = 3

        private const val PARENT_TYPE_BITABLE = "bitable_file"

        private val TEXT_PLAIN = "text/plain".toMediaType()
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
    }

    private suspend fun bearer(): String = tokens.bearer(tokens.getToken())

    /** 解析当前配置里的 (app_token, table_id)；缺一不可 */
    private suspend fun target(table: NoteTable): Pair<String, String> {
        val appToken = config.appTokenNow()
        if (appToken.isBlank()) throw FeishuAuthException("未配置多维表格 app_token")
        val tableId = config.tableIdNow(table)
        if (tableId.isBlank()) throw FeishuAuthException("「${table.label}」还没配置 table_id")
        return appToken to tableId
    }

    // ────────────────────────────────────────
    // 字段
    // ────────────────────────────────────────

    /**
     * 读取一张表的全部字段（用于检测结构是否和 App 对得上）。
     *
     * ⚠️ 飞书在 `has_more=false` 时仍可能返回非空 `page_token`（值是最后一个字段 id），
     * 只看 page_token 会一直重复请求同一页——这也是之前同步"一直转圈"的原因。
     */
    suspend fun listFields(table: NoteTable): List<BitableField> = wrap {
        val (appToken, tableId) = target(table)
        val out = ArrayList<BitableField>()
        var pageToken: String? = null
        var page = 0

        while (page < 20) {
            val resp = api.listFields(bearer(), appToken, tableId, 200, pageToken)
            if (resp.code != 0) throw mapError(resp.code, resp.msg)

            val data = resp.data ?: break
            out.addAll(data.items)
            page++

            if (!data.hasMore) break
            val next = data.pageToken
            if (next.isNullOrBlank() || next == pageToken) break
            pageToken = next
        }
        out
    }

    /**
     * 缺列时补建（新建的表往往只有第一列「序号」）。
     * @param options 单选字段的候选值，为空则不预置
     * @return true 表示确实新建了
     */
    suspend fun ensureField(
        table: NoteTable,
        fieldName: String,
        type: Int,
        options: List<String> = emptyList(),
    ): Boolean = wrap {
        val exists = listFields(table).any { it.fieldName == fieldName }
        if (exists) return@wrap false
        createField(table, fieldName, type, options)
        true
    }

    /** 直接新建字段（不做存在性检查，调用方保证确实缺） */
    suspend fun createField(
        table: NoteTable,
        fieldName: String,
        type: Int,
        options: List<String> = emptyList(),
    ): Boolean = wrap {
        val (appToken, tableId) = target(table)
        val property = if (type == FIELD_TYPE_SELECT && options.isNotEmpty()) {
            buildJsonObject {
                put("options", buildJsonArray {
                    options.distinct().forEach { add(buildJsonObject { put("name", it) }) }
                })
            }
        } else {
            null
        }

        val resp = api.createField(
            bearer = bearer(),
            appToken = appToken,
            tableId = tableId,
            body = FieldCreateRequest(fieldName = fieldName, type = type, property = property),
        )
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        true
    }

    /** 直接修改字段类型；表结构检测修复单选字段用 */
    suspend fun updateFieldType(
        table: NoteTable,
        fieldId: String,
        fieldName: String,
        type: Int,
        options: List<String> = emptyList(),
    ): Boolean = wrap {
        val (appToken, tableId) = target(table)
        val property = if (type == FIELD_TYPE_SELECT && options.isNotEmpty()) {
            buildJsonObject {
                put("options", buildJsonArray {
                    options.distinct().forEach { add(buildJsonObject { put("name", it) }) }
                })
            }
        } else {
            null
        }
        val resp = api.updateField(
            bearer = bearer(),
            appToken = appToken,
            tableId = tableId,
            fieldId = fieldId,
            body = FieldUpdateRequest(fieldName = fieldName, type = type, property = property),
        )
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        true
    }

    /** 删除字段；表结构检测清理多余列用 */
    suspend fun deleteField(
        table: NoteTable,
        fieldName: String,
    ): Boolean = wrap {
        val (appToken, tableId) = target(table)
        val field = listFields(table).firstOrNull { it.fieldName == fieldName }
            ?: return@wrap false
        val resp = api.deleteField(bearer(), appToken, tableId, field.fieldId)
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        true
    }

    /**
     * 把本地新增的选项补进某个单选字段的 options。
     *
     * 飞书单选字段只接受**已存在**的选项值，不先补 options 就整条记录写入失败。
     * 只在有新值时调用，返回 true 表示确实改过字段。
     */
    suspend fun ensureSelectOptions(
        table: NoteTable,
        fieldName: String,
        values: List<String>,
    ): Boolean = wrap {
        val wanted = values.filter { it.isNotBlank() }.distinct()
        if (wanted.isEmpty()) return@wrap false

        val field = listFields(table).firstOrNull { it.fieldName == fieldName }
            ?: throw FeishuPermissionException("「${table.label}」缺少字段「$fieldName」")
        if (field.type != 3) return@wrap false

        val existing = (field.property?.get("options") as? JsonArray).orEmpty()
            .mapNotNull {
                ((it as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
            }
        val missing = wanted.filter { it !in existing }
        if (missing.isEmpty()) return@wrap false

        val options = buildJsonArray {
            existing.forEach { add(buildJsonObject { put("name", it) }) }
            missing.forEach { add(buildJsonObject { put("name", it) }) }
        }
        val (appToken, tableId) = target(table)
        val resp = api.updateField(
            bearer = bearer(),
            appToken = appToken,
            tableId = tableId,
            fieldId = field.fieldId,
            body = FieldUpdateRequest(
                fieldName = fieldName,
                type = 3,
                property = buildJsonObject { put("options", options) },
            ),
        )
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        true
    }

    // ────────────────────────────────────────
    // 素材上传（图片 / 视频，挂到多维表格附件字段）
    // ────────────────────────────────────────

    /** ≤20MB 一次性上传 */
    suspend fun uploadMediaAll(file: File, fileName: String): String = wrap {
        val appToken = appTokenOrThrow()
        val resp = api.uploadMediaAll(
            bearer = bearer(),
            fileName = fileName.toRequestBody(TEXT_PLAIN),
            parentType = PARENT_TYPE_BITABLE.toRequestBody(TEXT_PLAIN),
            parentNode = appToken.toRequestBody(TEXT_PLAIN),
            size = file.length().toString().toRequestBody(TEXT_PLAIN),
            file = MultipartBody.Part.createFormData("file", fileName, file.asRequestBody(OCTET_STREAM)),
        )
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        resp.data?.fileToken?.takeIf { it.isNotBlank() }
            ?: throw FeishuNetworkException("上传成功但没有返回 file_token")
    }

    /** 分片上传：预上传，返回 (upload_id, block_size, block_num) */
    suspend fun mediaPrepare(fileName: String, size: Long): Triple<String, Int, Int> = wrap {
        val resp = api.mediaPrepare(
            bearer = bearer(),
            body = MediaPrepareRequest(
                fileName = fileName,
                parentNode = appTokenOrThrow(),
                size = size,
            ),
        )
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        val data = resp.data ?: throw FeishuNetworkException("预上传失败：没有返回数据")
        if (data.uploadId.isBlank() || data.blockSize <= 0 || data.blockNum <= 0) {
            throw FeishuNetworkException("预上传返回的分片参数异常")
        }
        Triple(data.uploadId, data.blockSize, data.blockNum)
    }

    /** 分片上传：上传第 [seq] 片（从 0 开始） */
    suspend fun mediaUploadPart(uploadId: String, seq: Int, bytes: ByteArray) = wrap {
        val resp = api.mediaUploadPart(
            bearer = bearer(),
            uploadId = uploadId.toRequestBody(TEXT_PLAIN),
            seq = seq.toString().toRequestBody(TEXT_PLAIN),
            size = bytes.size.toString().toRequestBody(TEXT_PLAIN),
            file = MultipartBody.Part.createFormData(
                "file", "part_$seq", bytes.toRequestBody(OCTET_STREAM),
            ),
        )
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        Unit
    }

    /** 分片上传：收尾，返回 file_token */
    suspend fun mediaFinish(uploadId: String, blockNum: Int): String = wrap {
        val resp = api.mediaFinish(bearer(), MediaFinishRequest(uploadId, blockNum))
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        resp.data?.fileToken?.takeIf { it.isNotBlank() }
            ?: throw FeishuNetworkException("分片上传完成但没有返回 file_token")
    }

    /**
     * 取附件的临时下载链接（有效期约 2 小时）。
     * 图片/视频点开查看用，App 不落盘、不缓存。
     */
    suspend fun tmpDownloadUrls(fileTokens: List<String>): Map<String, String> = wrap {
        val tokens = fileTokens.filter { it.isNotBlank() }.distinct().take(100)
        if (tokens.isEmpty()) return@wrap emptyMap()

        val resp = api.tmpDownloadUrls(bearer(), tokens)
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        resp.data?.items.orEmpty()
            .filter { it.url.isNotBlank() }
            .associate { it.fileToken to it.url }
    }

    private suspend fun appTokenOrThrow(): String =
        config.appTokenNow().takeIf { it.isNotBlank() }
            ?: throw FeishuAuthException("未配置多维表格 app_token")

    // ────────────────────────────────────────
    // 记录 CRUD
    // ────────────────────────────────────────

    /** 新增一条记录，返回 record_id */
    suspend fun createRecord(table: NoteTable, fields: Map<String, JsonElement>): String = wrap {
        val (appToken, tableId) = target(table)
        val resp = api.createRecord(bearer(), appToken, tableId, RecordFieldsRequest(fields))
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        resp.data?.record?.recordId?.takeIf { it.isNotBlank() }
            ?: throw FeishuNetworkException("新增记录成功但没有返回 record_id")
    }

    /**
     * 批量新增记录（每批最多 500 条），返回与入参同序的 record_id。
     * 选项表初始化时用它：单条 POST 要 3~7 秒，57 条串行要几分钟。
     */
    suspend fun batchCreateRecords(
        table: NoteTable,
        fieldsList: List<Map<String, JsonElement>>,
    ): List<String> = wrap {
        if (fieldsList.isEmpty()) return@wrap emptyList()

        val (appToken, tableId) = target(table)
        val out = ArrayList<String>()

        fieldsList.chunked(500).forEach { chunk ->
            val resp = api.batchCreateRecords(
                bearer = bearer(),
                appToken = appToken,
                tableId = tableId,
                body = RecordBatchCreateRequest(chunk.map { RecordFieldsRequest(it) }),
            )
            if (resp.code != 0) throw mapError(resp.code, resp.msg)
            out.addAll(resp.data?.records.orEmpty().map { it.recordId })
            delay(REQUEST_GAP_MS)
        }
        out
    }

    /** 选项表补列：只查一次字段，缺什么建什么 */
    suspend fun ensureOptionFields(table: NoteTable, hasUsage: Boolean) = wrap {
        val existing = listFields(table).map { it.fieldName }.toSet()
        if (Fields.OPTION_NAME !in existing) {
            createField(table, Fields.OPTION_NAME, FIELD_TYPE_TEXT)
        }
        if (Fields.OPTION_SORT !in existing) {
            createField(table, Fields.OPTION_SORT, FIELD_TYPE_NUMBER)
        }
        if (Fields.UUID !in existing) {
            createField(table, Fields.UUID, FIELD_TYPE_TEXT)
        }
        if (hasUsage && Fields.OPTION_USAGE !in existing) {
            createField(table, Fields.OPTION_USAGE, FIELD_TYPE_SELECT)
        }
        Unit
    }

    /** 批量更新记录；每批最多 500 条，返回成功更新的 record_id */
    suspend fun batchUpdateRecords(
        table: NoteTable,
        updates: List<Pair<String, Map<String, JsonElement>>>,
    ): Set<String> = wrap {
        if (updates.isEmpty()) return@wrap emptySet()
        val (appToken, tableId) = target(table)
        val updated = mutableSetOf<String>()
        updates.chunked(500).forEach { chunk ->
            val resp = api.batchUpdateRecords(
                bearer = bearer(),
                appToken = appToken,
                tableId = tableId,
                body = RecordBatchUpdateRequest(
                    records = chunk.map { (recordId, fields) ->
                        RecordItem(recordId = recordId, fields = fields)
                    },
                ),
            )
            if (resp.code != 0) throw mapError(resp.code, resp.msg)
            updated += resp.data?.records?.map { it.recordId }.orEmpty()
            delay(REQUEST_GAP_MS)
        }
        updated.ifEmpty { updates.map { it.first }.toSet() }
    }

    /** 批量删除记录；云端的 record_id 已不存在视为成功 */
    suspend fun batchDeleteRecords(
        table: NoteTable,
        recordIds: List<String>,
    ): Set<String> = wrap {
        if (recordIds.isEmpty()) return@wrap emptySet()
        val (appToken, tableId) = target(table)
        val deleted = mutableSetOf<String>()
        recordIds.chunked(500).forEach { chunk ->
            val resp = api.batchDeleteRecords(
                bearer = bearer(),
                appToken = appToken,
                tableId = tableId,
                body = RecordBatchDeleteRequest(chunk),
            )
            when {
                resp.code == 0 -> deleted += resp.data?.records.orEmpty()
                    .map { it.recordId }
                    .filter { it.isNotBlank() }
                    .ifEmpty { chunk }
                // 批量接口只要有一条已不存在就整体报错，退回逐条删，不存在的也算成功
                isRecordMissing(resp.code) -> chunk.forEach { id ->
                    if (deleteOneIgnoringMissing(appToken, tableId, id)) deleted += id
                }
                else -> throw mapError(resp.code, resp.msg)
            }
            delay(REQUEST_GAP_MS)
        }
        deleted
    }

    /** 更新一条记录 */
    suspend fun updateRecord(table: NoteTable, recordId: String, fields: Map<String, JsonElement>) = wrap {
        val (appToken, tableId) = target(table)
        val resp = api.updateRecord(
            bearer(), appToken, tableId, recordId, RecordFieldsRequest(fields),
        )
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        delay(REQUEST_GAP_MS)
        Unit
    }

    /** 删除一条记录（记录已不存在视为成功，保持幂等） */
    suspend fun deleteRecord(table: NoteTable, recordId: String): Boolean = wrap {
        val (appToken, tableId) = target(table)
        val resp = api.deleteRecord(bearer(), appToken, tableId, recordId)
        if (resp.code == 0) {
            delay(REQUEST_GAP_MS)
            return@wrap true
        }
        // 记录不存在（1254043 record not found 等）也算删除成功
        if (isRecordMissing(resp.code)) return@wrap true
        throw mapError(resp.code, resp.msg)
    }

    /**
     * 分页拉取记录。
     *
     * @return null 表示"还有更多页但已达页数上限"，调用方据此**放弃**本轮合并，
     *         避免只拿到一部分就误删本地数据。
     */
    suspend fun fetchAllRecords(
        table: NoteTable,
        maxPages: Int = 20,
    ): List<Map<String, JsonElement>>? = wrap {
        val (appToken, tableId) = target(table)
        val out = ArrayList<Map<String, JsonElement>>()
        var pageToken: String? = null
        var page = 0
        var more = true

        while (more && page < maxPages) {
            val resp = api.searchRecords(
                bearer = bearer(),
                appToken = appToken,
                tableId = tableId,
                pageSize = PAGE_SIZE,
                pageToken = pageToken,
                body = SearchRecordRequest(),
            )
            if (resp.code != 0) throw mapError(resp.code, resp.msg)

            val data: RecordListData = resp.data ?: break
            data.items.forEach { item ->
                out.add(
                    item.fields + mapOf(
                        "__record_id__" to JsonPrimitive(item.recordId),
                        RECORD_UPDATED_AT to JsonPrimitive(item.lastModifiedTime),
                    ),
                )
            }
            page++
            more = data.hasMore
            pageToken = data.pageToken
        }

        // 还有下一页却已经到页数上限 → 没拉全，调用方应放弃本轮合并
        if (more) null else out
    }

    // ────────────────────────────────────────
    // wiki 链接
    // ────────────────────────────────────────

    /**
     * 用户可能把 wiki 链接里的 token 填进 app_token。
     * wiki 节点不能直接读写，要换成它指向的多维表格 app_token。
     */
    suspend fun resolveWikiToken(wikiToken: String): String = wrap {
        val resp = api.getWikiNode(bearer(), wikiToken)
        if (resp.code != 0) throw mapError(resp.code, resp.msg)
        val node = resp.data?.node ?: throw FeishuAuthException("wiki 节点不存在或无权访问")
        if (node.objType != "bitable") {
            throw FeishuAuthException("这个 wiki 节点是 ${node.objType}，不是多维表格")
        }
        node.objToken
    }

    // ────────────────────────────────────────
    // 内部工具
    // ────────────────────────────────────────

    /** 统一异常映射：业务异常透传，其余包装成网络异常 */
    private suspend fun <T> wrap(block: suspend () -> T): T = try {
        block()
    } catch (e: FeishuAuthException) {
        throw e
    } catch (e: FeishuPermissionException) {
        throw e
    } catch (e: FeishuNetworkException) {
        throw e
    } catch (e: Exception) {
        throw FeishuNetworkException("网络异常：${e.message}", e)
    }

    /**
     * 飞书错误码 → 可操作的中文提示。
     *
     * 99991663 = 应用 token 失效（换 token 后重试一次即可）；
     * 其余 99991xxx 基本都是权限/配置问题，直接告诉用户去改什么。
     */
    /**
     * 记录已不存在（重复删除 / 别的端已删）。
     *
     * 多维表格真实的「record not found」是 1254043，早年这里只覆盖 1254000..1254009，
     * 导致删掉的记录每次同步都报错、待同步数永远消不掉。
     */
    private fun isRecordMissing(code: Int): Boolean =
        code in 1254000..1254009 || code == 1254043

    /** 逐条删除，记录不存在也算成功；其它错误照常抛出 */
    private suspend fun deleteOneIgnoringMissing(
        appToken: String,
        tableId: String,
        recordId: String,
    ): Boolean {
        val resp = api.deleteRecord(bearer(), appToken, tableId, recordId)
        delay(REQUEST_GAP_MS)
        if (resp.code == 0 || isRecordMissing(resp.code)) return true
        throw mapError(resp.code, resp.msg)
    }

    private fun mapError(code: Int, msg: String): Exception = when (code) {
        99991663, 99991661 -> FeishuNetworkException("应用凭证已失效，请重试")
        99991672 -> FeishuAuthException(
            "应用缺少多维表格权限（bitable:app）。\n" +
                "去飞书开放平台 → 权限管理 开通后重新发布应用。"
        )
        91402, 91403 -> FeishuPermissionException(
            "没有这张表的编辑权限。\n" +
                "请把这个应用添加为多维表格的「可编辑」协作者。"
        )
        1254001, 1254004, 1254005 -> FeishuPermissionException("记录或数据表不存在：$msg")
        1254043 -> FeishuNetworkException("记录已不存在（可能已在别处删除）：$msg")
        1254290 -> FeishuNetworkException("请求过于频繁，稍后再试")
        else -> FeishuAuthException("飞书接口返回错误（$code）：$msg")
    }
}
