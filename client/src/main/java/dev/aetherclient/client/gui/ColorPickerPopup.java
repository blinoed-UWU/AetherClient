package dev.aetherclient.client.gui;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.awt.Color;
import java.util.Locale;

/**
 * Inline HSB + Alpha + HEX + Swatches color picker with strict viewport-clamped
 * drag bounds so scrolled-out picker regions never capture clicks outside their container.
 */
final class ColorPickerPopup {
    private static final int[] SWATCH_COLORS = {
            0xFF7C5CFF, 0xFF38BDF8, 0xFF10B981, 0xFFF43F5E,
            0xFFF59E0B, 0xFFEC4899, 0xFF6366F1, 0xFFF8FAFC
    };

    private static final int[] HUE_STOPS = {
            0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
            0xFF0000FF, 0xFFFF00FF, 0xFFFF0000
    };

    private final GuiContext ctx;

    private ColorSetting expandedSetting = null;
    private Runnable onColorChangeHook = null;

    private float pickerH = 0.72f;
    private float pickerS = 0.64f;
    private float pickerB = 1.0f;
    private float pickerA = 1.0f;

    private int draggingPart = 0; // 0=none, 1=SV, 2=Hue, 3=Alpha
    private boolean visibleThisFrame = false;
    private float clipTop = 0f;
    private float clipBottom = 0f;

    private float svBoxX;
    private float svBoxY;
    private float svBoxW;
    private float svBoxH;
    private float hueBarX;
    private float hueBarY;
    private float hueBarW;
    private float hueBarH;
    private float alphaBarX;
    private float alphaBarY;
    private float alphaBarW;
    private float alphaBarH;

    ColorPickerPopup(GuiContext ctx) {
        this.ctx = ctx;
    }

    void beginFrame() {
        visibleThisFrame = false;
    }

    ColorSetting getExpandedSetting() {
        return expandedSetting;
    }

    boolean isExpanded(ColorSetting cs) {
        return cs != null && cs == expandedSetting;
    }

    boolean isDragging() {
        return draggingPart != 0;
    }

    void toggle(ColorSetting cs) {
        toggle(cs, null);
    }

    void toggle(ColorSetting cs, Runnable onChangeHook) {
        if (expandedSetting == cs) {
            close();
        } else {
            open(cs, onChangeHook);
        }
    }

    void open(ColorSetting cs, Runnable onChangeHook) {
        expandedSetting = cs;
        onColorChangeHook = onChangeHook;
        draggingPart = 0;
        if (cs != null) {
            syncFromArgb(cs.getValue());
        }
    }

    void close() {
        expandedSetting = null;
        onColorChangeHook = null;
        draggingPart = 0;
        visibleThisFrame = false;
    }

    boolean stopDragging() {
        boolean was = draggingPart != 0;
        draggingPart = 0;
        return was;
    }

    void syncFromCurrentValue() {
        if (expandedSetting != null) {
            syncFromArgb(expandedSetting.getValue());
        }
    }

    void syncFromArgb(int argb) {
        pickerA = ((argb >>> 24) & 0xFF) / 255f;
        float[] hsb = Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
        pickerH = hsb[0];
        pickerS = hsb[1];
        pickerB = hsb[2];
    }

    boolean onMousePress(float mx, float my) {
        if (expandedSetting == null || !visibleThisFrame) {
            return false;
        }
        if (isHitClipped(mx, my, svBoxX, svBoxY, svBoxW, svBoxH)) {
            draggingPart = 1;
            updateFromCursor(mx, my);
            return true;
        }
        if (isHitClipped(mx, my, hueBarX, hueBarY - 3f, hueBarW, hueBarH + 6f)) {
            draggingPart = 2;
            updateFromCursor(mx, my);
            return true;
        }
        if (isHitClipped(mx, my, alphaBarX, alphaBarY - 3f, alphaBarW, alphaBarH + 6f)) {
            draggingPart = 3;
            updateFromCursor(mx, my);
            return true;
        }
        return false;
    }

    void onCursorMove(float mx, float my) {
        if (draggingPart != 0 && expandedSetting != null) {
            updateFromCursor(mx, my);
        }
    }

    private boolean isHitClipped(float mx, float my, float x, float y, float w, float h) {
        float top = Math.max(y, clipTop);
        float bot = Math.min(y + h, clipBottom);
        if (bot <= top + 0.5f || w <= 0.5f) {
            return false;
        }
        return Render2D.isHovered(mx, my, x, top, w, bot - top);
    }

    private void updateFromCursor(float mx, float my) {
        if (expandedSetting == null) {
            return;
        }
        if (draggingPart == 1) {
            pickerS = GuiContext.clamp((mx - svBoxX) / Math.max(1f, svBoxW), 0f, 1f);
            pickerB = GuiContext.clamp(1f - (my - svBoxY) / Math.max(1f, svBoxH), 0f, 1f);
        } else if (draggingPart == 2) {
            pickerH = GuiContext.clamp((mx - hueBarX) / Math.max(1f, hueBarW), 0f, 0.999f);
        } else if (draggingPart == 3) {
            pickerA = GuiContext.clamp((mx - alphaBarX) / Math.max(1f, alphaBarW), 0.05f, 1f);
        }
        int rgb = Color.HSBtoRGB(pickerH, pickerS, pickerB) & 0x00FFFFFF;
        int alpha = Math.round(pickerA * 255f) << 24;
        expandedSetting.setValue(alpha | rgb);
        if (onColorChangeHook != null) {
            onColorChangeHook.run();
        }
    }

    void renderInline(
            NanoVgEngine engine,
            AetherPalette palette,
            ColorSetting cs,
            float x, float y, float w,
            float clipTopBound, float clipBottomBound
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        this.visibleThisFrame = true;
        this.clipTop = clipTopBound;
        this.clipBottom = clipBottomBound;

        // 2D Saturation x Brightness square on the left, Hue + Alpha + HEX + Swatches on right/bottom
        float svW = Math.min(180f, w * 0.44f);
        float svH = 92f;
        svBoxX = x;
        svBoxY = y;
        svBoxW = svW;
        svBoxH = svH;

        int pureHue = 0xFF000000 | (Color.HSBtoRGB(pickerH, 1f, 1f) & 0x00FFFFFF);
        Render2D.drawRoundedRect(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, pureHue);
        Render2D.drawRoundedGradient(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, 0xFFFFFFFF, 0x00FFFFFF, false);
        Render2D.drawRoundedGradient(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, 0x00000000, 0xFF000000, true);
        Render2D.drawRoundedOutline(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, 0.8f, palette.outline);

        float dotX = svBoxX + pickerS * svBoxW;
        float dotY = svBoxY + (1f - pickerB) * svBoxH;
        Render2D.drawCircleOutline(vg, dotX, dotY, 5.2f, 1.8f, 0xFFFFFFFF);
        Render2D.drawCircleOutline(vg, dotX, dotY, 6.4f, 0.8f, 0x99000000);

        // Right column
        float rx = x + svW + 12f;
        float rw = Math.max(120f, w - svW - 12f);

        Render2D.drawText(vg, I18n.tr("Оттенок", "Hue"), rx, y + 6f, 8.2f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        hueBarX = rx;
        hueBarY = y + 14f;
        hueBarW = rw;
        hueBarH = 12f;
        drawHueBar(vg, hueBarX, hueBarY, hueBarW, hueBarH);
        float hx = hueBarX + pickerH * hueBarW;
        Render2D.drawCircle(vg, hx, hueBarY + hueBarH * 0.5f, 5.5f, 0xFFFFFFFF);
        Render2D.drawCircleOutline(vg, hx, hueBarY + hueBarH * 0.5f, 5.5f, 1.4f, pureHue);

        int alphaPct = Math.round(pickerA * 100f);
        Render2D.drawText(vg, I18n.tr("Прозрачность: ", "Alpha: ") + alphaPct + "%", rx, y + 36f, 8.2f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        alphaBarX = rx;
        alphaBarY = y + 44f;
        alphaBarW = rw;
        alphaBarH = 12f;
        int solidRgb = cs.getValue() | 0xFF000000;
        Render2D.drawRoundedRect(vg, alphaBarX, alphaBarY, alphaBarW, alphaBarH, 6f,
                palette.darkMode ? 0x22FFFFFF : 0x1E000000);
        Render2D.drawRoundedGradient(vg, alphaBarX, alphaBarY, alphaBarW, alphaBarH, 6f,
                solidRgb & 0x00FFFFFF, solidRgb, false);
        Render2D.drawRoundedOutline(vg, alphaBarX, alphaBarY, alphaBarW, alphaBarH, 6f, 0.7f, palette.outline);
        float ax = alphaBarX + pickerA * alphaBarW;
        Render2D.drawCircle(vg, ax, alphaBarY + alphaBarH * 0.5f, 5.5f, 0xFFFFFFFF);
        Render2D.drawCircleOutline(vg, ax, alphaBarY + alphaBarH * 0.5f, 5.5f, 1.4f, palette.primary);

        // Copy / Paste Hex buttons (viewport-clamped hitboxes)
        float btnY = y + 66f;
        float btnH = 24f;
        float halfW = (rw - 6f) * 0.5f;
        if (btnY + btnH > clipTopBound && btnY < clipBottomBound) {
            boolean copyHov = ctx.isHoveredClipped(rx, btnY, halfW, btnH, clipTopBound, clipBottomBound);
            Render2D.drawRoundedRect(vg, rx, btnY, halfW, btnH, 6f,
                    copyHov ? AetherPalette.withAlpha(palette.primary, 42) : (palette.darkMode ? 0x14FFFFFF : 0x12000000));
            Render2D.pushScissor(vg, rx + 3f, btnY, Math.max(0f, halfW - 6f), btnH);
            Render2D.drawTextBold(vg, I18n.tr("Копир. HEX", "Copy HEX"), rx + halfW * 0.5f, btnY + btnH * 0.5f, 8.2f,
                    copyHov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            ctx.addClippedClick(rx, btnY, halfW, btnH, clipTopBound, clipBottomBound, () -> {
                String hexStr = String.format(Locale.ROOT, "#%08X", cs.getValue());
                GuiContext.writeClipboard(mc, hexStr);
                ctx.playClick(mc);
                ToastManager.get().push("HEX", I18n.tr("Скопировано: ", "Copied: ") + hexStr, cs.getValue(), 1.8f);
            });

            float pasteX = rx + halfW + 6f;
            boolean pasteHov = ctx.isHoveredClipped(pasteX, btnY, halfW, btnH, clipTopBound, clipBottomBound);
            Render2D.drawRoundedRect(vg, pasteX, btnY, halfW, btnH, 6f,
                    pasteHov ? AetherPalette.withAlpha(palette.primary, 42) : (palette.darkMode ? 0x14FFFFFF : 0x12000000));
            Render2D.pushScissor(vg, pasteX + 3f, btnY, Math.max(0f, halfW - 6f), btnH);
            Render2D.drawTextBold(vg, I18n.tr("Встав. HEX", "Paste HEX"), pasteX + halfW * 0.5f, btnY + btnH * 0.5f, 8.2f,
                    pasteHov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            ctx.addClippedClick(pasteX, btnY, halfW, btnH, clipTopBound, clipBottomBound, () -> {
                Integer parsed = parseHexColor(GuiContext.readClipboard(mc));
                if (parsed != null) {
                    cs.setValue(parsed);
                    syncFromArgb(parsed);
                    if (onColorChangeHook != null) {
                        onColorChangeHook.run();
                    }
                    ctx.saveConfig();
                    ctx.playClick(mc);
                } else {
                    ToastManager.get().push("HEX", I18n.tr("Неверный формат (#RRGGBB)", "Invalid format (#RRGGBB)"),
                            0xFFF43F5E, 2.0f);
                }
            });
        }

        // Swatches row under SV square
        float swY = y + svH + 12f;
        float swRadius = 8f;
        if (swY + 18f > clipTopBound && swY < clipBottomBound) {
            for (int i = 0; i < SWATCH_COLORS.length; i++) {
                final int swatch = SWATCH_COLORS[i];
                float scx = x + swRadius + i * 24f;
                float scy = swY + swRadius;
                boolean swHov = ctx.isHoveredClipped(scx - swRadius - 2f, scy - swRadius - 2f,
                        swRadius * 2f + 4f, swRadius * 2f + 4f, clipTopBound, clipBottomBound);
                boolean selected = (cs.getValue() & 0x00FFFFFF) == (swatch & 0x00FFFFFF);
                Render2D.drawColorSwatchRing(vg, scx, scy, swRadius, swatch, swatch, selected, swHov ? 1f : 0f, palette);
                ctx.addClippedClick(scx - swRadius - 2f, scy - swRadius - 2f,
                        swRadius * 2f + 4f, swRadius * 2f + 4f, clipTopBound, clipBottomBound, () -> {
                            int alpha = Math.round(pickerA * 255f) << 24;
                            int next = alpha | (swatch & 0x00FFFFFF);
                            cs.setValue(next);
                            syncFromArgb(next);
                            if (onColorChangeHook != null) {
                                onColorChangeHook.run();
                            }
                            ctx.saveConfig();
                            ctx.playClick(mc);
                        });
            }
        }
    }

    private static void drawHueBar(long vg, float x, float y, float w, float h) {
        int segs = HUE_STOPS.length - 1;
        float segW = w / segs;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor c1 = NVGColor.malloc(stack);
            NVGColor c2 = NVGColor.malloc(stack);
            NVGPaint paint = NVGPaint.malloc(stack);
            for (int i = 0; i < segs; i++) {
                float sx = x + i * segW;
                NanoVgEngine.argbToNvg(HUE_STOPS[i], c1);
                NanoVgEngine.argbToNvg(HUE_STOPS[i + 1], c2);
                NanoVG.nvgLinearGradient(vg, sx, y, sx + segW, y, c1, c2, paint);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRoundedRect(vg, sx, y, segW + 0.6f, h, i == 0 || i == segs - 1 ? 5f : 0f);
                NanoVG.nvgFillPaint(vg, paint);
                NanoVG.nvgFill(vg);
            }
        }
    }

    static Integer parseHexColor(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        try {
            if (s.length() == 6) {
                return 0xFF000000 | Integer.parseInt(s, 16);
            }
            if (s.length() == 8) {
                return (int) Long.parseLong(s, 16);
            }
        } catch (NumberFormatException ignored) {
        }
        return null;
    }
}
