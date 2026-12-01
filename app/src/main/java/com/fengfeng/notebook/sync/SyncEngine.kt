package com.fengfeng.notebook.sync

import android.content.Context
import android.util.Log
import com.fengfeng.notebook.data.NoteTable
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.FishingDao
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.OptionKind
import com.fengfeng.notebook.data.db.OptionRepository
import com.fengfeng.notebook.data.db.OptionSeeds
import com.fengfeng.notebook.data.db.SocialDao
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.network.FeishuAuthException
import com.fengfeng.notebook.network.FeishuClient
import com.fengfeng.notebook.network.FeishuPermissionException
import com.fengfeng.notebook.notification.NotificationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** 云端 → 本地的同步进度 */
data class SyncProgress(
    val done: Int = 0,
    val total: Int = 0,
    val label: String = "",
) {
    val fraction: Float get() = if (total > 0) done.toFloat() / total else 0f
}

/** 一次同步的结果 */
data class SyncReport(
    val pushed: Int = 0,
    val pulled: Int = 0,
    val failed: Int = 0,
    /** 没配置表 ID 而跳过的模块 */
    val skipped: List<String> = emptyList(),
    /** 致命错误（配置/权限），出现即中止 */
    val fatalError: String? = null,
) {
    val total: Int get() = pushed + pulled

    fun summary(): String = when {
        fatalError != null -> fatalError
        failed > 0 && pushed == 0 && pulled == 0 -> "同步失败：$failed 条"
        failed > 0 -> "上传 $pushed · 下载 $pulled · 失败 $failed"
        pulled > 0 && pushed == 0 -> "已从云端下载 $pulled 条"
        pushed > 0 && pulled == 0 -> "已上传到云端 $pushed 条"
        pushed == 0 && pulled == 0 -> "没有需要同步的改动"
        else -> "上传 $pushed · 下载 $pulled"
    }
}

/**
 * 单向同步引擎。
 *
 * - 默认：本地 → 云端（保存后、后台定时、首页同步）
 * - 手动：云端 → 本地（「我的 → 从云端同步到本地」）
 *
 * 拉取原则：
 *  - 按唯一ID匹配；云端没ID就本地新建并回写
 *  - 本地脏数据不覆盖，等用户下次主动上传
 *  - 云端删除不删本地
 */
@Singleton
class SyncEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: FeishuClient,
    private val config: ConfigRepository,
    private val options: OptionRepository,
    private val checker: TableChecker,
    private val ledgerDao: LedgerDao,
    private val exerciseDao: ExerciseDao,
    private val socialDao: SocialDao,
    private val fishingDao: FishingDao,
    private val birthdayDao: BirthdayDao,
    private val notifications: NotificationService,
) {

    private val adapters: List<TableAdapter> = listOf(
        LedgerAdapter(ledgerDao),
        ExerciseAdapter(exerciseDao),
        SocialAdapter(socialDao),
        FishingAdapter(fishingDao),
        BirthdayAdapter(birthdayDao),
    )

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var isRunning: Boolean = false
        private set

    /**
     * 新增/修改/删除后的即时上传信号。
     *
     * 用单消费者队列而不是「取消上一个 Job」：同步进行中又发生改动时，
     * 只会在当前这轮结束后补跑一次，不会把正在发的网络请求打断
     * （否则可能出现云端已建记录、本地没拿到 record_id 的重复数据）。
     */
    private val trigger = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (signal in trigger) {
                // 还没配置飞书应用/token：静默跳过，不能每存一条就弹一次同步失败
                if (configError() != null) continue
                runCatching { syncToCloud(checkStructure = false) }
                    .onSuccess { report -> notifyIfProblem(report) }
                    .onFailure { Log.w(TAG, "后台同步失败：${it.message}") }
            }
        }
    }

    /** 保存/删除后立刻推一次云端；成功静默，失败才发通知 */
    fun syncSoon() {
        trigger.trySend(Unit)
    }

    private suspend fun notifyIfProblem(report: SyncReport) {
        if (report.fatalError == null && report.failed == 0) return
        runCatching {
            SyncNotifier(context).notifyProblem(report)
            notifications.record(
                title = "同步失败",
                message = if (report.fatalError != null) {
                    report.fatalError
                } else {
                    "有 ${report.failed} 条记录同步失败，打开 App 查看原因"
                },
                isError = true,
            )
        }.onFailure { Log.w(TAG, "同步失败通知发送失败：${it.message}") }
    }

    /** 首页同步：只推本地到云端，并先检测表结构 */
    suspend fun syncToCloud(
        checkStructure: Boolean = true,
        onProgress: (String) -> Unit = {},
    ): SyncReport = mutex.withLock {
        isRunning = true
        try {
            val configIssue = configError()
            if (configIssue != null) return@withLock SyncReport(fatalError = configIssue)
            if (checkStructure) {
                val structureError = structureError()
                if (structureError != null) {
                    return@withLock SyncReport(fatalError = structureError)
                }
            }
            pushAll(onProgress, ensureFields = !checkStructure)
        } finally {
            isRunning = false
        }
    }

    /** 手动从云端拉取；不推本地、不检测表结构、不删本地 */
    suspend fun syncFromCloud(
        onProgress: (SyncProgress) -> Unit = {},
    ): SyncReport = mutex.withLock {
        isRunning = true
        try {
            val configIssue = configError()
            if (configIssue != null) return@withLock SyncReport(fatalError = configIssue)
            pullAll { done, total, label -> onProgress(SyncProgress(done, total, label)) }
        } finally {
            isRunning = false
        }
    }

    private suspend fun configError(): String? = when {
        config.appIdNow().isBlank() || config.appSecretNow().isBlank() ->
            "还没有配置飞书应用，去「我的 → 飞书应用」填写"

        config.appTokenNow().isBlank() -> "还没有配置多维表格 token"
        else -> null
    }

    private suspend fun structureError(): String? {
        val structure = checker.check(repair = false)
        if (structure.fatal != null) return structure.fatal
        if (structure.missingFields.isEmpty() && structure.typeMismatch.isEmpty()) return null

        val detail = buildString {
            if (structure.missingFields.isNotEmpty()) {
                append("缺字段 ").append(structure.missingFields.size).append(" 个（")
                append(structure.missingFields.take(3).joinToString("、"))
                if (structure.missingFields.size > 3) append(" 等")
                append("）")
            }
            if (structure.typeMismatch.isNotEmpty()) {
                if (isNotEmpty()) append("；")
                append("类型不符 ").append(structure.typeMismatch.size).append(" 处")
            }
        }
        return "表结构不完整：$detail。去「我的 → 检测并补建表结构」补齐后再同步"
    }

    private suspend fun pushAll(
        onProgress: (String) -> Unit,
        ensureFields: Boolean,
    ): SyncReport {
        var pushed = 0
        var failed = 0
        val skipped = mutableListOf<String>()

        // 选项表：只推本地脏数据
        for ((kind, table) in OptionKind.tableOf) {
            if (config.tableIdNow(table).isBlank()) {
                skipped += table.label
                continue
            }
            onProgress("正在上传「${table.label}」…")

            val hasUsage = kind == OptionKind.LEDGER_CATEGORY
            try {
                if (ensureFields) {
                    client.ensureOptionFields(table, hasUsage)
                }
            } catch (e: FeishuAuthException) {
                return SyncReport(pushed, 0, failed, skipped, e.message)
            } catch (e: FeishuPermissionException) {
                return SyncReport(pushed, 0, failed, skipped, e.message)
            } catch (e: Exception) {
                failed++
                Log.w(TAG, "补建选项表列失败：${e.message}")
                continue
            }

            val dirty = options.dirty(kind)
            val newOptions = dirty.filter { it.remoteId.isNullOrBlank() }.toMutableList()
            val changedOptions = dirty.filterNot { it.remoteId.isNullOrBlank() }.toMutableList()

            // 本地新增项先按业务键查云端，避免预置项被重复推上去
            if (newOptions.isNotEmpty()) {
                val remote = fetchRemote(table, skipped)
                if (remote != null) {
                    val remoteByKey = mutableMapOf<String, Pair<String, String>>()
                    remote.forEach { raw ->
                        val name = raw.textOrEmpty(Fields.OPTION_NAME).trim()
                        if (name.isBlank()) return@forEach
                        val usage = if (hasUsage) {
                            options.normalizeUsage(
                                kind,
                                raw.textOrEmpty(Fields.OPTION_USAGE),
                                name,
                            )
                        } else {
                            ""
                        }
                        val key = optionBusinessKey(kind, name, usage)
                        if (key !in remoteByKey) {
                            remoteByKey[key] = raw.textOrEmpty(RECORD_ID) to raw.textOrEmpty(Fields.UUID)
                        }
                    }
                    val matched = newOptions.filter { item ->
                        val usage = if (hasUsage) {
                            options.normalizeUsage(kind, item.usageType, item.name)
                        } else {
                            ""
                        }
                        val hit = remoteByKey[optionBusinessKey(kind, item.name.trim(), usage)]
                        if (hit != null && hit.first.isNotBlank()) {
                            val uuid = hit.second.ifBlank { item.uuid }
                            options.bindRemote(item, uuid, hit.first)
                            changedOptions += item.copy(uuid = uuid, remoteId = hit.first)
                            true
                        } else {
                            false
                        }
                    }
                    newOptions.removeAll { matched.any { m -> m.id == it.id } }
                } else {
                    failed += newOptions.size
                    newOptions.forEach { options.markError(it.id, "读取云端选项表失败，暂不新增") }
                    newOptions.clear()
                }
            }

            if (newOptions.isNotEmpty()) {
                try {
                    val payload = newOptions.map { item ->
                        buildJsonObject {
                            put(Fields.UUID, item.uuid)
                            put(Fields.OPTION_NAME, item.name)
                            put(Fields.OPTION_SORT, item.sortOrder)
                            if (hasUsage) {
                                put(
                                    Fields.OPTION_USAGE,
                                    options.normalizeUsage(kind, item.usageType, item.name),
                                )
                            }
                        }
                    }
                    val ids = client.batchCreateRecords(table, payload)
                    newOptions.forEachIndexed { index, item ->
                        ids.getOrNull(index)?.let { options.markPushed(item.id, it) }
                    }
                    pushed += ids.size
                } catch (e: FeishuAuthException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: FeishuPermissionException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: Exception) {
                    failed += newOptions.size
                    newOptions.forEach { options.markError(it.id, e.message ?: "上传失败") }
                }
            }

            if (changedOptions.isNotEmpty()) {
                try {
                    val updates = changedOptions.map { item ->
                        val fields = buildJsonObject {
                            put(Fields.UUID, item.uuid)
                            put(Fields.OPTION_NAME, item.name)
                            put(Fields.OPTION_SORT, item.sortOrder)
                            if (hasUsage) {
                                put(
                                    Fields.OPTION_USAGE,
                                    options.normalizeUsage(kind, item.usageType, item.name),
                                )
                            }
                        }
                        item.remoteId!! to fields
                    }
                    val okIds = client.batchUpdateRecords(table, updates)
                    changedOptions.forEach { item ->
                        if (item.remoteId in okIds) {
                            options.markPushed(item.id, item.remoteId!!)
                            pushed++
                        } else {
                            failed++
                            options.markError(item.id, "批量更新未返回成功")
                        }
                    }
                } catch (e: FeishuAuthException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: FeishuPermissionException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: Exception) {
                    failed += changedOptions.size
                    changedOptions.forEach { options.markError(it.id, e.message ?: "上传失败") }
                }
            }
        }

        // 业务表：只推本地脏数据
        val ensured = mutableSetOf<String>()
        for (adapter in adapters) {
            if (config.tableIdNow(adapter.table).isBlank()) {
                if (adapter.table.label !in skipped) skipped += adapter.table.label
                continue
            }
            val rawDirty = adapter.dirty()
            if (rawDirty.isEmpty()) continue

            // 修复历史数据：勾了「同时删云端」但状态被误改回 DIRTY 的行，恢复成墓碑，
            // 否则会被当成「待更新」去改一条已经不存在的记录
            val brokenDeletes = rawDirty.filter {
                it.deleteRemote && it.syncState != SyncState.DELETED
            }
            brokenDeletes.forEach { adapter.markDeleteError(it.id, null) }
            val dirty = if (brokenDeletes.isEmpty()) rawDirty else adapter.dirty()

            onProgress("正在上传「${adapter.table.label}」…")
            if (dirty.any { it.syncState != SyncState.DELETED }) {
                ensureSelectOptions(adapter.table, ensured)
            }

            val toDelete = dirty.filter { it.syncState == SyncState.DELETED && it.deleteRemote }
            val toCreate = dirty.filter {
                it.syncState != SyncState.DELETED && it.remoteId.isNullOrBlank()
            }
            val toUpdate = dirty.filter {
                it.syncState != SyncState.DELETED && !it.remoteId.isNullOrBlank()
            }

            if (toCreate.isNotEmpty()) {
                try {
                    val ids = client.batchCreateRecords(
                        adapter.table,
                        toCreate.map { it.toFields() },
                    )
                    toCreate.forEachIndexed { index, row ->
                        val id = ids.getOrNull(index)
                        if (id != null) {
                            adapter.markPushed(row.id, id)
                            pushed++
                        } else {
                            failed++
                            adapter.markError(row.id, "批量新增未返回成功")
                        }
                    }
                } catch (e: FeishuAuthException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: FeishuPermissionException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: Exception) {
                    failed += toCreate.size
                    toCreate.forEach { adapter.markError(it.id, e.message ?: "上传失败") }
                }
            }

            if (toUpdate.isNotEmpty()) {
                try {
                    val updates = toUpdate.map { row -> row.remoteId!! to row.toFields() }
                    val okIds = client.batchUpdateRecords(adapter.table, updates)
                    toUpdate.forEach { row ->
                        if (row.remoteId in okIds) {
                            adapter.markPushed(row.id, row.remoteId!!)
                            pushed++
                        } else {
                            failed++
                            adapter.markError(row.id, "批量更新未返回成功")
                        }
                    }
                } catch (e: FeishuAuthException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: FeishuPermissionException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: Exception) {
                    failed += toUpdate.size
                    toUpdate.forEach { adapter.markError(it.id, e.message ?: "上传失败") }
                }
            }

            if (toDelete.isNotEmpty()) {
                try {
                    val ids = toDelete.mapNotNull { it.remoteId }
                    val okIds = client.batchDeleteRecords(adapter.table, ids)
                    toDelete.forEach { row ->
                        if (row.remoteId == null || row.remoteId in okIds) {
                            adapter.deleteLocal(row.id)
                            pushed++
                        } else {
                            failed++
                            adapter.markDeleteError(row.id, "批量删除未返回成功")
                        }
                    }
                } catch (e: FeishuAuthException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: FeishuPermissionException) {
                    return SyncReport(pushed, 0, failed, skipped, e.message)
                } catch (e: Exception) {
                    failed += toDelete.size
                    toDelete.forEach { adapter.markDeleteError(it.id, e.message ?: "删除失败") }
                }
            }
        }

        if (failed == 0) config.markSynced()
        return SyncReport(pushed, 0, failed, skipped)
    }

    private suspend fun pullAll(onProgress: (Int, Int, String) -> Unit): SyncReport {
        var failed = 0
        val skipped = mutableListOf<String>()
        val optionRows = mutableListOf<OptionRemoteRow>()
        val businessRows = mutableListOf<BusinessRemoteRow>()
        val seenOptionKeys = mutableSetOf<String>()
        val cloudOptionKeys = mutableMapOf<String, MutableSet<String>>()

        // 第一阶段：先读取全部云端数据，得到准确总数
        onProgress(0, 0, "正在统计云端数据量…")
        for ((kind, table) in OptionKind.tableOf) {
            if (config.tableIdNow(table).isBlank()) {
                skipped += table.label
                continue
            }
            val remote = fetchRemote(table, skipped)
            if (remote == null) {
                failed++
                continue
            }
            remote.forEach { raw ->
                val recordId = raw.textOrEmpty(RECORD_ID)
                val name = raw.textOrEmpty(Fields.OPTION_NAME).trim()
                if (recordId.isNotBlank() && name.isNotBlank()) {
                    val usage = if (kind == com.fengfeng.notebook.data.db.OptionKind.LEDGER_CATEGORY) {
                        options.normalizeUsage(
                            kind,
                            raw.textOrEmpty(Fields.OPTION_USAGE),
                            name,
                        )
                    } else {
                        ""
                    }
                    val key = optionBusinessKey(kind, name, usage)
                    cloudOptionKeys.getOrPut(kind) { mutableSetOf() } += key
                    if (seenOptionKeys.add(key)) {
                        optionRows += OptionRemoteRow(kind, table, recordId, raw)
                    } else {
                        // 云端重复行：只跳过，不删除云端数据
                        skipped += "${table.label} · 重复项 $name"
                    }
                }
            }
            onProgress(0, 0, "已读取「${table.label}」${remote.size} 条")
        }

        for (adapter in adapters) {
            if (config.tableIdNow(adapter.table).isBlank()) {
                skipped += adapter.table.label
                continue
            }
            val remote = fetchRemote(adapter.table, skipped)
            if (remote == null) {
                failed++
                continue
            }
            remote.forEach { raw ->
                val recordId = raw.textOrEmpty(RECORD_ID)
                if (recordId.isNotBlank()) {
                    businessRows += BusinessRemoteRow(adapter, recordId, raw)
                }
            }
            onProgress(0, 0, "已读取「${adapter.table.label}」${remote.size} 条")
        }

        val total = optionRows.size + businessRows.size
        if (total == 0) {
            onProgress(0, 0, "云端暂无数据")
            if (failed == 0) config.markSynced()
            return SyncReport(0, 0, failed, skipped)
        }
        onProgress(0, total, "云端共 $total 条，准备写入本地…")

        // 第二阶段：先写本地，内存里记录 UUID -> record_id 映射
        var done = 0
        var pulled = 0
        val uuidWriteBacks = mutableMapOf<NoteTable, MutableList<Pair<String, Map<String, JsonElement>>>>()

        for (row in optionRows) {
            val table = row.table
            val name = row.raw.textOrEmpty(Fields.OPTION_NAME).trim()
            val usage = if (row.kind == OptionKind.LEDGER_CATEGORY) {
                options.normalizeUsage(
                    row.kind,
                    row.raw.textOrEmpty(Fields.OPTION_USAGE),
                    name,
                )
            } else {
                ""
            }
            val localUuid = if (row.raw.textOrEmpty(Fields.UUID).isBlank()) {
                options.findByBusinessKey(row.kind, name, usage)?.uuid
            } else {
                null
            }
            val uuid = localUuid?.takeIf { it.isNotBlank() }
                ?: resolveUuid(row.raw, row.recordId, table)
            val fields = row.raw.withUuid(uuid)
            writeBackUuidIfNeeded(table, row.raw, row.recordId, uuid, uuidWriteBacks)

            val applied = try {
                options.applyRemote(
                    kind = row.kind,
                    uuid = uuid,
                    name = fields.textOrEmpty(Fields.OPTION_NAME),
                    sortOrder = fields.intOrZero(Fields.OPTION_SORT),
                    remoteId = row.recordId,
                    usageType = usage,
                )
            } catch (e: Exception) {
                Log.w(TAG, "合并「${table.label}」选项失败", e)
                false
            }
            if (applied) pulled++
            done++
            onProgress(done, total, "正在写入「${table.label}」$done/$total")
        }

        for (row in businessRows) {
            val table = row.adapter.table
            val uuid = resolveUuid(row.raw, row.recordId, table)
            val fields = row.raw.withUuid(uuid)
            writeBackUuidIfNeeded(table, row.raw, row.recordId, uuid, uuidWriteBacks)

            val applied = try {
                row.adapter.applyRemote(fields, row.recordId)
            } catch (e: Exception) {
                Log.w(TAG, "合并「${table.label}」记录失败", e)
                false
            }
            if (applied) pulled++
            done++
            onProgress(done, total, "正在写入「${table.label}」$done/$total")
        }

        // 第三阶段：本地全部写完，再按表批量把唯一ID回写云端
        if (uuidWriteBacks.isNotEmpty()) {
            onProgress(done, total, "正在批量回写唯一ID到云端…")
            for ((table, updates) in uuidWriteBacks) {
                try {
                    client.batchUpdateRecords(table, updates)
                } catch (e: FeishuAuthException) {
                    failed++
                    Log.w(TAG, "回写「${table.label}」唯一ID失败：${e.message}")
                } catch (e: FeishuPermissionException) {
                    failed++
                    Log.w(TAG, "回写「${table.label}」唯一ID失败：${e.message}")
                } catch (e: Exception) {
                    failed++
                    Log.w(TAG, "回写「${table.label}」唯一ID失败：${e.message}")
                }
            }
        }

        // 云表已经整理完成：清掉本地残留的旧系统预置项，用户自建项不动
        cloudOptionKeys.forEach { (kind, keys) ->
            try {
                options.pruneMissing(kind, keys)
            } catch (e: Exception) {
                Log.w(TAG, "清理「${OptionKind.tableOf[kind]?.label ?: kind}」旧预置项失败", e)
            }
        }

        if (failed == 0) config.markSynced()
        return SyncReport(0, pulled, failed, skipped)
    }

    private suspend fun fetchRemote(
        table: NoteTable,
        skipped: MutableList<String>,
    ): List<Map<String, JsonElement>>? = try {
        client.fetchAllRecords(table)
    } catch (e: FeishuAuthException) {
        skipped += table.label
        Log.w(TAG, "读取「${table.label}」失败：${e.message}")
        null
    } catch (e: FeishuPermissionException) {
        skipped += table.label
        Log.w(TAG, "读取「${table.label}」失败：${e.message}")
        null
    } catch (e: Exception) {
        Log.w(TAG, "读取「${table.label}」失败：${e.message}")
        null
    }

    private data class OptionRemoteRow(
        val kind: String,
        val table: NoteTable,
        val recordId: String,
        val raw: Map<String, JsonElement>,
    )

    private data class BusinessRemoteRow(
        val adapter: TableAdapter,
        val recordId: String,
        val raw: Map<String, JsonElement>,
    )

    /** 云端已有唯一ID直接用；没有就按 recordId 找回旧UUID，再没有就新建 */
    private suspend fun resolveUuid(
        raw: Map<String, JsonElement>,
        recordId: String,
        table: NoteTable,
    ): String {
        val existing = raw.textOrEmpty(Fields.UUID)
        if (existing.isNotBlank()) return existing

        val localUuid = adapterOf(table)?.findByRemoteId(recordId)?.uuid
            ?: options.findByRemoteId(recordId)?.uuid
        return localUuid?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
    }

    private fun optionBusinessKey(kind: String, name: String, usageType: String): String =
        "$kind|${name.trim()}|$usageType"

    /** 只收集待回写，不在这里发网络请求 */
    private fun writeBackUuidIfNeeded(
        table: NoteTable,
        raw: Map<String, JsonElement>,
        recordId: String,
        uuid: String,
        out: MutableMap<NoteTable, MutableList<Pair<String, Map<String, JsonElement>>>>,
    ) {
        if (raw.textOrEmpty(Fields.UUID).isNotBlank()) return
        out.getOrPut(table) { mutableListOf() } += recordId to mapOf(
            Fields.UUID to JsonPrimitive(uuid),
        )
    }

    private fun adapterOf(table: NoteTable): TableAdapter? = adapters.firstOrNull { it.table == table }

    private suspend fun ensureSelectOptions(table: NoteTable, ensured: MutableSet<String>) {
        for ((field, kind) in selectFieldsOf(table)) {
            val key = "${table.key}:$field"
            if (key in ensured) continue
            ensured += key

            val values = if (kind != null) options.names(kind) else OptionSeeds.FIXED[field].orEmpty()
            if (values.isEmpty()) continue

            try {
                client.ensureSelectOptions(table, field, values)
            } catch (e: Exception) {
                Log.w(TAG, "回写「${table.label}」字段「$field」的选项失败：${e.message}")
            }
        }
    }

    private fun selectFieldsOf(table: NoteTable): List<Pair<String, String?>> = when (table) {
        NoteTable.LEDGER -> listOf(
            Fields.LEDGER_CATEGORY to OptionKind.LEDGER_CATEGORY,
            Fields.LEDGER_DIRECTION to null,
            Fields.LEDGER_PAYMENT to null,
        )

        NoteTable.EXERCISE -> listOf(Fields.EXERCISE_TYPE to OptionKind.EXERCISE_TYPE)
        NoteTable.SOCIAL -> listOf(Fields.SOCIAL_DIRECTION to null)
        NoteTable.FISHING -> listOf(Fields.FISH_SPECIES to OptionKind.FISH_SPECIES)
        NoteTable.BIRTHDAY -> listOf(
            Fields.BIRTHDAY_TYPE to null,
            Fields.BIRTHDAY_UPDATED to null,
        )

        else -> emptyList()
    }

    companion object {
        private const val TAG = "SyncEngine"

        const val FIELD_TYPE_TEXT = 1
        const val FIELD_TYPE_NUMBER = 2

        /** FeishuClient 塞进 fields 里的 record_id 键 */
        private const val RECORD_ID = "__record_id__"
    }
}

private fun Map<String, JsonElement>.withUuid(uuid: String): Map<String, JsonElement> =
    toMutableMap().apply { put(Fields.UUID, JsonPrimitive(uuid)) }
