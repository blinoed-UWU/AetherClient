package dev.aetherclient.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.model.PostActionBehavior
import dev.aetherclient.launcher.core.update.UpdateManager
import dev.aetherclient.launcher.resources.Res
import dev.aetherclient.launcher.resources.aether_logo
import dev.aetherclient.launcher.ui.components.AetherAvatar
import dev.aetherclient.launcher.ui.components.AetherMotion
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
import dev.aetherclient.launcher.ui.theme.LocalAetherColors
import dev.aetherclient.launcher.ui.theme.tabularMono
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.painterResource
import java.awt.Dimension
import kotlin.math.abs

fun main() = application {
    val controller = remember { LauncherController() }
    val initWidth = controller.settings.windowWidthDp.coerceIn(760f, 1600f).dp
    val initHeight = controller.settings.windowHeightDp.coerceIn(500f, 1100f).dp
    val windowState = rememberWindowState(
        size = DpSize(initWidth, initHeight),
        position = WindowPosition(Alignment.Center)
    )
    var isWindowVisible by remember { mutableStateOf(true) }
    val appIcon = painterResource(Res.drawable.aether_logo)
    val traySupported = remember { runCatching { isTraySupported }.getOrDefault(false) }

    if (traySupported) {
        val isEn = controller.isEnglish
        fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)
        Tray(
            icon = appIcon,
            tooltip = "Aether Launcher v${UpdateManager.CURRENT_VERSION}",
            onAction = {
                isWindowVisible = true
                windowState.isMinimized = false
            },
            menu = {
                Item(
                    text = if (isWindowVisible && !windowState.isMinimized) tr("Скрыть в трей", "Hide to Tray") else tr("Показать окно", "Show Window"),
                    onClick = {
                        if (isWindowVisible && !windowState.isMinimized) {
                            isWindowVisible = false
                        } else {
                            isWindowVisible = true
                            windowState.isMinimized = false
                        }
                    }
                )
                Separator()
                Item(
                    text = tr("Запустить сборку", "Launch Selected"),
                    enabled = controller.selectedInstance?.let { it.isCompatible && it.canDirectLaunch } == true,
                    onClick = { controller.launchSelectedInstance(vanillaOnly = false) }
                )
                Item(
                    text = tr("Инжект в игру", "Inject Running"),
                    enabled = controller.selectedProcess != null,
                    onClick = { controller.injectIntoSelected() }
                )
                if (controller.profiles.isNotEmpty()) {
                    Menu(tr("Профиль (${controller.activeProfileName})", "Profile (${controller.activeProfileName})")) {
                        controller.profiles.take(10).forEach { prof ->
                            Item(
                                text = if (prof.isActive) "✓ ${prof.name}" else prof.name,
                                onClick = { controller.activateProfile(prof.name) }
                            )
                        }
                    }
                }
                Separator()
                Item(
                    text = tr("Выход", "Quit"),
                    onClick = ::exitApplication
                )
            }
        )
    }

    Window(
        onCloseRequest = {
            if (traySupported && controller.settings.effectivePostAction == PostActionBehavior.HIDE_TO_TRAY) {
                isWindowVisible = false
            } else {
                exitApplication()
            }
        },
        state = windowState,
        visible = isWindowVisible,
        title = "Aether Launcher",
        icon = appIcon,
        undecorated = true,
        transparent = true,
        resizable = true,
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) return@Window false
            when {
                event.isCtrlPressed && event.key == Key.One -> {
                    controller.navigateTo(LoaderScreen.PLAY, fromKeyboard = true)
                    true
                }
                event.isCtrlPressed && event.key == Key.Two -> {
                    controller.navigateTo(LoaderScreen.PROFILES, fromKeyboard = true)
                    true
                }
                event.isCtrlPressed && event.key == Key.Three -> {
                    controller.navigateTo(LoaderScreen.DIAGNOSTICS, fromKeyboard = true)
                    true
                }
                event.isCtrlPressed && event.key == Key.Four -> {
                    controller.navigateTo(LoaderScreen.SETTINGS, fromKeyboard = true)
                    true
                }
                event.key == Key.F5 || (event.isCtrlPressed && event.key == Key.R) -> {
                    controller.refreshEverythingNow()
                    true
                }
                event.isCtrlPressed && (event.key == Key.Enter || event.key == Key.NumPadEnter) -> {
                    controller.triggerPrimaryHomeAction()
                    true
                }
                event.key == Key.Escape -> {
                    controller.dismissAllBanners()
                }
                else -> false
            }
        }
    ) {
        DisposableEffect(controller) {
            onDispose { controller.close() }
        }

        LaunchedEffect(window) {
            window.minimumSize = Dimension(760, 500)
        }

        // Persist resized window dimensions (debounced) across launches
        LaunchedEffect(windowState) {
            snapshotFlow { windowState.size }
                .distinctUntilChanged()
                .collectLatest { sz ->
                    val w = sz.width.value.coerceIn(760f, 1600f)
                    val h = sz.height.value.coerceIn(500f, 1100f)
                    if (abs(w - controller.settings.windowWidthDp) >= 4f || abs(h - controller.settings.windowHeightDp) >= 4f) {
                        delay(450L)
                        controller.updateSettings(
                            controller.settings.copy(windowWidthDp = w, windowHeightDp = h)
                        )
                    }
                }
        }

        LaunchedEffect(windowState.isMinimized, isWindowVisible) {
            controller.setWindowBackgrounded(windowState.isMinimized || !isWindowVisible)
        }

        LaunchedEffect(controller.postActionRequest) {
            val req = controller.postActionRequest ?: return@LaunchedEffect
            controller.postActionRequest = null
            when (req) {
                PostActionBehavior.KEEP_OPEN -> Unit
                PostActionBehavior.MINIMIZE -> windowState.isMinimized = true
                PostActionBehavior.HIDE_TO_TRAY -> {
                    if (traySupported) isWindowVisible = false else windowState.isMinimized = true
                }
                PostActionBehavior.CLOSE -> exitApplication()
            }
        }

        AetherLauncherApp(
            controller = controller,
            onMinimize = { windowState.isMinimized = true },
            onClose = {
                if (traySupported && controller.settings.effectivePostAction == PostActionBehavior.HIDE_TO_TRAY) {
                    isWindowVisible = false
                } else {
                    exitApplication()
                }
            },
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
    val isEn = controller.isEnglish
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    AetherTheme(
        seedColorHex = settings.seedColorHex,
        darkTheme = settings.darkMode,
        paletteStyle = settings.paletteStyle,
        reducedMotion = settings.reducedMotion
    ) {
        val ext = LocalAetherColors.current

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (ext.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.10f)
            )
        ) {
            LiquidGlassBackground {
                AnimatedContent(
                    targetState = controller.currentScreen == LoaderScreen.BOOTSTRAP,
                    transitionSpec = {
                        if (ext.reducedMotion) {
                            fadeIn(tween(80)) togetherWith fadeOut(tween(60))
                        } else {
                            (scaleIn(initialScale = 0.97f, animationSpec = tween(200, easing = AetherMotion.EaseOutStrong)) +
                                fadeIn(tween(200, easing = AetherMotion.EaseOutStrong))) togetherWith
                                fadeOut(tween(120))
                        }
                    }
                ) { isBootstrap ->
                    if (isBootstrap) {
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
                            // Left slim Navigation Rail (168.dp)
                            Column(
                                modifier = Modifier
                                    .width(168.dp)
                                    .fillMaxHeight()
                                    .background(ext.railBackground)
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
                                                    style = MaterialTheme.typography.labelSmall.tabularMono(),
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
                                        instant = controller.lastNavWasKeyboard,
                                        onClick = { controller.navigateTo(LoaderScreen.PLAY, fromKeyboard = false) }
                                    )
                                    NavRailItem(
                                        label = tr("Профили", "Profiles"),
                                        icon = Icons.Rounded.FolderCopy,
                                        selected = controller.currentScreen == LoaderScreen.PROFILES,
                                        instant = controller.lastNavWasKeyboard,
                                        onClick = { controller.navigateTo(LoaderScreen.PROFILES, fromKeyboard = false) }
                                    )
                                    NavRailItem(
                                        label = tr("Диагностика", "Diagnostics"),
                                        icon = Icons.Rounded.MonitorHeart,
                                        selected = controller.currentScreen == LoaderScreen.DIAGNOSTICS,
                                        instant = controller.lastNavWasKeyboard,
                                        onClick = { controller.navigateTo(LoaderScreen.DIAGNOSTICS, fromKeyboard = false) }
                                    )
                                    NavRailItem(
                                        label = tr("Настройки", "Settings"),
                                        icon = Icons.Rounded.Tune,
                                        selected = controller.currentScreen == LoaderScreen.SETTINGS,
                                        showBadgeDot = controller.hasUnreadUpdate,
                                        instant = controller.lastNavWasKeyboard,
                                        onClick = { controller.navigateTo(LoaderScreen.SETTINGS, fromKeyboard = false) }
                                    )
                                }

                                // Bottom active profile + agent status + instant theme switch
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
                                    border = BorderStroke(0.8.dp, ext.cardBorder)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 9.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = tr("Профиль", "Profile"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                            )
                                            Text(
                                                text = controller.activeProfileName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(start = 6.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(0.75.dp)
                                                .background(ext.divider)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                StatusDot(
                                                    color = if (controller.payloadExists) ext.success else ext.danger,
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
                            }

                            // Vertical hairline divider
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(ext.divider)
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
                                        .background(ext.divider)
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    AnimatedContent(
                                        targetState = controller.currentScreen,
                                        transitionSpec = {
                                            if (controller.lastNavWasKeyboard || ext.reducedMotion) {
                                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            } else {
                                                fadeIn(tween(150, easing = AetherMotion.EaseOutStrong)) togetherWith
                                                    fadeOut(tween(100))
                                            }
                                        }
                                    ) { screen ->
                                        when (screen) {
                                            LoaderScreen.PLAY -> InjectorHomeScreen(controller)
                                            LoaderScreen.PROFILES -> ProfilesScreen(controller)
                                            LoaderScreen.DIAGNOSTICS -> DiagnosticsScreen(controller)
                                            LoaderScreen.SETTINGS -> SettingsScreen(controller)
                                            LoaderScreen.BOOTSTRAP -> Unit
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
    onClick: () -> Unit,
    showBadgeDot: Boolean = false,
    instant: Boolean = false
) {
    val ext = LocalAetherColors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()

    val animDuration = if (instant || ext.reducedMotion) 0 else 150
    val scale by animateFloatAsState(
        targetValue = if (pressed && !ext.reducedMotion) 0.98f else 1f,
        animationSpec = tween(115, easing = AetherMotion.EaseOutStrong)
    )
    val bg by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = if (ext.isDark) 0.18f else 0.14f)
            hovered -> if (ext.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        animationSpec = tween(animDuration)
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(animDuration)
    )
    val indicatorHeight by animateDpAsState(
        targetValue = if (selected) 16.dp else 0.dp,
        animationSpec = tween(if (instant || ext.reducedMotion) 0 else 180, easing = AetherMotion.EaseOutStrong)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(indicatorHeight)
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
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showBadgeDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(ext.warning)
            )
        }
    }
}
