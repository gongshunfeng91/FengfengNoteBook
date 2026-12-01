package com.fengfeng.notebook.data.mail

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.config.ConfigSnapshot
import com.fengfeng.notebook.data.db.AppDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import net.lingala.zip4j.ZipFile
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "DatabaseRestore"
private val backupJson = Json { ignoreUnknownKeys = true }

/**
 * 从用户选择的备份恢复。
 *
 * 新备份是 ZIP：fengfengnote.db + config.json（全量配置）。
 * 旧备份是单个 .db：只恢复数据库。
 *
 * 不关闭 Room、不杀进程：事务式导入业务表，失败自动回滚。
 */
@Singleton
class DatabaseRestoreService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val config: ConfigRepository,
    private val database: AppDatabase,
) {

    private val tables = listOf(
        "ledger_entry",
        "exercise_record",
        "social_gift",
        "fishing_diary",
        "birthday_entry",
        "option_item",
        "media_job",
        "notification_event",
        "mail_backup_record",
    )

    /**
     * @param requestPassword 备份包加密时回调，由界面弹出输入框收集解压密码；
     * 返回 null 表示用户取消，返回空白表示未填写。
     */
    suspend fun restore(uri: Uri, requestPassword: suspend () -> String?): String? =
        withContext(Dispatchers.IO) {
        Log.d(TAG, "开始恢复：$uri")
        val stamp = System.currentTimeMillis()
        val raw = File(context.cacheDir, "restore-$stamp.bin")
        val restoredDb = File(context.cacheDir, "restore-$stamp.db")
        var configJson: String? = null

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                raw.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext "恢复失败：无法读取所选文件"

            val header = ByteArray(16)
            FileInputStream(raw).use { it.read(header) }
            val isZip = header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()

            if (isZip) {
                val encrypted = runCatching { ZipFile(raw).isEncrypted }.getOrDefault(false)
                if (encrypted) {
                    val password = requestPassword()
                    if (password == null) {
                        return@withContext "已取消恢复"
                    }
                    if (password.isBlank()) {
                        return@withContext "恢复失败：请填写解压密码"
                    }
                    val extracted = runCatching {
                        val zipFile = ZipFile(raw, password.toCharArray())
                        zipFile.fileHeaders.forEach { header ->
                            when (header.fileName) {
                                "fengfengnote.db" -> restoredDb.outputStream().use { out ->
                                    zipFile.getInputStream(header).use { it.copyTo(out) }
                                }
                                "config.json" -> zipFile.getInputStream(header).use { input ->
                                    configJson = String(input.readBytes(), Charsets.UTF_8)
                                }
                            }
                        }
                    }
                    if (extracted.isFailure) {
                        return@withContext "恢复失败：解压密码错误或备份包损坏"
                    }
                } else {
                    ZipInputStream(FileInputStream(raw)).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            when (entry.name) {
                                "fengfengnote.db" -> restoredDb.outputStream().use { zip.copyTo(it) }
                                "config.json" -> configJson = String(zip.readBytes(), Charsets.UTF_8)
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                }
                if (!restoredDb.exists()) {
                    return@withContext "恢复失败：备份包里缺少数据库文件"
                }
            } else {
                if (String(header, Charsets.ISO_8859_1) != "SQLite format 3\u0000") {
                    return@withContext "恢复失败：所选文件不是有效的 SQLite 数据库或备份包"
                }
                raw.copyTo(restoredDb, overwrite = true)
            }

            val imported = SQLiteDatabase.openDatabase(
                restoredDb.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            try {
                val current = database.openHelper.writableDatabase
                if (imported.version != current.version) {
                    return@withContext "恢复失败：数据库版本不兼容，请使用当前版本导出的备份"
                }
                val currentTables = tableNames(current)
                val importedTables = tableNames(imported)
                if (!importedTables.containsAll(tables)) {
                    return@withContext "恢复失败：所选文件不是锋锋记事簿数据库"
                }
                tables.forEach { table ->
                    if (table !in currentTables) {
                        return@withContext "恢复失败：缺少数据表 $table"
                    }
                    val currentColumns = columns(current, table)
                    val importedColumns = columns(imported, table)
                    if (currentColumns != importedColumns) {
                        return@withContext "恢复失败：数据表 $table 结构不兼容"
                    }
                }

                val path = restoredDb.absolutePath.replace("'", "''")
                current.execSQL("ATTACH DATABASE '$path' AS restore")
                try {
                    current.beginTransaction()
                    try {
                        tables.forEach { table ->
                            current.execSQL("DELETE FROM main.$table")
                            current.execSQL("INSERT INTO main.$table SELECT * FROM restore.$table")
                        }
                        current.setTransactionSuccessful()
                    } finally {
                        current.endTransaction()
                    }
                } finally {
                    runCatching { current.execSQL("DETACH DATABASE restore") }
                }
            } finally {
                imported.close()
            }

            val json = configJson
            if (!json.isNullOrBlank()) {
                Log.d(TAG, "恢复配置快照")
                val snapshot = backupJson.decodeFromString<ConfigSnapshot>(json)
                config.restoreSnapshot(snapshot)
            }

            Log.d(TAG, "恢复完成，配置=${configJson != null}")
            null
        } catch (e: Exception) {
            Log.e(TAG, "恢复失败", e)
            "恢复失败：${e.message ?: "未知错误"}"
        } finally {
            runCatching { raw.delete() }
            runCatching { restoredDb.delete() }
        }
    }

    private fun tableNames(db: SQLiteDatabase): Set<String> =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }

    private fun tableNames(db: androidx.sqlite.db.SupportSQLiteDatabase): Set<String> =
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }

    private fun columns(db: SQLiteDatabase, table: String): List<String> =
        db.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(1))
            }
        }

    private fun columns(
        db: androidx.sqlite.db.SupportSQLiteDatabase,
        table: String,
    ): List<String> = db.query("PRAGMA table_info(`$table`)").use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.getString(1))
        }
    }
}
