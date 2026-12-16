package dev.aetherclient.launcher.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aetherclient.launcher.ui.components.ElasticActionChip
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.LiquidGlassCard
import dev.aetherclient.launcher.ui.state.LauncherController

@Composable
fun DiagnosticsScreen(controller: LauncherController) {
    val isEn = controller.settings.language.equals("EN", ignoreCase = true)
    fun tr(ru: String, en: String): String = if (isEn) en else ru

    var cleanLogs by remember { mutableStateOf(true) }
    var wipeConfigs by remember { mutableStateOf(false) }
    var selfDestruct by remember { mutableStateOf(false) }
    var confirmDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Column: System Health Checklist
        LiquidGlassCard(
            modifier = Modifier
                .weight(1.12f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Состояние среды", "Environment Health"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        ElasticIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = tr("Перепроверить", "Recheck"),
                            onClick = { controller.refreshDiagnostics() },
                            size = 28.dp
                        )
                    }

                    controller.diagnosticBanner?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0x2210B981),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                ElasticIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    onClick = { controller.dismissDiagnosticBanner() },
                                    size = 22.dp
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        controller.diagnosticChecks.forEach { item ->
                            val statusColor = when {
                                item.ok -> Color(0xFF10B981)
                                item.warning -> Color(0xFFF59E0B)
                                else -> Color(0xFFF43F5E)
                            }
                            val statusIcon = when {
                                item.ok -> Icons.Rounded.CheckCircle
                                item.warning -> Icons.Rounded.WarningAmber
                                else -> Icons.Rounded.ErrorOutline
                            }
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isEn) item.titleEn else item.titleRu,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isEn) item.detailEn else item.detailRu,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ElasticActionChip(
                        text = tr("Скопир. отчёт", "Copy Report"),
                        icon = Icons.Rounded.ContentCopy,
                        onClick = { controller.copyDiagnosticReportToClipboard() },
                        modifier = Modifier.weight(1f)
                    )
                    ElasticActionChip(
                        text = tr("Папка данных", "Data Folder"),
                        icon = Icons.Rounded.FolderOpen,
                        onClick = { controller.openRootFolder() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Right Column: Safe Maintenance & Trace Cleaner
        LiquidGlassCard(
            modifier = Modifier
                .weight(0.88f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("Обслуживание и очистка", "Maintenance & Cleanup"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Очищает временные кэши, логи и удаляет аргумент -javaagent из instance.cfg.",
                            "Cleans temporary caches, logs, and restores clean instance.cfg JVM flags."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    controller.traceCleanBanner?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0x2210B981),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                ElasticIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    onClick = { controller.dismissTraceCleanBanner() },
                                    size = 22.dp
                                )
                            }
                        }
                    }

                    DiagToggleRow(
                        title = tr("Логи, кэши и instance.cfg", "Logs, caches & instance.cfg"),
                        subtitle = tr("Снимает флаг агента и чистит /tmp", "Strips agent flag and cleans temp files"),
                        checked = cleanLogs,
                        onCheckedChange = { cleanLogs = it }
                    )
                    DiagToggleRow(
                        title = tr("Удалить все профили", "Wipe all saved profiles"),
                        subtitle = tr("Удалит все .json настройки клиента", "Deletes all .json client config files"),
                        checked = wipeConfigs,
                        onCheckedChange = { wipeConfigs = it }
                    )
                    DiagToggleRow(
                        title = tr("Удалить лаунчер после очистки", "Remove launcher after cleanup"),
                        subtitle = tr("Закроет и удалит исполняемый файл", "Terminates and deletes executable"),
                        checked = selfDestruct,
                        onCheckedChange = { selfDestruct = it }
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (wipeConfigs || selfDestruct) {
                            confirmDialog = true
                        } else {
                            controller.cleanTraces(cleanLogs, false, false)
                        }
                    },
                    enabled = cleanLogs || wipeConfigs || selfDestruct,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0x66F43F5E)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF43F5E)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (selfDestruct) tr("Очистить и удалить", "Clean & Remove")
                        else tr("Выполнить очистку", "Run Cleanup"),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (confirmDialog) {
        AlertDialog(
            onDismissRequest = { confirmDialog = false },
            title = { Text(tr("Подтвердите действие", "Confirm Action")) },
            text = {
                Text(
                    tr(
                        "Вы выбрали необратимое удаление конфигов или файла лаунчера. Продолжить?",
                        "You selected irreversible deletion of saved configs or the launcher executable. Continue?"
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDialog = false
                        controller.cleanTraces(cleanLogs, wipeConfigs, selfDestruct)
                    }
                ) {
                    Text(tr("Продолжить", "Continue"), color = Color(0xFFF43F5E))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDialog = false }) {
                    Text(tr("Отмена", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun DiagToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.60f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
