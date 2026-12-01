package com.fengfeng.notebook.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fengfeng.notebook.data.db.SyncState
import com.fengfeng.notebook.ui.theme.StatusFailed
import com.fengfeng.notebook.ui.theme.StatusPending
import com.fengfeng.notebook.ui.theme.StatusSynced
import com.fengfeng.notebook.ui.theme.StatusSyncing

/** 同步状态小圆点 + 文案 */
@Composable
fun SyncDot(state: String, error: String? = null) {
    val (color, text) = when (state) {
        SyncState.SYNCED -> StatusSynced to "已同步"
        SyncState.PENDING, SyncState.DIRTY -> StatusPending to "待同步"
        SyncState.DELETED -> StatusPending to "待删除"
        else -> StatusSyncing to "同步中"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(if (error != null) StatusFailed else color, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (error != null) "同步失败" else text,
            style = MaterialTheme.typography.labelSmall,
            color = if (error != null) StatusFailed else color,
        )
    }
}

/** 列表里的一条记录 */
@Composable
fun RecordCard(
    title: String,
    subtitle: String,
    syncState: String,
    syncError: String? = null,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(4.dp))
                SyncDot(syncState, syncError)
            }
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

/** 汇总小卡（首页/记账页顶部） */
@Composable
fun StatCard(
    title: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = valueColor ?: MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
