package com.fengfeng.notebook.ui.profile

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fengfeng.notebook.BuildConfig
import com.fengfeng.notebook.auth.FeishuOAuth
import com.fengfeng.notebook.auth.MissingMobileException
import com.fengfeng.notebook.auth.PendingLogin
import com.fengfeng.notebook.data.NoteTable
import com.fengfeng.notebook.data.ai.AiConfig
import com.fengfeng.notebook.data.ai.AsrClient
import com.fengfeng.notebook.data.ai.LlmClient
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.MailBackupDao
import com.fengfeng.notebook.data.db.MailBackupRecord
import com.fengfeng.notebook.data.db.SocialDao
import com.fengfeng.notebook.data.mail.DatabaseRestoreService
import com.fengfeng.notebook.data.mail.MailBackupService
import com.fengfeng.notebook.data.mail.MailProvider
import com.fengfeng.notebook.network.FeishuMessageSender
import com.fengfeng.notebook.notification.NotificationService
import com.fengfeng.notebook.report.MonthlyReportBuilder
import com.fengfeng.notebook.sync.SyncEngine
import com.fengfeng.notebook.sync.SyncNotifier
import com.fengfeng.notebook.sync.SyncProgress
import com.fengfeng.notebook.sync.SyncReport
import com.fengfeng.notebook.sync.SyncScheduler
import com.fengfeng.notebook.sync.TableCheckResult
import com.fengfeng.notebook.sync.TableChecker
import com.fengfeng.notebook.ui.common.AiConfigFields
import com.fengfeng.notebook.ui.common.BusyOverlay
import com.fengfeng.notebook.ui.common.CenterMessage
import com.fengfeng.notebook.ui.common.KvRow
import com.fengfeng.notebook.ui.common.SectionCard
import com.fengfeng.notebook.ui.common.ZipPasswordAsker
import com.fengfeng.notebook.ui.common.ZipPasswordDialog
import com.fengfeng.notebook.ui.common.birthdayLabel
import com.fengfeng.notebook.ui.common.endOfMonth
import com.fengfeng.notebook.ui.common.money
import com.fengfeng.notebook.ui.common.startOfMonth
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class ProfileState(
    val userName: String = "",
    val loginType: String = "",
    val appId: String = "",
    val appToken: String = "",
    val hasAppSecret: Boolean = false,
    val avatarUrl: String = "",
    val tableStatus: List<Pair<NoteTable, Boolean>> = emptyList(),
    val notifyOnSuccess: Boolean = true,
    val notifyOnError: Boolean = true,
    val autoSync: Boolean = true,
    val intervalMin: Int = 60,
    val lastSyncAt: Long = 0L,
    val openId: String = "",
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val config: ConfigRepository,
    private val engine: SyncEngine,
    private val checker: TableChecker,
    private val sender: FeishuMessageSender,
    private val report: MonthlyReportBuilder,
    private val oauth: FeishuOAuth,
    private val notifications: NotificationService,
    private val mailDao: MailBackupDao,
    private val mailBackup: MailBackupService,
    private val databaseRestore: DatabaseRestoreService,
    private val asrClient: AsrClient,
    private val llmClient: LlmClient,
) : ViewModel() {

    val state: StateFlow<ProfileState> = combine(
        config.userName, config.loginType, config.appId, config.appToken, config.appSecret,
        config.avatarUrl, config.notifyOnSuccess, config.notifyOnError,
        config.autoSync, config.syncIntervalMin, config.lastSyncAt, config.openId,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val userName = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val loginType = values[1] as String
        @Suppress("UNCHECKED_CAST")
        val appId = values[2] as String
        @Suppress("UNCHECKED_CAST")
        val appToken = values[3] as String
        @Suppress("UNCHECKED_CAST")
        val appSecret = values[4] as String
        @Suppress("UNCHECKED_CAST")
        val avatarUrl = values[5] as String
        val notifyOnSuccess = values[6] as Boolean
        val notifyOnError = values[7] as Boolean
        val autoSync = values[8] as Boolean
        val interval = values[9] as Int
        val lastSync = values[10] as Long
        @Suppress("UNCHECKED_CAST")
        val openId = values[11] as String

        ProfileState(
            userName = userName,
            loginType = loginType,
            appId = appId,
            appToken = appToken,
            hasAppSecret = appSecret.isNotBlank(),
            avatarUrl = avatarUrl,
            notifyOnSuccess = notifyOnSuccess,
            notifyOnError = notifyOnError,
            autoSync = autoSync,
            intervalMin = interval,
            lastSyncAt = lastSync,
            openId = openId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileState())

    /** 每张表的 table_id（8 张：5 业务 + 3 选项） */
    val tableStatus: StateFlow<List<Pair<NoteTable, String>>> = combine(
        NoteTable.entries.map { config.tableId(it) }
    ) { values ->
        NoteTable.entries.mapIndexed { index, table ->
            table to values[index]
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private val _monthlyResult = MutableStateFlow<String?>(null)
    val monthlyResult = _monthlyResult.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing = _syncing.asStateFlow()

    private val _syncProgress = MutableStateFlow<SyncProgress?>(null)
    val syncProgress = _syncProgress.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking = _checking.asStateFlow()

    private val _checkResult = MutableStateFlow<TableCheckResult?>(null)
    val checkResult = _checkResult.asStateFlow()

    private val _pendingMobile = MutableStateFlow<PendingLogin?>(null)
    val pendingMobile = _pendingMobile.asStateFlow()

    val mailProvider: StateFlow<String> = config.mailProvider
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MailProvider.QQ.name)
    val mailHost: StateFlow<String> = config.mailHost
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MailProvider.QQ.host)
    val mailPort: StateFlow<Int> = config.mailPort
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MailProvider.QQ.port)
    val mailPassword: StateFlow<String> = config.mailPassword
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val mailZipPassword: StateFlow<String> = config.mailZipPassword
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val mailFrom: StateFlow<String> = config.mailFrom
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val mailTo: StateFlow<String> = config.mailTo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val mailAutoBackup: StateFlow<Boolean> = config.mailAutoBackup
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val aiConfig: StateFlow<AiConfig> = config.aiConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiConfig())
    val mailRecords: StateFlow<List<MailBackupRecord>> = mailDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _mailSending = MutableStateFlow(false)
    val mailSending = _mailSending.asStateFlow()

    private val _restoring = MutableStateFlow(false)
    val restoring = _restoring.asStateFlow()

    /** 恢复加密备份时弹出的解压密码输入框 */
    private val zipAsker = ZipPasswordAsker()
    val zipPromptVisible = zipAsker.visible

    fun submitZipPassword(password: String?) {
        zipAsker.submit(password)
    }

    /** 逐表比对字段清单：缺字段直接补建，单选字段类型不符尝试修复 */
    fun checkTables() {
        if (_checking.value) return
        viewModelScope.launch {
            _checking.value = true
            val result = runCatching { checker.check(repair = true) }
                .getOrElse { TableCheckResult(fatal = it.message) }
            _checkResult.value = result
            val issues = buildString {
                result.fatal?.let { append(it) }
                if (result.missingTables.isNotEmpty()) {
                    append(if (isEmpty()) "" else "\n")
                    append("未填表 ID：").append(result.missingTables.joinToString("、"))
                }
                if (result.missingFields.isNotEmpty()) {
                    append(if (isEmpty()) "" else "\n")
                    append("缺字段：").append(result.missingFields.joinToString("、"))
                }
                if (result.typeMismatch.isNotEmpty()) {
                    append(if (isEmpty()) "" else "\n")
                    append("类型不符：").append(result.typeMismatch.joinToString("、"))
                }
            }
            if (issues.isNotBlank()) {
                notifications.record("表结构检测异常", issues, isError = true)
            }
            _checking.value = false
        }
    }

    fun dismissCheck() {
        _checkResult.value = null
    }

    fun saveFeishuConfig(
        appId: String,
        appSecret: String,
        appToken: String,
        tables: Map<NoteTable, String>,
    ) {
        viewModelScope.launch {
            val secret = appSecret.ifBlank { config.appSecretNow() }
            config.saveAppConfig(appId, secret, appToken)
            config.saveTableIds(tables)
            _message.value = "飞书配置已保存"
        }
    }

    fun saveMailConfig(
        provider: String,
        host: String,
        port: Int,
        password: String,
        from: String,
        to: String,
        zipPassword: String,
    ) {
        viewModelScope.launch {
            val finalPassword = password.ifBlank { config.mailPassword.first() }
            val finalZipPassword = if (zipPassword == "********") {
                config.mailZipPassword.first()
            } else {
                zipPassword
            }
            config.saveMailConfig(provider, host, port, finalPassword, from, to, finalZipPassword)
            _message.value = "邮箱配置已保存"
        }
    }

    fun sendMailBackupNow() {
        if (_mailSending.value) return
        viewModelScope.launch {
            _mailSending.value = true
            val result = runCatching { mailBackup.backupNow() }.getOrNull()
            delay(400)
            _message.value = result?.message ?: "邮箱备份失败"
            _mailSending.value = false
        }
    }

    fun setMailAutoBackup(enabled: Boolean) {
        viewModelScope.launch { config.setMailAutoBackup(enabled) }
    }

    fun saveAiConfig(value: AiConfig) {
        viewModelScope.launch {
            config.saveAiConfig(value)
            _message.value = "AI配置已保存"
        }
    }

    fun testAsr(file: File) {
        viewModelScope.launch {
            val result = asrClient.recognize(file, config.aiConfigNow())
            runCatching { file.delete() }
            runCatching {
                result.exceptionOrNull()?.let { notifications.recordFailure("语音识别测试失败", it) }
            }
            _message.value = result.fold(
                onSuccess = { "识别结果：$it" },
                onFailure = { it.message ?: "语音识别失败" },
            )
        }
    }

    fun testLlm() {
        viewModelScope.launch {
            val result = llmClient.greet(config.aiConfigNow())
            runCatching {
                result.exceptionOrNull()?.let { notifications.recordFailure("大模型测试失败", it) }
            }
            _message.value = result.fold(
                onSuccess = { "大模型回复：$it" },
                onFailure = { it.message ?: "大模型回复失败" },
            )
        }
    }

    fun restoreDatabase(uri: Uri) {
        if (_restoring.value) return
        viewModelScope.launch {
            _restoring.value = true
            val error = databaseRestore.restore(uri) { zipAsker.ask() }
            delay(600)
            _restoring.value = false
            _message.value = error ?: "数据库恢复完成"
        }
    }

    fun setNotifyOnSuccess(enabled: Boolean) {
        viewModelScope.launch { config.setNotifyOnSuccess(enabled) }
    }

    fun setNotifyOnError(enabled: Boolean) {
        viewModelScope.launch { config.setNotifyOnError(enabled) }
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            config.setAutoSync(enabled)
            SyncScheduler.schedule(context, config.syncIntervalMinNow(), enabled)
            _message.value = if (enabled) "已开启自动同步" else "已关闭自动同步"
        }
    }

    fun setInterval(min: Int) {
        viewModelScope.launch {
            config.setSyncInterval(min)
            SyncScheduler.schedule(context, min, config.autoSyncNow())
            _message.value = "同步间隔已改为 $min 分钟"
        }
    }

    fun syncFromCloud() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            _syncProgress.value = SyncProgress(label = "正在统计云端数据量…")
            try {
                val report = withTimeoutOrNull(600_000) {
                    engine.syncFromCloud { _syncProgress.value = it }
                } ?: SyncReport(fatalError = "同步超时（10 分钟），检查网络或表结构后再试")
                if (report.fatalError != null || report.failed > 0) {
                    SyncNotifier(context).notifyProblem(report)
                    notifications.record("云端到本地同步失败", report.summary(), isError = true)
                }
                _message.value = report.summary()
            } catch (e: Exception) {
                val detail = e.message ?: "同步失败"
                _message.value = detail
                notifications.record("云端到本地同步失败", detail, isError = true)
            } finally {
                _syncing.value = false
                _syncProgress.value = null
            }
        }
    }

    /** 生成本月小结并发到飞书私信 */
    fun sendMonthlyReport() {
        viewModelScope.launch {
            val openId = config.openIdNow()
            if (openId.isBlank()) {
                _monthlyResult.value = "需要先用飞书登录才能发月报"
                return@launch
            }

            val text = report.build(startOfMonth(), endOfMonth())
            val delivery = notifications.record("月度账单小结", text, isError = false)
            val error = delivery.feishuError
            _monthlyResult.value = when {
                error != null -> "月报发送失败：$error"
                delivery.forwarded -> "月报已发送到你的飞书"
                else -> "月报已生成，按配置未发送到飞书"
            }
        }
    }

    /** 重新走一遍向导（配置改了/换表了），强制从第一步开始 */
    fun restartWizard() {
        viewModelScope.launch {
            config.markGuideForceConfig()
            config.resetOnboarding()
        }
    }

    fun loginWithFeishu(activity: Activity?) {
        if (activity == null) {
            _message.value = "无法获取 Activity"
            return
        }
        _message.value = "正在打开飞书授权…"
        try {
            oauth.launch(activity) { result ->
                viewModelScope.launch {
                    when {
                        result.error != null -> {
                            val detail = "飞书授权失败：${result.error}"
                            _message.value = detail
                            notifications.record(detail, detail, isError = true)
                        }
                        result.code.isNullOrBlank() -> {
                            _message.value = "已取消登录"
                        }
                        else -> try {
                            val login = oauth.handleCallback(result.code, result.state, mobile = "")
                            _message.value = "登录成功：${login.name}"
                        } catch (e: MissingMobileException) {
                            _pendingMobile.value = e.pending
                        } catch (e: Exception) {
                            val detail = e.message ?: "登录失败"
                            _message.value = detail
                            notifications.record("飞书登录失败", detail, isError = true)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            val detail = e.message ?: "无法打开飞书授权页"
            _message.value = detail
            viewModelScope.launch {
                notifications.record("飞书登录失败", detail, isError = true)
            }
        }
    }

    fun submitMobile(mobile: String) {
        val pending = _pendingMobile.value ?: return
        viewModelScope.launch {
            try {
                oauth.completeWithMobile(pending, mobile.trim())
                _pendingMobile.value = null
                _message.value = "登录成功"
            } catch (e: Exception) {
                val detail = e.message ?: "保存手机号失败"
                _message.value = detail
                notifications.record("飞书登录失败", detail, isError = true)
            }
        }
    }

    fun dismissMobileDialog() {
        _pendingMobile.value = null
    }

    fun logout() {
        viewModelScope.launch {
            config.logout()
            _message.value = "已退出飞书"
        }
    }

    fun dismissMonthlyResult() {
        _monthlyResult.value = null
    }

    fun clearMessage() {
        _message.value = null
    }
}

@Composable
private fun ProfileActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = Color.Black,
            disabledContainerColor = Color.White,
            disabledContentColor = Color(0xFF9CA3AF),
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = if (enabled) Color.Black else Color(0xFF9CA3AF))
    }
}

private fun masked(value: String): String =
    if (value.length > 6) value.take(6) + "..." else value.ifBlank { "未配置" }

private fun shortMiddle(value: String): String =
    if (value.length > 6) value.take(6) + "..." else value

private enum class ProfilePage { MAIN, FEISHU, MAIL, AI, ABOUT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val tables by viewModel.tableStatus.collectAsState()
    val message by viewModel.message.collectAsState()
    val monthlyResult by viewModel.monthlyResult.collectAsState()
    val syncing by viewModel.syncing.collectAsState()
    val syncProgress by viewModel.syncProgress.collectAsState()
    val checking by viewModel.checking.collectAsState()
    val checkResult by viewModel.checkResult.collectAsState()
    val pendingMobile by viewModel.pendingMobile.collectAsState()
    val mailProvider by viewModel.mailProvider.collectAsState()
    val mailHost by viewModel.mailHost.collectAsState()
    val mailPort by viewModel.mailPort.collectAsState()
    val mailPassword by viewModel.mailPassword.collectAsState()
    val mailZipPassword by viewModel.mailZipPassword.collectAsState()
    val mailFrom by viewModel.mailFrom.collectAsState()
    val mailTo by viewModel.mailTo.collectAsState()
    val mailRecords by viewModel.mailRecords.collectAsState()
    val mailSending by viewModel.mailSending.collectAsState()
    val mailAutoBackup by viewModel.mailAutoBackup.collectAsState()
    val restoring by viewModel.restoring.collectAsState()
    val zipPromptVisible by viewModel.zipPromptVisible.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity

    var page by remember { mutableStateOf(ProfilePage.MAIN) }
    var showLogout by remember { mutableStateOf(false) }
    var mobile by remember { mutableStateOf("") }

    BackHandler(enabled = syncing || checking || mailSending || restoring || page != ProfilePage.MAIN) {
        if (syncing || checking || mailSending || restoring) return@BackHandler
        if (page != ProfilePage.MAIN) page = ProfilePage.MAIN else onBack()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (page) {
                                ProfilePage.MAIN -> "我的"
                                ProfilePage.FEISHU -> "飞书配置"
                                ProfilePage.MAIL -> "邮箱备份"
                                ProfilePage.AI -> "AI配置"
                                ProfilePage.ABOUT -> "关于"
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (page == ProfilePage.MAIN) onBack() else page = ProfilePage.MAIN
                            },
                            enabled = !syncing && !checking && !mailSending && !restoring,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    // 键盘弹出时整体上移，配置页最下面的输入框不会被挡住
                    .imePadding(),
            ) {
                when (page) {
                    ProfilePage.MAIN -> ProfileMain(
                        state = state,
                        tables = tables,
                        viewModel = viewModel,
                        activity = activity,
                        onShowLogout = { showLogout = true },
                        onOpenPage = { page = it },
                    )
                    ProfilePage.FEISHU -> FeishuConfigPage(
                        state,
                        tables,
                        viewModel,
                        syncing,
                        checking,
                        mailSending,
                    )
                    ProfilePage.AI -> AiConfigPage(aiConfig, viewModel)
                    ProfilePage.MAIL -> MailBackupPage(
                        provider = mailProvider,
                        host = mailHost,
                        port = mailPort,
                        password = mailPassword,
                        zipPassword = mailZipPassword,
                        from = mailFrom,
                        to = mailTo,
                        autoBackup = mailAutoBackup,
                        notifyOnSuccess = state.notifyOnSuccess,
                        notifyOnError = state.notifyOnError,
                        records = mailRecords,
                        sending = mailSending,
                        onSave = viewModel::saveMailConfig,
                        onSendNow = viewModel::sendMailBackupNow,
                        onAutoBackupChange = viewModel::setMailAutoBackup,
                        onNotifySuccess = viewModel::setNotifyOnSuccess,
                        onNotifyError = viewModel::setNotifyOnError,
                        onRestore = viewModel::restoreDatabase,
                    )
                    ProfilePage.ABOUT -> AboutPage()
                }

                CenterMessage(message = message, onDismiss = viewModel::clearMessage)
            }
        }

        BusyOverlay(
            active = syncing || checking || mailSending || (restoring && !zipPromptVisible),
            text = when {
                restoring -> "正在恢复数据库…"
                mailSending -> "正在发送邮箱备份…"
                syncing -> "正在同步…"
                else -> "正在检测表结构…"
            },
            progress = if (syncing) syncProgress?.fraction else null,
            progressText = if (syncing) syncProgress?.label else null,
        )

        ZipPasswordDialog(
            visible = zipPromptVisible,
            onSubmit = viewModel::submitZipPassword,
        )

        checkResult?.let { result ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissCheck() },
                title = { Text("表结构检测") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(result.summary(), fontWeight = FontWeight.Medium)
                        if (result.missingTables.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("未填表 ID：${result.missingTables.joinToString("、")}")
                        }
                        if (result.missingFields.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("缺字段：")
                            result.missingFields.forEach { Text("· $it") }
                        }
                        if (result.repaired.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("已自动修复 ${result.repaired.size} 处类型：")
                            result.repaired.forEach { Text("· $it") }
                        }
                        if (result.typeMismatch.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("类型不符：")
                            result.typeMismatch.forEach { Text("· $it") }
                        }
                        if (result.created.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("已自动补建 ${result.created.size} 个字段：")
                            result.created.forEach { Text("· $it") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.dismissCheck() }) { Text("知道了") }
                },
            )
        }

        monthlyResult?.let { result ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissMonthlyResult() },
                title = { Text("发送本月小结") },
                text = { Text(result) },
                confirmButton = {
                    TextButton(onClick = { viewModel.dismissMonthlyResult() }) { Text("知道了") }
                },
            )
        }

        if (showLogout) {
            AlertDialog(
                onDismissRequest = { showLogout = false },
                title = { Text("退出飞书？") },
                text = {
                    Text(
                        "退出后不能使用月度系统错误提醒、账单提醒、生日提醒功能。" +
                            "之后仍然可以在这里重新登录飞书。"
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showLogout = false
                        viewModel.logout()
                    }) { Text("退出") }
                },
                dismissButton = {
                    TextButton(onClick = { showLogout = false }) { Text("取消") }
                },
            )
        }

        pendingMobile?.let {
            AlertDialog(
                onDismissRequest = { viewModel.dismissMobileDialog() },
                title = { Text("补充手机号") },
                text = {
                    Column {
                        Text(
                            "飞书没有返回手机号，填一个方便以后核对。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = mobile,
                            onValueChange = { mobile = it.filter(Char::isDigit) },
                            label = { Text("手机号") },
                            singleLine = true,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.submitMobile(mobile) },
                        enabled = mobile.length >= 5,
                    ) { Text("确定") }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissMobileDialog() }) { Text("取消") }
                },
            )
        }
    }
}

@Composable
private fun ProfileMain(
    state: ProfileState,
    tables: List<Pair<NoteTable, String>>,
    viewModel: ProfileViewModel,
    activity: Activity?,
    onShowLogout: () -> Unit,
    onOpenPage: (ProfilePage) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard {
            if (state.loginType == ConfigRepository.LOGIN_FEISHU && state.avatarUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = state.avatarUrl,
                        contentDescription = "头像",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        state.userName.ifBlank { "未登录" },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                KvRow("姓名", state.userName.ifBlank { "未登录" })
            }
            KvRow("登录方式", when (state.loginType) {
                ConfigRepository.LOGIN_FEISHU -> "飞书账号"
                ConfigRepository.LOGIN_LOCAL -> "本地注册"
                else -> "未登录"
            })
            if (state.openId.isNotBlank()) {
                KvRow("open_id", shortMiddle(state.openId))
            }
        }

        SettingsEntry(
            title = "飞书配置",
            icon = Icons.Outlined.Settings,
            onClick = { onOpenPage(ProfilePage.FEISHU) },
        )
        SettingsEntry(
            title = "AI配置",
            icon = Icons.Outlined.Mic,
            onClick = { onOpenPage(ProfilePage.AI) },
        )
        SettingsEntry(
            title = "邮箱备份",
            icon = Icons.Outlined.Mail,
            onClick = { onOpenPage(ProfilePage.MAIL) },
        )
        SettingsEntry(
            title = "关于",
            icon = Icons.Outlined.FactCheck,
            onClick = { onOpenPage(ProfilePage.ABOUT) },
        )

        Spacer(Modifier.height(8.dp))

        ProfileActionButton(
            text = "发送本月小结",
            icon = Icons.Outlined.Send,
            onClick = { viewModel.sendMonthlyReport() },
        )

        ProfileActionButton(
            text = if (state.loginType == ConfigRepository.LOGIN_FEISHU) "退出飞书" else "登录飞书",
            icon = if (state.loginType == ConfigRepository.LOGIN_FEISHU) {
                Icons.Outlined.Logout
            } else {
                Icons.Outlined.Login
            },
            onClick = {
                if (state.loginType == ConfigRepository.LOGIN_FEISHU) {
                    onShowLogout()
                } else {
                    viewModel.loginWithFeishu(activity)
                }
            },
        )

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsEntry(title: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.Black, modifier = Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MailBackupPage(
    provider: String,
    host: String,
    port: Int,
    password: String,
    zipPassword: String,
    from: String,
    to: String,
    autoBackup: Boolean,
    notifyOnSuccess: Boolean,
    notifyOnError: Boolean,
    records: List<MailBackupRecord>,
    sending: Boolean,
    onSave: (String, String, Int, String, String, String, String) -> Unit,
    onSendNow: () -> Unit,
    onAutoBackupChange: (Boolean) -> Unit,
    onNotifySuccess: (Boolean) -> Unit,
    onNotifyError: (Boolean) -> Unit,
    onRestore: (Uri) -> Unit,
) {
    var draftProvider by remember { mutableStateOf(MailProvider.QQ.name) }
    var draftHost by remember { mutableStateOf(MailProvider.QQ.host) }
    var draftPort by remember { mutableStateOf(MailProvider.QQ.port.toString()) }
    var draftPassword by remember { mutableStateOf("") }
    var draftZipPassword by remember { mutableStateOf("") }
    var draftZipConfirm by remember { mutableStateOf("") }
    var draftFrom by remember { mutableStateOf("") }
    var draftTo by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }

    LaunchedEffect(provider, host, port, password, zipPassword, from, to) {
        draftProvider = provider
        draftHost = host
        draftPort = port.toString()
        draftPassword = if (password.isNotBlank()) "********" else ""
        draftZipPassword = if (zipPassword.isNotBlank()) "********" else ""
        draftZipConfirm = ""
        draftFrom = from
        draftTo = to
    }

    val configured = host.isNotBlank() && port > 0 && from.isNotBlank() &&
        to.isNotBlank() && password.isNotBlank()
    val zipPasswordMatches = draftZipPassword.isNotBlank() &&
        (draftZipPassword == "********" || draftZipPassword == draftZipConfirm)
    val canSave = draftHost.isNotBlank() && draftFrom.isNotBlank() &&
        draftTo.isNotBlank() && (draftPassword.isNotBlank() || password.isNotBlank()) &&
        (draftPort.toIntOrNull() ?: 0) > 0 && zipPasswordMatches

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard("邮箱备份配置") {
            if (editing) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("邮箱平台", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    com.fengfeng.notebook.ui.common.MailProviderDropdown(
                        selected = MailProvider.fromKey(draftProvider),
                        onSelect = { item ->
                            draftProvider = item.name
                            if (item != MailProvider.CUSTOM) {
                                draftHost = item.host
                                draftPort = item.port.toString()
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draftHost,
                        onValueChange = { draftHost = it.trim() },
                        label = { Text("邮箱服务器") },
                        placeholder = { Text("smtp.qq.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftPort,
                        onValueChange = { draftPort = it.filter(Char::isDigit) },
                        label = { Text("端口") },
                        placeholder = { Text("465") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftPassword,
                        onValueChange = { draftPassword = it },
                        label = { Text("密码 / SMTP 授权码") },
                        placeholder = { Text("QQ 邮箱授权码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftZipPassword,
                        onValueChange = { draftZipPassword = it },
                        label = { Text("解压密码") },
                        placeholder = { Text("必填，用于加密备份包") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftZipConfirm,
                        onValueChange = { draftZipConfirm = it },
                        label = { Text("确认解压密码") },
                        placeholder = { Text("再次输入解压密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = draftZipPassword != "********",
                        isError = draftZipConfirm.isNotBlank() && !zipPasswordMatches,
                        supportingText = {
                            if (draftZipConfirm.isNotBlank() && !zipPasswordMatches) {
                                Text("两次输入的解压密码不一致")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (draftZipPassword == "********") {
                        Text(
                            text = "已设置解压密码，保持原样即可保留；直接输入新密码可修改。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftFrom,
                        onValueChange = { draftFrom = it.trim() },
                        label = { Text("发件箱") },
                        placeholder = { Text("你的QQ邮箱完整地址") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftTo,
                        onValueChange = { draftTo = it.trim() },
                        label = { Text("收件箱") },
                        placeholder = { Text("接收备份的邮箱地址") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProfileActionButton(
                            text = "取消",
                            icon = Icons.Outlined.Close,
                            onClick = { editing = false },
                            modifier = Modifier.weight(1f),
                        )
                        ProfileActionButton(
                            text = "保存",
                            icon = Icons.Outlined.Save,
                            onClick = {
                                onSave(
                                    draftProvider,
                                    draftHost,
                                    draftPort.toIntOrNull() ?: 465,
                                    if (draftPassword == "********") "" else draftPassword,
                                    draftFrom,
                                    draftTo,
                                    draftZipPassword,
                                )
                                editing = false
                            },
                            enabled = canSave,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Column {
                    KvRow("邮箱平台", MailProvider.fromKey(provider).label)
                    KvRow("邮箱服务器", host.ifBlank { "未配置" })
                    KvRow("端口", if (port > 0) port.toString() else "未配置")
                    KvRow("密码 / 授权码", if (password.isNotBlank()) "已配置" else "未配置")
                    KvRow("解压密码", if (zipPassword.isNotBlank()) "已设置" else "未设置")
                    KvRow("发件箱", from.ifBlank { "未配置" })
                    KvRow("收件箱", to.ifBlank { "未配置" })
                }
                ProfileActionButton(
                    text = "修改",
                    icon = Icons.Outlined.Edit,
                    onClick = {
                        draftProvider = provider
                        draftHost = host
                        draftPort = port.toString()
                        draftPassword = if (password.isNotBlank()) "********" else ""
                        draftZipPassword = if (zipPassword.isNotBlank()) "********" else ""
                        draftZipConfirm = ""
                        draftFrom = from
                        draftTo = to
                        editing = true
                    },
                )
            }
        }

        SectionCard("通知") {
            SwitchRow(
                title = "发送通知",
                subtitle = "备份成功时发送通知",
                checked = notifyOnSuccess,
                onCheckedChange = onNotifySuccess,
            )
            SwitchRow(
                title = "发送错误信息",
                subtitle = "备份失败时记录并提示错误",
                checked = notifyOnError,
                onCheckedChange = onNotifyError,
            )
        }

        SectionCard("自动备份") {
            SwitchRow(
                title = "自动同步",
                subtitle = "每天打开 App 时自动备份一次",
                checked = autoBackup,
                onCheckedChange = onAutoBackupChange,
            )
            Text(
                "当天已成功备份则不会重复发送。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            ProfileActionButton(
                text = if (sending) "正在发送…" else "立即同步到邮箱",
                icon = Icons.Outlined.Send,
                onClick = onSendNow,
                enabled = !sending && configured,
            )
            com.fengfeng.notebook.ui.common.RestoreDatabaseButton(
                onPicked = onRestore,
            )
        }

        SectionCard("同步记录") {
            if (records.isEmpty()) {
                Text(
                    "还没有邮箱同步记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                records.take(30).forEach { record ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${record.dayKey} " + SimpleDateFormat(
                                    "HH:mm",
                                    Locale.getDefault(),
                                ).format(Date(record.createdAt)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                record.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = if (record.success) "成功" else "失败",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (record.success) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AiConfigPage(
    config: AiConfig,
    viewModel: ProfileViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        AiConfigFields(
            config = config,
            onSave = viewModel::saveAiConfig,
            onTestAsr = viewModel::testAsr,
            onTestLlm = viewModel::testLlm,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FeishuConfigPage(
    state: ProfileState,
    tables: List<Pair<NoteTable, String>>,
    viewModel: ProfileViewModel,
    syncing: Boolean,
    checking: Boolean,
    mailSending: Boolean,
) {
    var editing by remember { mutableStateOf(false) }
    var draftAppId by remember { mutableStateOf(state.appId) }
    var draftSecret by remember { mutableStateOf(if (state.hasAppSecret) "********" else "") }
    var draftAppToken by remember { mutableStateOf(state.appToken) }
    var draftTables by remember { mutableStateOf(tables.toMap()) }

    val beginEdit: () -> Unit = {
        draftAppId = state.appId
        draftSecret = if (state.hasAppSecret) "********" else ""
        draftAppToken = state.appToken
        draftTables = tables.toMap()
        editing = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard("飞书应用") {
            if (editing) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = draftAppId,
                        onValueChange = { draftAppId = it.trim() },
                        label = { Text("App ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftSecret,
                        onValueChange = { draftSecret = it.trim() },
                        label = { Text("App Secret") },
                        placeholder = { Text("必填") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftAppToken,
                        onValueChange = { draftAppToken = it.trim() },
                        label = { Text("多维表格 token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("表 ID（可选，留空则该表不同步）", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    NoteTable.entries.forEach { table ->
                        OutlinedTextField(
                            value = draftTables[table] ?: "",
                            onValueChange = { draftTables = draftTables + (table to it.trim()) },
                            label = { Text(table.label + "表 table_id") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProfileActionButton(
                            text = "取消",
                            icon = Icons.Outlined.Close,
                            onClick = { editing = false },
                            modifier = Modifier.weight(1f),
                        )
                        ProfileActionButton(
                            text = "保存",
                            icon = Icons.Outlined.Save,
                            onClick = {
                                viewModel.saveFeishuConfig(
                                    appId = draftAppId,
                                    appSecret = if (draftSecret == "********") "" else draftSecret,
                                    appToken = draftAppToken,
                                    tables = draftTables,
                                )
                                editing = false
                            },
                            enabled = draftAppId.isNotBlank() &&
                                draftAppToken.isNotBlank() &&
                                (state.hasAppSecret || draftSecret.isNotBlank()),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Column {
                    KvRow("App ID", masked(state.appId))
                    KvRow("App Secret", if (state.hasAppSecret) "已配置" else "未配置")
                    KvRow("多维表格 token", masked(state.appToken))
                    tables.forEach { (table, tableId) ->
                        KvRow(
                            table.label + "表",
                            if (tableId.isNotBlank()) masked(tableId) else "未配置",
                        )
                    }
                }
            }
        }

        if (!editing) {
            ProfileActionButton(
                text = "修改",
                icon = Icons.Outlined.Edit,
                onClick = { beginEdit() },
            )
        }

        SectionCard("通知") {
            SwitchRow(
                title = "发送通知",
                subtitle = "系统通知发送到飞书私信",
                checked = state.notifyOnSuccess,
                onCheckedChange = { viewModel.setNotifyOnSuccess(it) },
            )
            SwitchRow(
                title = "发送错误信息",
                subtitle = "详细报错也发送到飞书私信",
                checked = state.notifyOnError,
                onCheckedChange = { viewModel.setNotifyOnError(it) },
            )
        }

        SectionCard("自动同步") {
            SwitchRow(
                title = "自动同步",
                subtitle = "后台每隔 ${state.intervalMin} 分钟同步一次",
                checked = state.autoSync,
                onCheckedChange = { viewModel.setAutoSync(it) },
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(15, 30, 60, 120).forEach { min ->
                    TextButton(onClick = { viewModel.setInterval(min) }) {
                        Text(
                            "$min 分",
                            color = if (min == state.intervalMin) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            KvRow(
                "上次同步",
                if (state.lastSyncAt <= 0) "还没同步过" else SimpleDateFormat(
                    "MM-dd HH:mm",
                    Locale.getDefault(),
                ).format(Date(state.lastSyncAt)),
            )
        }

        SectionCard("手动操作") {
            ProfileActionButton(
                text = if (syncing) "同步中…" else "从云端同步到本地",
                icon = Icons.Outlined.CloudDownload,
                onClick = { viewModel.syncFromCloud() },
                enabled = !syncing,
            )
            ProfileActionButton(
                text = if (checking) "检测并补建中…" else "检测并补建表结构",
                icon = Icons.Outlined.FactCheck,
                onClick = { viewModel.checkTables() },
                enabled = !checking,
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AboutPage() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard("关于") {
            KvRow("版本", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            Text(
                "本地 SQLite 为主库，飞书多维表格只做同步备份；断网也能正常记账。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                "数据目录：本机应用私有空间，卸载 App 会清空本地库（云端还在）。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            )
        }
    }
}
