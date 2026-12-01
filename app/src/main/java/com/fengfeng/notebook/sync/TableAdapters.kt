package com.fengfeng.notebook.sync

import com.fengfeng.notebook.data.NoteTable
import com.fengfeng.notebook.data.db.Attachment
import com.fengfeng.notebook.data.db.Attach
import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.BirthdayEntry
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.ExerciseRecord
import com.fengfeng.notebook.data.db.FishingDao
import com.fengfeng.notebook.data.db.FishingDiary
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.LedgerEntry
import com.fengfeng.notebook.data.db.SocialDao
import com.fengfeng.notebook.data.db.SocialGift
import com.fengfeng.notebook.data.db.SyncRow
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.network.FeishuClient
import kotlinx.serialization.json.JsonElement

/** 字段名常量：和飞书表里的列名**必须一字不差** */
object Fields {
    const val UUID = "唯一ID"
    const val UPDATED_AT = "更新时间"

    const val NOTE = "备注"
    const val DATE = "日期"
    const val AMOUNT = "金额"

    // 记账
    const val LEDGER_DIRECTION = "收支"
    const val LEDGER_CATEGORY = "分类"
    const val LEDGER_DETAIL = "明细"
    const val LEDGER_PAYMENT = "支付方式"

    // 运动
    const val EXERCISE_TYPE = "类型"
    const val EXERCISE_DURATION = "时长(分钟)"
    const val EXERCISE_WEIGHT = "体重(KG)"
    const val EXERCISE_DISTANCE = "距离(公里)"
    const val EXERCISE_CALORIES = "消耗(千卡)"

    // 人情
    const val SOCIAL_PERSON = "对方"
    const val SOCIAL_DIRECTION = "方向"
    const val SOCIAL_OCCASION = "事由"
    const val SOCIAL_GIFT = "礼物"

    // 钓鱼
    const val FISH_SPECIES = "种类"
    const val FISH_WEIGHT = "斤数"
    const val FISH_TAIL = "尾数"
    const val FISH_IMAGES = "图片"
    const val FISH_VIDEO = "视频"
    const val FISH_TEMP_MIN = "最低气温"
    const val FISH_TEMP_MAX = "最高气温"
    const val FISH_WEATHER = "天气"
    const val FISH_PLACE = "地点"

    // 生日
    const val BIRTHDAY_NAME = "姓名"
    const val BIRTHDAY_TYPE = "生日类型"
    const val BIRTH_DATE = "出生日期"
    const val BIRTHDAY_THIS_YEAR = "今年生日"
    const val BIRTHDAY_THIS_SOLAR = "今年公历生日"
    const val BIRTHDAY_UPDATED = "是否已更新"
    const val BIRTHDAY_ID_CARD = "身份证号码"
    const val BIRTHDAY_ADDRESS = "地址"
    const val BIRTHDAY_PHONE = "手机号码"
    const val BIRTHDAY_AGE = "年龄"

    // 选项表（只有三列，第一列「序号」忽略）
    const val OPTION_NAME = "名称"
    const val OPTION_SORT = "排序号"

    /** 分类归属：支出 / 入账 / 通用 */
    const val OPTION_USAGE = "类型"

    /** 自选图标名称 */
    const val OPTION_ICON = "图标"
}

/**
 * 一张业务表在同步层的抽象。
 *
 * 同步引擎只认这几个动作，不关心是记账还是生日。
 */
interface TableAdapter {
    val table: NoteTable

    /** 待推送：PENDING / DIRTY / DELETED */
    suspend fun dirty(): List<SyncRow>

    suspend fun findByUuid(uuid: String): SyncRow?

    suspend fun findByRemoteId(remoteId: String): SyncRow?

    suspend fun markPushed(id: Long, remoteId: String)

    suspend fun markError(id: Long, message: String?)

    /**
     * 删除失败：只记错误，**保持墓碑状态**。
     *
     * 用 [markError] 会把状态改成 DIRTY，删除的记录会重新出现在列表里、
     * 还会被下一次同步当成“待更新”去改一条已经不存在的记录。
     */
    suspend fun markDeleteError(id: Long, message: String?)

    suspend fun deleteLocal(id: Long)

    /**
     * 用云端数据落库（新增或覆盖）。
     * @return true 表示确实写入了（本地较旧或本地没有）
     */
    suspend fun applyRemote(fields: Map<String, JsonElement>, remoteId: String): Boolean
}

/** 各适配器共用的头部判断：本地没有、或云端更新 */
private fun shouldApply(local: SyncRow?, remoteUpdated: Long): Boolean =
    local == null || local.updatedAt < remoteUpdated

private fun remoteUpdatedAt(fields: Map<String, JsonElement>): Long =
    fields.longOrZero(FeishuClient.RECORD_UPDATED_AT)
        .takeIf { it > 0 }
        ?: fields.longOrZero(Fields.UPDATED_AT).takeIf { it > 0 }
        ?: System.currentTimeMillis()

// ──────────────────────────────────────────────
// 记账
// ──────────────────────────────────────────────

class LedgerAdapter(private val dao: LedgerDao) : TableAdapter {
    override val table = NoteTable.LEDGER

    override suspend fun dirty(): List<SyncRow> = dao.dirty()
    override suspend fun findByUuid(uuid: String): SyncRow? = dao.findByUuid(uuid)
    override suspend fun findByRemoteId(remoteId: String): SyncRow? = dao.findByRemoteId(remoteId)
    override suspend fun markPushed(id: Long, remoteId: String) =
        dao.updateSync(id, SyncState.SYNCED, remoteId, null)

    override suspend fun markError(id: Long, message: String?) =
        dao.updateSync(id, if (message == null) SyncState.SYNCED else SyncState.DIRTY, null, message)

    override suspend fun markDeleteError(id: Long, message: String?) =
        dao.updateSync(id, SyncState.DELETED, null, message)

    override suspend fun deleteLocal(id: Long) = dao.deleteById(id)

    override suspend fun applyRemote(fields: Map<String, JsonElement>, remoteId: String): Boolean {
        val uuid = fields.textOrEmpty(Fields.UUID).ifBlank { return false }
        val remoteUpdated = remoteUpdatedAt(fields)
        val local = dao.findByUuid(uuid)
        // 本地墓碑（删除时只删了本地）：云端还留着这条，但不再拉回来
        // 本地未同步数据保留，等用户下次主动上传
        if (local != null && local.syncState != SyncState.SYNCED) return false
        if (!shouldApply(local, remoteUpdated)) return false

        dao.upsert(
            LedgerEntry(
                id = local?.id ?: 0,
                uuid = uuid,
                date = fields.longOrZero(Fields.DATE).takeIf { it > 0 } ?: System.currentTimeMillis(),
                direction = fields.textOrEmpty(Fields.LEDGER_DIRECTION).ifBlank { "支出" },
                amount = fields.doubleOrZero(Fields.AMOUNT),
                category = fields.textOrEmpty(Fields.LEDGER_CATEGORY).ifBlank { "其他" },
                detail = fields.textOrEmpty(Fields.LEDGER_DETAIL),
                payment = fields.textOrEmpty(Fields.LEDGER_PAYMENT),
                note = fields.textOrEmpty(Fields.NOTE),
                remoteId = remoteId,
                syncState = SyncState.SYNCED,
                lastError = null,
                createdAt = local?.createdAt ?: System.currentTimeMillis(),
                updatedAt = remoteUpdatedAt(fields),
            )
        )
        return true
    }
}

// ──────────────────────────────────────────────
// 运动
// ──────────────────────────────────────────────

class ExerciseAdapter(private val dao: ExerciseDao) : TableAdapter {
    override val table = NoteTable.EXERCISE

    override suspend fun dirty(): List<SyncRow> = dao.dirty()
    override suspend fun findByUuid(uuid: String): SyncRow? = dao.findByUuid(uuid)
    override suspend fun findByRemoteId(remoteId: String): SyncRow? = dao.findByRemoteId(remoteId)
    override suspend fun markPushed(id: Long, remoteId: String) =
        dao.updateSync(id, SyncState.SYNCED, remoteId, null)

    override suspend fun markError(id: Long, message: String?) =
        dao.updateSync(id, if (message == null) SyncState.SYNCED else SyncState.DIRTY, null, message)

    override suspend fun markDeleteError(id: Long, message: String?) =
        dao.updateSync(id, SyncState.DELETED, null, message)

    override suspend fun deleteLocal(id: Long) = dao.deleteById(id)

    override suspend fun applyRemote(fields: Map<String, JsonElement>, remoteId: String): Boolean {
        val uuid = fields.textOrEmpty(Fields.UUID).ifBlank { return false }
        val remoteUpdated = remoteUpdatedAt(fields)
        val local = dao.findByUuid(uuid)
        // 本地墓碑（删除时只删了本地）：云端还留着这条，但不再拉回来
        // 本地未同步数据保留，等用户下次主动上传
        if (local != null && local.syncState != SyncState.SYNCED) return false
        if (!shouldApply(local, remoteUpdated)) return false

        dao.upsert(
            ExerciseRecord(
                id = local?.id ?: 0,
                uuid = uuid,
                date = fields.longOrZero(Fields.DATE).takeIf { it > 0 } ?: System.currentTimeMillis(),
                type = fields.textOrEmpty(Fields.EXERCISE_TYPE).ifBlank { "其他" },
                durationMin = fields.intOrZero(Fields.EXERCISE_DURATION),
                weightKg = fields.doubleOrZero(Fields.EXERCISE_WEIGHT).takeIf { it > 0 },
                distanceKm = fields.doubleOrZero(Fields.EXERCISE_DISTANCE).takeIf { it > 0 },
                calories = fields.doubleOrZero(Fields.EXERCISE_CALORIES).takeIf { it > 0 },
                note = fields.textOrEmpty(Fields.NOTE),
                remoteId = remoteId,
                syncState = SyncState.SYNCED,
                lastError = null,
                createdAt = local?.createdAt ?: System.currentTimeMillis(),
                updatedAt = remoteUpdatedAt(fields),
            )
        )
        return true
    }
}

// ──────────────────────────────────────────────
// 人情
// ──────────────────────────────────────────────

class SocialAdapter(private val dao: SocialDao) : TableAdapter {
    override val table = NoteTable.SOCIAL

    override suspend fun dirty(): List<SyncRow> = dao.dirty()
    override suspend fun findByUuid(uuid: String): SyncRow? = dao.findByUuid(uuid)
    override suspend fun findByRemoteId(remoteId: String): SyncRow? = dao.findByRemoteId(remoteId)
    override suspend fun markPushed(id: Long, remoteId: String) =
        dao.updateSync(id, SyncState.SYNCED, remoteId, null)

    override suspend fun markError(id: Long, message: String?) =
        dao.updateSync(id, if (message == null) SyncState.SYNCED else SyncState.DIRTY, null, message)

    override suspend fun markDeleteError(id: Long, message: String?) =
        dao.updateSync(id, SyncState.DELETED, null, message)

    override suspend fun deleteLocal(id: Long) = dao.deleteById(id)

    override suspend fun applyRemote(fields: Map<String, JsonElement>, remoteId: String): Boolean {
        val uuid = fields.textOrEmpty(Fields.UUID).ifBlank { return false }
        val remoteUpdated = remoteUpdatedAt(fields)
        val local = dao.findByUuid(uuid)
        // 本地墓碑（删除时只删了本地）：云端还留着这条，但不再拉回来
        // 本地未同步数据保留，等用户下次主动上传
        if (local != null && local.syncState != SyncState.SYNCED) return false
        if (!shouldApply(local, remoteUpdated)) return false

        dao.upsert(
            SocialGift(
                id = local?.id ?: 0,
                uuid = uuid,
                date = fields.longOrZero(Fields.DATE).takeIf { it > 0 } ?: System.currentTimeMillis(),
                person = fields.textOrEmpty(Fields.SOCIAL_PERSON),
                direction = fields.textOrEmpty(Fields.SOCIAL_DIRECTION).ifBlank { "送出" },
                amount = fields.doubleOrZero(Fields.AMOUNT),
                occasion = fields.textOrEmpty(Fields.SOCIAL_OCCASION),
                gift = fields.textOrEmpty(Fields.SOCIAL_GIFT),
                note = fields.textOrEmpty(Fields.NOTE),
                remoteId = remoteId,
                syncState = SyncState.SYNCED,
                lastError = null,
                createdAt = local?.createdAt ?: System.currentTimeMillis(),
                updatedAt = remoteUpdatedAt(fields),
            )
        )
        return true
    }
}

// ──────────────────────────────────────────────
// 钓鱼
// ──────────────────────────────────────────────

class FishingAdapter(private val dao: FishingDao) : TableAdapter {
    override val table = NoteTable.FISHING

    override suspend fun dirty(): List<SyncRow> = dao.dirty()
    override suspend fun findByUuid(uuid: String): SyncRow? = dao.findByUuid(uuid)
    override suspend fun findByRemoteId(remoteId: String): SyncRow? = dao.findByRemoteId(remoteId)
    override suspend fun markPushed(id: Long, remoteId: String) =
        dao.updateSync(id, SyncState.SYNCED, remoteId, null)

    override suspend fun markError(id: Long, message: String?) =
        dao.updateSync(id, if (message == null) SyncState.SYNCED else SyncState.DIRTY, null, message)

    override suspend fun markDeleteError(id: Long, message: String?) =
        dao.updateSync(id, SyncState.DELETED, null, message)

    override suspend fun deleteLocal(id: Long) = dao.deleteById(id)

    override suspend fun applyRemote(fields: Map<String, JsonElement>, remoteId: String): Boolean {
        val uuid = fields.textOrEmpty(Fields.UUID).ifBlank { return false }
        val remoteUpdated = remoteUpdatedAt(fields)
        val local = dao.findByUuid(uuid)
        // 本地墓碑（删除时只删了本地）：云端还留着这条，但不再拉回来
        // 本地未同步数据保留，等用户下次主动上传
        if (local != null && local.syncState != SyncState.SYNCED) return false
        if (!shouldApply(local, remoteUpdated)) return false

        val images = fields.attachTokens(Fields.FISH_IMAGES)
            .map { Attachment(token = it, kind = Attachment.IMAGE) }
        val videos = fields.attachTokens(Fields.FISH_VIDEO)
            .map { Attachment(token = it, kind = Attachment.VIDEO) }

        dao.upsert(
            FishingDiary(
                id = local?.id ?: 0,
                uuid = uuid,
                date = fields.longOrZero(Fields.DATE).takeIf { it > 0 } ?: System.currentTimeMillis(),
                species = fields.textOrEmpty(Fields.FISH_SPECIES),
                weightJin = fields.doubleOrZero(Fields.FISH_WEIGHT).takeIf { it > 0 },
                tailCount = fields.intOrZero(Fields.FISH_TAIL).takeIf { it > 0 },
                attachJson = Attach.encode(images + videos),
                tempMin = fields.doubleOrZero(Fields.FISH_TEMP_MIN),
                tempMax = fields.doubleOrZero(Fields.FISH_TEMP_MAX),
                weather = fields.textOrEmpty(Fields.FISH_WEATHER),
                place = fields.textOrEmpty(Fields.FISH_PLACE),
                note = fields.textOrEmpty(Fields.NOTE),
                remoteId = remoteId,
                syncState = SyncState.SYNCED,
                lastError = null,
                createdAt = local?.createdAt ?: System.currentTimeMillis(),
                updatedAt = remoteUpdatedAt(fields),
            )
        )
        return true
    }
}

// ──────────────────────────────────────────────
// 生日
// ──────────────────────────────────────────────

class BirthdayAdapter(private val dao: BirthdayDao) : TableAdapter {
    override val table = NoteTable.BIRTHDAY

    override suspend fun dirty(): List<SyncRow> = dao.dirty()
    override suspend fun findByUuid(uuid: String): SyncRow? = dao.findByUuid(uuid)
    override suspend fun findByRemoteId(remoteId: String): SyncRow? = dao.findByRemoteId(remoteId)
    override suspend fun markPushed(id: Long, remoteId: String) =
        dao.updateSync(id, SyncState.SYNCED, remoteId, null)

    override suspend fun markError(id: Long, message: String?) =
        dao.updateSync(id, if (message == null) SyncState.SYNCED else SyncState.DIRTY, null, message)

    override suspend fun markDeleteError(id: Long, message: String?) =
        dao.updateSync(id, SyncState.DELETED, null, message)

    override suspend fun deleteLocal(id: Long) = dao.deleteById(id)

    /**
     * 派生字段（今年生日 / 今年公历生日 / 年龄 / 是否已更新）**不采用云端值**，
     * 只取业务字段，覆盖后由本地重算，避免云端旧值把结果带偏。
     */
    override suspend fun applyRemote(fields: Map<String, JsonElement>, remoteId: String): Boolean {
        val uuid = fields.textOrEmpty(Fields.UUID).ifBlank { return false }
        val remoteUpdated = remoteUpdatedAt(fields)
        val local = dao.findByUuid(uuid)
        // 本地墓碑（删除时只删了本地）：云端还留着这条，但不再拉回来
        // 本地未同步数据保留，等用户下次主动上传
        if (local != null && local.syncState != SyncState.SYNCED) return false
        if (!shouldApply(local, remoteUpdated)) return false

        dao.upsert(
            BirthdayEntry(
                id = local?.id ?: 0,
                uuid = uuid,
                name = fields.textOrEmpty(Fields.BIRTHDAY_NAME),
                calendarType = fields.textOrEmpty(Fields.BIRTHDAY_TYPE)
                    .ifBlank { BirthdayEntry.SOLAR },
                birthDate = fields.longOrZero(Fields.BIRTH_DATE)
                    .takeIf { it > 0 } ?: System.currentTimeMillis(),
                thisYearBirthday = local?.thisYearBirthday,
                thisYearSolar = local?.thisYearSolar,
                updatedFlag = local?.updatedFlag ?: BirthdayEntry.NO,
                idCard = fields.textOrEmpty(Fields.BIRTHDAY_ID_CARD),
                address = fields.textOrEmpty(Fields.BIRTHDAY_ADDRESS),
                phone = fields.textOrEmpty(Fields.BIRTHDAY_PHONE),
                age = local?.age,
                note = fields.textOrEmpty(Fields.NOTE),
                remoteId = remoteId,
                syncState = SyncState.SYNCED,
                lastError = null,
                createdAt = local?.createdAt ?: System.currentTimeMillis(),
                updatedAt = remoteUpdatedAt(fields),
            )
        )
        return true
    }
}
