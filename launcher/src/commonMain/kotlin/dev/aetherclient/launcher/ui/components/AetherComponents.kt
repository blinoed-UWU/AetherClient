package dev.aetherclient.launcher.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.aetherclient.launcher.core.io.ClipboardUtils
import dev.aetherclient.launcher.resources.Res
import dev.aetherclient.launcher.resources.aether_logo
import dev.aetherclient.launcher.ui.theme.LocalAetherColors
import org.jetbrains.compose.resources.painterResource

object AetherMotion {
    val EaseOutStrong = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val EaseInOutStrong = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
}

enum class BannerTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AetherTooltip(
    text: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (text.isNullOrBlank()) {
        Box(modifier = modifier) { content() }
        return
    }
    val ext = LocalAetherColors.current
    TooltipArea(
        tooltip = {
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (ext.isDark) Color(0xF01C202B) else Color(0xF5FFFFFF),
                border = BorderStroke(1.dp, ext.cardBorder),
                shadowElevation = 6.dp
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        },
        modifier = modifier,
        delayMillis = 420,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 14.dp)),
        content = content
    )
}

@Composable
fun AetherAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    cornerRadius: Dp = 9.dp
) {
    val primary = MaterialTheme.colorScheme.primary
    val ext = LocalAetherColors.current

    Image(
        painter = painterResource(Res.drawable.aether_logo),
        contentDescription = "Aether Client",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .border(
                width = 1.dp,
                color = if (ext.isDark) primary.copy(alpha = 0.42f) else primary.copy(alpha = 0.32f),
                shape = RoundedCornerShape(cornerRadius)
            )
    )
}

/**
 * Architectural zero-idle-CPU desktop glass canvas:
 * subtle static top-left & bottom-right chromatic ambient wash driven by active PaletteStyleOption.
 */
@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val ext = LocalAetherColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.surface)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colorScheme.primary.copy(alpha = ext.ambientPrimaryAlpha), Color.Transparent),
                    center = Offset(w * 0.16f, h * 0.10f),
                    radius = w * 0.48f
                ),
                radius = w * 0.48f,
                center = Offset(w * 0.16f, h * 0.10f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colorScheme.tertiary.copy(alpha = ext.ambientTertiaryAlpha), Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.86f),
                    radius = w * 0.44f
                ),
                radius = w * 0.44f,
                center = Offset(w * 0.88f, h * 0.86f)
            )
        }
        content()
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    tint: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalAetherColors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && !ext.reducedMotion) 0.985f else 1f,
        animationSpec = tween(120, easing = AetherMotion.EaseOutStrong)
    )

    val borderCol by animateColorAsState(
        targetValue = when {
            onClick != null && hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else -> ext.cardBorder
        },
        animationSpec = tween(150)
    )

    val bgCol by animateColorAsState(
        targetValue = if (onClick != null && hovered) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (ext.isDark) 0.90f else 0.97f)
        } else {
            tint.copy(alpha = if (ext.isDark) 0.82f else 0.93f)
        },
        animationSpec = tween(150)
    )

    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = if (onClick != null) {
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    } else {
        modifier
    }

    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            if (onClick != null && hovered) MaterialTheme.colorScheme.primary.copy(alpha = 0.52f) else ext.cardTopSpecular,
            borderCol,
            borderCol.copy(alpha = borderCol.alpha * 0.72f)
        )
    )

    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            bgCol.copy(alpha = (bgCol.alpha + if (ext.isDark) 0.05f else 0.03f).coerceAtMost(0.99f)),
            bgCol
        )
    )

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderBrush)
    ) {
        Column(
            modifier = Modifier.background(fillBrush),
            content = content
        )
    }
}

/**
 * Quiet borderless/hairline tonal surface for sub-sections inside a LiquidGlassCard,
 * eliminating triple-nested identical outlines.
 */
@Composable
fun TonalSurfaceStrip(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalAetherColors.current
    val fill = if (ext.isDark) Color.White.copy(alpha = 0.035f) else Color.Black.copy(alpha = 0.028f)
    val rim = if (ext.isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.045f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = fill,
        border = BorderStroke(0.75.dp, rim)
    ) {
        Column(content = content)
    }
}

@Composable
fun ElasticIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    dangerHover: Boolean = false,
    enabled: Boolean = true,
    spinning: Boolean = false,
    tooltip: String? = contentDescription
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val ext = LocalAetherColors.current

    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !ext.reducedMotion) 0.94f else 1f,
        animationSpec = tween(125, easing = AetherMotion.EaseOutStrong)
    )

    val rotation = if (spinning && !ext.reducedMotion) {
        val inf = rememberInfiniteTransition()
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Restart)
        ).value
    } else {
        0f
    }

    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> Color.Transparent
            hovered && dangerHover -> ext.dangerContainer
            hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            ext.isDark -> Color.White.copy(alpha = 0.06f)
            else -> Color.Black.copy(alpha = 0.05f)
        },
        animationSpec = tween(140)
    )

    val border by animateColorAsState(
        targetValue = when {
            !enabled -> Color.Transparent
            hovered && dangerHover -> ext.danger.copy(alpha = 0.42f)
            hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else -> Color.Transparent
        },
        animationSpec = tween(140)
    )

    val fg by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            hovered && dangerHover -> ext.danger
            hovered -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(140)
    )

    AetherTooltip(text = tooltip, modifier = modifier) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interaction,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
            shape = RoundedCornerShape(8.dp),
            color = bg,
            border = if (border != Color.Transparent) BorderStroke(1.dp, border) else null
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = fg,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = rotation }
                )
            }
        }
    }
}

@Composable
fun ElasticActionChip(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
    tooltip: String? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val ext = LocalAetherColors.current

    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !ext.reducedMotion) 0.96f else 1f,
        animationSpec = tween(125, easing = AetherMotion.EaseOutStrong)
    )

    val bg by animateColorAsState(
        targetValue = if (enabled && hovered) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else containerColor,
        animationSpec = tween(140)
    )
    val fg by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            hovered -> MaterialTheme.colorScheme.primary
            else -> contentColor
        },
        animationSpec = tween(140)
    )
    val borderCol by animateColorAsState(
        targetValue = if (enabled && hovered) MaterialTheme.colorScheme.primary.copy(alpha = 0.36f) else ext.chipBorder,
        animationSpec = tween(140)
    )

    AetherTooltip(text = tooltip, modifier = modifier) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interaction,
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
            shape = RoundedCornerShape(9.dp),
            color = bg,
            border = BorderStroke(1.dp, borderCol)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Bespoke compact desktop toggle switch (38x22dp) replacing oversized mobile M3 Switch.
 */
@Composable
fun AetherSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val ext = LocalAetherColors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()

    val trackColor by animateColorAsState(
        targetValue = when {
            checked -> MaterialTheme.colorScheme.primary
            hovered -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(if (ext.reducedMotion) 0 else 150)
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            checked -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else -> ext.chipBorder
        },
        animationSpec = tween(if (ext.reducedMotion) 0 else 150)
    )

    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && !ext.reducedMotion) 19.dp else 16.dp,
        animationSpec = tween(110, easing = AetherMotion.EaseOutStrong)
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) (38.dp - thumbWidth - 3.dp) else 3.dp,
        animationSpec = tween(if (ext.reducedMotion) 0 else 165, easing = AetherMotion.EaseOutStrong)
    )

    val thumbColor = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .width(38.dp)
            .height(22.dp)
            .clip(CircleShape)
            .background(trackColor.copy(alpha = if (enabled) 1f else 0.45f))
            .border(1.dp, borderColor, CircleShape)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(thumbWidth)
                .height(16.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

@Composable
fun AetherBanner(
    message: String?,
    tone: BannerTone = BannerTone.INFO,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalAetherColors.current
    var expanded by remember(message) { mutableStateOf(false) }

    val (tint, bg) = when (tone) {
        BannerTone.SUCCESS -> ext.success to ext.successContainer
        BannerTone.WARNING -> ext.warning to ext.warningContainer
        BannerTone.ERROR -> ext.danger to ext.dangerContainer
        BannerTone.INFO -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    }
    val icon = when (tone) {
        BannerTone.SUCCESS -> Icons.Rounded.CheckCircle
        BannerTone.WARNING -> Icons.Rounded.WarningAmber
        BannerTone.ERROR -> Icons.Rounded.ErrorOutline
        BannerTone.INFO -> Icons.Rounded.Info
    }

    AnimatedVisibility(
        visible = message != null,
        enter = if (ext.reducedMotion) fadeIn(tween(80)) else fadeIn(tween(180)) + expandVertically(tween(200, easing = AetherMotion.EaseOutStrong)),
        exit = if (ext.reducedMotion) fadeOut(tween(60)) else fadeOut(tween(110)) + shrinkVertically(tween(140, easing = AetherMotion.EaseOutStrong)),
        modifier = modifier
    ) {
        val text = message.orEmpty()
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = bg,
            border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable { expanded = !expanded }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = if (expanded) Alignment.Top else Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (expanded) 8 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (expanded) {
                    ElasticIconButton(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy",
                        onClick = { ClipboardUtils.copyText(text) },
                        size = 20.dp
                    )
                }
                if (onDismiss != null) {
                    ElasticIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        onClick = onDismiss,
                        size = 20.dp
                    )
                }
            }
        }
    }
}

@Composable
fun CompactTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
    leadingIcon: ImageVector? = null,
    isError: Boolean = false,
    showClear: Boolean = false,
    onSubmit: (() -> Unit)? = null
) {
    val ext = LocalAetherColors.current
    var focused by remember { mutableStateOf(false) }

    val borderCol by animateColorAsState(
        targetValue = when {
            isError -> ext.danger
            focused -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(140)
    )

    Surface(
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.75f else 0.96f),
        border = BorderStroke(if (focused || isError) 1.3.dp else 1.dp, borderCol),
        modifier = modifier.height(height)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            if (
                                onSubmit != null &&
                                event.type == KeyEventType.KeyDown &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter)
                            ) {
                                onSubmit()
                                true
                            } else {
                                false
                            }
                        }
                )
            }
            if (showClear && value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AetherSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    horizontalPadding: Dp = 8.dp,
    verticalPadding: Dp = 5.5.dp
) {
    val ext = LocalAetherColors.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && !ext.reducedMotion) 0.96f else 1f,
        animationSpec = tween(120, easing = AetherMotion.EaseOutStrong)
    )
    val bg by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f)
        },
        animationSpec = tween(140)
    )
    val border by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            else -> ext.chipBorder
        },
        animationSpec = tween(140)
    )
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerHoverIcon(PointerIcon.Hand)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AetherPrimaryButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    busy: Boolean,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAetherColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !ext.reducedMotion) 0.98f else 1f,
        animationSpec = tween(120, easing = AetherMotion.EaseOutStrong)
    )
    val bg by animateColorAsState(
        targetValue = when {
            done -> ext.successSolid
            enabled -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = tween(170)
    )
    val fg = when {
        done -> ext.onSuccessSolid
        enabled -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderBrush = Brush.verticalGradient(
        listOf(
            if (enabled || done) Color.White.copy(alpha = if (ext.isDark) 0.24f else 0.35f) else ext.cardBorder,
            Color.Transparent
        )
    )

    val fillBrush = when {
        done -> Brush.verticalGradient(listOf(ext.successSolid.copy(alpha = 0.96f), ext.successSolid))
        enabled -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (ext.isDark) 0.14f else 0.18f),
                Color.Transparent
            )
        )
        else -> Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(11.dp),
        color = bg,
        border = BorderStroke(1.dp, borderBrush),
        modifier = modifier
            .height(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fillBrush)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = Triple(label, busy, done),
                transitionSpec = { fadeIn(tween(130)) togetherWith fadeOut(tween(90)) }
            ) { (text, isBusy, _) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = fg
                        )
                    } else {
                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateBlock(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun PillBadge(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusDot(
    color: Color,
    size: Dp = 8.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}
