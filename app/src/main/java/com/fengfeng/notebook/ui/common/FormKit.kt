package com.fengfeng.notebook.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 次要按钮的统一描边。
 *
 * 主题里的 outline（#EDEFF2）在白底上几乎看不见，所以按钮单独用深一档的灰。
 */
@Composable
fun appOutlinedButtonBorder(enabled: Boolean = true): BorderStroke = BorderStroke(
    width = 1.dp,
    color = if (enabled) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    },
)

/** 表单里的一行普通文本输入 */
@Composable
fun FormTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    number: Boolean = false,
    placeholder: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = if (number) {
            KeyboardOptions(keyboardType = KeyboardType.Decimal)
        } else {
            KeyboardOptions.Default
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/** 日期选择行：点一下弹日历 */
/** 日期输入：与 FormTextField 同款输入框，点整行或日历图标弹日期选择 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormDateField(
    label: String,
    value: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = formatDay(value),
        onValueChange = {},
        label = { Text(label) },
        readOnly = true,
        singleLine = true,
        trailingIcon = {
            IconButton(onClick = { showPicker = true }) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = "选择日期",
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .clickable { showPicker = true },
    )

    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = datePickerInitialMillis(value),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(withCurrentTimeOfDay(localDayFromPicker(it))) }
                    showPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormDateRow(
    label: String,
    value: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { showPicker = true }) { Text(formatDay(value)) }
    }

    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = datePickerInitialMillis(value),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(withCurrentTimeOfDay(localDayFromPicker(it))) }
                    showPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

/**
 * 单选字段：可搜索的下拉。
 *
 * - 点开后有搜索框，选项多（比如 48 个记账分类）也能快速定位
 * - `allowAdd = true` 时，输入一个不存在的名字会出现「＋ 新增」，交给调用方落库
 * - `allowClear = true` 时提供「清除选择」（用于非必填字段）
 */
@Composable
fun FormSearchSelect(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    allowAdd: Boolean = false,
    onAdd: ((String) -> Unit)? = null,
    allowClear: Boolean = false,
    placeholder: String = "未选择",
) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val filtered = remember(options, query) {
        if (query.isBlank()) options else options.filter { it.contains(query.trim(), true) }
    }
    val canAdd = allowAdd && query.isNotBlank() &&
        options.none { it.equals(query.trim(), ignoreCase = true) }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))

        OutlinedButton(
            onClick = {
                query = ""
                expanded = true
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = selected.ifBlank { placeholder },
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text("▾", style = MaterialTheme.typography.labelSmall)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(280.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(if (allowAdd) "搜索或输入新项" else "搜索") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )

            // 注意：DropdownMenu 会用 intrinsic measurement 测内容，
            // 里面不能放 LazyColumn（SubcomposeLayout 不支持内在测量，会直接崩）。
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (filtered.isEmpty()) {
                    Text(
                        text = "没有匹配项",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }

                filtered.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                        trailingIcon = if (option == selected) {
                            { Text("✓") }
                        } else {
                            null
                        },
                    )
                }

                if (canAdd) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "＋ 新增「${query.trim()}」",
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {
                            val name = query.trim()
                            onAdd?.invoke(name)
                            onSelect(name)
                            expanded = false
                        },
                    )
                }

                if (allowClear && selected.isNotBlank()) {
                    DropdownMenuItem(
                        text = {
                            Text("清除选择", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        onClick = {
                            onSelect("")
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

/**
 * 删除确认框：可选择是否连云端一起删。
 *
 * 默认不勾选（只删本地）。没同步过的记录不显示这个选项——本来就没上云。
 */
@Composable
fun FormDeleteConfirmDialog(
    syncedToCloud: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (deleteRemote: Boolean) -> Unit,
    title: String = "删除这条记录？",
) {
    var deleteRemote by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (syncedToCloud) {
                        "这条记录已同步到飞书多维表格，可以选择是否一起删掉云端那条。"
                    } else {
                        "这条记录还没同步到云端，删除只影响本机。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = syncedToCloud && deleteRemote,
                        onCheckedChange = { deleteRemote = it },
                        enabled = syncedToCloud,
                    )
                    Text(
                        text = "同时删除云端记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (syncedToCloud) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Text(
                    text = "不勾选时只删本地，飞书里这条仍然保留。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 48.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(syncedToCloud && deleteRemote) }) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/**
 * 表单容器：底部弹层（BottomSheet）。
 *
 * 用 BottomSheet 而不是 AlertDialog 的原因：字段多时 AlertDialog 高度固定，
 * 键盘一弹就把输入框和「保存」挡住；BottomSheet 可以整体上滑 + 内部滚动 + imePadding。
 *
 * @param continueAdding 传 null 不显示「提交后继续添加」；传状态则显示并回传
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormDialogFrame(
    title: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
    saveText: String = "保存",
    continueAdding: Boolean? = null,
    onContinueAddingChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // 不允许下滑关闭：关闭统一走左上角 ✕ 或右下角「取消」
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden },
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))

            content()

            if (onDelete != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDelete) {
                    Text("删除这条记录", color = MaterialTheme.colorScheme.error)
                }
            }

            if (continueAdding != null && onContinueAddingChange != null) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = continueAdding,
                        onCheckedChange = onContinueAddingChange,
                    )
                    Text("提交后继续添加记录", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onSave) { Text(saveText) }
            }
        }
    }
}

/** 列表页顶部的小标题 */
@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

/** 空列表占位 */
@Composable
fun EmptyHint(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 键值行 */
@Composable
fun KvRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
        )
    }
}
