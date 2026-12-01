package com.fengfeng.notebook.ui.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.fengfeng.notebook.data.db.SocialDao
import com.fengfeng.notebook.data.db.SocialGift
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.sync.SyncEngine
import com.fengfeng.notebook.ui.common.groupByDayDesc
import com.fengfeng.notebook.ui.common.EmptyHint
import com.fengfeng.notebook.ui.common.FormDateRow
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
import com.fengfeng.notebook.ui.common.StatCard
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
import com.fengfeng.notebook.ui.common.money
import com.fengfeng.notebook.ui.common.round2
import com.fengfeng.notebook.ui.common.datePickerInitialMillis
import com.fengfeng.notebook.ui.common.localDayFromPicker
import com.fengfeng.notebook.ui.common.startOfDay
import com.fengfeng.notebook.ui.common.startOfMonth
import com.fengfeng.notebook.ui.theme.AmountExpense
import com.fengfeng.notebook.ui.theme.AmountIncome
import com.fengfeng.notebook.ui.theme.HeaderGreen
import androidx.compose.ui.graphics.toArgb
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

val SOCIAL_DIRECTIONS = listOf("送出", "收到")

@HiltViewModel
class SocialViewModel @Inject constructor(
    private val dao: SocialDao,
    private val syncer: SyncEngine,
) : ViewModel() {

    val items = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun save(gift: SocialGift, isNew: Boolean) {
        viewModelScope.launch {
            dao.upsert(
                gift.copy(
                    syncState = if (gift.remoteId == null) SyncState.PENDING else SyncState.DIRTY,
                    updatedAt = System.currentTimeMillis(),
                    lastError = null,
                )
            )
            // 静默同步：成功不弹提示，失败由通知提醒
            syncer.syncSoon()
        }
    }

    fun remove(gift: SocialGift, deleteRemote: Boolean) {
        viewModelScope.launch {
            if (gift.remoteId == null) {
                dao.deleteById(gift.id)
            } else {
                dao.markDeleted(gift.id, deleteRemote = deleteRemote)
            }
            _message.value = if (deleteRemote) "已删除（含云端）" else "已删除（仅本地）"
            syncer.syncSoon()
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(
    onStatusBarColor: (Int) -> Unit = {},
    viewModel: SocialViewModel = hiltViewModel(),
) {
    val items by viewModel.items.collectAsState()
    val message by viewModel.message.collectAsState()

    var editing by remember { mutableStateOf<SocialGift?>(null) }
    var deleting by remember { mutableStateOf<SocialGift?>(null) }
    var creating by remember { mutableStateOf(false) }
    var keepAdding by remember { mutableStateOf(false) }
    var voiceDraft by remember { mutableStateOf<SocialGift?>(null) }
    val draftViewModel: VoiceDraftViewModel = hiltViewModel()
    val voiceDraftState by draftViewModel.draft.collectAsState()
    LaunchedEffect(voiceDraftState) {
        val draft = voiceDraftState
        if (draft is VoiceDraft.Social) {
            voiceDraft = draft.entry.toEntity()
            creating = true
            draftViewModel.consume()
        }
    }
    var formKey by remember { mutableStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var statsMode by remember { mutableIntStateOf(0) }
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
    var personsExpanded by remember { mutableStateOf(false) }
    var rankingPerson by remember { mutableStateOf<String?>(null) }
    val monthItems = items.filter {
        matchesDateFilter(it.date, monthStart, customStart, customEnd)
    }
    val visibleItems = monthItems.filter { typeFilter == null || it.direction == typeFilter }
    val sent = monthItems.filter { it.direction == "送出" }.sumOf { it.amount }
    val received = monthItems.filter { it.direction == "收到" }.sumOf { it.amount }

    // 统计切到「收到」时，整页强调色切成琥珀色
    val receiveTint = tab == 1 && statsMode == 1
    val headerColor = if (receiveTint) Color(0xFFD59A22) else HeaderGreen
    val accentColor = if (receiveTint) AmountIncome else MaterialTheme.colorScheme.primary

    LaunchedEffect(receiveTint) {
        onStatusBarColor(headerColor.toArgb())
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
                        title = "人情往来",
                        summary = "",
                        summaryContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "送出¥${money(sent)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "收到¥${money(received)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        tab = tab,
                        onTabChange = { tab = it },
                        monthLabel = dateFilterHeaderLabel(monthStart, customStart, customEnd),
                        onMonthClick = { showMonthPicker = true },
                        headerColor = headerColor,
                        filterLabel = typeFilter ?: "全部类型",
                        onFilterClick = { showTypePicker = true },
                        showFilter = tab == 0,
                    )
                }

                if (tab == 1) {
                    socialStatsItems(
                        all = monthItems,
                        month = monthItems,
                        mode = statsMode,
                        expandedPersons = personsExpanded,
                        onTogglePersons = { personsExpanded = !personsExpanded },
                        onOpenPersonRanking = { rankingPerson = it },
                        onModeChange = { statsMode = it },
                    )
                } else {
                    if (visibleItems.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Outlined.CardGiftcard,
                                title = "当前筛选下还没有人情记录",
                                description = "点左下角「记一笔人情」开始",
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
                                dayItems.forEachIndexed { index, gift ->
                                    val outgoing = gift.direction == "送出"
                                    ListRow(
                                        title = gift.person,
                                        icon = Icons.Outlined.CardGiftcard,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        subtitle = listOfNotNull(
                                            timeOfDay(gift.date),
                                            gift.occasion.takeIf { it.isNotBlank() },
                                            gift.gift.takeIf { it.isNotBlank() },
                                        ).joinToString("  |  "),
                                        subtitleStyle = MaterialTheme.typography.bodySmall
                                            .copy(fontSize = 12.sp),
                                        subtitleColor = Color(0xFF9CA3AF),
                                        showDivider = index != dayItems.lastIndex,
                                        onClick = { editing = gift },
                                        trailing = {
                                            Text(
                                                text = (if (outgoing) "-" else "+") + money(gift.amount),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (outgoing) AmountExpense else AmountIncome,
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
                text = "记一笔人情",
                scrollAlpha = if (listState.isScrollInProgress) 0.35f else 1f,
                tint = accentColor,
                onClick = { creating = true },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp),
            )
        }
    }

    if (creating) {
        key(formKey) {
            SocialEditDialog(
                initial = voiceDraft,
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

    editing?.let { gift ->
        SocialEditDialog(
            initial = gift,
            onDismiss = { editing = null },
            onSave = {
                viewModel.save(it, isNew = false)
                editing = null
            },
            onDelete = {
                editing = null
                deleting = gift
            },
        )
    }

    deleting?.let { gift ->
        FormDeleteConfirmDialog(
            syncedToCloud = gift.remoteId != null,
            onDismiss = { deleting = null },
            onConfirm = { deleteRemote ->
                viewModel.remove(gift, deleteRemote)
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
            title = "请选择人情方向",
            options = listOf("送出", "收到"),
            selected = typeFilter,
            onDismiss = { showTypePicker = false },
            onPick = {
                typeFilter = it
                showTypePicker = false
            },
        )
    }

    rankingPerson?.let { person ->
        val direction = if (statsMode == 0) "送出" else "收到"
        SocialPersonRankingDialog(
            person = person,
            direction = direction,
            records = monthItems.filter {
                it.person == person && it.direction == direction
            },
            onDismiss = { rankingPerson = null },
            onEdit = {
                rankingPerson = null
                editing = it
            },
        )
    }
}

private fun LazyListScope.socialStatsItems(
    all: List<SocialGift>,
    month: List<SocialGift>,
    mode: Int,
    expandedPersons: Boolean,
    onTogglePersons: () -> Unit,
    onOpenPersonRanking: (String) -> Unit,
    onModeChange: (Int) -> Unit,
) {
    val isOut = mode == 0
    val accent = if (isOut) AmountExpense else AmountIncome
    val direction = if (isOut) "送出" else "收到"
    val source = month.filter { it.direction == direction }

    item(key = "social_stats_switch") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "对象金额构成",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            listOf("送出", "收到").forEachIndexed { index, label ->
                val selected = mode == index
                Surface(
                    onClick = { onModeChange(index) },
                    color = if (selected) {
                        (if (index == 0) AmountExpense else AmountIncome).copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.padding(start = 4.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            if (index == 0) AmountExpense else AmountIncome
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    if (source.isEmpty()) {
        statsEmpty("当前筛选下还没有${direction}记录")
        return
    }

    val byPerson = source
        .groupBy { it.person }
        .map { it.key to it.value.sumOf { g -> g.amount } }
        .sortedByDescending { it.second }

    item(key = "social_stats_person") {
        StatsCard {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DonutChartSimple(byPerson, byPerson.sumOf { it.second }, isExpense = isOut)
                Text(
                    text = "¥${money(byPerson.sumOf { it.second })}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            val max = byPerson.firstOrNull()?.second ?: 1.0
            val shownPersons = if (expandedPersons) byPerson else byPerson.take(5)
            shownPersons.forEachIndexed { index, (name, value) ->
                SocialRankRow(
                    name = name,
                    amount = value,
                    ratio = (value / max).toFloat(),
                    accent = accent,
                    showArrow = true,
                    showDivider = index != shownPersons.lastIndex,
                    onClick = { onOpenPersonRanking(name) },
                )
            }
            if (byPerson.size > 5) {
                TextButton(
                    onClick = onTogglePersons,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                ) {
                    Text(
                        text = if (expandedPersons) "收起 ↑" else "展开更多 ↓",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                    )
                }
            }
        }
    }

    val daily = source.groupBy { startOfDay(it.date) }
        .map { it.key to it.value.sumOf { g -> g.amount } }
        .sortedBy { it.first }
    item(key = "social_stats_daily") {
        GroupHeader("每日金额")
        StatsCard {
            StatsBarChart(
                values = daily.map { it.second },
                accent = accent,
                label = {
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(daily[it].first))
                },
                valueText = { money(it) },
            )
        }
    }

    val monthly = all.filter { it.direction == direction }
        .groupBy { startOfMonth(it.date) }
        .map { it.key to it.value.sumOf { g -> g.amount } }
        .sortedBy { it.first }
    item(key = "social_stats_monthly") {
        GroupHeader("月度金额")
        StatsCard {
            StatsBarChart(
                values = monthly.map { it.second },
                accent = accent,
                label = { SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date(monthly[it].first)) },
                valueText = { money(it) },
            )
        }
    }

    val byOccasion = source
        .groupBy { it.occasion.ifBlank { "其他" } }
        .map { it.key to it.value.sumOf { g -> g.amount } }
        .sortedByDescending { it.second }
    item(key = "social_stats_occasion") {
        GroupHeader("事由排行")
        StatsCard {
            val max = byOccasion.firstOrNull()?.second ?: 1.0
            byOccasion.take(8).forEachIndexed { index, (name, value) ->
                SocialRankRow(
                    name = name,
                    amount = value,
                    ratio = (value / max).toFloat(),
                    accent = accent,
                    showArrow = false,
                    showDivider = index != byOccasion.take(8).lastIndex,
                    onClick = null,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SocialRankRow(
    name: String,
    amount: Double,
    ratio: Float,
    accent: Color,
    showArrow: Boolean,
    showDivider: Boolean,
    onClick: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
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
                    .background(accent.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.CardGiftcard,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = accent,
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
                        .background(accent, CircleShape),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "¥${money(amount)}" + if (showArrow) " >" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = accent,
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
private fun SocialPersonRankingDialog(
    person: String,
    direction: String,
    records: List<SocialGift>,
    onDismiss: () -> Unit,
    onEdit: (SocialGift) -> Unit,
) {
    var sortMode by remember { mutableIntStateOf(0) }
    val sorted = if (sortMode == 0) {
        records.sortedByDescending { it.amount }
    } else {
        records.sortedWith(
            compareByDescending<SocialGift> { it.date }
                .thenByDescending { it.createdAt },
        )
    }
    val accent = if (direction == "送出") AmountExpense else AmountIncome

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
                    text = "$person · $direction",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "¥${money(records.sumOf { it.amount })} · ${records.size}笔",
                    style = MaterialTheme.typography.bodySmall,
                    color = accent,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    listOf("按金额", "按时间").forEachIndexed { index, label ->
                        val selected = sortMode == index
                        Surface(
                            onClick = { sortMode = index },
                            color = if (selected) {
                                accent.copy(alpha = 0.15f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) {
                                    accent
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
                            sorted.forEachIndexed { index, gift ->
                                ListRow(
                                    title = formatDay(gift.date),
                                    subtitle = listOfNotNull(
                                        timeOfDay(gift.date),
                                        gift.occasion.takeIf { it.isNotBlank() },
                                        gift.gift.takeIf { it.isNotBlank() },
                                        gift.note.takeIf { it.isNotBlank() },
                                    ).joinToString("  |  "),
                                    subtitleStyle = MaterialTheme.typography.bodySmall
                                        .copy(fontSize = 12.sp),
                                    subtitleColor = Color(0xFF9CA3AF),
                                    showDivider = index != sorted.lastIndex,
                                    onClick = { onEdit(gift) },
                                    trailing = {
                                        Text(
                                            text = (if (direction == "送出") "-" else "+") +
                                                money(gift.amount),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = accent,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SocialEditDialog(
    initial: SocialGift?,
    onDismiss: () -> Unit,
    onSave: (SocialGift) -> Unit,
    onDelete: (() -> Unit)? = null,
    continueAdding: Boolean? = null,
    onContinueAddingChange: ((Boolean) -> Unit)? = null,
) {
    var date by remember { mutableStateOf(initial?.date ?: System.currentTimeMillis()) }
    var person by remember { mutableStateOf(initial?.person ?: "") }
    var direction by remember { mutableStateOf(initial?.direction ?: "送出") }
    var amount by remember { mutableStateOf(initial?.amount?.let { money(it) } ?: "") }
    var occasion by remember { mutableStateOf(initial?.occasion ?: "") }
    var gift by remember { mutableStateOf(initial?.gift ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    FormDialogFrame(
        title = if (initial == null) "记一笔人情" else "编辑人情",
        onDismiss = onDismiss,
        onSave = {
            // 之前这里直接 return，用户只看到"点了没反应"，现在把原因写在弹窗里
            if (person.isBlank()) {
                error = "请填写「对方」"
                return@FormDialogFrame
            }
            if (occasion.isBlank()) {
                error = "请填写「事由」，比如 婚礼 / 生日 / 乔迁"
                return@FormDialogFrame
            }
            error = null
            onSave(
                (initial ?: SocialGift(date = date)).copy(
                    date = date,
                    person = person.trim(),
                    direction = direction,
                    amount = round2(amount.toDoubleOrNull()) ?: 0.0,
                    occasion = occasion.trim(),
                    gift = gift.trim(),
                    note = note.trim(),
                )
            )
        },
        onDelete = onDelete,
        continueAdding = continueAdding,
        onContinueAddingChange = onContinueAddingChange,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SOCIAL_DIRECTIONS.forEach { value ->
                    val selected = value == direction
                    Surface(
                        onClick = { direction = value },
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.clickable { showDatePicker = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(date)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        FormTextField("对方", person, { person = it }, placeholder = "姓名/称呼")
        Spacer(Modifier.height(8.dp))
        FormTextField("金额（元）", amount, {
            amount = filterDecimal2(it)
        }, number = true)
        Spacer(Modifier.height(8.dp))
        FormTextField("事由", occasion, { occasion = it }, placeholder = "必填，如 婚礼 / 乔迁")
        Spacer(Modifier.height(8.dp))
        FormTextField("礼物", gift, { gift = it }, placeholder = "可不填，如 红包 500")
        Spacer(Modifier.height(8.dp))
        FormTextField("备注", note, { note = it }, placeholder = "可不填")

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = datePickerInitialMillis(date),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = localDayFromPicker(it) }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}
