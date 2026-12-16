package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

/**
 * Fixed-interval (50ms) FPS and Ping sparkline graph using single-path NanoVG polylines
 * with translucent area fill and sliding-window auto-scaling.
 */
public final class FpsPingGraphHud extends HudElement {
    private static final int MAX_SAMPLES = 60;
    private static final float SAMPLE_INTERVAL_S = 0.05f;

    private final HudModule hudModule;
    private final float[] fpsSamples = new float[MAX_SAMPLES];
    private final float[] pingSamples = new float[MAX_SAMPLES];
    private int head = 0;
    private int count = 0;
    private float sampleAccum = 0f;
    private int currentFps = 0;
    private int currentPing = -1;

    public FpsPingGraphHud(HudModule hudModule) {
        super("fpsping", "График FPS и пинга", 0.988f, 0.740f);
        setTitleEn("FPS & Ping Graph");
        this.hudModule = hudModule;
        this.width = 160f;
        this.height = 50f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.fpsPing.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.fpsPing.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleFpsPing;
    }

    private void tickSample(MinecraftClient mc, float dt) {
        currentFps = mc.getCurrentFps();
        currentPing = -1;
        if (mc.player != null && mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) currentPing = entry.getLatency();
        }
        sampleAccum += dt;
        if (sampleAccum >= SAMPLE_INTERVAL_S) {
            sampleAccum = Math.min(sampleAccum - SAMPLE_INTERVAL_S, SAMPLE_INTERVAL_S);
            fpsSamples[head] = currentFps;
            pingSamples[head] = Math.min(400f, currentPing >= 0 ? currentPing : 0f);
            head = (head + 1) % MAX_SAMPLES;
            if (count < MAX_SAMPLES) count++;
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.width = 160f;
        this.height = 50f;
        this.elementScale = hudModule.scaleFpsPing.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        tickSample(mc, dt);
        this.width = 160f;
        this.height = 50f;
        long vg = engine.handle();

        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        Render2D.drawTextBold(vg, currentFps + " FPS", x + 10f, y + 13.5f, 10.4f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        String ping = currentPing >= 0 ? currentPing + " ms" : "--";
        int pingCol = currentPing > 140 ? 0xFFFFB4AB : palette.tertiary;
        Render2D.drawTextBold(vg, ping, x + width - 10f, y + 13.5f, 10.0f, pingCol,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        float gx = x + 8f;
        float gy = y + 24f;
        float gw = width - 16f;
        float gh = 18f;
        Render2D.drawRoundedRect(vg, gx, gy, gw, gh, 3.5f, AetherPalette.withAlpha(palette.onSurface, 18));

        if (count > 1) {
            float maxFps = 60f;
            float maxPing = 40f;
            for (int i = 0; i < count; i++) {
                if (fpsSamples[i] > maxFps) maxFps = fpsSamples[i];
                if (pingSamples[i] > maxPing) maxPing = pingSamples[i];
            }
            float stepX = gw / (MAX_SAMPLES - 1);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                // FPS gradient fill
                NVGColor cTop = NanoVgEngine.argbToNvg(AetherPalette.withAlpha(palette.primary, 68), NVGColor.malloc(stack));
                NVGColor cBot = NanoVgEngine.argbToNvg(AetherPalette.withAlpha(palette.primary, 0), NVGColor.malloc(stack));
                NVGPaint fillPaint = NVGPaint.malloc(stack);
                NanoVG.nvgLinearGradient(vg, gx, gy, gx, gy + gh, cTop, cBot, fillPaint);

                NanoVG.nvgBeginPath(vg);
                float lastPx = gx;
                for (int i = 0; i < count; i++) {
                    int idx = (head - count + i + MAX_SAMPLES * 2) % MAX_SAMPLES;
                    float px = gx + i * stepX;
                    float py = gy + gh - (fpsSamples[idx] / maxFps) * (gh - 2.5f) - 1f;
                    if (i == 0) NanoVG.nvgMoveTo(vg, px, py);
                    else NanoVG.nvgLineTo(vg, px, py);
                    lastPx = px;
                }
                NanoVG.nvgLineTo(vg, lastPx, gy + gh);
                NanoVG.nvgLineTo(vg, gx, gy + gh);
                NanoVG.nvgClosePath(vg);
                NanoVG.nvgFillPaint(vg, fillPaint);
                NanoVG.nvgFill(vg);

                // FPS polyline
                NVGColor fpsCol = NanoVgEngine.argbToNvg(palette.primary, NVGColor.malloc(stack));
                NanoVG.nvgBeginPath(vg);
                for (int i = 0; i < count; i++) {
                    int idx = (head - count + i + MAX_SAMPLES * 2) % MAX_SAMPLES;
                    float px = gx + i * stepX;
                    float py = gy + gh - (fpsSamples[idx] / maxFps) * (gh - 2.5f) - 1f;
                    if (i == 0) NanoVG.nvgMoveTo(vg, px, py);
                    else NanoVG.nvgLineTo(vg, px, py);
                }
                NanoVG.nvgLineJoin(vg, NanoVG.NVG_ROUND);
                NanoVG.nvgStrokeWidth(vg, 1.35f);
                NanoVG.nvgStrokeColor(vg, fpsCol);
                NanoVG.nvgStroke(vg);

                // Ping polyline (only if server ping is present)
                if (currentPing >= 0) {
                    NVGColor pCol = NanoVgEngine.argbToNvg(AetherPalette.withAlpha(pingCol, 210), NVGColor.malloc(stack));
                    NanoVG.nvgBeginPath(vg);
                    for (int i = 0; i < count; i++) {
                        int idx = (head - count + i + MAX_SAMPLES * 2) % MAX_SAMPLES;
                        float px = gx + i * stepX;
                        float py = gy + gh - (pingSamples[idx] / maxPing) * (gh - 2.5f) - 1f;
                        if (i == 0) NanoVG.nvgMoveTo(vg, px, py);
                        else NanoVG.nvgLineTo(vg, px, py);
                    }
                    NanoVG.nvgStrokeWidth(vg, 1.05f);
                    NanoVG.nvgStrokeColor(vg, pCol);
                    NanoVG.nvgStroke(vg);
                }
            }
        }
    }
}
