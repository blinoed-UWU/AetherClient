package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.nanovg.NanoVG;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Tape compass with 15-degree ticks, smooth edge alpha fade, and integrated biome/dimension caption.
 */
public final class CompassHud extends HudElement {
    private static final String[] DIRS_RU = {"С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ"};
    private static final String[] DIRS_EN = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private final HudModule hudModule;

    public CompassHud(HudModule hudModule) {
        super("compass", "Компас", 0.500f, 0.075f);
        setTitleEn("Compass");
        this.hudModule = hudModule;
        this.width = 216f;
        this.height = 42f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.compass.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.compass.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleCompass;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.width = 216f;
        this.height = 42f;
        this.elementScale = hudModule.scaleCompass.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        this.width = 216f;
        this.height = 42f;
        long vg = engine.handle();

        Render2D.drawHudGlass(engine, x, y, width, height, 10f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        // MC yaw: 0=S, 90=W, 180=N, 270=E -> convert to compass bearing where 0=N, 90=E, 180=S, 270=W
        float rawYaw = mc.player != null ? mc.player.getYaw() : 180f;
        float compassYaw = ((rawYaw + 180f) % 360f + 360f) % 360f;
        float cx = x + width * 0.5f;
        float tapeY = y + 14f;
        float half = width * 0.5f - 14f;

        Render2D.pushScissor(vg, x + 6f, y + 2f, width - 12f, 26f);
        // 15-degree minor ticks + 45-degree cardinal/ordinal labels
        for (int deg = 0; deg < 360; deg += 15) {
            float off = normalizeAngle(deg - compassYaw);
            if (off < -90f || off > 90f) continue;
            float px = cx + (off / 90f) * half;
            float edgeFade = Math.max(0f, Math.min(1f, 1f - Math.abs(off) / 90f));
            int alpha = Math.round(edgeFade * 240f);
            if (alpha < 10) continue;

            if (deg % 45 == 0) {
                int idx = (deg / 45) % 8;
                boolean card = (idx % 2 == 0);
                String label = I18n.tr(DIRS_RU[idx], DIRS_EN[idx]);
                int col = card ? palette.primary : palette.onSurfaceVariant;
                Render2D.drawTextBold(vg, label, px, tapeY, card ? 10.6f : 8.8f,
                        AetherPalette.withAlpha(col, alpha),
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawRoundedRect(vg, px - 0.5f, y + 21f, 1f, 3.5f, 0.5f,
                        AetherPalette.withAlpha(col, Math.round(alpha * 0.75f)));
            } else {
                Render2D.drawRoundedRect(vg, px - 0.5f, y + 22f, 1f, 2.2f, 0.5f,
                        AetherPalette.withAlpha(palette.onSurfaceVariant, Math.round(alpha * 0.45f)));
            }
        }
        Render2D.popScissor(vg);

        // Top center triangle pointer
        Render2D.drawFilledPoly3(vg, cx, y + 5.5f, cx - 3f, y + 2f, cx + 3f, y + 2f, palette.primary, 0, 0f);

        // Integrated biome + bearing degree caption cleanly inside height
        String caption = biomeLabel(mc);
        if (caption.isEmpty()) caption = dimensionLabel(mc);
        String line = caption + "  ·  " + Math.round(compassYaw) + "°";
        Render2D.drawText(vg, line, cx, y + 33.5f, 8.6f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
    }

    private static String dimensionLabel(MinecraftClient mc) {
        if (mc.world == null) return I18n.tr("Мир", "Overworld");
        String path = mc.world.getRegistryKey().getValue().getPath();
        return switch (path) {
            case "the_nether" -> I18n.tr("Незер", "Nether");
            case "the_end" -> I18n.tr("Энд", "End");
            default -> I18n.tr("Мир", "Overworld");
        };
    }

    private static BlockPos lastBiomePos;
    private static String cachedBiomeLabel = "";

    private static String biomeLabel(MinecraftClient mc) {
        try {
            if (mc.world == null || mc.player == null) return "";
            BlockPos pos = mc.player.getBlockPos();
            if (pos.equals(lastBiomePos)) return cachedBiomeLabel;
            lastBiomePos = pos;
            Object entry = mc.world.getBiome(pos);
            if (entry == null) return "";
            Method getKey = entry.getClass().getMethod("getKey");
            Object opt = getKey.invoke(entry);
            Object key = opt.getClass().getMethod("get").invoke(opt);
            Object id = key.getClass().getMethod("getValue").invoke(key);
            String path = (String) id.getClass().getMethod("getPath").invoke(id);
            if (path == null || path.isEmpty()) return "";
            String clean = path.replace('_', ' ');
            String label = clean.substring(0, 1).toUpperCase(Locale.ROOT) + clean.substring(1);
            cachedBiomeLabel = label;
            return label;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static float normalizeAngle(float deg) {
        float d = deg % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }
}
