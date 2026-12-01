package com.fengfeng.notebook.ui.common

import android.Manifest
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fengfeng.notebook.data.ai.AiConfig
import com.fengfeng.notebook.data.ai.AsrMode
import com.fengfeng.notebook.data.ai.LlmPlatform
import com.fengfeng.notebook.ui.voice.WavRecorder
import java.io.File

@Composable
fun AiConfigFields(
    config: AiConfig,
    onSave: (AiConfig) -> Unit,
    onTestAsr: (File) -> Unit,
    onTestLlm: () -> Unit,
    saveLabel: String = "保存",
) {
    var asrEditing by remember { mutableStateOf(false) }
    var llmEditing by remember { mutableStateOf(false) }

    var asrMode by remember { mutableStateOf(config.asrMode) }
    var asrEndpoint by remember { mutableStateOf(config.asrEndpoint) }
    var asrApiKey by remember { mutableStateOf(maskedOrEmpty(config.asrApiKey)) }
    var asrResourceId by remember { mutableStateOf(config.asrResourceId) }
    var llmPlatform by remember { mutableStateOf(config.llmPlatform) }
    var llmBaseUrl by remember { mutableStateOf(config.llmBaseUrl) }
    var llmApiKey by remember { mutableStateOf(maskedOrEmpty(config.llmApiKey)) }
    var modelId by remember { mutableStateOf(config.modelId) }
    var thinking by remember { mutableStateOf(config.thinkingEnabled) }
    var asrModeExpanded by remember { mutableStateOf(false) }
    var platformExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(config) {
        asrMode = config.asrMode
        asrEndpoint = config.asrEndpoint
        asrApiKey = maskedOrEmpty(config.asrApiKey)
        asrResourceId = config.asrResourceId
        llmPlatform = config.llmPlatform
        llmBaseUrl = config.llmBaseUrl
        llmApiKey = maskedOrEmpty(config.llmApiKey)
        modelId = config.modelId
        thinking = config.thinkingEnabled
        asrEditing = false
        llmEditing = false
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        AiConfigCard(
            title = "语音识别",
            editing = asrEditing,
            onEdit = { asrEditing = true },
            onCancel = {
                asrMode = config.asrMode
                asrEndpoint = config.asrEndpoint
                asrApiKey = maskedOrEmpty(config.asrApiKey)
                asrResourceId = config.asrResourceId
                asrEditing = false
            },
            onSave = {
                onSave(
                    config.copy(
                        asrMode = asrMode,
                        asrEndpoint = asrEndpoint,
                        asrApiKey = unmask(asrApiKey, config.asrApiKey),
                        asrResourceId = asrResourceId,
                    )
                )
            },
            saveLabel = saveLabel,
        ) {
            if (asrEditing) {
                Text("识别模式", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                OptionDropdown(
                    label = AsrMode.entries.firstOrNull { it.name == asrMode }?.label ?: asrMode,
                    options = AsrMode.entries.map { it.name to it.label },
                    expanded = asrModeExpanded,
                    onExpandChange = { asrModeExpanded = it },
                    onSelect = { asrMode = it.first },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = asrEndpoint,
                    onValueChange = { asrEndpoint = it.trim() },
                    label = { Text("ASR 地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = asrApiKey,
                    onValueChange = { asrApiKey = it },
                    label = { Text("ASR API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = asrResourceId,
                    onValueChange = { asrResourceId = it.trim() },
                    label = { Text("ASR Resource ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                SummaryRow("识别模式", AsrMode.entries.firstOrNull { it.name == config.asrMode }?.label ?: config.asrMode)
                SummaryRow("ASR 地址", config.asrEndpoint.ifBlank { "未配置" })
                SummaryRow("API Key", if (config.asrApiKey.isNotBlank()) "已配置" else "未配置")
                SummaryRow("Resource ID", config.asrResourceId.ifBlank { "未配置" })
                Spacer(Modifier.height(8.dp))
                HoldToTalkButton(
                    onRecorded = onTestAsr,
                    enabled = config.asrEndpoint.isNotBlank() && config.asrApiKey.isNotBlank(),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        AiConfigCard(
            title = "大模型",
            editing = llmEditing,
            onEdit = { llmEditing = true },
            onCancel = {
                llmPlatform = config.llmPlatform
                llmBaseUrl = config.llmBaseUrl
                llmApiKey = maskedOrEmpty(config.llmApiKey)
                modelId = config.modelId
                thinking = config.thinkingEnabled
                llmEditing = false
            },
            onSave = {
                onSave(
                    config.copy(
                        llmPlatform = llmPlatform,
                        llmBaseUrl = llmBaseUrl,
                        llmApiKey = unmask(llmApiKey, config.llmApiKey),
                        modelId = modelId,
                        thinkingEnabled = thinking,
                    )
                )
            },
            saveLabel = saveLabel,
        ) {
            if (llmEditing) {
                Text("平台", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                OptionDropdown(
                    label = LlmPlatform.entries.firstOrNull { it.name == llmPlatform }?.label ?: llmPlatform,
                    options = LlmPlatform.entries.map { it.name to it.label },
                    expanded = platformExpanded,
                    onExpandChange = { platformExpanded = it },
                    onSelect = { value ->
                        llmPlatform = value.first
                        LlmPlatform.entries.firstOrNull { it.name == value.first }
                            ?.takeIf { it != LlmPlatform.CUSTOM }
                            ?.let { llmBaseUrl = it.baseUrl }
                    },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = llmBaseUrl,
                    onValueChange = { llmBaseUrl = it.trim() },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = llmApiKey,
                    onValueChange = { llmApiKey = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it.trim() },
                    label = { Text("模型 ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("开启思考", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = thinking, onCheckedChange = { thinking = it })
                }
            } else {
                SummaryRow("平台", LlmPlatform.entries.firstOrNull { it.name == config.llmPlatform }?.label ?: config.llmPlatform)
                SummaryRow("Base URL", config.llmBaseUrl.ifBlank { "未配置" })
                SummaryRow("API Key", if (config.llmApiKey.isNotBlank()) "已配置" else "未配置")
                SummaryRow("模型 ID", config.modelId.ifBlank { "未配置" })
                SummaryRow("思考", if (config.thinkingEnabled) "开启" else "关闭")
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onTestLlm,
                    enabled = config.llmApiKey.isNotBlank() && config.modelId.isNotBlank(),
                    border = appOutlinedButtonBorder(
                        config.llmApiKey.isNotBlank() && config.modelId.isNotBlank(),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("发送“你好”测试")
                }
            }
        }
    }
}

/**
 * 向导里用的 AI 表单：字段直接可编辑，保存按钮由调用方放在页面底部。
 */
@Composable
fun AiConfigForm(
    config: AiConfig,
    onChange: (AiConfig) -> Unit,
    onTestAsr: (File) -> Unit,
    onTestLlm: () -> Unit,
) {
    var asrModeExpanded by remember { mutableStateOf(false) }
    var platformExpanded by remember { mutableStateOf(false) }
    val asrReady = config.asrEndpoint.isNotBlank() && config.asrApiKey.isNotBlank()
    val llmReady = config.llmApiKey.isNotBlank() && config.modelId.isNotBlank()

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("语音识别", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        OptionDropdown(
            label = AsrMode.entries.firstOrNull { it.name == config.asrMode }?.label ?: config.asrMode,
            options = AsrMode.entries.map { it.name to it.label },
            expanded = asrModeExpanded,
            onExpandChange = { asrModeExpanded = it },
            onSelect = { onChange(config.copy(asrMode = it.first)) },
        )
        Spacer(Modifier.height(8.dp))
        FormTextField(
            label = "ASR 地址",
            value = config.asrEndpoint,
            onValueChange = { onChange(config.copy(asrEndpoint = it.trim())) },
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = config.asrApiKey,
            onValueChange = { onChange(config.copy(asrApiKey = it)) },
            label = { Text("ASR API Key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        FormTextField(
            label = "ASR Resource ID",
            value = config.asrResourceId,
            onValueChange = { onChange(config.copy(asrResourceId = it.trim())) },
        )
        Spacer(Modifier.height(8.dp))
        HoldToTalkButton(onRecorded = onTestAsr, enabled = asrReady)

        Spacer(Modifier.height(16.dp))
        Text("大模型", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        OptionDropdown(
            label = LlmPlatform.entries.firstOrNull { it.name == config.llmPlatform }?.label
                ?: config.llmPlatform,
            options = LlmPlatform.entries.map { it.name to it.label },
            expanded = platformExpanded,
            onExpandChange = { platformExpanded = it },
            onSelect = { value ->
                val platform = LlmPlatform.entries.firstOrNull { it.name == value.first }
                val baseUrl = platform?.takeIf { it != LlmPlatform.CUSTOM }?.baseUrl
                onChange(
                    config.copy(
                        llmPlatform = value.first,
                        llmBaseUrl = baseUrl ?: config.llmBaseUrl,
                    )
                )
            },
        )
        Spacer(Modifier.height(8.dp))
        FormTextField(
            label = "Base URL",
            value = config.llmBaseUrl,
            onValueChange = { onChange(config.copy(llmBaseUrl = it.trim())) },
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = config.llmApiKey,
            onValueChange = { onChange(config.copy(llmApiKey = it)) },
            label = { Text("API Key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        FormTextField(
            label = "模型 ID",
            value = config.modelId,
            onValueChange = { onChange(config.copy(modelId = it.trim())) },
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "开启思考",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = config.thinkingEnabled,
                onCheckedChange = { onChange(config.copy(thinkingEnabled = it)) },
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onTestLlm,
            enabled = llmReady,
            border = appOutlinedButtonBorder(llmReady),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("发送“你好”测试")
        }
    }
}

@Composable
private fun AiConfigCard(
    title: String,
    editing: Boolean,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    saveLabel: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (!editing) {
                    TextButton(onClick = onEdit) { Text("编辑") }
                }
            }
            Spacer(Modifier.height(6.dp))
            content()
            if (editing) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        border = appOutlinedButtonBorder(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消")
                    }
                    Button(onClick = onSave, modifier = Modifier.weight(1f)) {
                        Text(saveLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(2f),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun OptionDropdown(
    label: String,
    options: List<Pair<String, String>>,
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    onSelect: (Pair<String, String>) -> Unit,
) {
    Box {
        OutlinedButton(
            onClick = { onExpandChange(true) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandChange(false) },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.second,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                    onClick = {
                        onExpandChange(false)
                        onSelect(option)
                    },
                )
            }
        }
    }
}

private fun maskedOrEmpty(value: String): String = if (value.isNotBlank()) "********" else ""

private fun unmask(value: String, saved: String): String = if (value == "********") saved else value

/**
 * 按住说话测试：按下开始录音，松手把录音文件交给 [onRecorded] 去识别。
 *
 * 直接用 [OutlinedButton] 承载，保证和“发送‘你好’测试”的外观、禁用态完全一致。
 */
@Composable
fun HoldToTalkButton(
    onRecorded: (File) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val recorder = remember { WavRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var startedAt by remember { mutableStateOf(0L) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    DisposableEffect(Unit) {
        onDispose { recorder.stop() }
    }

    LaunchedEffect(pressed, enabled) {
        if (pressed) {
            if (!PermissionHelper.hasRecordAudio(context)) {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                recorder.start()
                startedAt = SystemClock.elapsedRealtime()
                recording = true
            }
        } else if (recording) {
            recording = false
            val file = recorder.stop()
            if (file != null) {
                // 极短的点按不当成一次测试，避免发 0.1 秒音频给识别接口
                if (SystemClock.elapsedRealtime() - startedAt < 500) file.delete()
                else onRecorded(file)
            }
        }
    }

    OutlinedButton(
        onClick = { },
        enabled = enabled,
        interactionSource = interactionSource,
        border = appOutlinedButtonBorder(enabled),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(if (recording) "松手结束并识别…" else "按住说话测试")
    }
}
