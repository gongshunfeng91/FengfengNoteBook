package com.fengfeng.notebook.ui.guide

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fengfeng.notebook.auth.FeishuOAuth
import com.fengfeng.notebook.auth.MissingMobileException
import com.fengfeng.notebook.auth.PendingLogin
import com.fengfeng.notebook.data.NoteTable
import com.fengfeng.notebook.data.ai.AiConfig
import com.fengfeng.notebook.data.ai.AsrClient
import com.fengfeng.notebook.data.ai.LlmClient
import com.fengfeng.notebook.data.config.ConfigPayloadCrypto
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.mail.DatabaseRestoreService
import com.fengfeng.notebook.data.mail.MailProvider
import com.fengfeng.notebook.notification.NotificationService
import com.fengfeng.notebook.ui.common.AiConfigForm
import com.fengfeng.notebook.ui.common.BusyOverlay
import com.fengfeng.notebook.ui.common.CenterMessage
import com.fengfeng.notebook.ui.common.FormTextField
import com.fengfeng.notebook.ui.common.MailProviderDropdown
import com.fengfeng.notebook.ui.common.PermissionHelper
import com.fengfeng.notebook.ui.common.RestoreDatabaseButton
import com.fengfeng.notebook.ui.common.ZipPasswordAsker
import com.fengfeng.notebook.ui.common.ZipPasswordDialog
import com.fengfeng.notebook.ui.common.appOutlinedButtonBorder
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class GuideStep { MAIL, CONFIG, LOGIN, AI, SETTINGS }

data class GuideLoginState(
    val busy: Boolean = false,
    val message: String? = null,
    /** 授权成功但飞书没返回手机号，需要补填 */
    val pending: PendingLogin? = null,
)

@HiltViewModel
class GuideViewModel @Inject constructor(
    private val config: ConfigRepository,
    private val oauth: FeishuOAuth,
    private val notifications: NotificationService,
    private val databaseRestore: DatabaseRestoreService,
    private val asrClient: AsrClient,
    private val llmClient: LlmClient,
) : ViewModel() {

    private val _step = MutableStateFlow(GuideStep.MAIL)
    val step: StateFlow<GuideStep> = _step.asStateFlow()

    private val _login = MutableStateFlow(GuideLoginState())
    val login: StateFlow<GuideLoginState> = _login.asStateFlow()

    private val _restoring = MutableStateFlow(false)
    val restoring = _restoring.asStateFlow()

    /** 恢复加密备份时弹出的解压密码输入框 */
    private val zipAsker = ZipPasswordAsker()
    val zipPromptVisible = zipAsker.visible

    fun submitZipPassword(password: String?) {
        zipAsker.submit(password)
    }

    private val _restoreMessage = MutableStateFlow<String?>(null)
    val restoreMessage = _restoreMessage.asStateFlow()

    val appId: StateFlow<String> = config.appId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val appSecret: StateFlow<String> = config.appSecret
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val appToken: StateFlow<String> = config.appToken
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val userName: StateFlow<String> = config.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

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
    val aiConfig: StateFlow<AiConfig> = config.aiConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiConfig())
    val mailStepDone: StateFlow<Boolean> = config.mailStepDone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val aiStepDone: StateFlow<Boolean> = config.aiStepDone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val tableIds: StateFlow<Map<NoteTable, String>> = combineTables()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private fun combineTables(): kotlinx.coroutines.flow.Flow<Map<NoteTable, String>> {
        val flows = NoteTable.entries.map { config.tableId(it) }
        return kotlinx.coroutines.flow.combine(flows) { values ->
            NoteTable.entries.mapIndexed { index, table -> table to values[index] }.toMap()
        }
    }

    init {
    viewModelScope.launch {
        if (config.guideForceConfigNow()) {
            config.clearGuideForceConfig()
            _step.value = GuideStep.CONFIG
            return@launch
        }
        val hasConfig = config.appIdNow().isNotBlank() &&
            config.appSecretNow().isNotBlank() &&
            config.appTokenNow().isNotBlank()
        val loggedIn = config.loginTypeNow() != ConfigRepository.LOGIN_NONE &&
            config.userNameNow().isNotBlank()
        val mailReady = config.mailStepDone.first() || config.mailConfigNow().configured
        val aiReady = config.aiStepDoneNow()
        _step.value = when {
            !mailReady -> GuideStep.MAIL
            !hasConfig -> GuideStep.CONFIG
            !loggedIn -> GuideStep.LOGIN
            !aiReady -> GuideStep.AI
            else -> GuideStep.SETTINGS
        }
    }
    }

    /** 回到上一步配置；第一步没有上一步 */
    fun goBack() {
        val index = _step.value.ordinal
        if (index > 0) _step.value = GuideStep.entries[index - 1]
    }

    fun saveConfig(
        appId: String,
        appSecret: String,
        appToken: String,
        tables: Map<NoteTable, String>,
    ) {
        viewModelScope.launch {
            config.saveAppConfig(appId, appSecret, appToken)
            config.saveTableIds(tables)
            _step.value = GuideStep.LOGIN
        }
    }

    fun loginWithFeishu(activity: Activity?) {
        if (activity == null) {
            _login.value = GuideLoginState(message = "无法获取 Activity")
            return
        }
        _login.value = GuideLoginState(busy = true)
        try {
            oauth.launch(activity) { result ->
                viewModelScope.launch {
                    if (result.error != null) {
                        val detail = "飞书授权失败：${result.error}"
                        _login.value = GuideLoginState(message = detail)
                        notifications.record("飞书登录失败", detail, isError = true)
                        return@launch
                    }
                    val code = result.code
                    if (code.isNullOrBlank()) {
                        _login.value = GuideLoginState(message = "已取消登录")
                        return@launch
                    }
                    try {
                        val login = oauth.handleCallback(code, result.state, mobile = "")
                        _login.value = GuideLoginState(message = "登录成功：${login.name}")
                        _step.value = GuideStep.AI
                    } catch (e: MissingMobileException) {
                        _login.value = GuideLoginState(pending = e.pending)
                    } catch (e: Exception) {
                        val detail = e.message ?: "登录失败"
                        _login.value = GuideLoginState(message = detail)
                        notifications.record("飞书登录失败", detail, isError = true)
                    }
                }
            }
        } catch (e: Exception) {
            val detail = e.message ?: "无法打开飞书授权页"
            _login.value = GuideLoginState(message = detail)
            viewModelScope.launch {
                notifications.record("飞书登录失败", detail, isError = true)
            }
        }
    }

    fun submitMobile(mobile: String) {
        val pending = _login.value.pending ?: return
        viewModelScope.launch {
            try {
                oauth.completeWithMobile(pending, mobile.trim())
                _login.value = GuideLoginState(message = "登录成功")
                _step.value = GuideStep.AI
            } catch (e: Exception) {
                val detail = e.message ?: "保存手机号失败"
                _login.value = _login.value.copy(message = detail)
                notifications.record("飞书登录失败", detail, isError = true)
            }
        }
    }

    fun dismissMobileDialog() {
        _login.value = _login.value.copy(pending = null)
    }

    fun skipConfig() {
        _step.value = GuideStep.LOGIN
    }

    fun skipLogin() {
        _step.value = GuideStep.AI
    }

    fun saveAiConfig(value: AiConfig) {
        viewModelScope.launch {
            config.saveAiConfig(value)
            _step.value = GuideStep.SETTINGS
        }
    }

    fun testAsr(file: File, aiConfig: AiConfig) {
        viewModelScope.launch {
            val result = asrClient.recognize(file, aiConfig)
            runCatching { file.delete() }
            runCatching {
                result.exceptionOrNull()?.let { notifications.recordFailure("语音识别测试失败", it) }
            }
            _restoreMessage.value = result.fold(
                onSuccess = { "识别结果：$it" },
                onFailure = { it.message ?: "语音识别失败" },
            )
        }
    }

    fun testLlm(aiConfig: AiConfig) {
        viewModelScope.launch {
            val result = llmClient.greet(aiConfig)
            runCatching {
                result.exceptionOrNull()?.let { notifications.recordFailure("大模型测试失败", it) }
            }
            _restoreMessage.value = result.fold(
                onSuccess = { "大模型回复：$it" },
                onFailure = { it.message ?: "大模型回复失败" },
            )
        }
    }

    fun skipAi() {
        viewModelScope.launch {
            config.markAiStepDone()
            _step.value = GuideStep.SETTINGS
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
            _step.value = GuideStep.CONFIG
        }
    }

    fun skipMail() {
        viewModelScope.launch {
            config.markMailStepDone()
            _step.value = GuideStep.CONFIG
        }
    }

    fun restoreDatabase(uri: Uri, onSuccess: () -> Unit) {
        if (_restoring.value) return
        viewModelScope.launch {
            _restoring.value = true
            _restoreMessage.value = null
            val error = databaseRestore.restore(uri) { zipAsker.ask() }
            delay(600)
            _restoring.value = false
            if (error == null) {
                config.markOnboardingCompleted()
                onSuccess()
            } else {
                _restoreMessage.value = error
            }
        }
    }

    fun dismissRestoreMessage() {
        _restoreMessage.value = null
    }

    fun finish() {
        viewModelScope.launch { config.markOnboardingCompleted() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideScreen(
    onFinish: () -> Unit,
    viewModel: GuideViewModel = hiltViewModel(),
) {
    val step by viewModel.step.collectAsState()
    val login by viewModel.login.collectAsState()
    val restoreMessage by viewModel.restoreMessage.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("欢迎使用锋锋记事簿", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        // imePadding：键盘弹出时整体上移，底部输入框和按钮不被输入法遮挡
        Box(modifier = Modifier.fillMaxSize().padding(padding).imePadding()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
            ) {
                StepIndicator(step)
                Box(modifier = Modifier.weight(1f)) {
                    when (step) {
                        GuideStep.CONFIG -> ConfigStep(viewModel)
                        GuideStep.LOGIN -> LoginStep(viewModel, activity)
                        GuideStep.AI -> AiStep(viewModel)
                        GuideStep.MAIL -> MailStep(viewModel, onFinish)
                        GuideStep.SETTINGS -> SettingsStep(viewModel, onFinish)
                    }
                }
            }
            CenterMessage(
                message = restoreMessage,
                onDismiss = viewModel::dismissRestoreMessage,
            )
        }
    }

    login.pending?.let { pending ->
        var mobile by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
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

@Composable
private fun StepIndicator(current: GuideStep) {
    val steps = listOf("配置邮箱", "配置飞书", "登录飞书", "AI配置", "完成")
    val currentIndex = current.ordinal
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { index, _ ->
            val active = index <= currentIndex
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (index < steps.lastIndex) Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun ConfigStep(viewModel: GuideViewModel) {
    val savedAppId by viewModel.appId.collectAsState()
    val savedSecret by viewModel.appSecret.collectAsState()
    val savedToken by viewModel.appToken.collectAsState()
    val savedTables by viewModel.tableIds.collectAsState()

    var appId by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var appToken by remember { mutableStateOf("") }
    var tokens by remember { mutableStateOf(NoteTable.entries.associateWith { "" }) }
    var initialized by remember { mutableStateOf(false) }

    // 方式一：粘贴配置串自动填入；方式二：下面逐个手填
    var tokenText by remember { mutableStateOf("") }
    var parseMessage by remember { mutableStateOf<String?>(null) }
    var parseOk by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var showSkip by remember { mutableStateOf(false) }

    LaunchedEffect(savedAppId, savedSecret, savedToken, savedTables) {
        if (!initialized && (savedAppId.isNotBlank() || savedToken.isNotBlank())) {
            appId = savedAppId
            secret = savedSecret
            appToken = savedToken
            tokens = NoteTable.entries.associateWith { savedTables[it] ?: "" }
            initialized = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 88.dp),
        ) {
        Text(
            "第二步：填写飞书应用信息",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "在飞书开放平台创建企业自建应用后，把 App ID / App Secret 和多维表格 token 填进来；" +
                "8 张表（5 张业务表 + 3 张选项表）的 table_id 按需填写，留空表示该模块暂不同步。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = tokenText,
            onValueChange = { tokenText = it; parseMessage = null },
            label = { Text("配置串（可选）") },
            placeholder = { Text("FFNB: …") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = {
                    val parsed = ConfigPayloadCrypto.decrypt(tokenText)
                    if (parsed == null) {
                        parseOk = false
                        parseMessage = "解析失败：格式不对、内容被改动，或配置串不是本应用生成的"
                    } else {
                        appId = parsed["app_id"].orEmpty()
                        secret = parsed["app_secret"].orEmpty()
                        appToken = parsed["app_token"].orEmpty()
                        tokens = NoteTable.entries.associateWith { parsed[it.configKey].orEmpty() }
                        initialized = true
                        parseOk = true
                        parseMessage = "已填入：" + ConfigPayloadCrypto.describe(parsed)
                    }
                },
                enabled = tokenText.isNotBlank(),
                border = appOutlinedButtonBorder(tokenText.isNotBlank()),
            ) { Text("解析并填入") }
            Text(
                "不粘贴也可以逐个填写",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        parseMessage?.let { message ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = if (parseOk) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
        }

        Spacer(Modifier.height(12.dp))

        FormTextField("App ID", appId, { appId = it }, placeholder = "cli_xxxxxxxx")
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = secret,
            onValueChange = { secret = it },
            label = { Text("App Secret") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        FormTextField("多维表格 token（app_token）", appToken, { appToken = it })
        Spacer(Modifier.height(12.dp))

        Text("表 ID（可选，留空则该模块不同步）", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        NoteTable.entries.forEach { table ->
            FormTextField(
                label = "${table.label}表 table_id",
                value = tokens[table] ?: "",
                onValueChange = { tokens = tokens + (table to it) },
                placeholder = "tblxxxxxxxx",
            )
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(24.dp))
        }

        GuideBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            onBack = viewModel::goBack,
            onSkip = { showSkip = true },
            onPrimary = {
                if (appId.isBlank() || secret.isBlank() || appToken.isBlank()) {
                    saveError = "App ID / App Secret / 多维表格 token 三项必填"
                } else {
                    saveError = null
                    viewModel.saveConfig(appId, secret, appToken, tokens)
                }
            },
        ) { Text("保存并继续") }
    }

    saveError?.let { error ->
        AlertDialog(
            onDismissRequest = { saveError = null },
            title = { Text("还差必填项") },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = { saveError = null }) { Text("返回填写") }
            },
        )
    }

    if (showSkip) {
        AlertDialog(
            onDismissRequest = { showSkip = false },
            title = { Text("跳过飞书配置？") },
            text = { Text("如果不配置则只能将数据存到本地，无法将数据同步到飞书多维表格。") },
            confirmButton = {
                TextButton(onClick = {
                    showSkip = false
                    viewModel.skipConfig()
                }) { Text("仍然跳过") }
            },
            dismissButton = {
                TextButton(onClick = { showSkip = false }) { Text("返回填写") }
            },
        )
    }
}

@Composable
private fun LoginStep(viewModel: GuideViewModel, activity: Activity?) {
    val login by viewModel.login.collectAsState()
    var showSkip by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 88.dp),
        ) {
        Text(
            "第三步：登录飞书",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "登录后可以自动带上你的姓名，也能把月报发到你的飞书私信。不登录也可以先用。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        login.message?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "提示：飞书后台「安全设置 → 重定向 URL」需要登记 http://127.0.0.1:8765/callback",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        }

        GuideBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            onBack = viewModel::goBack,
            onSkip = { showSkip = true },
            primaryEnabled = !login.busy,
            onPrimary = { viewModel.loginWithFeishu(activity) },
        ) {
            if (login.busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(if (login.busy) "等待授权…" else "飞书账号登录")
        }
    }

    if (showSkip) {
        AlertDialog(
            onDismissRequest = { showSkip = false },
            title = { Text("跳过飞书登录？") },
            text = {
                Text(
                    "如果不登录则无法收到月度账单提醒、生日提醒等功能。" +
                        "登录后详细的报错也会发送到飞书。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSkip = false
                    viewModel.skipLogin()
                }) { Text("仍然跳过") }
            },
            dismissButton = {
                TextButton(onClick = { showSkip = false }) { Text("返回登录") }
            },
        )
    }
}

@Composable
private fun GuideBottomBar(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onSkip: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
    onPrimary: () -> Unit,
    primary: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                OutlinedButton(
                    onClick = onBack,
                    contentPadding = compactPadding,
                    border = appOutlinedButtonBorder(),
                ) {
                    Text("上一步")
                }
            }
            if (onSkip != null) {
                OutlinedButton(
                    onClick = onSkip,
                    contentPadding = compactPadding,
                    border = appOutlinedButtonBorder(),
                    modifier = Modifier.weight(0.9f),
                ) { Text("跳过") }
            }
            Button(
                onClick = onPrimary,
                enabled = primaryEnabled,
                contentPadding = compactPadding,
                modifier = Modifier.weight(1.1f),
            ) { primary() }
        }
    }
}

@Composable
private fun MailStep(viewModel: GuideViewModel, onFinish: () -> Unit) {
    val savedProvider by viewModel.mailProvider.collectAsState()
    val savedHost by viewModel.mailHost.collectAsState()
    val savedPort by viewModel.mailPort.collectAsState()
    val savedPassword by viewModel.mailPassword.collectAsState()
    val savedZipPassword by viewModel.mailZipPassword.collectAsState()
    val savedFrom by viewModel.mailFrom.collectAsState()
    val savedTo by viewModel.mailTo.collectAsState()

    var provider by remember { mutableStateOf(MailProvider.QQ.name) }
    var host by remember { mutableStateOf(MailProvider.QQ.host) }
    var port by remember { mutableStateOf(MailProvider.QQ.port.toString()) }
    var password by remember { mutableStateOf("") }
    var zipPassword by remember { mutableStateOf("") }
    var zipConfirm by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var showSkip by remember { mutableStateOf(false) }
    val restoring by viewModel.restoring.collectAsState()
    val zipPromptVisible by viewModel.zipPromptVisible.collectAsState()
    val uriHandler = LocalUriHandler.current
    val smtpUrl =
        "https://wx.mail.qq.com/list/readtemplate?name=app_intro.html#/agreement/authorizationCode"

    LaunchedEffect(
        savedProvider, savedHost, savedPort, savedPassword, savedZipPassword, savedFrom, savedTo,
    ) {
        provider = savedProvider
        host = savedHost.ifBlank { MailProvider.QQ.host }
        port = savedPort.takeIf { it > 0 }?.toString() ?: MailProvider.QQ.port.toString()
        from = savedFrom
        to = savedTo
        password = if (savedPassword.isNotBlank()) "********" else ""
        zipPassword = if (savedZipPassword.isNotBlank()) "********" else ""
        zipConfirm = ""
    }

    val hasSavedPassword = savedPassword.isNotBlank()
    val zipPasswordMatches = zipPassword.isNotBlank() &&
        (zipPassword == "********" || zipPassword == zipConfirm)
    val canSave = host.isNotBlank() && (port.toIntOrNull() ?: 0) > 0 &&
        from.isNotBlank() && to.isNotBlank() &&
        (password.isNotBlank() || hasSavedPassword) &&
        zipPasswordMatches

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 88.dp),
        ) {
            Text(
                "第一步：配置邮箱",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            val hint = buildAnnotatedString {
                append("每天打开 App 时会把数据库文件发送到你的邮箱备份。QQ 邮箱密码请填写 SMTP 授权码，不是密码登录。")
                pushStringAnnotation("smtp", smtpUrl)
                withStyle(
                    SpanStyle(
                        color = Color(0xFF1976D2),
                        textDecoration = TextDecoration.Underline,
                    )
                ) { append("QQ邮箱如何开启SMTP服务？") }
                pop()
            }
            ClickableText(
                text = hint,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                onClick = { offset ->
                    hint.getStringAnnotations("smtp", offset, offset)
                        .firstOrNull()
                        ?.let { uriHandler.openUri(it.item) }
                },
            )
            Spacer(Modifier.height(12.dp))

            Text("邮箱平台", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            MailProviderDropdown(
                selected = MailProvider.fromKey(provider),
                onSelect = { item ->
                    provider = item.name
                    if (item != MailProvider.CUSTOM) {
                        host = item.host
                        port = item.port.toString()
                    }
                },
            )

            Spacer(Modifier.height(10.dp))
            FormTextField("邮箱服务器", host, { host = it.trim() }, placeholder = "smtp.qq.com")
            Spacer(Modifier.height(8.dp))
            FormTextField(
                label = "端口",
                value = port,
                onValueChange = { port = it.filter(Char::isDigit) },
                number = true,
                placeholder = "465",
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码 / SMTP 授权码") },
                placeholder = { Text("QQ 邮箱授权码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = zipPassword,
                onValueChange = { zipPassword = it },
                label = { Text("解压密码") },
                placeholder = { Text("必填，用于加密备份包") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = zipConfirm,
                onValueChange = { zipConfirm = it },
                label = { Text("确认解压密码") },
                placeholder = { Text("再次输入解压密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                enabled = zipPassword != "********",
                isError = zipConfirm.isNotBlank() && !zipPasswordMatches,
                supportingText = {
                    if (zipConfirm.isNotBlank() && !zipPasswordMatches) {
                        Text("两次输入的解压密码不一致")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (zipPassword == "********") {
                Text(
                    text = "已设置解压密码，保持原样即可保留；直接输入新密码可修改。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            FormTextField("发件箱", from, { from = it.trim() }, placeholder = "你的QQ邮箱完整地址")
            Spacer(Modifier.height(8.dp))
            FormTextField("收件箱", to, { to = it.trim() }, placeholder = "接收备份的邮箱地址")
            Spacer(Modifier.height(12.dp))
            RestoreDatabaseButton(
                onPicked = { uri -> viewModel.restoreDatabase(uri, onFinish) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomCenter),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { showSkip = true },
                    border = appOutlinedButtonBorder(),
                    modifier = Modifier.weight(1f),
                ) { Text("跳过") }
                Button(
                    onClick = {
                        viewModel.saveMailConfig(
                            provider = provider,
                            host = host,
                            port = port.toIntOrNull() ?: 465,
                            password = if (password == "********") "" else password,
                            from = from,
                            to = to,
                            zipPassword = zipPassword,
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                ) { Text("保存并继续") }
            }
        }

        BusyOverlay(
            active = restoring && !zipPromptVisible,
            text = "正在恢复数据库…",
        )

        ZipPasswordDialog(
            visible = zipPromptVisible,
            onSubmit = viewModel::submitZipPassword,
        )
    }

    if (showSkip) {
        AlertDialog(
            onDismissRequest = { showSkip = false },
            title = { Text("跳过邮箱配置？") },
            text = { Text("如果不配置则不会把数据库文件发送到邮箱进行备份。") },
            confirmButton = {
                TextButton(onClick = {
                    showSkip = false
                    viewModel.skipMail()
                }) { Text("仍然跳过") }
            },
            dismissButton = {
                TextButton(onClick = { showSkip = false }) { Text("返回配置") }
            },
        )
    }
}

private fun AiConfig.masked(): AiConfig = copy(
    asrApiKey = if (asrApiKey.isNotBlank()) "********" else "",
    llmApiKey = if (llmApiKey.isNotBlank()) "********" else "",
)

@Composable
private fun AiStep(viewModel: GuideViewModel) {
    val saved by viewModel.aiConfig.collectAsState()
    var draft by remember { mutableStateOf<AiConfig?>(null) }
    var showSkip by remember { mutableStateOf(false) }

    LaunchedEffect(saved) {
        if (draft == null) draft = saved.masked()
    }
    val form = draft ?: saved.masked()
    // 掩码值 ******** 表示沿用已保存的 Key
    val effective = form.copy(
        asrApiKey = if (form.asrApiKey == "********") saved.asrApiKey else form.asrApiKey,
        llmApiKey = if (form.llmApiKey == "********") saved.llmApiKey else form.llmApiKey,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 88.dp),
        ) {
            Text(
                "第四步：AI配置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "配置后可以在首页按住麦克风说话，自动填写新增记录。API Key 会加密保存。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            AiConfigForm(
                config = form,
                onChange = { draft = it },
                onTestAsr = { file -> viewModel.testAsr(file, effective) },
                onTestLlm = { viewModel.testLlm(effective) },
            )
            Spacer(Modifier.height(24.dp))
        }

        GuideBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            onBack = viewModel::goBack,
            onSkip = { showSkip = true },
            onPrimary = {
                viewModel.saveAiConfig(effective)
            },
        ) { Text("保存并继续") }
    }

    if (showSkip) {
        AlertDialog(
            onDismissRequest = { showSkip = false },
            title = { Text("跳过AI配置？") },
            text = { Text("不配置则不能使用首页的语音录入功能，之后仍可在「我的 → AI配置」中补充。") },
            confirmButton = {
                TextButton(onClick = {
                    showSkip = false
                    viewModel.skipAi()
                }) { Text("仍然跳过") }
            },
            dismissButton = {
                TextButton(onClick = { showSkip = false }) { Text("返回配置") }
            },
        )
    }
}

@Composable
private fun SettingsStep(viewModel: GuideViewModel, onFinish: () -> Unit) {
    val context = LocalContext.current
    val name by viewModel.userName.collectAsState()
    val appId by viewModel.appId.collectAsState()
    val appSecret by viewModel.appSecret.collectAsState()
    val appToken by viewModel.appToken.collectAsState()
    val tables by viewModel.tableIds.collectAsState()
    val mailStepDone by viewModel.mailStepDone.collectAsState()
    val mailHost by viewModel.mailHost.collectAsState()
    val mailFrom by viewModel.mailFrom.collectAsState()
    val mailTo by viewModel.mailTo.collectAsState()
    val mailPassword by viewModel.mailPassword.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val aiStepDone by viewModel.aiStepDone.collectAsState()

    val mailReady = mailHost.isNotBlank() && mailFrom.isNotBlank() &&
        mailTo.isNotBlank() && mailPassword.isNotBlank()
    val appReady = appId.isNotBlank() && appSecret.isNotBlank() && appToken.isNotBlank()
    val tableCount = tables.count { it.value.isNotBlank() }
    val aiReady = aiConfig.modelId.isNotBlank() || aiConfig.llmApiKey.isNotBlank() ||
        aiConfig.asrApiKey.isNotBlank()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 88.dp),
        ) {
        Text(
            "第五步：基本设置",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))

        Text("已配置好的步骤", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(4.dp))
        StepStatusRow(
            label = "邮箱备份",
            value = when {
                mailReady -> "已配置（$mailFrom → $mailTo）"
                mailStepDone -> "已跳过"
                else -> "未配置"
            },
            done = mailReady,
        )
        StepStatusRow(
            label = "飞书应用",
            value = if (appReady) "已配置（$tableCount 张表）" else "未配置",
            done = appReady,
        )
        StepStatusRow(
            label = "飞书登录",
            value = if (name.isBlank()) "未登录（可稍后在「我的」里登录）" else "已登录：$name",
            done = name.isNotBlank(),
        )
        StepStatusRow(
            label = "AI配置",
            value = when {
                aiReady -> "已配置"
                aiStepDone -> "已跳过"
                else -> "未配置"
            },
            done = aiReady,
        )

        Spacer(Modifier.height(16.dp))
        Text("系统权限（可选）", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { PermissionHelper.openAppSettings(context) },
                border = appOutlinedButtonBorder(),
            ) {
                Text("应用设置")
            }
            OutlinedButton(
                onClick = { PermissionHelper.requestIgnoreBatteryOptimizations(context) },
                border = appOutlinedButtonBorder(),
            ) { Text("关闭电池优化") }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "关掉电池优化可以让后台同步更准时；不做也不影响本地记账。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        }

        GuideBottomBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            onBack = viewModel::goBack,
            onPrimary = {
                viewModel.finish()
                onFinish()
            },
        ) { Text("完成，开始使用") }
    }
}

@Composable
private fun StepStatusRow(label: String, value: String, done: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (done) "✓" else "·",
            style = MaterialTheme.typography.bodySmall,
            color = if (done) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(2f),
        )
    }
}
