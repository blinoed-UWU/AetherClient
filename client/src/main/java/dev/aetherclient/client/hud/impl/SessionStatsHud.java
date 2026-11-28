package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

/**
 * Compact Liquid Glass card tracking session playtime and distance traveled.
 */
public final class SessionStatsHud extends HudElement {
    private final HudModule hudModule;
    private final long sessionStartMs = System.currentTimeMillis();
    private double totalDistance = 0.0;
    private double lastX = Double.NaN;
    private double lastZ = Double.NaN;

    public SessionStatsHud(HudModule hudModule) {
        super("session_stats", "Статистика сессии", 0.015f, 0.24f);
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
    public void render(MinecraftClient mc, NanoVgEngine engine, AetherPalette palette, float x, float y, float screenW, float screenH, boolean editMode, float dt) {
        long vg = engine.handle();
        Render2D.drawLiquidGlassPanel(engine, x, y, width, height, 10f, screenW, screenH, palette,
                hudModule.glassOpacity.asFloat(), -999f, -999f, 0f);

        long sec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
        String timeStr = String.format("%02d:%02d", sec / 60L, sec % 60L);
        String distStr = String.format("%.0fm", totalDistance);

        Render2D.drawTextBold(vg, I18n.tr("Сессия", "Session"), x + 10f, y + 13f, 9.5f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, timeStr, x + width - 10f, y + 13f, 9.5f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        Render2D.drawText(vg, I18n.tr("Пройдено", "Distance"), x + 10f, y + 31f, 9.0f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, distStr, x + width - 10f, y + 31f, 9.0f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }
}
