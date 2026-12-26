package dev.aetherclient.launcher.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.DynamicMaterialTheme
import com.materialkolor.PaletteStyle
import dev.aetherclient.launcher.core.model.PaletteStyleOption
import dev.aetherclient.launcher.resources.Res
import dev.aetherclient.launcher.resources.inter_regular
import org.jetbrains.compose.resources.Font

data class SeedColorPreset(
    val name: String,
    val hex: Long
)

val AetherSeedPresets = listOf(
    SeedColorPreset("Aether Iris", 0xFF7C5CFF),
    SeedColorPreset("Ocean Cyan", 0xFF0EA5E9),
    SeedColorPreset("Emerald Mint", 0xFF10B981),
    SeedColorPreset("Crimson Pulse", 0xFFF43F5E),
    SeedColorPreset("Solar Amber", 0xFFF59E0B),
    SeedColorPreset("Sakura Pink", 0xFFEC4899),
    SeedColorPreset("Arctic Slate", 0xFF64748B)
)

@Immutable
data class AetherExtendedColors(
    val isDark: Boolean,
    val reducedMotion: Boolean,
    val ambientPrimaryAlpha: Float,
    val ambientTertiaryAlpha: Float,
    val success: Color,
    val successContainer: Color,
    val successSolid: Color,
    val onSuccessSolid: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val cardBorder: Color,
    val cardTopSpecular: Color,
    val railBackground: Color,
    val divider: Color,
    val chipBorder: Color
)

private val DefaultDarkExtendedColors = AetherExtendedColors(
    isDark = true,
    reducedMotion = false,
    ambientPrimaryAlpha = 0.11f,
    ambientTertiaryAlpha = 0.07f,
    success = Color(0xFF34D399),
    successContainer = Color(0x2634D399),
    successSolid = Color(0xFF10B981),
    onSuccessSolid = Color(0xFF042419),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0x26FBBF24),
    danger = Color(0xFFFB7185),
    dangerContainer = Color(0x26FB7185),
    cardBorder = Color.White.copy(alpha = 0.09f),
    cardTopSpecular = Color.White.copy(alpha = 0.14f),
    railBackground = Color(0xFF0D0F14).copy(alpha = 0.82f),
    divider = Color.White.copy(alpha = 0.08f),
    chipBorder = Color.White.copy(alpha = 0.09f)
)

val LocalAetherColors = staticCompositionLocalOf { DefaultDarkExtendedColors }

/**
 * WCAG-safe foreground tint over any accent swatch or solid CTA background.
 * Ensures Solar Amber (#F59E0B), Emerald (#10B981), and bright custom HEX accents stay legible.
 */
fun adaptiveOnAccent(bg: Color): Color =
    if (bg.luminance() > 0.36f) Color(0xFF0E1016) else Color.White

fun parseHexColor(raw: String): Long? {
    val clean = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return 0xFF000000L or rgb
}

fun formatHexColor(argb: Long): String =
    String.format(java.util.Locale.ROOT, "#%06X", argb and 0xFFFFFFL)

fun TextStyle.tabularMono(): TextStyle = copy(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum"
)

fun TextStyle.tabularNums(): TextStyle = copy(
    fontFeatureSettings = "tnum"
)

private val AetherShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

/**
 * Unified Cyrillic-capable variable Inter family across all weights (400/500/600/700)
 * eliminating x-height/stroke jumps from mixing Inter with Noto.
 */
@Composable
private fun rememberAetherFontFamily(): FontFamily {
    val regular = Font(Res.font.inter_regular, FontWeight.Normal, FontStyle.Normal, FontVariation.Settings(FontVariation.weight(400)))
    val medium = Font(Res.font.inter_regular, FontWeight.Medium, FontStyle.Normal, FontVariation.Settings(FontVariation.weight(500)))
    val semiBold = Font(Res.font.inter_regular, FontWeight.SemiBold, FontStyle.Normal, FontVariation.Settings(FontVariation.weight(600)))
    val bold = Font(Res.font.inter_regular, FontWeight.Bold, FontStyle.Normal, FontVariation.Settings(FontVariation.weight(700)))
    return remember(regular, medium, semiBold, bold) {
        FontFamily(regular, medium, semiBold, bold)
    }
}

private fun buildTypography(fontFamily: FontFamily): Typography = Typography(
    headlineMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    titleSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 17.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    bodySmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp
    ),
    labelLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

@Composable
fun AetherTheme(
    seedColorHex: Long,
    darkTheme: Boolean,
    paletteStyle: PaletteStyleOption,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val mappedStyle = when (paletteStyle) {
        PaletteStyleOption.TONAL_SPOT -> PaletteStyle.TonalSpot
        PaletteStyleOption.VIBRANT -> PaletteStyle.Vibrant
        PaletteStyleOption.EXPRESSIVE -> PaletteStyle.Expressive
        PaletteStyleOption.NEUTRAL -> PaletteStyle.Neutral
    }

    val fontFamily = rememberAetherFontFamily()
    val typography = remember(fontFamily) { buildTypography(fontFamily) }

    DynamicMaterialTheme(
        seedColor = Color(seedColorHex),
        isDark = darkTheme,
        style = mappedStyle,
        animate = false,
        shapes = AetherShapes,
        typography = typography
    ) {
        val base = MaterialTheme.colorScheme
        val seedColor = Color(seedColorHex)

        // Make each PaletteStyleOption genuinely distinct while preserving high-contrast legibility
        val primaryColor = when (paletteStyle) {
            PaletteStyleOption.TONAL_SPOT -> if (darkTheme) lerp(seedColor, Color.White, 0.14f) else lerp(seedColor, Color.Black, 0.12f)
            PaletteStyleOption.VIBRANT -> if (darkTheme) lerp(seedColor, Color.White, 0.05f) else lerp(seedColor, Color.Black, 0.06f)
            PaletteStyleOption.EXPRESSIVE -> if (darkTheme) lerp(base.primary, seedColor, 0.35f) else lerp(base.primary, seedColor, 0.28f)
            PaletteStyleOption.NEUTRAL -> if (darkTheme) lerp(seedColor, Color(0xFFB6BDD0), 0.65f) else lerp(seedColor, Color(0xFF475066), 0.62f)
        }
        val onPrimaryColor = adaptiveOnAccent(primaryColor)

        val tertiaryColor = when (paletteStyle) {
            PaletteStyleOption.TONAL_SPOT -> base.tertiary
            PaletteStyleOption.VIBRANT -> lerp(base.tertiary, seedColor, 0.25f)
            PaletteStyleOption.EXPRESSIVE -> if (darkTheme) lerp(base.tertiary, Color.White, 0.10f) else lerp(base.tertiary, Color.Black, 0.10f)
            PaletteStyleOption.NEUTRAL -> if (darkTheme) Color(0xFF8E97AB) else Color(0xFF5A6378)
        }

        // Surface chromatic tinting per style so Tonal / Vibrant / Expressive / Neutral look visibly distinct
        val surfaceTintTarget = when (paletteStyle) {
            PaletteStyleOption.TONAL_SPOT -> seedColor
            PaletteStyleOption.VIBRANT -> seedColor
            PaletteStyleOption.EXPRESSIVE -> tertiaryColor
            PaletteStyleOption.NEUTRAL -> Color(0xFF6B7280)
        }
        val surfaceTintAmount = when (paletteStyle) {
            PaletteStyleOption.TONAL_SPOT -> 0.015f
            PaletteStyleOption.VIBRANT -> if (darkTheme) 0.065f else 0.05f
            PaletteStyleOption.EXPRESSIVE -> if (darkTheme) 0.055f else 0.045f
            PaletteStyleOption.NEUTRAL -> 0.0f
        }
        fun tintSurface(neutral: Color, mult: Float = 1f): Color =
            if (surfaceTintAmount <= 0f) neutral else lerp(neutral, surfaceTintTarget, (surfaceTintAmount * mult).coerceAtMost(0.14f))

        val refinedScheme = if (darkTheme) {
            val secContainer = lerp(Color(0xFF191D28), primaryColor, if (paletteStyle == PaletteStyleOption.NEUTRAL) 0.16f else 0.26f)
            val primContainer = lerp(Color(0xFF161924), primaryColor, if (paletteStyle == PaletteStyleOption.VIBRANT) 0.34f else 0.24f)
            base.copy(
                primary = primaryColor,
                onPrimary = onPrimaryColor,
                primaryContainer = primContainer,
                onPrimaryContainer = Color(0xFFF3F4F8),
                secondaryContainer = secContainer,
                onSecondaryContainer = Color(0xFFF3F4F8),
                tertiary = tertiaryColor,
                background = tintSurface(Color(0xFF0E1015), 0.7f),
                surface = tintSurface(Color(0xFF111318), 0.8f),
                surfaceContainerLowest = tintSurface(Color(0xFF0D0F14), 0.6f),
                surfaceContainerLow = tintSurface(Color(0xFF14161D), 0.9f),
                surfaceContainer = tintSurface(Color(0xFF171A22), 1.0f),
                surfaceContainerHigh = tintSurface(Color(0xFF1D202B), 1.15f),
                surfaceContainerHighest = tintSurface(Color(0xFF242836), 1.25f),
                onSurface = Color(0xFFF3F4F8),
                onSurfaceVariant = Color(0xFF9EA3B5),
                outline = Color(0x2AFFFFFF),
                outlineVariant = Color(0x18FFFFFF)
            )
        } else {
            val secContainer = lerp(Color(0xFFECEFF6), primaryColor, if (paletteStyle == PaletteStyleOption.NEUTRAL) 0.12f else 0.18f)
            val primContainer = lerp(Color(0xFFFFFFFF), primaryColor, if (paletteStyle == PaletteStyleOption.VIBRANT) 0.22f else 0.15f)
            base.copy(
                primary = primaryColor,
                onPrimary = onPrimaryColor,
                primaryContainer = primContainer,
                onPrimaryContainer = Color(0xFF14161F),
                secondaryContainer = secContainer,
                onSecondaryContainer = Color(0xFF14161F),
                tertiary = tertiaryColor,
                background = tintSurface(Color(0xFFF4F6FA), 0.8f),
                surface = tintSurface(Color(0xFFF6F7FB), 0.9f),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = tintSurface(Color(0xFFF1F3F8), 0.9f),
                surfaceContainer = tintSurface(Color(0xFFECEFF6), 1.0f),
                surfaceContainerHigh = tintSurface(Color(0xFFE4E8F1), 1.1f),
                surfaceContainerHighest = tintSurface(Color(0xFFDCE1EC), 1.2f),
                onSurface = Color(0xFF14161F),
                onSurfaceVariant = Color(0xFF52566A),
                outline = Color(0x28000000),
                outlineVariant = Color(0x16000000)
            )
        }

        val (ambientPrimary, ambientTertiary) = when (paletteStyle) {
            PaletteStyleOption.TONAL_SPOT -> if (darkTheme) 0.11f to 0.07f else 0.08f to 0.05f
            PaletteStyleOption.VIBRANT -> if (darkTheme) 0.19f to 0.11f else 0.14f to 0.08f
            PaletteStyleOption.EXPRESSIVE -> if (darkTheme) 0.14f to 0.17f else 0.10f to 0.13f
            PaletteStyleOption.NEUTRAL -> if (darkTheme) 0.04f to 0.03f else 0.03f to 0.02f
        }

        val extendedColors = if (darkTheme) {
            AetherExtendedColors(
                isDark = true,
                reducedMotion = reducedMotion,
                ambientPrimaryAlpha = ambientPrimary,
                ambientTertiaryAlpha = ambientTertiary,
                success = Color(0xFF34D399),
                successContainer = Color(0x2634D399),
                successSolid = Color(0xFF10B981),
                onSuccessSolid = Color(0xFF042419),
                warning = Color(0xFFFBBF24),
                warningContainer = Color(0x26FBBF24),
                danger = Color(0xFFFB7185),
                dangerContainer = Color(0x26FB7185),
                cardBorder = Color.White.copy(alpha = 0.09f),
                cardTopSpecular = Color.White.copy(alpha = 0.14f),
                railBackground = tintSurface(Color(0xFF0C0E13), 0.7f).copy(alpha = 0.84f),
                divider = Color.White.copy(alpha = 0.08f),
                chipBorder = Color.White.copy(alpha = 0.09f)
            )
        } else {
            AetherExtendedColors(
                isDark = false,
                reducedMotion = reducedMotion,
                ambientPrimaryAlpha = ambientPrimary,
                ambientTertiaryAlpha = ambientTertiary,
                success = Color(0xFF047857),
                successContainer = Color(0x1C047857),
                successSolid = Color(0xFF059669),
                onSuccessSolid = Color.White,
                warning = Color(0xFFB45309),
                warningContainer = Color(0x1CB45309),
                danger = Color(0xFFBE123C),
                dangerContainer = Color(0x1ABE123C),
                cardBorder = Color.Black.copy(alpha = 0.08f),
                cardTopSpecular = Color.White.copy(alpha = 0.85f),
                railBackground = tintSurface(Color(0xFFEAEEF6), 0.8f).copy(alpha = 0.88f),
                divider = Color.Black.copy(alpha = 0.08f),
                chipBorder = Color.Black.copy(alpha = 0.09f)
            )
        }

        CompositionLocalProvider(LocalAetherColors provides extendedColors) {
            MaterialTheme(
                colorScheme = refinedScheme,
                shapes = AetherShapes,
                typography = typography,
                content = content
            )
        }
    }
}
