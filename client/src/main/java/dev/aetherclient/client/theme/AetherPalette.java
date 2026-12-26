package dev.aetherclient.client.theme;

import java.awt.Color;
import java.util.Locale;

/**
 * Computes restrained, neutral obsidian/alabaster tonal surfaces with chromatic accent tokens
 * from a single seed color, dark/light flag, curated theme presets, and glass surface material modes,
 * plus WCAG-checked contrast helpers and unified animated palette resolution.
 */
public final class AetherPalette {
    /**
     * Six curated signature theme presets for ClickGUI Theme Gallery and HUD styling.
     */
    public enum ThemePreset {
        OBSIDIAN_VIOLET("obsidian_violet", "Obsidian Violet", "Обсидиановый фиолет", 0xFF7C5CFF, 0xFFC084FC, true),
        GLACIER_CYAN("glacier_cyan", "Glacier Cyan", "Ледяной циан", 0xFF38BDF8, 0xFF818CF8, true),
        SAKURA_QUARTZ("sakura_quartz", "Sakura Quartz", "Сакура кварц", 0xFFF472B6, 0xFFFBBF24, false),
        EMERALD_MOSS("emerald_moss", "Emerald Moss", "Изумрудный мох", 0xFF10B981, 0xFF34D399, true),
        AMBER_DUSK("amber_dusk", "Amber Dusk", "Янтарный закат", 0xFFF59E0B, 0xFFFB7185, true),
        MONOCHROME_FROST("monochrome_frost", "Monochrome Frost", "Монохромный иней", 0xFFE2E8F0, 0xFF94A3B8, true);

        public final String id;
        public final String nameEn;
        public final String nameRu;
        public final int seedArgb;
        public final int secondaryArgb;
        public final boolean defaultDarkMode;

        ThemePreset(String id, String nameEn, String nameRu, int seedArgb, int secondaryArgb, boolean defaultDarkMode) {
            this.id = id;
            this.nameEn = nameEn;
            this.nameRu = nameRu;
            this.seedArgb = seedArgb;
            this.secondaryArgb = secondaryArgb;
            this.defaultDarkMode = defaultDarkMode;
        }

        public String displayName(boolean russian) {
            return russian ? nameRu : nameEn;
        }

        public static ThemePreset findByNameOrId(String key) {
            if (key == null || key.isBlank()) {
                return null;
            }
            String norm = key.trim().toLowerCase(Locale.ROOT);
            for (ThemePreset preset : values()) {
                if (preset.id.equals(norm)
                        || preset.nameEn.toLowerCase(Locale.ROOT).equals(norm)
                        || preset.nameRu.toLowerCase(Locale.ROOT).equals(norm)) {
                    return preset;
                }
            }
            return null;
        }

        public static ThemePreset fromNameOrId(String key) {
            ThemePreset found = findByNameOrId(key);
            return found != null ? found : OBSIDIAN_VIOLET;
        }

        public static ThemePreset matchSeed(int seedArgb) {
            int rgb = seedArgb & 0x00FFFFFF;
            for (ThemePreset preset : values()) {
                if ((preset.seedArgb & 0x00FFFFFF) == rgb) {
                    return preset;
                }
            }
            return null;
        }
    }

    /**
     * Three glass surface materials controlling backdrop blur weight, surface density,
     * specular top-edge sheen, and hairline border refinement.
     */
    public enum GlassMaterial {
        LIQUID_GLASS("liquid_glass", "Liquid Glass", "Жидкое стекло", 0.0f, 1.0f),
        FROSTED_MATTE("frosted_matte", "Frosted Matte", "Матовое стекло", 0.14f, 0.92f),
        OLED_DARK("oled_dark", "OLED Dark", "OLED Тёмный", 0.20f, 0.38f);

        public final String id;
        public final String nameEn;
        public final String nameRu;
        public final float opacityBias;
        public final float blurWeight;

        GlassMaterial(String id, String nameEn, String nameRu, float opacityBias, float blurWeight) {
            this.id = id;
            this.nameEn = nameEn;
            this.nameRu = nameRu;
            this.opacityBias = opacityBias;
            this.blurWeight = blurWeight;
        }

        public String displayName(boolean russian) {
            return russian ? nameRu : nameEn;
        }

        public static GlassMaterial fromNameOrId(String key) {
            if (key == null || key.isBlank()) {
                return LIQUID_GLASS;
            }
            String norm = key.trim().toLowerCase(Locale.ROOT);
            for (GlassMaterial mat : values()) {
                if (mat.id.equals(norm)
                        || mat.nameEn.toLowerCase(Locale.ROOT).equals(norm)
                        || mat.nameRu.toLowerCase(Locale.ROOT).equals(norm)) {
                    return mat;
                }
            }
            return LIQUID_GLASS;
        }
    }

    public int seedArgb;
    public boolean darkMode;
    public GlassMaterial glassMaterial = GlassMaterial.LIQUID_GLASS;

    public int primary;
    public int onPrimary;
    public int primaryContainer;
    public int onPrimaryContainer;
    public int secondaryContainer;
    public int surface;
    public int surfaceContainer;
    public int surfaceContainerHigh;
    public int surfaceBright;
    public int tertiary;
    public int onSurface;
    public int onSurfaceVariant;
    public int outline;

    public int glassBorder;
    public int glassBorderStrong;
    public int specularTop;
    public int specularEdge;
    public int shadowColor;
    public int cardSurface;
    public int cardSurfaceHover;
    public int success;
    public int warning;
    public int danger;

    public AetherPalette(int seedArgb, boolean darkMode) {
        update(seedArgb, darkMode, GlassMaterial.LIQUID_GLASS);
    }

    public AetherPalette(int seedArgb, boolean darkMode, GlassMaterial material) {
        update(seedArgb, darkMode, material);
    }

    public AetherPalette(ThemePreset preset, boolean darkMode, GlassMaterial material) {
        ThemePreset effective = preset != null ? preset : ThemePreset.OBSIDIAN_VIOLET;
        update(effective.seedArgb, darkMode, material);
    }

    public void update(int seedArgb, boolean darkMode) {
        update(seedArgb, darkMode, this.glassMaterial);
    }

    public void update(int seedArgb, boolean darkMode, GlassMaterial material) {
        this.seedArgb = seedArgb;
        this.darkMode = darkMode;
        this.glassMaterial = material != null ? material : GlassMaterial.LIQUID_GLASS;

        float[] hsb = Color.RGBtoHSB(
                (seedArgb >> 16) & 0xFF,
                (seedArgb >> 8) & 0xFF,
                seedArgb & 0xFF,
                null
        );
        float h = hsb[0];
        float rawSat = hsb[1];
        float accentSat = rawSat < 0.08f ? rawSat : Math.min(0.76f, Math.max(0.18f, rawSat));
        ThemePreset matchedPreset = ThemePreset.matchSeed(seedArgb);
        float tertiaryHue;
        float tertiarySat;
        if (matchedPreset != null) {
            float[] secHsb = Color.RGBtoHSB(
                    (matchedPreset.secondaryArgb >> 16) & 0xFF,
                    (matchedPreset.secondaryArgb >> 8) & 0xFF,
                    matchedPreset.secondaryArgb & 0xFF,
                    null
            );
            tertiaryHue = secHsb[0];
            tertiarySat = rawSat < 0.08f ? Math.min(0.18f, secHsb[1]) : Math.min(0.68f, Math.max(0.24f, secHsb[1]));
        } else {
            tertiaryHue = (h + 0.11f) % 1.0f;
            tertiarySat = Math.min(0.62f, accentSat + 0.04f);
        }

        if (darkMode) {
            float surfSat = switch (this.glassMaterial) {
                case OLED_DARK -> Math.min(0.025f, rawSat * 0.06f);
                case FROSTED_MATTE -> Math.min(0.045f, rawSat * 0.10f);
                case LIQUID_GLASS -> Math.min(0.055f, rawSat * 0.12f);
                default -> Math.min(0.055f, rawSat * 0.12f);
            };

            // Neutral obsidian / pitch-black surfaces (low chroma — never muddy purple/brown)
            switch (this.glassMaterial) {
                case OLED_DARK -> {
                    surface = hsbArgb(h, surfSat, 0.020f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.036f, 244);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.068f, 248);
                    surfaceBright = hsbArgb(h, surfSat, 0.118f, 252);
                    glassBorder = 0x26FFFFFF;
                    specularTop = 0x08FFFFFF;
                    specularEdge = 0x22FFFFFF;
                    shadowColor = 0x6E000000;
                    cardSurface = 0x0AFFFFFF;
                    cardSurfaceHover = 0x15FFFFFF;
                }
                case FROSTED_MATTE -> {
                    surface = hsbArgb(h, surfSat, 0.086f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.118f, 238);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.154f, 244);
                    surfaceBright = hsbArgb(h, surfSat, 0.205f, 248);
                    glassBorder = 0x20FFFFFF;
                    specularTop = 0x0AFFFFFF;
                    specularEdge = 0x1CFFFFFF;
                    shadowColor = 0x56000000;
                    cardSurface = 0x12FFFFFF;
                    cardSurfaceHover = 0x1EFFFFFF;
                }
                case LIQUID_GLASS -> {
                    surface = hsbArgb(h, surfSat, 0.072f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.102f, 222);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.142f, 236);
                    surfaceBright = hsbArgb(h, surfSat, 0.190f, 244);
                    glassBorder = 0x24FFFFFF;
                    specularTop = 0x14FFFFFF;
                    specularEdge = 0x32FFFFFF;
                    shadowColor = 0x50000000;
                    cardSurface = 0x0DFFFFFF;
                    cardSurfaceHover = 0x18FFFFFF;
                }
                default -> {
                    surface = hsbArgb(h, surfSat, 0.072f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.102f, 222);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.142f, 236);
                    surfaceBright = hsbArgb(h, surfSat, 0.190f, 244);
                    glassBorder = 0x24FFFFFF;
                    specularTop = 0x14FFFFFF;
                    specularEdge = 0x32FFFFFF;
                    shadowColor = 0x50000000;
                    cardSurface = 0x0DFFFFFF;
                    cardSurfaceHover = 0x18FFFFFF;
                }
            }

            float primaryVal = rawSat < 0.08f
                    ? 0.92f
                    : Math.max(0.84f, Math.min(0.98f, hsb[2] + 0.12f));
            float primarySat = accentSat;
            int darkPrimary = hsbArgb(h, primarySat, primaryVal, 255);
            // Lift mid-luminance dark accents (e.g. deep violet/blue) like M3 tone-80 so onPrimary meets WCAG AA >= 4.5:1
            while (primarySat > 0.20f
                    && (contrastRatio(darkPrimary, surface) < 4.55f
                    || Math.max(contrastRatio(0xFF0A0C12, darkPrimary), contrastRatio(0xFFFFFFFF, darkPrimary)) < 4.55f)) {
                primarySat = Math.max(0.20f, primarySat - 0.04f);
                primaryVal = Math.min(0.98f, primaryVal + 0.01f);
                darkPrimary = hsbArgb(h, primarySat, primaryVal, 255);
            }
            primary = darkPrimary;
            int preferredOnPrimary = rawSat < 0.12f
                    ? 0xFF0A0C12
                    : hsbArgb(h, Math.min(0.65f, primarySat), 0.12f, 255);
            onPrimary = ensureContrast(preferredOnPrimary, primary, 4.5f);
            primaryContainer = hsbArgb(h, Math.min(0.55f, accentSat * 0.85f), 0.28f, 236);
            onPrimaryContainer = ensureContrast(
                    hsbArgb(h, Math.min(0.24f, accentSat * 0.4f), 0.96f, 255),
                    primaryContainer,
                    4.5f
            );
            secondaryContainer = hsbArgb((h + 0.03f) % 1.0f, surfSat * 1.4f, 0.20f, 224);
            tertiary = hsbArgb(tertiaryHue, tertiarySat, 0.92f, 255);

            onSurface = 0xFFF4F5F8;
            onSurfaceVariant = 0xFFA6AAB9;
            outline = 0x22FFFFFF;
            glassBorderStrong = withAlpha(primary, 124);

            success = 0xFF34D399;
            warning = 0xFFFBBF24;
            danger = 0xFFF87171;
        } else {
            float surfSat = switch (this.glassMaterial) {
                case OLED_DARK -> Math.min(0.018f, rawSat * 0.04f);
                case FROSTED_MATTE -> Math.min(0.035f, rawSat * 0.07f);
                case LIQUID_GLASS -> Math.min(0.040f, rawSat * 0.08f);
                default -> Math.min(0.040f, rawSat * 0.08f);
            };

            switch (this.glassMaterial) {
                case OLED_DARK -> {
                    surface = hsbArgb(h, surfSat, 0.985f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.962f, 246);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.930f, 250);
                    surfaceBright = hsbArgb(h, surfSat, 0.996f, 252);
                    glassBorder = 0x2A000000;
                    specularTop = 0x22FFFFFF;
                    specularEdge = 0x58FFFFFF;
                    shadowColor = 0x28000000;
                    cardSurface = 0xB4FFFFFF;
                    cardSurfaceHover = 0xDAFFFFFF;
                }
                case FROSTED_MATTE -> {
                    surface = hsbArgb(h, surfSat, 0.956f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.932f, 240);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.898f, 246);
                    surfaceBright = hsbArgb(h, surfSat, 0.980f, 250);
                    glassBorder = 0x22000000;
                    specularTop = 0x1EFFFFFF;
                    specularEdge = 0x4AFFFFFF;
                    shadowColor = 0x22000000;
                    cardSurface = 0x9CFFFFFF;
                    cardSurfaceHover = 0xC6FFFFFF;
                }
                case LIQUID_GLASS -> {
                    surface = hsbArgb(h, surfSat, 0.965f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.940f, 226);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.905f, 238);
                    surfaceBright = hsbArgb(h, surfSat, 0.985f, 246);
                    glassBorder = 0x24000000;
                    specularTop = 0x36FFFFFF;
                    specularEdge = 0x6EFFFFFF;
                    shadowColor = 0x26000000;
                    cardSurface = 0x7AFFFFFF;
                    cardSurfaceHover = 0xA8FFFFFF;
                }
                default -> {
                    surface = hsbArgb(h, surfSat, 0.965f, 255);
                    surfaceContainer = hsbArgb(h, surfSat, 0.940f, 226);
                    surfaceContainerHigh = hsbArgb(h, surfSat, 0.905f, 238);
                    surfaceBright = hsbArgb(h, surfSat, 0.985f, 246);
                    glassBorder = 0x24000000;
                    specularTop = 0x36FFFFFF;
                    specularEdge = 0x6EFFFFFF;
                    shadowColor = 0x26000000;
                    cardSurface = 0x7AFFFFFF;
                    cardSurfaceHover = 0xA8FFFFFF;
                }
            }

            if (rawSat < 0.12f) {
                primary = hsbArgb(h, Math.min(0.10f, rawSat), 0.24f, 255);
            } else {
                float satLight = Math.min(0.84f, accentSat + 0.08f);
                float valLight = 0.60f;
                int candidate = hsbArgb(h, satLight, valLight, 255);
                // Ensure accent meets WCAG AA contrast (>= 4.5:1) against light surfaces and white onPrimary
                while (valLight > 0.30f
                        && (contrastRatio(candidate, surface) < 4.55f
                        || Math.max(contrastRatio(0xFFFFFFFF, candidate), contrastRatio(0xFF0A0C12, candidate)) < 4.55f)) {
                    valLight -= 0.03f;
                    candidate = hsbArgb(h, satLight, valLight, 255);
                }
                primary = candidate;
            }
            onPrimary = ensureContrast(0xFFFFFFFF, primary, 4.5f);
            primaryContainer = hsbArgb(h, Math.min(0.28f, accentSat * 0.45f), 0.94f, 242);
            onPrimaryContainer = ensureContrast(
                    hsbArgb(h, Math.min(0.75f, accentSat), 0.20f, 255),
                    primaryContainer,
                    4.5f
            );
            secondaryContainer = hsbArgb((h + 0.03f) % 1.0f, surfSat * 1.5f, 0.90f, 234);
            tertiary = hsbArgb(tertiaryHue, Math.min(0.72f, tertiarySat + 0.04f), 0.56f, 255);

            onSurface = 0xFF12141B;
            onSurfaceVariant = 0xFF4F5466;
            outline = 0x24000000;
            glassBorderStrong = withAlpha(primary, 146);

            success = 0xFF059669;
            warning = 0xFFB45309;
            danger = 0xFFDC2626;
        }
    }

    public void applyPreset(ThemePreset preset) {
        if (preset == null) {
            return;
        }
        update(preset.seedArgb, preset.defaultDarkMode, this.glassMaterial);
    }

    public void applyPreset(ThemePreset preset, boolean darkMode, GlassMaterial material) {
        ThemePreset effective = preset != null ? preset : ThemePreset.OBSIDIAN_VIOLET;
        update(effective.seedArgb, darkMode, material);
    }

    public void setGlassMaterial(GlassMaterial material) {
        GlassMaterial next = material != null ? material : GlassMaterial.LIQUID_GLASS;
        if (next != this.glassMaterial) {
            update(this.seedArgb, this.darkMode, next);
        }
    }

    public GlassMaterial getGlassMaterial() {
        return glassMaterial;
    }

    public static int withAlpha(int argb, int alpha0to255) {
        int a = Math.max(0, Math.min(255, alpha0to255));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /**
     * Computes WCAG 2.1 relative luminance in [0..1] for an RGB/ARGB color.
     */
    public static float relativeLuminance(int argb) {
        double r = srgbToLinear(((argb >> 16) & 0xFF) / 255.0);
        double g = srgbToLinear(((argb >> 8) & 0xFF) / 255.0);
        double b = srgbToLinear((argb & 0xFF) / 255.0);
        return (float) (0.2126 * r + 0.7152 * g + 0.0722 * b);
    }

    /**
     * Computes WCAG 2.1 contrast ratio in [1..21] between foreground and background colors.
     */
    public static float contrastRatio(int fgArgb, int bgArgb) {
        float l1 = relativeLuminance(fgArgb);
        float l2 = relativeLuminance(bgArgb);
        float lighter = Math.max(l1, l2);
        float darker = Math.min(l1, l2);
        return (lighter + 0.05f) / (darker + 0.05f);
    }

    /**
     * Returns {@code fgArgb} if it meets {@code minRatio} contrast against {@code bgArgb};
     * otherwise selects whichever crisp dark or light ink maximizes contrast while preserving alpha.
     */
    public static int ensureContrast(int fgArgb, int bgArgb, float minRatio) {
        if (contrastRatio(fgArgb, bgArgb) >= minRatio) {
            return fgArgb;
        }
        int alpha = (fgArgb >>> 24) & 0xFF;
        int darkInk = 0xFF0A0C12;
        int lightInk = 0xFFFFFFFF;
        int best = contrastRatio(darkInk, bgArgb) >= contrastRatio(lightInk, bgArgb) ? darkInk : lightInk;
        return withAlpha(best, alpha == 0 ? 255 : alpha);
    }

    private static double srgbToLinear(double channel) {
        return channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    /**
     * Resolves an animated accent color from any palette mode string used across modules.
     */
    public int resolvePalette(String mode, int baseArgb, float time, float speed) {
        return resolvePalette(mode, baseArgb, 0, time, speed);
    }

    /**
     * Resolves an animated accent color with optional secondary stop for two-tone gradients.
     */
    public int resolvePalette(String mode, int baseArgb, int secondaryArgb, float time, float speed) {
        if (mode == null) {
            return baseArgb;
        }
        float wave = 0.5f + 0.5f * (float) Math.sin(time * Math.max(0.1f, speed));
        return switch (mode) {
            case "Радуга", "Rainbow" -> rainbow(time * speed);
            case "Тема", "Theme" -> primary;
            case "Градиент", "Gradient" -> {
                int stopA = secondaryArgb != 0 ? baseArgb : primary;
                int stopB = secondaryArgb != 0 ? secondaryArgb : tertiary;
                yield lerpArgb(stopA, stopB, wave);
            }
            case "Киберпанк", "Cyberpunk" -> lerpArgb(0xFF00F0FF, 0xFFFF2A85, wave);
            case "Закат", "Неоновый закат", "Sunset" -> lerpArgb(0xFFFF6B35, 0xFFB5179E, wave);
            case "Огонь", "Огонь/Лава", "Огонь/Угли", "Fire" -> lerpArgb(0xFFFF4500, 0xFFFFB703, wave);
            case "Огонь/Кровь", "Blood" -> lerpArgb(0xFFDC2626, 0xFFFF6B35, wave);
            case "Стекло", "Glass" -> lerpArgb(withAlpha(primary, 210), 0xE6FFFFFF, 0.32f + 0.18f * wave);
            default -> baseArgb;
        };
    }

    /**
     * Resolves a complementary secondary color so two-tone shaders/effects never collapse primary == secondary.
     */
    public int resolveSecondaryPalette(String mode, int baseArgb, int secondaryArgb, float time, float speed) {
        if (mode == null) {
            return secondaryArgb != 0 ? secondaryArgb : tertiary;
        }
        float wave = 0.5f + 0.5f * (float) Math.sin(time * Math.max(0.1f, speed) + 1.57f);
        return switch (mode) {
            case "Радуга", "Rainbow" -> rainbow(time * speed + 0.28f);
            case "Тема", "Theme" -> tertiary;
            case "Градиент", "Gradient" -> {
                int stopA = secondaryArgb != 0 ? secondaryArgb : tertiary;
                int stopB = secondaryArgb != 0 ? baseArgb : primary;
                yield lerpArgb(stopA, stopB, wave);
            }
            case "Киберпанк", "Cyberpunk" -> lerpArgb(0xFFFF2A85, 0xFF7C3AED, wave);
            case "Закат", "Неоновый закат", "Sunset" -> lerpArgb(0xFFB5179E, 0xFFFFBE0B, wave);
            case "Огонь", "Огонь/Лава", "Огонь/Угли", "Fire" -> lerpArgb(0xFFFFB703, 0xFFEF4444, wave);
            case "Огонь/Кровь", "Blood" -> lerpArgb(0xFFFF6B35, 0xFF991B1B, wave);
            case "Стекло", "Glass" -> lerpArgb(withAlpha(tertiary, 195), 0xD8E2E8F0, 0.35f);
            default -> secondaryArgb != 0 ? secondaryArgb : tertiary;
        };
    }

    public static int rainbow(float t) {
        float hue = ((t % 1f) + 1f) % 1f;
        int rgb = Color.HSBtoRGB(hue, 0.78f, 0.98f);
        return 0xFF000000 | (rgb & 0x00FFFFFF);
    }

    public static int lerpArgb(int c1, int c2, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int a1 = (c1 >>> 24) & 0xFF;
        int r1 = (c1 >> 16) & 0xFF;
        int g1 = (c1 >> 8) & 0xFF;
        int b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF;
        int r2 = (c2 >> 16) & 0xFF;
        int g2 = (c2 >> 8) & 0xFF;
        int b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * clamped);
        int r = Math.round(r1 + (r2 - r1) * clamped);
        int g = Math.round(g1 + (g2 - g1) * clamped);
        int b = Math.round(b1 + (b2 - b1) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int hsbArgb(float h, float s, float b, int alpha) {
        int rgb = Color.HSBtoRGB(h, Math.max(0f, Math.min(1f, s)), Math.max(0f, Math.min(1f, b)));
        return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }
}
