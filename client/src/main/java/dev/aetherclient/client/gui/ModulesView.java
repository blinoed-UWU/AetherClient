package dev.aetherclient.client.gui;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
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
import java.util.List;
import java.util.Locale;

/**
 * Renders the Modules tab: spring-animated left category rail, glass filter chips
 * (All, Enabled, Bound, Modified), 2-column frosted module cards with tactile press
 * springs, and spring-driven horizontal slide/crossfade into {@link ModuleSettingsView}.
 */
final class ModulesView {
    private final GuiContext ctx;
    private final ModuleSettingsView settingsView;

    private final Spring railIndicatorSpring = new Spring(290f, 26f);
    private boolean railSpringInitialized = false;
    private final float[] railHoverAnim = new float[GuiContext.RAIL_COUNT];
    private final float[] chipHoverAnim = new float[4];
    private int lastHoveredRail = -1;
    private Module lastHoveredModule = null;

    private float staggerTimer = 1f;
    private final List<Module> filteredScratch = new ArrayList<>(80);

    ModulesView(GuiContext ctx, ModuleSettingsView settingsView) {
        this.ctx = ctx;
        this.settingsView = settingsView;
    }

    void triggerStaggerReveal() {
        staggerTimer = 0f;
    }

    void render(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH,
            float dt
    ) {
        long vg = engine.handle();
        staggerTimer = Math.min(1.5f, staggerTimer + dt * 3.4f);

        float railW = 136f;
        float railX = x + 10f;
        renderLeftRail(engine, palette, railX, y, railW, h, dt);

        float sepX = railX + railW + 8f;
        Render2D.drawLine(vg, sepX, y + 2f, sepX, y + h - 2f, 0.8f, palette.outline);

        ctx.bodyX = sepX + 10f;
        ctx.bodyY = y;
        ctx.bodyW = (x + w - 12f) - ctx.bodyX;
        ctx.bodyH = h;

        float sp = GuiContext.clamp(ctx.settingsSpring.getPos(), 0f, 1f);
        boolean inSettings = ctx.settingsModule != null;
        boolean prevHits = ctx.hitsEnabled;

        if (!inSettings && sp <= 0.015f) {
            ctx.lastSettingsModule = null;
            ctx.hitsEnabled = prevHits;
            renderModuleGrid(engine, palette, ctx.bodyX, ctx.bodyY, ctx.bodyW, ctx.bodyH, screenW, screenH, dt);
        } else if (inSettings && sp >= 0.985f) {
            ctx.hitsEnabled = prevHits;
            settingsView.render(engine, palette, ctx.settingsModule,
                    ctx.bodyX, ctx.bodyY, ctx.bodyW, ctx.bodyH, screenW, screenH, dt);
        } else {
            // Smooth spring-driven horizontal slide + crossfade between Module Grid and Settings
            float baseAlpha = GuiContext.clamp(ctx.openAnim, 0f, 1f);
            Render2D.pushScissor(vg, ctx.bodyX - 4f, ctx.bodyY - 2f, ctx.bodyW + 8f, ctx.bodyH + 4f);

            // Outgoing / underlying Grid
            float gridAlpha = baseAlpha * GuiContext.clamp(1f - sp * 1.15f, 0f, 1f);
            if (gridAlpha > 0.01f) {
                NanoVG.nvgSave(vg);
                NanoVG.nvgGlobalAlpha(vg, gridAlpha);
                NanoVG.nvgTranslate(vg, -24f * sp, 0f);
                ctx.hitsEnabled = prevHits && !inSettings;
                renderModuleGrid(engine, palette, ctx.bodyX, ctx.bodyY, ctx.bodyW, ctx.bodyH, screenW, screenH, dt);
                NanoVG.nvgRestore(vg);
            }

            // Incoming / outgoing Settings
            Module targetMod = ctx.settingsModule != null ? ctx.settingsModule : ctx.lastSettingsModule;
            float settingsAlpha = baseAlpha * GuiContext.clamp(sp, 0f, 1f);
            if (targetMod != null && settingsAlpha > 0.01f) {
                NanoVG.nvgSave(vg);
                NanoVG.nvgGlobalAlpha(vg, settingsAlpha);
                NanoVG.nvgTranslate(vg, 26f * (1f - sp), 0f);
                ctx.hitsEnabled = prevHits && inSettings;
                settingsView.render(engine, palette, targetMod,
                        ctx.bodyX, ctx.bodyY, ctx.bodyW, ctx.bodyH, screenW, screenH, dt);
                NanoVG.nvgRestore(vg);
            }

            ctx.hitsEnabled = prevHits;
            Render2D.popScissor(vg);
        }
    }

    private void renderLeftRail(NanoVgEngine engine, AetherPalette palette, float x, float y, float w, float h, float dt) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        Category[] cats = Category.values();

        float itemH = 29f;
        float gap = 3f;
        float targetIndY = y + ctx.selectedRail * (itemH + gap);
        if (!railSpringInitialized) {
            railIndicatorSpring.snap(targetIndY);
            railSpringInitialized = true;
        } else {
            railIndicatorSpring.setTarget(targetIndY);
            railIndicatorSpring.update(dt);
        }
        float indY = railIndicatorSpring.getPos();

        Render2D.drawRoundedRect(vg, x, indY, w, itemH, 8f,
                AetherPalette.withAlpha(palette.primary, palette.darkMode ? 44 : 32));
        Render2D.drawRoundedRect(vg, x + 2.5f, indY + 6f, 2.5f, itemH - 12f, 1.25f, palette.primary);

        int hoveredNow = -1;
        for (int i = 0; i < GuiContext.RAIL_COUNT; i++) {
            final int idx = i;
            float iy = y + i * (itemH + gap);
            boolean hovered = ctx.contextModule == null && Render2D.isHovered(ctx.mouseX, ctx.mouseY, x, iy, w, itemH);
            if (hovered) {
                hoveredNow = i;
            }
            railHoverAnim[i] += ((hovered ? 1f : 0f) - railHoverAnim[i]) * Math.min(1f, dt * 14f);

            if (i != ctx.selectedRail && railHoverAnim[i] > 0.02f) {
                Render2D.drawRoundedRect(vg, x, iy, w, itemH, 8f,
                        AetherPalette.withAlpha(palette.onSurface, Math.round(railHoverAnim[i] * 14f)));
            }

            IconType icon;
            String label;
            int count;
            if (i == GuiContext.RAIL_ALL) {
                icon = IconType.ALL;
                label = I18n.tr("Все модули", "All Modules");
                count = ctx.moduleManager.getModules().size();
            } else if (i == GuiContext.RAIL_FAVORITES) {
                icon = IconType.STAR_FILLED;
                label = I18n.tr("Избранное", "Favorites");
                count = countFavoriteModules();
            } else {
                Category c = cats[i - 2];
                icon = GuiContext.iconForCategory(c);
                label = c.getDisplayName();
                count = countCategoryModules(c);
            }

            boolean sel = i == ctx.selectedRail;
            int iconCol = sel ? palette.primary : AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onSurface, railHoverAnim[i]);
            int textCol = sel ? palette.onSurface : AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onSurface, railHoverAnim[i]);

            Render2D.drawIcon(vg, icon, x + 15f, iy + itemH * 0.5f, 11f, iconCol);
            Render2D.pushScissor(vg, x + 26f, iy, Math.max(20f, w - 50f), itemH);
            Render2D.drawTextBold(vg, label, x + 27f, iy + itemH * 0.5f, 9.3f,
                    textCol, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            Render2D.drawText(vg, String.valueOf(count), x + w - 8f, iy + itemH * 0.5f, 8.2f,
                    sel ? palette.primary : AetherPalette.withAlpha(palette.onSurfaceVariant, 165),
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            ctx.addClick(x, iy, w, itemH, () -> {
                ctx.selectedRail = idx;
                if (ctx.settingsModule != null) {
                    ctx.closeModuleSettings(mc);
                } else {
                    ctx.resetScroll();
                    ctx.playClick(mc);
                }
                triggerStaggerReveal();
            });
        }

        if (hoveredNow != -1 && hoveredNow != lastHoveredRail) {
            ctx.playHover();
        }
        lastHoveredRail = hoveredNow;

        int activeCount = 0;
        for (Module m : ctx.moduleManager.getModules()) {
            if (m.isEnabled()) {
                activeCount++;
            }
        }
        float footerH = 26f;
        float footerY = y + h - footerH;
        Render2D.drawRoundedRect(vg, x, footerY, w, footerH, 7f, palette.darkMode ? 0x10FFFFFF : 0x0E000000);
        Render2D.drawCircle(vg, x + 11f, footerY + footerH * 0.5f, 3f, palette.primary);
        Render2D.pushScissor(vg, x + 18f, footerY, w - 22f, footerH);
        Render2D.drawText(vg, I18n.tr("Активно: ", "Active: ") + activeCount + "/" + ctx.moduleManager.getModules().size(),
                x + 20f, footerY + footerH * 0.5f, 8.5f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
    }

    private void renderModuleGrid(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH,
            float dt
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        // Filter Chips Row (All, Enabled, Bound, Modified)
        float chipH = 22f;
        renderFilterChips(vg, mc, palette, x, y, w, chipH, dt);

        float gridY = y + chipH + 6f;
        float gridH = Math.max(40f, h - chipH - 6f);

        filteredScratch.clear();
        String query = ctx.searchQuery.trim().toLowerCase(Locale.ROOT);
        Category[] cats = Category.values();
        for (Module m : ctx.moduleManager.getModules()) {
            if (!matchesRailAndQuery(m, query, cats)) {
                continue;
            }
            if (!matchesFilterChip(m, ctx.moduleFilter)) {
                continue;
            }
            filteredScratch.add(m);
        }

        if (filteredScratch.isEmpty()) {
            String emptyText;
            if (ctx.selectedRail == GuiContext.RAIL_FAVORITES && query.isEmpty() && ctx.moduleFilter == GuiContext.ModuleFilter.ALL) {
                emptyText = I18n.tr("Нет избранных модулей — нажмите ★ на карточке",
                        "No favorite modules yet — click ★ on a card");
            } else if (ctx.moduleFilter != GuiContext.ModuleFilter.ALL) {
                emptyText = I18n.tr("Нет модулей, подходящих под выбранный фильтр",
                        "No modules match the active filter chip");
            } else {
                emptyText = I18n.tr("Ничего не найдено по запросу", "No modules matched your search");
            }
            Render2D.drawText(vg, emptyText, x + w * 0.5f, gridY + gridH * 0.44f, 10.2f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            if (ctx.hitsEnabled) {
                ctx.maxScroll = 0f;
                ctx.targetScroll = 0f;
            }
            return;
        }

        int cols = w >= 390f ? 2 : 1;
        float gap = 8f;
        float scrollBarReserve = 6f;
        float cardW = (w - scrollBarReserve - gap * (cols - 1)) / cols;
        float cardH = 50f;
        int rows = (filteredScratch.size() + cols - 1) / cols;
        float contentH = rows * cardH + Math.max(0, rows - 1) * gap + 4f;
        float activeScroll = 0f;
        if (ctx.hitsEnabled) {
            ctx.maxScroll = Math.max(0f, contentH - gridH);
            ctx.targetScroll = GuiContext.clamp(ctx.targetScroll, 0f, ctx.maxScroll);
            activeScroll = ctx.currentScroll;
        }

        Render2D.pushScissor(vg, x - 2f, gridY, w + 4f, gridH);

        Module hoveredCardNow = null;
        for (int i = 0; i < filteredScratch.size(); i++) {
            Module m = filteredScratch.get(i);
            int col = i % cols;
            int row = i / cols;
            float cx = x + col * (cardW + gap);
            float cy = gridY + row * (cardH + gap) - activeScroll;

            if (cy + cardH < gridY - 6f || cy > gridY + gridH + 6f) {
                continue;
            }

            boolean hovered = ctx.hitsEnabled && ctx.isHoveredClipped(cx, cy, cardW, cardH, gridY, gridY + gridH);
            if (hovered) {
                hoveredCardNow = m;
            }

            m.hoverAnim += ((hovered ? 1f : 0f) - m.hoverAnim) * Math.min(1f, dt * 14f);
            m.stepToggleAnim(ctx.frameId, dt, 14f);
            m.pressSpring.setTarget(0f);
            m.pressSpring.update(dt);

            // Staggered card entrance micro-motion on category/filter switch
            float staggerProg = GuiContext.clamp((staggerTimer - row * 0.045f - col * 0.02f) * 2.4f, 0f, 1f);
            m.appearAnim = GuiContext.easeOutCubic(staggerProg);
            float cardSlideY = (1f - m.appearAnim) * 7f;
            float pressOffset = GuiContext.clamp(m.pressSpring.getPos(), -0.055f, 0.035f);
            float cardScale = (0.97f + 0.03f * m.appearAnim) * (1f + pressOffset);

            boolean needCardTransform = Math.abs(cardScale - 1f) > 0.001f || cardSlideY > 0.05f;
            if (needCardTransform) {
                NanoVG.nvgSave(vg);
                float midX = cx + cardW * 0.5f;
                float midY = cy + cardH * 0.5f;
                NanoVG.nvgTranslate(vg, midX, midY + cardSlideY);
                NanoVG.nvgScale(vg, cardScale, cardScale);
                NanoVG.nvgTranslate(vg, -midX, -midY);
            }

            Render2D.drawFrostedGlassCard(
                    engine, cx, cy, cardW, cardH, 10f, screenW, screenH,
                    palette, m.toggleAnim, m.hoverAnim, ctx.mouseX, ctx.mouseY
            );

            // Subtle corner status dot on enabled cards (no heavy side bar)
            if (m.toggleAnim > 0.05f) {
                Render2D.drawCircle(vg, cx + 6f, cy + 6.5f, 1.8f,
                        AetherPalette.withAlpha(palette.primary, Math.round(m.toggleAnim * 215f)));
            }

            // Icon badge
            float iconBox = 26f;
            float iconX = cx + 10f;
            float iconY = cy + (cardH - iconBox) * 0.5f;
            int badgeBg = AetherPalette.lerpArgb(
                    palette.darkMode ? 0x14FFFFFF : 0x12000000,
                    AetherPalette.withAlpha(palette.primary, palette.darkMode ? 62 : 46),
                    m.toggleAnim
            );
            int iconCol = AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.primary,
                    Math.max(m.toggleAnim, m.hoverAnim * 0.5f));
            Render2D.drawRoundedRect(vg, iconX, iconY, iconBox, iconBox, 7f, badgeBg);
            Render2D.drawIcon(vg, GuiContext.iconForModule(m), iconX + iconBox * 0.5f, iconY + iconBox * 0.5f, 11.5f, iconCol);

            // Right-side compact controls (Switch, Gear + Modified Dot, Favorite Star)
            float switchW = 26f;
            float switchH = 14f;
            float switchX = cx + cardW - 10f - switchW;
            float switchY = cy + (cardH - switchH) * 0.5f;
            ctx.drawPillSwitch(vg, switchX, switchY, switchW, switchH, m.toggleAnim, palette);

            float rightLimit = switchX - 6f;

            boolean hasExtraSettings = m.getSettings().size() > 1;
            int extraSettingsCount = Math.max(0, m.getSettings().size() - 1);
            boolean modified = m.hasModifiedSettings();
            float gearX = 0f;
            float gearY = cy + (cardH - 18f) * 0.5f;
            if (hasExtraSettings) {
                String countTxt = String.valueOf(extraSettingsCount);
                float chipW = 19f + Render2D.measureText(vg, countTxt, 7.2f) + 5f;
                gearX = rightLimit - chipW;
                boolean gearHov = hovered && Render2D.isHovered(ctx.mouseX, ctx.mouseY, gearX, gearY, chipW, 18f);
                Render2D.drawRoundedRect(vg, gearX, gearY, chipW, 18f, 5f,
                        gearHov ? AetherPalette.withAlpha(palette.primary, 46)
                                : (palette.darkMode ? 0x0EFFFFFF : 0x0D000000));
                Render2D.drawIcon(vg, IconType.GEAR, gearX + 8.5f, gearY + 9f, 9.6f,
                        gearHov ? palette.primary : palette.onSurfaceVariant);
                Render2D.drawText(vg, countTxt, gearX + 16f, gearY + 9.2f, 7.2f,
                        gearHov ? palette.primary : AetherPalette.withAlpha(palette.onSurfaceVariant, 185),
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                if (modified) {
                    Render2D.drawModifiedDot(vg, gearX + chipW - 2.5f, gearY + 3f, 2.0f, palette.primary);
                }
                rightLimit = gearX - 4f;
            } else if (modified) {
                Render2D.drawModifiedDot(vg, rightLimit - 4f, cy + cardH * 0.5f, 2.1f, palette.primary);
                rightLimit -= 10f;
            }

            float starX = rightLimit - 16f;
            float starY = cy + (cardH - 18f) * 0.5f;
            boolean starHov = hovered && Render2D.isHovered(ctx.mouseX, ctx.mouseY, starX, starY, 16f, 18f);
            if (m.favorite || hovered) {
                int starCol = m.favorite ? 0xFFF59E0B
                        : (starHov ? palette.onSurface : AetherPalette.withAlpha(palette.onSurfaceVariant, 130));
                Render2D.drawIcon(vg, m.favorite ? IconType.STAR_FILLED : IconType.STAR,
                        starX + 8f, starY + 9f, 9.8f, starCol);
                rightLimit = starX - 4f;
            }

            // Keybind badge if bound or listening
            boolean listeningThis = ctx.listeningKeybind == m.getKeybind();
            Integer rawBound = m.getKeybind().getValue();
            int boundKey = rawBound != null ? rawBound : GLFW.GLFW_KEY_UNKNOWN;
            boolean showKeyBadge = listeningThis || (boundKey != GLFW.GLFW_KEY_UNKNOWN && boundKey != 0);
            float titleX = iconX + iconBox + 9f;
            float textMaxW = Math.max(40f, rightLimit - titleX);

            Render2D.pushScissor(vg, titleX, cy + 4f, textMaxW, cardH - 8f);
            Render2D.drawTextBold(vg, m.getName(), titleX, cy + 17f, 10.2f,
                    m.isEnabled() ? palette.onSurface : AetherPalette.lerpArgb(palette.onSurface, palette.onSurfaceVariant, 0.18f),
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            if (showKeyBadge) {
                String kTxt = listeningThis ? "..." : m.getKeybind().getKeyLabel();
                float nameW = Render2D.measureTextBold(vg, m.getName(), 10.2f);
                float bx = titleX + nameW + 6f;
                float bw = Render2D.measureTextBold(vg, kTxt, 7.6f) + 8f;
                if (bx + bw < titleX + textMaxW) {
                    Render2D.drawRoundedRect(vg, bx, cy + 10.5f, bw, 13f, 4f,
                            listeningThis ? palette.primary : AetherPalette.withAlpha(palette.onSurface, 22));
                    Render2D.drawTextBold(vg, kTxt, bx + bw * 0.5f, cy + 17f, 7.6f,
                            listeningThis ? palette.onPrimary : palette.onSurfaceVariant,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }

            String desc = m.getDescription();
            Render2D.drawText(vg, desc, titleX, cy + 33f, 8.4f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            if (needCardTransform) {
                NanoVG.nvgRestore(vg);
            }

            if (hovered) {
                float descW = Render2D.measureText(vg, desc, 8.4f);
                if (descW > textMaxW - 2f || modified) {
                    String extra = modified
                            ? "\n" + I18n.tr("Изменено настроек: ", "Modified settings: ") + m.getModifiedSettingsCount()
                            : "";
                    ctx.requestTooltip("mod:" + m.getId(), m.getName() + "  ·  " + m.getCategory().getDisplayName(),
                            desc + extra, ctx.mouseX, ctx.mouseY);
                }
            }

            // Strictly viewport-clamped hitboxes (card toggle, star, gear, RMB, MMB)
            ctx.addClippedClick(cx, cy, cardW, cardH, gridY, gridY + gridH, () -> {
                m.pressSpring.impulse(-0.65f);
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
            });

            ctx.addClippedClick(starX, cy, 16f, cardH, gridY, gridY + gridH, () -> {
                m.pressSpring.impulse(-0.45f);
                m.favorite = !m.favorite;
                ctx.saveConfig();
                ctx.playClick(mc);
            });

            if (hasExtraSettings) {
                final float gx = gearX;
                final float gw = Math.max(22f, (switchX - 6f) - gearX);
                ctx.addClippedClick(gx, cy, gw, cardH, gridY, gridY + gridH, () -> {
                    m.pressSpring.impulse(-0.45f);
                    ctx.openModuleSettings(mc, m);
                });
            }

            ctx.addClippedRightClick(cx, cy, cardW, cardH, gridY, gridY + gridH, () -> {
                long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
                boolean shift = win != 0L && (GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                        || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
                if (shift) {
                    ctx.contextModule = m;
                    ctx.contextX = Math.min(ctx.mouseX, ctx.pX + ctx.pW - ctx.contextW - 8f);
                    ctx.contextY = Math.min(ctx.mouseY, ctx.pY + ctx.pH - 134f);
                    ctx.playClick(mc);
                } else {
                    ctx.openModuleSettings(mc, m);
                }
            });

            ctx.addClippedMiddleClick(cx, cy, cardW, cardH, gridY, gridY + gridH, () -> {
                m.pressSpring.impulse(-0.45f);
                ctx.listeningKeybind = m.getKeybind();
                ctx.playClick(mc);
            });
        }

        Render2D.popScissor(vg);
        if (ctx.hitsEnabled) {
            ctx.drawScrollbar(vg, x + w - 3f, gridY + 2f, gridH - 4f, contentH, gridH, palette);
            if (hoveredCardNow != null && hoveredCardNow != lastHoveredModule) {
                ctx.playHover();
            }
            lastHoveredModule = hoveredCardNow;
        }
    }

    private void renderFilterChips(
            long vg,
            MinecraftClient mc,
            AetherPalette palette,
            float x, float y, float w, float h,
            float dt
    ) {
        String query = ctx.searchQuery.trim().toLowerCase(Locale.ROOT);
        Category[] cats = Category.values();

        int totalInScope = 0;
        int enabledInScope = 0;
        int boundInScope = 0;
        int modifiedInScope = 0;
        for (Module m : ctx.moduleManager.getModules()) {
            if (!matchesRailAndQuery(m, query, cats)) {
                continue;
            }
            totalInScope++;
            if (m.isEnabled()) {
                enabledInScope++;
            }
            Integer key = m.getKeybind().getValue();
            if (key != null && key != GLFW.GLFW_KEY_UNKNOWN && key != 0) {
                boundInScope++;
            }
            if (m.hasModifiedSettings()) {
                modifiedInScope++;
            }
        }

        GuiContext.ModuleFilter[] filters = GuiContext.ModuleFilter.values();
        String[] labels = {
                I18n.tr("Все", "All") + " (" + totalInScope + ")",
                I18n.tr("Активные", "Enabled") + " (" + enabledInScope + ")",
                I18n.tr("С биндом", "Bound") + " (" + boundInScope + ")",
                I18n.tr("Изменённые", "Modified") + " (" + modifiedInScope + ")"
        };
        IconType[] icons = {
                IconType.ALL,
                IconType.CHECK,
                IconType.KEYBIND,
                IconType.SLIDERS
        };

        float curX = x;
        float gap = 5f;
        for (int i = 0; i < filters.length; i++) {
            final GuiContext.ModuleFilter filter = filters[i];
            boolean active = ctx.moduleFilter == filter;
            float textW = active
                    ? Render2D.measureTextBold(vg, labels[i], 9.2f)
                    : Render2D.measureText(vg, labels[i], 9.2f);
            float chipW = Math.min((w - gap * 3f) * 0.30f, Math.max(64f, textW + 28f));
            if (curX + chipW > x + w - 4f) {
                chipW = Math.max(46f, (x + w - 4f) - curX);
            }
            boolean hov = ctx.hitsEnabled && ctx.contextModule == null
                    && Render2D.isHovered(ctx.mouseX, ctx.mouseY, curX, y, chipW, h);
            chipHoverAnim[i] += ((hov ? 1f : 0f) - chipHoverAnim[i]) * Math.min(1f, dt * 15f);

            Render2D.drawGlassChip(vg, labels[i], icons[i], curX, y, chipW, h, 6.5f, active, chipHoverAnim[i], palette);
            ctx.addClick(curX, y, chipW, h, () -> {
                ctx.moduleFilter = (ctx.moduleFilter == filter && filter != GuiContext.ModuleFilter.ALL)
                        ? GuiContext.ModuleFilter.ALL
                        : filter;
                ctx.resetScroll();
                triggerStaggerReveal();
                ctx.playClick(mc);
            });
            curX += chipW + gap;
        }
    }

    private boolean matchesRailAndQuery(Module m, String query, Category[] cats) {
        if (!query.isEmpty()) {
            if (m.getName().toLowerCase(Locale.ROOT).contains(query)
                    || m.getDescription().toLowerCase(Locale.ROOT).contains(query)
                    || m.getId().toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
            for (Setting<?> s : m.getSettings()) {
                if (s.getName().toLowerCase(Locale.ROOT).contains(query)
                        || (s.hasDesc() && s.getDesc().toLowerCase(Locale.ROOT).contains(query))) {
                    return true;
                }
            }
            return false;
        }
        if (ctx.selectedRail == GuiContext.RAIL_FAVORITES) {
            return m.favorite;
        }
        if (ctx.selectedRail >= 2) {
            return m.getCategory() == cats[ctx.selectedRail - 2];
        }
        return true;
    }

    private static boolean matchesFilterChip(Module m, GuiContext.ModuleFilter filter) {
        return switch (filter) {
            case ALL -> true;
            case ENABLED -> m.isEnabled();
            case BOUND -> {
                Integer k = m.getKeybind().getValue();
                yield k != null && k != GLFW.GLFW_KEY_UNKNOWN && k != 0;
            }
            case MODIFIED -> m.hasModifiedSettings();
            default -> true;
        };
    }

    private int countFavoriteModules() {
        int c = 0;
        for (Module m : ctx.moduleManager.getModules()) {
            if (m.favorite) {
                c++;
            }
        }
        return c;
    }

    private int countCategoryModules(Category cat) {
        int c = 0;
        for (Module m : ctx.moduleManager.getModules()) {
            if (m.getCategory() == cat) {
                c++;
            }
        }
        return c;
    }
}
