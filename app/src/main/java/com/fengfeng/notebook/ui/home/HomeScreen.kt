package com.fengfeng.notebook.ui.home

import android.Manifest
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fengfeng.notebook.data.ai.AiFailureReporter
import com.fengfeng.notebook.data.ai.AiOptions
import com.fengfeng.notebook.data.ai.AsrClient
import com.fengfeng.notebook.data.ai.LlmClient
import com.fengfeng.notebook.data.ai.ParseOutcome
import com.fengfeng.notebook.data.ai.ParsedEntry
import com.fengfeng.notebook.data.ai.VoiceDraft
import com.fengfeng.notebook.data.ai.VoiceDraftDispatcher
import com.fengfeng.notebook.data.ai.VoiceEntryParser
import com.fengfeng.notebook.data.ai.VoiceEntryRepository
import com.fengfeng.notebook.data.ai.VoicePlan
import com.fengfeng.notebook.data.ai.VoicePlanResolver
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.FishingDao
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.NotificationDao
import com.fengfeng.notebook.data.db.OptionDao
import com.fengfeng.notebook.data.db.OptionKind
import com.fengfeng.notebook.data.db.OptionSeeds
import com.fengfeng.notebook.data.db.SocialDao
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.notification.NotificationService
import com.fengfeng.notebook.sync.SyncEngine
import com.fengfeng.notebook.ui.common.BusyOverlay
import com.fengfeng.notebook.ui.common.CenterMessage
import com.fengfeng.notebook.ui.common.PermissionHelper
import com.fengfeng.notebook.ui.common.KvRow
import com.fengfeng.notebook.ui.common.BigNumber
import com.fengfeng.notebook.ui.common.GroupCard
import com.fengfeng.notebook.ui.common.GroupHeader
import com.fengfeng.notebook.ui.common.InfoRow
import com.fengfeng.notebook.ui.common.RowDivider
import com.fengfeng.notebook.ui.common.StatCard
import com.fengfeng.notebook.ui.common.MicButtonState
import com.fengfeng.notebook.ui.common.MicRecordButton
import com.fengfeng.notebook.ui.theme.HeaderGreen
import com.fengfeng.notebook.ui.voice.ReleaseAction
import com.fengfeng.notebook.ui.voice.VoiceRecordOverlay
import com.fengfeng.notebook.ui.voice.VoiceTextDialog
import com.fengfeng.notebook.ui.voice.WavRecorder
import com.fengfeng.notebook.ui.common.birthdayLabel
import com.fengfeng.notebook.ui.common.daysUntilNextBirthday
import com.fengfeng.notebook.ui.common.money
import com.fengfeng.notebook.ui.common.startOfMonth
import com.fengfeng.notebook.ui.theme.AmountExpense
import com.fengfeng.notebook.ui.theme.AmountIncome
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File
import javax.inject.Inject

data class HomeStats(
    val monthExpense: Double = 0.0,
    val monthIncome: Double = 0.0,
    val exerciseCount: Int = 0,
    val exerciseMinutes: Int = 0,
    val socialSent: Double = 0.0,
    val socialReceived: Double = 0.0,
    val fishingWeightJin: Double = 0.0,
    val nextBirthdayName: String = "",
    val nextBirthdayDays: Int = -1,
    val nextBirthdayText: String = "",
    val pendingCount: Int = 0,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    ledger: LedgerDao,
    exercise: ExerciseDao,
    social: SocialDao,
    fishing: FishingDao,
    birthday: BirthdayDao,
    private val config: ConfigRepository,
    private val engine: SyncEngine,
    notificationDao: NotificationDao,
    private val notifications: NotificationService,
    private val optionDao: OptionDao,
    private val asrClient: AsrClient,
    private val llmClient: LlmClient,
    private val voiceRepository: VoiceEntryRepository,
    private val draftDispatcher: VoiceDraftDispatcher,
    private val aiReporter: AiFailureReporter,
) : ViewModel() {

    val userName: StateFlow<String> = config.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val lastSyncAt: StateFlow<Long> = config.lastSyncAt
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val unreadCount: StateFlow<Int> = notificationDao.observeUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val stats: StateFlow<HomeStats> = combine(
        ledger.observeAll(),
        exercise.observeAll(),
        social.observeAll(),
        fishing.observeAll(),
        birthday.observeAll(),
    ) { ledgers, exercises, socials, fishings, birthdays ->
        val monthStart = startOfMonth()
        val monthLedgers = ledgers.filter { it.date >= monthStart }
        val monthExercises = exercises.filter { it.date >= monthStart }
        val monthSocials = socials.filter { it.date >= monthStart }
        val monthFishings = fishings.filter { it.date >= monthStart }

        // 农历还没换算出来的先不参与「下一个生日」
        val next = birthdays
            .filter { it.thisYearSolar != null }
            .minByOrNull { daysUntilNextBirthday(it.thisYearSolar) }

        HomeStats(
            monthExpense = monthLedgers.filter { it.direction == "支出" }.sumOf { it.amount },
            monthIncome = monthLedgers.filter { it.direction == "收入" }.sumOf { it.amount },
            exerciseCount = monthExercises.size,
            exerciseMinutes = monthExercises.sumOf { it.durationMin },
            socialSent = monthSocials.filter { it.direction == "送出" }.sumOf { it.amount },
            socialReceived = monthSocials.filter { it.direction == "收到" }.sumOf { it.amount },
            fishingWeightJin = monthFishings.sumOf { it.weightJin ?: 0.0 },
            nextBirthdayName = next?.name ?: "",
            nextBirthdayDays = next?.let { daysUntilNextBirthday(it.thisYearSolar) } ?: -1,
            nextBirthdayText = next?.let { birthdayLabel(it.thisYearSolar) } ?: "",
            pendingCount = (ledgers + exercises + socials + fishings + birthdays)
                .count { it.syncState != SyncState.SYNCED },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeStats())

    private val _syncing = MutableStateFlow(false)
    val syncing = _syncing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private val _voiceBusy = MutableStateFlow(false)
    val voiceBusy = _voiceBusy.asStateFlow()

    private val _voiceText = MutableStateFlow<String?>(null)
    val voiceText = _voiceText.asStateFlow()

    private val _voiceTarget = MutableStateFlow<String?>(null)
    val voiceTarget = _voiceTarget.asStateFlow()

    val aiConfig: StateFlow<com.fengfeng.notebook.data.ai.AiConfig> = config.aiConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.fengfeng.notebook.data.ai.AiConfig())

    fun syncNow() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            try {
                // 兜底超时：网络卡住时不要一直转圈
                val report = withTimeoutOrNull(600_000) {
                    engine.syncToCloud(checkStructure = true)
                }
                    ?: com.fengfeng.notebook.sync.SyncReport(
                        fatalError = "同步超时（10 分钟），检查网络或表结构后再试"
                    )
                _message.value = report.summary()
                if (report.fatalError != null || report.failed > 0) {
                    notifications.record(
                        title = "同步失败",
                        message = report.summary(),
                        isError = true,
                    )
                }
            } catch (e: Exception) {
                val detail = e.message ?: "同步失败"
                _message.value = detail
                notifications.record("同步失败", detail, isError = true)
            } finally {
                _syncing.value = false
            }
        }
    }

    fun handleVoice(audio: File, action: ReleaseAction) {
        if (action == ReleaseAction.CANCEL) return
        viewModelScope.launch {
            _voiceBusy.value = true
            try {
                val cfg = config.aiConfigNow()
                if (cfg.asrApiKey.isBlank() || cfg.llmApiKey.isBlank() || cfg.modelId.isBlank()) {
                    reportFailure("请先在「我的 → AI配置」中填写语音识别和模型配置")
                    return@launch
                }
                val recognized = asrClient.recognize(audio, cfg)
                if (recognized.isFailure) {
                    reportFailure(recognized.exceptionOrNull()?.message ?: "语音识别失败")
                    return@launch
                }
                val text = recognized.getOrThrow()
                if (action == ReleaseAction.TRANSCRIBE) {
                    _voiceText.value = text
                } else {
                    parseAndApply(text, cfg)
                }
            } finally {
                audio.delete()
                _voiceBusy.value = false
            }
        }
    }

    fun submitVoiceText(text: String) {
        _voiceText.value = null
        viewModelScope.launch {
            _voiceBusy.value = true
            parseAndApply(text, config.aiConfigNow())
            _voiceBusy.value = false
        }
    }

    fun dismissVoiceText() {
        _voiceText.value = null
    }

    fun consumeVoiceTarget() {
        _voiceTarget.value = null
    }

    private suspend fun parseAndApply(text: String, cfg: com.fengfeng.notebook.data.ai.AiConfig) {
        val ledgerCategories = optionDao.enabled(OptionKind.LEDGER_CATEGORY)
        val options = AiOptions(
            ledgerCategories = ledgerCategories.map { it.name },
            ledgerExpenseCategories = ledgerCategories
                .filter { OptionSeeds.normalizeUsage(it.usageType) == "支出" }
                .map { it.name },
            ledgerIncomeCategories = ledgerCategories
                .filter { OptionSeeds.normalizeUsage(it.usageType) == "入账" }
                .map { it.name },
            ledgerOtherCategories = ledgerCategories
                .filter { OptionSeeds.normalizeUsage(it.usageType) == "不计入收支" }
                .map { it.name },
            exerciseTypes = optionDao.enabled(OptionKind.EXERCISE_TYPE).map { it.name },
            fishSpecies = optionDao.enabled(OptionKind.FISH_SPECIES).map { it.name },
        )
        val completion = llmClient.complete(text, cfg, options)
        if (completion.isFailure) {
            reportFailure(completion.exceptionOrNull()?.message ?: "大模型解析失败")
            return
        }
        val raw = completion.getOrThrow()
        Log.d("VoiceDraft", "llm raw=$raw")
        when (val outcome = VoiceEntryParser.parse(raw, options, text)) {
            is ParseOutcome.Failure -> reportFailure(outcome.message)
            is ParseOutcome.Partial -> {
                outcome.failures.forEach { reportFailure(it) }
                applyEntries(outcome.entries)
            }
            is ParseOutcome.Success -> applyEntries(outcome.entries)
        }
    }

    private suspend fun applyEntries(entries: List<ParsedEntry>) {
        if (entries.isEmpty()) return
        when (val plan = VoicePlanResolver.resolve(entries)) {
            is VoicePlan.Single -> {
                Log.d(
                    "VoiceDraft",
                    "single entry=${plan.entry::class.simpleName} " +
                        "category=${(plan.entry as? ParsedEntry.Ledger)?.category} " +
                        "type=${(plan.entry as? ParsedEntry.Exercise)?.type} " +
                        "species=${(plan.entry as? ParsedEntry.Fishing)?.species} " +
                        "calendar=${(plan.entry as? ParsedEntry.Birthday)?.calendarType}",
                )
                draftDispatcher.emit(VoiceDraft.from(plan.entry))
                _voiceTarget.value = routeOf(plan.entry)
            }
            is VoicePlan.Multi -> {
                val summary = voiceRepository.save(plan.entries)
                val counts = plan.entries.groupingBy { labelOf(it) }.eachCount()
                val detail = counts.entries.joinToString("，") { (name, count) -> "新增$name ${count}条" }
                _message.value = if (summary.failed > 0) {
                    "$detail，失败 ${summary.failed} 条"
                } else {
                    detail
                }
            }
        }
    }

    private fun routeOf(entry: ParsedEntry): String = when (entry) {
        is ParsedEntry.Ledger -> "ledger"
        is ParsedEntry.Exercise -> "exercise"
        is ParsedEntry.Social -> "social"
        is ParsedEntry.Fishing -> "fishing"
        is ParsedEntry.Birthday -> "birthday"
    }

    private fun labelOf(entry: ParsedEntry): String = when (entry) {
        is ParsedEntry.Ledger -> "记账"
        is ParsedEntry.Exercise -> "运动"
        is ParsedEntry.Social -> "人情"
        is ParsedEntry.Fishing -> "钓鱼"
        is ParsedEntry.Birthday -> "生日"
    }

    fun reportVoiceError(message: String) {
        viewModelScope.launch { reportFailure(message) }
    }

    /** 麦克风未配置 AI 时的提示，弹出对话框让用户去配置 */
    private val _aiNotice = MutableStateFlow<String?>(null)
    val aiNotice = _aiNotice.asStateFlow()

    fun showAiNotice(message: String) {
        _aiNotice.value = message
    }

    fun dismissAiNotice() {
        _aiNotice.value = null
    }

    private suspend fun reportFailure(message: String) {
        _message.value = "语音录入失败"
        aiReporter.report("语音录入失败", message)
    }

    fun clearMessage() {
        _message.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenProfile: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenVoiceTarget: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val stats by viewModel.stats.collectAsState()
    val name by viewModel.userName.collectAsState()
    val lastSyncAt by viewModel.lastSyncAt.collectAsState()
    val syncing by viewModel.syncing.collectAsState()
    val unreadCount by viewModel.unreadCount.collectAsState()
    val message by viewModel.message.collectAsState()
    val voiceBusy by viewModel.voiceBusy.collectAsState()
    val voiceText by viewModel.voiceText.collectAsState()
    val voiceTarget by viewModel.voiceTarget.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val aiNotice by viewModel.aiNotice.collectAsState()

    val context = LocalContext.current
    val recorder = remember { WavRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var dragX by remember { mutableStateOf(0f) }
    var hasRecordPermission by remember {
        mutableStateOf(PermissionHelper.hasRecordAudio(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasRecordPermission = granted || PermissionHelper.hasRecordAudio(context)
        if (!hasRecordPermission) {
            viewModel.reportVoiceError("需要录音权限才能使用语音录入，请在系统设置中开启")
        }
    }

    LaunchedEffect(voiceTarget) {
        val target = voiceTarget
        if (target != null) {
            onOpenVoiceTarget(target)
            viewModel.consumeVoiceTarget()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HeaderGreen)
                        .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (name.isBlank()) "锋锋记事簿" else "你好，$name",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (stats.pendingCount > 0) {
                                "${stats.pendingCount} 条待同步"
                            } else {
                                "全部已同步"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                    IconButton(onClick = { viewModel.syncNow() }, enabled = !syncing) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "同步",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = onOpenNotifications) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge { Text(unreadCount.toString()) }
                                }
                            },
                        ) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = "通知中心",
                                tint = Color.White,
                            )
                        }
                    }
                    IconButton(onClick = onOpenProfile) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = "我的",
                            tint = Color.White,
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                ) {
                    BigNumber("¥${money(stats.monthExpense)}", "本月支出", AmountExpense)
                    Spacer(Modifier.width(32.dp))
                    BigNumber("¥${money(stats.monthIncome)}", "本月收入", AmountIncome)
                }
            }

            item { GroupHeader("本月概览") }

            item {
                GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
                    InfoRow("运动", "${stats.exerciseCount} 次 · ${stats.exerciseMinutes} 分钟")
                    RowDivider()
                    InfoRow(
                        label = "人情送出",
                        value = "¥${money(stats.socialSent)}",
                        valueColor = AmountExpense,
                    )
                    RowDivider()
                    InfoRow(
                        label = "人情收到",
                        value = "¥${money(stats.socialReceived)}",
                        valueColor = AmountIncome,
                    )
                    RowDivider()
                    InfoRow("钓鱼", "${money(stats.fishingWeightJin)} 斤")
                }
            }

            item { GroupHeader("下一个生日") }

            item {
                GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
                    if (stats.nextBirthdayName.isBlank()) {
                        InfoRow("还没有记录生日", "—")
                    } else {
                        InfoRow(stats.nextBirthdayName, stats.nextBirthdayText)
                        RowDivider()
                        InfoRow(
                            label = "倒计时",
                            value = if (stats.nextBirthdayDays == 0) {
                                "就是今天"
                            } else {
                                "还有 ${stats.nextBirthdayDays} 天"
                            },
                        )
                    }
                }
            }

            item { GroupHeader("同步") }

            item {
                GroupCard(modifier = Modifier.padding(horizontal = 12.dp)) {
                    InfoRow("待同步", "${stats.pendingCount} 条")
                    RowDivider()
                    InfoRow(
                        label = "上次同步",
                        value = if (lastSyncAt <= 0) {
                            "还没同步过"
                        } else {
                            java.text.SimpleDateFormat(
                                "MM-dd HH:mm",
                                java.util.Locale.getDefault(),
                            ).format(java.util.Date(lastSyncAt))
                        },
                    )
                }
            }
            }

            val aiReady = aiConfig.asrApiKey.isNotBlank() &&
                aiConfig.llmApiKey.isNotBlank() &&
                aiConfig.modelId.isNotBlank()
            MicRecordButton(
                state = when {
                    recording -> MicButtonState.ACTIVE
                    aiReady -> MicButtonState.IDLE
                    else -> MicButtonState.DISABLED
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .size(72.dp),
                onClick = if (aiReady) {
                    null
                } else {
                    {
                        viewModel.showAiNotice(
                            "语音录入需要先配置语音识别和大模型。请到「我的 → AI配置」填写 " +
                                "ASR API Key、大模型 API Key 和模型 ID，保存后再回到首页使用。"
                        )
                    }
                },
                onPressStart = {
                    if (!PermissionHelper.hasRecordAudio(context)) {
                        viewModel.reportVoiceError("需要录音权限才能使用语音录入，请在系统设置中开启")
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        recording = true
                        dragX = 0f
                        recorder.start()
                    }
                },
                onDrag = { dragX = it },
                onRelease = { action ->
                    recording = false
                    val file = recorder.stop()
                    if (file != null && action != ReleaseAction.CANCEL) {
                        viewModel.handleVoice(file, action)
                    } else {
                        file?.delete()
                    }
                    dragX = 0f
                },
            )

            BusyOverlay(
                active = syncing || voiceBusy,
                text = if (syncing) "正在同步…" else "正在识别并解析语音…",
            )
            if (recording) {
                VoiceRecordOverlay(dragX = dragX)
            }
            voiceText?.let { text ->
                VoiceTextDialog(
                    initial = text,
                    onDismiss = viewModel::dismissVoiceText,
                    onSend = viewModel::submitVoiceText,
                )
            }
            CenterMessage(message = message, onDismiss = viewModel::clearMessage)

            aiNotice?.let { notice ->
                AlertDialog(
                    onDismissRequest = viewModel::dismissAiNotice,
                    title = { Text("语音录入暂不可用") },
                    text = { Text(notice) },
                    confirmButton = {
                        TextButton(onClick = viewModel::dismissAiNotice) { Text("知道了") }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                viewModel.dismissAiNotice()
                                onOpenProfile()
                            }
                        ) { Text("去配置") }
                    },
                )
            }
        }
    }
}
