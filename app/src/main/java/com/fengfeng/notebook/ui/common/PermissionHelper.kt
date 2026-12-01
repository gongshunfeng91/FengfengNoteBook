package com.fengfeng.notebook.ui.common

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fengfeng.notebook.ui.theme.StatusFailed
import com.fengfeng.notebook.ui.theme.StatusSynced

/**
 * 权限检查与请求。
 *
 * 设计原则：
 *  - **应用打开时就提示**，而不是等到用的时候才发现没权限
 *  - 拒绝授权**不阻塞**主流程 —— 本应用没有硬性必需的文件权限
 *  - 已经拒绝过的，引导去系统设置页开，避免反复弹窗
 */
object PermissionHelper {

    /** 录音权限是否已授予 */
    fun hasRecordAudio(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    /** 通知权限是否已授予（13 以下恒为 true） */
    fun hasNotification(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** 是否需要申请通知权限 */
    fun needsNotificationRequest(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotification(context)

    /** 是否已忽略电池优化（false 表示受限，后台同步容易被杀） */
    fun isBatteryOptimized(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return !pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** 跳系统设置：本应用详情页 */
    fun openAppSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    /** 跳系统设置：电池优化白名单（应用列表，需要用户自己找到本应用） */
    fun openBatterySettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /**
     * 引导用户关闭电池优化。
     *
     * 优先用 `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` 直接弹系统的
     * 「允许应用不受电池优化限制？」对话框 —— 一步到位，用户不用在列表里翻。
     * （需要 manifest 声明 REQUEST_IGNORE_BATTERY_OPTIMIZATIONS）
     *
     * 部分 ROM（含 MIUI/HyperOS）不认这个 action，此时退到：
     *  1. 电池优化白名单列表
     *  2. 本应用详情页（小米的「省电策略」就在应用信息里）
     */
    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return

        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching { context.startActivity(direct) }.isSuccess
        if (started) return

        val listed = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!listed) openAppSettings(context)
    }
}

/**
 * 权限状态卡片：在设置页常驻展示，缺什么点一下就能补。
 */
@Composable
fun PermissionStatusCard(
    onRequestNotification: () -> Unit,
) {
    val context = LocalContext.current

    val notificationOk = PermissionHelper.hasNotification(context)
    val batteryOk = !PermissionHelper.isBatteryOptimized(context)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "权限",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))

            PermissionRow(
                title = "通知权限",
                ok = notificationOk,
                okText = "已开启",
                badText = "未开启，上传结果不会提醒",
                actionText = if (notificationOk) null else "去开启",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        onRequestNotification()
                    } else {
                        PermissionHelper.openAppSettings(context)
                    }
                },
            )

            Spacer(Modifier.height(10.dp))

            PermissionRow(
                title = "电池优化",
                ok = batteryOk,
                okText = "已不受限",
                badText = "可能被系统限制后台同步",
                actionText = if (batteryOk) null else "去设置",
                onAction = { PermissionHelper.requestIgnoreBatteryOptimizations(context) },
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    ok: Boolean,
    okText: String,
    badText: String,
    actionText: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (ok) StatusSynced else StatusFailed,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (ok) okText else badText,
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    StatusFailed
                },
            )
        }
        if (actionText != null) {
            TextButton(onClick = onAction) { Text(actionText) }
        }
    }
}
