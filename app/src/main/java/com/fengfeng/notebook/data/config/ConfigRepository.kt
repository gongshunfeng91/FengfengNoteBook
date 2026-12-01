package com.fengfeng.notebook.data.config

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fengfeng.notebook.data.NoteTable
import com.fengfeng.notebook.data.ai.AiConfig
import com.fengfeng.notebook.data.mail.MailConfig
import com.fengfeng.notebook.data.mail.MailProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.configDataStore by preferencesDataStore(name = "fengfengnote_config")

/**
 * 配置仓库。
 *
 * 分两类：
 *  - 普通配置（表 ID、开关、间隔）明文存
 *  - 敏感值（app_secret / 手机号 / user_access_token 不落盘）经 [SecureStore] 加密
 */
class ConfigRepository(
    private val context: Context,
    private val secureStore: SecureStore,
) {

    private object Keys {
        val APP_ID = stringPreferencesKey("app_id")
        val APP_SECRET_ENC = stringPreferencesKey("app_secret_enc")
        val APP_TOKEN = stringPreferencesKey("app_token")

        val TABLE_LEDGER = stringPreferencesKey("table_ledger")
        val TABLE_EXERCISE = stringPreferencesKey("table_exercise")
        val TABLE_SOCIAL = stringPreferencesKey("table_social")
        val TABLE_BIRTHDAY = stringPreferencesKey("table_birthday")
        val TABLE_FISHING = stringPreferencesKey("table_fishing")

        /** 三张选项表，可以为空（留空则选项只存本地） */
        val TABLE_OPTION_LEDGER = stringPreferencesKey("table_option_ledger")
        val TABLE_OPTION_EXERCISE = stringPreferencesKey("table_option_exercise")
        val TABLE_OPTION_FISH = stringPreferencesKey("table_option_fish")

        val USER_NAME = stringPreferencesKey("user_name")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
        val PHONE_ENC = stringPreferencesKey("phone_enc")
        val OPEN_ID = stringPreferencesKey("open_id")
        val LOGIN_TYPE = stringPreferencesKey("login_type")

        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val SYNC_INTERVAL_MIN = intPreferencesKey("sync_interval_min")
        val NOTIFY_ON_SUCCESS = booleanPreferencesKey("notify_on_success")
        val NOTIFY_ON_ERROR = booleanPreferencesKey("notify_on_error")
        val LAST_SYNC_AT = longPreferencesKey("last_sync_at")

        val MAIL_PROVIDER = stringPreferencesKey("mail_provider")
        val MAIL_HOST = stringPreferencesKey("mail_host")
        val MAIL_PORT = intPreferencesKey("mail_port")
        val MAIL_PASSWORD_ENC = stringPreferencesKey("mail_password_enc")
        val MAIL_ZIP_PASSWORD_ENC = stringPreferencesKey("mail_zip_password_enc")
        val MAIL_FROM = stringPreferencesKey("mail_from")
        val MAIL_TO = stringPreferencesKey("mail_to")
        val MAIL_STEP_DONE = booleanPreferencesKey("mail_step_done")
        val MAIL_AUTO_BACKUP = booleanPreferencesKey("mail_auto_backup")

        val AI_ASR_MODE = stringPreferencesKey("ai_asr_mode")
        val AI_ASR_ENDPOINT = stringPreferencesKey("ai_asr_endpoint")
        val AI_ASR_API_KEY_ENC = stringPreferencesKey("ai_asr_api_key_enc")
        val AI_ASR_RESOURCE_ID = stringPreferencesKey("ai_asr_resource_id")
        val AI_LLM_PLATFORM = stringPreferencesKey("ai_llm_platform")
        val AI_LLM_BASE_URL = stringPreferencesKey("ai_llm_base_url")
        val AI_LLM_API_KEY_ENC = stringPreferencesKey("ai_llm_api_key_enc")
        val AI_LLM_MODEL_ID = stringPreferencesKey("ai_llm_model_id")
        val AI_LLM_THINKING = booleanPreferencesKey("ai_llm_thinking")
        val AI_STEP_DONE = booleanPreferencesKey("ai_step_done")

        /** 是否已经主动弹过通知权限 */
        val NOTIFY_ASKED = booleanPreferencesKey("notify_asked")

        /** 是否已经引导过关闭电池优化 */
        val BATTERY_GUIDE_ASKED = booleanPreferencesKey("battery_guide_asked")

        /** 从「我的」重新进入向导时，强制从第一步开始 */
        val GUIDE_FORCE_CONFIG = booleanPreferencesKey("guide_force_config")

        /** 已经提醒过的生日，形如 `birthday:张三:2026`，避免一天内重复打扰 */
        val NOTIFIED_KEYS = stringSetPreferencesKey("notified_keys")

        /** 上次发月报的月份，形如 `2026-10` */
        val LAST_REPORT_MONTH = stringPreferencesKey("last_report_month")

        /** 是否已经做过一次「清空本地 → 拉取云端真实数据」 */
        val CLOUD_RESTORE_DONE = booleanPreferencesKey("cloud_restore_done")
    }

    companion object {
        const val LOGIN_NONE = "NONE"
        const val LOGIN_FEISHU = "FEISHU"
        const val LOGIN_LOCAL = "LOCAL"

        const val DEFAULT_INTERVAL_MIN = 60

        /** WorkManager 周期任务硬性最小值 */
        const val MIN_INTERVAL_MIN = 15

        /** 上限 7 天，防止填出荒谬的值 */
        const val MAX_INTERVAL_MIN = 7 * 24 * 60
    }

    // ─────────── 飞书应用 ───────────

    val appId: Flow<String> = context.configDataStore.data.map { it[Keys.APP_ID] ?: "" }
    val appSecret: Flow<String> = context.configDataStore.data.map {
        secureStore.decrypt(it[Keys.APP_SECRET_ENC])
    }
    val appToken: Flow<String> = context.configDataStore.data.map { it[Keys.APP_TOKEN] ?: "" }

    suspend fun appIdNow() = appId.first()
    suspend fun appSecretNow() = appSecret.first()
    suspend fun appTokenNow() = appToken.first()

    suspend fun saveAppConfig(appId: String, appSecret: String, appToken: String) {
        context.configDataStore.edit {
            it[Keys.APP_ID] = appId.trim()
            it[Keys.APP_SECRET_ENC] = secureStore.encrypt(appSecret.trim())
            it[Keys.APP_TOKEN] = appToken.trim()
        }
    }

    // ─────────── 各模块的表 ID ───────────

    fun tableId(table: NoteTable): Flow<String> = context.configDataStore.data.map {
        it[keyOf(table)] ?: ""
    }

    suspend fun tableIdNow(table: NoteTable): String = tableId(table).first()

    /** 批量保存表 ID；空串表示该模块暂不同步 */
    suspend fun saveTableId(table: NoteTable, tableId: String) {
        context.configDataStore.edit { it[keyOf(table)] = tableId.trim() }
    }

    /** 批量保存；未出现在 map 里的表保持原值 */
    suspend fun saveTableIds(ids: Map<NoteTable, String>) {
        context.configDataStore.edit { prefs ->
            ids.forEach { (table, id) -> prefs[keyOf(table)] = id.trim() }
        }
    }

    /** 兼容旧调用（向导暂时仍只填这 4 张） */
    suspend fun saveTableIds(ledger: String, exercise: String, social: String, birthday: String) {
        saveTableIds(
            mapOf(
                NoteTable.LEDGER to ledger,
                NoteTable.EXERCISE to exercise,
                NoteTable.SOCIAL to social,
                NoteTable.BIRTHDAY to birthday,
            )
        )
    }

    private fun keyOf(table: NoteTable) = when (table) {
        NoteTable.LEDGER -> Keys.TABLE_LEDGER
        NoteTable.EXERCISE -> Keys.TABLE_EXERCISE
        NoteTable.SOCIAL -> Keys.TABLE_SOCIAL
        NoteTable.BIRTHDAY -> Keys.TABLE_BIRTHDAY
        NoteTable.FISHING -> Keys.TABLE_FISHING
        NoteTable.LEDGER_CATEGORY -> Keys.TABLE_OPTION_LEDGER
        NoteTable.EXERCISE_TYPE -> Keys.TABLE_OPTION_EXERCISE
        NoteTable.FISH_SPECIES -> Keys.TABLE_OPTION_FISH
    }

    /** 已配置表 ID 的表（缺哪张就不同步那部分，但不算配置错误） */
    suspend fun configuredTables(): List<NoteTable> = NoteTable.entries.filter { tableIdNow(it).isNotBlank() }

    // ─────────── 账号 ───────────

    val userName: Flow<String> = context.configDataStore.data.map { it[Keys.USER_NAME] ?: "" }
    val avatarUrl: Flow<String> = context.configDataStore.data.map { it[Keys.AVATAR_URL] ?: "" }
    val openId: Flow<String> = context.configDataStore.data.map { it[Keys.OPEN_ID] ?: "" }
    val loginType: Flow<String> = context.configDataStore.data.map { it[Keys.LOGIN_TYPE] ?: LOGIN_NONE }
    val phone: Flow<String> = context.configDataStore.data.map {
        secureStore.decrypt(it[Keys.PHONE_ENC])
    }

    suspend fun userNameNow() = userName.first()
    suspend fun openIdNow() = openId.first()
    suspend fun loginTypeNow() = loginType.first()

    /** 飞书登录成功后调用（OAuth 回调里用） */
    suspend fun saveFeishuLogin(openId: String, name: String, phone: String, avatarUrl: String) {
        context.configDataStore.edit {
            it[Keys.LOGIN_TYPE] = LOGIN_FEISHU
            it[Keys.OPEN_ID] = openId
            it[Keys.USER_NAME] = name
            it[Keys.PHONE_ENC] = secureStore.encrypt(phone)
            it[Keys.AVATAR_URL] = avatarUrl
        }
    }

    /** 本地注册：没有飞书账号也能用，只是发不了月报 */
    suspend fun saveLocalLogin(name: String, phone: String) {
        context.configDataStore.edit {
            it[Keys.LOGIN_TYPE] = LOGIN_LOCAL
            it[Keys.OPEN_ID] = ""
            it[Keys.USER_NAME] = name.trim()
            it[Keys.PHONE_ENC] = secureStore.encrypt(phone.trim())
        }
    }

    suspend fun updateUserName(name: String) {
        context.configDataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }

    suspend fun logout() {
        context.configDataStore.edit {
            it[Keys.LOGIN_TYPE] = LOGIN_NONE
            it[Keys.OPEN_ID] = ""
            it[Keys.USER_NAME] = ""
            it[Keys.AVATAR_URL] = ""
            it[Keys.PHONE_ENC] = ""
        }
    }

    // ─────────── 引导 ───────────

    val onboardingCompleted: Flow<Boolean> = context.configDataStore.data.map {
        it[Keys.ONBOARDING_COMPLETED] ?: false
    }

    suspend fun onboardingCompletedNow() = onboardingCompleted.first()

    suspend fun markOnboardingCompleted() {
        context.configDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    suspend fun resetOnboarding() {
        context.configDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = false }
    }

    suspend fun guideForceConfigNow(): Boolean =
        context.configDataStore.data.map { it[Keys.GUIDE_FORCE_CONFIG] ?: false }.first()

    suspend fun markGuideForceConfig() {
        context.configDataStore.edit { it[Keys.GUIDE_FORCE_CONFIG] = true }
    }

    suspend fun clearGuideForceConfig() {
        context.configDataStore.edit { it.remove(Keys.GUIDE_FORCE_CONFIG) }
    }

    // ─────────── 同步设置 ───────────

    val autoSync: Flow<Boolean> = context.configDataStore.data.map { it[Keys.AUTO_SYNC] ?: true }
    val syncIntervalMin: Flow<Int> = context.configDataStore.data.map {
        it[Keys.SYNC_INTERVAL_MIN] ?: DEFAULT_INTERVAL_MIN
    }
    val notifyOnSuccess: Flow<Boolean> = context.configDataStore.data.map {
        it[Keys.NOTIFY_ON_SUCCESS] ?: true
    }
    val notifyOnError: Flow<Boolean> = context.configDataStore.data.map {
        it[Keys.NOTIFY_ON_ERROR] ?: true
    }
    val lastSyncAt: Flow<Long> = context.configDataStore.data.map { it[Keys.LAST_SYNC_AT] ?: 0L }

    suspend fun autoSyncNow() = autoSync.first()
    suspend fun syncIntervalMinNow() = syncIntervalMin.first()
    suspend fun notifyOnSuccessNow() = notifyOnSuccess.first()
    suspend fun notifyOnErrorNow() = notifyOnError.first()
    suspend fun lastSyncAtNow() = lastSyncAt.first()

    suspend fun setAutoSync(enabled: Boolean) {
        context.configDataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun setSyncInterval(min: Int) {
        context.configDataStore.edit {
            it[Keys.SYNC_INTERVAL_MIN] = min.coerceIn(MIN_INTERVAL_MIN, MAX_INTERVAL_MIN)
        }
    }

    suspend fun setNotifyOnSuccess(enabled: Boolean) {
        context.configDataStore.edit { it[Keys.NOTIFY_ON_SUCCESS] = enabled }
    }

    suspend fun setNotifyOnError(enabled: Boolean) {
        context.configDataStore.edit { it[Keys.NOTIFY_ON_ERROR] = enabled }
    }

    val notifyAsked: Flow<Boolean> = context.configDataStore.data.map { it[Keys.NOTIFY_ASKED] ?: false }

    suspend fun markNotifyAsked() {
        context.configDataStore.edit { it[Keys.NOTIFY_ASKED] = true }
    }

    val batteryGuideAsked: Flow<Boolean> = context.configDataStore.data.map {
        it[Keys.BATTERY_GUIDE_ASKED] ?: false
    }

    suspend fun markBatteryGuideAsked() {
        context.configDataStore.edit { it[Keys.BATTERY_GUIDE_ASKED] = true }
    }

    suspend fun markSynced() {
        context.configDataStore.edit { it[Keys.LAST_SYNC_AT] = System.currentTimeMillis() }
    }

    // ─────────── 邮箱备份 ───────────

    val mailProvider: Flow<String> = context.configDataStore.data.map {
        it[Keys.MAIL_PROVIDER] ?: MailProvider.QQ.name
    }
    val mailHost: Flow<String> = context.configDataStore.data.map {
        it[Keys.MAIL_HOST] ?: MailProvider.QQ.host
    }
    val mailPort: Flow<Int> = context.configDataStore.data.map {
        it[Keys.MAIL_PORT] ?: MailProvider.QQ.port
    }
    val mailPassword: Flow<String> = context.configDataStore.data.map {
        secureStore.decrypt(it[Keys.MAIL_PASSWORD_ENC])
    }
    val mailZipPassword: Flow<String> = context.configDataStore.data.map {
        secureStore.decrypt(it[Keys.MAIL_ZIP_PASSWORD_ENC])
    }
    val mailFrom: Flow<String> = context.configDataStore.data.map { it[Keys.MAIL_FROM] ?: "" }
    val mailTo: Flow<String> = context.configDataStore.data.map { it[Keys.MAIL_TO] ?: "" }
    val mailStepDone: Flow<Boolean> = context.configDataStore.data.map {
        it[Keys.MAIL_STEP_DONE] ?: false
    }
    val mailAutoBackup: Flow<Boolean> = context.configDataStore.data.map {
        it[Keys.MAIL_AUTO_BACKUP] ?: true
    }

    suspend fun mailConfigNow(): MailConfig = MailConfig(
        provider = mailProvider.first(),
        host = mailHost.first(),
        port = mailPort.first(),
        password = mailPassword.first(),
        zipPassword = mailZipPassword.first(),
        from = mailFrom.first(),
        to = mailTo.first(),
    )

    suspend fun saveMailConfig(
        provider: String,
        host: String,
        port: Int,
        password: String,
        from: String,
        to: String,
        zipPassword: String,
    ) {
        context.configDataStore.edit {
            it[Keys.MAIL_PROVIDER] = provider
            it[Keys.MAIL_HOST] = host.trim()
            it[Keys.MAIL_PORT] = port
            it[Keys.MAIL_PASSWORD_ENC] = secureStore.encrypt(password.trim())
            it[Keys.MAIL_ZIP_PASSWORD_ENC] = secureStore.encrypt(zipPassword)
            it[Keys.MAIL_FROM] = from.trim()
            it[Keys.MAIL_TO] = to.trim()
            it[Keys.MAIL_STEP_DONE] = true
        }
    }

    suspend fun markMailStepDone() {
        context.configDataStore.edit { it[Keys.MAIL_STEP_DONE] = true }
    }

    suspend fun setMailAutoBackup(enabled: Boolean) {
        context.configDataStore.edit { it[Keys.MAIL_AUTO_BACKUP] = enabled }
    }

    // ─────────── AI 语音配置 ───────────

    val aiConfig: Flow<AiConfig> = context.configDataStore.data.map { prefs ->
        AiConfig(
            asrMode = prefs[Keys.AI_ASR_MODE] ?: "NONSTREAM",
            asrEndpoint = prefs[Keys.AI_ASR_ENDPOINT]
                ?: "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_nostream",
            asrApiKey = secureStore.decrypt(prefs[Keys.AI_ASR_API_KEY_ENC]),
            asrResourceId = prefs[Keys.AI_ASR_RESOURCE_ID] ?: "volc.seedasr.sauc.duration",
            llmPlatform = prefs[Keys.AI_LLM_PLATFORM] ?: "VOLC",
            llmBaseUrl = prefs[Keys.AI_LLM_BASE_URL]
                ?: "https://ark.cn-beijing.volces.com/api/v3",
            llmApiKey = secureStore.decrypt(prefs[Keys.AI_LLM_API_KEY_ENC]),
            modelId = prefs[Keys.AI_LLM_MODEL_ID] ?: "",
            thinkingEnabled = prefs[Keys.AI_LLM_THINKING] ?: false,
        )
    }

    val aiStepDone: Flow<Boolean> = context.configDataStore.data.map {
        it[Keys.AI_STEP_DONE] ?: false
    }

    suspend fun aiStepDoneNow(): Boolean = aiStepDone.first()

    suspend fun markAiStepDone() {
        context.configDataStore.edit { it[Keys.AI_STEP_DONE] = true }
    }

    suspend fun aiConfigNow(): AiConfig = aiConfig.first()

    suspend fun saveAiConfig(config: AiConfig) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.AI_ASR_MODE] = config.asrMode
            prefs[Keys.AI_ASR_ENDPOINT] = config.asrEndpoint
            prefs[Keys.AI_ASR_API_KEY_ENC] = secureStore.encrypt(config.asrApiKey)
            prefs[Keys.AI_ASR_RESOURCE_ID] = config.asrResourceId
            prefs[Keys.AI_LLM_PLATFORM] = config.llmPlatform
            prefs[Keys.AI_LLM_BASE_URL] = config.llmBaseUrl
            prefs[Keys.AI_LLM_API_KEY_ENC] = secureStore.encrypt(config.llmApiKey)
            prefs[Keys.AI_LLM_MODEL_ID] = config.modelId
            prefs[Keys.AI_LLM_THINKING] = config.thinkingEnabled
            prefs[Keys.AI_STEP_DONE] = true
        }
    }

    suspend fun cloudRestoreDoneNow(): Boolean =
        context.configDataStore.data.map { it[Keys.CLOUD_RESTORE_DONE] ?: false }.first()

    suspend fun markCloudRestoreDone() {
        context.configDataStore.edit { it[Keys.CLOUD_RESTORE_DONE] = true }
    }

    // ─────────── 提醒去重 / 月报 ───────────

    suspend fun notifiedKeysNow(): Set<String> =
        context.configDataStore.data.map { it[Keys.NOTIFIED_KEYS] ?: emptySet() }.first()

    suspend fun markNotified(key: String) {
        context.configDataStore.edit { prefs ->
            val keys = prefs[Keys.NOTIFIED_KEYS] ?: emptySet()
            // 只保留最近 200 条，避免无限增长
            prefs[Keys.NOTIFIED_KEYS] = (keys + key).toList().takeLast(200).toSet()
        }
    }

    suspend fun lastReportMonthNow(): String =
        context.configDataStore.data.map { it[Keys.LAST_REPORT_MONTH] ?: "" }.first()

    suspend fun setLastReportMonth(monthKey: String) {
        context.configDataStore.edit { it[Keys.LAST_REPORT_MONTH] = monthKey }
    }

    // ─────────── 全量配置备份 ───────────

    suspend fun snapshotNow(): ConfigSnapshot = ConfigSnapshot(
        appId = appIdNow(),
        appSecret = appSecretNow(),
        appToken = appTokenNow(),
        tableIds = NoteTable.entries.associate { it.configKey to tableIdNow(it) },
        userName = userNameNow(),
        avatarUrl = avatarUrl.first(),
        phone = phone.first(),
        openId = openIdNow(),
        loginType = loginTypeNow(),
        onboardingCompleted = onboardingCompletedNow(),
        autoSync = autoSyncNow(),
        syncIntervalMin = syncIntervalMinNow(),
        notifyOnSuccess = notifyOnSuccessNow(),
        notifyOnError = notifyOnErrorNow(),
        lastSyncAt = lastSyncAtNow(),
        notifiedKeys = notifiedKeysNow().toList(),
        lastReportMonth = lastReportMonthNow(),
        cloudRestoreDone = cloudRestoreDoneNow(),
        guideForceConfig = guideForceConfigNow(),
        notifyAsked = notifyAsked.first(),
        batteryGuideAsked = batteryGuideAsked.first(),
        mailProvider = mailProvider.first(),
        mailHost = mailHost.first(),
        mailPort = mailPort.first(),
        mailPassword = mailPassword.first(),
        mailZipPassword = mailZipPassword.first(),
        mailFrom = mailFrom.first(),
        mailTo = mailTo.first(),
        mailStepDone = mailStepDone.first(),
        mailAutoBackup = mailAutoBackup.first(),
        aiAsrMode = aiConfigNow().asrMode,
        aiAsrEndpoint = aiConfigNow().asrEndpoint,
        aiAsrApiKey = aiConfigNow().asrApiKey,
        aiAsrResourceId = aiConfigNow().asrResourceId,
        aiLlmPlatform = aiConfigNow().llmPlatform,
        aiLlmBaseUrl = aiConfigNow().llmBaseUrl,
        aiLlmApiKey = aiConfigNow().llmApiKey,
        aiModelId = aiConfigNow().modelId,
        aiThinkingEnabled = aiConfigNow().thinkingEnabled,
        aiStepDone = aiStepDoneNow(),
    )

    suspend fun restoreSnapshot(snapshot: ConfigSnapshot) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.APP_ID] = snapshot.appId
            prefs[Keys.APP_SECRET_ENC] = secureStore.encrypt(snapshot.appSecret)
            prefs[Keys.APP_TOKEN] = snapshot.appToken
            NoteTable.entries.forEach { table ->
                prefs[keyOf(table)] = snapshot.tableIds[table.configKey].orEmpty()
            }

            prefs[Keys.USER_NAME] = snapshot.userName
            prefs[Keys.AVATAR_URL] = snapshot.avatarUrl
            prefs[Keys.PHONE_ENC] = secureStore.encrypt(snapshot.phone)
            prefs[Keys.OPEN_ID] = snapshot.openId
            prefs[Keys.LOGIN_TYPE] = snapshot.loginType

            prefs[Keys.ONBOARDING_COMPLETED] = snapshot.onboardingCompleted
            prefs[Keys.AUTO_SYNC] = snapshot.autoSync
            prefs[Keys.SYNC_INTERVAL_MIN] = snapshot.syncIntervalMin
            prefs[Keys.NOTIFY_ON_SUCCESS] = snapshot.notifyOnSuccess
            prefs[Keys.NOTIFY_ON_ERROR] = snapshot.notifyOnError
            prefs[Keys.LAST_SYNC_AT] = snapshot.lastSyncAt
            prefs[Keys.NOTIFIED_KEYS] = snapshot.notifiedKeys.takeLast(200).toSet()
            prefs[Keys.LAST_REPORT_MONTH] = snapshot.lastReportMonth
            prefs[Keys.CLOUD_RESTORE_DONE] = snapshot.cloudRestoreDone
            prefs[Keys.GUIDE_FORCE_CONFIG] = snapshot.guideForceConfig
            prefs[Keys.NOTIFY_ASKED] = snapshot.notifyAsked
            prefs[Keys.BATTERY_GUIDE_ASKED] = snapshot.batteryGuideAsked

            prefs[Keys.MAIL_PROVIDER] = snapshot.mailProvider
            prefs[Keys.MAIL_HOST] = snapshot.mailHost
            prefs[Keys.MAIL_PORT] = snapshot.mailPort
            prefs[Keys.MAIL_PASSWORD_ENC] = secureStore.encrypt(snapshot.mailPassword)
            prefs[Keys.MAIL_ZIP_PASSWORD_ENC] = secureStore.encrypt(snapshot.mailZipPassword)
            prefs[Keys.MAIL_FROM] = snapshot.mailFrom
            prefs[Keys.MAIL_TO] = snapshot.mailTo
            prefs[Keys.MAIL_STEP_DONE] = snapshot.mailStepDone
            prefs[Keys.MAIL_AUTO_BACKUP] = snapshot.mailAutoBackup

            prefs[Keys.AI_ASR_MODE] = snapshot.aiAsrMode
            prefs[Keys.AI_ASR_ENDPOINT] = snapshot.aiAsrEndpoint
            prefs[Keys.AI_ASR_API_KEY_ENC] = secureStore.encrypt(snapshot.aiAsrApiKey)
            prefs[Keys.AI_ASR_RESOURCE_ID] = snapshot.aiAsrResourceId
            prefs[Keys.AI_LLM_PLATFORM] = snapshot.aiLlmPlatform
            prefs[Keys.AI_LLM_BASE_URL] = snapshot.aiLlmBaseUrl
            prefs[Keys.AI_LLM_API_KEY_ENC] = secureStore.encrypt(snapshot.aiLlmApiKey)
            prefs[Keys.AI_LLM_MODEL_ID] = snapshot.aiModelId
            prefs[Keys.AI_LLM_THINKING] = snapshot.aiThinkingEnabled
            prefs[Keys.AI_STEP_DONE] = snapshot.aiStepDone
        }
    }

    /** 清空全部配置（重置用） */
    suspend fun clearAll() {
        context.configDataStore.edit { it.clear() }
    }
}
