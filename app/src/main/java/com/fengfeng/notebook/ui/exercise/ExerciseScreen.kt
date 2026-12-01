package com.fengfeng.notebook.ui.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fengfeng.notebook.data.ai.VoiceDraft
import com.fengfeng.notebook.data.ai.toEntity
import com.fengfeng.notebook.data.ai.VoiceOptionResolver
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.ExerciseRecord
import com.fengfeng.notebook.data.db.OptionItem
import com.fengfeng.notebook.data.db.OptionKind
import com.fengfeng.notebook.data.db.OptionRepository
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.sync.SyncEngine
import com.fengfeng.notebook.ui.common.groupByDayDesc
import com.fengfeng.notebook.ui.common.EmptyHint
import com.fengfeng.notebook.ui.common.FormDateField
import com.fengfeng.notebook.ui.common.FormDeleteConfirmDialog
import com.fengfeng.notebook.ui.common.FormSearchSelect
import com.fengfeng.notebook.ui.common.FormDialogFrame
import com.fengfeng.notebook.ui.common.FormTextField
import com.fengfeng.notebook.ui.common.EmptyState
import com.fengfeng.notebook.ui.common.GroupCard
import com.fengfeng.notebook.ui.common.GroupHeader
import com.fengfeng.notebook.ui.common.ListRow
import com.fengfeng.notebook.ui.common.ModuleHeader
import com.fengfeng.notebook.ui.common.StatsBarChart
import com.fengfeng.notebook.ui.common.StatsCard
import com.fengfeng.notebook.ui.common.StatsLineChart
import com.fengfeng.notebook.ui.common.StatsRankRow
import com.fengfeng.notebook.ui.common.StatCard
import com.fengfeng.notebook.ui.common.SportIcon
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
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class ExerciseViewModel @Inject constructor(
    private val dao: ExerciseDao,
    private val options: OptionRepository,
    private val syncer: SyncEngine,
) : ViewModel() {

    init {
        viewModelScope.launch { options.ensureSeeded() }
    }

    val items = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val typeItems = options.observe(OptionKind.EXERCISE_TYPE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val types = typeItems
        .map { list -> list.map(OptionItem::name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun save(record: ExerciseRecord, isNew: Boolean) {
        viewModelScope.launch {
            dao.upsert(
                record.copy(
                    syncState = if (record.remoteId == null) SyncState.PENDING else SyncState.DIRTY,
                    updatedAt = System.currentTimeMillis(),
                    lastError = null,
                )
            )
            // 静默同步：成功不弹提示，失败由通知提醒
            syncer.syncSoon()
        }
    }

    fun remove(record: ExerciseRecord, deleteRemote: Boolean) {
        viewModelScope.launch {
            if (record.remoteId == null) {
                dao.deleteById(record.id)
            } else {
                dao.markDeleted(record.id, deleteRemote = deleteRemote)
            }
            _message.value = if (deleteRemote) "已删除（含云端）" else "已删除（仅本地）"
            syncer.syncSoon()
        }
    }

    fun addType(name: String, iconKey: String = "") {
        viewModelScope.launch {
            options.add(OptionKind.EXERCISE_TYPE, name, iconKey = iconKey)
            syncer.syncSoon()
        }
    }

    fun renameType(item: OptionItem, name: String, iconKey: String) {
        viewModelScope.launch {
            options.rename(item, name, iconKey = iconKey)
            syncer.syncSoon()
        }
    }

    fun deleteType(item: OptionItem) {
        viewModelScope.launch {
            options.disable(item)
            syncer.syncSoon()
        }
    }

    fun reorderTypes(items: List<OptionItem>) {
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
fun ExerciseScreen(viewModel: ExerciseViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsState()
    val typeItems by viewModel.typeItems.collectAsState()
    val types by viewModel.types.collectAsState()
    val message by viewModel.message.collectAsState()

    var editing by remember { mutableStateOf<ExerciseRecord?>(null) }
    var deleting by remember { mutableStateOf<ExerciseRecord?>(null) }
    var creating by remember { mutableStateOf(false) }
    var keepAdding by remember { mutableStateOf(false) }
    var voiceDraft by remember { mutableStateOf<ExerciseRecord?>(null) }
    val draftViewModel: VoiceDraftViewModel = hiltViewModel()
    val voiceDraftState by draftViewModel.draft.collectAsState()
    LaunchedEffect(voiceDraftState) {
        val draft = voiceDraftState
        if (draft is VoiceDraft.Exercise) {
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
    var typesExpanded by remember { mutableStateOf(false) }
    var rankingType by remember { mutableStateOf<String?>(null) }
    val monthItems = items.filter {
        matchesDateFilter(it.date, monthStart, customStart, customEnd)
    }
    val visibleItems = monthItems.filter { typeFilter == null || it.type == typeFilter }
    val minutes = monthItems.sumOf { it.durationMin }
    val distance = monthItems.sumOf { it.distanceKm ?: 0.0 }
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
                        title = "运动记录",
                        summary = "$scopeLabel $minutes 分钟 · " +
                            "%.2f".format(distance) + " 公里",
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
                    exerciseStatsItems(
                        all = monthItems,
                        month = monthItems,
                        expandedTypes = typesExpanded,
                        onToggleTypes = { typesExpanded = !typesExpanded },
                        onOpenTypeRanking = { rankingType = it },
                    )
                } else {
                    if (visibleItems.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Outlined.FitnessCenter,
                                title = "当前筛选下还没有运动记录",
                                description = "点左下角「记一次运动」开始",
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
                                dayItems.forEachIndexed { index, record ->
                                    ListRow(
                                        title = record.type,
                                        sportName = record.type,
                                        sportIconKey = typeItems
                                            .firstOrNull { it.name == record.type }
                                            ?.iconKey
                                            .orEmpty(),
                                        subtitle = listOfNotNull(
                                            timeOfDay(record.date),
                                            "${record.durationMin} 分钟",
                                            record.note.takeIf { it.isNotBlank() },
                                        ).joinToString("  |  "),
                                        subtitleStyle = MaterialTheme.typography.bodySmall
                                            .copy(fontSize = 12.sp),
                                        subtitleColor = Color(0xFF9CA3AF),
                                        showDivider = index != dayItems.lastIndex,
                                        onClick = { editing = record },
                                        trailing = {
                                            Text(
                                                text = "${record.durationMin} 分钟",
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
                text = "记一次运动",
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
            ExerciseEditDialog(
                initial = voiceDraft,
                types = types,
                typeItems = typeItems,
                onAddType = { name, icon -> viewModel.addType(name, icon) },
                onRenameType = viewModel::renameType,
                onDeleteType = viewModel::deleteType,
                onReorderTypes = viewModel::reorderTypes,
                continueAdding = keepAdding,
                onContinueAddingChange = { keepAdding = it },
                onDismiss = { creating = false; keepAdding = false; voiceDraft = null },
                onSave = {
                    viewModel.save(it, isNew = true)
                    voiceDraft = null
                    if (keepAdding) formKey++ else creating = false
                },
            )
        }
    }

    editing?.let { record ->
        ExerciseEditDialog(
            initial = record,
            types = types,
            typeItems = typeItems,
            onAddType = { name, icon -> viewModel.addType(name, icon) },
            onRenameType = viewModel::renameType,
            onDeleteType = viewModel::deleteType,
            onReorderTypes = viewModel::reorderTypes,
            onDismiss = { editing = null },
            onSave = {
                viewModel.save(it, isNew = false)
                editing = null
            },
            onDelete = {
                editing = null
                deleting = record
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
            title = "请选择运动类型",
            options = types,
            selected = typeFilter,
            onDismiss = { showTypePicker = false },
            onPick = {
                typeFilter = it
                showTypePicker = false
            },
        )
    }

    rankingType?.let { type ->
        ExerciseTypeRankingDialog(
            type = type,
            records = monthItems.filter { it.type == type },
            onDismiss = { rankingType = null },
            onEdit = {
                rankingType = null
                editing = it
            },
        )
    }
}

private fun LazyListScope.exerciseStatsItems(
    all: List<ExerciseRecord>,
    month: List<ExerciseRecord>,
    expandedTypes: Boolean,
    onToggleTypes: () -> Unit,
    onOpenTypeRanking: (String) -> Unit,
) {
    if (month.isEmpty()) {
        statsEmpty("当前筛选下还没有运动记录")
        return
    }

    val minutes = month.sumOf { it.durationMin }.toDouble()
    val calories = month.sumOf { it.calories ?: 0.0 }
    val distance = month.sumOf { it.distanceKm ?: 0.0 }
    val byType = month
        .groupBy { it.type }
        .map { it.key to it.value.sumOf { r -> r.durationMin.toDouble() } }
        .sortedByDescending { it.second }

    item(key = "ex_stats_summary") {
        GroupCard(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.padding(12.dp)) {
                StatCard("次数", "${month.size}", modifier = Modifier.weight(1f))
                StatCard("时长", "${minutes.toInt()}分", modifier = Modifier.weight(1f))
                StatCard("距离", "%.2f".format(distance), modifier = Modifier.weight(1f))
                StatCard("消耗", "%.0f".format(calories), modifier = Modifier.weight(1f))
            }
        }
    }

    item(key = "ex_stats_type") {
        GroupHeader("类型时长构成")
        StatsCard {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DonutChartSimple(byType, minutes, isExpense = true)
                Text(
                    text = "${minutes.toInt()}分钟",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }

            val shownTypes = if (expandedTypes) byType else byType.take(5)
            val max = byType.firstOrNull()?.second ?: 1.0
            shownTypes.forEachIndexed { index, (name, value) ->
                ExerciseTypeRankRow(
                    name = name,
                    minutes = value,
                    ratio = (value / max).toFloat(),
                    showDivider = index != shownTypes.lastIndex,
                    onClick = { onOpenTypeRanking(name) },
                )
            }
            if (byType.size > 5) {
                TextButton(
                    onClick = onToggleTypes,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                ) {
                    Text(
                        text = if (expandedTypes) "收起 ↑" else "展开更多 ↓",
                        style = MaterialTheme.typography.bodySmall,
                        color = HeaderGreen,
                    )
                }
            }
        }
    }

    val weightPoints = month
        .groupBy { startOfDay(it.date) }
        .mapNotNull { (day, records) ->
            records.mapNotNull { it.weightKg }
                .takeIf { it.isNotEmpty() }
                ?.let { day to it.average() }
        }
        .sortedBy { it.first }
    if (weightPoints.isNotEmpty()) {
        item(key = "ex_stats_weight") {
            GroupHeader("体重变化(kg)")
            StatsCard {
                StatsLineChart(
                    values = weightPoints,
                    accent = HeaderGreen,
                    label = {
                        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            .format(Date(weightPoints[it].first))
                    },
                    valueText = { "%.1f".format(it) },
                )
            }
        }
    }

    val daily = month.groupBy { startOfDay(it.date) }
        .map { it.key to it.value.sumOf { r -> r.durationMin.toDouble() } }
        .sortedBy { it.first }
    item(key = "ex_stats_daily") {
        GroupHeader("每日时长")
        StatsCard {
            StatsBarChart(
                values = daily.map { it.second },
                accent = HeaderGreen,
                label = {
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(daily[it].first))
                },
                valueText = { "${it.toInt()}分" },
                showValuesAlways = true,
            )
        }
    }

    val monthly = all.groupBy { startOfMonth(it.date) }
        .map { it.key to it.value.sumOf { r -> r.durationMin.toDouble() } }
        .sortedBy { it.first }
    item(key = "ex_stats_monthly") {
        GroupHeader("月度时长")
        StatsCard {
            StatsBarChart(
                values = monthly.map { it.second },
                accent = HeaderGreen,
                label = { SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date(monthly[it].first)) },
                valueText = { "${it.toInt()}分" },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ExerciseTypeRankRow(
    name: String,
    minutes: Double,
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
                SportIcon(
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
                text = "${minutes.toInt()}分 >",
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
private fun ExerciseTypeRankingDialog(
    type: String,
    records: List<ExerciseRecord>,
    onDismiss: () -> Unit,
    onEdit: (ExerciseRecord) -> Unit,
) {
    var sortMode by remember { mutableIntStateOf(0) }
    val sorted = if (sortMode == 0) {
        records.sortedByDescending { it.durationMin }
    } else {
        records.sortedWith(
            compareByDescending<ExerciseRecord> { it.date }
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
                    text = "${type}排行",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "${records.sumOf { it.durationMin }}分钟 · ${records.size}次",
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
                    listOf("按时长", "按时间").forEachIndexed { index, label ->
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
                                        "${record.durationMin} 分钟",
                                        record.distanceKm?.let { "%.2f 公里".format(it) },
                                        record.weightKg?.let { "%.1f kg".format(it) },
                                        record.note.takeIf { it.isNotBlank() },
                                    ).joinToString("  |  "),
                                    subtitleStyle = MaterialTheme.typography.bodySmall
                                        .copy(fontSize = 12.sp),
                                    subtitleColor = Color(0xFF9CA3AF),
                                    showDivider = index != sorted.lastIndex,
                                    onClick = { onEdit(record) },
                                    trailing = {
                                        Text(
                                            text = "${record.durationMin}分",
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
private fun ExerciseEditDialog(
    initial: ExerciseRecord?,
    types: List<String>,
    typeItems: List<OptionItem>,
    onAddType: (String, String) -> Unit,
    onRenameType: (OptionItem, String, String) -> Unit,
    onDeleteType: (OptionItem) -> Unit,
    onReorderTypes: (List<OptionItem>) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ExerciseRecord) -> Unit,
    onDelete: (() -> Unit)? = null,
    continueAdding: Boolean? = null,
    onContinueAddingChange: ((Boolean) -> Unit)? = null,
) {
    var date by remember { mutableStateOf(initial?.date ?: System.currentTimeMillis()) }
    var type by remember { mutableStateOf(initial?.type.orEmpty()) }
    var draftTypeApplied by remember { mutableStateOf(false) }

    LaunchedEffect(types) {
        if (!draftTypeApplied && types.isNotEmpty()) {
            type = VoiceOptionResolver.resolve(initial?.type, types) {
                types.firstOrNull { it == "跑步" } ?: types.first()
            }
            draftTypeApplied = true
        }
    }
    var duration by remember { mutableStateOf((initial?.durationMin ?: 30).toString()) }
    var weight by remember { mutableStateOf(initial?.weightKg?.toString() ?: "") }
    var distance by remember { mutableStateOf(initial?.distanceKm?.toString() ?: "") }
    var calories by remember { mutableStateOf(initial?.calories?.toString() ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var showTypeManage by remember { mutableStateOf(false) }

    FormDialogFrame(
        title = if (initial == null) "记一次运动" else "编辑运动",
        onDismiss = onDismiss,
        onSave = {
            onSave(
                (initial ?: ExerciseRecord(date = date)).copy(
                    date = date,
                    type = type,
                    durationMin = duration.toIntOrNull() ?: 0,
                    weightKg = round2(weight.toDoubleOrNull()),
                    distanceKm = round2(distance.toDoubleOrNull()),
                    calories = round2(calories.toDoubleOrNull()),
                    note = note.trim(),
                )
            )
        },
        onDelete = onDelete,
        continueAdding = continueAdding,
        onContinueAddingChange = onContinueAddingChange,
    ) {
        SportTypeGrid(
            types = types,
            selected = type,
            onSelect = {
                type = it
                draftTypeApplied = true
            },
            onManage = { showTypeManage = true },
        )
        Spacer(Modifier.height(8.dp))
        FormDateField("日期", date, onChange = { date = it })
        Spacer(Modifier.height(8.dp))
        FormTextField("时长（分钟）", duration, { duration = it.filter(Char::isDigit) }, number = true)
        Spacer(Modifier.height(8.dp))
        FormTextField("体重（KG）", weight, {
            weight = filterDecimal2(it)
        }, number = true, placeholder = "可不填")
        Spacer(Modifier.height(8.dp))
        FormTextField("距离（公里）", distance, {
            distance = filterDecimal2(it)
        }, number = true, placeholder = "可不填")
        Spacer(Modifier.height(8.dp))
        FormTextField("消耗（千卡）", calories, {
            calories = filterDecimal2(it)
        }, number = true, placeholder = "可不填")
        Spacer(Modifier.height(8.dp))
        FormTextField("备注", note, { note = it }, placeholder = "可不填")
    }

    if (showTypeManage) {
        ExerciseTypeManageSheet(
            items = typeItems,
            onDismiss = { showTypeManage = false },
            onAdd = onAddType,
            onRename = onRenameType,
            onDelete = onDeleteType,
            onReorder = onReorderTypes,
        )
    }
}

/** 运动类型：一行横滑图标网格，末尾「+」新增 */
@Composable
private fun SportTypeGrid(
    types: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(types) { name ->
            SportTypeCell(
                name = name,
                selected = name == selected,
                onClick = { onSelect(name) },
            )
        }

        item {
            ManageTypeCell(onClick = onManage)
        }
    }
}

/** 分类管理入口 */
@Composable
private fun ManageTypeCell(onClick: () -> Unit) {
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
private fun SportTypeCell(
    name: String,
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
        SportIcon(name = name, selected = selected, modifier = Modifier.size(44.dp))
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
private fun AddSportTypeCell(onClick: () -> Unit) {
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
                contentDescription = "新增运动类型",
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
