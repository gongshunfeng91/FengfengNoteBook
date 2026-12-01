package com.fengfeng.notebook.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * 同步状态机：
 *
 * ```
 * 新增 → PENDING ──推送成功──► SYNCED
 * 编辑 → DIRTY   ──推送成功──► SYNCED
 * 删除 → DELETED ──云端删成功──► 本地物理删除
 * ```
 */
object SyncState {
    const val PENDING = "PENDING"
    const val DIRTY = "DIRTY"
    const val SYNCED = "SYNCED"
    const val DELETED = "DELETED"
}

/** 所有可同步实体共有的能力，让同步引擎不用关心具体业务 */
interface SyncRow {
    val id: Long
    val uuid: String
    val remoteId: String?

    /** 删除时是否同时删云端；false 表示只删本地（留墓碑挡住云端记录被重新拉回） */
    val deleteRemote: Boolean

    val syncState: String
    val updatedAt: Long

    /** 转成飞书多维表格的 fields */
    fun toFields(): Map<String, JsonElement>
}

// ──────────────────────────────────────────────
// 附件元信息（不含文件本体）
// ──────────────────────────────────────────────

/**
 * 图片/视频只保留云端 [token]，手机里不留第二份。
 * 以 JSON 字符串存在业务表的单个 TEXT 列里，避免为它单开一张表。
 */
@Serializable
data class Attachment(
    val token: String,
    val kind: String = IMAGE,
    val name: String = "",
    val size: Long = 0,
    val durationMs: Long = 0,
) {
    companion object {
        const val IMAGE = "IMAGE"
        const val VIDEO = "VIDEO"
    }
}

object Attach {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decode(raw: String?): List<Attachment> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<Attachment>>(raw) }.getOrDefault(emptyList())
    }

    fun encode(list: List<Attachment>): String = json.encodeToString(list)

    fun images(list: List<Attachment>) = list.filter { it.kind == Attachment.IMAGE }

    fun videos(list: List<Attachment>) = list.filter { it.kind == Attachment.VIDEO }

    /** 飞书附件字段的写法：`[{"file_token":"boxcnXXX"}]` */
    fun toFieldValue(list: List<Attachment>): JsonElement = buildJsonArray {
        list.forEach { add(buildJsonObject { put("file_token", it.token) }) }
    }
}

// ──────────────────────────────────────────────
// 记账
// ──────────────────────────────────────────────

@Entity(
    tableName = "ledger_entry",
    indices = [Index(value = ["uuid"], unique = true), Index(value = ["date"])],
)
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0,
    override val uuid: String = UUID.randomUUID().toString(),

    /** 记账日期（当天 00:00 的毫秒） */
    val date: Long,
    /** 支出 / 收入 */
    val direction: String = "支出",
    /** 金额（元），两位小数 */
    val amount: Double = 0.0,
    /** 分类（来自本地选项表，存的是文本标签） */
    val category: String = "餐饮",
    /** 明细：具体买了什么 */
    val detail: String = "",
    /** 支付方式，空串表示不填 */
    val payment: String = "",
    val note: String = "",

    override val remoteId: String? = null,
    /** 点删除时是否勾选了「同时删除云端」 */
    override val deleteRemote: Boolean = false,
    override val syncState: String = SyncState.PENDING,
    val lastError: String? = null,

    val createdAt: Long = System.currentTimeMillis(),
    override val updatedAt: Long = System.currentTimeMillis(),
) : SyncRow {

    override fun toFields(): Map<String, JsonElement> = buildJsonObject {
        put("日期", date)
        put("收支", direction)
        put("金额", amount)
        put("分类", category)
        put("明细", detail)
        if (payment.isNotBlank()) put("支付方式", payment)
        put("备注", note)
        put("唯一ID", uuid)
        put("更新时间", updatedAt)
    }
}

// ──────────────────────────────────────────────
// 运动
// ──────────────────────────────────────────────

@Entity(
    tableName = "exercise_record",
    indices = [Index(value = ["uuid"], unique = true), Index(value = ["date"])],
)
data class ExerciseRecord(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0,
    override val uuid: String = UUID.randomUUID().toString(),

    val date: Long,
    /** 跑步 / 跳绳 / 动感单车 / 健走 / 骑行 / 游泳 / 力量 / 球类 / 其他 */
    val type: String = "跑步",
    val durationMin: Int = 30,
    /** 体重（KG） */
    val weightKg: Double? = null,
    val distanceKm: Double? = null,
    val calories: Double? = null,
    val note: String = "",

    override val remoteId: String? = null,
    /** 点删除时是否勾选了「同时删除云端」 */
    override val deleteRemote: Boolean = false,
    override val syncState: String = SyncState.PENDING,
    val lastError: String? = null,

    val createdAt: Long = System.currentTimeMillis(),
    override val updatedAt: Long = System.currentTimeMillis(),
) : SyncRow {

    override fun toFields(): Map<String, JsonElement> = buildJsonObject {
        put("日期", date)
        put("类型", type)
        put("时长(分钟)", durationMin)
        weightKg?.let { put("体重(KG)", it) }
        distanceKm?.let { put("距离(公里)", it) }
        calories?.let { put("消耗(千卡)", it) }
        put("备注", note)
        put("唯一ID", uuid)
        put("更新时间", updatedAt)
    }
}

// ──────────────────────────────────────────────
// 人情往来
// ──────────────────────────────────────────────

@Entity(
    tableName = "social_gift",
    indices = [Index(value = ["uuid"], unique = true), Index(value = ["date"])],
)
data class SocialGift(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0,
    override val uuid: String = UUID.randomUUID().toString(),

    val date: Long,
    val person: String = "",
    /** 送出 / 收到 */
    val direction: String = "送出",
    val amount: Double = 0.0,
    /** 事由：自由文本（不是单选） */
    val occasion: String = "",
    /** 礼物：如「红包 500」「两瓶酒」 */
    val gift: String = "",
    val note: String = "",

    override val remoteId: String? = null,
    /** 点删除时是否勾选了「同时删除云端」 */
    override val deleteRemote: Boolean = false,
    override val syncState: String = SyncState.PENDING,
    val lastError: String? = null,

    val createdAt: Long = System.currentTimeMillis(),
    override val updatedAt: Long = System.currentTimeMillis(),
) : SyncRow {

    override fun toFields(): Map<String, JsonElement> = buildJsonObject {
        put("日期", date)
        put("对方", person)
        put("方向", direction)
        put("金额", amount)
        put("事由", occasion)
        put("礼物", gift)
        put("备注", note)
        put("唯一ID", uuid)
        put("更新时间", updatedAt)
    }
}

// ──────────────────────────────────────────────
// 钓鱼日记
// ──────────────────────────────────────────────

@Entity(
    tableName = "fishing_diary",
    indices = [Index(value = ["uuid"], unique = true), Index(value = ["date"])],
)
data class FishingDiary(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0,
    override val uuid: String = UUID.randomUUID().toString(),

    val date: Long,
    /** 鱼的种类（来自本地选项表） */
    val species: String = "",
    /** 斤数，支持 1 位小数 */
    val weightJin: Double? = null,
    /** 尾数 */
    val tailCount: Int? = null,
    /** 附件元信息（JSON），只存 file_token，不存文件本体 */
    val attachJson: String = "[]",
    val tempMin: Double? = null,
    val tempMax: Double? = null,
    val weather: String = "",
    val place: String = "",
    val note: String = "",

    override val remoteId: String? = null,
    /** 点删除时是否勾选了「同时删除云端」 */
    override val deleteRemote: Boolean = false,
    override val syncState: String = SyncState.PENDING,
    val lastError: String? = null,

    val createdAt: Long = System.currentTimeMillis(),
    override val updatedAt: Long = System.currentTimeMillis(),
) : SyncRow {

    val attachments: List<Attachment> get() = Attach.decode(attachJson)
    val images: List<Attachment> get() = Attach.images(attachments)
    val videos: List<Attachment> get() = Attach.videos(attachments)

    override fun toFields(): Map<String, JsonElement> = buildJsonObject {
        put("日期", date)
        put("种类", species)
        weightJin?.let { put("斤数", it) }
        tailCount?.let { put("尾数", it) }
        if (images.isNotEmpty()) put("图片", Attach.toFieldValue(images))
        if (videos.isNotEmpty()) put("视频", Attach.toFieldValue(videos))
        tempMin?.let { put("最低气温", it) }
        tempMax?.let { put("最高气温", it) }
        put("天气", weather)
        put("地点", place)
        put("备注", note)
        put("唯一ID", uuid)
        put("更新时间", updatedAt)
    }
}

// ──────────────────────────────────────────────
// 生日
// ──────────────────────────────────────────────

@Entity(
    tableName = "birthday_entry",
    indices = [Index(value = ["uuid"], unique = true), Index(value = ["birthDate"])],
)
data class BirthdayEntry(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0,
    override val uuid: String = UUID.randomUUID().toString(),

    val name: String = "",
    /** 公历 / 农历 */
    val calendarType: String = SOLAR,
    /** 出生日期（农历生日时填的就是农历年月日） */
    val birthDate: Long = 0,
    /** 今年生日：按生日类型口径的本年日期 */
    val thisYearBirthday: Long? = null,
    /** 今年公历生日：农历换算后的结果，排序与提醒都用它 */
    val thisYearSolar: Long? = null,
    /** 是 / 否：今年公历生日是否已按当年刷新 */
    val updatedFlag: String = "否",
    /** 派生值是按哪一年算的；跨年后与当前年份不一致就要重算（不依赖服务端） */
    val derivedYear: Int = 0,
    val idCard: String = "",
    val address: String = "",
    val phone: String = "",
    /** 年龄，按今年公历生日是否已过计算 */
    val age: Int? = null,
    val note: String = "",

    override val remoteId: String? = null,
    /** 点删除时是否勾选了「同时删除云端」 */
    override val deleteRemote: Boolean = false,
    override val syncState: String = SyncState.PENDING,
    val lastError: String? = null,

    val createdAt: Long = System.currentTimeMillis(),
    override val updatedAt: Long = System.currentTimeMillis(),
) : SyncRow {

    val isLunar: Boolean get() = calendarType == LUNAR

    override fun toFields(): Map<String, JsonElement> = buildJsonObject {
        put("姓名", name)
        put("生日类型", calendarType)
        put("出生日期", birthDate)
        thisYearBirthday?.let { put("今年生日", it) }
        thisYearSolar?.let { put("今年公历生日", it) }
        put("是否已更新", updatedFlag)
        put("身份证号码", idCard)
        put("地址", address)
        put("手机号码", phone)
        age?.let { put("年龄", it) }
        put("备注", note)
        put("唯一ID", uuid)
        put("更新时间", updatedAt)
    }

    companion object {
        const val SOLAR = "公历"
        const val LUNAR = "农历"
        const val YES = "是"
        const val NO = "否"
    }
}

// ──────────────────────────────────────────────
// 选项（分类 / 运动类型 / 鱼的种类）
// ──────────────────────────────────────────────

object OptionKind {
    const val LEDGER_CATEGORY = "LEDGER_CATEGORY"
    const val EXERCISE_TYPE = "EXERCISE_TYPE"
    const val FISH_SPECIES = "FISH_SPECIES"

    /** 本地的选项类型 → 云端那张选项表 */
    val tableOf: Map<String, com.fengfeng.notebook.data.NoteTable> = mapOf(
        LEDGER_CATEGORY to com.fengfeng.notebook.data.NoteTable.LEDGER_CATEGORY,
        EXERCISE_TYPE to com.fengfeng.notebook.data.NoteTable.EXERCISE_TYPE,
        FISH_SPECIES to com.fengfeng.notebook.data.NoteTable.FISH_SPECIES,
    )
}

/**
 * 选项表的本地镜像。
 *
 * 选项按业务键判重：记账分类为「名称 + 类型」，运动 / 鱼种为「名称」。
 * [uuid] 只作为云端 record_id 的技术绑定，不再作为业务身份。
 */
@Entity(
    tableName = "option_item",
    indices = [
        Index(value = ["kind"]),
        Index(value = ["kind", "name", "usageType"], unique = true),
    ],
)
data class OptionItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val kind: String,
    val name: String,
    /** 记账分类的归属：支出 / 入账 / 通用；其它选项表留空 */
    val usageType: String = "",
    /** 自选图标名称（素材目录里的分类名）；空表示按名称推导 */
    val iconKey: String = "",
    /** 对应飞书「排序号」，升序 */
    val sortOrder: Int = 0,
    /** 预置项：可以停用但不建议删除 */
    val builtin: Boolean = false,
    /** 停用后不再出现在候选里，但历史记录仍能显示 */
    val enabled: Boolean = true,
    val remoteId: String? = null,
    val syncState: String = SyncState.PENDING,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** 本地通知记录：只保存本机，不参与云端同步 */
@Entity(
    tableName = "notification_event",
    indices = [Index(value = ["createdAt"]), Index(value = ["isRead"])],
)
data class NotificationEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val message: String,
    val isError: Boolean = false,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

// ──────────────────────────────────────────────
// 附件上传任务（临时表，不是同步实体）
// ──────────────────────────────────────────────

object MediaState {
    const val WAIT = "WAIT"
    const val UPLOADING = "UPLOADING"
    const val UPLOADED = "UPLOADED"
    const val FAILED = "FAILED"
}

/**
 * 上传进度落库，进程被杀后从 [uploadedSeq] 续传，不必重传整段视频。
 * 上传成功 → 把 token 并入记录 → 删临时文件与本行。
 */
/** 邮箱数据库备份记录：一天可能手动同步多次，记录每次结果。 */
@Entity(tableName = "mail_backup_record", indices = [Index(value = ["dayKey"])])
data class MailBackupRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 本地日期，形如 2026-11-27 */
    val dayKey: String,
    val createdAt: Long = System.currentTimeMillis(),
    val success: Boolean,
    val message: String = "",
)

@Entity(tableName = "media_job", indices = [Index(value = ["recordUuid"])])
data class MediaJob(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordUuid: String,
    val kind: String = Attachment.IMAGE,
    /** cacheDir 里的临时文件 */
    val localPath: String,
    val sizeBytes: Long = 0,
    val state: String = MediaState.WAIT,
    val uploadId: String? = null,
    val blockSize: Int? = null,
    /** 已成功的最大分片序号，-1 表示还没传 */
    val uploadedSeq: Int = -1,
    val fileToken: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
