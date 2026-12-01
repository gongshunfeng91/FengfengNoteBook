package com.fengfeng.notebook.ui.notification

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fengfeng.notebook.data.db.NotificationDao
import com.fengfeng.notebook.data.db.NotificationEvent
import com.fengfeng.notebook.notification.NotificationService
import com.fengfeng.notebook.ui.common.CenterMessage
import com.fengfeng.notebook.ui.common.EmptyState
import com.fengfeng.notebook.ui.theme.StatusFailed
import com.fengfeng.notebook.ui.theme.StatusSynced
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

enum class NotificationFilter { ALL, UNREAD, READ }

@HiltViewModel
class NotificationViewModel @Inject constructor(
    private val dao: NotificationDao,
    private val service: NotificationService,
) : ViewModel() {

    val events = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _filter = MutableStateFlow(NotificationFilter.ALL)
    val filter = _filter.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun setFilter(value: NotificationFilter) {
        _filter.value = value
    }

    fun markRead(id: Long) {
        viewModelScope.launch { service.markRead(id) }
    }

    fun markAllRead() {
        viewModelScope.launch {
            service.markAllRead()
            _message.value = "已全部标记为已读"
        }
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun clearMessage() {
        _message.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScreen(
    onBack: () -> Unit,
    viewModel: NotificationViewModel = hiltViewModel(),
) {
    val events by viewModel.events.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val message by viewModel.message.collectAsState()

    var detail by remember { mutableStateOf<NotificationEvent?>(null) }
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("通知中心", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.markAllRead() }) {
                        Text("全部已读")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    listOf(
                        NotificationFilter.ALL to "全部",
                        NotificationFilter.UNREAD to "未读",
                        NotificationFilter.READ to "已读",
                    ).forEach { (value, label) ->
                        Surface(
                            onClick = { viewModel.setFilter(value) },
                            color = if (filter == value) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (filter == value) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                val shown = when (filter) {
                    NotificationFilter.ALL -> events
                    NotificationFilter.UNREAD -> events.filter { !it.isRead }
                    NotificationFilter.READ -> events.filter { it.isRead }
                }

                if (shown.isEmpty()) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        title = "暂无通知",
                        description = "系统通知和错误会显示在这里",
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
                    ) {
                        items(shown, key = { it.id }) { event ->
                            NotificationRow(event = event, onClick = {
                                if (!event.isRead) viewModel.markRead(event.id)
                                detail = event
                            })
                        }
                    }
                }
            }

            CenterMessage(message = message, onDismiss = viewModel::clearMessage)
        }
    }

    detail?.let { event ->
        Dialog(onDismissRequest = { detail = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .height(LocalConfiguration.current.screenHeightDp.dp / 2),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = timeLabel(event.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(event.message, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                val log = "${event.title}\n${timeLabel(event.createdAt)}\n${event.message}"
                                clipboard.setPrimaryClip(ClipData.newPlainText("通知日志", log))
                                viewModel.showMessage("日志已复制")
                            },
                        ) { Text("复制") }
                        TextButton(onClick = { detail = null }) { Text("关闭") }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    event: NotificationEvent,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (!event.isRead) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    NotificationTag(isError = event.isError)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = event.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!event.isRead) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .size(8.dp)
                        .background(StatusSynced, RoundedCornerShape(50)),
                )
            }
        }
    }
}

@Composable
private fun NotificationTag(isError: Boolean) {
    val color = if (isError) StatusFailed else StatusSynced
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.5f)),
    ) {
        Text(
            text = if (isError) "错误" else "通知",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = color,
            modifier = Modifier.padding(horizontal = 3.dp),
        )
    }
}

private fun timeLabel(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(millis))
