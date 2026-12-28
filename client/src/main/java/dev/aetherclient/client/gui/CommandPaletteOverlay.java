package dev.aetherclient.client.gui;

import dev.aetherclient.client.config.ConfigManager.PresetId;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.impl.WaypointsModule;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.module.setting.Setting;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.Render2D.IconType;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Universal {@code Ctrl+K} Command Palette (Spotlight modal) searching across:
 * <ul>
 *   <li>All 77 modules (Enter toggles, Tab/RMB jumps to module settings)</li>
 *   <li>All individual module settings (jumps directly to the setting row with highlight flash)</li>
 *   <li>All 23 HUD widgets (Enter toggles widget, Tab/RMB opens HUD Editor)</li>
 *   <li>Saved config profiles, curated 5 presets, and 3D waypoints</li>
 *   <li>Quick client actions (Toggle Dark/Light, Open HUD Editor, Reset HUD Layout, Toggle Language, Undo Preset)</li>
 * </ul>
 */
final class CommandPaletteOverlay {
    private static final float ROW_H = 34f;
    private static final float ROW_GAP = 4f;
    private static final int MAX_RESULTS = 48;

    private record PaletteEntry(
            IconType icon,
            String title,
            String subtitle,
            String badge,
            boolean activeState,
            int score,
            Runnable primaryAction,
            Runnable secondaryAction,
            boolean keepOpenOnShift
    ) {
    }

    private final GuiContext ctx;
    private final Spring modalSpring = new Spring(320f, 27f);

    private boolean open = false;
    private String query = "";
    private boolean dirty = true;
    private int selectedIndex = 0;

    private float targetScroll = 0f;
    private float currentScroll = 0f;
    private float maxScroll = 0f;
    private float scrollActivity = 0f;

    private float modalX;
    private float modalY;
    private float modalW;
    private float modalH;
    private float listY;
    private float listH;
    private float clearBtnX;

    private final List<PaletteEntry> entries = new ArrayList<>(64);

    CommandPaletteOverlay(GuiContext ctx) {
        this.ctx = ctx;
    }

    boolean isOpen() {
        return open;
    }

    boolean isVisibleOrAnimating() {
        return open || modalSpring.getPos() > 0.015f;
    }

    void open(MinecraftClient mc) {
        open = true;
        ctx.hudEditMode = false;
        ctx.contextModule = null;
        ctx.focusedInput = GuiContext.FOCUS_NONE;
        ctx.listeningKeybind = null;
        ctx.resetTooltip();
        query = "";
        selectedIndex = 0;
        targetScroll = 0f;
        currentScroll = 0f;
        dirty = true;
        modalSpring.snap(0f);
        modalSpring.setTarget(1f);
        ctx.playClick(mc);
    }

    void close(MinecraftClient mc, boolean playSound) {
        if (!open) {
            return;
        }
        open = false;
        modalSpring.setTarget(0f);
        if (playSound) {
            ctx.playClick(mc);
        }
    }

    void forceClose() {
        open = false;
        query = "";
        modalSpring.snap(0f);
        entries.clear();
    }

    boolean onKey(MinecraftClient mc, int key, int modifiers, int action) {
        if (!open) {
            return false;
        }
        if (action != GLFW.GLFW_PRESS && action != GLFW.GLFW_REPEAT) {
            return true;
        }

        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (!query.isEmpty()) {
                query = "";
                selectedIndex = 0;
                targetScroll = 0f;
                dirty = true;
            } else {
                close(mc, true);
            }
            return true;
        }

        if (ctrl && key == GLFW.GLFW_KEY_V) {
            String clip = GuiContext.readClipboard(mc);
            if (clip != null && !clip.isEmpty()) {
                String clean = clip.replace("\r", "").replace("\n", "");
                if (query.length() < 40) {
                    query = (query + clean).substring(0, Math.min(40, query.length() + clean.length()));
                    selectedIndex = 0;
                    targetScroll = 0f;
                    dirty = true;
                }
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!query.isEmpty()) {
                query = query.substring(0, query.length() - 1);
                selectedIndex = 0;
                targetScroll = 0f;
                dirty = true;
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_DOWN) {
            if (!entries.isEmpty()) {
                selectedIndex = (selectedIndex + 1) % entries.size();
                ensureSelectedVisible();
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_UP) {
            if (!entries.isEmpty()) {
                selectedIndex = (selectedIndex - 1 + entries.size()) % entries.size();
                ensureSelectedVisible();
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_TAB) {
            if (!entries.isEmpty() && selectedIndex >= 0 && selectedIndex < entries.size()) {
                PaletteEntry entry = entries.get(selectedIndex);
                if (entry.secondaryAction != null) {
                    close(mc, false);
                    entry.secondaryAction.run();
                } else if (entry.primaryAction != null) {
                    close(mc, false);
                    entry.primaryAction.run();
                }
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (!entries.isEmpty() && selectedIndex >= 0 && selectedIndex < entries.size()) {
                executeEntry(mc, entries.get(selectedIndex), shift, false);
            }
            return true;
        }

        return true;
    }

    boolean onChar(int codepoint, String str) {
        if (!open) {
            return false;
        }
        if (codepoint < 32 || codepoint == 127) {
            return true;
        }
        String text = (str != null && !str.isEmpty()) ? str : new String(Character.toChars(codepoint));
        if (query.length() < 40) {
            query += text;
            selectedIndex = 0;
            targetScroll = 0f;
            dirty = true;
        }
        return true;
    }

    boolean onMousePress(MinecraftClient mc, int button) {
        if (!open) {
            return false;
        }
        if (!Render2D.isHovered(ctx.mouseX, ctx.mouseY, modalX, modalY, modalW, modalH)) {
            close(mc, true);
            return true;
        }

        // Clear query button inside input bar
        if (!query.isEmpty() && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            float clearX = clearBtnX > 0f ? clearBtnX : (modalX + modalW - 60f);
            if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, clearX, modalY + 8f, 20f, 26f)) {
                query = "";
                selectedIndex = 0;
                targetScroll = 0f;
                dirty = true;
                ctx.playClick(mc);
                return true;
            }
        }

        if (ctx.mouseY >= listY && ctx.mouseY <= listY + listH) {
            float relY = (ctx.mouseY - listY) + currentScroll;
            int idx = (int) Math.floor(relY / (ROW_H + ROW_GAP));
            if (idx >= 0 && idx < entries.size()) {
                float rowTop = listY + idx * (ROW_H + ROW_GAP) - currentScroll;
                if (ctx.mouseY >= Math.max(listY, rowTop) && ctx.mouseY <= Math.min(listY + listH, rowTop + ROW_H)) {
                    selectedIndex = idx;
                    long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
                    boolean shift = win != 0L && (GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                            || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
                    executeEntry(mc, entries.get(idx), shift, button == GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                }
            }
        }
        return true;
    }

    boolean onScroll(double vertical) {
        if (!open) {
            return false;
        }
        targetScroll = GuiContext.clamp(targetScroll - (float) vertical * 28f, 0f, maxScroll);
        scrollActivity = 1f;
        return true;
    }

    private void executeEntry(MinecraftClient mc, PaletteEntry entry, boolean shiftHeld, boolean secondary) {
        if (secondary && entry.secondaryAction != null) {
            close(mc, false);
            entry.secondaryAction.run();
            return;
        }
        if (entry.primaryAction != null) {
            boolean keepOpen = shiftHeld && entry.keepOpenOnShift;
            if (!keepOpen) {
                close(mc, false);
            }
            entry.primaryAction.run();
            if (keepOpen) {
                dirty = true;
            }
        }
    }

    private void ensureSelectedVisible() {
        if (listH <= 10f) {
            return;
        }
        float itemTop = selectedIndex * (ROW_H + ROW_GAP);
        float itemBot = itemTop + ROW_H;
        if (itemTop < targetScroll) {
            targetScroll = GuiContext.clamp(itemTop, 0f, maxScroll);
        } else if (itemBot > targetScroll + listH) {
            targetScroll = GuiContext.clamp(itemBot - listH + 4f, 0f, maxScroll);
        }
        scrollActivity = 1f;
    }

    void render(NanoVgEngine engine, AetherPalette palette, float screenW, float screenH, float dt) {
        modalSpring.setTarget(open ? 1f : 0f);
        modalSpring.update(dt);
        float prog = GuiContext.clamp(modalSpring.getPos(), 0f, 1.05f);
        if (!open && prog <= 0.015f) {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (dirty) {
            rebuildEntries(mc, palette);
            dirty = false;
        }

        long vg = engine.handle();
        float alpha = GuiContext.clamp(prog, 0f, 1f);

        currentScroll += (targetScroll - currentScroll) * Math.min(1f, dt * 18f);
        if (Math.abs(targetScroll - currentScroll) < 0.25f) {
            currentScroll = targetScroll;
        }
        scrollActivity = Math.max(0f, scrollActivity - dt * 1.4f);

        // Backdrop scrim over ClickGUI
        Render2D.drawRoundedRect(vg, 0f, 0f, screenW, screenH, 0f,
                Math.round(alpha * (palette.darkMode ? 115f : 64f)) << 24);

        modalW = Math.min(476f, Math.max(340f, screenW - 36f));
        float searchHeaderH = 42f;
        float footerH = 24f;
        int shownRows = Math.max(1, Math.min(7, entries.size()));
        float desiredListH = entries.isEmpty() ? 58f : shownRows * (ROW_H + ROW_GAP) + 4f;
        listH = Math.min(desiredListH, Math.max(84f, screenH - 130f));
        modalH = searchHeaderH + listH + footerH + 10f;
        modalX = Math.round((screenW - modalW) * 0.5f);
        modalY = Math.round(Math.max(18f, (screenH - modalH) * 0.42f));
        listY = modalY + searchHeaderH + 4f;

        float totalContentH = Math.max(0f, entries.size() * (ROW_H + ROW_GAP));
        maxScroll = Math.max(0f, totalContentH - listH);
        targetScroll = GuiContext.clamp(targetScroll, 0f, maxScroll);

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, alpha);
        float scale = 0.95f + 0.05f * prog;
        NanoVG.nvgTranslate(vg, modalX + modalW * 0.5f, modalY + modalH * 0.5f - (1f - alpha) * 10f);
        NanoVG.nvgScale(vg, scale, scale);
        NanoVG.nvgTranslate(vg, -(modalX + modalW * 0.5f), -(modalY + modalH * 0.5f));

        Render2D.drawLiquidGlassPanel(engine, modalX, modalY, modalW, modalH, 12f, screenW, screenH,
                palette, 0.93f, ctx.mouseX, ctx.mouseY, 0.42f, true);

        // Search input header
        Render2D.drawIcon(vg, IconType.COMMAND, modalX + 20f, modalY + searchHeaderH * 0.5f, 12.5f, palette.primary);

        String escTag = "ESC";
        float escW = Render2D.measureTextBold(vg, escTag, 7.6f) + 12f;
        float escX = modalX + modalW - escW - 12f;
        Render2D.drawRoundedRect(vg, escX, modalY + 12f, escW, 18f, 5f,
                palette.darkMode ? 0x16FFFFFF : 0x14000000);
        Render2D.drawTextBold(vg, escTag, escX + escW * 0.5f, modalY + 21f, 7.6f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

        if (!query.isEmpty()) {
            clearBtnX = escX - 22f;
            Render2D.drawText(vg, "×", clearBtnX + 8f, modalY + 21f, 12f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        } else {
            clearBtnX = 0f;
        }

        float textRightLimit = query.isEmpty() ? (escX - 8f) : (escX - 26f);
        Render2D.pushScissor(vg, modalX + 34f, modalY + 4f, Math.max(40f, textRightLimit - (modalX + 34f)), searchHeaderH - 8f);
        String caret = ((int) (ctx.timeSec * 2.2f) & 1) == 0 ? "|" : "";
        String display = query.isEmpty()
                ? I18n.tr("Поиск модулей, настроек, виджетов HUD, пресетов и действий...",
                "Search 77 modules, settings, HUD widgets, presets, configs & actions...")
                : (query + caret);
        Render2D.drawText(vg, display, modalX + 36f, modalY + searchHeaderH * 0.5f, 10.0f,
                query.isEmpty() ? palette.onSurfaceVariant : palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        Render2D.drawLine(vg, modalX + 10f, modalY + searchHeaderH, modalX + modalW - 10f,
                modalY + searchHeaderH, 0.8f, palette.outline);

        // Results list
        if (entries.isEmpty()) {
            Render2D.drawText(vg,
                    I18n.tr("Ничего не найдено по запросу", "No matching commands, modules, or settings"),
                    modalX + modalW * 0.5f, listY + listH * 0.5f, 9.6f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        } else {
            if (selectedIndex >= entries.size()) {
                selectedIndex = Math.max(0, entries.size() - 1);
            }
            Render2D.pushScissor(vg, modalX + 6f, listY, modalW - 12f, listH);
            float rowW = modalW - 20f;
            float rowX = modalX + 10f;

            for (int i = 0; i < entries.size(); i++) {
                float ry = listY + i * (ROW_H + ROW_GAP) - currentScroll;
                if (ry + ROW_H < listY - 2f || ry > listY + listH + 2f) {
                    continue;
                }
                PaletteEntry e = entries.get(i);
                float clampedTop = Math.max(listY, ry);
                float clampedBot = Math.min(listY + listH, ry + ROW_H);
                boolean hov = open && clampedBot > clampedTop + 0.5f
                        && Render2D.isHovered(ctx.mouseX, ctx.mouseY, rowX, clampedTop, rowW, clampedBot - clampedTop);
                boolean sel = i == selectedIndex;

                int rowFill = sel
                        ? AetherPalette.withAlpha(palette.primary, palette.darkMode ? 48 : 34)
                        : (hov ? (palette.darkMode ? 0x16FFFFFF : 0x8CFFFFFF) : 0x00000000);
                if (rowFill != 0) {
                    Render2D.drawRoundedRect(vg, rowX, ry, rowW, ROW_H, 8f, rowFill);
                }
                if (sel) {
                    Render2D.drawRoundedRect(vg, rowX + 2f, ry + 7f, 2.4f, ROW_H - 14f, 1.2f, palette.primary);
                }

                Render2D.drawRoundedRect(vg, rowX + 8f, ry + 6f, 22f, 22f, 6f,
                        e.activeState ? AetherPalette.withAlpha(palette.primary, 46)
                                : (palette.darkMode ? 0x14FFFFFF : 0x12000000));
                Render2D.drawIcon(vg, e.icon, rowX + 19f, ry + 17f, 10.5f,
                        e.activeState || sel ? palette.primary : palette.onSurfaceVariant);

                float rightLimit = rowX + rowW - 8f;
                if (e.badge != null && !e.badge.isEmpty()) {
                    float bw = Math.min(110f, Render2D.measureTextBold(vg, e.badge, 7.8f) + 12f);
                    float bx = rightLimit - bw;
                    int badgeBg = e.activeState
                            ? AetherPalette.withAlpha(palette.primary, palette.darkMode ? 58 : 42)
                            : (palette.darkMode ? 0x16FFFFFF : 0x14000000);
                    int badgeFg = e.activeState ? palette.primary : palette.onSurfaceVariant;
                    Render2D.drawRoundedRect(vg, bx, ry + 8.5f, bw, 17f, 5f, badgeBg);
                    Render2D.pushScissor(vg, bx + 3f, ry + 8.5f, Math.max(8f, bw - 6f), 17f);
                    Render2D.drawTextBold(vg, e.badge, bx + bw * 0.5f, ry + 17f, 7.8f,
                            badgeFg, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                    Render2D.popScissor(vg);
                    rightLimit = bx - 8f;
                }

                float tx = rowX + 37f;
                float maxTextW = Math.max(40f, rightLimit - tx);
                Render2D.pushScissor(vg, tx, ry + 2f, maxTextW, ROW_H - 4f);
                Render2D.drawTextBold(vg, e.title, tx, ry + 11.5f, 9.4f,
                        palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawText(vg, e.subtitle, tx, ry + 24.5f, 8.0f,
                        palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);
            }
            Render2D.popScissor(vg);
            GuiContext.drawScrollbar(vg, modalX + modalW - 5.5f, listY + 2f, listH - 4f,
                    totalContentH, listH, currentScroll, maxScroll, scrollActivity, palette);
        }

        // Footer keyboard hints
        float footerY = listY + listH + 4f;
        Render2D.drawLine(vg, modalX + 10f, footerY, modalX + modalW - 10f, footerY, 0.7f, palette.outline);
        String hint = I18n.tr(
                "↑↓ Навигация  ·  Enter Выполнить  ·  Tab/ПКМ Настройки  ·  Shift+Enter Не закрывать",
                "↑↓ Navigate  ·  Enter Execute  ·  Tab/RMB Settings  ·  Shift+Enter Keep Open"
        );
        Render2D.pushScissor(vg, modalX + 10f, footerY, modalW - 20f, footerH);
        Render2D.drawText(vg, hint, modalX + modalW * 0.5f, footerY + footerH * 0.5f + 1f, 7.9f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        NanoVG.nvgRestore(vg);
    }

    // -------------------------------------------------------------------------
    // Candidate Indexing & Fuzzy-Prefix Relevance Scoring
    // -------------------------------------------------------------------------

    private void rebuildEntries(MinecraftClient mc, AetherPalette palette) {
        entries.clear();
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<PaletteEntry> candidates = new ArrayList<>(128);

        // 1. Quick Actions
        addQuickAction(candidates, q, IconType.THEME,
                I18n.tr("Переключить Тёмную / Светлую тему", "Toggle Dark / Light Mode"),
                I18n.tr("Быстрое действие · Оформление", "Quick Action · Appearance"),
                palette.darkMode ? "Dark" : "Light",
                "dark light theme тема темная светлая",
                () -> {
                    boolean nextDark = !palette.darkMode;
                    ctx.moduleManager.clickGui.syncTheme.setValue(false);
                    ctx.moduleManager.clickGui.darkMode.setValue(nextDark);
                    ctx.saveConfig();
                    ctx.playToggle(mc, nextDark);
                });

        addQuickAction(candidates, q, IconType.EDIT_HUD,
                I18n.tr("Открыть редактор HUD", "Open HUD Editor"),
                I18n.tr("Быстрое действие · Виджеты и сетка", "Quick Action · Drag, scale & inspect widgets"),
                "HUD",
                "hud editor layout widgets редактор виджеты",
                () -> ctx.switchTopTab(mc, GuiContext.TAB_HUD));

        addQuickAction(candidates, q, IconType.SPARKLES,
                I18n.tr("Открыть галерею тем и материалов", "Open Theme Gallery & Materials"),
                I18n.tr("Быстрое действие · 6 палитр и Liquid Glass", "Quick Action · 6 signature themes & glass shaders"),
                I18n.tr("Темы", "Themes"),
                "theme gallery preset glass oled frosted темы палитра стекло",
                () -> ctx.switchTopTab(mc, GuiContext.TAB_THEME));

        addQuickAction(candidates, q, IconType.RESET,
                I18n.tr("Сбросить позиции всех виджетов HUD", "Reset HUD Layout Positions"),
                I18n.tr("Быстрое действие · Возврат координат HUD по умолчанию", "Quick Action · Restore default widget anchors"),
                I18n.tr("Сброс", "Reset"),
                "reset hud layout positions сброс позиции виджетов",
                () -> {
                    for (HudElement el : ctx.hudElements) {
                        el.resetPosition();
                    }
                    ctx.saveConfig();
                    ctx.playClick(mc);
                    ToastManager.get().push("HUD", I18n.tr("Позиции сброшены", "Layout reset"), palette.primary, 2.0f);
                });

        addQuickAction(candidates, q, IconType.CHAT,
                I18n.tr("Переключить язык интерфейса (RU ↔ EN)", "Toggle Language (RU ↔ EN)"),
                I18n.tr("Быстрое действие · Мгновенная локализация", "Quick Action · Switch interface language"),
                ctx.moduleManager.clickGui.language.getValue(),
                "language lang ru en english russian язык перевод",
                () -> {
                    String next = "EN".equalsIgnoreCase(ctx.moduleManager.clickGui.language.getValue()) ? "RU" : "EN";
                    ctx.moduleManager.clickGui.syncTheme.setValue(false);
                    ctx.moduleManager.clickGui.language.setValue(next);
                    I18n.setLang(next);
                    ctx.saveConfig();
                    ctx.playClick(mc);
                });

        if (ctx.configManager.hasPresetBackup()) {
            addQuickAction(candidates, q, IconType.RESET,
                    I18n.tr("Отменить последний пресет (Undo)", "Undo Last Applied Preset"),
                    I18n.tr("Быстрое действие · Восстановить бэкап до пресета", "Quick Action · Restore pre-preset backup"),
                    "Undo",
                    "undo backup restore preset отменить пресет откат",
                    () -> {
                        if (ctx.configManager.undoLastPreset(ctx.moduleManager, ctx.hudElements)) {
                            ctx.playToggle(mc, true);
                            ToastManager.get().push(I18n.tr("Откат пресета", "Preset Undone"),
                                    I18n.tr("Конфигурация восстановлена", "Configuration restored"), 0xFFF59E0B, 2.0f);
                        }
                    });
        }

        // Curated 5 Presets
        for (PresetId preset : PresetId.values()) {
            String title = I18n.tr("Применить пресет: ", "Apply Preset: ") + preset.getDisplayName();
            int sc = scoreMatch(q, title, preset.getDescription(), "preset пресет " + preset.getId(), 90);
            if (sc > 0) {
                candidates.add(new PaletteEntry(
                        IconType.SPARKLES,
                        title,
                        preset.getDescription(),
                        preset.getModuleCountHint() + I18n.tr(" мод.", " mods"),
                        false,
                        sc,
                        () -> {
                            if (ctx.configManager.applyPreset(preset, ctx.moduleManager, ctx.hudElements)) {
                                ctx.playToggle(mc, true);
                                ToastManager.get().push(I18n.tr("Пресет применён", "Preset Applied"),
                                        preset.getDisplayName(), palette.primary, 2.2f);
                            }
                        },
                        () -> ctx.switchTopTab(mc, GuiContext.TAB_CONFIGS),
                        false
                ));
            }
        }

        // 2. All 77 Modules
        for (Module m : ctx.moduleManager.getModules()) {
            int baseBonus = (m.favorite ? 24 : 0) + (m.isEnabled() ? 8 : 0);
            int sc = scoreMatch(q, m.getName(), m.getDescription(), m.getId() + " " + m.getCategory().getDisplayName(),
                    110 + baseBonus);
            if (sc > 0) {
                boolean on = m.isEnabled();
                candidates.add(new PaletteEntry(
                        GuiContext.iconForModule(m),
                        m.getName(),
                        m.getCategory().getDisplayName() + "  ·  " + m.getDescription(),
                        m == ctx.moduleManager.clickGui ? I18n.tr("Настройки", "Settings") : (on ? "ON" : "OFF"),
                        on,
                        sc,
                        () -> {
                            if (m == ctx.moduleManager.clickGui) {
                                ctx.openModuleSettings(mc, m);
                                return;
                            }
                            m.toggle();
                            ctx.saveConfig();
                            ctx.playToggle(mc, m.isEnabled());
                            if (ctx.moduleManager.notifications.isEnabled()) {
                                ToastManager.get().pushModuleToggle(m, ctx.moduleManager.notifications);
                            }
                        },
                        () -> ctx.openModuleSettings(mc, m),
                        m != ctx.moduleManager.clickGui
                ));
            }
        }

        // 3. All 23 HUD Widgets
        for (HudElement el : ctx.hudElements) {
            int sc = scoreMatch(q, el.getTitle(), "HUD Widget Виджет", el.getId(), q.isEmpty() ? 0 : 98);
            if (sc > 0) {
                boolean active = el.isActive();
                candidates.add(new PaletteEntry(
                        IconType.HUD,
                        I18n.tr("Виджет HUD: ", "HUD Widget: ") + el.getTitle(),
                        I18n.tr("Enter: вкл/выкл · Tab: открыть редактор HUD",
                                "Enter: toggle widget · Tab: open HUD Editor"),
                        active ? "ON" : "OFF",
                        active,
                        sc,
                        () -> {
                            boolean next = !el.isActive();
                            el.setActive(next);
                            ctx.saveConfig();
                            ctx.playToggle(mc, next);
                        },
                        () -> ctx.switchTopTab(mc, GuiContext.TAB_HUD),
                        true
                ));
            }
        }

        // 4. Individual Settings across all 77 modules (searched when typing a query)
        if (!q.isEmpty()) {
            for (Module m : ctx.moduleManager.getModules()) {
                for (Setting<?> s : m.getSettings()) {
                    String sTitle = m.getName() + " › " + s.getName();
                    String sDesc = s.hasDesc() ? s.getDesc()
                            : (s.hasGroup() ? s.getGroup() : I18n.tr("Настройка модуля", "Module setting"));
                    int sc = scoreMatch(q, s.getName(), sTitle + " " + sDesc, s.getId() + " " + m.getId(), 78);
                    if (sc > 0) {
                        candidates.add(new PaletteEntry(
                                IconType.SLIDERS,
                                sTitle,
                                sDesc,
                                formatSettingBadge(s),
                                s.isModified(),
                                sc,
                                () -> ctx.openModuleSettingsFocused(mc, m, s.getId()),
                                () -> ctx.openModuleSettingsFocused(mc, m, s.getId()),
                                false
                        ));
                    }
                }
            }
        }

        // 5. Saved Configs (from cached list — zero disk I/O churn)
        for (String cfg : ctx.configManager.listAvailableConfigs()) {
            boolean isActive = cfg.equals(ctx.configManager.getActiveConfigName());
            int sc = scoreMatch(q, cfg, "Config Profile Конфиг Профиль", "cfg " + cfg, q.isEmpty() ? 0 : 88);
            if (sc > 0) {
                candidates.add(new PaletteEntry(
                        IconType.FOLDER,
                        I18n.tr("Профиль: ", "Profile: ") + cfg,
                        I18n.tr("Загрузить сохранённую конфигурацию", "Load saved configuration profile"),
                        isActive ? I18n.tr("Активен", "Active") : I18n.tr("Загрузить", "Load"),
                        isActive,
                        sc,
                        () -> {
                            if (ctx.configManager.loadNamedConfig(cfg, ctx.moduleManager, ctx.hudElements)) {
                                ctx.playToggle(mc, true);
                                ToastManager.get().push(I18n.tr("Профиль", "Profile"),
                                        I18n.tr("Загружен: ", "Loaded: ") + cfg, palette.primary, 2.0f);
                            }
                        },
                        () -> ctx.switchTopTab(mc, GuiContext.TAB_CONFIGS),
                        false
                ));
            }
        }

        // 6. Saved Waypoints
        for (WaypointsModule.Waypoint wp : ctx.moduleManager.waypoints.getWaypoints()) {
            String coords = String.format(Locale.ROOT, "X:%d Y:%d Z:%d (%s)",
                    Math.round(wp.x), Math.round(wp.y), Math.round(wp.z),
                    wp.dimension.replace("minecraft:", ""));
            int sc = scoreMatch(q, wp.name, coords, "waypoint метка " + wp.worldKey, q.isEmpty() ? 0 : 84);
            if (sc > 0) {
                candidates.add(new PaletteEntry(
                        IconType.WAYPOINT,
                        I18n.tr("Метка: ", "Waypoint: ") + wp.name,
                        coords,
                        wp.visible ? I18n.tr("Видна", "Visible") : I18n.tr("Скрыта", "Hidden"),
                        wp.visible,
                        sc,
                        () -> {
                            wp.visible = !wp.visible;
                            ctx.configManager.saveWaypoints(ctx.moduleManager.waypoints);
                            ctx.switchTopTab(mc, GuiContext.TAB_WAYPOINTS);
                        },
                        () -> ctx.switchTopTab(mc, GuiContext.TAB_WAYPOINTS),
                        false
                ));
            }
        }

        candidates.sort(Comparator.comparingInt(PaletteEntry::score).reversed());
        int limit = Math.min(MAX_RESULTS, candidates.size());
        for (int i = 0; i < limit; i++) {
            entries.add(candidates.get(i));
        }
        if (selectedIndex >= entries.size()) {
            selectedIndex = 0;
        }
    }

    private static void addQuickAction(
            List<PaletteEntry> out,
            String q,
            IconType icon,
            String title,
            String subtitle,
            String badge,
            String keywords,
            Runnable action
    ) {
        int sc = scoreMatch(q, title, subtitle, keywords, 145);
        if (sc > 0) {
            out.add(new PaletteEntry(icon, title, subtitle, badge, false, sc, action, action, false));
        }
    }

    private static int scoreMatch(String queryLower, String primary, String secondary, String keywords, int baseScore) {
        if (queryLower.isEmpty()) {
            return baseScore;
        }
        String p = primary != null ? primary.toLowerCase(Locale.ROOT) : "";
        String s = secondary != null ? secondary.toLowerCase(Locale.ROOT) : "";
        String k = keywords != null ? keywords.toLowerCase(Locale.ROOT) : "";

        if (p.equals(queryLower)) {
            return baseScore + 260;
        }
        if (p.startsWith(queryLower)) {
            return baseScore + 190;
        }
        if (p.contains(" " + queryLower) || p.contains("› " + queryLower)) {
            return baseScore + 145;
        }
        if (p.contains(queryLower)) {
            return baseScore + 110;
        }
        if (k.contains(queryLower)) {
            return baseScore + 65;
        }
        if (s.contains(queryLower)) {
            return baseScore + 35;
        }
        return 0;
    }

    private static String formatSettingBadge(Setting<?> s) {
        if (s instanceof BooleanSetting bs) {
            return bs.isEnabled() ? "ON" : "OFF";
        }
        if (s instanceof NumberSetting ns) {
            return ns.formatted();
        }
        if (s instanceof ModeSetting ms) {
            return ms.getDisplayValue();
        }
        if (s instanceof ColorSetting cs) {
            return String.format(Locale.ROOT, "#%06X", cs.getValue() & 0x00FFFFFF);
        }
        if (s instanceof KeybindSetting ks) {
            return ks.getKeyLabel();
        }
        return "";
    }
}
