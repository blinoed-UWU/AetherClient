package dev.aetherclient.client.render;

import dev.aetherclient.client.theme.AetherPalette;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

/**
 * High-level 2D NanoVG drawing helpers implementing Aether's Material You + Liquid Glass style
 * with crisp vector icons, radial hover lighting, and zero heap allocations in hot draw paths.
 */
public final class Render2D {
    private Render2D() {}

    public enum IconType {
        ALL,
        VISUAL,
        WORLD,
        PLAYER,
        HUD,
        COMBAT,
        UTILITY,
        CLIENT,
        SEARCH,
        MODULES,
        EDIT_HUD,
        UNLOAD,
        SUN,
        TARGET,
        KEYBIND,
        SLIDERS,
        EYE,
        LINES,
        SPARKLES,
        CLOCK,
        SHIELD,
        RING,
        ARROW,
        USER,
        RADAR,
        POTION,
        HEART,
        WAYPOINT,
        CHAT,
        CAMERA,
        HAND,
        SOUND,
        STAR,
        STAR_FILLED,
        GEAR,
        COPY,
        TRASH,
        PLUS,
        CHECK,
        RESET,
        FIRE,
        FOOD,
        TNT,
        FOLDER,
        THEME,
        MUSIC,
        COMMAND,
        BELL,
        INFO,
        GRID
    }

    public static void drawRoundedRect(long vg, float x, float y, float w, float h, float r, int argb) {
        if (w <= 0f || h <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, w, h, Math.min(r, Math.min(w, h) * 0.5f));
            NanoVG.nvgFillColor(vg, color);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawRoundedGradient(
            long vg, float x, float y, float w, float h, float r,
            int startArgb, int endArgb, boolean vertical
    ) {
        if (w <= 0f || h <= 0f) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor c1 = NanoVgEngine.argbToNvg(startArgb, NVGColor.malloc(stack));
            NVGColor c2 = NanoVgEngine.argbToNvg(endArgb, NVGColor.malloc(stack));
            NVGPaint paint = NVGPaint.malloc(stack);
            float ex = vertical ? x : x + w;
            float ey = vertical ? y + h : y;
            NanoVG.nvgLinearGradient(vg, x, y, ex, ey, c1, c2, paint);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, w, h, Math.min(r, Math.min(w, h) * 0.5f));
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawRoundedOutline(long vg, float x, float y, float w, float h, float r, float stroke, int argb) {
        if (w <= 0f || h <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, w, h, Math.min(r, Math.min(w, h) * 0.5f));
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgStroke(vg);
        }
    }

    public static void drawRadialHoverOutline(
            long vg, float x, float y, float w, float h, float r, float stroke,
            float cursorX, float cursorY, float radius, int innerArgb, int outerArgb
    ) {
        if (w <= 0f || h <= 0f) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor cIn = NanoVgEngine.argbToNvg(innerArgb, NVGColor.malloc(stack));
            NVGColor cOut = NanoVgEngine.argbToNvg(outerArgb, NVGColor.malloc(stack));
            NVGPaint rad = NVGPaint.malloc(stack);
            NanoVG.nvgRadialGradient(vg, cursorX, cursorY, 2f, radius, cIn, cOut, rad);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, w, h, Math.min(r, Math.min(w, h) * 0.5f));
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokePaint(vg, rad);
            NanoVG.nvgStroke(vg);
        }
    }

    public static void drawRadialGlowInRoundedRect(
            long vg, float x, float y, float w, float h, float r,
            float cx, float cy, float innerRadius, float outerRadius, int centerArgb
    ) {
        if (w <= 0f || h <= 0f || ((centerArgb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor cIn = NanoVgEngine.argbToNvg(centerArgb, NVGColor.malloc(stack));
            NVGColor cOut = NanoVgEngine.argbToNvg(centerArgb & 0x00FFFFFF, NVGColor.malloc(stack));
            NVGPaint rad = NVGPaint.malloc(stack);
            NanoVG.nvgRadialGradient(vg, cx, cy, innerRadius, outerRadius, cIn, cOut, rad);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, w, h, Math.min(r, Math.min(w, h) * 0.5f));
            NanoVG.nvgFillPaint(vg, rad);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawShadow(long vg, float x, float y, float w, float h, float r, float feather, int shadowArgb) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor inner = NanoVgEngine.argbToNvg(shadowArgb, NVGColor.malloc(stack));
            NVGColor outer = NanoVgEngine.argbToNvg(0x00000000, NVGColor.malloc(stack));
            NVGPaint paint = NVGPaint.malloc(stack);
            NanoVG.nvgBoxGradient(vg, x, y + 3f, w, h, r, feather, inner, outer, paint);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRect(vg, x - feather, y - feather + 3f, w + feather * 2f, h + feather * 2f);
            NanoVG.nvgRoundedRect(vg, x, y, w, h, r);
            NanoVG.nvgPathWinding(vg, NanoVG.NVG_HOLE);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawLiquidGlassPanel(
            NanoVgEngine engine,
            float x, float y, float w, float h, float radius,
            float screenW, float screenH,
            AetherPalette palette,
            float glassOpacity,
            float cursorX, float cursorY,
            float spotlightStrength
    ) {
        drawLiquidGlassPanel(engine, x, y, w, h, radius, screenW, screenH, palette, glassOpacity,
                cursorX, cursorY, spotlightStrength, true);
    }

    public static void drawHudGlass(
            NanoVgEngine engine,
            float x, float y, float w, float h, float radius,
            float screenW, float screenH,
            AetherPalette palette,
            float glassOpacity
    ) {
        drawLiquidGlassPanel(engine, x, y, w, h, radius, screenW, screenH, palette, glassOpacity,
                0f, 0f, 0f, engine.isBlurAllowedForHud());
    }

    /**
     * Fills a rounded rectangle with the screen-space Kawase Blur texture aligned 1:1 with true
     * framebuffer coordinates regardless of active {@code nvgTranslate}, {@code nvgScale}, or {@code nvgRotate}
     * transforms on the NanoVG context.
     */
    public static void drawScreenSpaceBlurRect(
            long vg,
            int blurImg,
            float x, float y, float w, float h, float radius,
            float screenW, float screenH,
            float alpha
    ) {
        if (blurImg == 0 || w <= 0f || h <= 0f || screenW <= 0f || screenH <= 0f || alpha <= 0.005f) {
            return;
        }
        float r = Math.min(radius, Math.min(w, h) * 0.5f);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer cur = stack.mallocFloat(6);
            FloatBuffer inv = stack.mallocFloat(6);
            NanoVG.nvgCurrentTransform(vg, cur);
            if (!NanoVG.nvgTransformInverse(inv, cur)) {
                return;
            }
            NVGPaint blurPaint = NVGPaint.malloc(stack);
            NanoVG.nvgImagePattern(vg, 0f, 0f, screenW, screenH, 0f, blurImg,
                    Math.max(0f, Math.min(1f, alpha)), blurPaint);
            inv.rewind();
            // NanoVG multiplies paint.xform by state->xform inside nvgFillPaint;
            // setting paint.xform = inverse(state->xform) yields identity screen-space UV mapping.
            blurPaint.xform(inv);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, w, h, r);
            NanoVG.nvgFillPaint(vg, blurPaint);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawLiquidGlassPanel(
            NanoVgEngine engine,
            float x, float y, float w, float h, float radius,
            float screenW, float screenH,
            AetherPalette palette,
            float glassOpacity,
            float cursorX, float cursorY,
            float spotlightStrength,
            boolean allowBlur
    ) {
        if (w <= 0f || h <= 0f) {
            return;
        }
        long vg = engine.handle();
        float r = Math.min(radius, Math.min(w, h) * 0.5f);
        AetherPalette.GlassMaterial mat = palette.getGlassMaterial() != null
                ? palette.getGlassMaterial()
                : AetherPalette.GlassMaterial.LIQUID_GLASS;

        float shadowFeather = Math.min(18f, Math.max(6f, h * 0.32f));
        int shadowCol = palette.shadowColor != 0
                ? palette.shadowColor
                : (palette.darkMode ? 0x4E000000 : 0x26000000);
        drawShadow(vg, x, y, w, h, r, shadowFeather, shadowCol);

        int blurImg = allowBlur ? engine.blurImage() : 0;
        if (blurImg != 0 && screenW > 0f && screenH > 0f && mat.blurWeight > 0.01f) {
            drawScreenSpaceBlurRect(vg, blurImg, x, y, w, h, r, screenW, screenH, mat.blurWeight);
        }

        float effectiveOpacity = Math.max(0.22f, Math.min(0.97f, glassOpacity + mat.opacityBias));
        int tintAlpha = Math.round(effectiveOpacity * 255f);
        int topTint = AetherPalette.withAlpha(palette.surfaceContainerHigh, Math.min(250, tintAlpha + 10));
        int bottomTint = AetherPalette.withAlpha(palette.surfaceContainer, tintAlpha);
        drawRoundedGradient(vg, x, y, w, h, r, topTint, bottomTint, true);

        // Subtle full-height liquid light falloff (no bisecting inner capsule)
        int sheenTop = palette.specularTop != 0
                ? palette.specularTop
                : (palette.darkMode ? 0x10FFFFFF : 0x30FFFFFF);
        drawRoundedGradient(vg, x, y, w, h, r, sheenTop, 0x00FFFFFF, true);

        // Restrained cursor-tracking ambient highlight
        if (spotlightStrength > 0.01f) {
            int glowAlpha = Math.round(Math.min(40f, spotlightStrength * 36f));
            drawRadialGlowInRoundedRect(
                    vg, x, y, w, h, r,
                    cursorX, cursorY, 4f, 160f,
                    AetherPalette.withAlpha(palette.primary, glowAlpha)
            );
        }

        // Crisp hairline border + subtle top-edge specular rim highlight
        int baseBorder = palette.glassBorder != 0
                ? palette.glassBorder
                : (palette.darkMode ? 0x22FFFFFF : 0x24000000);
        drawRoundedOutline(vg, x + 0.45f, y + 0.45f, w - 0.9f, h - 0.9f, Math.max(0f, r - 0.45f), 0.85f, baseBorder);

        int specEdge = palette.specularEdge;
        if (specEdge != 0 && h >= 10f) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                NVGColor cTop = NanoVgEngine.argbToNvg(specEdge, NVGColor.malloc(stack));
                NVGColor cZero = NanoVgEngine.argbToNvg(specEdge & 0x00FFFFFF, NVGColor.malloc(stack));
                NVGPaint rim = NVGPaint.malloc(stack);
                float falloff = Math.min(24f, h * 0.45f);
                NanoVG.nvgLinearGradient(vg, x, y + 0.5f, x, y + falloff, cTop, cZero, rim);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRoundedRect(vg, x + 0.5f, y + 0.5f, w - 1.0f, h - 1.0f, Math.max(0f, r - 0.5f));
                NanoVG.nvgStrokeWidth(vg, 0.9f);
                NanoVG.nvgStrokePaint(vg, rim);
                NanoVG.nvgStroke(vg);
            }
        }

        if (spotlightStrength > 0.05f) {
            drawRadialHoverOutline(
                    vg, x + 0.45f, y + 0.45f, w - 0.9f, h - 0.9f, Math.max(0f, r - 0.45f), 1.05f,
                    cursorX, cursorY, 165f,
                    AetherPalette.withAlpha(palette.primary, 96),
                    0x00FFFFFF
            );
        }
    }

    /**
     * Minimalist tonal elevation surface for sub-panels and module cards inside an already-blurred modal.
     * Intentionally never re-samples the raw world blur texture so parent glass tint stays deep and legible.
     */
    public static void drawFrostedGlassCard(
            NanoVgEngine engine,
            float x, float y, float w, float h, float radius,
            float screenW, float screenH,
            AetherPalette palette,
            float activeMix,
            float hoverMix,
            float cursorX, float cursorY
    ) {
        long vg = engine.handle();
        float r = Math.min(radius, Math.min(w, h) * 0.5f);

        int idleFill = palette.cardSurface != 0
                ? palette.cardSurface
                : (palette.darkMode ? 0x0DFFFFFF : 0x7AFFFFFF);
        int hoverFill = palette.cardSurfaceHover != 0
                ? palette.cardSurfaceHover
                : (palette.darkMode ? 0x17FFFFFF : 0xA8FFFFFF);
        int activeFill = AetherPalette.withAlpha(palette.primary, palette.darkMode ? 36 : 28);
        int baseFill = AetherPalette.lerpArgb(idleFill, hoverFill, Math.max(0f, Math.min(1f, hoverMix)));
        int finalFill = AetherPalette.lerpArgb(baseFill, activeFill, Math.max(0f, Math.min(1f, activeMix)));
        int topFill = AetherPalette.lerpArgb(finalFill,
                palette.darkMode ? 0x26FFFFFF : 0xCCFFFFFF,
                palette.darkMode ? 0.08f + hoverMix * 0.05f : 0.22f);
        drawRoundedGradient(vg, x, y, w, h, r, topFill, finalFill, true);

        if (hoverMix > 0.02f) {
            drawRadialGlowInRoundedRect(vg, x, y, w, h, r, cursorX, cursorY, 2f, 96f,
                    AetherPalette.withAlpha(palette.primary, Math.round(hoverMix * 36f)));
        }

        int idleStroke = palette.darkMode ? 0x18FFFFFF : 0x1A000000;
        int activeStroke = palette.glassBorderStrong != 0
                ? palette.glassBorderStrong
                : AetherPalette.withAlpha(palette.primary, palette.darkMode ? 120 : 138);
        int borderCol = AetherPalette.lerpArgb(idleStroke, activeStroke,
                Math.max(activeMix * 0.85f, hoverMix * 0.55f));
        drawRoundedOutline(vg, x + 0.45f, y + 0.45f, w - 0.9f, h - 0.9f, Math.max(0f, r - 0.45f), 0.85f, borderCol);

        // Directional top-edge specular hairline for sculpted optical glass depth
        int specCol = palette.specularEdge != 0
                ? palette.specularEdge
                : (palette.darkMode ? 0x28FFFFFF : 0x99FFFFFF);
        if (h >= 16f && w >= 24f) {
            int tintedSpec = AetherPalette.lerpArgb(specCol,
                    AetherPalette.withAlpha(palette.primary, palette.darkMode ? 140 : 110),
                    activeMix * 0.45f);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                NVGColor cTop = NanoVgEngine.argbToNvg(tintedSpec, NVGColor.malloc(stack));
                NVGColor cZero = NanoVgEngine.argbToNvg(tintedSpec & 0x00FFFFFF, NVGColor.malloc(stack));
                NVGPaint rim = NVGPaint.malloc(stack);
                float falloff = Math.min(18f, h * 0.42f);
                NanoVG.nvgLinearGradient(vg, x, y + 0.5f, x, y + falloff, cTop, cZero, rim);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRoundedRect(vg, x + 0.5f, y + 0.5f, w - 1.0f, h - 1.0f, Math.max(0f, r - 0.5f));
                NanoVG.nvgStrokeWidth(vg, 0.9f);
                NanoVG.nvgStrokePaint(vg, rim);
                NanoVG.nvgStroke(vg);
            }
        }

        if (hoverMix > 0.04f) {
            drawRadialHoverOutline(
                    vg, x + 0.45f, y + 0.45f, w - 0.9f, h - 0.9f, Math.max(0f, r - 0.45f), 1.05f,
                    cursorX, cursorY, 90f,
                    AetherPalette.withAlpha(palette.primary, Math.round(hoverMix * 125f)),
                    0x00FFFFFF
            );
        }
    }

    /**
     * Draws a floating Liquid Glass tooltip card anchored near {@code (anchorX, anchorY)},
     * automatically wrapped to {@code maxWidth} and clamped inside the viewport bounds.
     */
    public static void drawTooltipCard(
            NanoVgEngine engine,
            String text,
            float anchorX, float anchorY,
            float maxWidth,
            float screenW, float screenH,
            AetherPalette palette
    ) {
        drawTooltipCard(engine, null, text, anchorX, anchorY, maxWidth, screenW, screenH, palette);
    }

    /**
     * Draws a floating Liquid Glass tooltip card with optional bold title and wrapped body text,
     * automatically clamped inside {@code [6, screenW - 6] x [6, screenH - 6]}.
     */
    public static void drawTooltipCard(
            NanoVgEngine engine,
            String title,
            String body,
            float anchorX, float anchorY,
            float maxWidth,
            float screenW, float screenH,
            AetherPalette palette
    ) {
        boolean hasTitle = title != null && !title.isBlank();
        boolean hasBody = body != null && !body.isBlank();
        if (!hasTitle && !hasBody) {
            return;
        }
        long vg = engine.handle();
        float padX = 10f;
        float padY = 7f;
        float accentInset = 4f;
        float titleSize = 11.0f;
        float bodySize = 10.0f;
        float gap = hasTitle && hasBody ? 3.5f : 0f;
        float innerMaxW = Math.max(80f, Math.min(maxWidth > 20f ? maxWidth : 230f, screenW - 36f) - padX * 2f - accentInset);

        float contentW = 0f;
        float titleH = 0f;
        float bodyH = 0f;

        NanoVG.nvgSave(vg);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer bounds = stack.mallocFloat(4);
            if (hasTitle) {
                NanoVG.nvgFontFace(vg, NanoVgEngine.FONT_BOLD);
                NanoVG.nvgFontSize(vg, titleSize);
                NanoVG.nvgTextLineHeight(vg, 1.25f);
                NanoVG.nvgTextAlign(vg, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_TOP);
                NanoVG.nvgTextBoxBounds(vg, 0f, 0f, innerMaxW, title, bounds);
                contentW = Math.max(contentW, bounds.get(2) - bounds.get(0));
                titleH = Math.max(titleSize, bounds.get(3) - bounds.get(1));
            }
            if (hasBody) {
                NanoVG.nvgFontFace(vg, NanoVgEngine.FONT_REGULAR);
                NanoVG.nvgFontSize(vg, bodySize);
                NanoVG.nvgTextLineHeight(vg, 1.32f);
                NanoVG.nvgTextAlign(vg, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_TOP);
                NanoVG.nvgTextBoxBounds(vg, 0f, 0f, innerMaxW, body, bounds);
                contentW = Math.max(contentW, bounds.get(2) - bounds.get(0));
                bodyH = Math.max(bodySize, bounds.get(3) - bounds.get(1));
            }
        } finally {
            NanoVG.nvgRestore(vg);
        }

        float boxW = (float) Math.ceil(Math.min(innerMaxW, contentW) + padX * 2f + accentInset);
        float boxH = (float) Math.ceil(padY * 2f + titleH + gap + bodyH);

        float bx = anchorX + 12f;
        float by = anchorY + 14f;
        if (bx + boxW > screenW - 8f) {
            bx = anchorX - boxW - 10f;
        }
        if (by + boxH > screenH - 8f) {
            by = anchorY - boxH - 10f;
        }
        bx = Math.max(6f, Math.min(Math.max(6f, screenW - boxW - 6f), bx));
        by = Math.max(6f, Math.min(Math.max(6f, screenH - boxH - 6f), by));

        drawLiquidGlassPanel(engine, bx, by, boxW, boxH, 9f, screenW, screenH, palette,
                0.90f, bx, by, 0f, true);
        drawRoundedRect(vg, bx + 4.5f, by + 6f, 2.2f, Math.max(4f, boxH - 12f), 1.1f, palette.primary);

        pushScissor(vg, bx + 3f, by + 2f, boxW - 6f, boxH - 4f);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            float textX = bx + padX + accentInset;
            float textY = by + padY;
            if (hasTitle) {
                NVGColor titleCol = NanoVgEngine.argbToNvg(palette.onSurface, NVGColor.malloc(stack));
                NanoVG.nvgFontFace(vg, NanoVgEngine.FONT_BOLD);
                NanoVG.nvgFontSize(vg, titleSize);
                NanoVG.nvgTextLineHeight(vg, 1.25f);
                NanoVG.nvgTextAlign(vg, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_TOP);
                NanoVG.nvgFillColor(vg, titleCol);
                NanoVG.nvgTextBox(vg, textX, textY, innerMaxW, title);
                textY += titleH + gap;
            }
            if (hasBody) {
                int bodyArgb = hasTitle ? palette.onSurfaceVariant : palette.onSurface;
                NVGColor bodyCol = NanoVgEngine.argbToNvg(bodyArgb, NVGColor.malloc(stack));
                NanoVG.nvgFontFace(vg, NanoVgEngine.FONT_REGULAR);
                NanoVG.nvgFontSize(vg, bodySize);
                NanoVG.nvgTextLineHeight(vg, 1.32f);
                NanoVG.nvgTextAlign(vg, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_TOP);
                NanoVG.nvgFillColor(vg, bodyCol);
                NanoVG.nvgTextBox(vg, textX, textY, innerMaxW, body);
            }
        } finally {
            popScissor(vg);
        }
    }

    /**
     * Draws a crisp circular radial progress ring starting at 12 o'clock and sweeping clockwise.
     */
    public static void drawRadialProgressRing(
            long vg,
            float cx, float cy, float radius, float stroke,
            float progress01,
            int trackArgb, int fillArgb
    ) {
        drawRadialProgressRing(vg, cx, cy, radius, stroke, progress01, trackArgb, fillArgb, false);
    }

    /**
     * Draws a crisp circular radial progress ring with optional outer glow halo.
     */
    public static void drawRadialProgressRing(
            long vg,
            float cx, float cy, float radius, float stroke,
            float progress01,
            int trackArgb, int fillArgb,
            boolean withGlow
    ) {
        if (radius <= 0f || stroke <= 0f) {
            return;
        }
        float p = Math.max(0f, Math.min(1f, progress01));
        if (((trackArgb >>> 24) & 0xFF) > 0) {
            drawRing(vg, cx, cy, radius, stroke, trackArgb);
        }
        if (p <= 0.002f || ((fillArgb >>> 24) & 0xFF) == 0) {
            return;
        }
        float start = (float) (-Math.PI * 0.5);
        float end = start + (float) (Math.PI * 2.0 * p);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NanoVG.nvgLineCap(vg, NanoVG.NVG_ROUND);
            if (withGlow) {
                int a = (fillArgb >>> 24) & 0xFF;
                NVGColor glowCol = NanoVgEngine.argbToNvg(
                        AetherPalette.withAlpha(fillArgb, Math.min(90, a / 3)),
                        NVGColor.malloc(stack)
                );
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgArc(vg, cx, cy, radius, start, end, NanoVG.NVG_CW);
                NanoVG.nvgStrokeWidth(vg, stroke * 2.35f);
                NanoVG.nvgStrokeColor(vg, glowCol);
                NanoVG.nvgStroke(vg);
            }
            NVGColor col = NanoVgEngine.argbToNvg(fillArgb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgArc(vg, cx, cy, radius, start, end, NanoVG.NVG_CW);
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, col);
            NanoVG.nvgStroke(vg);
        }
    }

    /**
     * Draws animated audio equalizer bars (for MediaPlayerHud & DynamicIslandHud).
     * Bars animate smoothly with organic harmonic phases when {@code active} is true
     * and settle into minimal idle bars when paused.
     */
    public static void drawEqualizerBars(
            long vg,
            float x, float y, float w, float h,
            int barCount,
            float timeSec,
            boolean active,
            int primaryArgb, int secondaryArgb
    ) {
        if (w <= 0f || h <= 0f || barCount <= 0) {
            return;
        }
        int count = Math.max(2, Math.min(12, barCount));
        float gap = Math.max(1.2f, Math.min(3.0f, w / (count * 3.1f)));
        float barW = Math.max(1.5f, (w - gap * (count - 1)) / count);
        float rad = Math.min(barW * 0.5f, 2.5f);
        int endCol = secondaryArgb != 0 ? secondaryArgb : primaryArgb;

        for (int i = 0; i < count; i++) {
            float norm;
            if (active) {
                float f1 = 5.4f + (i % 3) * 1.65f;
                float f2 = 3.1f + ((i + 1) % 4) * 1.15f;
                float phase = i * 1.27f;
                float wave = 0.5f + 0.30f * (float) Math.sin(timeSec * f1 + phase)
                        + 0.20f * (float) Math.cos(timeSec * f2 - phase * 0.7f);
                norm = Math.max(0.20f, Math.min(1.0f, 0.18f + 0.82f * wave));
            } else {
                norm = 0.22f + 0.06f * (i % 2);
            }
            float bh = Math.max(barW, h * norm);
            float bx = x + i * (barW + gap);
            float by = y + (h - bh);
            float t = count > 1 ? (float) i / (count - 1) : 0f;
            int col = AetherPalette.lerpArgb(primaryArgb, endCol, t);
            drawRoundedRect(vg, bx, by, barW, bh, rad, col);
        }
    }

    /**
     * Draws a clean labeled section header with an accent pill bar and fading hairline rule.
     */
    public static void drawSectionHeader(
            long vg,
            String title,
            float x, float y, float w, float h,
            AetherPalette palette
    ) {
        drawSectionHeader(vg, title, x, y, w, h, palette, false, 1.0f, false);
    }

    /**
     * Draws a labeled (optionally collapsible) section header with accent bar, hairline divider,
     * and rotating chevron indicator.
     */
    public static void drawSectionHeader(
            long vg,
            String title,
            float x, float y, float w, float h,
            AetherPalette palette,
            boolean collapsible,
            float expandProgress,
            boolean hovered
    ) {
        if (w <= 0f || h <= 0f) {
            return;
        }
        float midY = y + h * 0.5f;
        float pillH = Math.max(7f, Math.min(12f, h * 0.52f));
        drawRoundedRect(vg, x, midY - pillH * 0.5f, 2.5f, pillH, 1.25f, palette.primary);

        float textX = x + 7.5f;
        float fontSize = 10.2f;
        int labelCol = hovered ? palette.onSurface : palette.onSurfaceVariant;
        String safeTitle = title != null ? title : "";
        float textW = measureTextBold(vg, safeTitle, fontSize);
        float maxTextW = Math.max(16f, w - (collapsible ? 28f : 12f));

        pushScissor(vg, textX, y, maxTextW, h);
        drawTextBold(vg, safeTitle, textX, midY + 0.3f, fontSize, labelCol,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        popScissor(vg);

        float lineStartX = textX + Math.min(textW, maxTextW) + 8f;
        float lineEndX = x + w - (collapsible ? 18f : 2f);
        if (lineEndX - lineStartX > 10f) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                int lineBase = palette.glassBorder != 0
                        ? palette.glassBorder
                        : (palette.darkMode ? 0x24FFFFFF : 0x22000000);
                NVGColor c1 = NanoVgEngine.argbToNvg(lineBase, NVGColor.malloc(stack));
                NVGColor c2 = NanoVgEngine.argbToNvg(lineBase & 0x00FFFFFF, NVGColor.malloc(stack));
                NVGPaint grad = NVGPaint.malloc(stack);
                NanoVG.nvgLinearGradient(vg, lineStartX, midY, lineEndX, midY, c1, c2, grad);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgMoveTo(vg, lineStartX, midY);
                NanoVG.nvgLineTo(vg, lineEndX, midY);
                NanoVG.nvgStrokeWidth(vg, 0.9f);
                NanoVG.nvgStrokePaint(vg, grad);
                NanoVG.nvgStroke(vg);
            }
        }

        if (collapsible) {
            drawChevron(vg, x + w - 9f, midY, 10f, expandProgress, labelCol);
        }
    }

    /**
     * Draws a subtle glowing dot indicating that a setting differs from its default value.
     */
    public static void drawModifiedDot(long vg, float cx, float cy, float radius, int argb) {
        if (radius <= 0f || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        int alpha = (argb >>> 24) & 0xFF;
        drawCircle(vg, cx, cy, radius * 2.0f, AetherPalette.withAlpha(argb, Math.min(72, alpha / 3)));
        drawCircle(vg, cx, cy, radius, argb);
    }

    /**
     * Draws a circular dual-tone theme/color swatch with optional selection/hover focus ring.
     */
    public static void drawColorSwatchRing(
            long vg,
            float cx, float cy, float radius,
            int primaryArgb, int secondaryArgb,
            boolean selected,
            float hoverMix,
            AetherPalette palette
    ) {
        if (radius <= 0f) {
            return;
        }
        int sec = secondaryArgb != 0 ? secondaryArgb : primaryArgb;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor c1 = NanoVgEngine.argbToNvg(primaryArgb, NVGColor.malloc(stack));
            NVGColor c2 = NanoVgEngine.argbToNvg(sec, NVGColor.malloc(stack));
            NVGPaint paint = NVGPaint.malloc(stack);
            NanoVG.nvgLinearGradient(vg, cx - radius, cy - radius, cx + radius, cy + radius, c1, c2, paint);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgCircle(vg, cx, cy, radius);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }

        drawCircleOutline(vg, cx, cy, Math.max(0.5f, radius - 0.4f), 0.85f,
                palette.darkMode ? 0x36FFFFFF : 0x2A000000);

        float clampedHover = Math.max(0f, Math.min(1f, hoverMix));
        if (selected || clampedHover > 0.02f) {
            int ringCol = selected
                    ? palette.onSurface
                    : AetherPalette.withAlpha(primaryArgb, Math.round(clampedHover * 185f));
            drawCircleOutline(vg, cx, cy, radius + 3.0f, selected ? 1.65f : 1.25f, ringCol);
        }
    }

    /**
     * Draws a compact glass filter/mode chip pill with active/hover tonal states and safe text clipping.
     */
    public static void drawGlassChip(
            long vg,
            String label,
            float x, float y, float w, float h, float radius,
            boolean active,
            float hoverMix,
            AetherPalette palette
    ) {
        drawGlassChip(vg, label, null, x, y, w, h, radius, active, hoverMix, palette);
    }

    /**
     * Draws a compact glass filter/mode chip pill with optional leading vector icon.
     */
    public static void drawGlassChip(
            long vg,
            String label,
            IconType icon,
            float x, float y, float w, float h, float radius,
            boolean active,
            float hoverMix,
            AetherPalette palette
    ) {
        if (w <= 0f || h <= 0f) {
            return;
        }
        float r = Math.min(radius, Math.min(w, h) * 0.5f);
        float hover = Math.max(0f, Math.min(1f, hoverMix));

        int idleFill = palette.cardSurface != 0
                ? palette.cardSurface
                : (palette.darkMode ? 0x10FFFFFF : 0x82FFFFFF);
        int hoverFill = palette.cardSurfaceHover != 0
                ? palette.cardSurfaceHover
                : (palette.darkMode ? 0x1EFFFFFF : 0xB8FFFFFF);
        int activeFill = AetherPalette.withAlpha(palette.primary, palette.darkMode ? 54 : 36);
        int fill = active ? activeFill : AetherPalette.lerpArgb(idleFill, hoverFill, hover);
        drawRoundedRect(vg, x, y, w, h, r, fill);

        int idleBorder = palette.glassBorder != 0
                ? palette.glassBorder
                : (palette.darkMode ? 0x20FFFFFF : 0x22000000);
        int activeBorder = palette.glassBorderStrong != 0
                ? palette.glassBorderStrong
                : AetherPalette.withAlpha(palette.primary, palette.darkMode ? 135 : 155);
        int border = active ? activeBorder : AetherPalette.lerpArgb(idleBorder, activeBorder, hover * 0.5f);
        drawRoundedOutline(vg, x + 0.4f, y + 0.4f, w - 0.8f, h - 0.8f, Math.max(0f, r - 0.4f), 0.85f, border);

        int textCol = active
                ? (palette.darkMode ? palette.onPrimaryContainer : palette.primary)
                : AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onSurface, hover);

        float fontSize = Math.max(9.0f, Math.min(11.0f, h * 0.48f));
        float midY = y + h * 0.5f;
        pushScissor(vg, x + 3f, y, Math.max(0f, w - 6f), h);
        if (icon != null) {
            float iconSize = Math.min(12f, h * 0.52f);
            float padL = 7f;
            drawIcon(vg, icon, x + padL + iconSize * 0.5f, midY, iconSize, textCol);
            if (label != null && !label.isEmpty()) {
                float tx = x + padL + iconSize + 4.5f;
                if (active) {
                    drawTextBold(vg, label, tx, midY + 0.3f, fontSize, textCol,
                            NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                } else {
                    drawText(vg, label, tx, midY + 0.3f, fontSize, textCol,
                            NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        } else if (label != null && !label.isEmpty()) {
            if (active) {
                drawTextBold(vg, label, x + w * 0.5f, midY + 0.3f, fontSize, textCol,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            } else {
                drawText(vg, label, x + w * 0.5f, midY + 0.3f, fontSize, textCol,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
        popScissor(vg);
    }

    public static void drawLine(long vg, float x1, float y1, float x2, float y2, float stroke, int argb) {
        if (((argb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, x1, y1);
            NanoVG.nvgLineTo(vg, x2, y2);
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgLineCap(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgStroke(vg);
        }
    }

    public static void drawRing(long vg, float cx, float cy, float r, float stroke, int argb) {
        if (r <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgCircle(vg, cx, cy, r);
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgStroke(vg);
        }
    }

    /**
     * Tapered tracer line: thick at the origin, thin at the target, with a soft
     * under-glow for depth. Drawn as a filled quad so the width truly tapers.
     */
    public static void drawTaperedLine(long vg, float x1, float y1, float x2, float y2,
                                       float wStart, float wEnd, int argb, int glowArgb) {
        if (((argb >>> 24) & 0xFF) == 0) return;
        float dx = x2 - x1;
        float dy = y2 - y1;
        float lenSq = dx * dx + dy * dy;
        if (lenSq < 1e-4f) return;
        float invLen = 1f / (float) Math.sqrt(lenSq);
        float nx = -dy * invLen;
        float ny = dx * invLen;

        try (MemoryStack stack = MemoryStack.stackPush()) {
            // Glow pass (wider, low alpha)
            if (((glowArgb >>> 24) & 0xFF) > 0) {
                float gw1 = wStart * 2.6f;
                float gw2 = wEnd * 2.6f + 1.2f;
                NVGColor glow = NanoVgEngine.argbToNvg(glowArgb, NVGColor.malloc(stack));
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgMoveTo(vg, x1 + nx * gw1, y1 + ny * gw1);
                NanoVG.nvgLineTo(vg, x2 + nx * gw2, y2 + ny * gw2);
                NanoVG.nvgLineTo(vg, x2 - nx * gw2, y2 - ny * gw2);
                NanoVG.nvgLineTo(vg, x1 - nx * gw1, y1 - ny * gw1);
                NanoVG.nvgClosePath(vg);
                NanoVG.nvgFillColor(vg, glow);
                NanoVG.nvgFill(vg);
            }

            // Core tapered quad
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, x1 + nx * wStart, y1 + ny * wStart);
            NanoVG.nvgLineTo(vg, x2 + nx * wEnd, y2 + ny * wEnd);
            NanoVG.nvgLineTo(vg, x2 - nx * wEnd, y2 - ny * wEnd);
            NanoVG.nvgLineTo(vg, x1 - nx * wStart, y1 - ny * wStart);
            NanoVG.nvgClosePath(vg);
            NanoVG.nvgFillColor(vg, color);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawCornerRect(long vg, float x, float y, float w, float h, float len, float stroke, int argb) {
        if (w <= 0f || h <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        float lx = Math.min(len, w * 0.42f);
        float ly = Math.min(len, h * 0.42f);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, x, y + ly);
            NanoVG.nvgLineTo(vg, x, y);
            NanoVG.nvgLineTo(vg, x + lx, y);

            NanoVG.nvgMoveTo(vg, x + w - lx, y);
            NanoVG.nvgLineTo(vg, x + w, y);
            NanoVG.nvgLineTo(vg, x + w, y + ly);

            NanoVG.nvgMoveTo(vg, x, y + h - ly);
            NanoVG.nvgLineTo(vg, x, y + h);
            NanoVG.nvgLineTo(vg, x + lx, y + h);

            NanoVG.nvgMoveTo(vg, x + w - lx, y + h);
            NanoVG.nvgLineTo(vg, x + w, y + h);
            NanoVG.nvgLineTo(vg, x + w, y + h - ly);

            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgLineCap(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgLineJoin(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgStroke(vg);
        }
    }

    /**
     * Bracket-style outline: four L-shaped corners with perpendicular end ticks.
     */
    public static void drawBracketRect(long vg, float x, float y, float w, float h, float len, float stroke, int argb) {
        if (w <= 0f || h <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        float l = Math.min(len, Math.min(w, h) * 0.5f);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgLineCap(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgLineJoin(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgBeginPath(vg);
            addBracketCorner(vg, x, y, l, +1f, +1f);
            addBracketCorner(vg, x + w, y, l, -1f, +1f);
            addBracketCorner(vg, x, y + h, l, +1f, -1f);
            addBracketCorner(vg, x + w, y + h, l, -1f, -1f);
            NanoVG.nvgStroke(vg);
        }
    }

    private static void addBracketCorner(long vg, float cx, float cy, float l, float dx, float dy) {
        NanoVG.nvgMoveTo(vg, cx, cy);
        NanoVG.nvgLineTo(vg, cx + dx * l, cy);
        NanoVG.nvgMoveTo(vg, cx, cy);
        NanoVG.nvgLineTo(vg, cx, cy + dy * l);
        NanoVG.nvgMoveTo(vg, cx + dx * l, cy - 0.32f * l * dy);
        NanoVG.nvgLineTo(vg, cx + dx * l, cy + 0.32f * l * dy);
        NanoVG.nvgMoveTo(vg, cx - 0.32f * l * dx, cy + dy * l);
        NanoVG.nvgLineTo(vg, cx + 0.32f * l * dx, cy + dy * l);
    }

    /**
     * Glow-style box: soft outer halo + crisp inner outline + faint interior fill.
     */
    public static void drawGlowBox(long vg, float x, float y, float w, float h, float r, float stroke, int argb) {
        if (w <= 0f || h <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        int a = (argb >>> 24) & 0xFF;
        drawRoundedOutline(vg, x - 2.5f, y - 2.5f, w + 5f, h + 5f, r + 2.5f, stroke * 2.4f,
                AetherPalette.withAlpha(argb, Math.min(80, a / 3)));
        drawRoundedRect(vg, x, y, w, h, r, AetherPalette.withAlpha(argb, 26));
        drawRoundedOutline(vg, x, y, w, h, r, stroke, argb);
    }

    /** Partial ring (arc) with an explicit start angle and sweep in radians. */
    public static void drawArc(long vg, float cx, float cy, float r, float stroke, float startRad, float sweepRad, int argb) {
        if (r <= 0f || sweepRad == 0f || ((argb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgArc(vg, cx, cy, r, startRad, startRad + sweepRad,
                    sweepRad >= 0 ? NanoVG.NVG_CW : NanoVG.NVG_CCW);
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgStroke(vg);
        }
    }

    /** Full-screen linear gradient fading from one edge toward the opposite edge (motion blur streak). */
    public static void drawScreenEdgeGradient(long vg, float w, float h, int edgeArgb, boolean horizontal, boolean fromStart) {
        if (w <= 0f || h <= 0f || ((edgeArgb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor c0 = NanoVgEngine.argbToNvg(fromStart ? edgeArgb : 0x00000000, NVGColor.malloc(stack));
            NVGColor c1 = NanoVgEngine.argbToNvg(fromStart ? 0x00000000 : edgeArgb, NVGColor.malloc(stack));
            NVGPaint paint = NVGPaint.malloc(stack);
            if (horizontal) {
                NanoVG.nvgLinearGradient(vg, 0f, 0f, w, 0f, c0, c1, paint);
            } else {
                NanoVG.nvgLinearGradient(vg, 0f, 0f, 0f, h, c0, c1, paint);
            }
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRect(vg, 0f, 0f, w, h);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }
    }

    /** Blends the blurred framebuffer texture shifted along velocity vector for true motion blur. */
    public static void drawMotionBlurPass(NanoVgEngine engine, float w, float h, float offX, float offY, float alpha) {
        if (engine == null || w <= 0f || h <= 0f || alpha <= 0.01f) return;
        int blurTex = engine.blurImage();
        if (blurTex == 0) return;
        long vg = engine.handle();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGPaint paint = NVGPaint.malloc(stack);
            NanoVG.nvgImagePattern(vg, offX, offY, w, h, 0f, blurTex, Math.min(0.85f, alpha), paint);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRect(vg, 0f, 0f, w, h);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawPolygon(long vg, float[] xs, float[] ys, int count, int argb) {
        if (((argb >>> 24) & 0xFF) == 0 || count < 3) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, xs[0], ys[0]);
            for (int i = 1; i < count; i++) {
                NanoVG.nvgLineTo(vg, xs[i], ys[i]);
            }
            NanoVG.nvgClosePath(vg);
            NanoVG.nvgFillColor(vg, color);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawCircle(long vg, float cx, float cy, float radius, int argb) {
        if (((argb >>> 24) & 0xFF) == 0 || radius <= 0f) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgCircle(vg, cx, cy, radius);
            NanoVG.nvgFillColor(vg, color);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawCircleOutline(long vg, float cx, float cy, float radius, float stroke, int argb) {
        if (((argb >>> 24) & 0xFF) == 0 || radius <= 0f) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgCircle(vg, cx, cy, radius);
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgStroke(vg);
        }
    }

    public static void drawArcDeg(long vg, float cx, float cy, float radius, float startAngleDeg, float endAngleDeg, float stroke, int argb) {
        if (((argb >>> 24) & 0xFF) == 0 || radius <= 0f || stroke <= 0f) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            float a0 = (float) Math.toRadians(startAngleDeg);
            float a1 = (float) Math.toRadians(endAngleDeg);
            NanoVG.nvgArc(vg, cx, cy, radius, a0, a1, NanoVG.NVG_CW);
            NanoVG.nvgStrokeWidth(vg, stroke);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgStroke(vg);
        }
    }

    public static void drawFilledPoly3(long vg, float x1, float y1, float x2, float y2, float x3, float y3, int fillArgb, int outlineArgb, float stroke) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, x1, y1);
            NanoVG.nvgLineTo(vg, x2, y2);
            NanoVG.nvgLineTo(vg, x3, y3);
            NanoVG.nvgClosePath(vg);
            if (((fillArgb >>> 24) & 0xFF) > 0) {
                NVGColor fColor = NanoVgEngine.argbToNvg(fillArgb, NVGColor.malloc(stack));
                NanoVG.nvgFillColor(vg, fColor);
                NanoVG.nvgFill(vg);
            }
            if (stroke > 0f && ((outlineArgb >>> 24) & 0xFF) > 0) {
                NVGColor oColor = NanoVgEngine.argbToNvg(outlineArgb, NVGColor.malloc(stack));
                NanoVG.nvgStrokeWidth(vg, stroke);
                NanoVG.nvgStrokeColor(vg, oColor);
                NanoVG.nvgStroke(vg);
            }
        }
    }

    public static void drawFilledPoly4(long vg, float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int fillArgb, int outlineArgb, float stroke) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, x1, y1);
            NanoVG.nvgLineTo(vg, x2, y2);
            NanoVG.nvgLineTo(vg, x3, y3);
            NanoVG.nvgLineTo(vg, x4, y4);
            NanoVG.nvgClosePath(vg);
            if (((fillArgb >>> 24) & 0xFF) > 0) {
                NVGColor fColor = NanoVgEngine.argbToNvg(fillArgb, NVGColor.malloc(stack));
                NanoVG.nvgFillColor(vg, fColor);
                NanoVG.nvgFill(vg);
            }
            if (stroke > 0f && ((outlineArgb >>> 24) & 0xFF) > 0) {
                NVGColor oColor = NanoVgEngine.argbToNvg(outlineArgb, NVGColor.malloc(stack));
                NanoVG.nvgStrokeWidth(vg, stroke);
                NanoVG.nvgStrokeColor(vg, oColor);
                NanoVG.nvgStroke(vg);
            }
        }
    }

    public static void drawText(long vg, String text, float x, float y, float size, int argb, int align) {
        drawTextFace(vg, NanoVgEngine.FONT_REGULAR, text, x, y, size, argb, align);
    }

    public static void drawTextBold(long vg, String text, float x, float y, float size, int argb, int align) {
        drawTextFace(vg, NanoVgEngine.FONT_BOLD, text, x, y, size, argb, align);
    }

    public static void drawTextFace(long vg, String fontFace, String text, float x, float y, float size, int argb, int align) {
        if (text == null || text.isEmpty()) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgFontFace(vg, fontFace);
            NanoVG.nvgFontSize(vg, size);
            NanoVG.nvgTextAlign(vg, align);
            NanoVG.nvgFillColor(vg, color);
            NanoVG.nvgText(vg, x, y, text);
        }
    }

    public static float measureText(long vg, String text, float size) {
        return measureTextFace(vg, NanoVgEngine.FONT_REGULAR, text, size);
    }

    public static float measureTextBold(long vg, String text, float size) {
        return measureTextFace(vg, NanoVgEngine.FONT_BOLD, text, size);
    }

    public static float measureTextFace(long vg, String fontFace, String text, float size) {
        if (text == null || text.isEmpty()) return 0f;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NanoVG.nvgFontFace(vg, fontFace);
            NanoVG.nvgFontSize(vg, size);
            var bounds = stack.mallocFloat(4);
            return NanoVG.nvgTextBounds(vg, 0f, 0f, text, bounds);
        }
    }

    public static void drawLogo(NanoVgEngine engine, float x, float y, float size, float radius) {
        int img = engine.logoImage();
        if (img == 0) return;
        long vg = engine.handle();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGPaint paint = NVGPaint.malloc(stack);
            NanoVG.nvgImagePattern(vg, x, y, size, size, 0f, img, 1.0f, paint);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRoundedRect(vg, x, y, size, size, radius);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }
    }

    public static void drawChevron(long vg, float cx, float cy, float size, float expandProgress, int argb) {
        if (((argb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgSave(vg);
            NanoVG.nvgTranslate(vg, cx, cy);
            NanoVG.nvgRotate(vg, (float) (Math.PI * expandProgress));
            float r = size * 0.34f;
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, -r, -r * 0.45f);
            NanoVG.nvgLineTo(vg, 0f, r * 0.55f);
            NanoVG.nvgLineTo(vg, r, -r * 0.45f);
            NanoVG.nvgLineCap(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgLineJoin(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgStrokeWidth(vg, 1.65f);
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgStroke(vg);
            NanoVG.nvgRestore(vg);
        }
    }

    public static void drawIcon(long vg, IconType icon, float cx, float cy, float size, int argb) {
        if (icon == null || ((argb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NanoVG.nvgSave(vg);
            NVGColor color = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgLineCap(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgLineJoin(vg, NanoVG.NVG_ROUND);
            NanoVG.nvgStrokeWidth(vg, Math.max(1.25f, size * 0.12f));
            NanoVG.nvgStrokeColor(vg, color);
            NanoVG.nvgFillColor(vg, color);
            float h = size * 0.5f;

            switch (icon) {
                case ALL -> {
                    float box = size * 0.36f;
                    float off = size * 0.08f;
                    float rad = box * 0.32f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - off - box, cy - off - box, box, box, rad);
                    NanoVG.nvgRoundedRect(vg, cx + off, cy - off - box, box, box, rad);
                    NanoVG.nvgRoundedRect(vg, cx - off - box, cy + off, box, box, rad);
                    NanoVG.nvgRoundedRect(vg, cx + off, cy + off, box, box, rad);
                    NanoVG.nvgFill(vg);
                }
                case VISUAL, SUN -> {
                    if (icon == IconType.VISUAL) {
                        NanoVG.nvgBeginPath(vg);
                        NanoVG.nvgMoveTo(vg, cx - h * 0.92f, cy);
                        NanoVG.nvgQuadTo(vg, cx, cy - h * 0.85f, cx + h * 0.92f, cy);
                        NanoVG.nvgQuadTo(vg, cx, cy + h * 0.85f, cx - h * 0.92f, cy);
                        NanoVG.nvgClosePath(vg);
                        NanoVG.nvgStroke(vg);
                        NanoVG.nvgBeginPath(vg);
                        NanoVG.nvgCircle(vg, cx, cy, size * 0.14f);
                        NanoVG.nvgFill(vg);
                    } else {
                        NanoVG.nvgBeginPath(vg);
                        NanoVG.nvgCircle(vg, cx, cy, size * 0.20f);
                        NanoVG.nvgFill(vg);
                        NanoVG.nvgBeginPath(vg);
                        for (int i = 0; i < 8; i++) {
                            double a = i * (Math.PI / 4.0);
                            float r1 = size * 0.31f;
                            float r2 = size * 0.44f;
                            NanoVG.nvgMoveTo(vg, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1);
                            NanoVG.nvgLineTo(vg, cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2);
                        }
                        NanoVG.nvgStroke(vg);
                    }
                }
                case HUD, EDIT_HUD -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.85f, cy - h * 0.85f, h * 0.72f, h * 1.15f, 1.8f);
                    NanoVG.nvgRoundedRect(vg, cx + h * 0.10f, cy - h * 0.85f, h * 0.75f, h * 0.65f, 1.8f);
                    NanoVG.nvgRoundedRect(vg, cx + h * 0.10f, cy + h * 0.05f, h * 0.75f, h * 0.80f, 1.8f);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.85f, cy + h * 0.50f, h * 0.72f, h * 0.35f, 1.5f);
                    NanoVG.nvgStroke(vg);
                }
                case COMBAT, TARGET -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.34f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.12f);
                    NanoVG.nvgFill(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.95f, cy);
                    NanoVG.nvgLineTo(vg, cx - size * 0.24f, cy);
                    NanoVG.nvgMoveTo(vg, cx + size * 0.24f, cy);
                    NanoVG.nvgLineTo(vg, cx + h * 0.95f, cy);
                    NanoVG.nvgMoveTo(vg, cx, cy - h * 0.95f);
                    NanoVG.nvgLineTo(vg, cx, cy - size * 0.24f);
                    NanoVG.nvgMoveTo(vg, cx, cy + size * 0.24f);
                    NanoVG.nvgLineTo(vg, cx, cy + h * 0.95f);
                    NanoVG.nvgStroke(vg);
                }
                case CLIENT, SLIDERS -> {
                    float y1 = cy - size * 0.18f;
                    float y2 = cy + size * 0.18f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.85f, y1);
                    NanoVG.nvgLineTo(vg, cx + h * 0.85f, y1);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.85f, y2);
                    NanoVG.nvgLineTo(vg, cx + h * 0.85f, y2);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx - size * 0.14f, y1, size * 0.11f);
                    NanoVG.nvgCircle(vg, cx + size * 0.16f, y2, size * 0.11f);
                    NanoVG.nvgFill(vg);
                }
                case SEARCH -> {
                    float r = size * 0.28f;
                    float sx = cx - size * 0.08f;
                    float sy = cy - size * 0.08f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, sx, sy, r);
                    NanoVG.nvgMoveTo(vg, sx + r * 0.72f, sy + r * 0.72f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.82f, cy + h * 0.82f);
                    NanoVG.nvgStroke(vg);
                }
                case MODULES -> {
                    float r = size * 0.36f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy - r);
                    NanoVG.nvgLineTo(vg, cx + r * 0.88f, cy - r * 0.45f);
                    NanoVG.nvgLineTo(vg, cx + r * 0.88f, cy + r * 0.45f);
                    NanoVG.nvgLineTo(vg, cx, cy + r);
                    NanoVG.nvgLineTo(vg, cx - r * 0.88f, cy + r * 0.45f);
                    NanoVG.nvgLineTo(vg, cx - r * 0.88f, cy - r * 0.45f);
                    NanoVG.nvgClosePath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy);
                    NanoVG.nvgLineTo(vg, cx, cy + r);
                    NanoVG.nvgMoveTo(vg, cx, cy);
                    NanoVG.nvgLineTo(vg, cx + r * 0.88f, cy - r * 0.45f);
                    NanoVG.nvgMoveTo(vg, cx, cy);
                    NanoVG.nvgLineTo(vg, cx - r * 0.88f, cy - r * 0.45f);
                    NanoVG.nvgStroke(vg);
                }
                case UNLOAD -> {
                    float r = size * 0.33f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx, cy, r, (float) (-Math.PI * 0.28), (float) (Math.PI * 1.28), NanoVG.NVG_CW);
                    NanoVG.nvgMoveTo(vg, cx, cy - h * 0.85f);
                    NanoVG.nvgLineTo(vg, cx, cy - size * 0.04f);
                    NanoVG.nvgStroke(vg);
                }
                case KEYBIND -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.86f, cy - h * 0.62f, size * 0.86f, size * 0.62f, 2.2f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.45f, cy + h * 0.14f, size * 0.45f, size * 0.12f, 0.8f);
                    NanoVG.nvgFill(vg);
                }
                case EYE -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.8f, cy - h * 0.8f, size * 0.8f, size * 0.8f, 2.4f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.15f);
                    NanoVG.nvgFill(vg);
                }
                case LINES -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.75f, cy + h * 0.6f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.75f, cy - h * 0.6f);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.75f, cy - h * 0.25f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.15f, cy - h * 0.75f);
                    NanoVG.nvgStroke(vg);
                }
                case SPARKLES -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy - h * 0.85f);
                    NanoVG.nvgLineTo(vg, cx, cy + h * 0.85f);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.85f, cy);
                    NanoVG.nvgLineTo(vg, cx + h * 0.85f, cy);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.48f, cy - h * 0.48f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.48f, cy + h * 0.48f);
                    NanoVG.nvgMoveTo(vg, cx + h * 0.48f, cy - h * 0.48f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.48f, cy + h * 0.48f);
                    NanoVG.nvgStroke(vg);
                }
                case CLOCK -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.38f);
                    NanoVG.nvgMoveTo(vg, cx, cy - size * 0.22f);
                    NanoVG.nvgLineTo(vg, cx, cy);
                    NanoVG.nvgLineTo(vg, cx + size * 0.18f, cy + size * 0.08f);
                    NanoVG.nvgStroke(vg);
                }
                case SHIELD -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy - h * 0.85f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.72f, cy - h * 0.55f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.62f, cy + h * 0.2f);
                    NanoVG.nvgQuadTo(vg, cx, cy + h * 0.9f, cx, cy + h * 0.9f);
                    NanoVG.nvgQuadTo(vg, cx, cy + h * 0.9f, cx - h * 0.62f, cy + h * 0.2f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.72f, cy - h * 0.55f);
                    NanoVG.nvgClosePath(vg);
                    NanoVG.nvgStroke(vg);
                }
                case RING -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.34f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.18f);
                    NanoVG.nvgStroke(vg);
                }
                case ARROW -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy - h * 0.82f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.68f, cy + h * 0.68f);
                    NanoVG.nvgLineTo(vg, cx, cy + h * 0.34f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.68f, cy + h * 0.68f);
                    NanoVG.nvgClosePath(vg);
                    NanoVG.nvgFill(vg);
                }
                case USER -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy - size * 0.14f, size * 0.18f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx, cy + size * 0.38f, size * 0.30f, (float) Math.PI, (float) (Math.PI * 2.0), NanoVG.NVG_CW);
                    NanoVG.nvgStroke(vg);
                }
                case RADAR -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.38f);
                    NanoVG.nvgMoveTo(vg, cx, cy);
                    NanoVG.nvgLineTo(vg, cx + size * 0.26f, cy - size * 0.24f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.10f);
                    NanoVG.nvgFill(vg);
                }
                case POTION -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - size * 0.12f, cy - h * 0.82f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.12f, cy - h * 0.82f);
                    NanoVG.nvgMoveTo(vg, cx - size * 0.08f, cy - h * 0.82f);
                    NanoVG.nvgLineTo(vg, cx - size * 0.08f, cy - size * 0.12f);
                    NanoVG.nvgLineTo(vg, cx - size * 0.30f, cy + size * 0.26f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.30f, cy + size * 0.26f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.08f, cy - size * 0.12f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.08f, cy - h * 0.82f);
                    NanoVG.nvgStroke(vg);
                }
                case HEART -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy + size * 0.36f);
                    NanoVG.nvgBezierTo(vg, cx - size * 0.44f, cy + size * 0.04f, cx - size * 0.36f, cy - size * 0.34f, cx, cy - size * 0.12f);
                    NanoVG.nvgBezierTo(vg, cx + size * 0.36f, cy - size * 0.34f, cx + size * 0.44f, cy + size * 0.04f, cx, cy + size * 0.36f);
                    NanoVG.nvgStroke(vg);
                }
                case WORLD -> {
                    float r = size * 0.38f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, r);
                    NanoVG.nvgMoveTo(vg, cx - r, cy);
                    NanoVG.nvgLineTo(vg, cx + r, cy);
                    NanoVG.nvgEllipse(vg, cx, cy, r * 0.46f, r);
                    NanoVG.nvgStroke(vg);
                }
                case PLAYER -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy - size * 0.20f, size * 0.16f);
                    NanoVG.nvgMoveTo(vg, cx - size * 0.30f, cy + size * 0.34f);
                    NanoVG.nvgQuadTo(vg, cx, cy + size * 0.02f, cx + size * 0.30f, cy + size * 0.34f);
                    NanoVG.nvgStroke(vg);
                }
                case UTILITY -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.68f, cy + h * 0.68f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.22f, cy - h * 0.22f);
                    NanoVG.nvgArc(vg, cx + h * 0.42f, cy - h * 0.42f, size * 0.20f,
                            (float) (Math.PI * 0.25), (float) (Math.PI * 1.75), NanoVG.NVG_CW);
                    NanoVG.nvgStroke(vg);
                }
                case WAYPOINT -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy + h * 0.85f);
                    NanoVG.nvgQuadTo(vg, cx - h * 0.72f, cy + h * 0.10f, cx - h * 0.62f, cy - h * 0.25f);
                    NanoVG.nvgArc(vg, cx, cy - h * 0.25f, h * 0.62f, (float) Math.PI, 0f, NanoVG.NVG_CW);
                    NanoVG.nvgQuadTo(vg, cx + h * 0.72f, cy + h * 0.10f, cx, cy + h * 0.85f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy - h * 0.25f, size * 0.11f);
                    NanoVG.nvgFill(vg);
                }
                case CHAT -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.82f, cy - h * 0.68f, size * 0.82f, size * 0.62f, 2.6f);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.40f, cy + h * 0.56f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.65f, cy + h * 0.85f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.10f, cy + h * 0.56f);
                    NanoVG.nvgStroke(vg);
                }
                case CAMERA -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.84f, cy - h * 0.48f, size * 0.84f, size * 0.62f, 2.2f);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.35f, cy - h * 0.48f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.20f, cy - h * 0.76f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.20f, cy - h * 0.76f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.35f, cy - h * 0.48f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy + h * 0.12f, size * 0.16f);
                    NanoVG.nvgStroke(vg);
                }
                case HAND -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.55f, cy + h * 0.68f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.68f, cy - h * 0.68f);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.18f, cy - h * 0.18f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.32f, cy + h * 0.32f);
                    NanoVG.nvgStroke(vg);
                }
                case SOUND -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.72f, cy - h * 0.25f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.32f, cy - h * 0.25f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.08f, cy - h * 0.62f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.08f, cy + h * 0.62f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.32f, cy + h * 0.25f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.72f, cy + h * 0.25f);
                    NanoVG.nvgClosePath(vg);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx + h * 0.18f, cy, size * 0.22f, (float) (-Math.PI * 0.35), (float) (Math.PI * 0.35), NanoVG.NVG_CW);
                    NanoVG.nvgStroke(vg);
                }
                case STAR, STAR_FILLED -> {
                    float ro = size * 0.42f;
                    float ri = size * 0.18f;
                    NanoVG.nvgBeginPath(vg);
                    for (int i = 0; i < 10; i++) {
                        double a = -Math.PI * 0.5 + i * (Math.PI / 5.0);
                        float rr = (i % 2 == 0) ? ro : ri;
                        float px = cx + (float) Math.cos(a) * rr;
                        float py = cy + (float) Math.sin(a) * rr;
                        if (i == 0) NanoVG.nvgMoveTo(vg, px, py);
                        else NanoVG.nvgLineTo(vg, px, py);
                    }
                    NanoVG.nvgClosePath(vg);
                    if (icon == IconType.STAR_FILLED) NanoVG.nvgFill(vg);
                    else NanoVG.nvgStroke(vg);
                }
                case GEAR -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.17f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    for (int i = 0; i < 6; i++) {
                        double a = i * (Math.PI / 3.0);
                        NanoVG.nvgMoveTo(vg, cx + (float) Math.cos(a) * size * 0.26f, cy + (float) Math.sin(a) * size * 0.26f);
                        NanoVG.nvgLineTo(vg, cx + (float) Math.cos(a) * size * 0.42f, cy + (float) Math.sin(a) * size * 0.42f);
                    }
                    NanoVG.nvgStroke(vg);
                }
                case COPY -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.45f, cy - h * 0.45f, size * 0.62f, size * 0.68f, 1.8f);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.72f, cy + h * 0.25f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.72f, cy - h * 0.72f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.25f, cy - h * 0.72f);
                    NanoVG.nvgStroke(vg);
                }
                case TRASH -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.70f, cy - h * 0.45f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.70f, cy - h * 0.45f);
                    NanoVG.nvgRoundedRect(vg, cx - h * 0.50f, cy - h * 0.45f, size * 0.50f, size * 0.66f, 1.4f);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.24f, cy - h * 0.72f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.24f, cy - h * 0.72f);
                    NanoVG.nvgStroke(vg);
                }
                case PLUS -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.65f, cy);
                    NanoVG.nvgLineTo(vg, cx + h * 0.65f, cy);
                    NanoVG.nvgMoveTo(vg, cx, cy - h * 0.65f);
                    NanoVG.nvgLineTo(vg, cx, cy + h * 0.65f);
                    NanoVG.nvgStroke(vg);
                }
                case CHECK -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.65f, cy + h * 0.04f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.14f, cy + h * 0.55f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.70f, cy - h * 0.50f);
                    NanoVG.nvgStroke(vg);
                }
                case RESET -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx, cy, size * 0.34f, (float) (-Math.PI * 0.8), (float) (Math.PI * 0.75), NanoVG.NVG_CW);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.75f, cy - h * 0.42f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.42f, cy - h * 0.42f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.42f, cy - h * 0.75f);
                    NanoVG.nvgStroke(vg);
                }
                case FIRE, TNT -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx, cy - h * 0.82f);
                    NanoVG.nvgQuadTo(vg, cx + h * 0.75f, cy, cx + h * 0.45f, cy + h * 0.68f);
                    NanoVG.nvgQuadTo(vg, cx, cy + h * 0.90f, cx - h * 0.45f, cy + h * 0.68f);
                    NanoVG.nvgQuadTo(vg, cx - h * 0.75f, cy, cx, cy - h * 0.82f);
                    NanoVG.nvgStroke(vg);
                }
                case FOOD -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.34f);
                    NanoVG.nvgMoveTo(vg, cx, cy - size * 0.34f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.16f, cy - size * 0.50f);
                    NanoVG.nvgStroke(vg);
                }
                case FOLDER -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - h * 0.82f, cy - h * 0.55f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.18f, cy - h * 0.55f);
                    NanoVG.nvgLineTo(vg, cx, cy - h * 0.32f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.82f, cy - h * 0.32f);
                    NanoVG.nvgLineTo(vg, cx + h * 0.82f, cy + h * 0.65f);
                    NanoVG.nvgLineTo(vg, cx - h * 0.82f, cy + h * 0.65f);
                    NanoVG.nvgClosePath(vg);
                    NanoVG.nvgStroke(vg);
                }
                case THEME -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx, cy, size * 0.36f, (float) (-Math.PI * 0.25), (float) (Math.PI * 1.15), NanoVG.NVG_CW);
                    NanoVG.nvgQuadTo(vg, cx - size * 0.05f, cy - size * 0.05f, cx + size * 0.25f, cy - size * 0.25f);
                    NanoVG.nvgStroke(vg);
                }
                case MUSIC -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - size * 0.10f, cy + size * 0.26f);
                    NanoVG.nvgLineTo(vg, cx - size * 0.10f, cy - size * 0.28f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.30f, cy - size * 0.38f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.30f, cy + size * 0.16f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx - size * 0.20f, cy + size * 0.26f, size * 0.12f);
                    NanoVG.nvgCircle(vg, cx + size * 0.20f, cy + size * 0.16f, size * 0.12f);
                    NanoVG.nvgFill(vg);
                }
                case COMMAND -> {
                    float d = size * 0.20f;
                    float r = size * 0.13f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgRect(vg, cx - d, cy - d, d * 2f, d * 2f);
                    NanoVG.nvgCircle(vg, cx - d - r * 0.7f, cy - d - r * 0.7f, r);
                    NanoVG.nvgCircle(vg, cx + d + r * 0.7f, cy - d - r * 0.7f, r);
                    NanoVG.nvgCircle(vg, cx - d - r * 0.7f, cy + d + r * 0.7f, r);
                    NanoVG.nvgCircle(vg, cx + d + r * 0.7f, cy + d + r * 0.7f, r);
                    NanoVG.nvgStroke(vg);
                }
                case BELL -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx, cy - size * 0.08f, size * 0.25f, (float) Math.PI, 0f, NanoVG.NVG_CW);
                    NanoVG.nvgLineTo(vg, cx + size * 0.32f, cy + size * 0.22f);
                    NanoVG.nvgLineTo(vg, cx - size * 0.32f, cy + size * 0.22f);
                    NanoVG.nvgClosePath(vg);
                    NanoVG.nvgMoveTo(vg, cx - size * 0.09f, cy + size * 0.36f);
                    NanoVG.nvgLineTo(vg, cx + size * 0.09f, cy + size * 0.36f);
                    NanoVG.nvgStroke(vg);
                }
                case INFO -> {
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy, size * 0.38f);
                    NanoVG.nvgMoveTo(vg, cx, cy - size * 0.04f);
                    NanoVG.nvgLineTo(vg, cx, cy + size * 0.22f);
                    NanoVG.nvgStroke(vg);
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgCircle(vg, cx, cy - size * 0.18f, size * 0.06f);
                    NanoVG.nvgFill(vg);
                }
                case GRID -> {
                    float g = size * 0.36f;
                    float m = size * 0.12f;
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgMoveTo(vg, cx - m, cy - g);
                    NanoVG.nvgLineTo(vg, cx - m, cy + g);
                    NanoVG.nvgMoveTo(vg, cx + m, cy - g);
                    NanoVG.nvgLineTo(vg, cx + m, cy + g);
                    NanoVG.nvgMoveTo(vg, cx - g, cy - m);
                    NanoVG.nvgLineTo(vg, cx + g, cy - m);
                    NanoVG.nvgMoveTo(vg, cx - g, cy + m);
                    NanoVG.nvgLineTo(vg, cx + g, cy + m);
                    NanoVG.nvgStroke(vg);
                }
                default -> {
                }
            }
            NanoVG.nvgRestore(vg);
        }
    }

    public static void pushScissor(long vg, float x, float y, float w, float h) {
        NanoVG.nvgSave(vg);
        NanoVG.nvgIntersectScissor(vg, x, y, Math.max(0f, w), Math.max(0f, h));
    }

    public static void popScissor(long vg) {
        NanoVG.nvgRestore(vg);
    }

    public static boolean isHovered(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
