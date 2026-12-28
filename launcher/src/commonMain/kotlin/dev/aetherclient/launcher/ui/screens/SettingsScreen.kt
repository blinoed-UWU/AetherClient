package dev.aetherclient.launcher.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.model.PaletteStyleOption
import dev.aetherclient.launcher.core.model.PostActionBehavior
import dev.aetherclient.launcher.core.model.ReleaseChannel
import dev.aetherclient.launcher.core.update.UpdateInfo
import dev.aetherclient.launcher.core.update.UpdateManager
import dev.aetherclient.launcher.ui.components.AetherBanner
import dev.aetherclient.launcher.ui.components.AetherMotion
import dev.aetherclient.launcher.ui.components.AetherSegmentChip
import dev.aetherclient.launcher.ui.components.AetherSwitch
import dev.aetherclient.launcher.ui.components.AetherTooltip
import dev.aetherclient.launcher.ui.components.BannerTone
import dev.aetherclient.launcher.ui.components.CompactTextInput
import dev.aetherclient.launcher.ui.components.ElasticActionChip
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.LiquidGlassCard
import dev.aetherclient.launcher.ui.components.PillBadge
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.theme.AetherSeedPresets
import dev.aetherclient.launcher.ui.theme.LocalAetherColors
import dev.aetherclient.launcher.ui.theme.adaptiveOnAccent
import dev.aetherclient.launcher.ui.theme.formatHexColor
import dev.aetherclient.launcher.ui.theme.parseHexColor
import dev.aetherclient.launcher.ui.theme.tabularMono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Paths

@Composable
fun SettingsScreen(controller: LauncherController) {
    var confirmReset by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }

    val settings = controller.settings
    val isEn = controller.isEnglish
    val ext = LocalAetherColors.current
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    var hexDraft by remember(settings.seedColorHex) { mutableStateOf(formatHexColor(settings.seedColorHex)) }
    val parsedHex = remember(hexDraft) { parseHexColor(hexDraft) }
    val hexInvalid = hexDraft.isNotBlank() && parsedHex == null

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Column: Appearance, Custom Accent, Palette Style & Motion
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
                            AetherSegmentChip(
                                label = label,
                                selected = settings.language.equals(code, ignoreCase = true),
                                onClick = { controller.updateSettings(settings.copy(language = code)) }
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
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(tr("Тёмная тема", "Dark Theme"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            tr("Синхронизируется с ClickGUI", "Synced automatically with ClickGUI"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AetherSwitch(
                        checked = settings.darkMode,
                        onCheckedChange = { controller.updateSettings(settings.copy(darkMode = it)) }
                    )
                }

                // Accent swatches + Custom HEX Picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        tr("Акцентный цвет (синхр. с ClickGUI)", "Accent Color (synced with ClickGUI)"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AetherSeedPresets.forEach { preset ->
                            AccentSwatchCircle(
                                name = preset.name,
                                color = Color(preset.hex),
                                selected = settings.seedColorHex == preset.hex,
                                onClick = { controller.updateSettings(settings.copy(seedColorHex = preset.hex)) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(parsedHex?.let { Color(it) } ?: Color(settings.seedColorHex))
                                .border(1.dp, ext.cardBorder, CircleShape)
                        )
                        CompactTextInput(
                            value = hexDraft,
                            onValueChange = { if (it.length <= 7) hexDraft = it.uppercase() },
                            placeholder = "#7C5CFF",
                            isError = hexInvalid,
                            height = 30.dp,
                            onSubmit = {
                                parsedHex?.let { controller.updateSettings(settings.copy(seedColorHex = it)) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        AetherSegmentChip(
                            label = tr("Применить", "Apply"),
                            selected = parsedHex != null && parsedHex == settings.seedColorHex,
                            enabled = parsedHex != null && !hexInvalid,
                            onClick = {
                                parsedHex?.let { controller.updateSettings(settings.copy(seedColorHex = it)) }
                            }
                        )
                    }
                }

                // Palette Style (4 equal columns — zero orphan chip on row 2!)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("Стиль палитры", "Palette Style"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            tr("Только лаунчер", "Launcher only"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PaletteStyleOption.entries.forEach { style ->
                            AetherSegmentChip(
                                label = style.title,
                                selected = settings.paletteStyle == style,
                                onClick = { controller.updateSettings(settings.copy(paletteStyle = style)) },
                                horizontalPadding = 5.dp,
                                verticalPadding = 5.dp,
                                modifier = Modifier.weight((style.title.length + 2).toFloat())
                            )
                        }
                    }
                }

                // Reduced Motion toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(tr("Меньше анимаций", "Reduced Motion"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            tr("Отключает переходы и масштаб (доступность)", "Minimizes transitions & spring motion"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AetherSwitch(
                        checked = settings.reducedMotion,
                        onCheckedChange = { controller.updateSettings(settings.copy(reducedMotion = it)) }
                    )
                }

                // Live Mini-ClickGUI Theme Preview Strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.72f else 0.96f),
                    border = BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Text(
                                    text = tr("Превью ClickGUI", "ClickGUI Preview"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = formatHexColor(settings.seedColorHex),
                                style = MaterialTheme.typography.labelSmall.tabularMono(),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = if (ext.isDark) 0.16f else 0.11f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ESP",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp, 9.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(0.8.dp, ext.cardBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "HUD",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp, 9.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.outlineVariant)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right Column: Desktop Ergonomics, Paths, OTA Updater & Pinned Bottom Reset
        LiquidGlassCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.5.dp)
                ) {
                    Text(
                        text = tr("Лоадер и обновления", "Loader & Updates"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    // Post-Action Behavior (Keep / Minimize / Hide to Tray / Close)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            tr("После запуска / инжекта", "After Launch / Inject"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                PostActionBehavior.KEEP_OPEN to tr("Открыт", "Keep"),
                                PostActionBehavior.MINIMIZE to tr("Свернуть", "Minimize"),
                                PostActionBehavior.HIDE_TO_TRAY to tr("В трей", "Tray"),
                                PostActionBehavior.CLOSE to tr("Закрыть", "Close")
                            ).forEach { (behavior, label) ->
                                AetherSegmentChip(
                                    label = label,
                                    selected = settings.effectivePostAction == behavior,
                                    onClick = { controller.updateSettings(settings.copy(postActionBehavior = behavior)) },
                                    horizontalPadding = 5.dp,
                                    verticalPadding = 4.5.dp,
                                    modifier = Modifier.weight((label.length + 2).toFloat())
                                )
                            }
                        }
                    }

                    // Show all JVMs + Auto-Inject Delay
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("Все процессы Java", "Show all Java processes"),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        AetherSwitch(
                            checked = settings.showAllJvmProcesses,
                            onCheckedChange = { controller.updateSettings(settings.copy(showAllJvmProcesses = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("Задержка авто-инжекта", "Auto-inject delay"),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            ElasticIconButton(
                                icon = Icons.Rounded.Remove,
                                contentDescription = "-",
                                enabled = settings.autoInjectDelaySec > 0,
                                onClick = {
                                    controller.updateSettings(settings.copy(autoInjectDelaySec = (settings.autoInjectDelaySec - 1).coerceAtLeast(0)))
                                },
                                size = 22.dp
                            )
                            Text(
                                text = "${settings.autoInjectDelaySec}s",
                                style = MaterialTheme.typography.labelMedium.tabularMono(),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(24.dp)
                            )
                            ElasticIconButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = "+",
                                enabled = settings.autoInjectDelaySec < 10,
                                onClick = {
                                    controller.updateSettings(settings.copy(autoInjectDelaySec = (settings.autoInjectDelaySec + 1).coerceAtMost(10)))
                                },
                                size = 22.dp
                            )
                        }
                    }

                    // Custom Agent JAR Path with Browse + Clear + Supporting Error Text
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

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            tr("Свой путь к aether-agent.jar", "Custom aether-agent.jar path"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactTextInput(
                                value = pathText,
                                onValueChange = {
                                    pathText = it
                                    controller.updateSettings(settings.copy(customAgentPath = it))
                                },
                                placeholder = tr("По умолчанию (встроенный агент)", "Default (embedded agent)"),
                                isError = customPathInvalid,
                                showClear = true,
                                height = 26.dp,
                                modifier = Modifier.weight(1f)
                            )
                            ElasticIconButton(
                                icon = Icons.Rounded.FolderOpen,
                                contentDescription = tr("Выбрать .jar файл", "Browse .jar file"),
                                onClick = { controller.browseCustomAgentPath() },
                                size = 26.dp
                            )
                        }
                        if (customPathInvalid) {
                            Text(
                                text = tr("Файл не найден — используется встроенный агент.", "File not found — falling back to embedded agent."),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.danger
                            )
                        }
                    }

                    // Custom Instances Directory (for portable Prism / Freesm / Modrinth)
                    var instDirText by remember { mutableStateOf(settings.customInstancesDir) }
                    LaunchedEffect(settings.customInstancesDir) {
                        if (instDirText != settings.customInstancesDir) instDirText = settings.customInstancesDir
                    }
                    val trimmedInstDir = instDirText.trim()
                    val parsedInstDir = remember(trimmedInstDir) {
                        if (trimmedInstDir.isNotEmpty()) runCatching { Paths.get(trimmedInstDir) }.getOrNull() else null
                    }
                    val instDirExists by produceState(initialValue = true, key1 = parsedInstDir) {
                        value = if (parsedInstDir == null) false else withContext(Dispatchers.IO) {
                            Files.isDirectory(parsedInstDir)
                        }
                    }
                    val instDirInvalid = trimmedInstDir.isNotEmpty() && (parsedInstDir == null || !instDirExists)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            tr("Папка сборок (portable / своя)", "Custom Instances Folder"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactTextInput(
                                value = instDirText,
                                onValueChange = {
                                    instDirText = it
                                    controller.updateSettings(settings.copy(customInstancesDir = it))
                                },
                                placeholder = tr("Автопоиск Prism / Freesm / Modrinth", "Auto-detect Prism / Freesm / Modrinth"),
                                isError = instDirInvalid,
                                showClear = true,
                                height = 26.dp,
                                modifier = Modifier.weight(1f)
                            )
                            ElasticIconButton(
                                icon = Icons.Rounded.FolderOpen,
                                contentDescription = tr("Выбрать папку сборок", "Browse instances directory"),
                                onClick = { controller.browseCustomInstancesDir() },
                                size = 26.dp
                            )
                        }
                        if (instDirInvalid) {
                            Text(
                                text = tr("Папка не найдена — проверьте путь.", "Directory not found — check the path."),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.danger
                            )
                        }
                    }

                    // OTA Updates Card with Channel Toggle, Auto-Check & Full Changelog Dialog
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.60f else 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "v${UpdateManager.CURRENT_VERSION}",
                                        style = MaterialTheme.typography.labelLarge.tabularMono(),
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (controller.updateInfo?.isAvailable == true) {
                                        PillBadge(
                                            text = "v${controller.updateInfo?.version}",
                                            containerColor = ext.successContainer,
                                            contentColor = ext.success
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    AetherSegmentChip(
                                        label = "Stable",
                                        selected = settings.releaseChannel == ReleaseChannel.STABLE,
                                        onClick = { controller.updateSettings(settings.copy(releaseChannel = ReleaseChannel.STABLE)) },
                                        horizontalPadding = 7.dp,
                                        verticalPadding = 4.dp
                                    )
                                    AetherSegmentChip(
                                        label = "Beta",
                                        selected = settings.releaseChannel == ReleaseChannel.BETA,
                                        onClick = { controller.updateSettings(settings.copy(releaseChannel = ReleaseChannel.BETA)) },
                                        horizontalPadding = 7.dp,
                                        verticalPadding = 4.dp
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    tr("Проверять при запуске", "Check updates on startup"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AetherSwitch(
                                    checked = settings.autoCheckUpdates,
                                    onCheckedChange = { controller.updateSettings(settings.copy(autoCheckUpdates = it)) }
                                )
                            }

                            if (controller.updateBanner != null) {
                                AetherBanner(
                                    message = controller.updateBanner,
                                    tone = BannerTone.INFO,
                                    onDismiss = { controller.dismissUpdateBanner() }
                                )
                            }

                            if (controller.isDownloadingUpdate) {
                                val animProg by animateFloatAsState(
                                    targetValue = controller.updateProgress.coerceIn(0f, 1f),
                                    animationSpec = tween(if (ext.reducedMotion) 0 else 180)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    LinearProgressIndicator(
                                        progress = { animProg },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(100.dp)),
                                        strokeCap = StrokeCap.Round
                                    )
                                    val dlLabel = if (controller.updateTotalBytes > 0) {
                                        "${FileIoUtils.formatFileSize(controller.updateDownloadedBytes)} / ${FileIoUtils.formatFileSize(controller.updateTotalBytes)}"
                                    } else {
                                        "${(animProg * 100).toInt()}%"
                                    }
                                    Text(
                                        text = dlLabel,
                                        style = MaterialTheme.typography.labelSmall.tabularMono(),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ElasticActionChip(
                                    text = if (controller.isCheckingUpdate) tr("Проверка...", "Checking...") else tr("Проверить", "Check"),
                                    icon = Icons.Rounded.SystemUpdateAlt,
                                    enabled = !controller.isCheckingUpdate && !controller.isDownloadingUpdate,
                                    onClick = { controller.checkForUpdates(silent = false) },
                                    fillWidth = true,
                                    modifier = Modifier.weight(1f)
                                )

                                if (controller.updateInfo != null) {
                                    ElasticIconButton(
                                        icon = Icons.AutoMirrored.Rounded.Article,
                                        contentDescription = tr("Список изменений", "View Changelog"),
                                        onClick = {
                                            controller.markUpdateRead()
                                            showChangelogDialog = true
                                        },
                                        size = 28.dp
                                    )
                                }

                                if (controller.updateInfo?.isAvailable == true) {
                                    ElasticActionChip(
                                        text = if (controller.isDownloadingUpdate) "${(controller.updateProgress * 100).toInt()}%" else tr("Скачать", "Download"),
                                        icon = Icons.Rounded.Download,
                                        enabled = !controller.isDownloadingUpdate,
                                        onClick = { controller.downloadAndApplyUpdate() },
                                        fillWidth = true,
                                        modifier = Modifier.weight(0.95f)
                                    )
                                }
                            }
                        }
                    }

                    if (controller.configResetBanner != null) {
                        AetherBanner(
                            message = controller.configResetBanner,
                            tone = BannerTone.SUCCESS,
                            onDismiss = { controller.dismissConfigResetBanner() }
                        )
                    }
                }

                // Pinned Bottom Actions Row (never clipped!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ElasticActionChip(
                        text = "Payloads",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = { controller.openPayloadsFolder() },
                        fillWidth = true,
                        modifier = Modifier.weight(1f)
                    )
                    ElasticActionChip(
                        text = tr("Сброс client.json", "Reset client.json"),
                        icon = Icons.Rounded.RestartAlt,
                        onClick = { confirmReset = true },
                        fillWidth = true,
                        modifier = Modifier.weight(1.2f)
                    )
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
                    Text(tr("Сбросить", "Reset"), color = ext.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(tr("Отмена", "Cancel"))
                }
            }
        )
    }

    if (showChangelogDialog) {
        controller.updateInfo?.let { info ->
            ChangelogDialog(
                info = info,
                isEn = isEn,
                isDownloading = controller.isDownloadingUpdate,
                onDownload = {
                    showChangelogDialog = false
                    controller.downloadAndApplyUpdate()
                },
                onOpenGithub = { controller.openUpdateReleasePage() },
                onDismiss = { showChangelogDialog = false }
            )
        }
    }
}

@Composable
private fun AccentSwatchCircle(
    name: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalAetherColors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            ext.reducedMotion -> 1f
            pressed -> 0.93f
            hovered -> 1.09f
            else -> 1f
        },
        animationSpec = tween(135, easing = AetherMotion.EaseOutStrong)
    )
    val ringWidth by animateDpAsState(
        targetValue = if (selected) 2.2.dp else if (hovered) 1.2.dp else 0.dp,
        animationSpec = tween(140)
    )
    val checkTint = adaptiveOnAccent(color)

    AetherTooltip(text = name) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(color)
                .border(
                    width = ringWidth,
                    color = if (selected || hovered) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    shape = CircleShape
                )
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = name,
                    tint = checkTint,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun ChangelogDialog(
    info: UpdateInfo,
    isEn: Boolean,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onOpenGithub: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalAetherColors.current
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "AetherClient v${info.version}",
                        style = MaterialTheme.typography.titleMedium.tabularMono(),
                        fontWeight = FontWeight.Bold
                    )
                    PillBadge(
                        text = if (info.isPrerelease) "Pre-release" else "Stable",
                        containerColor = if (info.isPrerelease) ext.warningContainer else ext.successContainer,
                        contentColor = if (info.isPrerelease) ext.warning else ext.success
                    )
                }
                if (info.publishedAt.isNotBlank()) {
                    Text(
                        text = info.publishedAt,
                        style = MaterialTheme.typography.labelSmall.tabularMono(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.width(440.dp).heightIn(min = 120.dp, max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (info.assetSizeBytes > 0) {
                    Text(
                        text = "${tr("Размер JAR:", "JAR Size:")} ${FileIoUtils.formatFileSize(info.assetSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall.tabularMono(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(11.dp)
                    ) {
                        Text(
                            text = info.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onOpenGithub) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("GitHub")
                }
                if (info.isAvailable && !isDownloading) {
                    TextButton(onClick = onDownload) {
                        Text(tr("Скачать", "Download"), fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(tr("Закрыть", "Close"))
                }
            }
        }
    )
}
