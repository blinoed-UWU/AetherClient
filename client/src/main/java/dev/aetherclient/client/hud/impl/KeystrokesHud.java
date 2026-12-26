package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Tactile keystrokes HUD reading live Minecraft keybind names, optional LMB/RMB CPS + sparkline,
 * jump bar, sneak/sprint tiles, smooth yaw/pitch mouse-movement pad, and radial key-press ripples.
 */
public final class KeystrokesHud extends HudElement {
    private static final float KEY_SIZE = 27f;
    private static final float GAP = 3.5f;
    private static final float SPACE_H = 18f;
    private static final float MOD_H = 18f;
    private static final float SPARK_H = 15f;
    private static final float MOUSE_PAD_H = 38f;
    private static final int CPS_HISTORY = 24;
    private static final float CPS_SAMPLE_SEC = 0.08f;

    private static final int KEY_W = 0;
    private static final int KEY_A = 1;
    private static final int KEY_S = 2;
    private static final int KEY_D = 3;
    private static final int KEY_LMB = 4;
    private static final int KEY_RMB = 5;
    private static final int KEY_SPACE = 6;
    private static final int KEY_SNEAK = 7;
    private static final int KEY_SPRINT = 8;
    private static final int KEY_COUNT = 9;

    private final HudModule hudModule;
    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private final float[] keyAnim = new float[KEY_COUNT];
    private final float[] keyRipple = new float[KEY_COUNT];
    private final boolean[] prevPressed = new boolean[KEY_COUNT];

    private final float[] cpsSamples = new float[CPS_HISTORY];
    private int cpsHead = 0;
    private int cpsCount = 0;
    private float cpsSampleAccum = 0f;
    private int peakCps = 0;
    private long peakResetMs = 0L;

    // Smooth yaw/pitch mouse movement visualizer state
    private float lastYaw = Float.NaN;
    private float lastPitch = Float.NaN;
    private float padX = 0f;
    private float padY = 0f;
    private float padTrailX = 0f;
    private float padTrailY = 0f;

    public KeystrokesHud(HudModule hudModule) {
        super("keystrokes", "Клавиши и CPS", 0.012f, 0.780f);
        setTitleEn("Keystrokes & CPS");
        this.hudModule = hudModule;
        this.width = KEY_SIZE * 3f + GAP * 2f;
        this.height = computeHeight();
    }

    public void recordMouseClick(int button) {
        long now = System.currentTimeMillis();
        if (button == 0) {
            leftClicks.addLast(now);
            pruneAndCount(leftClicks, now);
            keyRipple[KEY_LMB] = 0.01f;
        } else if (button == 1) {
            rightClicks.addLast(now);
            pruneAndCount(rightClicks, now);
            keyRipple[KEY_RMB] = 0.01f;
        }
    }

    private static int pruneAndCount(Deque<Long> deque, long now) {
        while (!deque.isEmpty() && now - deque.peekFirst() > 1000L) {
            deque.pollFirst();
        }
        return deque.size();
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.keystrokes.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.keystrokes.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleKeystrokes;
    }

    private float computeHeight() {
        float h = KEY_SIZE * 2f + GAP; // WASD 2 rows
        if (hudModule.keystrokesShowCps.isEnabled()) {
            h += GAP + KEY_SIZE + GAP + SPARK_H;
        }
        if (hudModule.keystrokesShowSpace.isEnabled()) {
            h += GAP + SPACE_H;
        }
        if (hudModule.keystrokesShowSneakSprint.isEnabled()) {
            h += GAP + MOD_H;
        }
        if (hudModule.keystrokesShowMousePad.isEnabled()) {
            h += GAP + MOUSE_PAD_H;
        }
        return h;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.width = KEY_SIZE * 3f + GAP * 2f;
        this.height = computeHeight();
        this.elementScale = hudModule.scaleKeystrokes.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        this.width = KEY_SIZE * 3f + GAP * 2f;
        this.height = computeHeight();

        boolean pW = mc.options != null && mc.options.forwardKey.isPressed();
        boolean pA = mc.options != null && mc.options.leftKey.isPressed();
        boolean pS = mc.options != null && mc.options.backKey.isPressed();
        boolean pD = mc.options != null && mc.options.rightKey.isPressed();
        boolean pL = mc.options != null && mc.options.attackKey.isPressed();
        boolean pR = mc.options != null && mc.options.useKey.isPressed();
        boolean pSpace = mc.options != null && mc.options.jumpKey.isPressed();
        boolean pSneak = mc.options != null && mc.options.sneakKey.isPressed();
        boolean pSprint = mc.options != null && mc.options.sprintKey.isPressed();

        float speed = Math.min(1f, dt * 18f);
        stepKey(KEY_W, pW, speed, dt);
        stepKey(KEY_A, pA, speed, dt);
        stepKey(KEY_S, pS, speed, dt);
        stepKey(KEY_D, pD, speed, dt);
        stepKey(KEY_LMB, pL, speed, dt);
        stepKey(KEY_RMB, pR, speed, dt);
        stepKey(KEY_SPACE, pSpace, speed, dt);
        stepKey(KEY_SNEAK, pSneak, speed, dt);
        stepKey(KEY_SPRINT, pSprint, speed, dt);

        String lblW = formatKey(mc.options != null ? mc.options.forwardKey : null, "W");
        String lblA = formatKey(mc.options != null ? mc.options.leftKey : null, "A");
        String lblS = formatKey(mc.options != null ? mc.options.backKey : null, "S");
        String lblD = formatKey(mc.options != null ? mc.options.rightKey : null, "D");

        drawKeyTile(engine, palette, x + KEY_SIZE + GAP, y, KEY_SIZE, KEY_SIZE, lblW, null,
                keyAnim[KEY_W], keyRipple[KEY_W], screenW, screenH);
        drawKeyTile(engine, palette, x, y + KEY_SIZE + GAP, KEY_SIZE, KEY_SIZE, lblA, null,
                keyAnim[KEY_A], keyRipple[KEY_A], screenW, screenH);
        drawKeyTile(engine, palette, x + KEY_SIZE + GAP, y + KEY_SIZE + GAP, KEY_SIZE, KEY_SIZE, lblS, null,
                keyAnim[KEY_S], keyRipple[KEY_S], screenW, screenH);
        drawKeyTile(engine, palette, x + (KEY_SIZE + GAP) * 2f, y + KEY_SIZE + GAP, KEY_SIZE, KEY_SIZE, lblD, null,
                keyAnim[KEY_D], keyRipple[KEY_D], screenW, screenH);

        float curY = y + KEY_SIZE * 2f + GAP;

        if (hudModule.keystrokesShowCps.isEnabled()) {
            curY += GAP;
            long now = System.currentTimeMillis();
            int lCps = pruneAndCount(leftClicks, now);
            int rCps = pruneAndCount(rightClicks, now);
            int totalCps = lCps + rCps;
            if (totalCps >= peakCps) {
                peakCps = totalCps;
                peakResetMs = now;
            } else if (now - peakResetMs > 4000L) {
                peakCps = Math.max(totalCps, peakCps - 1);
                peakResetMs = now - 3500L;
            }
            cpsSampleAccum += dt;
            if (cpsSampleAccum >= CPS_SAMPLE_SEC) {
                cpsSampleAccum = Math.min(cpsSampleAccum - CPS_SAMPLE_SEC, CPS_SAMPLE_SEC);
                cpsSamples[cpsHead] = totalCps;
                cpsHead = (cpsHead + 1) % CPS_HISTORY;
                if (cpsCount < CPS_HISTORY) cpsCount++;
            }

            float mbW = (width - GAP) * 0.5f;
            drawKeyTile(engine, palette, x, curY, mbW, KEY_SIZE, I18n.tr("ЛКМ", "LMB"),
                    lCps + " CPS", keyAnim[KEY_LMB], keyRipple[KEY_LMB], screenW, screenH);
            drawKeyTile(engine, palette, x + mbW + GAP, curY, mbW, KEY_SIZE, I18n.tr("ПКМ", "RMB"),
                    rCps + " CPS", keyAnim[KEY_RMB], keyRipple[KEY_RMB], screenW, screenH);
            curY += KEY_SIZE + GAP;

            drawCpsSparkline(engine, palette, x, curY, width, SPARK_H, screenW, screenH);
            curY += SPARK_H;
        }

        if (hudModule.keystrokesShowSpace.isEnabled()) {
            curY += GAP;
            String lblJump = formatKey(mc.options != null ? mc.options.jumpKey : null, "SPACE");
            drawKeyTile(engine, palette, x, curY, width, SPACE_H, lblJump, null,
                    keyAnim[KEY_SPACE], keyRipple[KEY_SPACE], screenW, screenH);
            curY += SPACE_H;
        }

        if (hudModule.keystrokesShowSneakSprint.isEnabled()) {
            curY += GAP;
            float halfW = (width - GAP) * 0.5f;
            String lblSneak = formatKey(mc.options != null ? mc.options.sneakKey : null, "SHF");
            String lblSprint = formatKey(mc.options != null ? mc.options.sprintKey : null, "SPR");
            drawKeyTile(engine, palette, x, curY, halfW, MOD_H, lblSneak, null,
                    keyAnim[KEY_SNEAK], keyRipple[KEY_SNEAK], screenW, screenH);
            drawKeyTile(engine, palette, x + halfW + GAP, curY, halfW, MOD_H, lblSprint, null,
                    keyAnim[KEY_SPRINT], keyRipple[KEY_SPRINT], screenW, screenH);
            curY += MOD_H;
        }

        if (hudModule.keystrokesShowMousePad.isEnabled()) {
            curY += GAP;
            updateMousePad(mc, dt);
            drawMousePad(engine, palette, x, curY, width, MOUSE_PAD_H, screenW, screenH);
        }
    }

    private void stepKey(int idx, boolean pressed, float speed, float dt) {
        if (pressed && !prevPressed[idx]) {
            keyRipple[idx] = 0.01f;
        }
        prevPressed[idx] = pressed;
        keyAnim[idx] += ((pressed ? 1f : 0f) - keyAnim[idx]) * speed;
        if (keyRipple[idx] > 0f) {
            keyRipple[idx] += dt * 3.4f;
            if (keyRipple[idx] >= 1f) {
                keyRipple[idx] = 0f;
            }
        }
    }

    private void updateMousePad(MinecraftClient mc, float dt) {
        float targetX = 0f;
        float targetY = 0f;
        if (mc != null && mc.player != null) {
            float yaw = mc.player.getYaw();
            float pitch = mc.player.getPitch();
            if (!Float.isNaN(lastYaw)) {
                float dyaw = wrapDeltaDeg(yaw - lastYaw);
                float dpitch = pitch - lastPitch;
                float normDt = Math.max(0.008f, dt);
                targetX = clampUnit((dyaw / normDt) / 260f);
                targetY = clampUnit((dpitch / normDt) / 210f);
            }
            lastYaw = yaw;
            lastPitch = pitch;
        } else {
            lastYaw = Float.NaN;
            lastPitch = Float.NaN;
        }
        float follow = Math.min(1f, dt * 16f);
        padX += (targetX - padX) * follow;
        padY += (targetY - padY) * follow;
        float trailFollow = Math.min(1f, dt * 8f);
        padTrailX += (padX - padTrailX) * trailFollow;
        padTrailY += (padY - padTrailY) * trailFollow;
    }

    private static float wrapDeltaDeg(float delta) {
        float d = delta % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    private static float clampUnit(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }

    private void drawCpsSparkline(
            NanoVgEngine engine, AetherPalette palette,
            float x, float y, float w, float h, float screenW, float screenH
    ) {
        Render2D.drawHudGlass(engine, x, y, w, h, 5.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());
        long vg = engine.handle();
        String peakLbl = I18n.tr("П:", "Pk:") + peakCps;
        Render2D.drawText(vg, peakLbl, x + w - 4.5f, y + h * 0.5f + 0.3f, 7.2f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        float gx = x + 4.5f;
        float gy = y + 3f;
        float gw = Math.max(12f, w - 34f);
        float gh = h - 6f;

        if (cpsCount > 1) {
            float maxVal = 8f;
            for (int i = 0; i < cpsCount; i++) {
                if (cpsSamples[i] > maxVal) maxVal = cpsSamples[i];
            }
            float stepX = gw / (CPS_HISTORY - 1);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                NVGColor lineCol = NanoVgEngine.argbToNvg(palette.primary, NVGColor.malloc(stack));
                NanoVG.nvgBeginPath(vg);
                for (int i = 0; i < cpsCount; i++) {
                    int idx = (cpsHead - cpsCount + i + CPS_HISTORY * 2) % CPS_HISTORY;
                    float px = gx + i * stepX;
                    float py = gy + gh - Math.min(1f, cpsSamples[idx] / maxVal) * gh;
                    if (i == 0) NanoVG.nvgMoveTo(vg, px, py);
                    else NanoVG.nvgLineTo(vg, px, py);
                }
                NanoVG.nvgLineJoin(vg, NanoVG.NVG_ROUND);
                NanoVG.nvgStrokeWidth(vg, 1.25f);
                NanoVG.nvgStrokeColor(vg, lineCol);
                NanoVG.nvgStroke(vg);
            }
        } else {
            Render2D.drawLine(vg, gx, gy + gh, gx + gw, gy + gh, 0.9f, AetherPalette.withAlpha(palette.outline, 100));
        }
    }

    private void drawMousePad(
            NanoVgEngine engine, AetherPalette palette,
            float x, float y, float w, float h, float screenW, float screenH
    ) {
        Render2D.drawHudGlass(engine, x, y, w, h, 7f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());
        long vg = engine.handle();
        float cx = x + w * 0.5f;
        float cy = y + h * 0.5f;
        float maxRx = w * 0.5f - 8f;
        float maxRy = h * 0.5f - 6.5f;

        // Crosshair guide lines
        int guideCol = AetherPalette.withAlpha(palette.outline, 85);
        Render2D.drawLine(vg, x + 7f, cy, x + w - 7f, cy, 0.7f, guideCol);
        Render2D.drawLine(vg, cx, y + 5f, cx, y + h - 5f, 0.7f, guideCol);
        Render2D.drawCircleOutline(vg, cx, cy, Math.min(maxRx, maxRy) * 0.72f, 0.65f,
                AetherPalette.withAlpha(palette.outline, 65));

        float dotX = cx + padX * maxRx;
        float dotY = cy + padY * maxRy;
        float trX = cx + padTrailX * maxRx;
        float trY = cy + padTrailY * maxRy;

        // Motion trail line from center/trail to current dot
        Render2D.drawLine(vg, trX, trY, dotX, dotY, 1.8f, AetherPalette.withAlpha(palette.primary, 130));
        Render2D.drawCircle(vg, dotX, dotY, 5.2f, AetherPalette.withAlpha(palette.primary, 52));
        Render2D.drawCircle(vg, dotX, dotY, 2.7f, palette.primary);
        Render2D.drawCircle(vg, dotX, dotY, 1.1f, palette.onPrimary);
    }

    private void drawKeyTile(
            NanoVgEngine engine, AetherPalette palette,
            float x, float y, float w, float h,
            String title, String sub, float press, float ripple,
            float screenW, float screenH
    ) {
        Render2D.drawHudGlass(engine, x, y, w, h, 6.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());
        long vg = engine.handle();
        if (press > 0.02f) {
            int fill = AetherPalette.withAlpha(palette.primary, Math.round(press * 185f));
            Render2D.drawRoundedRect(vg, x + 0.8f, y + 0.8f, w - 1.6f, h - 1.6f, 5.8f, fill);
        }
        if (ripple > 0.005f && ripple < 0.995f) {
            float maxR = Math.max(w, h) * 0.75f;
            float rad = 2f + maxR * ripple;
            int rAlpha = Math.round((1f - ripple) * 115f);
            Render2D.pushScissor(vg, x + 1f, y + 1f, w - 2f, h - 2f);
            Render2D.drawCircleOutline(vg, x + w * 0.5f, y + h * 0.5f, rad, 1.5f,
                    AetherPalette.withAlpha(palette.onPrimary, rAlpha));
            Render2D.popScissor(vg);
        }

        int textColor = AetherPalette.lerpArgb(palette.onSurface, palette.onPrimary, press);
        if (sub == null) {
            float baseSize = h < 20f ? 8.6f : (title.length() > 2 ? 9.0f : 11.0f);
            Render2D.pushScissor(vg, x + 2f, y, w - 4f, h);
            Render2D.drawTextBold(vg, title, x + w * 0.5f, y + h * 0.5f + 0.4f, baseSize,
                    textColor, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
        } else {
            Render2D.drawTextBold(vg, title, x + w * 0.5f, y + h * 0.34f, 9.2f,
                    textColor, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            int subColor = AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onPrimary, press * 0.85f);
            Render2D.drawText(vg, sub, x + w * 0.5f, y + h * 0.72f, 8.2f,
                    subColor, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        }
    }

    private static String formatKey(KeyBinding kb, String fallback) {
        if (kb == null) return fallback;
        try {
            var text = kb.getBoundKeyLocalizedText();
            if (text == null) return fallback;
            String raw = text.getString();
            if (raw == null || raw.isBlank()) return fallback;
            String trimmed = raw.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.contains("left shift") || lower.equals("lshift")) return "LSHF";
            if (lower.contains("right shift") || lower.equals("rshift")) return "RSHF";
            if (lower.contains("left control") || lower.contains("left ctrl")) return "LCTL";
            if (lower.contains("right control") || lower.contains("right ctrl")) return "RCTL";
            if (lower.contains("left alt")) return "LALT";
            if (lower.contains("right alt")) return "RALT";
            if (lower.contains("space") || lower.contains("пробел")) return "SPACE";
            if (lower.contains("caps lock")) return "CAPS";
            if (lower.contains("tab")) return "TAB";
            if (lower.startsWith("mouse button ") || lower.startsWith("button ")) {
                String[] parts = trimmed.split("\\s+");
                return "M" + parts[parts.length - 1];
            }
            if (trimmed.length() <= 5) {
                return trimmed.toUpperCase(Locale.ROOT);
            }
            return trimmed.substring(0, 5).toUpperCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
