package dev.aetherclient.client.theme;

import java.awt.Color;

/**
 * Computes restrained, neutral obsidian/alabaster tonal surfaces with chromatic accent tokens
 * from a single seed color and dark/light flag, plus unified animated palette resolution.
 */
public final class AetherPalette {
    public int seedArgb;
    public boolean darkMode;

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

    public AetherPalette(int seedArgb, boolean darkMode) {
        update(seedArgb, darkMode);
    }

    public void update(int seedArgb, boolean darkMode) {
        this.seedArgb = seedArgb;
        this.darkMode = darkMode;

        float[] hsb = Color.RGBtoHSB(
                (seedArgb >> 16) & 0xFF,
                (seedArgb >> 8) & 0xFF,
                seedArgb & 0xFF,
                null
        );
        float h = hsb[0];
        float rawSat = hsb[1];
        float accentSat = rawSat < 0.08f ? rawSat : Math.min(0.76f, Math.max(0.18f, rawSat));
        float tertiaryHue = (h + 0.11f) % 1.0f;

        if (darkMode) {
            float surfSat = Math.min(0.055f, rawSat * 0.12f);
            primary = hsbArgb(h, accentSat, Math.max(0.84f, Math.min(0.98f, hsb[2] + 0.12f)), 255);
            onPrimary = rawSat < 0.12f ? 0xFF101116 : hsbArgb(h, Math.min(0.65f, accentSat), 0.14f, 255);
            primaryContainer = hsbArgb(h, Math.min(0.55f, accentSat * 0.85f), 0.30f, 235);
            onPrimaryContainer = hsbArgb(h, Math.min(0.24f, accentSat * 0.4f), 0.96f, 255);
            secondaryContainer = hsbArgb((h + 0.03f) % 1.0f, surfSat * 1.4f, 0.20f, 224);
            tertiary = hsbArgb(tertiaryHue, Math.min(0.62f, accentSat + 0.04f), 0.92f, 255);

            // Neutral obsidian surfaces (low chroma — never muddy purple/brown)
            surface = hsbArgb(h, surfSat, 0.072f, 255);
            surfaceContainer = hsbArgb(h, surfSat, 0.102f, 222);
            surfaceContainerHigh = hsbArgb(h, surfSat, 0.142f, 236);
            surfaceBright = hsbArgb(h, surfSat, 0.190f, 244);

            onSurface = 0xFFF4F4F7;
            onSurfaceVariant = 0xFFA3A6B5;
            outline = 0x20FFFFFF;
        } else {
            float surfSat = Math.min(0.04f, rawSat * 0.08f);
            primary = hsbArgb(h, Math.min(0.82f, accentSat + 0.08f), 0.62f, 255);
            onPrimary = 0xFFFFFFFF;
            primaryContainer = hsbArgb(h, Math.min(0.28f, accentSat * 0.45f), 0.94f, 242);
            onPrimaryContainer = hsbArgb(h, Math.min(0.75f, accentSat), 0.22f, 255);
            secondaryContainer = hsbArgb((h + 0.03f) % 1.0f, surfSat * 1.5f, 0.90f, 234);
            tertiary = hsbArgb(tertiaryHue, Math.min(0.68f, accentSat + 0.06f), 0.60f, 255);

            surface = hsbArgb(h, surfSat, 0.965f, 255);
            surfaceContainer = hsbArgb(h, surfSat, 0.940f, 226);
            surfaceContainerHigh = hsbArgb(h, surfSat, 0.905f, 238);
            surfaceBright = hsbArgb(h, surfSat, 0.985f, 246);

            onSurface = 0xFF14151C;
            onSurfaceVariant = 0xFF56596B;
            outline = 0x22000000;
        }
    }

    public static int withAlpha(int argb, int alpha0to255) {
        int a = Math.max(0, Math.min(255, alpha0to255));
        return (a << 24) | (argb & 0x00FFFFFF);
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
        if (mode == null) return baseArgb;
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
        if (mode == null) return secondaryArgb != 0 ? secondaryArgb : tertiary;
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
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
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
