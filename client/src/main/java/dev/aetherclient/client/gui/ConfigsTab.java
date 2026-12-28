package dev.aetherclient.client.gui;

import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.config.ConfigManager.PresetId;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.Render2D.IconType;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

import java.util.List;

/**
 * Configs &amp; Presets tab featuring:
 * <ul>
 *   <li>5 curated preset cards ({@link ConfigManager.PresetId}) with module-count tags and descriptions</li>
 *   <li>Automatic pre-preset backup &amp; 1-click Undo Last Preset button</li>
 *   <li>Cached {@link ConfigManager#listAvailableConfigs()} with zero per-frame disk I/O</li>
 *   <li>Quick {@code aether://} clipboard Export / Import and safe Reset All</li>
 *   <li>Scissor-clipped buttons and strictly viewport-clamped profile list hitboxes</li>
 * </ul>
 */
final class ConfigsTab {
    private final GuiContext ctx;
    private final float[] presetHoverAnim = new float[PresetId.values().length];

    ConfigsTab(GuiContext ctx) {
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

        // 1. Top row: Save new profile input + Save button
        float barH = 28f;
        float saveW = 104f;
        float inputW = w - saveW - 8f;
        ctx.drawTextInput(vg, palette, x, y, inputW, barH, ctx.newConfigName,
                I18n.tr("Имя профиля (активный: ", "Profile name (active: ")
                        + ctx.configManager.getActiveConfigName() + ")",
                ctx.focusedInput == GuiContext.FOCUS_CONFIG);
        ctx.addClick(x, y, inputW, barH, () -> {
            ctx.focusedInput = GuiContext.FOCUS_CONFIG;
            ctx.playClick(mc);
        });

        float saveX = x + inputW + 8f;
        ctx.drawActionButton(vg, palette, saveX, y, saveW, barH, I18n.tr("Сохранить", "Save"), true, false);
        ctx.addClick(saveX, y, saveW, barH, () -> saveProfileAction(mc));

        // 2. Utility Action Strip: Export | Import | Undo Last Preset (when backup exists) | Reset All
        float stripY = y + barH + 6f;
        float stripH = 24f;
        boolean hasUndo = ctx.configManager.hasPresetBackup();
        int btnCount = hasUndo ? 4 : 3;
        float gap = 6f;
        float bw = (w - gap * (btnCount - 1)) / btnCount;

        float bx = x;
        ctx.drawActionButton(vg, palette, bx, stripY, bw, stripH,
                I18n.tr("Экспорт aether://", "Export aether://"), false, false);
        ctx.addClick(bx, stripY, bw, stripH, () -> {
            String code = ctx.configManager.exportConfigCode(ctx.moduleManager, ctx.hudElements);
            GuiContext.writeClipboard(mc, code);
            ctx.playClick(mc);
            ToastManager.get().push(I18n.tr("Конфиг", "Config"),
                    I18n.tr("Код скопирован в буфер", "Code copied to clipboard"), 0xFF10B981, 2.2f);
        });
        bx += bw + gap;

        ctx.drawActionButton(vg, palette, bx, stripY, bw, stripH,
                I18n.tr("Импорт aether://", "Import aether://"), false, false);
        ctx.addClick(bx, stripY, bw, stripH, () -> {
            String clip = GuiContext.readClipboard(mc);
            if (ctx.configManager.importConfigCode(clip, ctx.moduleManager, ctx.hudElements)) {
                ctx.saveConfig();
                ctx.configManager.invalidateConfigListCache();
                ctx.playToggle(mc, true);
                ToastManager.get().push(I18n.tr("Конфиг", "Config"),
                        I18n.tr("Импортирован успешно", "Imported successfully"), 0xFF10B981, 2.2f);
            } else {
                ToastManager.get().push(I18n.tr("Конфиг", "Config"),
                        I18n.tr("В буфере нет кода aether://", "No valid aether:// code in clipboard"), 0xFFF43F5E, 2.2f);
            }
        });
        bx += bw + gap;

        if (hasUndo) {
            boolean undoHov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, bx, stripY, bw, stripH);
            Render2D.drawRoundedRect(vg, bx, stripY, bw, stripH, 7f,
                    undoHov ? AetherPalette.withAlpha(0xFFF59E0B, 56) : AetherPalette.withAlpha(0xFFF59E0B, 28));
            Render2D.drawRoundedOutline(vg, bx + 0.4f, stripY + 0.4f, bw - 0.8f, stripH - 0.8f, 6.6f, 0.8f,
                    AetherPalette.withAlpha(0xFFF59E0B, 145));
            Render2D.pushScissor(vg, bx + 4f, stripY, Math.max(0f, bw - 8f), stripH);
            Render2D.drawTextBold(vg, "↶ " + I18n.tr("Отменить пресет", "Undo Last Preset"),
                    bx + bw * 0.5f, stripY + stripH * 0.5f, 8.6f, 0xFFF59E0B,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            ctx.addClick(bx, stripY, bw, stripH, () -> {
                if (ctx.configManager.undoLastPreset(ctx.moduleManager, ctx.hudElements)) {
                    ctx.configManager.invalidateConfigListCache();
                    ctx.playToggle(mc, true);
                    ToastManager.get().push(I18n.tr("Откат пресета", "Preset Undone"),
                            I18n.tr("Предыдущая конфигурация восстановлена", "Previous configuration restored"),
                            0xFFF59E0B, 2.2f);
                }
            });
            bx += bw + gap;
        }

        ctx.drawActionButton(vg, palette, bx, stripY, bw, stripH, I18n.tr("Сброс всего", "Reset All"), false, true);
        ctx.addClick(bx, stripY, bw, stripH, () -> {
            for (Module m : ctx.moduleManager.getModules()) {
                m.resetSettings();
                if (m != ctx.moduleManager.clickGui) {
                    m.setEnabled(false);
                }
                m.favorite = false;
            }
            ctx.moduleManager.hud.setEnabled(true);
            ctx.moduleManager.notifications.setEnabled(true);
            for (HudElement el : ctx.hudElements) {
                el.resetPosition();
            }
            ctx.saveConfig();
            ctx.playClick(mc);
            ToastManager.get().push(I18n.tr("Сброс", "Reset"),
                    I18n.tr("Модули и HUD сброшены (профили сохранены)", "Modules & HUD reset (profiles kept)"),
                    0xFFF59E0B, 2.4f);
        });

        // 3. Unified Scrollable Body: 5 Curated Preset Cards + Saved Profiles List
        float listY = stripY + stripH + 8f;
        float listH = Math.max(60f, (y + h) - listY);
        float innerW = w - 6f;

        PresetId[] presets = PresetId.values();
        int presetCols = innerW >= 540f ? 5 : 3;
        int presetRows = (presets.length + presetCols - 1) / presetCols;
        float presetCardH = 58f;
        float presetGap = 6f;
        float presetsBlockH = 22f + presetRows * presetCardH + (presetRows - 1) * presetGap + 10f;

        // Cached config list (1s TTL inside ConfigManager — zero per-frame Files.list!)
        List<String> configs = ctx.configManager.listAvailableConfigs();
        float profileRowH = 34f;
        float profileGap = 6f;
        float profilesBlockH = 22f + configs.size() * (profileRowH + profileGap) + 4f;

        float totalH = presetsBlockH + profilesBlockH;
        ctx.maxScroll = Math.max(0f, totalH - listH);
        ctx.targetScroll = GuiContext.clamp(ctx.targetScroll, 0f, ctx.maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);

        float curY = listY - ctx.currentScroll;

        // Section A: 5 Curated Presets
        Render2D.drawSectionHeader(vg, I18n.tr("Готовые пресеты", "Curated Presets"), x, curY, innerW, 20f, palette);
        curY += 22f;

        float pCardW = (innerW - presetGap * (presetCols - 1)) / presetCols;
        for (int i = 0; i < presets.length; i++) {
            final PresetId preset = presets[i];
            int col = i % presetCols;
            int row = i / presetCols;
            float cx = x + col * (pCardW + presetGap);
            float cy = curY + row * (presetCardH + presetGap);

            if (cy + presetCardH >= listY - 4f && cy <= listY + listH + 4f) {
                boolean hov = ctx.isHoveredClipped(cx, cy, pCardW, presetCardH, listY, listY + listH);
                presetHoverAnim[i] += ((hov ? 1f : 0f) - presetHoverAnim[i]) * Math.min(1f, dt * 15f);

                Render2D.drawFrostedGlassCard(engine, cx, cy, pCardW, presetCardH, 9f, screenW, screenH,
                        palette, 0f, presetHoverAnim[i], ctx.mouseX, ctx.mouseY);

                IconType icon = iconForPreset(preset);
                int accent = accentForPreset(preset, palette);
                Render2D.drawRoundedRect(vg, cx + 8f, cy + 8f, 20f, 20f, 6f, AetherPalette.withAlpha(accent, 42));
                Render2D.drawIcon(vg, icon, cx + 18f, cy + 18f, 10.5f, accent);

                String countTag = preset.getModuleCountHint() + I18n.tr(" мод.", " mods");
                float tagW = Render2D.measureTextBold(vg, countTag, 7.5f) + 10f;
                Render2D.drawRoundedRect(vg, cx + pCardW - tagW - 7f, cy + 10f, tagW, 15f, 4.5f,
                        palette.darkMode ? 0x16FFFFFF : 0x14000000);
                Render2D.drawTextBold(vg, countTag, cx + pCardW - 7f - tagW * 0.5f, cy + 17.5f, 7.5f,
                        palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

                Render2D.pushScissor(vg, cx + 8f, cy + 31f, Math.max(20f, pCardW - 14f), 22f);
                Render2D.drawTextBold(vg, preset.getDisplayName(), cx + 8f, cy + 43f, 8.8f,
                        palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);

                if (hov) {
                    ctx.requestTooltip("preset:" + preset.getId(), preset.getDisplayName(),
                            preset.getDescription(), ctx.mouseX, ctx.mouseY);
                }

                ctx.addClippedClick(cx, cy, pCardW, presetCardH, listY, listY + listH, () -> {
                    if (ctx.configManager.applyPreset(preset, ctx.moduleManager, ctx.hudElements)) {
                        ctx.configManager.invalidateConfigListCache();
                        ctx.playToggle(mc, true);
                        ToastManager.get().push(I18n.tr("Пресет применён", "Preset Applied"),
                                preset.getDisplayName(), accent, 2.2f);
                    }
                });
            }
        }
        curY += presetRows * presetCardH + (presetRows - 1) * presetGap + 10f;

        // Section B: Saved Profiles List
        Render2D.drawSectionHeader(vg,
                I18n.tr("Сохранённые профили (", "Saved Profiles (") + configs.size() + ")",
                x, curY, innerW, 20f, palette);
        curY += 22f;

        for (int i = 0; i < configs.size(); i++) {
            final String cfg = configs.get(i);
            float ry = curY + i * (profileRowH + profileGap);
            if (ry + profileRowH < listY - 4f || ry > listY + listH + 4f) {
                continue;
            }

            boolean isActive = cfg.equals(ctx.configManager.getActiveConfigName());
            Render2D.drawRoundedRect(vg, x, ry, innerW, profileRowH, 8f,
                    isActive ? AetherPalette.withAlpha(palette.primary, palette.darkMode ? 36 : 26)
                            : (palette.darkMode ? 0x0FFFFFFF : 0x7EFFFFFF));
            Render2D.drawRoundedOutline(vg, x + 0.4f, ry + 0.4f, innerW - 0.8f, profileRowH - 0.8f, 7.6f, 0.8f,
                    isActive ? AetherPalette.withAlpha(palette.primary, 150) : palette.outline);

            Render2D.drawIcon(vg, IconType.FOLDER, x + 15f, ry + profileRowH * 0.5f, 11f,
                    isActive ? palette.primary : palette.onSurfaceVariant);

            float btnY = ry + 6f;
            float loadW = 76f;
            boolean canDel = !"client".equals(cfg);
            float delX = x + innerW - 28f;
            float loadX = canDel ? delX - loadW - 6f : x + innerW - loadW - 8f;

            Render2D.pushScissor(vg, x + 28f, ry, Math.max(30f, loadX - (x + 34f)), profileRowH);
            Render2D.drawTextBold(vg, cfg + (isActive ? "  ·  " + I18n.tr("Активен", "Active") : ""),
                    x + 29f, ry + profileRowH * 0.5f, 9.5f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            ctx.drawActionButton(vg, palette, loadX, btnY, loadW, 22f,
                    I18n.tr("Загрузить", "Load"), isActive, false);
            ctx.addClippedClick(loadX, btnY, loadW, 22f, listY, listY + listH, () -> {
                if (ctx.configManager.loadNamedConfig(cfg, ctx.moduleManager, ctx.hudElements)) {
                    ctx.playToggle(mc, true);
                    ToastManager.get().push(I18n.tr("Профиль", "Profile"),
                            I18n.tr("Загружен: ", "Loaded: ") + cfg, palette.primary, 2.0f);
                }
            });

            if (canDel) {
                boolean dh = ctx.isHoveredClipped(delX, btnY, 22f, 22f, listY, listY + listH);
                Render2D.drawRoundedRect(vg, delX, btnY, 22f, 22f, 6f,
                        dh ? AetherPalette.withAlpha(0xFFF43F5E, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
                Render2D.drawIcon(vg, IconType.TRASH, delX + 11f, btnY + 11f, 10f,
                        dh ? 0xFFF43F5E : palette.onSurfaceVariant);
                ctx.addClippedClick(delX, btnY, 22f, 22f, listY, listY + listH, () -> {
                    ctx.configManager.deleteNamedConfig(cfg);
                    ctx.configManager.invalidateConfigListCache();
                    ctx.playClick(mc);
                });
            }
        }

        Render2D.popScissor(vg);
        ctx.drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    void saveProfileAction(MinecraftClient mc) {
        String name = ctx.newConfigName.trim().isEmpty()
                ? ctx.configManager.getActiveConfigName()
                : ctx.newConfigName.trim();
        if (ctx.configManager.saveNamedConfig(name, ctx.moduleManager, ctx.hudElements)) {
            ctx.saveConfig();
            ctx.configManager.invalidateConfigListCache();
            ctx.newConfigName = "";
            ctx.focusedInput = GuiContext.FOCUS_NONE;
            ctx.playToggle(mc, true);
            ToastManager.get().push(I18n.tr("Профиль сохранён", "Profile Saved"), name, 0xFF10B981, 2.0f);
        }
    }

    private static IconType iconForPreset(PresetId preset) {
        return switch (preset) {
            case VANILLA_CLEAN -> IconType.CHECK;
            case COMPETITIVE_PVP -> IconType.TARGET;
            case SMP_CRYSTAL -> IconType.WAYPOINT;
            case CINEMATIC -> IconType.SPARKLES;
            case FPS_BOOST -> IconType.FIRE;
            default -> IconType.MODULES;
        };
    }

    private static int accentForPreset(PresetId preset, AetherPalette palette) {
        return switch (preset) {
            case VANILLA_CLEAN -> 0xFF38BDF8;
            case COMPETITIVE_PVP -> 0xFFF43F5E;
            case SMP_CRYSTAL -> 0xFFA855F7;
            case CINEMATIC -> 0xFFF59E0B;
            case FPS_BOOST -> 0xFF10B981;
            default -> palette.primary;
        };
    }
}
