package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Interactive hotkey stopwatch with split-lap tracking, optional centisecond precision,
 * and automatic fade-out when reset to {@code 00:00}.
 */
public final class StopwatchHud extends HudElement {
    private static final int MAX_VISIBLE_LAPS = 4;

    private record LapEntry(int number, long totalMs, long splitDeltaMs) {}

    private final HudModule hudModule;
    private final List<LapEntry> laps = new ArrayList<>();
    private final List<LapEntry> snapshotLaps = new ArrayList<>();

    private boolean running = false;
    private long accumulatedNs = 0L;
    private long runStartedNs = 0L;
    private long lastLapTotalMs = 0L;
    private int totalLapCounter = 0;

    private long snapshotElapsedMs = 0L;
    private boolean hasSnapshot = false;
    private float pulsePhase = 0f;

    public StopwatchHud(HudModule hudModule) {
        super("stopwatch", "Секундомер", 0.500f, 0.145f);
        setTitleEn("Stopwatch");
        this.hudModule = hudModule;
        this.width = 148f;
        this.height = 32f;
    }

    /**
     * Handles keyboard/mouse bind events for start/pause, Shift+toggle split lap, and reset.
     *
     * @return {@code true} if the key event matched an active stopwatch bind
     */
    public boolean onKey(int key, int action, int modifiers) {
        if (!isActive() || action != GLFW.GLFW_PRESS || key == GLFW.GLFW_KEY_UNKNOWN) {
            return false;
        }
        Integer toggleVal = hudModule.stopwatchToggleKey.getValue();
        int toggleKey = toggleVal != null ? toggleVal : GLFW.GLFW_KEY_UNKNOWN;
        if (toggleKey != GLFW.GLFW_KEY_UNKNOWN && key == toggleKey) {
            boolean shiftHeld = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
            if (shiftHeld && (running || getElapsedMs() > 0L)) {
                recordLap();
            } else {
                toggle();
            }
            return true;
        }

        Integer resetVal = hudModule.stopwatchResetKey.getValue();
        int resetKey = resetVal != null ? resetVal : GLFW.GLFW_KEY_UNKNOWN;
        if (resetKey != GLFW.GLFW_KEY_UNKNOWN && key == resetKey) {
            reset();
            return true;
        }
        return false;
    }

    public void toggle() {
        if (running) {
            accumulatedNs += Math.max(0L, System.nanoTime() - runStartedNs);
            running = false;
        } else {
            runStartedNs = System.nanoTime();
            running = true;
        }
        captureSnapshot();
    }

    public void reset() {
        captureSnapshot();
        running = false;
        accumulatedNs = 0L;
        runStartedNs = 0L;
        lastLapTotalMs = 0L;
        totalLapCounter = 0;
        laps.clear();
    }

    public void recordLap() {
        long totalMs = getElapsedMs();
        if (totalMs <= 0L && !running) {
            return;
        }
        totalLapCounter++;
        long splitMs = Math.max(0L, totalMs - lastLapTotalMs);
        lastLapTotalMs = totalMs;
        laps.add(new LapEntry(totalLapCounter, totalMs, splitMs));
        while (laps.size() > MAX_VISIBLE_LAPS) {
            laps.remove(0);
        }
        captureSnapshot();
    }

    private long getElapsedNs() {
        if (!running) {
            return accumulatedNs;
        }
        return accumulatedNs + Math.max(0L, System.nanoTime() - runStartedNs);
    }

    private long getElapsedMs() {
        return getElapsedNs() / 1_000_000L;
    }

    private void captureSnapshot() {
        long ms = getElapsedMs();
        if (ms > 0L || running || !laps.isEmpty()) {
            snapshotElapsedMs = ms;
            snapshotLaps.clear();
            snapshotLaps.addAll(laps);
            hasSnapshot = true;
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.showStopwatch.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.showStopwatch.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleStopwatch;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (!hudModule.stopwatchAutoHideZero.isEnabled()) {
            return true;
        }
        return running || getElapsedMs() > 0L;
    }

    private float computeHeightForLaps(int lapCount) {
        return lapCount > 0 ? (34f + lapCount * 15.5f + 4f) : 32f;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleStopwatch.asFloat();
        int lapCount = (!laps.isEmpty() || running || getElapsedMs() > 0L)
                ? laps.size()
                : (hasSnapshot && enterAnim > 0.005f ? snapshotLaps.size() : 0);
        this.width = 152f;
        this.height = computeHeightForLaps(lapCount);
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        pulsePhase += dt * 5.5f;
        long liveMs = getElapsedMs();
        boolean hasLive = running || liveMs > 0L || !hudModule.stopwatchAutoHideZero.isEnabled();

        long displayMs;
        List<LapEntry> displayLaps;
        boolean displayRunning = running;

        if (hasLive) {
            displayMs = liveMs;
            displayLaps = laps;
            if (liveMs > 0L || running) {
                snapshotElapsedMs = liveMs;
                snapshotLaps.clear();
                snapshotLaps.addAll(laps);
                hasSnapshot = true;
            }
        } else if (editMode) {
            displayMs = 83_470L; // 01:23.47 sample preview
            displayLaps = laps;
        } else if (hasSnapshot && enterAnim > 0.002f) {
            displayMs = snapshotElapsedMs;
            displayLaps = snapshotLaps;
            if (enterAnim <= 0.01f) {
                hasSnapshot = false;
                snapshotLaps.clear();
            }
        } else {
            hasSnapshot = false;
            return;
        }

        this.width = 152f;
        this.height = computeHeightForLaps(displayLaps.size());

        long vg = engine.handle();
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        boolean showMillis = hudModule.stopwatchShowMillis.isEnabled();
        String formatted = formatTime(displayMs, showMillis);

        // Status dot + title / keybind hint
        float topY = y + 16f;
        int statusCol;
        if (displayRunning) {
            float p = 0.55f + 0.45f * (float) Math.sin(pulsePhase);
            statusCol = AetherPalette.withAlpha(palette.success, Math.round(160f + 95f * p));
            Render2D.drawCircle(vg, x + 12.5f, topY, 5.2f, AetherPalette.withAlpha(palette.success, Math.round(45f * p)));
        } else if (displayMs > 0L) {
            statusCol = palette.warning;
        } else {
            statusCol = AetherPalette.withAlpha(palette.onSurfaceVariant, 150);
        }
        Render2D.drawCircle(vg, x + 12.5f, topY, 2.8f, statusCol);

        String stateTag = displayRunning
                ? I18n.tr("ТАЙМЕР", "RUN")
                : (displayMs > 0L ? I18n.tr("ПАУЗА", "PAUSED") : hudModule.stopwatchToggleKey.getKeyLabel());
        Render2D.drawTextBold(vg, stateTag, x + 21f, topY + 0.3f, 8.2f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        Render2D.drawTextBold(vg, formatted, x + width - 10f, topY + 0.4f, 11.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        if (!displayLaps.isEmpty()) {
            Render2D.drawLine(vg, x + 9f, y + 29.5f, x + width - 9f, y + 29.5f, 0.7f,
                    AetherPalette.withAlpha(palette.outline, 90));
            float ly = y + 38.5f;
            for (int i = displayLaps.size() - 1; i >= 0; i--) {
                LapEntry lap = displayLaps.get(i);
                String lapLbl = "#" + lap.number();
                String splitLbl = "+" + formatTime(lap.splitDeltaMs(), showMillis);
                String totLbl = formatTime(lap.totalMs(), showMillis);
                Render2D.drawTextBold(vg, lapLbl, x + 10f, ly, 8.0f, palette.primary,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawText(vg, splitLbl, x + 36f, ly, 8.0f, palette.onSurfaceVariant,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawTextBold(vg, totLbl, x + width - 10f, ly, 8.2f, palette.onSurface,
                        NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                ly += 15.5f;
            }
        }
    }

    private static String formatTime(long elapsedMs, boolean showMillis) {
        long safe = Math.max(0L, elapsedMs);
        long totalSec = safe / 1000L;
        long centis = (safe % 1000L) / 10L;
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hours > 0L) {
            return showMillis
                    ? String.format(Locale.ROOT, "%d:%02d:%02d.%02d", hours, mins, secs, centis)
                    : String.format(Locale.ROOT, "%d:%02d:%02d", hours, mins, secs);
        }
        return showMillis
                ? String.format(Locale.ROOT, "%02d:%02d.%02d", mins, secs, centis)
                : String.format(Locale.ROOT, "%02d:%02d", mins, secs);
    }
}
