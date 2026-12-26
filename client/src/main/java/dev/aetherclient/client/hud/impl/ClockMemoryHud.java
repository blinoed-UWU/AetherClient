package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Live clock (24h/12h), Minecraft world day + sun/moon indicator, JVM RAM usage bar,
 * estimated server TPS (computed cleanly in {@link #onTick}), and active entity count.
 */
public final class ClockMemoryHud extends HudElement {
    private static final DateTimeFormatter FMT_24H = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
    private static final DateTimeFormatter FMT_12H = DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.ROOT);

    private final HudModule hudModule;

    // TPS estimation state updated strictly in onTick(mc)
    private Object lastWorld;
    private long lastWorldAgeTicks = -1L;
    private long windowStartNs = 0L;
    private long windowAccumTicks = 0L;
    private float estimatedTps = 20.0f;

    // Cached formatted strings (updated every 250ms to eliminate per-frame allocations)
    private long lastFormatMs = 0L;
    private boolean lastFormat24h = true;
    private String cachedTimeStr = "00:00:00";
    private long cachedUsedMb = 0L;
    private long cachedMaxMb = 1024L;
    private float smoothRamRatio = 0.25f;

    public ClockMemoryHud(HudModule hudModule) {
        super("clock_memory", "Часы и ОЗУ/TPS", 0.012f, 0.295f);
        setTitleEn("Clock & RAM/TPS");
        this.hudModule = hudModule;
        this.width = 162f;
        this.height = 64f;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc == null || mc.world == null || mc.world.getLevelProperties() == null) {
            lastWorld = null;
            lastWorldAgeTicks = -1L;
            windowAccumTicks = 0L;
            return;
        }
        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            lastWorldAgeTicks = mc.world.getLevelProperties().getTime();
            windowStartNs = System.nanoTime();
            windowAccumTicks = 0L;
            estimatedTps = 20.0f;
            return;
        }

        long worldTicks = mc.world.getLevelProperties().getTime();
        long nowNs = System.nanoTime();
        if (lastWorldAgeTicks < 0L) {
            lastWorldAgeTicks = worldTicks;
            windowStartNs = nowNs;
            windowAccumTicks = 0L;
            return;
        }

        long deltaTicks = worldTicks - lastWorldAgeTicks;
        lastWorldAgeTicks = worldTicks;
        if (deltaTicks > 0L && deltaTicks <= 100L) {
            windowAccumTicks += deltaTicks;
        }

        long elapsedNs = nowNs - windowStartNs;
        if (elapsedNs >= 1_000_000_000L) {
            float elapsedSec = elapsedNs / 1_000_000_000f;
            float sampleTps = Math.max(0f, Math.min(20.0f, windowAccumTicks / elapsedSec));
            estimatedTps = estimatedTps * 0.65f + sampleTps * 0.35f;
            windowStartNs = nowNs;
            windowAccumTicks = 0L;
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.showClockMemory.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.showClockMemory.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleClockMemory;
    }

    private float computeHeight() {
        float h = 24f; // Top clock + entities header row
        if (hudModule.clockShowMcDay.isEnabled() || hudModule.clockShowTps.isEnabled()) {
            h += 17f;
        }
        if (hudModule.clockShowRam.isEnabled()) {
            h += 22f;
        }
        return h;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleClockMemory.asFloat();
        this.width = 166f;
        this.height = computeHeight();
    }

    private void refreshTimeAndMemoryIfNeeded() {
        long now = System.currentTimeMillis();
        boolean use24h = hudModule.clock24h.isEnabled();
        if (now - lastFormatMs < 250L && use24h == lastFormat24h) {
            return;
        }
        lastFormatMs = now;
        lastFormat24h = use24h;
        cachedTimeStr = LocalTime.now().format(use24h ? FMT_24H : FMT_12H);

        Runtime rt = Runtime.getRuntime();
        long max = Math.max(1L, rt.maxMemory());
        long used = Math.max(0L, rt.totalMemory() - rt.freeMemory());
        cachedMaxMb = max / (1024L * 1024L);
        cachedUsedMb = used / (1024L * 1024L);
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        this.width = 166f;
        this.height = computeHeight();
        refreshTimeAndMemoryIfNeeded();

        long vg = engine.handle();
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        // Row 1: Clock icon + real-world clock + active rendered/loaded entity count
        float curY = y + 13.5f;
        Render2D.drawIcon(vg, Render2D.IconType.CLOCK, x + 13.5f, curY, 11.5f, palette.primary);
        Render2D.drawTextBold(vg, cachedTimeStr, x + 23f, curY + 0.3f, 10.2f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        int entityCount = (mc != null && mc.world != null) ? mc.world.getRegularEntityCount() : 0;
        String entStr = "E: " + entityCount;
        Render2D.drawText(vg, entStr, x + width - 9.5f, curY + 0.3f, 8.6f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        // Row 2: MC Day + Sun/Moon glyph & Server TPS
        boolean showDay = hudModule.clockShowMcDay.isEnabled();
        boolean showTps = hudModule.clockShowTps.isEnabled();
        if (showDay || showTps) {
            curY += 17f;
            if (showDay) {
                long timeOfDay = (mc != null && mc.world != null) ? mc.world.getTimeOfDay() : 6000L;
                long mcDay = Math.max(0L, timeOfDay / 24000L);
                long dayTicks = ((timeOfDay % 24000L) + 24000L) % 24000L;
                boolean isDaytime = dayTicks < 13000L;
                if (isDaytime) {
                    Render2D.drawIcon(vg, Render2D.IconType.SUN, x + 13.5f, curY, 10.5f, 0xFFFBBF24);
                } else {
                    drawCrescentMoon(vg, x + 13.5f, curY, 4.2f, 0xFF93C5FD);
                }
                String dayLabel = I18n.tr("День ", "Day ") + mcDay;
                Render2D.drawText(vg, dayLabel, x + 23f, curY + 0.3f, 8.8f, palette.onSurfaceVariant,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            }

            if (showTps) {
                int tpsCol = estimatedTps >= 18.0f ? palette.success
                        : (estimatedTps >= 14.0f ? palette.warning : palette.danger);
                String tpsStr = String.format(Locale.ROOT, "%.1f TPS", estimatedTps);
                float alignX = showDay ? (x + width - 9.5f) : (x + 10f);
                int align = showDay
                        ? (NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE)
                        : (NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawTextBold(vg, tpsStr, alignX, curY + 0.3f, 8.8f, tpsCol, align);
            }
        }

        // Row 3: JVM RAM usage bar
        if (hudModule.clockShowRam.isEnabled()) {
            curY += 15f;
            float targetRatio = Math.max(0f, Math.min(1f, cachedUsedMb / (float) Math.max(1L, cachedMaxMb)));
            smoothRamRatio += (targetRatio - smoothRamRatio) * Math.min(1f, dt * 8f);
            int pct = Math.round(smoothRamRatio * 100f);

            Render2D.drawText(vg, "RAM", x + 10f, curY, 8.2f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            String memText = cachedUsedMb + " / " + cachedMaxMb + " MB (" + pct + "%)";
            Render2D.drawTextBold(vg, memText, x + width - 9.5f, curY, 8.2f, palette.onSurface,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            float barX = x + 10f;
            float barY = curY + 7.2f;
            float barW = width - 19.5f;
            Render2D.drawRoundedRect(vg, barX, barY, barW, 2.6f, 1.3f, AetherPalette.withAlpha(palette.onSurface, 26));
            int ramCol = smoothRamRatio > 0.88f ? palette.danger
                    : (smoothRamRatio > 0.72f ? palette.warning : palette.primary);
            Render2D.drawRoundedRect(vg, barX, barY, Math.max(2.6f, barW * smoothRamRatio), 2.6f, 1.3f, ramCol);
        }
    }

    private static void drawCrescentMoon(long vg, float cx, float cy, float r, int argb) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor col = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgArc(vg, cx, cy, r, (float) (Math.PI * 0.22), (float) (Math.PI * 1.62), NanoVG.NVG_CW);
            NanoVG.nvgQuadTo(vg, cx - r * 0.15f, cy - r * 0.10f,
                    cx + (float) Math.cos(Math.PI * 0.22) * r,
                    cy + (float) Math.sin(Math.PI * 0.22) * r);
            NanoVG.nvgClosePath(vg);
            NanoVG.nvgFillColor(vg, col);
            NanoVG.nvgFill(vg);
        }
    }
}
