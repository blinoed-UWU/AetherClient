package dev.aetherclient.client.gui;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.ClickGuiModule;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.Render2D.IconType;
import dev.aetherclient.client.theme.AetherPalette;
import dev.aetherclient.client.theme.AetherPalette.GlassMaterial;
import dev.aetherclient.client.theme.AetherPalette.ThemePreset;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

/**
 * Theme Gallery &amp; Surface Studio tab featuring:
 * <ul>
 *   <li>6 Signature Theme Preset cards ({@link AetherPalette.ThemePreset}) with dual-tone swatch rings</li>
 *   <li>3 Glass Material selectors ({@link AetherPalette.GlassMaterial}: Liquid Glass, Frosted Matte, OLED Dark)</li>
 *   <li>Dark / Light mode toggle, Launcher Theme Sync switch, and RU / EN language quick-chip</li>
 *   <li>Custom Accent Seed HSB + HEX picker and live glass surface sliders</li>
 * </ul>
 */
final class ThemeTab {
    private final GuiContext ctx;
    private final float[] presetHover = new float[ThemePreset.values().length];
    private final float[] materialHover = new float[GlassMaterial.values().length];

    ThemeTab(GuiContext ctx) {
        this.ctx = ctx;
    }

    void render(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH,
            float dt
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        ClickGuiModule cg = ctx.moduleManager.clickGui;
        boolean ru = !I18n.isEn();

        // 1. Top Quick Bar: Sync Launcher Theme | Dark / Light | Language (RU / EN)
        float barH = 26f;
        float gap = 6f;
        float chipW = (w - gap * 2f) / 3f;

        boolean syncOn = cg.syncTheme.isEnabled();
        boolean syncHov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, x, y, chipW, barH);
        Render2D.drawGlassChip(vg,
                I18n.tr("Синхр. с лаунчером: ", "Launcher Sync: ") + (syncOn ? "ON" : "OFF"),
                IconType.CLIENT, x, y, chipW, barH, 7f, syncOn, syncHov ? 1f : 0f, palette);
        ctx.addClick(x, y, chipW, barH, () -> {
            cg.syncTheme.toggle();
            ctx.saveConfig();
            ctx.playToggle(mc, cg.syncTheme.isEnabled());
        });

        float darkX = x + chipW + gap;
        boolean darkOn = palette.darkMode;
        boolean darkHov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, darkX, y, chipW, barH);
        Render2D.drawGlassChip(vg,
                darkOn ? I18n.tr("Режим: Тёмная тема", "Mode: Dark Theme")
                        : I18n.tr("Режим: Светлая тема", "Mode: Light Theme"),
                IconType.THEME, darkX, y, chipW, barH, 7f, true, darkHov ? 1f : 0f, palette);
        ctx.addClick(darkX, y, chipW, barH, () -> {
            boolean nextDark = !palette.darkMode;
            cg.syncTheme.setValue(false);
            cg.darkMode.setValue(nextDark);
            ctx.saveConfig();
            ctx.playToggle(mc, nextDark);
        });

        float langX = darkX + chipW + gap;
        boolean langHov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, langX, y, chipW, barH);
        Render2D.drawGlassChip(vg,
                I18n.tr("Язык интерфейса: RU", "UI Language: EN"),
                IconType.CHAT, langX, y, chipW, barH, 7f, false, langHov ? 1f : 0f, palette);
        ctx.addClick(langX, y, chipW, barH, () -> {
            String next = "EN".equalsIgnoreCase(cg.language.getValue()) ? "RU" : "EN";
            cg.syncTheme.setValue(false);
            cg.language.setValue(next);
            I18n.setLang(next);
            ctx.saveConfig();
            ctx.playClick(mc);
        });

        // 2. Scrollable Body: 6 Theme Presets + 3 Glass Materials + Custom Seed Picker + Surface Sliders
        float listY = y + barH + 8f;
        float listH = Math.max(60f, (y + h) - listY);
        float innerW = w - 6f;

        ColorSetting seedSetting = cg.accentColor;
        boolean seedExpanded = ctx.colorPicker.isExpanded(seedSetting);

        float presetCardH = 50f;
        float matCardH = 44f;
        float seedRowH = seedExpanded ? 172f : 34f;
        float sliderRowH = 32f;
        float totalH = 22f + (presetCardH * 2f + 6f) + 10f
                + 22f + matCardH + 10f
                + 22f + seedRowH + 6f + 4f * (sliderRowH + 6f) + 6f;

        ctx.maxScroll = Math.max(0f, totalH - listH);
        ctx.targetScroll = GuiContext.clamp(ctx.targetScroll, 0f, ctx.maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);
        float curY = listY - ctx.currentScroll;

        // Section A: 6 Signature Theme Presets (3x2 grid)
        Render2D.drawSectionHeader(vg, I18n.tr("Фирменные палитры (6)", "Signature Theme Presets (6)"),
                x, curY, innerW, 20f, palette);
        curY += 22f;

        ThemePreset[] presets = ThemePreset.values();
        int pCols = 3;
        float pGap = 6f;
        float pCardW = (innerW - pGap * (pCols - 1)) / pCols;
        String activePresetVal = cg.themePreset.getValue();

        for (int i = 0; i < presets.length; i++) {
            final ThemePreset preset = presets[i];
            int c = i % pCols;
            int r = i / pCols;
            float cx = x + c * (pCardW + pGap);
            float cy = curY + r * (presetCardH + pGap);

            if (cy + presetCardH >= listY - 4f && cy <= listY + listH + 4f) {
                boolean selected = !syncOn && preset.nameEn.equalsIgnoreCase(activePresetVal);
                boolean hov = ctx.isHoveredClipped(cx, cy, pCardW, presetCardH, listY, listY + listH);
                presetHover[i] += ((hov ? 1f : 0f) - presetHover[i]) * Math.min(1f, dt * 15f);

                Render2D.drawFrostedGlassCard(engine, cx, cy, pCardW, presetCardH, 9f, screenW, screenH,
                        palette, selected ? 1f : 0f, presetHover[i], ctx.mouseX, ctx.mouseY);

                Render2D.drawColorSwatchRing(vg, cx + 21f, cy + presetCardH * 0.5f, 10.5f,
                        preset.seedArgb, preset.secondaryArgb, selected, presetHover[i], palette);

                float tx = cx + 40f;
                Render2D.pushScissor(vg, tx, cy + 4f, Math.max(20f, pCardW - 46f), presetCardH - 8f);
                Render2D.drawTextBold(vg, preset.displayName(ru), tx, cy + 18f, 9.2f,
                        palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                String sub = String.format(Locale.ROOT, "#%06X · %s", preset.seedArgb & 0x00FFFFFF,
                        preset.defaultDarkMode ? I18n.tr("Тёмная", "Dark") : I18n.tr("Светлая", "Light"));
                Render2D.drawText(vg, sub, tx, cy + 33f, 7.9f,
                        selected ? palette.primary : palette.onSurfaceVariant,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);

                ctx.addClippedClick(cx, cy, pCardW, presetCardH, listY, listY + listH, () -> {
                    cg.syncTheme.setValue(false);
                    cg.themePreset.setValue(preset.nameEn);
                    cg.accentColor.setValue(preset.seedArgb);
                    cg.darkMode.setValue(preset.defaultDarkMode);
                    if (ctx.colorPicker.isExpanded(seedSetting)) {
                        ctx.colorPicker.syncFromArgb(preset.seedArgb);
                    }
                    ctx.saveConfig();
                    ctx.playClick(mc);
                });
            }
        }
        curY += presetCardH * 2f + pGap + 10f;

        // Section B: 3 Glass Material Buttons
        Render2D.drawSectionHeader(vg, I18n.tr("Материал стекла", "Glass Surface Material"),
                x, curY, innerW, 20f, palette);
        curY += 22f;

        GlassMaterial[] materials = GlassMaterial.values();
        GlassMaterial activeMat = GlassMaterial.fromNameOrId(cg.glassMaterial.getValue());
        float mCardW = (innerW - pGap * (materials.length - 1)) / materials.length;

        for (int i = 0; i < materials.length; i++) {
            final GlassMaterial mat = materials[i];
            float cx = x + i * (mCardW + pGap);
            float cy = curY;

            if (cy + matCardH >= listY - 4f && cy <= listY + listH + 4f) {
                boolean selected = mat == activeMat;
                boolean hov = ctx.isHoveredClipped(cx, cy, mCardW, matCardH, listY, listY + listH);
                materialHover[i] += ((hov ? 1f : 0f) - materialHover[i]) * Math.min(1f, dt * 15f);

                Render2D.drawFrostedGlassCard(engine, cx, cy, mCardW, matCardH, 9f, screenW, screenH,
                        palette, selected ? 1f : 0f, materialHover[i], ctx.mouseX, ctx.mouseY);

                // Miniature visual material preview tile
                int tileFill = switch (mat) {
                    case OLED_DARK -> 0xEE05060A;
                    case FROSTED_MATTE -> palette.darkMode ? 0xCC1E2230 : 0xE6EDF0F7;
                    default -> AetherPalette.withAlpha(palette.primary, 48);
                };
                Render2D.drawRoundedRect(vg, cx + 10f, cy + 10f, 24f, 24f, 6f, tileFill);
                Render2D.drawRoundedOutline(vg, cx + 10f, cy + 10f, 24f, 24f, 6f, 0.9f,
                        selected ? palette.primary : palette.glassBorder);

                String matDesc = switch (mat) {
                    case LIQUID_GLASS -> I18n.tr("Kawase Blur + блик грани", "Kawase Blur + Specular Rim");
                    case FROSTED_MATTE -> I18n.tr("Матовая плотная дымка", "Dense Satin Diffusion");
                    case OLED_DARK -> I18n.tr("Глубокий чёрный контраст", "Pitch-Black High Contrast");
                    default -> "";
                };
                Render2D.pushScissor(vg, cx + 40f, cy + 4f, Math.max(20f, mCardW - 46f), matCardH - 8f);
                Render2D.drawTextBold(vg, mat.displayName(ru), cx + 41f, cy + 16f, 9.1f,
                        palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawText(vg, matDesc, cx + 41f, cy + 30f, 7.8f,
                        selected ? palette.primary : palette.onSurfaceVariant,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);

                ctx.addClippedClick(cx, cy, mCardW, matCardH, listY, listY + listH, () -> {
                    cg.glassMaterial.setValue(mat.nameEn);
                    ctx.saveConfig();
                    ctx.playClick(mc);
                });
            }
        }
        curY += matCardH + 10f;

        // Section C: Custom Seed Color Picker & Glass Sliders
        Render2D.drawSectionHeader(vg, I18n.tr("Свой акцент и геометрия", "Custom Seed & Surface Tuning"),
                x, curY, innerW, 20f, palette);
        curY += 22f;

        // Custom Seed Color Row
        if (curY + seedRowH >= listY - 4f && curY <= listY + listH + 4f) {
            boolean isCustom = !syncOn && "Custom".equalsIgnoreCase(cg.themePreset.getValue());
            boolean rowHov = ctx.isHoveredClipped(x, curY, innerW, 34f, listY, listY + listH);
            Render2D.drawRoundedRect(vg, x, curY, innerW, seedRowH, 8f,
                    rowHov ? (palette.darkMode ? 0x16FFFFFF : 0x9CFFFFFF) : (palette.darkMode ? 0x0EFFFFFF : 0x72FFFFFF));
            Render2D.drawRoundedOutline(vg, x + 0.4f, curY + 0.4f, innerW - 0.8f, seedRowH - 0.8f, 7.6f, 0.8f,
                    isCustom ? AetherPalette.withAlpha(palette.primary, 155) : palette.outline);

            int argb = palette.seedArgb;
            String hex = String.format(Locale.ROOT, "#%06X", argb & 0x00FFFFFF);
            Render2D.drawText(vg,
                    I18n.tr("Акцентный цвет (Custom Seed)", "Custom Seed Accent Color"),
                    x + 12f, curY + 17f, 9.4f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            float swX = x + innerW - 30f;
            Render2D.drawRoundedRect(vg, swX, curY + 8f, 18f, 18f, 5f, argb | 0xFF000000);
            Render2D.drawRoundedOutline(vg, swX, curY + 8f, 18f, 18f, 5f, 1.0f,
                    palette.darkMode ? 0x55FFFFFF : 0x44000000);
            Render2D.drawText(vg, hex, swX - 8f, curY + 17f, 8.6f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            Runnable activateCustomHook = () -> {
                cg.syncTheme.setValue(false);
                cg.themePreset.setValue("Custom");
            };
            ctx.addClippedClick(x, curY, innerW, 34f, listY, listY + listH, () -> {
                if (ctx.colorPicker.isExpanded(seedSetting)) {
                    ctx.colorPicker.close();
                } else {
                    cg.syncTheme.setValue(false);
                    cg.themePreset.setValue("Custom");
                    ctx.colorPicker.open(seedSetting, activateCustomHook);
                }
                ctx.saveConfig();
                ctx.playClick(mc);
            });
            ctx.addClippedRightClick(x, curY, innerW, 34f, listY, listY + listH,
                    () -> ctx.resetSettingWithFeedback(mc, seedSetting));

            if (seedExpanded) {
                ctx.colorPicker.renderInline(engine, palette, seedSetting,
                        x + 12f, curY + 38f, innerW - 24f, listY, listY + listH);
            }
        }
        curY += seedRowH + 6f;

        // 4 Live Surface Sliders (Blur Radius, Glass Opacity, Corner Radius, Menu Scale)
        NumberSetting[] sliders = {cg.blurRadius, cg.glassOpacity, cg.cornerRadius, cg.guiScale};
        for (NumberSetting ns : sliders) {
            if (curY + sliderRowH >= listY - 4f && curY <= listY + listH + 4f) {
                renderCompactSliderRow(vg, mc, palette, ns, x, curY, innerW, sliderRowH, listY, listY + listH, dt);
            }
            curY += sliderRowH + 6f;
        }

        Render2D.popScissor(vg);
        ctx.drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    private void renderCompactSliderRow(
            long vg, MinecraftClient mc, AetherPalette palette, NumberSetting ns,
            float x, float y, float w, float h, float clipTop, float clipBottom, float dt
    ) {
        boolean hov = ctx.isHoveredClipped(x, y, w, h, clipTop, clipBottom);
        Render2D.drawRoundedRect(vg, x, y, w, h, 8f,
                hov ? (palette.darkMode ? 0x16FFFFFF : 0x9CFFFFFF) : (palette.darkMode ? 0x0EFFFFFF : 0x72FFFFFF));
        Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, w - 0.8f, h - 0.8f, 7.6f, 0.8f, palette.outline);

        if (ns.isModified()) {
            Render2D.drawModifiedDot(vg, x + 7.5f, y + h * 0.5f, 2.1f, palette.primary);
        }
        float labelX = ns.isModified() ? x + 15f : x + 12f;

        String valStr = ns.formatted();
        float valW = Render2D.measureTextBold(vg, valStr, 8.6f) + 12f;
        float valX = x + w - 10f - valW;
        Render2D.drawRoundedRect(vg, valX, y + 7f, valW, 18f, 5f, palette.darkMode ? 0x14FFFFFF : 0x12000000);
        Render2D.drawTextBold(vg, valStr, valX + valW * 0.5f, y + h * 0.5f, 8.6f,
                palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

        float trackW = Math.min(180f, Math.max(100f, w * 0.34f));
        float trackX = valX - 10f - trackW;
        float trackY = y + h * 0.5f - 2f;

        Render2D.pushScissor(vg, labelX, y, Math.max(40f, trackX - labelX - 10f), h);
        Render2D.drawText(vg, ns.getName(), labelX, y + h * 0.5f, 9.3f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        float ratio = GuiContext.clamp(
                (float) ((ns.getValue() - ns.getMin()) / Math.max(1e-6, ns.getMax() - ns.getMin())),
                0f, 1f
        );
        if (ns.visualRatio < 0f) {
            ns.visualRatio = ratio;
        } else {
            ns.visualRatio += (ratio - ns.visualRatio) * Math.min(1f, dt * 18f);
        }

        Render2D.drawRoundedRect(vg, trackX, trackY, trackW, 4f, 2f, palette.darkMode ? 0x26FFFFFF : 0x24000000);
        Render2D.drawRoundedRect(vg, trackX, trackY, Math.max(4f, trackW * ns.visualRatio), 4f, 2f, palette.primary);
        float kx = trackX + trackW * ns.visualRatio;
        Render2D.drawCircle(vg, kx, trackY + 2f, 5.2f, 0xFFFFFFFF);
        Render2D.drawCircleOutline(vg, kx, trackY + 2f, 5.2f, 1.3f, palette.primary);

        ctx.addClippedSlider(ns, trackX - 8f, y, trackW + 16f, h, trackX, trackW, clipTop, clipBottom);
        ctx.addClippedRightClick(x, y, w, h, clipTop, clipBottom, () -> ctx.resetSettingWithFeedback(mc, ns));
    }
}
