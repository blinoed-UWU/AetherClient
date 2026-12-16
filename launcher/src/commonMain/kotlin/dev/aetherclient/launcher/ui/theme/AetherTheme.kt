package dev.aetherclient.launcher.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.DynamicMaterialTheme
import com.materialkolor.PaletteStyle
import dev.aetherclient.launcher.core.model.PaletteStyleOption
import dev.aetherclient.launcher.resources.Res
import dev.aetherclient.launcher.resources.inter_regular
import dev.aetherclient.launcher.resources.noto_bold
import dev.aetherclient.launcher.resources.noto_medium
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

private val AetherShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
private fun rememberAetherFontFamily(): FontFamily {
    val regular = Font(Res.font.inter_regular, FontWeight.Normal)
    val medium = Font(Res.font.noto_medium, FontWeight.Medium)
    val semiBold = Font(Res.font.noto_bold, FontWeight.SemiBold)
    val bold = Font(Res.font.noto_bold, FontWeight.Bold)
    return FontFamily(regular, medium, semiBold, bold)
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
    content: @Composable () -> Unit
) {
    val mappedStyle = when (paletteStyle) {
        PaletteStyleOption.TONAL_SPOT -> PaletteStyle.TonalSpot
        PaletteStyleOption.VIBRANT -> PaletteStyle.Vibrant
        PaletteStyleOption.EXPRESSIVE -> PaletteStyle.Expressive
        PaletteStyleOption.NEUTRAL -> PaletteStyle.Neutral
    }

    val fontFamily = rememberAetherFontFamily()
    val typography = buildTypography(fontFamily)

    DynamicMaterialTheme(
        seedColor = Color(seedColorHex),
        isDark = darkTheme,
        style = mappedStyle,
        animate = false,
        shapes = AetherShapes,
        typography = typography
    ) {
        // Override surfaces with restrained neutral obsidian/alabaster tokens matching ClickGUI AetherPalette
        val base = MaterialTheme.colorScheme
        val seedColor = Color(seedColorHex)
        val vibrantPrimary = if (paletteStyle == PaletteStyleOption.NEUTRAL) {
            base.primary
        } else if (darkTheme) {
            androidx.compose.ui.graphics.lerp(seedColor, Color.White, 0.14f)
        } else {
            androidx.compose.ui.graphics.lerp(seedColor, Color.Black, 0.08f)
        }
        val vibrantOnPrimary = if (vibrantPrimary.luminance() > 0.42f) Color(0xFF101218) else Color.White

        val refinedScheme = if (darkTheme) {
            base.copy(
                primary = vibrantPrimary,
                onPrimary = vibrantOnPrimary,
                background = Color(0xFF0E1015),
                surface = Color(0xFF111318),
                surfaceContainerLowest = Color(0xFF0D0F14),
                surfaceContainerLow = Color(0xFF14161D),
                surfaceContainer = Color(0xFF171A22),
                surfaceContainerHigh = Color(0xFF1D202B),
                surfaceContainerHighest = Color(0xFF242836),
                onSurface = Color(0xFFF3F4F8),
                onSurfaceVariant = Color(0xFF9EA3B5),
                outline = Color(0x28FFFFFF),
                outlineVariant = Color(0x18FFFFFF)
            )
        } else {
            base.copy(
                primary = vibrantPrimary,
                onPrimary = vibrantOnPrimary,
                background = Color(0xFFF4F6FA),
                surface = Color(0xFFF6F7FB),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF1F3F8),
                surfaceContainer = Color(0xFFECEFF6),
                surfaceContainerHigh = Color(0xFFE4E8F1),
                surfaceContainerHighest = Color(0xFFDCE1EC),
                onSurface = Color(0xFF14161F),
                onSurfaceVariant = Color(0xFF565A6E),
                outline = Color(0x26000000),
                outlineVariant = Color(0x16000000)
            )
        }

        MaterialTheme(
            colorScheme = refinedScheme,
            shapes = AetherShapes,
            typography = typography,
            content = content
        )
    }
}
