package dev.aetherclient.launcher.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.model.DiagnosticQuickFix
import dev.aetherclient.launcher.core.model.LogLevel
import dev.aetherclient.launcher.ui.components.AetherBanner
import dev.aetherclient.launcher.ui.components.AetherSegmentChip
import dev.aetherclient.launcher.ui.components.AetherSwitch
import dev.aetherclient.launcher.ui.components.BannerTone
import dev.aetherclient.launcher.ui.components.CompactTextInput
import dev.aetherclient.launcher.ui.components.ElasticActionChip
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.EmptyStateBlock
import dev.aetherclient.launcher.ui.components.LiquidGlassCard
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.theme.LocalAetherColors
import dev.aetherclient.launcher.ui.theme.tabularMono

private enum class DiagnosticsLeftTab {
    HEALTH,
    LOGS
}

@Composable
fun DiagnosticsScreen(controller: LauncherController) {
    val isEn = controller.isEnglish
    val ext = LocalAetherColors.current
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    var activeTab by remember { mutableStateOf(DiagnosticsLeftTab.HEALTH) }
    var expandedCheckIdx by remember { mutableStateOf<Int?>(null) }

    // Log Viewer filters
    var logFilter by remember { mutableStateOf<LogLevel?>(null) }
    var logSearch by remember { mutableStateOf("") }

    // Safe Maintenance options (strictly NO destructive selfDestruct or profile wipe!)
    var cleanTempAndFlags by remember { mutableStateOf(true) }
    var resetUiSettingsOnly by remember { mutableStateOf(false) }
    var confirmResetUiDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab) {
        if (activeTab == DiagnosticsLeftTab.LOGS) {
            controller.refreshLogsNow()
        }
    }

    val filteredLogs = remember(controller.liveLogs, logFilter, logSearch) {
        val q = logSearch.trim()
        controller.liveLogs.filter { entry ->
            (logFilter == null || entry.level == logFilter) &&
                (q.isEmpty() || entry.message.contains(q, ignoreCase = true) || entry.source.contains(q, ignoreCase = true))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Column: Environment Health Checklist + Live Log Viewer (bottom buttons NEVER clip!)
        LiquidGlassCard(
            modifier = Modifier
                .weight(1.18f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header: Health / Live Logs segmented toggle + Refresh
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AetherSegmentChip(
                        label = tr("Состояние среды", "Health Checks"),
                        icon = Icons.Rounded.MonitorHeart,
                        selected = activeTab == DiagnosticsLeftTab.HEALTH,
                        onClick = { activeTab = DiagnosticsLeftTab.HEALTH },
                        modifier = Modifier.weight(1f)
                    )
                    AetherSegmentChip(
                        label = tr("Живые логи", "Live Logs"),
                        icon = Icons.Rounded.Terminal,
                        selected = activeTab == DiagnosticsLeftTab.LOGS,
                        onClick = { activeTab = DiagnosticsLeftTab.LOGS },
                        modifier = Modifier.weight(1f)
                    )
                    ElasticIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = tr("Обновить", "Refresh"),
                        onClick = {
                            controller.refreshDiagnostics()
                            controller.refreshLogsNow()
                        },
                        spinning = controller.isRefreshing,
                        size = 28.dp
                    )
                }

                AetherBanner(
                    message = controller.diagnosticBanner,
                    tone = BannerTone.SUCCESS,
                    onDismiss = { controller.dismissDiagnosticBanner() }
                )

                // Flexible weighted middle section ensures bottom buttons are NEVER pushed off-screen
                if (activeTab == DiagnosticsLeftTab.HEALTH) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        controller.diagnosticChecks.forEachIndexed { idx, item ->
                            val statusColor = when {
                                item.ok -> ext.success
                                item.warning -> ext.warning
                                else -> ext.danger
                            }
                            val statusIcon = when {
                                item.ok -> Icons.Rounded.CheckCircle
                                item.warning -> Icons.Rounded.WarningAmber
                                else -> Icons.Rounded.ErrorOutline
                            }
                            val isExpanded = expandedCheckIdx == idx
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.65f else 0.92f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { expandedCheckIdx = if (isExpanded) null else idx }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = if (isExpanded) 4 else 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    item.quickFix?.let { fix ->
                                        val fixLabel = when (fix) {
                                            DiagnosticQuickFix.REEXTRACT_AGENT -> tr("Извлечь", "Re-extract")
                                            DiagnosticQuickFix.LOCATE_INSTANCES -> tr("Указать", "Locate")
                                            DiagnosticQuickFix.JAVA_HELP -> tr("Помощь", "Java 21")
                                            DiagnosticQuickFix.OPEN_PAYLOADS -> tr("Открыть", "Open")
                                        }
                                        AetherSegmentChip(
                                            label = fixLabel,
                                            icon = Icons.Rounded.Build,
                                            selected = false,
                                            onClick = { controller.runDiagnosticQuickFix(fix) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Live Log Viewer Tab
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                null to tr("Все", "All"),
                                LogLevel.ERROR to "Err",
                                LogLevel.WARN to "Warn",
                                LogLevel.AETHER to "Aether",
                                LogLevel.INFO to "Info"
                            ).forEach { (lvl, label) ->
                                AetherSegmentChip(
                                    label = label,
                                    selected = logFilter == lvl,
                                    onClick = { logFilter = lvl },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        CompactTextInput(
                            value = logSearch,
                            onValueChange = { logSearch = it },
                            placeholder = tr("Фильтр строк лога...", "Filter log entries..."),
                            leadingIcon = Icons.Rounded.Search,
                            showClear = true,
                            height = 29.dp,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val hint = if (isEn) controller.logHeuristicHintEn else controller.logHeuristicHintRu
                        AetherBanner(message = hint, tone = BannerTone.WARNING)

                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.78f else 0.96f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            if (filteredLogs.isEmpty()) {
                                EmptyStateBlock(
                                    icon = Icons.Rounded.Terminal,
                                    title = tr("Логи пока пусты", "No log entries yet"),
                                    subtitle = tr("Запустите сборку или инжект — события latest.log и агента появятся здесь.", "Launch an instance or inject to stream latest.log & agent events here."),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    itemsIndexed(
                                        items = filteredLogs,
                                        key = { idx, e -> "$idx:${e.timestamp}:${e.source}:${e.message.hashCode()}" }
                                    ) { _, entry ->
                                        val tint = when (entry.level) {
                                            LogLevel.ERROR -> ext.danger
                                            LogLevel.WARN -> ext.warning
                                            LogLevel.AETHER -> MaterialTheme.colorScheme.primary
                                            LogLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = entry.timestamp,
                                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontSize = 9.5.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                            )
                                            Text(
                                                text = "[${entry.source}]",
                                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontSize = 9.5.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = tint
                                            )
                                            Text(
                                                text = entry.message,
                                                style = MaterialTheme.typography.labelSmall.tabularMono().copy(fontSize = 10.sp),
                                                color = if (entry.level == LogLevel.ERROR) tint else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Fixed Bottom Actions Row (never clipped!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeTab == DiagnosticsLeftTab.HEALTH) {
                        ElasticActionChip(
                            text = tr("Скопир. отчёт", "Copy Report"),
                            icon = Icons.Rounded.ContentCopy,
                            onClick = { controller.copyDiagnosticReportToClipboard() },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                        ElasticActionChip(
                            text = tr("Папка данных", "Data Folder"),
                            icon = Icons.Rounded.FolderOpen,
                            onClick = { controller.openRootFolder() },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        ElasticActionChip(
                            text = tr("Копир. логи", "Copy Logs"),
                            icon = Icons.Rounded.ContentCopy,
                            onClick = { controller.copyLogsToClipboard(filteredLogs) },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                        ElasticActionChip(
                            text = "latest.log",
                            icon = Icons.Rounded.Description,
                            enabled = controller.selectedInstance != null,
                            onClick = { controller.selectedInstance?.let { controller.openInstanceLatestLog(it) } },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Right Column: Safe Maintenance & Cleanup (weighted scroll ensures bottom CTA NEVER clips!)
        LiquidGlassCard(
            modifier = Modifier
                .weight(0.82f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = tr("Безопасное обслуживание", "Safe Maintenance"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Очищает временные кэши, логи и снимает флаг -javaagent. Личные профили никогда не удаляются.",
                            "Cleans temporary caches, logs, and strips -javaagent flags. Personal profiles are never deleted."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AetherBanner(
                        message = controller.traceCleanBanner,
                        tone = BannerTone.SUCCESS,
                        onDismiss = { controller.dismissTraceCleanBanner() }
                    )

                    DiagToggleRow(
                        title = tr("Кэши, логи и -javaagent", "Temp Caches & Strip -javaagent"),
                        subtitle = tr("Чистит logs/, payloads/, /tmp и восстанавливает instance.cfg", "Cleans logs/, payloads/, /tmp & restores clean instance.cfg"),
                        checked = cleanTempAndFlags,
                        onCheckedChange = { cleanTempAndFlags = it }
                    )
                    DiagToggleRow(
                        title = tr("Сброс только UI-настроек", "Reset Launcher UI Settings Only"),
                        subtitle = tr("Сбрасывает тему и параметры окна в loader_settings.json", "Resets theme & window prefs in loader_settings.json only"),
                        checked = resetUiSettingsOnly,
                        onCheckedChange = { resetUiSettingsOnly = it }
                    )

                    // Explicit protected data assurance card
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = ext.successContainer.copy(alpha = if (ext.isDark) 0.14f else 0.10f),
                        border = BorderStroke(1.dp, ext.success.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tr("Ваши данные защищены", "User Data Protected"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.success
                                )
                                Text(
                                    text = tr(
                                        "Именованные конфиги (configs/*.json), friends.json и waypoints.json остаются нетронутыми.",
                                        "Named configs (configs/*.json), friends.json, and waypoints.json are always preserved."
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Fixed bottom cleanup button (never clipped!)
                OutlinedButton(
                    onClick = {
                        if (resetUiSettingsOnly) {
                            confirmResetUiDialog = true
                        } else {
                            controller.runSafeMaintenance(
                                cleanTempAndFlags = cleanTempAndFlags,
                                resetUiSettingsOnly = false
                            )
                        }
                    },
                    enabled = cleanTempAndFlags || resetUiSettingsOnly,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand)
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tr("Выполнить очистку", "Run Safe Cleanup"),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (confirmResetUiDialog) {
        AlertDialog(
            onDismissRequest = { confirmResetUiDialog = false },
            title = { Text(tr("Сбросить UI-настройки лаунчера?", "Reset launcher UI settings?")) },
            text = {
                Text(
                    tr(
                        "Будут сброшены только настройки интерфейса лаунчера (loader_settings.json). Все ваши профили игры, друзья и метки останутся на месте.",
                        "Only launcher UI preferences (loader_settings.json) will be reset. All your named game configs, friends, and waypoints will be preserved."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmResetUiDialog = false
                        controller.runSafeMaintenance(cleanTempAndFlags, true)
                    }
                ) {
                    Text(tr("Продолжить", "Continue"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetUiDialog = false }) {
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
    val ext = LocalAetherColors.current
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.60f else 0.90f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AetherSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
