package com.fengfeng.notebook.data.config

import com.fengfeng.notebook.data.mail.MailProvider
import kotlinx.serialization.Serializable

/** DataStore 里的全量配置快照，随数据库一起备份/恢复。 */
@Serializable
data class ConfigSnapshot(
    val appId: String = "",
    val appSecret: String = "",
    val appToken: String = "",
    val tableIds: Map<String, String> = emptyMap(),

    val userName: String = "",
    val avatarUrl: String = "",
    val phone: String = "",
    val openId: String = "",
    val loginType: String = ConfigRepository.LOGIN_NONE,

    val onboardingCompleted: Boolean = false,
    val autoSync: Boolean = true,
    val syncIntervalMin: Int = ConfigRepository.DEFAULT_INTERVAL_MIN,
    val notifyOnSuccess: Boolean = true,
    val notifyOnError: Boolean = true,
    val lastSyncAt: Long = 0L,
    val notifiedKeys: List<String> = emptyList(),
    val lastReportMonth: String = "",
    val cloudRestoreDone: Boolean = false,
    val guideForceConfig: Boolean = false,
    val notifyAsked: Boolean = false,
    val batteryGuideAsked: Boolean = false,

    val mailProvider: String = MailProvider.QQ.name,
    val mailHost: String = MailProvider.QQ.host,
    val mailPort: Int = MailProvider.QQ.port,
    val mailPassword: String = "",
    val mailZipPassword: String = "",
    val mailFrom: String = "",
    val mailTo: String = "",
    val mailStepDone: Boolean = false,
    val mailAutoBackup: Boolean = true,

    val aiAsrMode: String = "NONSTREAM",
    val aiAsrEndpoint: String = "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_nostream",
    val aiAsrApiKey: String = "",
    val aiAsrResourceId: String = "volc.seedasr.sauc.duration",
    val aiLlmPlatform: String = "VOLC",
    val aiLlmBaseUrl: String = "https://ark.cn-beijing.volces.com/api/v3",
    val aiLlmApiKey: String = "",
    val aiModelId: String = "",
    val aiThinkingEnabled: Boolean = false,
    val aiStepDone: Boolean = false,
)
