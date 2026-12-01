package com.fengfeng.notebook.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fengfeng.notebook.data.ai.VoiceDraft
import com.fengfeng.notebook.data.ai.toEntity
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.LedgerEntry
import com.fengfeng.notebook.data.db.OptionItem
import com.fengfeng.notebook.data.db.OptionKind
import com.fengfeng.notebook.data.db.OptionRepository
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.sync.SyncEngine
import com.fengfeng.notebook.ui.common.BigNumber
import com.fengfeng.notebook.ui.common.categoryIcon
import com.fengfeng.notebook.ui.common.EmptyState
import com.fengfeng.notebook.ui.common.FormDateRow
import com.fengfeng.notebook.ui.common.GroupCard
import com.fengfeng.notebook.ui.common.GroupHeader
import com.fengfeng.notebook.ui.common.ListRow
import com.fengfeng.notebook.ui.common.PrimaryActionBar
import com.fengfeng.notebook.ui.common.FormDeleteConfirmDialog
import com.fengfeng.notebook.ui.common.FormSearchSelect
import com.fengfeng.notebook.ui.common.FormDialogFrame
import com.fengfeng.notebook.ui.common.FormTextField
import com.fengfeng.notebook.ui.common.RecordCard
import com.fengfeng.notebook.ui.common.RowDivider
import com.fengfeng.notebook.ui.common.StatCard
import com.fengfeng.notebook.ui.common.formatDay
import com.fengfeng.notebook.ui.common.groupByDayDesc
import com.fengfeng.notebook.ui.common.filterDecimal2
import com.fengfeng.notebook.ui.common.formatMonth
import com.fengfeng.notebook.ui.common.money
import com.fengfeng.notebook.ui.common.round2
import com.fengfeng.notebook.ui.common.startOfDay
import com.fengfeng.notebook.ui.common.startOfMonth
import com.fengfeng.notebook.ui.theme.AmountExpense
import com.fengfeng.notebook.ui.theme.AmountNeutral
import com.fengfeng.notebook.ui.theme.HeaderGreen
import androidx.compose.ui.graphics.toArgb
import com.fengfeng.notebook.ui.theme.AmountIncome
import com.fengfeng.notebook.ui.voice.VoiceDraftViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

val LEDGER_PAYMENTS = listOf("微信", "支付宝", "抖音", "云闪付", "银行卡", "现金", "其他")
val LEDGER_DIRECTIONS = LEDGER_DIRECTION_VALUES

@HiltViewModel
class LedgerViewModel @Inject constructor(
    private val dao: LedgerDao,
    private val options: OptionRepository,
    private val syncer: SyncEngine,
) : ViewModel() {

    init {
        viewModelScope.launch { options.ensureSeeded() }
    }

    val items = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categories = options.observe(OptionKind.LEDGER_CATEGORY)
        .map { list -> list.map(OptionItem::name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 分类管理页需要完整信息（含归属） */
    val categoryItems = options.observe(OptionKind.LEDGER_CATEGORY)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun save(entry: LedgerEntry, isNew: Boolean) {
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
        }
    }

    fun remove(entry: LedgerEntry, deleteRemote: Boolean) {
        viewModelScope.launch {
            if (entry.remoteId == null) {
                // 从没同步过，直接物理删除，不留墓碑
                dao.deleteById(entry.id)
            } else {
                dao.markDeleted(entry.id, deleteRemote = deleteRemote)
            }
            _message.value = if (deleteRemote) "已删除（含云端）" else "已删除（仅本地）"
            syncer.syncSoon()
        }
    }

    /** 输入即新增分类：先落本地，再触发同步把它推到云端选项表 */
    fun addCategory(name: String) {
        addCategory(name, null)
    }

    fun addCategory(name: String, usage: String?, iconKey: String = "") {
        viewModelScope.launch {
            options.add(OptionKind.LEDGER_CATEGORY, name, usage, iconKey)
            syncer.syncSoon()
        }
    }

    /** 分类管理页：改名 / 改归属 */
    fun renameCategory(
        item: OptionItem,
        newName: String,
        usage: String?,
        iconKey: String? = null,
    ) {
        viewModelScope.launch {
            options.rename(item, newName, usage, iconKey)
            syncer.syncSoon()
        }
    }

    /** 删除分类：历史记录归到「其他」分类 */
    fun deleteCategory(item: OptionItem) {
        viewModelScope.launch {
            if (item.name != "其他") {
                dao.replaceCategory(item.name, "其他")
            }
            options.disable(item)
            syncer.syncSoon()
        }
    }

    /** 拖拽排序 */
    fun reorderCategories(items: List<OptionItem>) {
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
fun LedgerScreen(
    viewModel: LedgerViewModel = hiltViewModel(),
    onStatusBarColor: (Int) -> Unit = {},
) {
    val items by viewModel.items.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val categoryItems by viewModel.categoryItems.collectAsState()
    val message by viewModel.message.collectAsState()

    var editing by remember { mutableStateOf<LedgerEntry?>(null) }
    var deleting by remember { mutableStateOf<LedgerEntry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var keepAdding by remember { mutableStateOf(false) }
    var voiceDraft by remember { mutableStateOf<LedgerEntry?>(null) }
    val draftViewModel: VoiceDraftViewModel = hiltViewModel()
    val voiceDraftState by draftViewModel.draft.collectAsState()
    LaunchedEffect(voiceDraftState) {
        val draft = voiceDraftState
        if (draft is VoiceDraft.Ledger) {
            voiceDraft = draft.entry.toEntity()
            creating = true
            draftViewModel.consume()
        }
    }
    var formKey by remember { mutableStateOf(0) }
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
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val monthItems = items.filter {
        matchesDateFilter(it.date, monthStart, customStart, customEnd)
    }
    val visibleItems = monthItems.filter { categoryFilter == null || it.category == categoryFilter }
    val statsLabel = dateFilterLabel(monthStart, customStart, customEnd)
    val expense = monthItems.filter { it.direction == "支出" }.sumOf { it.amount }
    val income = monthItems.filter { it.direction == "收入" }.sumOf { it.amount }

    var tab by remember { mutableIntStateOf(0) }
    var statsMode by remember { mutableIntStateOf(0) }
    var statsCategory by remember { mutableStateOf<String?>(null) }
    var showAllRanking by remember { mutableStateOf(false) }
    var statsExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // 统计切到「入账」时，整页强调色切成琥珀色
    val incomeTint = tab == 1 && statsMode == 1
    val headerColor = if (incomeTint) Color(0xFFD59A22) else HeaderGreen
    val accentColor = if (incomeTint) AmountIncome else MaterialTheme.colorScheme.primary

    LaunchedEffect(incomeTint) {
        onStatusBarColor(
            if (incomeTint) Color(0xFFD59A22).toArgb() else HeaderGreen.toArgb()
        )
    }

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
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                item(key = "header") {
                    LedgerHeader(
                        monthLabel = dateFilterHeaderLabel(monthStart, customStart, customEnd),
                        categoryLabel = categoryFilter ?: "全部类型",
                        expense = expense,
                        income = income,
                        tab = tab,
                        onTabChange = { tab = it },
                        onMonthClick = { showMonthPicker = true },
                        onCategoryClick = { showCategoryPicker = true },
                        headerColor = headerColor,
                        showCategoryFilter = tab == 0,
                    )
                }

                if (tab == 1) {
                    statsItems(
                        items = visibleItems,
                        mode = statsMode,
                        onModeChange = { statsMode = it },
                        monthLabel = statsLabel,
                        onOpenCategory = { statsCategory = it },
                        onOpenAllRanking = { showAllRanking = true },
                        expanded = statsExpanded,
                        onToggleExpanded = { statsExpanded = it },
                        onEdit = { editing = it },
                    )
                } else {

            if (visibleItems.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Inbox,
                        title = "还没有记账",
                        description = "点下方「记一笔账」开始记录",
                    )
                }
            }

            // 按日期分组：组头 13 号灰字，组内白色圆角卡片 + 分隔线
            val grouped = groupByDayDesc(visibleItems) { it.date }
            grouped.forEach { (date, dayItems) ->
                item(key = "g$date") {
                    GroupCard(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        DayHeader(
                            date = date,
                            out = dayItems.filter { it.direction == "支出" }.sumOf { it.amount },
                            income = dayItems.filter { it.direction == "收入" }.sumOf { it.amount },
                        )
                        RowDivider(startPadding = 0)
                        dayItems.forEachIndexed { index, entry ->
                            val (amountColor, sign) = when (entry.direction) {
                                "收入" -> AmountIncome to "+"
                                "不计入" -> AmountNeutral to ""
                                else -> AmountExpense to "-"
                            }
                            ListRow(
                                title = entry.category,
                                categoryName = entry.category,
                                categoryUsage = entry.direction,
                                // 上行大类，下行「时间 | 明细」
                                subtitle = listOfNotNull(
                                    timeOfDay(entry.date),
                                    entry.detail.takeIf { it.isNotBlank() },
                                ).joinToString("  |  "),
                                subtitleStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                subtitleColor = Color(0xFF9CA3AF),
                                showDivider = index != dayItems.lastIndex,
                                onClick = { editing = entry },
                                trailing = {
                                    Text(
                                        text = sign + money(entry.amount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = amountColor,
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
                text = "记一笔账",
                scrollAlpha = if (listState.isScrollInProgress) 0.35f else 1f,
                tint = accentColor,
                onClick = { creating = true },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp),
            )
        }
    }

    statsCategory?.let { name ->
        val direction = if (statsMode == 0) "支出" else "入账"
        val entries = visibleItems.filter {
            it.category == name && it.direction == if (statsMode == 0) "支出" else "收入"
        }
        LedgerRankingScreen(
            title = "$statsLabel$name\u5171$direction",
            total = entries.sumOf { it.amount },
            entries = entries,
            accent = if (statsMode == 0) AmountExpense else AmountIncome,
            onDismiss = { statsCategory = null },
            onEdit = {
                statsCategory = null
                editing = it
            },
        )
    }

    if (showAllRanking) {
        val direction = if (statsMode == 0) "支出" else "入账"
        val entries = visibleItems.filter {
            it.direction == if (statsMode == 0) "支出" else "收入"
        }
        LedgerRankingScreen(
            title = "$statsLabel\u5171$direction",
            total = entries.sumOf { it.amount },
            entries = entries,
            accent = if (statsMode == 0) AmountExpense else AmountIncome,
            onDismiss = { showAllRanking = false },
            onEdit = {
                showAllRanking = false
                editing = it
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

    if (showCategoryPicker) {
        CategoryPickerSheet(
            categories = categories,
            selected = categoryFilter,
            onDismiss = { showCategoryPicker = false },
            onPick = { categoryFilter = it },
        )
    }

    if (creating) {
        key(formKey) {
            LedgerEntrySheet(
                categories = categories,
                categoryItems = categoryItems,
                initial = voiceDraft,
                onAddCategory = { name, usage, icon -> viewModel.addCategory(name, usage, icon) },
                onRenameCategory = { item, newName, icon ->
                    viewModel.renameCategory(item, newName, null, icon)
                },
                onDeleteCategory = viewModel::deleteCategory,
                onReorderCategories = viewModel::reorderCategories,
                onDismiss = { creating = false; voiceDraft = null },
                onSave = { entry, keep ->
                    viewModel.save(entry, isNew = true)
                    voiceDraft = null
                    if (keep) formKey++ else creating = false
                },
            )
        }
    }

    editing?.let { record ->
        LedgerEntrySheet(
            categories = categories,
            categoryItems = categoryItems,
            initial = record,
            onAddCategory = { name, usage, icon -> viewModel.addCategory(name, usage, icon) },
            onRenameCategory = { item, newName, icon ->
                viewModel.renameCategory(item, newName, null, icon)
            },
            onDeleteCategory = viewModel::deleteCategory,
            onReorderCategories = viewModel::reorderCategories,
            onDelete = {
                editing = null
                deleting = record
            },
            onDismiss = { editing = null },
            onSave = { entry, _ ->
                viewModel.save(entry, isNew = false)
                editing = null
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
}

@Composable
private fun LedgerEditDialog(
    initial: LedgerEntry?,
    categories: List<String>,
    onAddCategory: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (LedgerEntry) -> Unit,
    onDelete: (() -> Unit)? = null,
    continueAdding: Boolean? = null,
    onContinueAddingChange: ((Boolean) -> Unit)? = null,
) {
    var date by remember { mutableStateOf(initial?.date ?: System.currentTimeMillis()) }
    var direction by remember { mutableStateOf(initial?.direction ?: "支出") }
    var amount by remember { mutableStateOf(initial?.amount?.let { money(it) } ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: categories.firstOrNull() ?: "餐饮") }
    var detail by remember { mutableStateOf(initial?.detail ?: "") }
    var payment by remember { mutableStateOf(initial?.payment ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }

    FormDialogFrame(
        title = if (initial == null) "记一笔" else "编辑记录",
        onDismiss = onDismiss,
        onSave = {
            val value = round2(amount.toDoubleOrNull())
            if (value == null || detail.isBlank()) return@FormDialogFrame
            onSave(
                (initial ?: LedgerEntry(date = date)).copy(
                    date = date,
                    direction = direction,
                    amount = value,
                    category = category,
                    detail = detail.trim(),
                    payment = payment,
                    note = note.trim(),
                )
            )
        },
        onDelete = onDelete,
        continueAdding = continueAdding,
        onContinueAddingChange = onContinueAddingChange,
    ) {
        FormDateRow("日期", date, { date = it })
        FormSearchSelect("收支", LEDGER_DIRECTIONS, direction, { direction = it })
        FormTextField(
            label = "金额（元）",
            value = amount,
            number = true,
            onValueChange = { amount = filterDecimal2(it) },
        )
        Spacer(Modifier.height(8.dp))
        FormTextField("明细", detail, { detail = it }, placeholder = "必填，买了什么")
        Spacer(Modifier.height(8.dp))
        FormSearchSelect(
            label = "分类",
            options = categories,
            selected = category,
            onSelect = { category = it },
            allowAdd = true,
            onAdd = onAddCategory,
        )
        Spacer(Modifier.height(8.dp))
        FormSearchSelect(
            label = "支付方式（可不填）",
            options = LEDGER_PAYMENTS,
            selected = payment,
            onSelect = { payment = it },
            allowClear = true,
        )
        Spacer(Modifier.height(8.dp))
        FormTextField("备注", note, { note = it }, placeholder = "可不填")
    }
}
