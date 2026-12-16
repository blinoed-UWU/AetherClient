package dev.aetherclient.launcher.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aetherclient.launcher.core.model.InjectState
import dev.aetherclient.launcher.core.model.LaunchState
import dev.aetherclient.launcher.ui.components.AetherAvatar
import dev.aetherclient.launcher.ui.components.ElasticActionChip
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.LiquidGlassCard
import dev.aetherclient.launcher.ui.components.PillBadge
import dev.aetherclient.launcher.ui.components.StatusDot
import dev.aetherclient.launcher.ui.state.HomeActionMode
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.state.LoaderScreen

@Composable
fun BootstrapScreen(controller: LauncherController) {
    val state = controller.bootstrapState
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
                        text = "${(state.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { state.progress },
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun InjectorHomeScreen(controller: LauncherController) {
    val selectedProc = controller.selectedProcess
    val selectedInst = controller.selectedInstance
    val mode = controller.actionMode
    val injectState = controller.injectState
    val launchState = controller.launchState
    val settings = controller.settings
    val isEn = settings.language.equals("EN", ignoreCase = true)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    fun tr(ru: String, en: String): String = if (isEn) en else ru

    var processMenuExpanded by remember { mutableStateOf(false) }
    var instanceMenuExpanded by remember { mutableStateOf(false) }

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
        // Left primary column: Mode switch + Target selector + Status + Single Primary CTA
        LiquidGlassCard(
            modifier = Modifier
                .weight(1.22f)
                .fillMaxHeight(),
            cornerRadius = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            contentDescription = tr("Обновить", "Refresh"),
                            onClick = { controller.refreshEverythingNow() },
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
                                    selectedInst == null -> Color(0xFFF59E0B)
                                    selectedInst.isCompatible -> Color(0xFF10B981)
                                    else -> Color(0xFFF43F5E)
                                },
                                size = 8.dp
                            )
                            Text(
                                text = when {
                                    selectedInst == null -> tr("Сборки Prism / Freesm / MultiMC не найдены", "No Prism / Freesm / MultiMC instances found")
                                    selectedInst.isCompatible -> tr("Готово к запуску через ${selectedInst.launcherName}", "Ready via ${selectedInst.launcherName}")
                                    else -> tr("Несовместимая сборка — нужен Fabric 1.21.11", "Incompatible — requires Fabric 1.21.11")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (selectedInst != null) {
                            Box {
                                Surface(
                                    onClick = { if (controller.instances.size > 1) instanceMenuExpanded = true },
                                    shape = RoundedCornerShape(11.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (isDark) 0.72f else 0.96f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.09f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                PillBadge(
                                                    text = if (selectedInst.isCompatible) tr("Совместимо", "Compatible") else tr("Не подходит", "Unsupported"),
                                                    containerColor = if (selectedInst.isCompatible) Color(0x2210B981) else Color(0x22F43F5E),
                                                    contentColor = if (selectedInst.isCompatible) Color(0xFF10B981) else Color(0xFFF43F5E)
                                                )
                                            }
                                        }
                                        if (controller.instances.size > 1) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = instanceMenuExpanded,
                                    onDismissRequest = { instanceMenuExpanded = false }
                                ) {
                                    controller.instances.forEach { inst ->
                                        val loaderTag = if (inst.isFabric) "Fabric" else "Vanilla"
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(inst.name, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        "${inst.launcherName} · $loaderTag ${inst.mcVersion}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (inst.isCompatible) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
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
                                        "Создайте сборку Minecraft 1.21.11 с Fabric в PrismLauncher / FreesmLauncher, либо запустите игру вручную и переключитесь на «Инжект в игру».",
                                        "Create a Minecraft 1.21.11 Fabric instance in PrismLauncher / FreesmLauncher, or start the game manually and switch to Inject Running."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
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
                                    selectedProc == null -> Color(0xFFF59E0B)
                                    selectedProc.isCompatible12111 -> Color(0xFF10B981)
                                    else -> Color(0xFFF59E0B)
                                },
                                size = 8.dp
                            )
                            Text(
                                text = when {
                                    selectedProc == null -> tr("Ожидание запущенного Minecraft 1.21.11...", "Waiting for running Minecraft 1.21.11...")
                                    selectedProc.isCompatible12111 -> tr("Процесс Minecraft обнаружен", "Minecraft process detected")
                                    else -> tr("Обнаружен процесс JVM (проверьте версию 1.21.11 Fabric)", "JVM process detected (verify Fabric 1.21.11)")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (selectedProc != null) {
                            Box {
                                Surface(
                                    onClick = { if (controller.processes.size > 1) processMenuExpanded = true },
                                    shape = RoundedCornerShape(11.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (isDark) 0.72f else 0.96f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!selectedProc.isCompatible12111) {
                                                    PillBadge(
                                                        text = tr("Не 1.21.11 Fabric", "Not 1.21.11 Fabric"),
                                                        containerColor = Color(0x22F59E0B),
                                                        contentColor = Color(0xFFF59E0B),
                                                        icon = Icons.Rounded.WarningAmber
                                                    )
                                                }
                                            }
                                        }
                                        if (controller.processes.size > 1) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = processMenuExpanded,
                                    onDismissRequest = { processMenuExpanded = false }
                                ) {
                                    controller.processes.forEach { proc ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(proc.title, fontWeight = FontWeight.SemiBold)
                                                    Text(proc.subtitle, style = MaterialTheme.typography.bodySmall)
                                                }
                                            },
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
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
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

                    // Semantic status banner
                    val errorMsg = when (mode) {
                        HomeActionMode.LAUNCH -> (launchState as? LaunchState.Error)?.message
                        HomeActionMode.INJECT -> (injectState as? InjectState.Error)?.message
                    }
                    val successMsg = when (mode) {
                        HomeActionMode.LAUNCH -> (launchState as? LaunchState.Started)?.let {
                            tr("Запущено: ${it.instanceName}. Меню в игре — Right Shift.", "Launched ${it.instanceName}. Menu — Right Shift.")
                        }
                        HomeActionMode.INJECT -> if (injectState is InjectState.Success) {
                            tr("Активно в PID ${injectState.pid}. Меню в игре — Right Shift.", "Active in PID ${injectState.pid}. Press Right Shift in-game.")
                        } else null
                    }

                    AnimatedVisibility(visible = errorMsg != null || successMsg != null) {
                        val isErr = errorMsg != null
                        val tint = if (isErr) Color(0xFFF43F5E) else Color(0xFF10B981)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tint.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isErr) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = errorMsg ?: successMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // ONE unambiguous Primary CTA Button
                val isBusy = when (mode) {
                    HomeActionMode.LAUNCH -> launchState is LaunchState.Launching
                    HomeActionMode.INJECT -> injectState is InjectState.Injecting
                }
                val isDone = when (mode) {
                    HomeActionMode.LAUNCH -> launchState is LaunchState.Started
                    HomeActionMode.INJECT -> injectState is InjectState.Success
                }
                val canAct = when (mode) {
                    HomeActionMode.LAUNCH -> selectedInst?.isCompatible == true && controller.payloadExists && !isBusy && !isDone
                    HomeActionMode.INJECT -> selectedProc != null && controller.payloadExists && !isBusy && !isDone
                }

                val btnColor by animateColorAsState(
                    targetValue = when {
                        isDone -> Color(0xFF10B981)
                        canAct -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    animationSpec = tween(160)
                )
                val btnContentColor = when {
                    isDone -> Color.White
                    canAct -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Button(
                    onClick = {
                        when (mode) {
                            HomeActionMode.LAUNCH -> controller.launchSelectedInstance()
                            HomeActionMode.INJECT -> controller.injectIntoSelected()
                        }
                    },
                    enabled = canAct,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = btnColor,
                        contentColor = btnContentColor,
                        disabledContainerColor = btnColor,
                        disabledContentColor = btnContentColor
                    )
                ) {
                    AnimatedContent(
                        targetState = Triple(mode, isBusy, isDone),
                        transitionSpec = { fadeIn(tween(130)) togetherWith fadeOut(tween(100)) }
                    ) { (m, busy, done) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when {
                                busy -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = btnContentColor
                                    )
                                    Text(
                                        text = if (m == HomeActionMode.LAUNCH) tr("Запускаем...", "Launching...") else tr("Подключаем...", "Injecting..."),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                done -> {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (m == HomeActionMode.LAUNCH) tr("Запущено с Aether", "Launched with Aether") else tr("Aether активен", "Aether Active"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                else -> {
                                    val icon = when {
                                        !canAct -> Icons.Rounded.HourglassTop
                                        m == HomeActionMode.LAUNCH -> Icons.Rounded.PlayArrow
                                        else -> Icons.Rounded.Bolt
                                    }
                                    val label = when (m) {
                                        HomeActionMode.LAUNCH -> when {
                                            canAct -> tr("Запустить с Aether", "Launch with Aether")
                                            selectedInst != null && !selectedInst.isCompatible -> tr("Нужен Fabric 1.21.11", "Requires Fabric 1.21.11")
                                            else -> tr("Выберите сборку", "No Instance Found")
                                        }
                                        HomeActionMode.INJECT -> if (canAct) tr("Инжектить Aether", "Inject Aether") else tr("Ожидание игры...", "Waiting for Game...")
                                    }
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right companion column: Active Profile + Quick Toggles + Shortcuts
        Column(
            modifier = Modifier
                .weight(0.78f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Active Profile Card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { controller.navigateTo(LoaderScreen.PROFILES) }
            ) {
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
                        PillBadge(
                            text = "${controller.profiles.size}",
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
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
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Quick Behavior Toggles
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                        checked = settings.minimizeAfterInject,
                        onCheckedChange = { controller.updateSettings(settings.copy(minimizeAfterInject = it)) }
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
                            modifier = Modifier.weight(1f)
                        )
                        ElasticActionChip(
                            text = tr("Темы", "Themes"),
                            icon = Icons.Rounded.Tune,
                            onClick = { controller.navigateTo(LoaderScreen.SETTINGS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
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
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(150)
    )
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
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
            overflow = TextOverflow.Ellipsis
        )
        if (count != null) {
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(fg.copy(alpha = 0.18f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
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
            .height(32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Switch(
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
                style = MaterialTheme.typography.labelSmall,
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
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                StatusDot(color = if (ok) Color(0xFF10B981) else Color(0xFFF59E0B), size = 6.dp)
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
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
