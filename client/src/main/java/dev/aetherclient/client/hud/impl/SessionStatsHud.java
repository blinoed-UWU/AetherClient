package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

/**
 * Compact Liquid Glass card tracking session playtime (HH:MM:SS) and distance traveled.
 */
public final class SessionStatsHud extends HudElement {
    private final HudModule hudModule;
    private final long sessionStartMs = System.currentTimeMillis();
    private double totalDistance = 0.0;
    private double lastX = Double.NaN;
    private double lastZ = Double.NaN;

    public SessionStatsHud(HudModule hudModule) {
        super("session_stats", "Статистика сессии", 0.012f, 0.225f);
        setTitleEn("Session Stats");
        this.hudModule = hudModule;
        this.width = 148f;
        this.height = 46f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.sessionStats.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.sessionStats.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleSessionStats;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleSessionStats.asFloat();
        if (mc.player != null) {
            double px = mc.player.getX();
            double pz = mc.player.getZ();
            if (!Double.isNaN(lastX)) {
                double d = Math.hypot(px - lastX, pz - lastZ);
                if (d < 12.0) totalDistance += d;
            }
            lastX = px;
            lastZ = pz;
        }
        this.width = 148f;
        this.height = 46f;
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        long vg = engine.handle();
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        long sec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        String timeStr = h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
        String distStr = totalDistance >= 1000.0
                ? String.format(Locale.ROOT, "%.2fkm", totalDistance / 1000.0)
                : String.format(Locale.ROOT, "%.0fm", totalDistance);

        Render2D.drawTextBold(vg, I18n.tr("Сессия", "Session"), x + 10f, y + 14f, 9.4f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, timeStr, x + width - 10f, y + 14f, 9.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        Render2D.drawText(vg, I18n.tr("Пройдено", "Distance"), x + 10f, y + 32f, 8.8f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, distStr, x + width - 10f, y + 32f, 9.2f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }
}
