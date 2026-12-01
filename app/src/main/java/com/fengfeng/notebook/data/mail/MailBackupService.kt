package com.fengfeng.notebook.data.mail

import android.content.Context
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.db.AppDatabase
import com.fengfeng.notebook.data.db.MailBackupDao
import com.fengfeng.notebook.data.db.MailBackupRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.activation.DataHandler
import javax.activation.FileDataSource
import javax.inject.Inject
import javax.inject.Singleton
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

data class MailBackupResult(
    val success: Boolean,
    val message: String,
    val at: Long = System.currentTimeMillis(),
)

@Singleton
class MailBackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val config: ConfigRepository,
    private val database: AppDatabase,
    private val dao: MailBackupDao,
) {

    /** 每天打开 App 时调用；当天已成功备份则跳过。 */
    suspend fun backupIfNeededToday(): MailBackupResult? = withContext(Dispatchers.IO) {
        if (!config.mailAutoBackup.first()) return@withContext null
        val mail = config.mailConfigNow()
        if (!mail.configured) return@withContext null
        val day = dayKey(System.currentTimeMillis())
        if (dao.successForDay(day) != null) return@withContext null
        backupNow()
    }

    /** 手动立即备份，成功后记录当天已备份。 */
    suspend fun backupNow(): MailBackupResult = withContext(Dispatchers.IO) {
        val at = System.currentTimeMillis()
        val day = dayKey(at)
        val mail = config.mailConfigNow()
        val result = if (!mail.configured) {
            MailBackupResult(false, "还没有配置完整的邮箱信息", at)
        } else {
            runCatching { sendDatabase(mail, day) }
                .fold(
                    onSuccess = { MailBackupResult(true, "完整备份已发送到 ${mail.to}", at) },
                    onFailure = {
                        MailBackupResult(false, it.message ?: "邮件发送失败", at)
                    },
                )
        }
        runCatching {
            dao.insert(
                MailBackupRecord(
                    dayKey = day,
                    createdAt = at,
                    success = result.success,
                    message = result.message,
                )
            )
            // 只保留一年记录
            dao.deleteOlderThan(at - 365L * 24 * 60 * 60 * 1000)
        }
        result
    }

    private suspend fun writeBackupZip(backup: File, dbFile: File, mail: MailConfig) {
        val configFile = File(context.cacheDir, "fengfengnote-config.json")
        configFile.writeText(Json.encodeToString(config.snapshotNow()), Charsets.UTF_8)
        try {
            if (mail.zipPassword.isBlank()) {
                ZipOutputStream(backup.outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry("fengfengnote.db"))
                    dbFile.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("config.json"))
                    configFile.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            } else {
                if (backup.exists()) backup.delete()
                val zip = ZipFile(backup, mail.zipPassword.toCharArray())
                zip.addFile(dbFile, encryptedParams("fengfengnote.db"))
                zip.addFile(configFile, encryptedParams("config.json"))
            }
        } finally {
            configFile.delete()
        }
    }

    private fun encryptedParams(entryName: String): ZipParameters = ZipParameters().apply {
        isEncryptFiles = true
        encryptionMethod = EncryptionMethod.AES
        fileNameInZip = entryName
    }

    private suspend fun sendDatabase(mail: MailConfig, day: String) {
        val dbFile = context.getDatabasePath(AppDatabase.NAME)
        check(dbFile.exists()) { "本地数据库文件不存在" }

        // 先把 WAL 落盘，再复制主库，避免邮件里的数据落后一截。
        runCatching {
            database.openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(TRUNCATE)")
                .use { it.moveToFirst() }
        }

        val backup = File(context.cacheDir, "fengfengnote-backup-$day.zip")
        writeBackupZip(backup, dbFile, mail)

        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.host", mail.host)
            put("mail.smtp.port", mail.port.toString())
            put("mail.smtp.connectiontimeout", "20000")
            put("mail.smtp.timeout", "30000")
            put("mail.smtp.writetimeout", "30000")
            if (mail.port == 465 || mail.port == 994) {
                put("mail.smtp.ssl.enable", "true")
                put("mail.smtp.socketFactory.port", mail.port.toString())
                put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory")
            } else {
                put("mail.smtp.starttls.enable", "true")
                put("mail.smtp.starttls.required", "true")
            }
        }

        val session = Session.getInstance(
            props,
            object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication =
                    PasswordAuthentication(mail.from, mail.password)
            },
        )

        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(mail.from))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(mail.to))
            subject = "锋锋记事簿完整备份 $day"
            val body = MimeBodyPart().apply {
                setText(
                    "锋锋记事簿完整备份\n\n日期：$day\n" +
                        "附件 ZIP 包含本地 SQLite 数据库和应用配置，请妥善保存。" +
                        if (mail.zipPassword.isBlank()) "" else "\n附件已加密，解压密码为邮箱配置中的解压密码。",
                    "UTF-8",
                )
            }
            val attachment = MimeBodyPart().apply {
                dataHandler = DataHandler(FileDataSource(backup))
                fileName = backup.name
            }
            setContent(MimeMultipart().apply {
                addBodyPart(body)
                addBodyPart(attachment)
            })
        }
        Transport.send(message)
        backup.delete()
    }

    private fun dayKey(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(millis))
}
