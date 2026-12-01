package com.fengfeng.notebook.ui.exercise

import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.fengfeng.notebook.data.db.OptionItem
import com.fengfeng.notebook.ui.common.SPORT_ICON_NAMES
import com.fengfeng.notebook.ui.common.SportIcon
import com.fengfeng.notebook.ui.theme.HeaderGreen

/** 运动类型管理：与记账分类管理保持同一套交互 */
@Composable
fun ExerciseTypeManageSheet(
    items: List<OptionItem>,
    onDismiss: () -> Unit,
    onAdd: (name: String, iconKey: String) -> Unit,
    onRename: (item: OptionItem, name: String, iconKey: String) -> Unit,
    onDelete: (OptionItem) -> Unit,
    onReorder: (List<OptionItem>) -> Unit,
) {
    var reorderMode by remember { mutableIntStateOf(0) }
    var actionItem by remember { mutableStateOf<OptionItem?>(null) }
    var deleteItem by remember { mutableStateOf<OptionItem?>(null) }
    var editItem by remember { mutableStateOf<OptionItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var chosenIcon by remember { mutableStateOf("") }
    var pickingIcon by remember { mutableStateOf(false) }

    val view = LocalView.current
    LaunchedEffect(Unit) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        window.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        window.setFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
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
                        text = "运动类型管理",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "轻触分类可删除或修改",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        textAlign = TextAlign.Center,
                    )
                    val columns = if (reorderMode == 1) 3 else 4
                    val cells = items.map { TypeCell.Item(it) } +
                        (if (reorderMode == 0) listOf(TypeCell.Add) else emptyList()) +
                        TypeCell.Reorder

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                            items(cells) { cell ->
                                when (cell) {
                                    is TypeCell.Item -> {
                                        val index = items.indexOfFirst { it.id == cell.value.id }
                                        TypeTile(
                                            name = cell.value.name,
                                            iconKey = cell.value.iconKey,
                                            reorderMode = reorderMode == 1,
                                            canUp = index > 0,
                                            canDown = index >= 0 && index < items.lastIndex,
                                            onMoveUp = {
                                                val list = items.toMutableList()
                                                if (index > 0) {
                                                    list.add(index - 1, list.removeAt(index))
                                                    onReorder(list)
                                                }
                                            },
                                            onMoveDown = {
                                                val list = items.toMutableList()
                                                if (index >= 0 && index < items.lastIndex) {
                                                    list.add(index + 1, list.removeAt(index))
                                                    onReorder(list)
                                                }
                                            },
                                            onClick = { actionItem = cell.value },
                                        )
                                    }

                                    TypeCell.Add -> TypeActionTile(
                                        icon = Icons.Outlined.Add,
                                        label = "添加",
                                        active = false,
                                    ) {
                                        input = ""
                                        chosenIcon = ""
                                        adding = true
                                    }

                                    TypeCell.Reorder -> TypeActionTile(
                                        icon = Icons.Outlined.SwapVert,
                                        label = if (reorderMode == 1) "完成" else "调整顺序",
                                        active = reorderMode == 1,
                                    ) { reorderMode = if (reorderMode == 1) 0 else 1 }
                                }
                            }
                        }
                }

                actionItem?.let { item ->
                    AlertDialog(
                        onDismissRequest = { actionItem = null },
                        title = { Text(item.name) },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                ExercisePanelRow(
                                    text = "删除",
                                    color = MaterialTheme.colorScheme.error,
                                ) { actionItem = null; deleteItem = item }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                ExercisePanelRow(text = "修改") {
                                    actionItem = null
                                    input = item.name
                                    chosenIcon = item.iconKey.ifBlank { item.name }
                                    editItem = item
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                ExercisePanelRow(text = "取消") { actionItem = null }
                            }
                        },
                        confirmButton = {},
                    )
                }

                deleteItem?.let { item ->
                    AlertDialog(
                        onDismissRequest = { deleteItem = null },
                        title = { Text("删除类型") },
                        text = { Text("删除后，已有运动记录仍保留原类型名称") },
                        confirmButton = {
                            TextButton(onClick = {
                                onDelete(item)
                                deleteItem = null
                            }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { deleteItem = null }) { Text("取消") }
                        },
                    )
                }

                editItem?.let { item ->
                    AlertDialog(
                        onDismissRequest = { editItem = null },
                        title = { Text("修改运动类型") },
                        text = {
                            Column {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                IconPickRow(chosenIcon) { pickingIcon = true }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                if (input.isNotBlank()) {
                                    onRename(item, input.trim(), chosenIcon)
                                }
                                editItem = null
                            }) { Text("保存") }
                        },
                        dismissButton = {
                            TextButton(onClick = { editItem = null }) { Text("取消") }
                        },
                    )
                }

                if (adding) {
                    AlertDialog(
                        onDismissRequest = { adding = false },
                        title = { Text("新增运动类型") },
                        text = {
                            Column {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    singleLine = true,
                                    placeholder = { Text("类型名称") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                IconPickRow(chosenIcon) { pickingIcon = true }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val name = input.trim()
                                if (name.isNotBlank()) onAdd(name, chosenIcon)
                                adding = false
                            }) { Text("添加") }
                        },
                        dismissButton = {
                            TextButton(onClick = { adding = false }) { Text("取消") }
                        },
                    )
                }

                if (pickingIcon) {
                    AlertDialog(
                        onDismissRequest = { pickingIcon = false },
                        title = { Text("选择图标") },
                        text = {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(5),
                                modifier = Modifier.height(300.dp),
                            ) {
                                items(SPORT_ICON_NAMES) { key ->
                                    Column(
                                        modifier = Modifier
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                chosenIcon = key
                                                pickingIcon = false
                                            }
                                            .padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        SportIcon(
                                            name = key,
                                            selected = true,
                                            modifier = Modifier.size(32.dp),
                                        )
                                        Text(key, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                chosenIcon = ""
                                pickingIcon = false
                            }) { Text("清除") }
                        },
                        dismissButton = {
                            TextButton(onClick = { pickingIcon = false }) { Text("关闭") }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExercisePanelRow(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private sealed interface TypeCell {
    data class Item(val value: OptionItem) : TypeCell
    data object Add : TypeCell
    data object Reorder : TypeCell
}

@Composable
private fun TypeTile(
    name: String,
    iconKey: String,
    reorderMode: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SportIcon(
                name = name,
                selected = true,
                iconKey = iconKey,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = name,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (reorderMode) {
            Column {
                SmallMoveButton(Icons.Outlined.KeyboardArrowUp, canUp, onMoveUp)
                SmallMoveButton(Icons.Outlined.KeyboardArrowDown, canDown, onMoveDown)
            }
        }
    }
}

@Composable
private fun SmallMoveButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(24.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                Color(0xFFD5D8DE)
            },
        )
    }
}

@Composable
private fun TypeActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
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
        Box(
            modifier = Modifier
                .size(52.dp)
                .drawBehind {
                    if (active) {
                        drawCircle(color = Color(0xFF07C160).copy(alpha = 0.15f))
                    } else {
                        drawCircle(
                            color = Color(0xFFC9CDD4),
                            radius = size.minDimension / 2 - 0.5.dp.toPx(),
                            style = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)),
                            ),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color(0xFF9CA3AF)
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                Color(0xFF9CA3AF)
            },
        )
    }
}

@Composable
private fun IconPickRow(iconKey: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("图标", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(12.dp))
        SportIcon(
            name = iconKey.ifBlank { "其他" },
            selected = true,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = iconKey.ifBlank { "默认" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
