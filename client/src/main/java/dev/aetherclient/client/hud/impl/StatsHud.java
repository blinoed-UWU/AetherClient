package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.impl.NameProtectModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

public final class StatsHud extends HudElement {
    private static final String[] DIRS_RU = {"Ю", "ЮЗ", "З", "СЗ", "С", "СВ", "В", "ЮВ"};
    private static final String[] DIRS_EN = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    private final HudModule hudModule;
    private final NameProtectModule nameProtect;
    private final long sessionStartMs = System.currentTimeMillis();
    private float smoothWidth = 164f;

    public StatsHud(HudModule hudModule, NameProtectModule nameProtect) {
        super("stats", "Статус и скорость", 0.012f, 0.165f);
        setTitleEn("Speed & Stats");
        this.hudModule = hudModule;
        this.nameProtect = nameProtect;
        this.width = 164f;
        this.height = 26f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.stats.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.stats.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleStats;
    }

    private String buildText(MinecraftClient mc) {
        double bps = 0.0;
        String dir = "N";
        if (mc.player != null) {
            double dx = mc.player.getX() - mc.player.lastRenderX;
            double dz = mc.player.getZ() - mc.player.lastRenderZ;
            bps = Math.hypot(dx, dz) * 20.0;
            float yaw = ((mc.player.getYaw() % 360f) + 360f) % 360f;
            int idx = Math.round(yaw / 45f) % 8;
            dir = I18n.tr(DIRS_RU[idx], DIRS_EN[idx]);
        }
        long sec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
        String time = formatDuration(sec);
        String user = mc.player != null ? nameProtect.mask(mc.player.getName().getString()) : "Player";
        return String.format(Locale.ROOT, "%s  ·  %.1f BPS  ·  %s  ·  %s", user, bps, dir, time);
    }

    private static String formatDuration(long sec) {
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleStats.asFloat();
        String text = buildText(mc);
        float target = Math.max(128f, Render2D.measureTextBold(engine.handle(), text, 9.6f) + 22f);
        if (Math.abs(target - smoothWidth) > 24f) smoothWidth = target;
        this.width = smoothWidth;
        this.height = 26f;
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        String text = buildText(mc);
        long vg = engine.handle();
        float target = Math.max(128f, Render2D.measureTextBold(vg, text, 9.6f) + 22f);
        smoothWidth += (target - smoothWidth) * Math.min(1f, dt * 8f);
        this.width = smoothWidth;
        this.height = 26f;

        Render2D.drawHudGlass(engine, x, y, width, height, 9f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());
        Render2D.drawTextBold(vg, text, x + width * 0.5f, y + height * 0.5f + 0.3f, 9.6f,
                palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
    }
}
