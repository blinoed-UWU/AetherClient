package dev.aetherclient.client.gui;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.impl.BlockOverlayModule;
import dev.aetherclient.client.module.impl.ChinaHatModule;
import dev.aetherclient.client.module.impl.CrosshairModule;
import dev.aetherclient.client.module.impl.CustomBossbarModule;
import dev.aetherclient.client.module.impl.CustomHotbarModule;
import dev.aetherclient.client.module.impl.CustomScoreboardModule;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.impl.TargetHudModule;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.module.setting.Setting;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dedicated module settings sub-view featuring:
 * <ul>
 *   <li>Live NanoVG Preview Banner for Crosshair, TargetHUD, CustomHotbar, Watermark (HudModule), and BlockOverlay</li>
 *   <li>Collapsible Setting Groups via {@link Render2D#drawSectionHeader}</li>
 *   <li>Modified-from-default glowing dot + Right-Click single-setting reset on every row</li>
 *   <li>350ms hover tooltips with setting descriptions + localized {@link ModeSetting#getDisplayValue()}</li>
 *   <li>Strict scissor clipping on labels and viewport-clamped hitboxes</li>
 * </ul>
 */
final class ModuleSettingsView {
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final float SECTION_HEADER_H = 22f;
    private static final float ROW_GAP = 6f;

    private final GuiContext ctx;
    private final Set<String> collapsedGroups = new HashSet<>();
    private final Map<String, Float> groupExpandAnim = new HashMap<>();
    private boolean previewCollapsed = false;

    private record SettingGroup(String stableKey, String displayTitle, List<Setting<?>> settings) {
    }

    private final List<Setting<?>> ungroupedScratch = new ArrayList<>(12);
    private final List<SettingGroup> groupsScratch = new ArrayList<>(8);

    ModuleSettingsView(GuiContext ctx) {
        this.ctx = ctx;
    }

    void render(
            NanoVgEngine engine,
            AetherPalette palette,
            Module m,
            float x, float y, float w, float h,
            float screenW, float screenH,
            float dt
    ) {
        if (m == null) {
            return;
        }
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        // 1. Breadcrumb Top Header (30px)
        float topH = 30f;
        float backW = 64f;
        boolean backHov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, x, y, backW, topH);
        Render2D.drawRoundedRect(vg, x, y, backW, topH, 7f,
                backHov ? AetherPalette.withAlpha(palette.primary, 42) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
        Render2D.drawTextBold(vg, "← " + I18n.tr("Назад", "Back"), x + backW * 0.5f, y + topH * 0.5f, 9.2f,
                backHov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        ctx.addClick(x, y, backW, topH, () -> ctx.closeModuleSettings(mc));

        // Right controls: Reset All + Live Module Toggle
        float rightEdge = x + w - 4f;
        if (m != ctx.moduleManager.clickGui) {
            m.stepToggleAnim(ctx.frameId, dt, 14f);
            float swW = 28f;
            float swH = 15f;
            float swX = rightEdge - swW;
            float swY = y + (topH - swH) * 0.5f;
            ctx.drawPillSwitch(vg, swX, swY, swW, swH, m.toggleAnim, palette);
            ctx.addClick(swX - 4f, y, swW + 8f, topH, () -> {
                m.toggle();
                ctx.saveConfig();
                ctx.playToggle(mc, m.isEnabled());
            });
            rightEdge = swX - 8f;
        }

        int modCount = m.getModifiedSettingsCount();
        float resetW = modCount > 0 ? 78f : 64f;
        float resetX = rightEdge - resetW;
        boolean resetHov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, resetX, y + 2f, resetW, topH - 4f);
        Render2D.drawRoundedRect(vg, resetX, y + 2f, resetW, topH - 4f, 6f,
                resetHov ? AetherPalette.withAlpha(0xFFF59E0B, 46)
                        : (modCount > 0 ? AetherPalette.withAlpha(0xFFF59E0B, 22) : (palette.darkMode ? 0x12FFFFFF : 0x10000000)));
        String resetLabel = modCount > 0
                ? I18n.tr("Сброс (", "Reset (") + modCount + ")"
                : I18n.tr("Сброс", "Reset");
        Render2D.pushScissor(vg, resetX + 3f, y + 2f, resetW - 6f, topH - 4f);
        Render2D.drawTextBold(vg, resetLabel, resetX + resetW * 0.5f, y + topH * 0.5f, 8.6f,
                resetHov || modCount > 0 ? 0xFFF59E0B : palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
        ctx.addClick(resetX, y + 2f, resetW, topH - 4f, () -> {
            m.resetSettings();
            ctx.colorPicker.syncFromCurrentValue();
            ctx.saveConfig();
            ctx.playClick(mc);
            ToastManager.get().push(m.getName(), I18n.tr("Настройки сброшены", "Settings reset"), 0xFFF59E0B, 2.0f);
        });
        rightEdge = resetX - 8f;

        // Module icon + title (scissor-clipped so it never collides with Reset)
        float titleX = x + backW + 10f;
        Render2D.drawIcon(vg, GuiContext.iconForModule(m), titleX + 7f, y + topH * 0.5f, 11.5f, palette.primary);
        float titleMaxW = Math.max(40f, rightEdge - (titleX + 20f));
        Render2D.pushScissor(vg, titleX + 19f, y, titleMaxW, topH);
        Render2D.drawTextBold(vg, m.getName(), titleX + 20f, y + topH * 0.5f, 11.2f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        // 2. Module description line (scissor-clipped + tooltip if overflowing)
        float descY = y + topH + 4f;
        float descH = 14f;
        String modDesc = m.getDescription();
        Render2D.pushScissor(vg, x + 2f, descY, w - 8f, descH);
        Render2D.drawText(vg, modDesc, x + 2f, descY + descH * 0.5f, 8.7f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
        if (ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, x, descY, w - 8f, descH)
                && Render2D.measureText(vg, modDesc, 8.7f) > w - 12f) {
            ctx.requestTooltip("moddesc:" + m.getId(), m.getName(), modDesc, ctx.mouseX, ctx.mouseY);
        }

        float cursorY = descY + descH + 4f;

        // 3. Pinned Live NanoVG Preview Banner for Key Visual Modules
        if (hasLivePreview(m)) {
            float bannerH = previewCollapsed ? 22f : 66f;
            renderLivePreviewBanner(engine, palette, mc, m, x, cursorY, w - 6f, bannerH, screenW, screenH);
            cursorY += bannerH + 6f;
        }

        float listY = cursorY;
        float listH = Math.max(40f, (y + h) - listY);
        float rowW = w - 6f;

        // 4. Organize visible settings into ungrouped + ordered named groups
        buildSettingGroups(m);

        // Expand target group & compute scroll jump if Command Palette focused a specific setting
        if (ctx.hitsEnabled && ctx.pendingFocusSettingId != null) {
            applyPendingSettingFocus(m, listH);
        }

        float totalH = computeTotalContentHeight();
        float activeScroll = 0f;
        if (ctx.hitsEnabled) {
            ctx.maxScroll = Math.max(0f, totalH - listH);
            ctx.targetScroll = GuiContext.clamp(ctx.targetScroll, 0f, ctx.maxScroll);
            activeScroll = ctx.currentScroll;
        }

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);

        float curY = listY - activeScroll;

        // Render ungrouped settings first (e.g. Keybind)
        for (Setting<?> s : ungroupedScratch) {
            float rh = settingRowHeight(s);
            if (curY + rh >= listY - 4f && curY <= listY + listH + 4f) {
                renderSettingRow(engine, palette, m, s, x, curY, rowW, rh, listY, listY + listH, dt);
            }
            curY += rh + ROW_GAP;
        }

        // Render collapsible setting groups
        for (SettingGroup grp : groupsScratch) {
            boolean collapsed = collapsedGroups.contains(grp.stableKey);
            float prevAnim = groupExpandAnim.getOrDefault(grp.stableKey, collapsed ? 0f : 1f);
            float nextAnim = prevAnim + (((collapsed ? 0f : 1f) - prevAnim) * Math.min(1f, dt * 16f));
            groupExpandAnim.put(grp.stableKey, nextAnim);

            curY += 2f;
            if (curY + SECTION_HEADER_H >= listY - 4f && curY <= listY + listH + 4f) {
                boolean hdrHov = ctx.hitsEnabled
                        && ctx.isHoveredClipped(x, curY, rowW, SECTION_HEADER_H, listY, listY + listH);
                String headerLabel = grp.displayTitle + " (" + grp.settings.size() + ")";
                Render2D.drawSectionHeader(vg, headerLabel, x + 2f, curY, rowW - 4f, SECTION_HEADER_H,
                        palette, true, 1f - nextAnim, hdrHov);
                final String gKey = grp.stableKey;
                ctx.addClippedClick(x, curY, rowW, SECTION_HEADER_H, listY, listY + listH, () -> {
                    if (collapsedGroups.contains(gKey)) {
                        collapsedGroups.remove(gKey);
                    } else {
                        collapsedGroups.add(gKey);
                    }
                    ctx.playClick(mc);
                });
            }
            curY += SECTION_HEADER_H + 4f;

            if (!collapsed) {
                for (Setting<?> s : grp.settings) {
                    float rh = settingRowHeight(s);
                    if (curY + rh >= listY - 4f && curY <= listY + listH + 4f) {
                        renderSettingRow(engine, palette, m, s, x, curY, rowW, rh, listY, listY + listH, dt);
                    }
                    curY += rh + ROW_GAP;
                }
            }
        }

        Render2D.popScissor(vg);
        if (ctx.hitsEnabled) {
            ctx.drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
        }
    }

    private void buildSettingGroups(Module m) {
        ungroupedScratch.clear();
        groupsScratch.clear();
        Map<String, SettingGroup> byDisplayTitle = new LinkedHashMap<>();

        for (Setting<?> s : m.getSettings()) {
            if (!s.isVisible()) {
                continue;
            }
            if (!s.hasGroup()) {
                ungroupedScratch.add(s);
                continue;
            }
            String title = s.getGroup();
            SettingGroup grp = byDisplayTitle.get(title);
            if (grp == null) {
                // Stable key anchored on module ID + canonical group key so RU <-> EN toggle & visibleIf flips preserve collapse state
                String stableKey = m.getId() + "::grp::" + s.getGroupKey();
                grp = new SettingGroup(stableKey, title, new ArrayList<>(8));
                byDisplayTitle.put(title, grp);
                groupsScratch.add(grp);
            }
            grp.settings.add(s);
        }
    }

    private float computeTotalContentHeight() {
        float totalH = 4f;
        for (Setting<?> s : ungroupedScratch) {
            totalH += settingRowHeight(s) + ROW_GAP;
        }
        for (SettingGroup grp : groupsScratch) {
            totalH += 2f + SECTION_HEADER_H + 4f;
            if (!collapsedGroups.contains(grp.stableKey)) {
                for (Setting<?> s : grp.settings) {
                    totalH += settingRowHeight(s) + ROW_GAP;
                }
            }
        }
        return totalH;
    }

    private void applyPendingSettingFocus(Module m, float listH) {
        String targetId = ctx.pendingFocusSettingId;
        ctx.pendingFocusSettingId = null;
        if (targetId == null || targetId.isEmpty()) {
            return;
        }

        // First expand the group containing targetId if collapsed
        for (SettingGroup grp : groupsScratch) {
            for (Setting<?> s : grp.settings) {
                if (targetId.equals(s.getId())) {
                    collapsedGroups.remove(grp.stableKey);
                    groupExpandAnim.put(grp.stableKey, 1f);
                    break;
                }
            }
        }

        float totalH = computeTotalContentHeight();
        ctx.maxScroll = Math.max(0f, totalH - listH);

        float yCursor = 0f;
        for (Setting<?> s : ungroupedScratch) {
            if (targetId.equals(s.getId())) {
                ctx.targetScroll = GuiContext.clamp(yCursor - listH * 0.28f, 0f, ctx.maxScroll);
                ctx.currentScroll = ctx.targetScroll;
                return;
            }
            yCursor += settingRowHeight(s) + ROW_GAP;
        }
        for (SettingGroup grp : groupsScratch) {
            yCursor += 2f + SECTION_HEADER_H + 4f;
            if (!collapsedGroups.contains(grp.stableKey)) {
                for (Setting<?> s : grp.settings) {
                    if (targetId.equals(s.getId())) {
                        ctx.targetScroll = GuiContext.clamp(yCursor - listH * 0.28f, 0f, ctx.maxScroll);
                        ctx.currentScroll = ctx.targetScroll;
                        return;
                    }
                    yCursor += settingRowHeight(s) + ROW_GAP;
                }
            }
        }
    }

    private float settingRowHeight(Setting<?> s) {
        if (s instanceof ColorSetting cs && ctx.colorPicker.isExpanded(cs)) {
            return 172f;
        }
        return 34f;
    }

    private void renderSettingRow(
            NanoVgEngine engine,
            AetherPalette palette,
            Module module,
            Setting<?> s,
            float x, float y, float w, float h,
            float clipTop, float clipBottom,
            float dt
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        float headerH = 34f;

        boolean rowHov = ctx.hitsEnabled && ctx.isHoveredClipped(x, y, w, h, clipTop, clipBottom);
        boolean headerHov = ctx.hitsEnabled && ctx.isHoveredClipped(x, y, w, headerH, clipTop, clipBottom);
        int bg = rowHov
                ? (palette.darkMode ? 0x17FFFFFF : 0xA2FFFFFF)
                : (palette.darkMode ? 0x0EFFFFFF : 0x74FFFFFF);
        Render2D.drawRoundedRect(vg, x, y, w, h, 8f, bg);

        boolean highlighted = s.getId().equals(ctx.highlightedSettingId) && ctx.highlightFlashSec > 0f;
        int outlineCol = highlighted
                ? AetherPalette.withAlpha(palette.primary, Math.round(GuiContext.clamp(ctx.highlightFlashSec, 0f, 1f) * 235f))
                : palette.outline;
        Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, w - 0.8f, h - 0.8f, 7.6f,
                highlighted ? 1.4f : 0.8f, outlineCol);

        boolean modified = s.isModified();
        if (modified) {
            Render2D.drawModifiedDot(vg, x + 7.5f, y + headerH * 0.5f, 2.15f, palette.primary);
        }
        float labelX = modified ? x + 15.5f : x + 12f;
        float controlLeftX = x + w - 12f;

        if (s instanceof BooleanSetting bs) {
            bs.animProgress += ((bs.isEnabled() ? 1f : 0f) - bs.animProgress) * Math.min(1f, dt * 14f);
            float swW = 28f;
            float swH = 15f;
            float swX = x + w - 12f - swW;
            float swY = y + (headerH - swH) * 0.5f;
            controlLeftX = swX - 8f;
            ctx.drawPillSwitch(vg, swX, swY, swW, swH, bs.animProgress, palette);
            ctx.addClippedClick(x, y, w, headerH, clipTop, clipBottom, () -> {
                bs.toggle();
                ctx.saveConfig();
                ctx.playToggle(mc, bs.isEnabled());
            });
        } else if (s instanceof NumberSetting ns) {
            String valStr = ns.formatted();
            float valW = Render2D.measureTextBold(vg, valStr, 8.8f) + 12f;
            float valX = x + w - 10f - valW;
            Render2D.drawRoundedRect(vg, valX, y + 8f, valW, 18f, 5f,
                    palette.darkMode ? 0x14FFFFFF : 0x12000000);
            Render2D.drawTextBold(vg, valStr, valX + valW * 0.5f, y + headerH * 0.5f, 8.8f,
                    palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            float trackW = Math.min(152f, Math.max(90f, w * 0.32f));
            float trackX = valX - 10f - trackW;
            float trackY = y + headerH * 0.5f - 2f;
            controlLeftX = trackX - 10f;

            float ratio = (float) ((ns.getValue() - ns.getMin()) / Math.max(1e-6, ns.getMax() - ns.getMin()));
            ratio = GuiContext.clamp(ratio, 0f, 1f);
            if (ns.visualRatio < 0f) {
                ns.visualRatio = ratio;
            } else {
                ns.visualRatio += (ratio - ns.visualRatio) * Math.min(1f, dt * 18f);
            }

            Render2D.drawRoundedRect(vg, trackX, trackY, trackW, 4f, 2f,
                    palette.darkMode ? 0x26FFFFFF : 0x24000000);
            Render2D.drawRoundedRect(vg, trackX, trackY, Math.max(4f, trackW * ns.visualRatio), 4f, 2f, palette.primary);
            float knobX = trackX + trackW * ns.visualRatio;
            Render2D.drawCircle(vg, knobX, trackY + 2f, 5.5f, 0xFFFFFFFF);
            Render2D.drawCircleOutline(vg, knobX, trackY + 2f, 5.5f, 1.4f, palette.primary);

            ctx.addClippedSlider(ns, trackX - 8f, y, trackW + 16f, headerH, trackX, trackW, clipTop, clipBottom);
        } else if (s instanceof ModeSetting ms) {
            String displayVal = ms.getDisplayValue();
            float maxChipW = Math.max(76f, w * 0.44f);
            float chipW = Math.min(maxChipW, Math.max(74f, Render2D.measureTextBold(vg, displayVal, 8.8f) + 22f));
            float chipX = x + w - 10f - chipW;
            float chipY = y + 7f;
            controlLeftX = chipX - 8f;

            boolean chipHov = headerHov && Render2D.isHovered(ctx.mouseX, ctx.mouseY, chipX, chipY, chipW, 20f);
            Render2D.drawGlassChip(vg, displayVal, chipX, chipY, chipW, 20f, 6f, chipHov, chipHov ? 1f : 0f, palette);

            ctx.addClippedClick(x, y, w, headerH, clipTop, clipBottom, () -> {
                long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
                boolean shift = win != 0L && (GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                        || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
                ms.cycle(shift ? -1 : 1);
                ctx.saveConfig();
                ctx.playClick(mc);
            });
        } else if (s instanceof KeybindSetting ks) {
            boolean listening = ctx.listeningKeybind == ks;
            String label = listening ? I18n.tr("Нажмите клавишу...", "Press a key...") : ks.getKeyLabel();
            float pillW = Math.max(54f, Render2D.measureTextBold(vg, label, 8.8f) + 18f);
            float pillX = x + w - 10f - pillW;
            float pillY = y + 7f;
            controlLeftX = pillX - 8f;

            Render2D.drawRoundedRect(vg, pillX, pillY, pillW, 20f, 6f,
                    listening ? palette.primary : (palette.darkMode ? 0x16FFFFFF : 0x14000000));
            Render2D.drawTextBold(vg, label, pillX + pillW * 0.5f, y + headerH * 0.5f, 8.8f,
                    listening ? palette.onPrimary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            ctx.addClippedClick(x, y, w, headerH, clipTop, clipBottom, () -> {
                ctx.listeningKeybind = listening ? null : ks;
                ctx.playClick(mc);
            });
        } else if (s instanceof ColorSetting cs) {
            int argb = cs.getValue();
            String hex = String.format(Locale.ROOT, "#%06X", argb & 0x00FFFFFF);
            float swatchSize = 18f;
            float swatchX = x + w - 12f - swatchSize;
            float swatchY = y + (headerH - swatchSize) * 0.5f;
            float hexW = Render2D.measureText(vg, hex, 8.6f);
            controlLeftX = swatchX - hexW - 14f;

            Render2D.drawRoundedRect(vg, swatchX, swatchY, swatchSize, swatchSize, 5f, argb);
            Render2D.drawRoundedOutline(vg, swatchX, swatchY, swatchSize, swatchSize, 5f, 1.0f,
                    palette.darkMode ? 0x55FFFFFF : 0x44000000);
            Render2D.drawText(vg, hex, swatchX - 8f, y + headerH * 0.5f, 8.6f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            ctx.addClippedClick(x, y, w, headerH, clipTop, clipBottom, () -> {
                ctx.colorPicker.toggle(cs);
                ctx.playClick(mc);
            });

            if (ctx.colorPicker.isExpanded(cs)) {
                ctx.colorPicker.renderInline(engine, palette, cs, x + 12f, y + headerH + 4f, w - 24f, clipTop, clipBottom);
            }
        }

        // Scissor-clipped setting label so long labels never overlap right-side controls
        float labelMaxW = Math.max(36f, controlLeftX - labelX);
        String sName = s.getName();
        Render2D.pushScissor(vg, labelX, y, labelMaxW, headerH);
        Render2D.drawText(vg, sName, labelX, y + headerH * 0.5f, 9.5f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        // Universal RMB single-setting reset across ALL 5 setting types
        ctx.addClippedRightClick(x, y, w, headerH, clipTop, clipBottom, () -> ctx.resetSettingWithFeedback(mc, s));

        // 350ms delayed hover tooltip for settings with descriptions, modified state, or clipped names
        if (headerHov) {
            boolean labelClipped = Render2D.measureText(vg, sName, 9.5f) > labelMaxW - 2f;
            if (s.hasDesc() || modified || labelClipped) {
                StringBuilder body = new StringBuilder();
                if (s.hasDesc()) {
                    body.append(s.getDesc());
                }
                if (modified) {
                    if (body.length() > 0) {
                        body.append('\n');
                    }
                    body.append(I18n.tr("Изменено · ПКМ для сброса", "Modified · RMB to reset"));
                } else if (body.length() == 0 && labelClipped) {
                    body.append(I18n.tr("ПКМ: сбросить по умолчанию", "RMB: reset to default"));
                }
                ctx.requestTooltip("set:" + module.getId() + ":" + s.getId(), sName, body.toString(),
                        ctx.mouseX, ctx.mouseY);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Live NanoVG Preview Banner (Crosshair, TargetHUD, Hotbar, Watermark, BlockOverlay)
    // -------------------------------------------------------------------------

    private static boolean hasLivePreview(Module m) {
        return m instanceof CrosshairModule
                || m instanceof TargetHudModule
                || m instanceof CustomHotbarModule
                || m instanceof HudModule
                || m instanceof BlockOverlayModule
                || m instanceof CustomBossbarModule
                || m instanceof ChinaHatModule
                || m instanceof CustomScoreboardModule;
    }

    private void renderLivePreviewBanner(
            NanoVgEngine engine,
            AetherPalette palette,
            MinecraftClient mc,
            Module m,
            float x, float y, float w, float h,
            float screenW, float screenH
    ) {
        long vg = engine.handle();
        Render2D.drawFrostedGlassCard(engine, x, y, w, h, 9f, screenW, screenH, palette, 0.25f, 0f, 0f, 0f);

        // Subtle dark stage backdrop inside preview card so HUD/Crosshair glows read crisply in Light Mode too
        if (!previewCollapsed) {
            Render2D.drawRoundedRect(vg, x + 3f, y + 3f, w - 6f, h - 6f, 7f,
                    palette.darkMode ? 0x38080A10 : 0x240F172A);
        }

        // Top-left LIVE PREVIEW pill + collapse button
        String badge = I18n.tr("ПРЕВЬЮ", "LIVE PREVIEW");
        float badgeW = Render2D.measureTextBold(vg, badge, 7.4f) + 12f;
        Render2D.drawRoundedRect(vg, x + 7f, y + 5f, badgeW, 12f, 4f,
                AetherPalette.withAlpha(palette.primary, palette.darkMode ? 58 : 42));
        Render2D.drawTextBold(vg, badge, x + 7f + badgeW * 0.5f, y + 11f, 7.4f,
                palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

        float toggleX = x + w - 22f;
        boolean togHov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, toggleX, y + 3f, 18f, 16f);
        Render2D.drawChevron(vg, toggleX + 9f, y + 11f, 9f, previewCollapsed ? 0f : 1f,
                togHov ? palette.primary : palette.onSurfaceVariant);
        ctx.addClick(toggleX, y + 2f, 20f, 18f, () -> {
            previewCollapsed = !previewCollapsed;
            ctx.playClick(mc);
        });

        if (previewCollapsed) {
            return;
        }

        Render2D.pushScissor(vg, x + 4f, y + 4f, w - 8f, h - 8f);
        if (m instanceof CrosshairModule ch) {
            renderCrosshairPreview(vg, palette, ch, x, y, w, h);
        } else if (m instanceof TargetHudModule th) {
            renderTargetHudPreview(engine, palette, mc, th, x, y, w, h);
        } else if (m instanceof CustomHotbarModule hb) {
            renderCustomHotbarPreview(vg, palette, hb, x, y, w, h);
        } else if (m instanceof HudModule hud) {
            renderWatermarkPreview(engine, palette, mc, hud, x, y, w, h);
        } else if (m instanceof BlockOverlayModule bo) {
            renderBlockOverlayPreview(vg, palette, bo, x, y, w, h);
        } else if (m instanceof CustomBossbarModule bb) {
            renderBossbarPreview(vg, palette, bb, x, y, w, h);
        } else if (m instanceof ChinaHatModule ch) {
            renderChinaHatPreview(vg, palette, ch, x, y, w, h);
        } else if (m instanceof CustomScoreboardModule sb) {
            renderScoreboardPreview(vg, palette, sb, x, y, w, h);
        }
        Render2D.popScissor(vg);
    }

    private void renderCrosshairPreview(long vg, AetherPalette palette, CrosshairModule ch, float x, float y, float w, float h) {
        float cx = x + w * 0.5f;
        float cy = y + h * 0.54f;

        // Subtle tactical reticle grid behind crosshair
        int gridCol = palette.darkMode ? 0x16FFFFFF : 0x18000000;
        Render2D.drawLine(vg, cx - 54f, cy, cx + 54f, cy, 0.6f, gridCol);
        Render2D.drawLine(vg, cx, cy - 22f, cx, cy + 22f, 0.6f, gridCol);
        Render2D.drawCircleOutline(vg, cx, cy, 18f, 0.7f, gridCol);

        int col = palette.resolvePalette(ch.palette.getValue(), ch.color.getValue(), ctx.timeSec, ch.rainbowSpeed.asFloat());
        float thick = ch.thickness.asFloat();
        float len = ch.size.asFloat();
        float breathe = ch.dynamicSpread.isEnabled() ? (float) (Math.sin(ctx.timeSec * 2.6f) * 1.4f + 1.4f) : 0f;
        float gap = ch.gap.asFloat() + breathe;
        boolean out = ch.outline.isEnabled();
        float outW = ch.outlineWidth.asFloat();

        if (ch.cooldownArc.isEnabled()) {
            float prog = (ctx.timeSec * 0.45f) % 1.0f;
            Render2D.drawRadialProgressRing(vg, cx, cy, gap + len + 4f, 1.4f, prog, 0x26FFFFFF,
                    AetherPalette.withAlpha(col, 175));
        }

        String st = ch.style.getValue();
        switch (st) {
            case "Точка" -> {
                float dr = Math.max(1.5f, ch.dotRadius.asFloat() + 0.8f);
                if (out) {
                    Render2D.drawCircle(vg, cx, cy, dr + outW, 0xCC000000);
                }
                Render2D.drawCircle(vg, cx, cy, dr, col);
            }
            case "Кольцо" -> {
                float rr = gap + len * 0.7f;
                if (out) {
                    Render2D.drawCircleOutline(vg, cx, cy, rr, thick + outW * 2f, 0xCC000000);
                }
                Render2D.drawCircleOutline(vg, cx, cy, rr, thick, col);
            }
            case "Шеврон" -> {
                drawOutlinedLine(vg, cx - len, cy + len * 0.75f, cx, cy - gap * 0.3f, thick, out, outW, col);
                drawOutlinedLine(vg, cx + len, cy + len * 0.75f, cx, cy - gap * 0.3f, thick, out, outW, col);
            }
            case "Треугольник" -> {
                float r = gap + len * 0.75f;
                float x1 = cx;
                float y1 = cy - r;
                float x2 = cx + r * 0.866f;
                float y2 = cy + r * 0.5f;
                float x3 = cx - r * 0.866f;
                float y3 = cy + r * 0.5f;
                drawOutlinedLine(vg, x1, y1, x2, y2, thick, out, outW, col);
                drawOutlinedLine(vg, x2, y2, x3, y3, thick, out, outW, col);
                drawOutlinedLine(vg, x3, y3, x1, y1, thick, out, outW, col);
            }
            case "T-образный" -> {
                drawOutlinedLine(vg, cx - gap - len, cy, cx - gap, cy, thick, out, outW, col);
                drawOutlinedLine(vg, cx + gap, cy, cx + gap + len, cy, thick, out, outW, col);
                drawOutlinedLine(vg, cx, cy + gap, cx, cy + gap + len, thick, out, outW, col);
            }
            case "Окружность с перекрестием" -> {
                float rr = gap + len * 0.65f;
                if (out) {
                    Render2D.drawCircleOutline(vg, cx, cy, rr, Math.max(1f, thick * 0.8f) + outW * 1.5f, 0xAA000000);
                }
                Render2D.drawCircleOutline(vg, cx, cy, rr, Math.max(1f, thick * 0.8f), AetherPalette.withAlpha(col, 195));
                drawCrossArms(vg, cx, cy, gap, len, thick, out, outW, col);
            }
            default -> drawCrossArms(vg, cx, cy, gap, len, thick, out, outW, col);
        }

        if (ch.centerDot.isEnabled() && !"Точка".equals(st)) {
            float dr = ch.dotRadius.asFloat();
            if (out) {
                Render2D.drawCircle(vg, cx, cy, dr + outW, 0xCC000000);
            }
            Render2D.drawCircle(vg, cx, cy, dr, col);
        }
    }

    private static void drawCrossArms(
            long vg, float cx, float cy, float gap, float len, float thick, boolean out, float outW, int col
    ) {
        drawOutlinedLine(vg, cx - gap - len, cy, cx - gap, cy, thick, out, outW, col);
        drawOutlinedLine(vg, cx + gap, cy, cx + gap + len, cy, thick, out, outW, col);
        drawOutlinedLine(vg, cx, cy - gap - len, cx, cy - gap, thick, out, outW, col);
        drawOutlinedLine(vg, cx, cy + gap, cx, cy + gap + len, thick, out, outW, col);
    }

    private static void drawOutlinedLine(
            long vg, float x1, float y1, float x2, float y2, float thick, boolean out, float outW, int col
    ) {
        if (out) {
            Render2D.drawLine(vg, x1, y1, x2, y2, thick + outW * 2f, 0xCC000000);
        }
        Render2D.drawLine(vg, x1, y1, x2, y2, thick, col);
    }

    private void renderTargetHudPreview(
            NanoVgEngine engine, AetherPalette palette, MinecraftClient mc, TargetHudModule th,
            float x, float y, float w, float h
    ) {
        long vg = engine.handle();
        float hpRatio = 0.72f + 0.22f * (float) Math.sin(ctx.timeSec * 1.7f);
        float hpVal = hpRatio * 20f;
        String style = th.cardStyle.getValue();

        if ("Круг".equals(style)) {
            float r = 19f;
            float cx = x + w * 0.5f;
            float cy = y + h * 0.53f;
            Render2D.drawCircle(vg, cx, cy, r + 4f, palette.darkMode ? 0xB0141620 : 0xE6FFFFFF);
            Render2D.drawRadialProgressRing(vg, cx, cy, r, 3.2f, hpRatio,
                    palette.darkMode ? 0x28FFFFFF : 0x24000000, palette.primary, true);
            Render2D.drawTextBold(vg, String.format(Locale.ROOT, "%.1f", hpVal), cx, cy, 8.8f,
                    palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            return;
        }

        float cw = "Компакт".equals(style) ? 144f : 178f;
        float ch = "Компакт".equals(style) ? 34f : 42f;
        float cx = x + (w - cw) * 0.5f;
        float cy = y + (h - ch) * 0.5f + 3f;
        float rad = "Киберспорт".equals(style) ? 4f : 9f;

        Render2D.drawRoundedRect(vg, cx, cy, cw, ch, rad, palette.darkMode ? 0xCC141722 : 0xEAFFFFFF);
        Render2D.drawRoundedOutline(vg, cx, cy, cw, ch, rad, 0.9f,
                "Целестиал".equals(style) ? AetherPalette.withAlpha(palette.primary, 180) : palette.outline);

        float headS = ch - 12f;
        engine.textures().drawPlayerHead(engine, mc, mc != null ? mc.player : null,
                cx + 6f, cy + 6f, headS, 6f, 0f, palette, "AetherTarget");

        float bx = cx + headS + 13f;
        float bw = cw - (headS + 20f);
        Render2D.drawTextBold(vg, "AetherTarget", bx, cy + 12f, 8.8f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        String meta = String.format(Locale.ROOT, "%.1f HP", hpVal) + (th.showDistance.isEnabled() ? " · 2.8m" : "");
        Render2D.drawText(vg, meta, cx + cw - 7f, cy + 12f, 7.6f,
                palette.primary, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        // Bar style preview
        float barY = cy + ch - (th.showArmor.isEnabled() ? 15f : 12f);
        float barH = 5.5f;
        Render2D.drawRoundedRect(vg, bx, barY, bw, barH, 2.75f, palette.darkMode ? 0x26FFFFFF : 0x22000000);
        float fillW = Math.max(4f, bw * hpRatio);
        switch (th.barStyle.getValue()) {
            case "Сегменты" -> {
                int segs = 8;
                float gap = 1.8f;
                float sw = (bw - gap * (segs - 1)) / segs;
                int lit = Math.max(1, Math.round(hpRatio * segs));
                for (int i = 0; i < lit; i++) {
                    Render2D.drawRoundedRect(vg, bx + i * (sw + gap), barY, sw, barH, 1.8f,
                            AetherPalette.lerpArgb(palette.primary, palette.tertiary, i / (float) segs));
                }
            }
            case "Сплошной", "Акцент" -> Render2D.drawRoundedRect(vg, bx, barY, fillW, barH, 2.75f, palette.primary);
            case "Волна" -> {
                float pulse = 0.5f + 0.5f * (float) Math.sin(ctx.timeSec * 4.5f);
                Render2D.drawRoundedGradient(vg, bx, barY, fillW, barH, 2.75f,
                        AetherPalette.lerpArgb(palette.primary, palette.tertiary, pulse),
                        AetherPalette.lerpArgb(palette.tertiary, palette.primary, pulse), false);
            }
            default -> Render2D.drawRoundedGradient(vg, bx, barY, fillW, barH, 2.75f,
                    palette.primary, palette.tertiary, false);
        }

        if (th.showAbsorption.isEnabled()) {
            Render2D.drawRoundedRect(vg, bx, barY, bw * 0.22f, 2.0f, 1.0f, 0xFFFBBF24);
        }
        if (th.showArmor.isEnabled()) {
            for (int i = 0; i < 4; i++) {
                Render2D.drawRoundedRect(vg, bx + i * 11f, barY + 7.5f, 8.5f, 2.5f, 1.2f,
                        AetherPalette.withAlpha(0xFF38BDF8, 210));
            }
        }
    }

    private void renderCustomHotbarPreview(long vg, AetherPalette palette, CustomHotbarModule hb, float x, float y, float w, float h) {
        int slots = 9;
        float slotS = 20f;
        float pad = 3f;
        float barW = slots * slotS + pad * 2f;
        float barH = slotS + pad * 2f;
        float offW = hb.leftHandOffhand.isEnabled() ? (slotS + pad * 2f + 6f) : 0f;
        float startX = x + (w - (barW + offW)) * 0.5f + offW;
        float barY = y + (h - barH) * 0.5f + 4f;
        float rad = Math.min(12f, hb.cornerRadius.asFloat() * 0.75f);
        int accent = palette.resolvePalette(hb.palette.getValue(), hb.accentColor.getValue(), ctx.timeSec, 1.2f);
        int bgAlpha = Math.round(hb.opacity.asFloat() * 235f);
        int barBg = AetherPalette.withAlpha(palette.darkMode ? 0xFF12151F : 0xFFFFFFFF, bgAlpha);

        if (hb.leftHandOffhand.isEnabled()) {
            float ox = startX - offW;
            Render2D.drawRoundedRect(vg, ox, barY, slotS + pad * 2f, barH, rad, barBg);
            Render2D.drawRoundedOutline(vg, ox, barY, slotS + pad * 2f, barH, rad, 0.8f, palette.outline);
            Render2D.drawCircle(vg, ox + pad + slotS * 0.5f, barY + barH * 0.5f, 4.5f, 0xFFFBBF24);
        }

        Render2D.drawRoundedRect(vg, startX, barY, barW, barH, rad, barBg);
        Render2D.drawRoundedOutline(vg, startX, barY, barW, barH, rad,
                "Неон".equals(hb.style.getValue()) ? 1.2f : 0.8f,
                "Неон".equals(hb.style.getValue()) ? AetherPalette.withAlpha(accent, 195) : palette.outline);

        float rawSlot = (ctx.timeSec * 0.85f) % slots;
        float activeIdx = hb.smoothSlide.isEnabled() ? rawSlot : (float) Math.floor(rawSlot);
        float selX = startX + pad + activeIdx * slotS;

        switch (hb.highlightStyle.getValue()) {
            case "Подчёркивание" -> Render2D.drawRoundedRect(vg, selX + 2f, barY + barH - 3.2f, slotS - 4f, 2.4f, 1.2f, accent);
            case "Рамка" -> Render2D.drawRoundedOutline(vg, selX + 1f, barY + pad, slotS - 2f, slotS, 5f, 1.4f, accent);
            case "Свечение" -> Render2D.drawGlowBox(vg, selX + 1.5f, barY + pad + 0.5f, slotS - 3f, slotS - 1f, 5f, 1.1f, accent);
            default -> {
                Render2D.drawRoundedRect(vg, selX + 1f, barY + pad, slotS - 2f, slotS, 5.5f,
                        AetherPalette.withAlpha(accent, 64));
                Render2D.drawRoundedOutline(vg, selX + 1f, barY + pad, slotS - 2f, slotS, 5.5f, 1.0f,
                        AetherPalette.withAlpha(accent, 190));
            }
        }

        for (int i = 0; i < slots; i++) {
            float sx = startX + pad + i * slotS;
            if (hb.showSlotNumbers.isEnabled()) {
                Render2D.drawText(vg, String.valueOf(i + 1), sx + 3.5f, barY + pad + 4.5f, 6.6f,
                        palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }

    private void renderWatermarkPreview(
            NanoVgEngine engine, AetherPalette palette, MinecraftClient mc, HudModule hud,
            float x, float y, float w, float h
    ) {
        long vg = engine.handle();
        StringBuilder sb = new StringBuilder("Aether");
        if (hud.watermarkShowFps.isEnabled()) {
            int fps = mc != null ? Math.max(60, mc.getCurrentFps()) : 240;
            sb.append("  ·  ").append(fps).append(" FPS");
        }
        if (hud.watermarkShowPing.isEnabled()) {
            sb.append("  ·  24 ms");
        }
        if (hud.watermarkShowServer.isEnabled()) {
            sb.append("  ·  play.aether.gg");
        }
        if (hud.watermarkShowClock.isEnabled()) {
            sb.append("  ·  ").append(LocalTime.now().format(CLOCK_FMT));
        }
        String text = sb.toString();
        float tw = Render2D.measureTextBold(vg, text, 8.8f) + 32f;
        float ph = 24f;
        float px = x + 14f;
        float py = y + (h - ph) * 0.5f + 4f;
        String style = hud.watermarkStyle.getValue();
        float rad = "Liquid Pill".equals(style) ? 12f : ("Esports Bar".equals(style) ? 4f : 7f);

        int bg = AetherPalette.withAlpha(palette.darkMode ? 0xFF141824 : 0xFFFFFFFF,
                Math.round(hud.glassOpacity.asFloat() * 240f));
        Render2D.drawRoundedRect(vg, px, py, Math.min(tw, w - 132f), ph, rad, bg);
        if ("Esports Bar".equals(style)) {
            Render2D.drawRoundedRect(vg, px, py, Math.min(tw, w - 132f), 2.2f, 1.1f, palette.primary);
        } else {
            Render2D.drawRoundedOutline(vg, px, py, Math.min(tw, w - 132f), ph, rad, 0.85f, palette.glassBorderStrong);
        }
        Render2D.drawLogo(engine, px + 7f, py + 4.5f, 15f, 4.5f);
        Render2D.pushScissor(vg, px + 26f, py, Math.max(20f, Math.min(tw, w - 132f) - 32f), ph);
        Render2D.drawTextBold(vg, text, px + 26f, py + ph * 0.5f, 8.8f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        // Quick-open HUD Editor action button on the right of the banner
        float btnW = 98f;
        float btnH = 22f;
        float btnX = x + w - btnW - 10f;
        float btnY = py + 1f;
        ctx.drawActionButton(vg, palette, btnX, btnY, btnW, btnH,
                I18n.tr("Редактор HUD →", "HUD Editor →"), true, false);
        ctx.addClick(btnX, btnY, btnW, btnH, () -> ctx.switchTopTab(mc, GuiContext.TAB_HUD));
    }

    private void renderBlockOverlayPreview(long vg, AetherPalette palette, BlockOverlayModule bo, float x, float y, float w, float h) {
        float cx = x + w * 0.44f;
        float cy = y + h * 0.55f;
        float rx = 24f;
        float ry = 11f;
        float hz = 18f;

        int col1 = palette.resolvePalette(bo.palette.getValue(), bo.color.getValue(),
                bo.secondaryColor.getValue(), ctx.timeSec, bo.colorSpeed.asFloat());
        int col2 = palette.resolveSecondaryPalette(bo.palette.getValue(), bo.color.getValue(),
                bo.secondaryColor.getValue(), ctx.timeSec, bo.colorSpeed.asFloat());

        // Isometric cube vertices (top diamond + left/right vertical faces)
        float tx = cx;
        float ty = cy - hz;
        float lx = cx - rx;
        float ly = cy - hz + ry;
        float bx = cx;
        float by = cy - hz + ry * 2f;
        float rvx = cx + rx;
        float rvy = cy - hz + ry;

        boolean topOnly = "Нажатая грань".equals(bo.sidesMode.getValue());
        int fillA = bo.fill.isEnabled() ? Math.min(200, Math.round(bo.fillAlpha.asFloat())) : 0;
        if ("Заливка + Рамка".equals(bo.shape.getValue()) && fillA == 0) {
            fillA = 42;
        }

        if (fillA > 0) {
            Render2D.drawFilledPoly4(vg, tx, ty, rvx, rvy, bx, by, lx, ly,
                    AetherPalette.withAlpha(col1, fillA), 0, 0f);
            if (!topOnly) {
                Render2D.drawFilledPoly4(vg, lx, ly, bx, by, bx, by + hz, lx, ly + hz,
                        AetherPalette.withAlpha(col1, Math.round(fillA * 0.72f)), 0, 0f);
                Render2D.drawFilledPoly4(vg, bx, by, rvx, rvy, rvx, rvy + hz, bx, by + hz,
                        AetherPalette.withAlpha(col2, Math.round(fillA * 0.55f)), 0, 0f);
            }
        }

        float stroke = GuiContext.clamp(bo.thickness.asFloat() * 0.75f, 0.8f, 3.2f);
        if (bo.glow.isEnabled() || "Свечение".equals(bo.shape.getValue())) {
            int glowCol = AetherPalette.withAlpha(col1, 68);
            drawIsoEdges(vg, tx, ty, rvx, rvy, bx, by, lx, ly, hz, topOnly, stroke * 2.4f, glowCol);
        }
        drawIsoEdges(vg, tx, ty, rvx, rvy, bx, by, lx, ly, hz, topOnly, stroke, col1);

        if (bo.showBreak.isEnabled()) {
            float prog = (ctx.timeSec * 0.55f) % 1.0f;
            float px = cx + 62f;
            float py = cy;
            switch (bo.breakStyle.getValue()) {
                case "Полоса" -> {
                    Render2D.drawRoundedRect(vg, px - 24f, py - 3f, 48f, 6f, 3f, 0x2EFFFFFF);
                    Render2D.drawRoundedGradient(vg, px - 24f, py - 3f, 48f * prog, 6f, 3f, col1, col2, false);
                }
                case "Всплывающий текст" -> Render2D.drawTextBold(vg, Math.round(prog * 100f) + "%", px, py, 10.5f,
                        col1, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                case "Пульсирующий бокс" -> {
                    float s = 8f + prog * 8f;
                    Render2D.drawGlowBox(vg, px - s, py - s * 0.65f, s * 2f, s * 1.3f, 4f, 1.2f, col1);
                }
                default -> {
                    Render2D.drawRadialProgressRing(vg, px, py, 13f, 2.4f, prog, 0x26FFFFFF, col1, true);
                    Render2D.drawTextBold(vg, Math.round(prog * 100f) + "%", px, py, 7.6f,
                            palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }
    }

    private static void drawIsoEdges(
            long vg,
            float tx, float ty, float rx, float ry, float bx, float by, float lx, float ly,
            float hz, boolean topOnly, float stroke, int col
    ) {
        Render2D.drawLine(vg, tx, ty, rx, ry, stroke, col);
        Render2D.drawLine(vg, rx, ry, bx, by, stroke, col);
        Render2D.drawLine(vg, bx, by, lx, ly, stroke, col);
        Render2D.drawLine(vg, lx, ly, tx, ty, stroke, col);
        if (!topOnly) {
            Render2D.drawLine(vg, lx, ly, lx, ly + hz, stroke, col);
            Render2D.drawLine(vg, bx, by, bx, by + hz, stroke, col);
            Render2D.drawLine(vg, rx, ry, rx, ry + hz, stroke, col);
            Render2D.drawLine(vg, lx, ly + hz, bx, by + hz, stroke, col);
            Render2D.drawLine(vg, bx, by + hz, rx, ry + hz, stroke, col);
        }
    }

    private void renderBossbarPreview(long vg, AetherPalette palette, CustomBossbarModule bb, float x, float y, float w, float h) {
        float prog = 0.62f + 0.28f * (float) Math.sin(ctx.timeSec * 1.15f);
        int col1 = palette.resolvePalette(bb.palette.getValue(), bb.accentColor.getValue(), ctx.timeSec, 1.0f);
        int col2 = palette.resolveSecondaryPalette(bb.palette.getValue(), bb.accentColor.getValue(),
                palette.tertiary, ctx.timeSec, 1.0f);
        String st = bb.style.getValue();
        float bw = "Компактная капсула".equals(st) ? 168f : 232f;
        float bh = "Минимал".equals(st) ? 20f : 30f;
        float bx = x + (w - bw) * 0.5f;
        float by = y + (h - bh) * 0.5f + 4f;
        float rad = "Компактная капсула".equals(st) ? bh * 0.5f : 8f;
        int alpha = Math.round(bb.opacity.asFloat() * 235f);
        Render2D.drawRoundedRect(vg, bx, by, bw, bh, rad,
                AetherPalette.withAlpha(palette.darkMode ? 0xFF121622 : 0xFFFFFFFF, alpha));
        Render2D.drawRoundedOutline(vg, bx, by, bw, bh, rad, 0.85f, AetherPalette.withAlpha(col1, 140));
        if (!"Минимал".equals(st)) {
            Render2D.drawTextBold(vg, "Ender Dragon", bx + 10f, by + 10f, 8.2f,
                    palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            if (bb.showPercent.isEnabled()) {
                Render2D.drawTextBold(vg, Math.round(prog * 100f) + "%", bx + bw - 10f, by + 10f, 7.8f,
                        col1, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
        float barX = bx + 10f;
        float barW = bw - 20f;
        float barH = "Минимал".equals(st) ? 5f : 6f;
        float barY = "Минимал".equals(st) ? by + (bh - barH) * 0.5f : by + bh - 10f;
        Render2D.drawRoundedRect(vg, barX, barY, barW, barH, barH * 0.5f, palette.darkMode ? 0x26FFFFFF : 0x22000000);
        Render2D.drawRoundedGradient(vg, barX, barY, Math.max(6f, barW * prog), barH, barH * 0.5f, col1, col2, false);
    }

    private void renderChinaHatPreview(long vg, AetherPalette palette, ChinaHatModule ch, float x, float y, float w, float h) {
        float cx = x + w * 0.5f;
        float cy = y + h * 0.64f + (ch.bobbing.isEnabled() ? (float) Math.sin(ctx.timeSec * 3.0f) * 2.5f : 0f);
        float rx = 28f * GuiContext.clamp(ch.radius.asFloat(), 0.5f, 1.4f);
        float ry = rx * 0.30f;
        float tipY = cy - 16f - ch.height.asFloat() * 34f;
        int rimCol = ch.rainbow.isEnabled()
                ? palette.resolvePalette("Радуга", ch.color.getValue(), ctx.timeSec, ch.rainbowSpeed.asFloat())
                : ch.color.getValue();
        int tipCol = ch.rainbow.isEnabled()
                ? palette.resolveSecondaryPalette("Радуга", ch.color.getValue(), ch.colorTip.getValue(),
                        ctx.timeSec, ch.rainbowSpeed.asFloat())
                : ch.colorTip.getValue();

        int segs = 18;
        float spin = ctx.timeSec * ch.spinSpeed.asFloat() * 0.9f;
        for (int i = 0; i < segs; i++) {
            double a0 = spin + (i / (double) segs) * Math.PI * 2.0;
            double a1 = spin + ((i + 1) / (double) segs) * Math.PI * 2.0;
            float x0 = cx + (float) Math.cos(a0) * rx;
            float y0 = cy + (float) Math.sin(a0) * ry;
            float x1 = cx + (float) Math.cos(a1) * rx;
            float y1 = cy + (float) Math.sin(a1) * ry;
            int mix = AetherPalette.lerpArgb(rimCol, tipCol, (i % 2 == 0) ? 0.35f : 0.72f);
            Render2D.drawFilledPoly4(vg, cx, tipY, x0, y0, x1, y1, cx, tipY,
                    AetherPalette.withAlpha(mix, 95), 0, 0f);
            Render2D.drawLine(vg, x0, y0, x1, y1, ch.glow.isEnabled() ? 2.1f : 1.2f,
                    AetherPalette.withAlpha(rimCol, ch.glow.isEnabled() ? 215 : 175));
        }
        Render2D.drawCircle(vg, cx, tipY, 2.2f, tipCol);
    }

    private void renderScoreboardPreview(long vg, AetherPalette palette, CustomScoreboardModule sb, float x, float y, float w, float h) {
        float cw = 136f;
        float ch = 50f;
        float cx = x + (w - cw) * 0.5f;
        float cy = y + (h - ch) * 0.5f + 4f;
        float rad = sb.roundedCorners.isEnabled() ? Math.min(12f, sb.cornerRadius.asFloat()) : 0f;
        int accent = palette.resolvePalette(sb.palette.getValue(), sb.color.getValue(), ctx.timeSec, sb.colorSpeed.asFloat());
        int bgA = Math.round(sb.opacity.asFloat() * 235f);
        Render2D.drawRoundedRect(vg, cx, cy, cw, ch, rad,
                AetherPalette.withAlpha(palette.darkMode ? 0xFF101420 : 0xFFFFFFFF, bgA));
        if (sb.accentBar.isEnabled()) {
            Render2D.drawRoundedRect(vg, cx + 6f, cy, cw - 12f, 2f, 1f, accent);
        }
        Render2D.drawRoundedOutline(vg, cx, cy, cw, ch, rad, 0.8f, palette.glassBorder);
        int textCol = sb.textColor.getValue();
        float curY = cy + 12f;
        if (sb.showTitle.isEnabled()) {
            Render2D.drawTextBold(vg, "AETHER SMP", cx + cw * 0.5f, curY, 8.0f,
                    accent, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            curY += 13f;
        }
        String ipLine = sb.hideServerIp.isEnabled() ? "••••••.••" : "play.aether.gg";
        Render2D.drawText(vg, "Kills: 14", cx + 9f, curY, 7.6f, textCol, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        if (!sb.hideNumbers.isEnabled()) {
            Render2D.drawText(vg, "2", cx + cw - 9f, curY, 7.4f, sb.redScores.isEnabled() ? 0xFFFB7185 : textCol,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        }
        curY += 12f;
        Render2D.drawText(vg, ipLine, cx + 9f, curY, 7.4f, AetherPalette.withAlpha(textCol, 190),
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        if (!sb.hideNumbers.isEnabled()) {
            Render2D.drawText(vg, "1", cx + cw - 9f, curY, 7.4f, sb.redScores.isEnabled() ? 0xFFFB7185 : textCol,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        }
    }
}
