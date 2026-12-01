package com.fengfeng.notebook.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.grid.items
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import com.fengfeng.notebook.data.db.OptionItem
import com.fengfeng.notebook.data.db.OptionSeeds
import com.fengfeng.notebook.ui.common.CategoryIcon
import com.fengfeng.notebook.ui.common.categoryIcon
import kotlin.math.roundToInt

private val USAGES = listOf("支出", "入账", "不计入收支")
private val USAGE_LABELS = listOf("支出", "入账", "不计入分类")

private const val ADD_CELL = "__add__"

/**
 * 分类管理（全屏）。
 *
 * 长按拖动可排序；轻触分类从底部弹出「删除 / 修改 / 取消」；
 * 删除前再确认一次，历史记录会归到「其他」分类。
 */
@Composable
fun CategoryManageSheet(
    items: List<OptionItem>,
    onAdd: (name: String, usage: String, iconKey: String) -> Unit,
    onRename: (OptionItem, String, String) -> Unit,
    onDelete: (OptionItem) -> Unit,
    onReorder: (List<OptionItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var actionItem by remember { mutableStateOf<OptionItem?>(null) }
    var deleteItem by remember { mutableStateOf<OptionItem?>(null) }
    var editItem by remember { mutableStateOf<OptionItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var reorderMode by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var chosenIcon by remember { mutableStateOf("") }
    var pickingIcon by remember { mutableStateOf(false) }

    val usageOf = { item: OptionItem ->
        OptionSeeds.normalizeUsage(
            item.usageType.ifBlank { OptionSeeds.defaultUsage(item.name) }
        )
    }
    val shown = items.filter { usageOf(it) == USAGES[tab] && it.enabled }

    // 让 Dialog 窗口真正铺满屏幕（含状态栏/导航条区域）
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
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    // 顶栏：返回
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, top = 4.dp),
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronLeft,
                                contentDescription = "返回",
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = "分类管理",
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

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            USAGE_LABELS.forEachIndexed { index, label ->
                                val selected = tab == index
                                Surface(
                                    onClick = { tab = index },
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        CategoryGrid(
                            items = shown,
                            usage = USAGES[tab],
                            reorderMode = reorderMode,
                            onAdd = {
                                input = ""
                                chosenIcon = ""
                                adding = true
                            },
                            onToggleReorder = { reorderMode = !reorderMode },
                            onClick = { actionItem = it },
                            onMove = { from, to ->
                                val list = shown.toMutableList()
                                if (from in list.indices && to in list.indices) {
                                    list.add(to, list.removeAt(from))
                                    onReorder(list)
                                }
                            },
                        )

                        Spacer(Modifier.height(32.dp))
                    }
                }

                // 操作面板：全部改为屏幕中央弹窗，避开底部导航条
                actionItem?.let { item ->
                    AlertDialog(
                        onDismissRequest = { actionItem = null },
                        title = { Text(item.name) },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                PanelRow(
                                    text = "删除",
                                    color = MaterialTheme.colorScheme.error,
                                ) { actionItem = null; deleteItem = item }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                PanelRow(text = "修改") {
                                    actionItem = null
                                    input = item.name
                                    chosenIcon = item.iconKey.ifBlank { item.name }
                                    editItem = item
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                PanelRow(text = "取消") { actionItem = null }
                            }
                        },
                        confirmButton = {},
                    )
                }

                deleteItem?.let { item ->
                    AlertDialog(
                        onDismissRequest = { deleteItem = null },
                        title = { Text("删除分类") },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "删除后，「${item.name}」分类下的内容将归类为「其他」分类",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        },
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
                        title = { Text("修改分类") },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    singleLine = true,
                                    placeholder = { Text(item.name) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                IconPickRow(chosenIcon, USAGES[tab]) { pickingIcon = true }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                if (input.isNotBlank()) onRename(item, input.trim(), chosenIcon)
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
                        title = { Text("新增分类（${USAGE_LABELS[tab]}）") },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    singleLine = true,
                                    placeholder = { Text("分类名称") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                IconPickRow(chosenIcon, USAGES[tab]) { pickingIcon = true }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val name = input.trim()
                                if (name.isNotBlank()) onAdd(name, USAGES[tab], chosenIcon)
                                adding = false
                            }) { Text("添加") }
                        },
                        dismissButton = {
                            TextButton(onClick = { adding = false }) { Text("取消") }
                        },
                    )
                }
            }
        }
    }

    if (pickingIcon) {
        val candidates = com.fengfeng.notebook.ui.common.CATEGORY_ICON_CANDIDATES[USAGES[tab]]
            .orEmpty()
            .ifEmpty { listOf("其他") }

        AlertDialog(
            onDismissRequest = { pickingIcon = false },
            title = { Text("选择图标") },
            text = {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(5),
                    modifier = Modifier.height(300.dp),
                ) {
                    items(candidates) { key ->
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
                            CategoryIcon(
                                name = key,
                                selected = true,
                                usage = USAGES[tab],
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

@Composable
private fun IconPickRow(iconKey: String, usage: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("图标", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(12.dp))
        CategoryIcon(
            name = iconKey.ifBlank { "其他" },
            selected = true,
            usage = usage,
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

/** 半透明遮罩 + 底部白色卡片 */
@Composable
private fun BottomSheetOverlay(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        ) {
            Column(modifier = Modifier.padding(bottom = 16.dp)) {
                content()
            }
        }
    }
}

/** 弹窗里的整行按钮：文字水平居中 */
@Composable
private fun PanelRow(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PanelButton(
    text: String,
    isDanger: Boolean = false,
    isCancel: Boolean = false,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = when {
                isDanger -> MaterialTheme.colorScheme.error
                isCancel -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/**
 * 可拖动排序的网格：长按某个分类后它会浮起来跟随手指，
 * 其它格子实时让位（类似桌面拖动图标），松手后写回排序号。
 */
@Composable
private fun CategoryGrid(
    items: List<OptionItem>,
    usage: String,
    reorderMode: Boolean,
    onAdd: () -> Unit,
    onToggleReorder: () -> Unit,
    onClick: (OptionItem) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
) {
    val columns = if (reorderMode) 3 else 4

    // 「添加分类」与「调整顺序」直接跟在最后一个分类后面；排序时藏掉添加
    val cells: List<GridCell> = items.map { GridCell.Item(it) } +
        (if (reorderMode) emptyList() else listOf(GridCell.Add)) +
        GridCell.Reorder

    Column {
        cells.chunked(columns).forEach { rowCells ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowCells.forEach { cell ->
                    Box(modifier = Modifier.weight(1f)) {
                        when (cell) {
                            is GridCell.Item -> {
                                val item = cell.value
                                val index = items.indexOfFirst { it.id == item.id }
                                Row(
                                    modifier = Modifier
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { onClick(item) },
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    CategoryTile(
                                        name = item.name,
                                        iconKey = item.iconKey,
                                        usage = usage,
                                        dragging = false,
                                    )

                                    if (reorderMode) {
                                        // 与圆形图标垂直居中对齐
                                        Column(
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .height(52.dp),
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            MoveButton(
                                                icon = Icons.Outlined.KeyboardArrowUp,
                                                enabled = index > 0,
                                            ) { onMove(index, index - 1) }
                                            MoveButton(
                                                icon = Icons.Outlined.KeyboardArrowDown,
                                                enabled = index >= 0 && index < items.lastIndex,
                                            ) { onMove(index, index + 1) }
                                        }
                                    }
                                }
                            }

                            GridCell.Add -> AddTile(onClick = onAdd)
                            GridCell.Reorder -> ReorderTile(
                                active = reorderMode,
                                onClick = onToggleReorder,
                            )
                        }
                    }
                }
                repeat(columns - rowCells.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 网格里的三种格子 */
private sealed interface GridCell {
    data class Item(val value: OptionItem) : GridCell
    data object Add : GridCell
    data object Reorder : GridCell
}

/** 排序模式下的上移 / 下移按钮 */
@Composable
private fun MoveButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(24.dp),
    ) {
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

/** 调整顺序入口，紧挨「+」 */
@Composable
private fun ReorderTile(active: Boolean, onClick: () -> Unit) {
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
                imageVector = Icons.Outlined.SwapVert,
                contentDescription = "调整顺序",
                modifier = Modifier.size(22.dp),
                tint = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color(0xFF9CA3AF)
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (active) "完成" else "调整顺序",
            fontSize = 12.sp,
            color = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                Color(0xFF9CA3AF)
            },
        )
    }
}

@Composable
private fun CategoryTile(
    name: String,
    iconKey: String = "",
    usage: String,
    dragging: Boolean,
) {
    val tint = when (usage) {
        "入账" -> Color(0xFFE8A23C)
        "通用" -> Color(0xFF8C9AAE)
        else -> MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(tint.copy(alpha = if (dragging) 0.32f else 0.15f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            CategoryIcon(
                name = name,
                selected = true,
                usage = usage,
                iconKey = iconKey,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = name,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 可长按拖动排序的分类格 */
@Composable
private fun DraggableTile(
    name: String,
    usage: String,
    index: Int,
    columnCount: Int,
    onMove: (from: Int, to: Int) -> Unit,
    onClick: () -> Unit,
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }

    val tint = when (usage) {
        "入账" -> Color(0xFFE8A23C)
        "通用" -> Color(0xFF8C9AAE)
        else -> MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier
            .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
            // 点击与长按拖动分别用两个 pointerInput，避免 clickable 抢占手势
            .pointerInput(name) {
                detectTapGestures(onTap = { onClick() })
            }
            .pointerInput(index, name) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        dragging = true
                        dragOffset = Offset.Zero
                    },
                    onDrag = { change, delta ->
                        change.consume()
                        dragOffset += delta
                    },
                    onDragEnd = {
                        val colWidth = size.width.toFloat().coerceAtLeast(1f)
                        val rowHeight = (size.height + 16.dp.toPx()).coerceAtLeast(1f)
                        val cols = (dragOffset.x / colWidth).roundToInt()
                        val rows = (dragOffset.y / rowHeight).roundToInt()
                        val target = index + cols + rows * columnCount
                        if (target != index) onMove(index, target)
                        dragging = false
                        dragOffset = Offset.Zero
                    },
                    onDragCancel = {
                        dragging = false
                        dragOffset = Offset.Zero
                    },
                )
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(tint.copy(alpha = if (dragging) 0.3f else 0.15f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            CategoryIcon(
                name = name,
                selected = true,
                usage = usage,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = name,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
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
                contentDescription = "添加分类",
                modifier = Modifier.size(22.dp),
                tint = Color(0xFF9CA3AF),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(text = "添加分类", fontSize = 12.sp, color = Color(0xFF9CA3AF))
    }
}
