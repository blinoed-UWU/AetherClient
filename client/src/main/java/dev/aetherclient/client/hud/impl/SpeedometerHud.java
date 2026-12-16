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
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.util.Locale;

/**
 * Fixed-interval (50ms) horizontal speed graph with sliding-window peak scaling
 * and a single-path NanoVG polyline + translucent area fill.
 */
public final class SpeedometerHud extends HudElement {
    private static final int MAX_SAMPLES = 48;
    private static final float SAMPLE_INTERVAL_S = 0.05f;

    private final HudModule hudModule;
    private final float[] samples = new float[MAX_SAMPLES];
    private int head = 0;
    private int count = 0;
    private float sampleAccum = 0f;
    private float currentBps = 0f;
    private float smoothPeak = 6f;

    public SpeedometerHud(HudModule hudModule) {
        super("speedometer", "Спидометр", 0.340f, 0.905f);
        setTitleEn("Speedometer");
        this.hudModule = hudModule;
        this.width = 148f;
        this.height = 48f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.speedometer.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.speedometer.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleSpeedometer;
    }

    private void tickSample(MinecraftClient mc, float dt) {
        double bps = 0.0;
        if (mc.player != null) {
            double dx = mc.player.getX() - mc.player.lastRenderX;
            double dz = mc.player.getZ() - mc.player.lastRenderZ;
            bps = Math.hypot(dx, dz) * 20.0;
        }
        currentBps += ((float) bps - currentBps) * Math.min(1f, dt * 14f);

        sampleAccum += dt;
        if (sampleAccum >= SAMPLE_INTERVAL_S) {
            sampleAccum = Math.min(sampleAccum - SAMPLE_INTERVAL_S, SAMPLE_INTERVAL_S);
            samples[head] = currentBps;
            head = (head + 1) % MAX_SAMPLES;
            if (count < MAX_SAMPLES) count++;
        }

        float windowMax = 5.6f; // standard sprint speed baseline
        for (int i = 0; i < count; i++) {
            if (samples[i] > windowMax) windowMax = samples[i];
        }
        smoothPeak += (windowMax - smoothPeak) * Math.min(1f, dt * 4f);
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.width = 148f;
        this.height = 48f;
        this.elementScale = hudModule.scaleSpeedometer.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        tickSample(mc, dt);
        this.width = 148f;
        this.height = 48f;
        long vg = engine.handle();

        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        String value = String.format(Locale.ROOT, "%.1f", currentBps);
        Render2D.drawTextBold(vg, value, x + 10f, y + 14.5f, 15.5f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        float valW = Render2D.measureTextBold(vg, value, 15.5f);
        Render2D.drawText(vg, I18n.tr("б/с", "b/s"), x + 10f + valW + 4f,
                y + 16f, 8.8f, palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        float gx = x + 8f;
        float gy = y + 26f;
        float gw = width - 16f;
        float gh = 15f;
        Render2D.drawRoundedRect(vg, gx, gy, gw, gh, 3.5f, AetherPalette.withAlpha(palette.onSurface, 18));

        if (count > 1) {
            float max = Math.max(4f, smoothPeak);
            float stepX = gw / (MAX_SAMPLES - 1);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                // Area gradient fill
                NVGColor cTop = NanoVgEngine.argbToNvg(AetherPalette.withAlpha(palette.primary, 75), NVGColor.malloc(stack));
                NVGColor cBot = NanoVgEngine.argbToNvg(AetherPalette.withAlpha(palette.primary, 0), NVGColor.malloc(stack));
                NVGPaint fillPaint = NVGPaint.malloc(stack);
                NanoVG.nvgLinearGradient(vg, gx, gy, gx, gy + gh, cTop, cBot, fillPaint);

                NanoVG.nvgBeginPath(vg);
                float lastPx = gx;
                for (int i = 0; i < count; i++) {
                    int idx = (head - count + i + MAX_SAMPLES * 2) % MAX_SAMPLES;
                    float px = gx + i * stepX;
                    float py = gy + gh - Math.min(1f, samples[idx] / max) * (gh - 2.5f) - 1f;
                    if (i == 0) NanoVG.nvgMoveTo(vg, px, py);
                    else NanoVG.nvgLineTo(vg, px, py);
                    lastPx = px;
                }
                NanoVG.nvgLineTo(vg, lastPx, gy + gh);
                NanoVG.nvgLineTo(vg, gx, gy + gh);
                NanoVG.nvgClosePath(vg);
                NanoVG.nvgFillPaint(vg, fillPaint);
                NanoVG.nvgFill(vg);

                // Crisp single-path polyline stroke
                NVGColor strokeCol = NanoVgEngine.argbToNvg(palette.primary, NVGColor.malloc(stack));
                NanoVG.nvgBeginPath(vg);
                for (int i = 0; i < count; i++) {
                    int idx = (head - count + i + MAX_SAMPLES * 2) % MAX_SAMPLES;
                    float px = gx + i * stepX;
                    float py = gy + gh - Math.min(1f, samples[idx] / max) * (gh - 2.5f) - 1f;
                    if (i == 0) NanoVG.nvgMoveTo(vg, px, py);
                    else NanoVG.nvgLineTo(vg, px, py);
                }
                NanoVG.nvgLineJoin(vg, NanoVG.NVG_ROUND);
                NanoVG.nvgStrokeWidth(vg, 1.4f);
                NanoVG.nvgStrokeColor(vg, strokeCol);
                NanoVG.nvgStroke(vg);
            }
        }
    }
}
