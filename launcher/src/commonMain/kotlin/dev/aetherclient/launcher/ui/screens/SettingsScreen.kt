package dev.aetherclient.launcher.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aetherclient.launcher.core.model.PaletteStyleOption
import dev.aetherclient.launcher.core.update.UpdateManager
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.LiquidGlassCard
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.theme.AetherSeedPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Paths

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(controller: LauncherController) {
    var confirmReset by remember { mutableStateOf(false) }
    val settings = controller.settings
    val isEn = settings.language.equals("EN", ignoreCase = true)
    fun tr(ru: String, en: String): String = if (isEn) en else ru

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Column: Appearance & Language
        LiquidGlassCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Text(
                    text = tr("Внешний вид и язык", "Appearance & Language"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Language switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Язык", "Language"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("RU" to "Русский", "EN" to "English").forEach { (code, label) ->
                            FilterChip(
                                selected = settings.language.equals(code, ignoreCase = true),
                                onClick = { controller.updateSettings(settings.copy(language = code)) },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }

                // Dark Mode switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(tr("Тёмная тема", "Dark Theme"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            tr("Синхронизируется с ClickGUI", "Synced automatically with ClickGUI"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.darkMode,
                        onCheckedChange = { controller.updateSettings(settings.copy(darkMode = it)) }
                    )
                }

                // Accent swatches
                Text(tr("Акцентный цвет", "Accent Color"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AetherSeedPresets.forEach { preset ->
                        val selected = settings.seedColorHex == preset.hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(preset.hex))
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { controller.updateSettings(settings.copy(seedColorHex = preset.hex)) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = preset.name, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Palette Style
                Text(tr("Стиль палитры", "Palette Style"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PaletteStyleOption.entries.forEach { style ->
                        FilterChip(
                            selected = settings.paletteStyle == style,
                            onClick = { controller.updateSettings(settings.copy(paletteStyle = style)) },
                            label = { Text(style.title, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        // Right Column: Loader, Custom Payload, Updates & Safe Reset
        LiquidGlassCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = tr("Лоадер и обновления", "Loader & Updates"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Show all JVMs switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(tr("Все процессы Java", "Show all Java processes"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            tr("Для ручного выбора нестандартных JVM", "For manually picking non-standard JVMs"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.showAllJvmProcesses,
                        onCheckedChange = { controller.updateSettings(settings.copy(showAllJvmProcesses = it)) }
                    )
                }

                // Custom Agent JAR path
                var pathText by remember { mutableStateOf(settings.customAgentPath) }
                LaunchedEffect(settings.customAgentPath) {
                    if (pathText != settings.customAgentPath) pathText = settings.customAgentPath
                }
                val trimmedCustom = pathText.trim()
                val parsedCustom = remember(trimmedCustom) {
                    if (trimmedCustom.isNotEmpty()) runCatching { Paths.get(trimmedCustom) }.getOrNull() else null
                }
                val customPathExists by produceState(initialValue = true, key1 = parsedCustom) {
                    value = if (parsedCustom == null) false else withContext(Dispatchers.IO) {
                        Files.isRegularFile(parsedCustom)
                    }
                }
                val customPathInvalid = trimmedCustom.isNotEmpty() && (parsedCustom == null || !customPathExists)

                OutlinedTextField(
                    value = pathText,
                    onValueChange = {
                        pathText = it
                        controller.updateSettings(settings.copy(customAgentPath = it))
                    },
                    label = { Text(tr("Свой путь к aether-agent.jar", "Custom aether-agent.jar path"), style = MaterialTheme.typography.labelSmall) },
                    isError = customPathInvalid,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )

                // OTA Updates
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.60f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr("Версия v${UpdateManager.CURRENT_VERSION}", "Version v${UpdateManager.CURRENT_VERSION}"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text("GitHub Releases", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        controller.updateBanner?.let { banner ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = banner,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                ElasticIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    onClick = { controller.dismissUpdateBanner() },
                                    size = 20.dp
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { controller.checkForUpdates(silent = false) },
                                enabled = !controller.isCheckingUpdate && !controller.isDownloadingUpdate,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    if (controller.isCheckingUpdate) tr("Проверка...", "Checking...")
                                    else tr("Обновления", "Check Updates"),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }

                            if (controller.updateInfo?.isAvailable == true) {
                                OutlinedButton(
                                    onClick = { controller.downloadAndApplyUpdate() },
                                    enabled = !controller.isDownloadingUpdate,
                                    shape = RoundedCornerShape(9.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (controller.isDownloadingUpdate) "${(controller.updateProgress * 100).toInt()}%"
                                        else tr("Скачать", "Download"),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                // Safe Config Reset banner + buttons
                controller.configResetBanner?.let { msg ->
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
                            Text(msg, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            ElasticIconButton(
                                icon = Icons.Rounded.Close,
                                contentDescription = "Close",
                                onClick = { controller.dismissConfigResetBanner() },
                                size = 20.dp
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { controller.openPayloadsFolder() },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Payloads", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { confirmReset = true },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(tr("Сбросить", "Reset"), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(tr("Сбросить активный конфиг?", "Reset active config?")) },
            text = {
                Text(
                    tr(
                        "Будет удалён только текущий файл client.json. Все ваши сохранённые именованные профили останутся на месте.",
                        "Only the active client.json file will be reset to factory defaults. All your saved named profiles will be preserved."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    controller.resetClientConfig()
                }) {
                    Text(tr("Сбросить", "Reset"), color = Color(0xFFF43F5E))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(tr("Отмена", "Cancel"))
                }
            }
        )
    }
}
