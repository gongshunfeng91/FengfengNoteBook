package com.fengfeng.notebook.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 本地主库。
 *
 * v2：5 张业务表按新字段重建，并加入选项表镜像与附件上传任务表。
 * v3：生日表加 `derivedYear`，用于跨年自动重置派生字段。
 * v4：5 张业务表加 `deleteRemote`，区分「只删本地」与「连云端一起删」。
 * v5：选项表加 `usageType`（支出 / 入账 / 通用），供分类管理分组。
 * v8：钓鱼表加 `tailCount`（尾数）；升级即清空本地测试数据，随后从云端覆盖。
 * 项目尚未发布、无历史数据，升级一律走破坏性迁移（见 AppModule）。
 */
@Database(
    entities = [
        LedgerEntry::class,
        ExerciseRecord::class,
        SocialGift::class,
        FishingDiary::class,
        BirthdayEntry::class,
        OptionItem::class,
        MediaJob::class,
        NotificationEvent::class,
        MailBackupRecord::class,
    ],
    version = 13,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun socialDao(): SocialDao
    abstract fun fishingDao(): FishingDao
    abstract fun birthdayDao(): BirthdayDao
    abstract fun optionDao(): OptionDao
    abstract fun mediaJobDao(): MediaJobDao
    abstract fun notificationDao(): NotificationDao
    abstract fun mailBackupDao(): MailBackupDao

    companion object {
        const val NAME = "fengfengnote.db"

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS mail_backup_record (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "dayKey TEXT NOT NULL, " +
                        "createdAt INTEGER NOT NULL, " +
                        "success INTEGER NOT NULL, " +
                        "message TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_mail_backup_record_dayKey " +
                        "ON mail_backup_record (dayKey)",
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 旧系统预置分类已不符合当前云表，清掉后由 ensureSeeded 按新表重建
                db.execSQL("DELETE FROM option_item WHERE builtin = 1")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_option_item_kind_uuid")
                // 业务键重复项：优先保留已绑定云端的记录，其次保留最早创建的一条
                db.execSQL(
                    "DELETE FROM option_item WHERE id IN (" +
                        "SELECT o.id FROM option_item o WHERE EXISTS (" +
                        "SELECT 1 FROM option_item x " +
                        "WHERE x.kind = o.kind AND x.name = o.name AND x.usageType = o.usageType " +
                        "AND (" +
                        "(CASE WHEN COALESCE(o.remoteId, '') = '' THEN 1 ELSE 0 END > " +
                        "CASE WHEN COALESCE(x.remoteId, '') = '' THEN 1 ELSE 0 END) " +
                        "OR (" +
                        "CASE WHEN COALESCE(o.remoteId, '') = '' THEN 1 ELSE 0 END = " +
                        "CASE WHEN COALESCE(x.remoteId, '') = '' THEN 1 ELSE 0 END " +
                        "AND o.id > x.id)" +
                        ")" +
                        ")" +
                        ")",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_option_item_kind_name_usageType " +
                        "ON option_item (kind, name, usageType)",
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS notification_event (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "title TEXT NOT NULL, " +
                        "message TEXT NOT NULL, " +
                        "isError INTEGER NOT NULL, " +
                        "isRead INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_notification_event_createdAt " +
                        "ON notification_event (createdAt)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_notification_event_isRead " +
                        "ON notification_event (isRead)",
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE option_item ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "UPDATE option_item SET uuid = " +
                        "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-' || " +
                        "lower(hex(randomblob(2))) || '-' || lower(hex(randomblob(2))) || '-' || " +
                        "lower(hex(randomblob(6)))",
                )
                db.execSQL("DROP INDEX IF EXISTS index_option_item_kind_name")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_option_item_kind_uuid " +
                        "ON option_item (kind, uuid)",
                )
            }
        }
    }
}
