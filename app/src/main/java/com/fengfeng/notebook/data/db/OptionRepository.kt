package com.fengfeng.notebook.data.db

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 选项的唯一入口：分类 / 运动类型 / 鱼的种类。
 *
 * 本地是唯一事实源，云端选项表只是镜像：
 *  - 新增：先落本地（立即出现在候选里），同步时再推云端并回写单选字段的 options
 *  - 排序：`sortOrder` 升序；用户新增的排在末尾
 */
@Singleton
class OptionRepository @Inject constructor(
    private val dao: OptionDao,
) {

    fun observe(kind: String): Flow<List<OptionItem>> = dao.observeEnabled(kind)

    suspend fun names(kind: String): List<String> = dao.enabled(kind).map { it.name }

    /** 首次启动时把预置项灌进本地；已有云端数据时保持云端为准 */
    suspend fun ensureSeeded() {
        if (dao.all(OptionKind.LEDGER_CATEGORY).none { it.builtin }) {
            OptionSeeds.LEDGER_CATEGORY_ROWS.forEach { (name, usage, sort) ->
                dao.insertAll(
                    listOf(
                        OptionItem(
                            kind = OptionKind.LEDGER_CATEGORY,
                            name = name,
                            usageType = usage,
                            sortOrder = sort,
                            builtin = true,
                            syncState = SyncState.PENDING,
                        )
                    )
                )
            }
        }

        listOf(OptionKind.EXERCISE_TYPE, OptionKind.FISH_SPECIES).forEach { kind ->
            if (dao.all(kind).any { it.builtin }) return@forEach
            val names = OptionSeeds.presets[kind].orEmpty()
            names.forEachIndexed { index, name ->
                dao.insertAll(
                    listOf(
                        OptionItem(
                            kind = kind,
                            name = name,
                            sortOrder = index + 1,
                            builtin = true,
                            syncState = SyncState.PENDING,
                        )
                    )
                )
            }
        }
    }

    /**
     * 输入即新增。已存在则复用（若之前被停用则恢复）。
     * @return 可用的选项；名字为空返回 null
     */
    suspend fun add(
        kind: String,
        rawName: String,
        usageType: String? = null,
        iconKey: String = "",
    ): OptionItem? {
        val name = rawName.trim().take(40)
        if (name.isBlank()) return null
        val usage = usageType
            ?: if (kind == OptionKind.LEDGER_CATEGORY) OptionSeeds.defaultUsage(name) else ""

        val existed = if (kind == OptionKind.LEDGER_CATEGORY) {
            dao.findByBusinessKey(kind, name, normalizeUsage(kind, usage, name))
        } else {
            dao.find(kind, name)
        }
        existed?.let { existed ->
            return if (existed.enabled) {
                existed
            } else {
                val revived = existed.copy(
                    enabled = true,
                    syncState = SyncState.DIRTY,
                    updatedAt = System.currentTimeMillis(),
                )
                dao.upsert(revived)
                revived
            }
        }

        val item = OptionItem(
            kind = kind,
            name = name,
            usageType = usage,
            iconKey = iconKey,
            sortOrder = dao.maxSort(kind) + 1,
            syncState = SyncState.PENDING,
        )
        val id = dao.upsert(item)
        return item.copy(id = id)
    }

    /** 停用（删除分类时用，云端只做删除标记由上层处理） */
    suspend fun disable(item: OptionItem) {
        dao.upsert(
            item.copy(enabled = false, syncState = SyncState.DIRTY, lastError = null)
        )
    }

    /** 拖拽排序后批量写回排序号 */
    suspend fun reorder(items: List<OptionItem>) {
        items.forEachIndexed { index, item ->
            if (item.sortOrder != index + 1) {
                dao.upsert(
                    item.copy(
                        sortOrder = index + 1,
                        syncState = SyncState.DIRTY,
                        lastError = null,
                    )
                )
            }
        }
    }

    /** 改名：本地立即生效，标脏后随同步写回云端选项表 */
    suspend fun rename(
        item: OptionItem,
        rawName: String,
        usageType: String? = null,
        iconKey: String? = null,
    ) {
        val name = rawName.trim().take(40)
        if (name.isBlank()) return
        dao.upsert(
            item.copy(
                name = name,
                usageType = usageType ?: item.usageType,
                iconKey = iconKey ?: item.iconKey,
                syncState = SyncState.DIRTY,
                lastError = null,
            )
        )
    }

    // ─────────── 同步支持 ───────────

    suspend fun dirty(kind: String): List<OptionItem> = dao.dirty().filter { it.kind == kind }

    suspend fun markPushed(id: Long, remoteId: String) =
        dao.updateSync(id, SyncState.SYNCED, remoteId, null)

    suspend fun markError(id: Long, message: String?) =
        dao.updateSync(id, if (message == null) SyncState.SYNCED else SyncState.DIRTY, null, message)

    suspend fun findByRemoteId(remoteId: String): OptionItem? = dao.findByRemoteId(remoteId)

    suspend fun findByBusinessKey(
        kind: String,
        name: String,
        usageType: String,
    ): OptionItem? = dao.findByBusinessKey(kind, name, normalizeUsage(kind, usageType, name))

    suspend fun bindRemote(
        item: OptionItem,
        uuid: String,
        remoteId: String,
    ) {
        dao.bindRemote(item.id, uuid, remoteId, SyncState.DIRTY)
    }

    fun normalizeUsage(kind: String, value: String, name: String = ""): String =
        if (kind == OptionKind.LEDGER_CATEGORY) {
            OptionSeeds.normalizeUsage(
                value.ifBlank { OptionSeeds.defaultUsage(name) },
            ).ifBlank { OptionSeeds.defaultUsage(name) }
        } else {
            ""
        }

    /** 云端拉回来的行：按业务键 upsert；本地脏数据不覆盖；图标由 App 端维护 */
    suspend fun applyRemote(
        kind: String,
        uuid: String,
        name: String,
        sortOrder: Int,
        remoteId: String,
        usageType: String = "",
    ): Boolean {
        if (name.isBlank()) return false
        val normalizedUsage = normalizeUsage(kind, usageType, name)
        val existed = dao.findByBusinessKey(kind, name.trim(), normalizedUsage)
        // 本地未同步数据保留，等用户下次主动推到云端
        if (existed != null && existed.syncState != SyncState.SYNCED) return false
        val now = System.currentTimeMillis()
        dao.upsert(
            OptionItem(
                id = existed?.id ?: 0,
                uuid = uuid.ifBlank { existed?.uuid ?: java.util.UUID.randomUUID().toString() },
                kind = kind,
                name = name.trim(),
                usageType = normalizedUsage,
                iconKey = existed?.iconKey ?: "",
                sortOrder = if (sortOrder > 0) sortOrder else (existed?.sortOrder ?: 0),
                builtin = existed?.builtin ?: OptionSeeds.isPreset(
                    kind,
                    name,
                    normalizedUsage,
                ),
                enabled = true,
                remoteId = remoteId,
                syncState = SyncState.SYNCED,
                lastError = null,
                createdAt = existed?.createdAt ?: now,
                updatedAt = now,
            )
        )
        return true
    }

    /**
     * 云端没有的本地项：预置项保留，用户自建的删掉（云端是最终态）。
     * 只在本地没有待推送项时调用，避免把刚加的删掉。
     */
    suspend fun pruneMissing(kind: String, cloudKeys: Set<String>) {
        dao.all(kind)
            .filter { item ->
                val key = businessKey(kind, item.name, item.usageType)
                // 云表里没有的：系统旧预置清掉；用户自建项保留
                key !in cloudKeys && (item.builtin || !item.enabled)
            }
            .forEach { dao.deleteById(it.id) }
    }

    fun businessKey(kind: String, name: String, usageType: String): String =
        if (kind == OptionKind.LEDGER_CATEGORY) {
            "$kind|${name.trim()}|${normalizeUsage(kind, usageType, name)}"
        } else {
            "$kind|${name.trim()}|"
        }

    /** 记录被引用时不物理删除，只停用 */
}
