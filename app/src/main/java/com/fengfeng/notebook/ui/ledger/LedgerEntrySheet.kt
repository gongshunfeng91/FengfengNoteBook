package com.fengfeng.notebook.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.util.Log
import com.fengfeng.notebook.data.ai.VoiceOptionResolver
import com.fengfeng.notebook.data.db.LedgerEntry
import com.fengfeng.notebook.data.db.OptionItem
import com.fengfeng.notebook.data.db.OptionSeeds
import com.fengfeng.notebook.ui.common.USAGE_BOTH
import com.fengfeng.notebook.ui.common.USAGE_EXPENSE
import com.fengfeng.notebook.ui.common.USAGE_INCOME
import com.fengfeng.notebook.ui.common.CategoryIcon
import com.fengfeng.notebook.ui.common.categoryIcon
import com.fengfeng.notebook.ui.common.categoryUsage
import com.fengfeng.notebook.ui.common.FormSearchSelect
import com.fengfeng.notebook.ui.common.PaymentLogo
import com.fengfeng.notebook.ui.common.PrimaryActionBar
import com.fengfeng.notebook.ui.common.paymentColor
import com.fengfeng.notebook.ui.common.paymentIcon
import com.fengfeng.notebook.ui.common.filterDecimal2
import com.fengfeng.notebook.ui.common.round2
import com.fengfeng.notebook.ui.common.datePickerInitialMillis
import com.fengfeng.notebook.ui.common.localDayFromPicker
import com.fengfeng.notebook.ui.common.startOfDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 方向选项：值保持与飞书单选一致，界面文案单独映射 */
val LEDGER_DIRECTION_VALUES = listOf("支出", "收入", "不计入")

private fun directionLabel(value: String): String = when (value) {
    "收入" -> "入账"
    "不计入" -> "不计入收支"
    else -> "支出"
}

/**
 * 添加记录：按参考图做的全屏输入页。
 *
 * 结构：关闭 → 方向分段 + 日期 → 金额 → 分类网格 → 备注 → 数字键盘（确定键跨行）。
 * 金额不用系统键盘，避免输入法遮挡；只有备注会弹输入法。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerEntrySheet(
    categories: List<String>,
    categoryItems: List<OptionItem>,
    onAddCategory: (String, String, String) -> Unit,
    onRenameCategory: (OptionItem, String, String) -> Unit,
    onDeleteCategory: (OptionItem) -> Unit,
    onReorderCategories: (List<OptionItem>) -> Unit,
    initial: LedgerEntry? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (LedgerEntry, keepAdding: Boolean) -> Unit,
) {
    // 不允许下滑关闭：下滑手势留给表单滚动，关闭只能点左上角 ✕
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden },
    )

    var direction by remember { mutableStateOf(initial?.direction ?: "支出") }
    var amount by remember {
        mutableStateOf(
            initial?.amount?.let { value ->
                if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
            } ?: ""
        )
    }
    fun firstCategoryFor(dir: String): String {
        val targetUsage = when (dir) {
            "支出" -> USAGE_EXPENSE
            "收入" -> USAGE_INCOME
            else -> USAGE_BOTH
        }
        return categoryItems
            .firstOrNull { OptionSeeds.normalizeUsage(it.usageType) == targetUsage }
            ?.name
            .orEmpty()
    }

    var category by remember { mutableStateOf(initial?.category.orEmpty()) }
    var draftCategoryApplied by remember { mutableStateOf(false) }
    var date by remember {
        mutableStateOf(initial?.date ?: System.currentTimeMillis())
    }
    var detail by remember { mutableStateOf(initial?.detail ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var payment by remember { mutableStateOf(initial?.payment ?: "") }
    var noteEditing by remember { mutableStateOf(false) }
    var showPaymentPicker by remember { mutableStateOf(false) }
    var keepAdding by remember { mutableStateOf(false) }
    var showManage by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var newCategory by remember { mutableStateOf<String?>(null) }
    var newCategoryName by remember { mutableStateOf("") }

    val usage = when (direction) {
        "支出" -> USAGE_EXPENSE
        "收入" -> USAGE_INCOME
        else -> USAGE_BOTH
    }
    val visibleCategories = remember(categoryItems, usage) {
        categoryItems
            .filter { OptionSeeds.normalizeUsage(it.usageType) == usage }
            .ifEmpty {
                categoryItems.filter { it.name in categories }
            }
    }

    LaunchedEffect(categoryItems, direction) {
        if (!draftCategoryApplied && categoryItems.isNotEmpty()) {
            val visibleNames = categoryItems
                .filter { OptionSeeds.normalizeUsage(it.usageType) == usage }
                .map { it.name }
            category = VoiceOptionResolver.resolve(initial?.category, visibleNames) {
                firstCategoryFor(direction)
            }
            Log.d(
                "VoiceDraft",
                "ledger resolve initial=${initial?.category} visible=$visibleNames result=$category",
            )
            draftCategoryApplied = true
        }
    }

    val valid = (amount.toDoubleOrNull() ?: 0.0) > 0 && category.isNotBlank()

    fun appendKey(key: String) {
        amount = filterDecimal2(amount + key)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.96f)
                .imePadding(),
        ) {
            // 整个表单可上下滚动，只有底部「添加」固定
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
            Text(
                text = if (initial == null) "记一笔" else "编辑记录",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))

            // 方向分段 + 日期
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LEDGER_DIRECTION_VALUES.forEach { value ->
                        val selected = value == direction
                        Surface(
                            onClick = {
                                direction = value
                                val nextUsage = when (value) {
                                    "支出" -> USAGE_EXPENSE
                                    "收入" -> USAGE_INCOME
                                    else -> USAGE_BOTH
                                }
                                val stillAvailable = categoryItems.any {
                                    it.name == category &&
                                        OptionSeeds.normalizeUsage(it.usageType) == nextUsage
                                }
                                if (!stillAvailable) category = firstCategoryFor(value)
                                draftCategoryApplied = true
                            },
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = directionLabel(value),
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

            // 金额：用系统输入法（数字键盘），不再自绘键盘
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("¥", fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = amount,
                    onValueChange = { amount = filterDecimal2(it) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 32.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (amount.isEmpty()) {
                            Text(
                                text = "0.00",
                                fontSize = 32.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            )
                        }
                        inner()
                    },
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // 分类：两行、连续横向滚动（不吸附）
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // 两行网格：最后一格固定给「分类管理」
                val columns = visibleCategories.chunked(2).toMutableList()
                if (columns.isEmpty() || columns.last().size == 2) {
                    columns.add(emptyList())
                }
                items(columns) { columnItems ->
                    Column(
                        modifier = Modifier.width(56.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CategoryCell(
                            name = columnItems.firstOrNull()?.name.orEmpty(),
                            selected = columnItems.firstOrNull()?.name == category,
                            usage = columnItems.firstOrNull()?.usageType.orEmpty(),
                            placeholder = columnItems.isEmpty(),
                            onClick = {
                                category = columnItems.first().name
                                draftCategoryApplied = true
                            },
                        )
                        if (columnItems.size >= 2) {
                            CategoryCell(
                                name = columnItems[1].name,
                                selected = columnItems[1].name == category,
                                usage = columnItems[1].usageType,
                                onClick = {
                                    category = columnItems[1].name
                                    draftCategoryApplied = true
                                },
                            )
                        } else {
                            ManageCell { showManage = true }
                        }
                    }
                }
            }

            // 其余字段：明细 → 支付方式 → 备注
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                // 明细：非必填
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it },
                    placeholder = { Text("明细（可不填）", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )

                Spacer(Modifier.height(10.dp))

                // 支付方式：直接平铺展示，不收起
                Text(
                    text = "支付方式",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(LEDGER_PAYMENTS) { name ->
                        val active = name == payment
                        Column(
                            modifier = Modifier
                                .width(58.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { payment = if (active) "" else name },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(
                                        color = if (active) {
                                            paymentColor(name)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                PaymentLogo(
                                    name = name,
                                    tint = if (active) Color.White else paymentColor(name),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = name,
                                fontSize = 11.sp,
                                maxLines = 1,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 备注：直接展示输入框
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("备注（可不填）", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                )

                // 只有新增才显示「继续添加」
                if (initial == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = keepAdding,
                            onCheckedChange = { keepAdding = it },
                        )
                        Text(
                            text = "提交后继续添加记录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 编辑时提供删除入口
                if (initial != null && onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text("删除这条记录", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val value = round2(amount.toDoubleOrNull()) ?: return@Button
                        if (!valid) return@Button
                        val base = initial ?: LedgerEntry(date = date)
                        onSave(
                            base.copy(
                                date = date,
                                direction = direction,
                                amount = value,
                                category = category,
                                payment = payment,
                                detail = detail.trim(),
                                note = note.trim(),
                            ),
                            keepAdding,
                        )
                    },
                    enabled = valid,
                ) { Text("保存") }
            }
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

    if (showManage) {
        CategoryManageSheet(
            items = categoryItems,
            onAdd = { name, usage, icon -> onAddCategory(name, usage, icon) },
            onRename = { item, newName, icon -> onRenameCategory(item, newName, icon) },
            onDelete = { item -> onDeleteCategory(item) },
            onReorder = { list -> onReorderCategories(list) },
            onDismiss = { showManage = false },
        )
    }

    if (showPaymentPicker) {
        PaymentPickerSheet(
            selected = payment,
            onDismiss = { showPaymentPicker = false },
            onPick = {
                payment = it
                showPaymentPicker = false
            },
        )
    }

    newCategory?.let {
        AlertDialog(
            onDismissRequest = { newCategory = null },
            title = { Text("新增分类") },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    singleLine = true,
                    placeholder = { Text("分类名称") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = newCategoryName.trim()
                    if (trimmed.isNotBlank()) {
                        onAddCategory(trimmed, usage, "")
                        category = trimmed
                    }
                    newCategory = null
                }) { Text("添加") }
            },
            dismissButton = {
                TextButton(onClick = { newCategory = null }) { Text("取消") }
            },
        )
    }
}

private const val ADD_CELL = "__add__"
private val CATEGORY_CELL_SIZE = 72.dp

@Composable
private fun CategoryCell(
    name: String,
    selected: Boolean,
    usage: String = "",
    placeholder: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .height(CATEGORY_CELL_SIZE)
            .then(
                if (placeholder) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                }
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!placeholder) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                CategoryIcon(
                    name = name,
                    selected = selected,
                    usage = OptionSeeds.normalizeUsage(usage),
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = name,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

/** 分类管理入口：··· + 「分类管理」 */
@Composable
private fun ManageCell(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .height(CATEGORY_CELL_SIZE)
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
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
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

/** 虚线圆圈 + 加号：新增分类 */
@Composable
private fun AddCategoryCell(onClick: () -> Unit) {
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
                .drawBehind {
                    drawCircle(
                        color = Color(0xFFC9CDD4),
                        radius = size.minDimension / 2 - 0.5.dp.toPx(),
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)),
                        ),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = "新增分类",
                modifier = Modifier.size(20.dp),
                tint = Color(0xFF9CA3AF),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(text = "添加", fontSize = 11.sp, color = Color(0xFF9CA3AF))
    }
}

/** 支付方式选择：横向滑动，图标 + 名称 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentPickerSheet(
    selected: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
            Text(
                text = "选择支付方式",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(LEDGER_PAYMENTS) { name ->
                    val active = name == selected
                    Column(
                        modifier = Modifier.clickable { onPick(name) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = paymentIcon(name),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = if (active) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = name,
                            fontSize = 12.sp,
                            color = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            TextButton(
                onClick = { onPick("") },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text("不填支付方式")
            }
        }
    }
}

/** 数字键盘：1-9、⌫、0、.，右侧「确定」跨 3 行 */
@Composable
private fun NumberPad(
    onDigit: (String) -> Unit,
    onDot: () -> Unit,
    onBackspace: () -> Unit,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(236.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            modifier = Modifier.weight(3f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("1", "2", "3").forEach { key ->
                    PadKey(text = key, modifier = Modifier.weight(1f)) { onDigit(key) }
                }
                PadKey(
                    text = "",
                    modifier = Modifier.weight(1f),
                    content = {
                        Icon(
                            imageVector = Icons.Outlined.Backspace,
                            contentDescription = "退格",
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = onBackspace,
                )
            }

            listOf(listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { rowKeys ->
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowKeys.forEach { key ->
                        PadKey(text = key, modifier = Modifier.weight(1f)) { onDigit(key) }
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PadKey(text = "0", modifier = Modifier.weight(2f)) { onDigit("0") }
                PadKey(text = ".", modifier = Modifier.weight(1f), onClick = onDot)
                Spacer(Modifier.weight(1f))
            }
        }

        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text("添加", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PadKey(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (content != null) {
                content()
            } else {
                Text(
                    text = text,
                    fontSize = 22.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
