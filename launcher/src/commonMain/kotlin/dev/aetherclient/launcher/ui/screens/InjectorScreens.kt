package dev.aetherclient.launcher.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.model.GameInstanceInfo
import dev.aetherclient.launcher.core.model.GcPreset
import dev.aetherclient.launcher.core.model.InjectState
import dev.aetherclient.launcher.core.model.LaunchState
import dev.aetherclient.launcher.core.model.PostActionBehavior
import dev.aetherclient.launcher.ui.components.AetherAvatar
import dev.aetherclient.launcher.ui.components.AetherBanner
import dev.aetherclient.launcher.ui.components.AetherMotion
import dev.aetherclient.launcher.ui.components.AetherPrimaryButton
import dev.aetherclient.launcher.ui.components.AetherSegmentChip
import dev.aetherclient.launcher.ui.components.AetherSwitch
import dev.aetherclient.launcher.ui.components.BannerTone
import dev.aetherclient.launcher.ui.components.CompactTextInput
import dev.aetherclient.launcher.ui.components.ElasticActionChip
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.EmptyStateBlock
import dev.aetherclient.launcher.ui.components.LiquidGlassCard
import dev.aetherclient.launcher.ui.components.PillBadge
import dev.aetherclient.launcher.ui.components.StatusDot
import dev.aetherclient.launcher.ui.state.HomeActionMode
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.state.LoaderScreen
import dev.aetherclient.launcher.ui.theme.LocalAetherColors
import dev.aetherclient.launcher.ui.theme.tabularMono
import dev.aetherclient.launcher.ui.theme.tabularNums
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun BootstrapScreen(controller: LauncherController) {
    val state = controller.bootstrapState
    val isEn = controller.isEnglish
    val ext = LocalAetherColors.current

    val animatedProgress by animateFloatAsState(
        targetValue = state.progress.coerceIn(0f, 1f),
        animationSpec = tween(if (ext.reducedMotion) 0 else 220, easing = AetherMotion.EaseOutStrong)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 120.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AetherAvatar(size = 76.dp, cornerRadius = 20.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Aether Client",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        PillBadge(
            text = "Minecraft 1.21.11 · Fabric",
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            contentColor = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(24.dp))
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.stepTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${(animatedProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium.tabularMono(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(100.dp)),
                    strokeCap = StrokeCap.Round
                )
                Text(
                    text = state.stepDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (state.errorMessage != null) {
                    AetherBanner(
                        message = state.errorMessage,
                        tone = BannerTone.ERROR
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ElasticActionChip(
                            text = LauncherStrings.tr(isEn, "Повторить", "Retry"),
                            icon = Icons.Rounded.Refresh,
                            onClick = { controller.startBootstrap() },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                        ElasticActionChip(
                            text = LauncherStrings.tr(isEn, "Продолжить", "Continue"),
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { controller.continuePastBootstrapError() },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InjectorHomeScreen(controller: LauncherController) {
    val selectedProc = controller.selectedProcess
    val selectedInst = controller.selectedInstance
    val mode = controller.actionMode
    val injectState = controller.injectState
    val launchState = controller.launchState
    val settings = controller.settings
    val isEn = controller.isEnglish
    val ext = LocalAetherColors.current
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    var processMenuExpanded by remember { mutableStateOf(false) }
    var instanceMenuExpanded by remember { mutableStateOf(false) }
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var showTweaksPanel by remember { mutableStateOf(false) }
    var showModsDrawer by remember { mutableStateOf(false) }

    // Live session uptime clock (only ticks while session is active)
    var sessionElapsedSec by remember { mutableStateOf(0L) }
    LaunchedEffect(controller.sessionStartedAtMs) {
        val started = controller.sessionStartedAtMs
        if (started == null) {
            sessionElapsedSec = 0L
        } else {
            while (true) {
                sessionElapsedSec = ((System.currentTimeMillis() - started) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    LaunchedEffect(controller.instances.size, mode) {
        if (controller.instances.size <= 1 || mode != HomeActionMode.LAUNCH) instanceMenuExpanded = false
    }
    LaunchedEffect(controller.processes.size, mode) {
        if (controller.processes.size <= 1 || mode != HomeActionMode.INJECT) processMenuExpanded = false
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left primary column: Mode switch + Target selector + Instance/Session Summary + Primary CTA
        LiquidGlassCard(
            modifier = Modifier
                .weight(1.26f)
                .fillMaxHeight(),
            cornerRadius = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Scrollable body keeps bottom primary CTA always visible
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Mode Switcher Row + Refresh
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeSegmentButton(
                            label = tr("Запуск сборки", "Launch Instance"),
                            icon = Icons.Rounded.PlayArrow,
                            selected = mode == HomeActionMode.LAUNCH,
                            count = controller.instances.size.takeIf { it > 0 },
                            modifier = Modifier.weight(1f),
                            onClick = { controller.setHomeActionMode(HomeActionMode.LAUNCH) }
                        )
                        ModeSegmentButton(
                            label = tr("Инжект в игру", "Inject Running"),
                            icon = Icons.Rounded.Bolt,
                            selected = mode == HomeActionMode.INJECT,
                            count = controller.processes.size.takeIf { it > 0 },
                            modifier = Modifier.weight(1f),
                            onClick = { controller.setHomeActionMode(HomeActionMode.INJECT) }
                        )
                        ElasticIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = tr("Обновить (F5)", "Refresh (F5)"),
                            onClick = { controller.refreshEverythingNow() },
                            spinning = controller.isRefreshing,
                            size = 34.dp
                        )
                    }

                    // Target Selector Area
                    if (mode == HomeActionMode.LAUNCH) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            StatusDot(
                                color = when {
                                    selectedInst == null -> ext.warning
                                    selectedInst.isCompatible -> ext.success
                                    else -> ext.danger
                                },
                                size = 8.dp
                            )
                            Text(
                                text = when {
                                    selectedInst == null -> tr("Сборки Fabric не найдены", "No Fabric instances found")
                                    selectedInst.isCompatible && selectedInst.canDirectLaunch ->
                                        tr("Готово к запуску через ${selectedInst.launcherName}", "Ready via ${selectedInst.launcherName}")
                                    selectedInst.isCompatible ->
                                        tr("Обнаружено в ${selectedInst.launcherName} (инжект после старта)", "Found in ${selectedInst.launcherName} (hot-inject ready)")
                                    else -> tr("Несовместимая сборка — нужен Fabric 1.21.11", "Incompatible — requires Fabric 1.21.11")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (selectedInst != null) {
                            val chevronRotation by animateFloatAsState(
                                targetValue = if (instanceMenuExpanded) 180f else 0f,
                                animationSpec = tween(if (ext.reducedMotion) 0 else 180, easing = AetherMotion.EaseOutStrong)
                            )
                            Box {
                                Surface(
                                    onClick = { if (controller.instances.size > 1) instanceMenuExpanded = true },
                                    shape = RoundedCornerShape(11.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.72f else 0.96f),
                                    border = BorderStroke(1.dp, ext.cardBorder),
                                    modifier = if (controller.instances.size > 1) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = selectedInst.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                val loaderTag = if (selectedInst.isFabric) "Fabric" else "Vanilla"
                                                Text(
                                                    text = "${selectedInst.launcherName} · $loaderTag ${selectedInst.mcVersion}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                PillBadge(
                                                    text = if (selectedInst.isCompatible) tr("Совместимо", "Compatible") else tr("Не подходит", "Unsupported"),
                                                    containerColor = if (selectedInst.isCompatible) ext.successContainer else ext.dangerContainer,
                                                    contentColor = if (selectedInst.isCompatible) ext.success else ext.danger
                                                )
                                            }
                                        }
                                        if (controller.instances.size > 1) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                                            )
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = instanceMenuExpanded,
                                    onDismissRequest = { instanceMenuExpanded = false },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, ext.cardBorder)
                                ) {
                                    controller.instances.forEach { inst ->
                                        val loaderTag = if (inst.isFabric) "Fabric" else "Vanilla"
                                        val isSelected = inst.id == selectedInst.id
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        inst.name,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        "${inst.launcherName} · $loaderTag ${inst.mcVersion}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (inst.isCompatible) ext.success else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            trailingIcon = if (isSelected) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            onClick = {
                                                controller.selectInstance(inst.id)
                                                instanceMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = tr(
                                        "Создайте сборку Minecraft 1.21.11 с Fabric в Prism / Freesm / Modrinth, укажите свою папку в Настройках или переключитесь на «Инжект в игру».",
                                        "Create a Minecraft 1.21.11 Fabric instance in Prism / Freesm / Modrinth, set a custom folder in Settings, or switch to Inject Running."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(11.dp)
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            StatusDot(
                                color = when {
                                    selectedProc == null -> ext.warning
                                    selectedProc.isCompatible12111 -> ext.success
                                    else -> ext.warning
                                },
                                size = 8.dp
                            )
                            Text(
                                text = when {
                                    selectedProc == null -> tr("Ожидание запущенного Minecraft 1.21.11...", "Waiting for running Minecraft 1.21.11...")
                                    selectedProc.isCompatible12111 -> tr("Процесс Minecraft обнаружен", "Minecraft process detected")
                                    else -> tr("Обнаружен процесс JVM (проверьте Fabric 1.21.11)", "JVM process detected (verify Fabric 1.21.11)")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (selectedProc != null) {
                            val chevronRotation by animateFloatAsState(
                                targetValue = if (processMenuExpanded) 180f else 0f,
                                animationSpec = tween(if (ext.reducedMotion) 0 else 180, easing = AetherMotion.EaseOutStrong)
                            )
                            Box {
                                Surface(
                                    onClick = { if (controller.processes.size > 1) processMenuExpanded = true },
                                    shape = RoundedCornerShape(11.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.72f else 0.96f),
                                    border = BorderStroke(1.dp, ext.cardBorder),
                                    modifier = if (controller.processes.size > 1) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = selectedProc.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = selectedProc.subtitle,
                                                    style = MaterialTheme.typography.bodySmall.tabularMono(),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (!selectedProc.isCompatible12111) {
                                                    PillBadge(
                                                        text = tr("Не 1.21.11 Fabric", "Not 1.21.11 Fabric"),
                                                        containerColor = ext.warningContainer,
                                                        contentColor = ext.warning,
                                                        icon = Icons.Rounded.WarningAmber
                                                    )
                                                }
                                            }
                                        }
                                        if (controller.processes.size > 1) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                                            )
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = processMenuExpanded,
                                    onDismissRequest = { processMenuExpanded = false },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, ext.cardBorder)
                                ) {
                                    controller.processes.forEach { proc ->
                                        val isSelected = proc.pid == selectedProc.pid
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(proc.title, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold)
                                                    Text(proc.subtitle, style = MaterialTheme.typography.bodySmall.tabularMono())
                                                }
                                            },
                                            trailingIcon = if (isSelected) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            onClick = {
                                                controller.selectProcess(proc.pid)
                                                processMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = tr(
                                        "Запустите Minecraft 1.21.11 (Fabric) — процесс появится здесь автоматически в течение 2 секунд.",
                                        "Start Minecraft 1.21.11 (Fabric) — the process will appear here automatically within 2 seconds."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(11.dp)
                                )
                            }
                        }
                    }

                    // Rich Live Session / Instance Summary Card (replaces dead vertical void)
                    val isLiveSession = injectState is InjectState.Success
                    if (isLiveSession) {
                        val activePid = (injectState as InjectState.Success).pid
                        val attachKind = if (selectedProc?.hasPreAgent == true) "Pre-Agent" else "Attach API"
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = ext.successContainer.copy(alpha = if (ext.isDark) 0.16f else 0.12f),
                            border = BorderStroke(1.dp, ext.success.copy(alpha = 0.38f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        StatusDot(color = ext.success, size = 7.dp)
                                        Text(
                                            text = tr("Активная сессия", "Live Session"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        PillBadge(
                                            text = attachKind,
                                            containerColor = ext.successContainer,
                                            contentColor = ext.success
                                        )
                                    }
                                    Text(
                                        text = LauncherStrings.formatDuration(sessionElapsedSec),
                                        style = MaterialTheme.typography.labelMedium.tabularMono(),
                                        fontWeight = FontWeight.Bold,
                                        color = ext.success
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PillBadge(
                                        text = "PID $activePid",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                    PillBadge(
                                        text = controller.activeProfileName,
                                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.weight(1f))
                                    if (selectedInst != null) {
                                        ElasticIconButton(
                                            icon = Icons.Rounded.Description,
                                            contentDescription = "latest.log",
                                            onClick = { controller.openInstanceLatestLog(selectedInst) },
                                            size = 26.dp
                                        )
                                        ElasticIconButton(
                                            icon = Icons.Rounded.PhotoLibrary,
                                            contentDescription = tr("Скриншоты", "Screenshots"),
                                            onClick = { controller.openInstanceScreenshotsFolder(selectedInst) },
                                            size = 26.dp
                                        )
                                        ElasticIconButton(
                                            icon = Icons.Rounded.FolderOpen,
                                            contentDescription = tr("Папка сборки", "Instance Folder"),
                                            onClick = { controller.openInstanceFolder(selectedInst) },
                                            size = 26.dp
                                        )
                                    }
                                }
                            }
                        }
                    } else if (selectedInst != null) {
                        InstanceSummaryCard(
                            inst = selectedInst,
                            controller = controller,
                            showTweaks = showTweaksPanel,
                            onToggleTweaks = { showTweaksPanel = !showTweaksPanel },
                            onOpenModDrawer = {
                                controller.loadModsForSelectedInstance()
                                showModsDrawer = true
                            },
                            isEn = isEn
                        )
                    }

                    // Compact 2-tile runtime telemetry strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryTile(
                            label = tr("Агент SHA-256", "Agent SHA-256"),
                            value = if (controller.payloadExists) "${controller.payloadSizeLabel} · ${controller.payloadShaShort.take(8)}" else tr("Не найден", "Missing"),
                            ok = controller.payloadExists,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryTile(
                            label = tr("Среда JVM", "JVM Runtime"),
                            value = if (selectedProc != null) "PID ${selectedProc.pid}" else tr("Ожидание", "Standby"),
                            ok = selectedProc != null || controller.attachReady,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Expandable Semantic Status Banner
                    val errorMsg = when (mode) {
                        HomeActionMode.LAUNCH -> (launchState as? LaunchState.Error)?.message
                        HomeActionMode.INJECT -> (injectState as? InjectState.Error)?.message
                    }
                    val successMsg = when (mode) {
                        HomeActionMode.LAUNCH -> (launchState as? LaunchState.Started)?.let {
                            if (it.vanillaOnly) {
                                tr("Запущено (без Aether): ${it.instanceName}.", "Launched vanilla: ${it.instanceName}.")
                            } else {
                                tr("Запущено: ${it.instanceName}. Ожидание процесса игры...", "Launched ${it.instanceName}. Waiting for game process...")
                            }
                        }
                        HomeActionMode.INJECT -> if (injectState is InjectState.Success) {
                            tr("Активно в PID ${injectState.pid}. Меню в игре — Right Shift.", "Active in PID ${injectState.pid}. Press Right Shift in-game.")
                        } else null
                    }
                    AetherBanner(
                        message = errorMsg ?: successMsg,
                        tone = if (errorMsg != null) BannerTone.ERROR else BannerTone.SUCCESS,
                        onDismiss = if (errorMsg != null) ({ controller.dismissAllBanners() }) else null
                    )
                }

                // Bottom Primary CTA Row (ONE unambiguous Primary CTA + optional Vanilla icon button)
                val isBusy = when (mode) {
                    HomeActionMode.LAUNCH -> launchState is LaunchState.Launching
                    HomeActionMode.INJECT -> injectState is InjectState.Injecting
                }
                val isDone = when (mode) {
                    HomeActionMode.LAUNCH -> launchState is LaunchState.Started
                    HomeActionMode.INJECT -> injectState is InjectState.Success
                }
                val canAct = when (mode) {
                    HomeActionMode.LAUNCH -> selectedInst?.isCompatible == true && selectedInst.canDirectLaunch && controller.payloadExists && !isBusy && !isDone
                    HomeActionMode.INJECT -> selectedProc != null && controller.payloadExists && !isBusy && !isDone
                }

                val ctaIcon = when {
                    isDone -> Icons.Rounded.CheckCircle
                    !canAct -> Icons.Rounded.HourglassTop
                    mode == HomeActionMode.LAUNCH -> Icons.Rounded.PlayArrow
                    else -> Icons.Rounded.Bolt
                }
                val ctaLabel = when {
                    isBusy -> if (mode == HomeActionMode.LAUNCH) tr("Запускаем...", "Launching...") else tr("Подключаем...", "Injecting...")
                    isDone -> if (mode == HomeActionMode.LAUNCH) tr("Запущено с Aether", "Launched with Aether") else tr("Aether активен", "Aether Active")
                    mode == HomeActionMode.LAUNCH -> when {
                        canAct -> tr("Запустить с Aether", "Launch with Aether")
                        selectedInst != null && !selectedInst.isCompatible -> tr("Нужен Fabric 1.21.11", "Requires Fabric 1.21.11")
                        selectedInst != null && !selectedInst.canDirectLaunch -> tr("Используйте Инжект", "Use Inject Mode")
                        else -> tr("Выберите сборку", "No Instance Found")
                    }
                    else -> if (canAct) tr("Инжектить Aether", "Inject Aether") else tr("Ожидание игры...", "Waiting for Game...")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AetherPrimaryButton(
                        label = ctaLabel,
                        icon = ctaIcon,
                        enabled = canAct,
                        busy = isBusy,
                        done = isDone,
                        onClick = {
                            when (mode) {
                                HomeActionMode.LAUNCH -> controller.launchSelectedInstance(vanillaOnly = false)
                                HomeActionMode.INJECT -> controller.injectIntoSelected()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (mode == HomeActionMode.LAUNCH && selectedInst?.canDirectLaunch == true && !isBusy && !isDone) {
                        ElasticIconButton(
                            icon = Icons.Rounded.SportsEsports,
                            contentDescription = tr("Запустить без Aether (Vanilla)", "Launch Vanilla (without Aether)"),
                            onClick = { controller.launchSelectedInstance(vanillaOnly = true) },
                            size = 44.dp
                        )
                    }
                }
            }
        }

        // Right companion column: Inline Profile Switcher + Quick Options + Controls
        Column(
            modifier = Modifier
                .weight(0.74f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Active Profile Card with Inline Popover Switcher
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Активный профиль", "Active Profile"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PillBadge(
                                text = "${controller.profiles.size}",
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                            Box {
                                ElasticIconButton(
                                    icon = Icons.Rounded.SwapHoriz,
                                    contentDescription = tr("Быстрая смена профиля", "Quick switch profile"),
                                    onClick = { profileMenuExpanded = true },
                                    size = 24.dp
                                )
                                DropdownMenu(
                                    expanded = profileMenuExpanded,
                                    onDismissRequest = { profileMenuExpanded = false },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, ext.cardBorder)
                                ) {
                                    controller.profiles.forEach { prof ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        prof.name,
                                                        fontWeight = if (prof.isActive) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                    Text(
                                                        LauncherStrings.formatModulesCount(prof.enabledCount, isEn),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            trailingIcon = if (prof.isActive) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = ext.success, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            onClick = {
                                                controller.activateProfile(prof.name)
                                                profileMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        text = controller.activeProfileName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tr("Открыть конфиги и друзей →", "Manage configs & friends →"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { controller.navigateTo(LoaderScreen.PROFILES) }
                    )
                }
            }

            // Quick Behavior Toggles using bespoke compact desktop AetherSwitch
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = tr("Быстрые опции", "Quick Options"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    QuickToggleLine(
                        label = tr("Авто-инжект", "Auto-inject"),
                        checked = settings.autoInject,
                        onCheckedChange = { controller.updateSettings(settings.copy(autoInject = it)) }
                    )
                    QuickToggleLine(
                        label = tr("Сворачивать окно", "Minimize on start"),
                        checked = settings.effectivePostAction == PostActionBehavior.MINIMIZE,
                        onCheckedChange = { checked ->
                            controller.updateSettings(
                                settings.copy(
                                    postActionBehavior = if (checked) PostActionBehavior.MINIMIZE else PostActionBehavior.KEEP_OPEN
                                )
                            )
                        }
                    )
                    QuickToggleLine(
                        label = tr("Снимать -javaagent", "Auto-clean agent flag"),
                        checked = settings.autoCleanAgentAfterLaunch,
                        onCheckedChange = { controller.updateSettings(settings.copy(autoCleanAgentAfterLaunch = it)) }
                    )
                }
            }

            // In-Game Cheat Sheet + Folders
            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = tr("Управление в игре", "In-Game Controls"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        KeyHintRow("RShift", tr("Открыть меню", "Open ClickGUI"))
                        KeyHintRow("Ctrl+K", tr("Поиск и команды", "Spotlight"))
                        KeyHintRow(".help", tr("Чат-команды", "Chat commands"))
                        KeyHintRow(tr("СКМ", "MMB"), tr("Добавить друга", "Middle-click friend"))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ElasticActionChip(
                            text = tr("Папка", "Folder"),
                            icon = Icons.Rounded.FolderOpen,
                            onClick = { controller.openRootFolder() },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                        ElasticActionChip(
                            text = tr("Темы", "Themes"),
                            icon = Icons.Rounded.Tune,
                            onClick = { controller.navigateTo(LoaderScreen.SETTINGS) },
                            fillWidth = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Mod Toggle Drawer Dialog (.jar <-> .jar.disabled)
    if (showModsDrawer && selectedInst != null) {
        ModToggleDrawerDialog(
            instance = selectedInst,
            controller = controller,
            isEn = isEn,
            onDismiss = { showModsDrawer = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstanceSummaryCard(
    inst: GameInstanceInfo,
    controller: LauncherController,
    showTweaks: Boolean,
    onToggleTweaks: () -> Unit,
    onOpenModDrawer: () -> Unit,
    isEn: Boolean
) {
    val ext = LocalAetherColors.current
    val settings = controller.settings
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    val effectiveRamMb = if (settings.ramAllocationMb > 0) settings.ramAllocationMb else inst.detectedRamMb
    val ramLabel = if (effectiveRamMb != null && effectiveRamMb > 0) {
        String.format(java.util.Locale.ROOT, "%.1f GB RAM", effectiveRamMb / 1024.0)
    } else {
        tr("RAM: авто", "RAM: auto")
    }
    val gcLabel = when (settings.gcPreset) {
        GcPreset.PRESERVE -> "GC: Auto"
        GcPreset.G1GC -> "G1GC"
        GcPreset.GEN_ZGC -> "GenZGC"
    }

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.56f else 0.88f),
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top metadata badges: RAM, Mods count, GC preset, missing fabric-api warning
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                PillBadge(
                    text = ramLabel,
                    icon = Icons.Rounded.Memory,
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.primary
                )
                PillBadge(
                    text = LauncherStrings.formatModsCount(inst.modCount, isEn),
                    icon = Icons.Rounded.Extension,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                PillBadge(
                    text = gcLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (inst.isFabric && inst.modCount > 0 && !inst.hasFabricApi) {
                    PillBadge(
                        text = tr("Нет fabric-api", "No fabric-api"),
                        icon = Icons.Rounded.WarningAmber,
                        containerColor = ext.warningContainer,
                        contentColor = ext.warning
                    )
                }
                inst.perfModBadges.take(4).forEach { perfMod ->
                    PillBadge(
                        text = perfMod,
                        containerColor = ext.successContainer,
                        contentColor = ext.success
                    )
                }
            }

            // Quick Actions row: Mod Drawer, Mods Dir, Screenshots, Instance Dir, RAM/GC Tweaks
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AetherSegmentChip(
                    label = tr("Моды", "Mods"),
                    icon = Icons.Rounded.Extension,
                    selected = false,
                    onClick = onOpenModDrawer,
                    modifier = Modifier.weight(1f)
                )
                AetherSegmentChip(
                    label = tr("RAM / GC", "RAM / GC"),
                    icon = Icons.Rounded.Memory,
                    selected = showTweaks,
                    onClick = onToggleTweaks,
                    modifier = Modifier.weight(1f)
                )
                ElasticIconButton(
                    icon = Icons.Rounded.PhotoLibrary,
                    contentDescription = tr("Скриншоты", "Screenshots"),
                    onClick = { controller.openInstanceScreenshotsFolder(inst) },
                    size = 28.dp
                )
                ElasticIconButton(
                    icon = Icons.Rounded.FolderOpen,
                    contentDescription = tr("Папка сборки", "Instance Folder"),
                    onClick = { controller.openInstanceFolder(inst) },
                    size = 28.dp
                )
            }

            // Expandable RAM Slider & Java 21 GC Presets
            AnimatedVisibility(
                visible = showTweaks,
                enter = fadeIn(tween(150)) + expandVertically(tween(180, easing = AetherMotion.EaseOutStrong)),
                exit = fadeOut(tween(100)) + shrinkVertically(tween(130))
            ) {
                val maxSafeRamMb = ((controller.hostTotalRamMb * 0.6f).roundToInt() / 512 * 512)
                    .coerceIn(4096, 16384)
                val sliderSteps = ((maxSafeRamMb - 2048) / 512).coerceAtLeast(4)
                val sliderVal = if (settings.ramAllocationMb <= 0) 0f else settings.ramAllocationMb.coerceIn(2048, maxSafeRamMb).toFloat()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Выделение RAM", "RAM Allocation"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (settings.ramAllocationMb <= 0) {
                                tr("Как в сборке", "Use instance default")
                            } else {
                                "${settings.ramAllocationMb} MB / ${maxSafeRamMb / 1024} GB max"
                            },
                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = if (sliderVal == 0f) 1536f else sliderVal,
                        onValueChange = { raw ->
                            val snapped = if (raw < 1850f) 0 else ((raw / 512f).roundToInt() * 512).coerceIn(2048, maxSafeRamMb)
                            controller.updateSettings(settings.copy(ramAllocationMb = snapped))
                        },
                        valueRange = 1536f..maxSafeRamMb.toFloat(),
                        steps = sliderSteps,
                        modifier = Modifier.fillMaxWidth().height(24.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            GcPreset.PRESERVE to tr("Сохранить", "Preserve"),
                            GcPreset.G1GC to "G1GC",
                            GcPreset.GEN_ZGC to "GenZGC 21"
                        ).forEach { (preset, label) ->
                            AetherSegmentChip(
                                label = label,
                                selected = settings.gcPreset == preset,
                                onClick = { controller.updateSettings(settings.copy(gcPreset = preset)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModToggleDrawerDialog(
    instance: GameInstanceInfo,
    controller: LauncherController,
    isEn: Boolean,
    onDismiss: () -> Unit
) {
    val ext = LocalAetherColors.current
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)
    var query by remember { mutableStateOf("") }

    val filteredMods = remember(controller.instanceMods, query) {
        val q = query.trim()
        if (q.isEmpty()) controller.instanceMods
        else controller.instanceMods.filter {
            it.displayName.contains(q, ignoreCase = true) || it.fileName.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Моды сборки", "Instance Mods"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${instance.name} · ${LauncherStrings.formatModsCount(controller.instanceMods.count { it.enabled }, isEn)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ElasticIconButton(
                    icon = Icons.Rounded.FolderOpen,
                    contentDescription = tr("Открыть папку mods", "Open mods folder"),
                    onClick = { controller.openInstanceModsFolder(instance) },
                    size = 28.dp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.width(440.dp).heightIn(min = 240.dp, max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactTextInput(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = tr("Поиск модов...", "Search mods..."),
                    leadingIcon = Icons.Rounded.Search,
                    showClear = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filteredMods.isEmpty()) {
                    EmptyStateBlock(
                        icon = Icons.Rounded.Extension,
                        title = tr("Моды не найдены", "No mods found"),
                        subtitle = tr("Папка mods пуста или ничего не соответствует поиску.", "The mods directory is empty or no items match."),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(filteredMods, key = { it.fullPath }) { mod ->
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, ext.cardBorder),
                                modifier = Modifier.fillMaxWidth().animateItem()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = mod.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (mod.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${mod.fileName} · ${mod.sizeKb} KB",
                                            style = MaterialTheme.typography.labelSmall.tabularMono(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    AetherSwitch(
                                        checked = mod.enabled,
                                        onCheckedChange = { controller.toggleInstanceMod(mod) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Готово", "Done"))
            }
        }
    )
}

@Composable
private fun ModeSegmentButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    count: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalAetherColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && !ext.reducedMotion) 0.97f else 1f,
        animationSpec = tween(120, easing = AetherMotion.EaseOutStrong)
    )
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(150)
    )
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .height(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (count != null) {
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(fg.copy(alpha = 0.20f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = fg
                )
            }
        }
    }
}

@Composable
private fun QuickToggleLine(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        AetherSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun KeyHintRow(keyLabel: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = keyLabel,
                style = MaterialTheme.typography.labelSmall.tabularMono(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalAetherColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.58f else 0.90f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                StatusDot(color = if (ok) ext.success else ext.warning, size = 6.dp)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.tabularMono(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
