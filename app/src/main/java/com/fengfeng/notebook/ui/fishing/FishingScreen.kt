package com.fengfeng.notebook.ui.fishing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fengfeng.notebook.data.db.Attach
import com.fengfeng.notebook.data.db.Attachment
import com.fengfeng.notebook.data.ai.VoiceDraft
import com.fengfeng.notebook.data.ai.toEntity
import com.fengfeng.notebook.data.ai.VoiceOptionResolver
import com.fengfeng.notebook.data.db.FishingDao
import com.fengfeng.notebook.data.db.FishingDiary
import com.fengfeng.notebook.data.db.OptionItem
import com.fengfeng.notebook.data.db.OptionKind
import com.fengfeng.notebook.data.db.OptionRepository
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.media.MediaUploader
import com.fengfeng.notebook.network.FeishuClient
import com.fengfeng.notebook.sync.SyncEngine
import com.fengfeng.notebook.ui.common.groupByDayDesc
import com.fengfeng.notebook.ui.common.EmptyState
import com.fengfeng.notebook.ui.common.GroupCard
import com.fengfeng.notebook.ui.common.GroupHeader
import com.fengfeng.notebook.ui.common.ListRow
import com.fengfeng.notebook.ui.common.ModuleHeader
import com.fengfeng.notebook.ui.common.StatsBarChart
import com.fengfeng.notebook.ui.common.StatsCard
import com.fengfeng.notebook.ui.common.statsEmpty
import com.fengfeng.notebook.ui.ledger.CapsuleFab
import com.fengfeng.notebook.ui.ledger.DonutChartSimple
import com.fengfeng.notebook.ui.ledger.MonthPickerSheet
import com.fengfeng.notebook.ui.ledger.dayWithWeek
import com.fengfeng.notebook.ui.ledger.timeOfDay
import com.fengfeng.notebook.ui.ledger.TypePickerSheet
import com.fengfeng.notebook.ui.ledger.dateFilterHeaderLabel
import com.fengfeng.notebook.ui.ledger.dateFilterLabel
import com.fengfeng.notebook.ui.ledger.matchesDateFilter
import com.fengfeng.notebook.ui.ledger.monthFilterLabel
import com.fengfeng.notebook.ui.ledger.nextMonthStart
import com.fengfeng.notebook.ui.theme.HeaderGreen
import com.fengfeng.notebook.ui.voice.VoiceDraftViewModel
import com.fengfeng.notebook.ui.common.FishIcon
import com.fengfeng.notebook.ui.common.FormDateField
import com.fengfeng.notebook.ui.common.FormDateRow
import com.fengfeng.notebook.ui.common.FormDeleteConfirmDialog
import com.fengfeng.notebook.ui.common.FormSearchSelect
import com.fengfeng.notebook.ui.common.FormDialogFrame
import com.fengfeng.notebook.ui.common.FormTextField
import com.fengfeng.notebook.ui.common.RecordCard
import com.fengfeng.notebook.ui.common.StatCard
import com.fengfeng.notebook.ui.common.filterDecimal2
import com.fengfeng.notebook.ui.common.formatDay
import com.fengfeng.notebook.ui.common.round2
import com.fengfeng.notebook.ui.common.startOfDay
import com.fengfeng.notebook.ui.common.startOfMonth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** 待上传附件：显示文件名用，选完就固定下来 */
private data class PendingMedia(
    val uri: Uri,
    val kind: String,
    val name: String,
)

/** 超长文件名：保留开头和结尾 + 后缀，中间用 ... 省略 */
private fun middleEllipsis(name: String, limit: Int = 24): String {
    if (name.length <= limit) return name
    val dot = name.lastIndexOf('.')
    val ext = if (dot > 0 && name.length - dot <= 10) name.substring(dot) else ""
    val base = if (ext.isEmpty()) name else name.substring(0, dot)
    val room = (limit - ext.length - 3).coerceAtLeast(6)
    val head = room / 2 + room % 2
    val tail = room / 2
    return base.take(head) + "..." + base.takeLast(tail) + ext
}

@HiltViewModel
class FishingViewModel @Inject constructor(
    private val dao: FishingDao,
    private val options: OptionRepository,
    private val uploader: MediaUploader,
    private val client: FeishuClient,
    private val syncer: SyncEngine,
) : ViewModel() {

    init {
        viewModelScope.launch { options.ensureSeeded() }
    }

    val items = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val speciesItems = options.observe(OptionKind.FISH_SPECIES)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val species = speciesItems
        .map { list -> list.map(OptionItem::name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    /** 待打开的附件链接（由界面消费后清空） */
    private val _viewUrl = MutableStateFlow<String?>(null)
    val viewUrl = _viewUrl.asStateFlow()

    fun requestView(token: String) {
        viewModelScope.launch {
            _message.value = "正在获取附件…"
            val url = runCatching { client.tmpDownloadUrls(listOf(token))[token] }.getOrNull()
            if (url.isNullOrBlank()) {
                _message.value = "获取附件链接失败，稍后再试"
            } else {
                _viewUrl.value = url
            }
        }
    }

    fun consumeViewUrl() {
        _viewUrl.value = null
    }

    fun save(entry: FishingDiary, isNew: Boolean, media: List<Pair<Uri, String>> = emptyList()) {
        viewModelScope.launch {
            dao.upsert(
                entry.copy(
                    syncState = if (entry.remoteId == null) SyncState.PENDING else SyncState.DIRTY,
                    updatedAt = System.currentTimeMillis(),
                    lastError = null,
                )
            )
            // 静默同步：成功不弹提示，失败由通知提醒
            syncer.syncSoon()

            if (media.isEmpty()) return@launch

            _message.value = "正在上传附件（共 ${media.size} 个）…"
            media.forEach { (uri, kind) -> uploader.enqueue(entry.uuid, uri, kind) }

            var uploaded = 0
            uploader.processPending { job, token ->
                val record = dao.findByUuid(job.recordUuid) ?: return@processPending
                val list = record.attachments + Attachment(
                    token = token,
                    kind = job.kind,
                    name = java.io.File(job.localPath).name,
                    size = job.sizeBytes,
                )
                dao.upsert(
                    record.copy(
                        attachJson = Attach.encode(list),
                        syncState = SyncState.DIRTY,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
                uploaded++
            }

            _message.value = if (uploaded == media.size) {
                "附件已上传"
            } else {
                "附件成功 $uploaded/${media.size} 个，失败的请重新选择"
            }
            syncer.syncSoon()
        }
    }

    fun remove(entry: FishingDiary, deleteRemote: Boolean) {
        viewModelScope.launch {
            if (entry.remoteId == null) {
                dao.deleteById(entry.id)
            } else {
                dao.markDeleted(entry.id, deleteRemote = deleteRemote)
            }
            _message.value = if (deleteRemote) "已删除（含云端）" else "已删除（仅本地）"
            syncer.syncSoon()
        }
    }

    fun addSpecies(name: String, iconKey: String = "") {
        viewModelScope.launch {
            options.add(OptionKind.FISH_SPECIES, name, iconKey = iconKey)
            syncer.syncSoon()
        }
    }

    fun renameSpecies(item: OptionItem, name: String, iconKey: String) {
        viewModelScope.launch {
            options.rename(item, name, iconKey = iconKey)
            syncer.syncSoon()
        }
    }

    fun deleteSpecies(item: OptionItem) {
        viewModelScope.launch {
            options.disable(item)
            syncer.syncSoon()
        }
    }

    fun reorderSpecies(items: List<OptionItem>) {
        viewModelScope.launch {
            options.reorder(items)
            syncer.syncSoon()
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FishingScreen(viewModel: FishingViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsState()
    val speciesItems by viewModel.speciesItems.collectAsState()
    val species by viewModel.species.collectAsState()
    val message by viewModel.message.collectAsState()
    val viewUrl by viewModel.viewUrl.collectAsState()
    val context = LocalContext.current

    // 拿到临时下载链接后用系统浏览器/播放器打开，App 不落盘
    LaunchedEffect(viewUrl) {
        val url = viewUrl ?: return@LaunchedEffect
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
        viewModel.consumeViewUrl()
    }

    var editing by remember { mutableStateOf<FishingDiary?>(null) }
    var deleting by remember { mutableStateOf<FishingDiary?>(null) }
    var creating by remember { mutableStateOf(false) }
    var keepAdding by remember { mutableStateOf(false) }
    var voiceDraft by remember { mutableStateOf<FishingDiary?>(null) }
    val draftViewModel: VoiceDraftViewModel = hiltViewModel()
    val voiceDraftState by draftViewModel.draft.collectAsState()
    LaunchedEffect(voiceDraftState) {
        val draft = voiceDraftState
        if (draft is VoiceDraft.Fishing) {
            voiceDraft = draft.entry.toEntity()
            creating = true
            draftViewModel.consume()
        }
    }
    var formKey by remember { mutableStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    var monthStart by remember { mutableStateOf<Long?>(startOfMonth()) }
    var customStart by remember { mutableStateOf<Long?>(null) }
    var customEnd by remember { mutableStateOf<Long?>(null) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var typeFilter by remember { mutableStateOf<String?>(null) }
    var showTypePicker by remember { mutableStateOf(false) }
    var speciesExpanded by remember { mutableStateOf(false) }
    var rankingSpecies by remember { mutableStateOf<String?>(null) }
    val monthItems = items.filter {
        matchesDateFilter(it.date, monthStart, customStart, customEnd)
    }
    val visibleItems = monthItems.filter { typeFilter == null || it.species == typeFilter }
    val totalJin = monthItems.sumOf { it.weightJin ?: 0.0 }
    val scopeLabel = when {
        customStart != null && customEnd != null -> "筛选"
        monthStart == null -> "全部"
        else -> "本月"
    }

    val listState = rememberLazyListState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                item(key = "header") {
                    ModuleHeader(
                        title = "钓鱼记录",
                        summary = "$scopeLabel ${monthItems.size} 次 · 共 ${"%.2f".format(totalJin)} 斤",
                        tab = tab,
                        onTabChange = { tab = it },
                        monthLabel = dateFilterHeaderLabel(monthStart, customStart, customEnd),
                        onMonthClick = { showMonthPicker = true },
                        filterLabel = typeFilter ?: "全部类型",
                        onFilterClick = { showTypePicker = true },
                        showFilter = tab == 0,
                    )
                }

                if (tab == 1) {
                    fishingStatsItems(
                        all = monthItems,
                        month = monthItems,
                        expandedSpecies = speciesExpanded,
                        onToggleSpecies = { speciesExpanded = !speciesExpanded },
                        onOpenSpeciesRanking = { rankingSpecies = it },
                    )
                } else {
                    if (visibleItems.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Outlined.Phishing,
                                title = "当前筛选下还没有钓鱼记录",
                                description = "点左下角「记一次钓鱼」开始",
                            )
                        }
                    }

                    val grouped = groupByDayDesc(visibleItems) { it.date }
                    grouped.forEach { (date, dayItems) ->
                        item(key = "h$date") { GroupHeader(dayWithWeek(date)) }
                        item(key = "g$date") {
                            GroupCard(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                dayItems.forEachIndexed { index, entry ->
                                    ListRow(
                                        title = entry.species.ifBlank { "未知鱼种" },
                                        fishSpecies = entry.species,
                                        fishIconKey = speciesItems
                                            .firstOrNull { it.name == entry.species }
                                            ?.iconKey
                                            .orEmpty(),
                                        subtitle = listOfNotNull(
                                            timeOfDay(entry.date),
                                            entry.tailCount?.let { "$it 尾" },
                                            entry.place.takeIf { it.isNotBlank() },
                                            entry.weather.takeIf { it.isNotBlank() },
                                            entry.attachments.size
                                                .takeIf { it > 0 }
                                                ?.let { "附件 $it" },
                                        ).joinToString("  |  "),
                                        subtitleStyle = MaterialTheme.typography.bodySmall
                                            .copy(fontSize = 12.sp),
                                        subtitleColor = Color(0xFF9CA3AF),
                                        showDivider = index != dayItems.lastIndex,
                                        onClick = { editing = entry },
                                        trailing = {
                                            Text(
                                                text = entry.weightJin
                                                    ?.let { "%.2f".format(it) + " 斤" }
                                                    ?: "—",
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CapsuleFab(
                text = "记一次钓鱼",
                scrollAlpha = if (listState.isScrollInProgress) 0.35f else 1f,
                onClick = { creating = true },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp),
            )
        }
    }

    if (creating) {
        key(formKey) {
            FishingEditDialog(
                initial = voiceDraft,
                species = species,
                speciesItems = speciesItems,
                onAddSpecies = { name, icon -> viewModel.addSpecies(name, icon) },
                onRenameSpecies = viewModel::renameSpecies,
                onDeleteSpecies = viewModel::deleteSpecies,
                onReorderSpecies = viewModel::reorderSpecies,
                onOpenAttachment = viewModel::requestView,
                continueAdding = keepAdding,
                onContinueAddingChange = { keepAdding = it },
                onDismiss = { creating = false; keepAdding = false; voiceDraft = null },
                onSave = { record, media ->
                    viewModel.save(record, isNew = true, media = media)
                    voiceDraft = null
                    if (keepAdding) formKey++ else creating = false
                },
            )
        }
    }

    editing?.let { entry ->
        FishingEditDialog(
            initial = entry,
            species = species,
            speciesItems = speciesItems,
            onAddSpecies = { name, icon -> viewModel.addSpecies(name, icon) },
            onRenameSpecies = viewModel::renameSpecies,
            onDeleteSpecies = viewModel::deleteSpecies,
            onReorderSpecies = viewModel::reorderSpecies,
            onOpenAttachment = viewModel::requestView,
            onDismiss = { editing = null },
            onSave = { record, media ->
                viewModel.save(record, isNew = false, media = media)
                editing = null
            },
            onDelete = {
                editing = null
                deleting = entry
            },
        )
    }

    deleting?.let { record ->
        FormDeleteConfirmDialog(
            syncedToCloud = record.remoteId != null,
            onDismiss = { deleting = null },
            onConfirm = { deleteRemote ->
                viewModel.remove(record, deleteRemote)
                deleting = null
            },
        )
    }

    if (showMonthPicker) {
        MonthPickerSheet(
            currentMonthStart = monthStart,
            availableMonths = items.map { it.date },
            customStart = customStart,
            customEnd = customEnd,
            onDismiss = { showMonthPicker = false },
            onPick = {
                monthStart = it
                customStart = null
                customEnd = null
                showMonthPicker = false
            },
            onPickRange = { start, end ->
                monthStart = null
                customStart = start
                customEnd = end
                showMonthPicker = false
            },
            onPickAll = {
                monthStart = null
                customStart = null
                customEnd = null
                showMonthPicker = false
            },
        )
    }

    if (showTypePicker) {
        TypePickerSheet(
            title = "请选择鱼种",
            options = species,
            selected = typeFilter,
            onDismiss = { showTypePicker = false },
            onPick = {
                typeFilter = it
                showTypePicker = false
            },
        )
    }

    rankingSpecies?.let { speciesName ->
        FishingSpeciesRankingDialog(
            speciesName = speciesName,
            records = monthItems.filter {
                it.species.ifBlank { "未知鱼种" } == speciesName
            },
            onDismiss = { rankingSpecies = null },
            onEdit = {
                rankingSpecies = null
                editing = it
            },
        )
    }
}

private fun LazyListScope.fishingStatsItems(
    all: List<FishingDiary>,
    month: List<FishingDiary>,
    expandedSpecies: Boolean,
    onToggleSpecies: () -> Unit,
    onOpenSpeciesRanking: (String) -> Unit,
) {
    if (month.isEmpty()) {
        statsEmpty("当前筛选下还没有钓鱼记录")
        return
    }

    val totalJin = month.sumOf { it.weightJin ?: 0.0 }
    val totalTail = month.sumOf { it.tailCount ?: 0 }
    val bySpecies = month
        .groupBy { it.species.ifBlank { "未知鱼种" } }
        .map { it.key to it.value.sumOf { d -> d.weightJin ?: 0.0 } }
        .sortedByDescending { it.second }

    item(key = "fish_stats_summary") {
        GroupCard(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.padding(12.dp)) {
                StatCard("次数", "${month.size}", modifier = Modifier.weight(1f))
                StatCard("斤数", "%.2f".format(totalJin), modifier = Modifier.weight(1f))
                StatCard("尾数", "$totalTail", modifier = Modifier.weight(1f))
            }
        }
    }

    item(key = "fish_stats_species") {
        GroupHeader("鱼种重量构成")
        StatsCard {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DonutChartSimple(bySpecies, totalJin, isExpense = true)
                Text(
                    text = "%.2f斤".format(totalJin),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            val max = bySpecies.firstOrNull()?.second ?: 1.0
            val shownSpecies = if (expandedSpecies) bySpecies else bySpecies.take(5)
            shownSpecies.forEachIndexed { index, (name, value) ->
                FishingSpeciesRankRow(
                    name = name,
                    weightJin = value,
                    ratio = (value / max).toFloat(),
                    showDivider = index != shownSpecies.lastIndex,
                    onClick = { onOpenSpeciesRanking(name) },
                )
            }
            if (bySpecies.size > 5) {
                TextButton(
                    onClick = onToggleSpecies,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                ) {
                    Text(
                        text = if (expandedSpecies) "收起 ↑" else "展开更多 ↓",
                        style = MaterialTheme.typography.bodySmall,
                        color = HeaderGreen,
                    )
                }
            }
        }
    }

    val daily = month.groupBy { startOfDay(it.date) }
        .map { it.key to it.value.sumOf { d -> d.weightJin ?: 0.0 } }
        .sortedBy { it.first }
    item(key = "fish_stats_daily") {
        GroupHeader("每日斤数")
        StatsCard {
            StatsBarChart(
                values = daily.map { it.second },
                accent = HeaderGreen,
                label = {
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(daily[it].first))
                },
                valueText = { "%.1f".format(it) },
            )
        }
    }

    val monthly = all.groupBy { startOfMonth(it.date) }
        .map { it.key to it.value.sumOf { d -> d.weightJin ?: 0.0 } }
        .sortedBy { it.first }
    item(key = "fish_stats_monthly") {
        GroupHeader("月度斤数")
        StatsCard {
            StatsBarChart(
                values = monthly.map { it.second },
                accent = HeaderGreen,
                label = { SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date(monthly[it].first)) },
                valueText = { "%.1f".format(it) },
            )
        }
    }

    val yearly = all.groupBy { yearStartOf(it.date) }
        .map { it.key to it.value.sumOf { d -> d.weightJin ?: 0.0 } }
        .sortedBy { it.first }
    item(key = "fish_stats_yearly") {
        GroupHeader("年度斤数")
        StatsCard {
            StatsBarChart(
                values = yearly.map { it.second },
                accent = HeaderGreen,
                label = { SimpleDateFormat("yyyy", Locale.getDefault()).format(Date(yearly[it].first)) },
                valueText = { "%.1f".format(it) },
            )
        }
    }

    val singleWeightRank = month
        .filter { (it.weightJin ?: 0.0) > 0 }
        .sortedByDescending { it.weightJin ?: 0.0 }
        .take(10)
    if (singleWeightRank.isNotEmpty()) {
        item(key = "fish_stats_single_weight") {
            GroupHeader("单尾最大重量排行")
            StatsCard {
                singleWeightRank.forEachIndexed { index, record ->
                    ListRow(
                        title = "${index + 1}. ${record.species.ifBlank { "未知鱼种" }}",
                        fishSpecies = record.species,
                        subtitle = listOfNotNull(
                            formatDay(record.date),
                            timeOfDay(record.date),
                            record.place.takeIf { it.isNotBlank() },
                            record.tailCount?.let { "$it 尾" },
                        ).joinToString("  |  "),
                        subtitleStyle = MaterialTheme.typography.bodySmall
                            .copy(fontSize = 12.sp),
                        subtitleColor = Color(0xFF9CA3AF),
                        showDivider = index != singleWeightRank.lastIndex,
                        trailing = {
                            Text(
                                text = "%.2f斤".format(record.weightJin ?: 0.0),
                                style = MaterialTheme.typography.bodyMedium,
                                color = HeaderGreen,
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun yearStartOf(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

@Composable
private fun FishingSpeciesRankRow(
    name: String,
    weightJin: Double,
    ratio: Float,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(HeaderGreen.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                FishIcon(
                    name = name,
                    selected = true,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .weight(2f)
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio.coerceIn(0.02f, 1f))
                        .height(8.dp)
                        .background(HeaderGreen, CircleShape),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "%.1f斤 >".format(weightJin),
                style = MaterialTheme.typography.bodyMedium,
                color = HeaderGreen,
            )
        }
        if (showDivider) {
            androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FishingSpeciesRankingDialog(
    speciesName: String,
    records: List<FishingDiary>,
    onDismiss: () -> Unit,
    onEdit: (FishingDiary) -> Unit,
) {
    var sortMode by remember { mutableIntStateOf(0) }
    val sorted = if (sortMode == 0) {
        records.sortedByDescending { it.weightJin ?: 0.0 }
    } else {
        records.sortedWith(
            compareByDescending<FishingDiary> { it.date }
                .thenByDescending { it.createdAt },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.padding(start = 4.dp, top = 8.dp)) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronLeft,
                            contentDescription = "返回",
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Text(
                    text = "${speciesName}排行",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "%.2f斤 · ${records.size}次".format(
                        records.sumOf { it.weightJin ?: 0.0 },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = HeaderGreen,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    listOf("按斤数", "按时间").forEachIndexed { index, label ->
                        val selected = sortMode == index
                        Surface(
                            onClick = { sortMode = index },
                            color = if (selected) {
                                HeaderGreen.copy(alpha = 0.15f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) {
                                    HeaderGreen
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    item {
                        GroupCard(modifier = Modifier.padding(vertical = 4.dp)) {
                            sorted.forEachIndexed { index, record ->
                                ListRow(
                                    title = formatDay(record.date),
                                    subtitle = listOfNotNull(
                                        timeOfDay(record.date),
                                        record.tailCount?.let { "$it 尾" },
                                        record.place.takeIf { it.isNotBlank() },
                                        record.weather.takeIf { it.isNotBlank() },
                                        record.note.takeIf { it.isNotBlank() },
                                    ).joinToString("  |  "),
                                    subtitleStyle = MaterialTheme.typography.bodySmall
                                        .copy(fontSize = 12.sp),
                                    subtitleColor = Color(0xFF9CA3AF),
                                    showDivider = index != sorted.lastIndex,
                                    onClick = { onEdit(record) },
                                    trailing = {
                                        Text(
                                            text = "%.2f斤".format(record.weightJin ?: 0.0),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = HeaderGreen,
                                        )
                                    },
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun FishingEditDialog(
    initial: FishingDiary?,
    species: List<String>,
    speciesItems: List<OptionItem>,
    onAddSpecies: (String, String) -> Unit,
    onRenameSpecies: (OptionItem, String, String) -> Unit,
    onDeleteSpecies: (OptionItem) -> Unit,
    onReorderSpecies: (List<OptionItem>) -> Unit,
    onOpenAttachment: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (FishingDiary, List<Pair<Uri, String>>) -> Unit,
    onDelete: (() -> Unit)? = null,
    continueAdding: Boolean? = null,
    onContinueAddingChange: ((Boolean) -> Unit)? = null,
) {
    var date by remember { mutableStateOf(initial?.date ?: System.currentTimeMillis()) }
    var kind by remember { mutableStateOf(initial?.species.orEmpty()) }
    var draftSpeciesApplied by remember { mutableStateOf(false) }

    LaunchedEffect(species) {
        if (!draftSpeciesApplied && species.isNotEmpty()) {
            kind = VoiceOptionResolver.resolve(initial?.species, species) { species.first() }
            draftSpeciesApplied = true
        }
    }
    var weight by remember { mutableStateOf(initial?.weightJin?.toString() ?: "") }
    var tail by remember { mutableStateOf(initial?.tailCount?.toString() ?: "") }
    var tempMin by remember { mutableStateOf(initial?.tempMin?.toString() ?: "") }
    var tempMax by remember { mutableStateOf(initial?.tempMax?.toString() ?: "") }
    var weather by remember { mutableStateOf(initial?.weather ?: "") }
    var place by remember { mutableStateOf(initial?.place ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var showSpeciesManage by remember { mutableStateOf(false) }

    // 待上传的附件：图片最多 3 张，视频 1 个
    val context = LocalContext.current
    var media by remember { mutableStateOf<List<PendingMedia>>(emptyList()) }

    fun nameOf(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "未命名文件"

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(3)
    ) { uris ->
        val images = media.filter { it.kind == Attachment.IMAGE }
        media = media.filterNot { it.kind == Attachment.IMAGE } +
            uris.take(3 - images.size).map { PendingMedia(it, Attachment.IMAGE, nameOf(it)) }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            media = media.filterNot { p -> p.kind == Attachment.VIDEO } +
                PendingMedia(it, Attachment.VIDEO, nameOf(it))
        }
    }

    FormDialogFrame(
        title = if (initial == null) "记一次钓鱼" else "编辑钓鱼",
        onDismiss = onDismiss,
        onSave = {
            if (kind.isBlank()) return@FormDialogFrame
            onSave(
                (initial ?: FishingDiary(date = date)).copy(
                    date = date,
                    species = kind,
                    weightJin = round2(weight.toDoubleOrNull()),
                    tailCount = tail.toIntOrNull(),
                    tempMin = round2(tempMin.toDoubleOrNull()),
                    tempMax = round2(tempMax.toDoubleOrNull()),
                    weather = weather.trim(),
                    place = place.trim(),
                    note = note.trim(),
                ),
                media.map { it.uri to it.kind },
            )
        },
        onDelete = onDelete,
        continueAdding = continueAdding,
        onContinueAddingChange = onContinueAddingChange,
    ) {
        FishSpeciesGrid(
            species = species,
            speciesItems = speciesItems,
            selected = kind,
            onSelect = {
                kind = it
                draftSpeciesApplied = true
            },
            onManage = { showSpeciesManage = true },
        )
        Spacer(Modifier.height(8.dp))
        FormDateField("日期", date, onChange = { date = it })
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = weight,
                onValueChange = { weight = filterDecimal2(it) },
                label = { Text("斤数") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = tail,
                onValueChange = { tail = it.filter(Char::isDigit) },
                label = { Text("尾数") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = tempMin,
                onValueChange = {
                    tempMin = it.filter { c -> c.isDigit() || c == '.' || c == '-' }
                },
                label = { Text("最低气温（℃）") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = tempMax,
                onValueChange = { tempMax = filterDecimal2(it) },
                label = { Text("最高气温（℃）") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        FormTextField("天气", weather, { weather = it }, placeholder = "晴/阴/小雨…")
        Spacer(Modifier.height(8.dp))
        FormTextField("地点", place, { place = it }, placeholder = "可不填")
        Spacer(Modifier.height(10.dp))

        Row {
            OutlinedButton(
                onClick = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            ) { Text("添加图片") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    videoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                }
            ) { Text("添加视频") }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (media.isEmpty()) {
                "图片最多 3 张、视频 1 个；保存后上传，本地不留存"
            } else {
                "本次新增 ${media.size} 个，点一下可移除"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 一行一个附件：显示文件名（超长中间省略），点一下可移除
        if (media.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            media.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { media = media.filterIndexed { i, _ -> i != index } }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (item.kind == Attachment.VIDEO) {
                            "[视频] ${middleEllipsis(item.name)}"
                        } else {
                            "[图片] ${middleEllipsis(item.name)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "移除",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        val existing = initial?.attachments.orEmpty()
        if (existing.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                existing.forEachIndexed { index, attachment ->
                    AssistChip(
                        onClick = { onOpenAttachment(attachment.token) },
                        label = {
                            Text(
                                if (attachment.kind == Attachment.VIDEO) {
                                    "查看视频"
                                } else {
                                    "查看图片${index + 1}"
                                }
                            )
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        FormTextField("备注", note, { note = it }, placeholder = "可不填")
    }

    if (showSpeciesManage) {
        FishSpeciesManageSheet(
            items = speciesItems,
            onDismiss = { showSpeciesManage = false },
            onAdd = onAddSpecies,
            onRename = onRenameSpecies,
            onDelete = onDeleteSpecies,
            onReorder = onReorderSpecies,
        )
    }
}

/** 钓鱼种类：一行横滑图标网格，按 fish 目录素材显示，末尾「+」新增 */
@Composable
private fun FishSpeciesGrid(
    species: List<String>,
    speciesItems: List<OptionItem>,
    selected: String,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(species) { name ->
            FishSpeciesCell(
                name = name,
                iconKey = speciesItems.firstOrNull { it.name == name }?.iconKey.orEmpty(),
                selected = name == selected,
                onClick = { onSelect(name) },
            )
        }

        item {
            ManageSpeciesCell(onClick = onManage)
        }
    }
}

/** 分类管理入口 */
@Composable
private fun ManageSpeciesCell(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    androidx.compose.foundation.shape.CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreHoriz,
                contentDescription = "分类管理",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "分类管理>",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun FishSpeciesCell(
    name: String,
    iconKey: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FishIcon(
            name = name,
            selected = selected,
            iconKey = iconKey,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = name,
            fontSize = 11.sp,
            maxLines = 1,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun AddFishSpeciesCell(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    androidx.compose.foundation.shape.CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "新增种类",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "添加",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
