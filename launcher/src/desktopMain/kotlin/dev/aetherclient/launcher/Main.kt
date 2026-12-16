package dev.aetherclient.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.aetherclient.launcher.core.update.UpdateManager
import dev.aetherclient.launcher.resources.Res
import dev.aetherclient.launcher.resources.aether_logo
import dev.aetherclient.launcher.ui.components.AetherAvatar
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.LiquidGlassBackground
import dev.aetherclient.launcher.ui.components.PillBadge
import dev.aetherclient.launcher.ui.components.StatusDot
import dev.aetherclient.launcher.ui.screens.BootstrapScreen
import dev.aetherclient.launcher.ui.screens.DiagnosticsScreen
import dev.aetherclient.launcher.ui.screens.InjectorHomeScreen
import dev.aetherclient.launcher.ui.screens.ProfilesScreen
import dev.aetherclient.launcher.ui.screens.SettingsScreen
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.state.LoaderScreen
import dev.aetherclient.launcher.ui.theme.AetherTheme
import org.jetbrains.compose.resources.painterResource

fun main() = application {
    val controller = remember { LauncherController() }
    val windowState = rememberWindowState(
        size = DpSize(760.dp, 500.dp),
        position = WindowPosition(Alignment.Center)
    )

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "Aether Launcher",
        icon = painterResource(Res.drawable.aether_logo),
        undecorated = true,
        transparent = true,
        resizable = false
    ) {
        DisposableEffect(controller) {
            onDispose { controller.close() }
        }

        LaunchedEffect(controller.minimizeRequested) {
            if (controller.minimizeRequested) {
                windowState.isMinimized = true
                controller.minimizeRequested = false
            }
        }

        AetherLauncherApp(
            controller = controller,
            onMinimize = { windowState.isMinimized = true },
            onClose = ::exitApplication,
            windowScope = this
        )
    }
}

@Composable
fun AetherLauncherApp(
    controller: LauncherController,
    onMinimize: () -> Unit = {},
    onClose: () -> Unit = {},
    windowScope: WindowScope? = null
) {
    val settings = controller.settings
    val isEn = settings.language.equals("EN", ignoreCase = true)
    fun tr(ru: String, en: String): String = if (isEn) en else ru

    AetherTheme(
        seedColorHex = settings.seedColorHex,
        darkTheme = settings.darkMode,
        paletteStyle = settings.paletteStyle
    ) {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.10f)
            )
        ) {
            LiquidGlassBackground {
                if (controller.currentScreen == LoaderScreen.BOOTSTRAP) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        DraggableHeaderBar(windowScope) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End
                            ) {
                                ElasticIconButton(Icons.Rounded.Remove, tr("Свернуть", "Minimize"), onMinimize, size = 28.dp)
                                Spacer(Modifier.width(6.dp))
                                ElasticIconButton(Icons.Rounded.Close, tr("Закрыть", "Close"), onClose, size = 28.dp, dangerHover = true)
                            }
                        }
                        BootstrapScreen(controller)
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // Left slim Navigation Rail (166.dp)
                        Column(
                            modifier = Modifier
                                .width(166.dp)
                                .fillMaxHeight()
                                .background(
                                    if (isDark) Color(0xFF0D0F14).copy(alpha = 0.78f)
                                    else Color(0xFFEAEEF6).copy(alpha = 0.82f)
                                )
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                // Brand Header
                                DraggableHeaderBar(windowScope) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        AetherAvatar(size = 28.dp, cornerRadius = 8.dp)
                                        Column {
                                            Text(
                                                text = "Aether",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "v${UpdateManager.CURRENT_VERSION}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                NavRailItem(
                                    label = tr("Играть", "Play"),
                                    icon = Icons.Rounded.PlayArrow,
                                    selected = controller.currentScreen == LoaderScreen.PLAY,
                                    onClick = { controller.navigateTo(LoaderScreen.PLAY) }
                                )
                                NavRailItem(
                                    label = tr("Профили", "Profiles"),
                                    icon = Icons.Rounded.FolderCopy,
                                    selected = controller.currentScreen == LoaderScreen.PROFILES,
                                    onClick = { controller.navigateTo(LoaderScreen.PROFILES) }
                                )
                                NavRailItem(
                                    label = tr("Диагностика", "Diagnostics"),
                                    icon = Icons.Rounded.MonitorHeart,
                                    selected = controller.currentScreen == LoaderScreen.DIAGNOSTICS,
                                    onClick = { controller.navigateTo(LoaderScreen.DIAGNOSTICS) }
                                )
                                NavRailItem(
                                    label = tr("Настройки", "Settings"),
                                    icon = Icons.Rounded.Tune,
                                    selected = controller.currentScreen == LoaderScreen.SETTINGS,
                                    onClick = { controller.navigateTo(LoaderScreen.SETTINGS) }
                                )
                            }

                            // Bottom agent status + instant theme switch
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
                                border = BorderStroke(
                                    0.8.dp,
                                    if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.07f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        StatusDot(
                                            color = if (controller.payloadExists) Color(0xFF10B981) else Color(0xFFF43F5E),
                                            size = 7.dp
                                        )
                                        Text(
                                            text = if (controller.payloadExists) tr("Агент готов", "Agent ready") else tr("Нет агента", "No agent"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    ElasticIconButton(
                                        icon = if (settings.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = tr("Сменить тему", "Toggle theme"),
                                        onClick = { controller.updateSettings(settings.copy(darkMode = !settings.darkMode)) },
                                        size = 24.dp
                                    )
                                }
                            }
                        }

                        // Vertical hairline divider
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f))
                        )

                        // Right content pane
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            DraggableHeaderBar(windowScope) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val sectionTitle = when (controller.currentScreen) {
                                            LoaderScreen.PLAY -> tr("Запуск и Инжект", "Play & Inject")
                                            LoaderScreen.PROFILES -> tr("Профили и Друзья", "Profiles & Friends")
                                            LoaderScreen.DIAGNOSTICS -> tr("Диагностика системы", "System Diagnostics")
                                            LoaderScreen.SETTINGS -> tr("Настройки лаунчера", "Launcher Settings")
                                            LoaderScreen.BOOTSTRAP -> "Aether"
                                        }
                                        Text(
                                            text = sectionTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        PillBadge(
                                            text = "Fabric 1.21.11",
                                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ElasticIconButton(
                                            icon = Icons.Rounded.Remove,
                                            contentDescription = tr("Свернуть", "Minimize"),
                                            onClick = onMinimize,
                                            size = 28.dp
                                        )
                                        ElasticIconButton(
                                            icon = Icons.Rounded.Close,
                                            contentDescription = tr("Закрыть", "Close"),
                                            onClick = onClose,
                                            size = 28.dp,
                                            dangerHover = true
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f))
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                AnimatedContent(
                                    targetState = controller.currentScreen,
                                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) }
                                ) { screen ->
                                    when (screen) {
                                        LoaderScreen.BOOTSTRAP -> BootstrapScreen(controller)
                                        LoaderScreen.PLAY -> InjectorHomeScreen(controller)
                                        LoaderScreen.PROFILES -> ProfilesScreen(controller)
                                        LoaderScreen.DIAGNOSTICS -> DiagnosticsScreen(controller)
                                        LoaderScreen.SETTINGS -> SettingsScreen(controller)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableHeaderBar(
    windowScope: WindowScope?,
    content: @Composable () -> Unit
) {
    if (windowScope != null) {
        with(windowScope) {
            WindowDraggableArea { content() }
        }
    } else {
        content()
    }
}

@Composable
private fun NavRailItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val bg = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.14f)
        hovered -> if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
        else -> Color.Transparent
    }
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(100.dp))
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
