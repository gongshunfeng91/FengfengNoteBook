package com.fengfeng.notebook.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {

    @Query("SELECT * FROM ledger_entry WHERE syncState != 'DELETED' ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<LedgerEntry>>

    @Query("SELECT * FROM ledger_entry ORDER BY date DESC")
    suspend fun all(): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entry WHERE syncState != 'SYNCED'")
    suspend fun dirty(): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entry WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): LedgerEntry?

    @Query("SELECT * FROM ledger_entry WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): LedgerEntry?

    @Upsert
    suspend fun upsert(entry: LedgerEntry): Long

    @Query("DELETE FROM ledger_entry")
    suspend fun deleteAll()

    @Query("DELETE FROM ledger_entry WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE ledger_entry SET syncState = :state, " +
            "remoteId = COALESCE(:remoteId, remoteId), lastError = :error WHERE id = :id"
    )
    suspend fun updateSync(id: Long, state: String, remoteId: String? = null, error: String? = null)

    /**
     * 软删除。
     * - `deleteRemote = true`：同步时删云端记录，成功后物理删除本地
     * - `deleteRemote = false`：只删本地，保留墓碑挡住宿主记录被重新拉回
     */
    /** 分类删除后，历史记录统一归到「其他」 */
    @Query(
        "UPDATE ledger_entry SET category = :to, syncState = 'DIRTY', updatedAt = :now " +
            "WHERE category = :from AND syncState != 'DELETED'"
    )
    suspend fun replaceCategory(
        from: String,
        to: String,
        now: Long = System.currentTimeMillis(),
    )

    @Query(
        "UPDATE ledger_entry SET syncState = 'DELETED', deleteRemote = :deleteRemote, " +
            "updatedAt = :now WHERE id = :id"
    )
    suspend fun markDeleted(id: Long, deleteRemote: Boolean, now: Long = System.currentTimeMillis())

    @Query(
        "SELECT COALESCE(SUM(amount), 0) FROM ledger_entry " +
            "WHERE syncState != 'DELETED' AND direction = :direction AND date BETWEEN :from AND :to"
    )
    suspend fun sumByDirection(direction: String, from: Long, to: Long): Double
}

@Dao
interface ExerciseDao {

    @Query("SELECT * FROM exercise_record WHERE syncState != 'DELETED' ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<ExerciseRecord>>

    @Query("SELECT * FROM exercise_record ORDER BY date DESC")
    suspend fun all(): List<ExerciseRecord>

    @Query("SELECT * FROM exercise_record WHERE syncState != 'SYNCED'")
    suspend fun dirty(): List<ExerciseRecord>

    @Query("SELECT * FROM exercise_record WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): ExerciseRecord?

    @Query("SELECT * FROM exercise_record WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): ExerciseRecord?

    @Upsert
    suspend fun upsert(record: ExerciseRecord): Long

    @Query("DELETE FROM exercise_record")
    suspend fun deleteAll()

    @Query("DELETE FROM exercise_record WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE exercise_record SET syncState = :state, " +
            "remoteId = COALESCE(:remoteId, remoteId), lastError = :error WHERE id = :id"
    )
    suspend fun updateSync(id: Long, state: String, remoteId: String? = null, error: String? = null)

    @Query(
        "UPDATE exercise_record SET syncState = 'DELETED', deleteRemote = :deleteRemote, " +
            "updatedAt = :now WHERE id = :id"
    )
    suspend fun markDeleted(id: Long, deleteRemote: Boolean, now: Long = System.currentTimeMillis())
}

@Dao
interface SocialDao {

    @Query("SELECT * FROM social_gift WHERE syncState != 'DELETED' ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<SocialGift>>

    @Query("SELECT * FROM social_gift ORDER BY date DESC")
    suspend fun all(): List<SocialGift>

    @Query("SELECT * FROM social_gift WHERE syncState != 'SYNCED'")
    suspend fun dirty(): List<SocialGift>

    @Query("SELECT * FROM social_gift WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): SocialGift?

    @Query("SELECT * FROM social_gift WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): SocialGift?

    @Upsert
    suspend fun upsert(gift: SocialGift): Long

    @Query("DELETE FROM social_gift")
    suspend fun deleteAll()

    @Query("DELETE FROM social_gift WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE social_gift SET syncState = :state, " +
            "remoteId = COALESCE(:remoteId, remoteId), lastError = :error WHERE id = :id"
    )
    suspend fun updateSync(id: Long, state: String, remoteId: String? = null, error: String? = null)

    @Query(
        "UPDATE social_gift SET syncState = 'DELETED', deleteRemote = :deleteRemote, " +
            "updatedAt = :now WHERE id = :id"
    )
    suspend fun markDeleted(id: Long, deleteRemote: Boolean, now: Long = System.currentTimeMillis())

    @Query(
        "SELECT COALESCE(SUM(amount), 0) FROM social_gift " +
            "WHERE syncState != 'DELETED' AND direction = :direction AND date BETWEEN :from AND :to"
    )
    suspend fun sumByDirection(direction: String, from: Long, to: Long): Double
}

@Dao
interface FishingDao {

    @Query("SELECT * FROM fishing_diary WHERE syncState != 'DELETED' ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<FishingDiary>>

    @Query("SELECT * FROM fishing_diary ORDER BY date DESC")
    suspend fun all(): List<FishingDiary>

    @Query("SELECT * FROM fishing_diary WHERE syncState != 'SYNCED'")
    suspend fun dirty(): List<FishingDiary>

    @Query("SELECT * FROM fishing_diary WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): FishingDiary?

    @Query("SELECT * FROM fishing_diary WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): FishingDiary?

    @Upsert
    suspend fun upsert(entry: FishingDiary): Long

    @Query("DELETE FROM fishing_diary")
    suspend fun deleteAll()

    @Query("DELETE FROM fishing_diary WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE fishing_diary SET syncState = :state, " +
            "remoteId = COALESCE(:remoteId, remoteId), lastError = :error WHERE id = :id"
    )
    suspend fun updateSync(id: Long, state: String, remoteId: String? = null, error: String? = null)

    @Query(
        "UPDATE fishing_diary SET syncState = 'DELETED', deleteRemote = :deleteRemote, " +
            "updatedAt = :now WHERE id = :id"
    )
    suspend fun markDeleted(id: Long, deleteRemote: Boolean, now: Long = System.currentTimeMillis())

    @Query("SELECT COALESCE(SUM(weightJin), 0) FROM fishing_diary " +
        "WHERE syncState != 'DELETED' AND date BETWEEN :from AND :to")
    suspend fun sumWeight(from: Long, to: Long): Double
}

@Dao
interface BirthdayDao {

    /** 排序按「今年公历生日」，算不出来的（农历待换算）排最后 */
    @Query(
        "SELECT * FROM birthday_entry WHERE syncState != 'DELETED' " +
            "ORDER BY COALESCE(thisYearSolar, birthDate) ASC"
    )
    fun observeAll(): Flow<List<BirthdayEntry>>

    @Query("SELECT * FROM birthday_entry ORDER BY COALESCE(thisYearSolar, birthDate) ASC")
    suspend fun all(): List<BirthdayEntry>

    @Query("SELECT * FROM birthday_entry WHERE syncState != 'SYNCED'")
    suspend fun dirty(): List<BirthdayEntry>

    @Query("SELECT * FROM birthday_entry WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): BirthdayEntry?

    @Query("SELECT * FROM birthday_entry WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): BirthdayEntry?

    @Upsert
    suspend fun upsert(entry: BirthdayEntry): Long

    @Query("DELETE FROM birthday_entry")
    suspend fun deleteAll()

    @Query("DELETE FROM birthday_entry WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE birthday_entry SET syncState = :state, " +
            "remoteId = COALESCE(:remoteId, remoteId), lastError = :error WHERE id = :id"
    )
    suspend fun updateSync(id: Long, state: String, remoteId: String? = null, error: String? = null)

    @Query(
        "UPDATE birthday_entry SET syncState = 'DELETED', deleteRemote = :deleteRemote, " +
            "updatedAt = :now WHERE id = :id"
    )
    suspend fun markDeleted(id: Long, deleteRemote: Boolean, now: Long = System.currentTimeMillis())

    /** 跨年后需要重算的：去年算的还没刷新的 */
    @Query("SELECT * FROM birthday_entry WHERE syncState != 'DELETED' AND updatedFlag = '否'")
    suspend fun needRecalculate(): List<BirthdayEntry>
}

// ──────────────────────────────────────────────
// 选项表
// ──────────────────────────────────────────────

@Dao
interface OptionDao {

    @Query("SELECT * FROM option_item WHERE kind = :kind AND enabled = 1 ORDER BY sortOrder ASC, name ASC")
    fun observeEnabled(kind: String): Flow<List<OptionItem>>

    @Query("SELECT * FROM option_item WHERE kind = :kind AND enabled = 1 ORDER BY sortOrder ASC, name ASC")
    suspend fun enabled(kind: String): List<OptionItem>

    @Query("SELECT * FROM option_item WHERE kind = :kind ORDER BY sortOrder ASC, name ASC")
    suspend fun all(kind: String): List<OptionItem>

    @Query("SELECT COUNT(*) FROM option_item WHERE kind = :kind")
    suspend fun count(kind: String): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM option_item WHERE kind = :kind")
    suspend fun maxSort(kind: String): Int

    @Query("SELECT * FROM option_item WHERE kind = :kind AND name = :name LIMIT 1")
    suspend fun find(kind: String, name: String): OptionItem?

    @Query(
        "SELECT * FROM option_item WHERE kind = :kind " +
            "AND name = :name AND usageType = :usageType LIMIT 1",
    )
    suspend fun findByBusinessKey(
        kind: String,
        name: String,
        usageType: String,
    ): OptionItem?

    @Query(
        "UPDATE option_item SET uuid = :uuid, remoteId = :remoteId, " +
            "syncState = :state, lastError = NULL WHERE id = :id",
    )
    suspend fun bindRemote(
        id: Long,
        uuid: String,
        remoteId: String,
        state: String,
    )

    @Query("SELECT * FROM option_item WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): OptionItem?

    @Query("SELECT * FROM option_item WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): OptionItem?

    @Query("SELECT * FROM option_item WHERE syncState != 'SYNCED'")
    suspend fun dirty(): List<OptionItem>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<OptionItem>)

    @Upsert
    suspend fun upsert(item: OptionItem): Long

    @Query("DELETE FROM option_item")
    suspend fun deleteAll()

    @Query("DELETE FROM option_item WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE option_item SET syncState = :state, " +
            "remoteId = COALESCE(:remoteId, remoteId), lastError = :error WHERE id = :id"
    )
    suspend fun updateSync(id: Long, state: String, remoteId: String? = null, error: String? = null)
}

// ──────────────────────────────────────────────
// 附件上传任务
// ──────────────────────────────────────────────

@Dao
interface MediaJobDao {

    @Query("SELECT * FROM media_job WHERE state IN ('WAIT', 'FAILED', 'UPLOADING') ORDER BY id ASC")
    suspend fun pending(): List<MediaJob>

    @Query("SELECT * FROM media_job WHERE recordUuid = :uuid ORDER BY id ASC")
    suspend fun byRecord(uuid: String): List<MediaJob>

    @Query("SELECT * FROM media_job WHERE recordUuid = :uuid AND state != 'UPLOADED' ORDER BY id ASC")
    fun observePending(uuid: String): Flow<List<MediaJob>>

    @Upsert
    suspend fun upsert(job: MediaJob): Long

    @Query("DELETE FROM media_job")
    suspend fun deleteAll()

    @Query("DELETE FROM media_job WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM media_job WHERE recordUuid = :uuid")
    suspend fun deleteByRecord(uuid: String)
}

// ──────────────────────────────────────────────
// 本地通知记录（不同步到云端）
// ──────────────────────────────────────────────

@Dao
interface MailBackupDao {

    @Query("SELECT * FROM mail_backup_record ORDER BY createdAt DESC LIMIT 200")
    fun observeAll(): Flow<List<MailBackupRecord>>

    @Query(
        "SELECT * FROM mail_backup_record " +
            "WHERE dayKey = :dayKey AND success = 1 ORDER BY createdAt DESC LIMIT 1"
    )
    suspend fun successForDay(dayKey: String): MailBackupRecord?

    @Insert
    suspend fun insert(record: MailBackupRecord): Long

    @Query("DELETE FROM mail_backup_record WHERE createdAt < :before")
    suspend fun deleteOlderThan(before: Long)
}

@Dao
interface NotificationDao {

    @Query("SELECT * FROM notification_event ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<NotificationEvent>>

    @Query("SELECT COUNT(*) FROM notification_event WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert
    suspend fun insert(event: NotificationEvent)

    @Query("UPDATE notification_event SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE notification_event SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM notification_event WHERE createdAt < :before")
    suspend fun deleteOlderThan(before: Long)
}
