package dev.aetherclient.client.gui;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.BooleanSetting;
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
import java.util.List;
import java.util.Locale;

/**
 * Interactive HUD Editor overlay featuring:
 * <ul>
 *   <li>Magnetic edge, center, rule-of-thirds, and widget-to-widget snap guides</li>
 *   <li>Toggleable Center &amp; Rule-of-Thirds alignment grid</li>
 *   <li>Vertically scrollable Widgets Drawer supporting 23+ widgets on any viewport</li>
 *   <li>Inline Per-Widget Liquid Glass Inspector Popover (Gear click or RMB)</li>
 *   <li>1px Arrow-key micro-nudge ({@code Shift + Arrow} = 8px) for the selected widget</li>
 *   <li>Exact {@code fbW / resolveHudScale(win)} wheel-scaling coordinate space</li>
 * </ul>
 */
final class HudEditorOverlay {
    private static final float SNAP_EDGE_MARGIN = 10f;
    private static final float SNAP_TOLERANCE = 6f;
    private static final float SNAP_GRID_PX = 4f;

    private final GuiContext ctx;

    private boolean hudDrawerOpen = false;
    private boolean showAlignmentGrid = false;

    private float drawerTargetScroll = 0f;
    private float drawerCurrentScroll = 0f;
    private float drawerMaxScroll = 0f;
    private float drawerScrollActivity = 0f;
    private float drawerX;
    private float drawerY;
    private float drawerW;
    private float drawerH;

    private HudElement selectedHud = null;
    private HudElement draggingHud = null;
    private float hudDragOffsetX = 0f;
    private float hudDragOffsetY = 0f;
    private boolean isChatDragging = false;

    // Inline Per-Widget Inspector Popover
    private HudElement inspectedHud = null;
    private final Spring inspectorSpring = new Spring(280f, 25f);
    private float inspX;
    private float inspY;
    private float inspW = 216f;
    private float inspH = 148f;
    private boolean draggingInspectorScale = false;
    private float inspScaleTrackX = 0f;
    private float inspScaleTrackW = 1f;

    private final List<Float> snapGuideXs = new ArrayList<>(4);
    private final List<Float> snapGuideYs = new ArrayList<>(4);
    private final List<GuiContext.HitAction> toolbarTargets = new ArrayList<>(48);
    private final List<GuiContext.HitAction> inspectorTargets = new ArrayList<>(12);
    private final List<GuiContext.HitAction> gearBadgeTargets = new ArrayList<>(24);

    private long lastRenderNs = 0L;

    HudEditorOverlay(GuiContext ctx) {
        this.ctx = ctx;
    }

    void resetState() {
        hudDrawerOpen = false;
        draggingHud = null;
        isChatDragging = false;
        inspectedHud = null;
        draggingInspectorScale = false;
        snapGuideXs.clear();
        snapGuideYs.clear();
    }

    private void openInspector(MinecraftClient mc, HudElement el) {
        inspectedHud = el;
        selectedHud = el;
        hudDrawerOpen = false;
        inspectorSpring.snap(0f);
        inspectorSpring.setTarget(1f);
        ctx.playClick(mc);
    }

    private void closeInspector(MinecraftClient mc) {
        if (inspectedHud != null) {
            inspectedHud = null;
            draggingInspectorScale = false;
            ctx.playClick(mc);
        }
    }

    void onCursorMove(float hudW, float hudH) {
        ctx.lastHudW = hudW;
        ctx.lastHudH = hudH;
        if (draggingInspectorScale && inspectedHud != null && inspectedHud.getScaleSetting() != null) {
            GuiContext.updateSliderFromCursor(inspectedHud.getScaleSetting(), inspScaleTrackX, inspScaleTrackW, ctx.hudMouseX);
            return;
        }
        if (draggingHud != null && (ctx.hudEditMode || isChatDragging)) {
            updateDraggedHudPosition(hudW, hudH);
        }
    }

    boolean onMouseRelease(int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        boolean hadDrag = draggingHud != null || draggingInspectorScale;
        draggingHud = null;
        draggingInspectorScale = false;
        snapGuideXs.clear();
        snapGuideYs.clear();
        if (hadDrag) {
            ctx.saveConfig();
        }
        return hadDrag;
    }

    boolean onKey(MinecraftClient mc, int key, int modifiers, int action) {
        if (!ctx.hudEditMode) {
            return false;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && action == GLFW.GLFW_PRESS) {
            if (inspectedHud != null) {
                closeInspector(mc);
                return true;
            }
            if (hudDrawerOpen) {
                hudDrawerOpen = false;
                ctx.playClick(mc);
                return true;
            }
            exitHudEditor(mc);
            return true;
        }

        // 1px Arrow-key micro-nudge (Shift+Arrow = 8px) for selected active widget
        if (selectedHud != null && selectedHud.isActive()
                && (action == GLFW.GLFW_PRESS || action == GLFW.GLFW_REPEAT)) {
            float step = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? 8f : 1f;
            float dx = 0f;
            float dy = 0f;
            switch (key) {
                case GLFW.GLFW_KEY_LEFT -> dx = -step;
                case GLFW.GLFW_KEY_RIGHT -> dx = step;
                case GLFW.GLFW_KEY_UP -> dy = -step;
                case GLFW.GLFW_KEY_DOWN -> dy = step;
                default -> {
                    return false;
                }
            }
            float hudW = ctx.resolveHudWidth(mc);
            float hudH = ctx.resolveHudHeight(mc);
            float nx = GuiContext.clamp(selectedHud.getPixelX(hudW) + dx, 0f, Math.max(0f, hudW - selectedHud.getScaledWidth()));
            float ny = GuiContext.clamp(selectedHud.getPixelY(hudH) + dy, 0f, Math.max(0f, hudH - selectedHud.getScaledHeight()));
            selectedHud.setPixelPosition(nx, ny, hudW, hudH);
            snapGuideXs.clear();
            snapGuideYs.clear();
            ctx.saveConfig();
            return true;
        }
        return false;
    }

    boolean onMousePress(MinecraftClient mc, int button, float hudW, float hudH) {
        ctx.lastHudW = hudW;
        ctx.lastHudH = hudH;

        // 1. Inspector Popover takes top priority when open
        if (inspectedHud != null) {
            if (Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, inspX, inspY, inspW, inspH)) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    NumberSetting sc = inspectedHud.getScaleSetting();
                    if (sc != null && Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY,
                            inspScaleTrackX - 6f, inspY + 54f, inspScaleTrackW + 12f, 22f)) {
                        draggingInspectorScale = true;
                        GuiContext.updateSliderFromCursor(sc, inspScaleTrackX, inspScaleTrackW, ctx.hudMouseX);
                        return true;
                    }
                    for (int i = inspectorTargets.size() - 1; i >= 0; i--) {
                        GuiContext.HitAction hit = inspectorTargets.get(i);
                        if (Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                            hit.action().run();
                            return true;
                        }
                    }
                }
                return true;
            }
            // Clicking outside inspector closes it cleanly (fall through if right-clicking another widget)
            inspectedHud = null;
            draggingInspectorScale = false;
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                // Still allow clicking toolbar or dragging another widget immediately
            }
        }

        // 2. Floating Toolbar & Widget Drawer targets
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (int i = toolbarTargets.size() - 1; i >= 0; i--) {
                GuiContext.HitAction hit = toolbarTargets.get(i);
                if (Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().run();
                    return true;
                }
            }
            if (hudDrawerOpen && Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, drawerX, drawerY, drawerW, drawerH)) {
                return true;
            }

            // 3. Per-widget Gear Badges
            for (int i = gearBadgeTargets.size() - 1; i >= 0; i--) {
                GuiContext.HitAction hit = gearBadgeTargets.get(i);
                if (Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().run();
                    return true;
                }
            }
        }

        // 4. Direct HUD Widget Interaction (LMB selects + drags; RMB opens Inspector Popover!)
        for (int i = ctx.hudElements.size() - 1; i >= 0; i--) {
            HudElement el = ctx.hudElements.get(i);
            if (!el.isActive()) {
                continue;
            }
            float ex = el.getPixelX(hudW);
            float ey = el.getPixelY(hudH);
            if (Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, ex, ey, el.getScaledWidth(), el.getScaledHeight())) {
                selectedHud = el;
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    draggingHud = el;
                    hudDragOffsetX = ctx.hudMouseX - ex;
                    hudDragOffsetY = ctx.hudMouseY - ey;
                    hudDrawerOpen = false;
                    ctx.playClick(mc);
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    openInspector(mc, el);
                }
                return true;
            }
        }

        if (hudDrawerOpen) {
            hudDrawerOpen = false;
        }
        return true;
    }

    boolean onChatHudMouseButton(MinecraftClient mc, int button, int action, float hudW, float hudH) {
        ctx.lastHudW = hudW;
        ctx.lastHudH = hudH;
        if (ctx.open || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (action == GLFW.GLFW_RELEASE) {
            if (isChatDragging) {
                isChatDragging = false;
                draggingHud = null;
                snapGuideXs.clear();
                snapGuideYs.clear();
                ctx.saveConfig();
                return true;
            }
            return false;
        }
        if (action == GLFW.GLFW_PRESS) {
            for (int i = ctx.hudElements.size() - 1; i >= 0; i--) {
                HudElement el = ctx.hudElements.get(i);
                if (!el.isActive()) {
                    continue;
                }
                float ex = el.getPixelX(hudW);
                float ey = el.getPixelY(hudH);
                if (Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, ex, ey, el.getScaledWidth(), el.getScaledHeight())) {
                    draggingHud = el;
                    selectedHud = el;
                    isChatDragging = true;
                    hudDragOffsetX = ctx.hudMouseX - ex;
                    hudDragOffsetY = ctx.hudMouseY - ey;
                    return true;
                }
            }
        }
        return false;
    }

    boolean onScroll(double vertical) {
        MinecraftClient mc = MinecraftClient.getInstance();

        // 1. Scroll vertically inside the Widget Drawer when hovered
        if (hudDrawerOpen && Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, drawerX, drawerY, drawerW, drawerH)) {
            drawerTargetScroll = GuiContext.clamp(drawerTargetScroll - (float) vertical * 26f, 0f, drawerMaxScroll);
            drawerScrollActivity = 1f;
            return true;
        }

        // 2. Scroll wheel over open Inspector Popover adjusts inspected widget's scale
        if (inspectedHud != null && Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, inspX, inspY, inspW, inspH)) {
            NumberSetting sc = inspectedHud.getScaleSetting();
            if (sc != null) {
                double delta = vertical > 0 ? sc.getStep() : -sc.getStep();
                sc.setValue(sc.getValue() + delta);
                ctx.saveConfig();
            }
            return true;
        }

        // 3. Scroll wheel scales hovered active HUD widget in exact fbW / resolveHudScale(win) space
        float hudW = ctx.resolveHudWidth(mc);
        float hudH = ctx.resolveHudHeight(mc);
        for (int i = ctx.hudElements.size() - 1; i >= 0; i--) {
            HudElement el = ctx.hudElements.get(i);
            if (!el.isActive()) {
                continue;
            }
            float ex = el.getPixelX(hudW);
            float ey = el.getPixelY(hudH);
            if (Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, ex, ey, el.getScaledWidth(), el.getScaledHeight())) {
                selectedHud = el;
                NumberSetting scaleSetting = el.getScaleSetting();
                if (scaleSetting != null) {
                    double delta = vertical > 0 ? scaleSetting.getStep() : -scaleSetting.getStep();
                    scaleSetting.setValue(scaleSetting.getValue() + delta);
                    ctx.saveConfig();
                }
                return true;
            }
        }
        return true;
    }

    private void exitHudEditor(MinecraftClient mc) {
        ctx.hudEditMode = false;
        resetState();
        ctx.activeTopTab = GuiContext.TAB_MODULES;
        ctx.saveConfig();
        ctx.playClick(mc);
    }

    private void updateDraggedHudPosition(float hudW, float hudH) {
        if (draggingHud == null) {
            return;
        }
        float w = draggingHud.getScaledWidth();
        float h = draggingHud.getScaledHeight();
        float nx = ctx.hudMouseX - hudDragOffsetX;
        float ny = ctx.hudMouseY - hudDragOffsetY;

        snapGuideXs.clear();
        snapGuideYs.clear();

        float centerX = (hudW - w) * 0.5f;
        float centerY = (hudH - h) * 0.5f;
        if (Math.abs(nx - centerX) <= SNAP_TOLERANCE) {
            nx = centerX;
            snapGuideXs.add(hudW * 0.5f);
        } else if (Math.abs(nx - SNAP_EDGE_MARGIN) <= SNAP_TOLERANCE) {
            nx = SNAP_EDGE_MARGIN;
            snapGuideXs.add(SNAP_EDGE_MARGIN);
        } else if (Math.abs((nx + w) - (hudW - SNAP_EDGE_MARGIN)) <= SNAP_TOLERANCE) {
            nx = hudW - SNAP_EDGE_MARGIN - w;
            snapGuideXs.add(hudW - SNAP_EDGE_MARGIN);
        } else if (showAlignmentGrid) {
            float third1 = hudW / 3f;
            float third2 = hudW * 2f / 3f;
            if (Math.abs((nx + w * 0.5f) - third1) <= SNAP_TOLERANCE) {
                nx = third1 - w * 0.5f;
                snapGuideXs.add(third1);
            } else if (Math.abs((nx + w * 0.5f) - third2) <= SNAP_TOLERANCE) {
                nx = third2 - w * 0.5f;
                snapGuideXs.add(third2);
            }
        }

        if (Math.abs(ny - centerY) <= SNAP_TOLERANCE) {
            ny = centerY;
            snapGuideYs.add(hudH * 0.5f);
        } else if (Math.abs(ny - SNAP_EDGE_MARGIN) <= SNAP_TOLERANCE) {
            ny = SNAP_EDGE_MARGIN;
            snapGuideYs.add(SNAP_EDGE_MARGIN);
        } else if (Math.abs((ny + h) - (hudH - SNAP_EDGE_MARGIN)) <= SNAP_TOLERANCE) {
            ny = hudH - SNAP_EDGE_MARGIN - h;
            snapGuideYs.add(hudH - SNAP_EDGE_MARGIN);
        } else if (showAlignmentGrid) {
            float third1 = hudH / 3f;
            float third2 = hudH * 2f / 3f;
            if (Math.abs((ny + h * 0.5f) - third1) <= SNAP_TOLERANCE) {
                ny = third1 - h * 0.5f;
                snapGuideYs.add(third1);
            } else if (Math.abs((ny + h * 0.5f) - third2) <= SNAP_TOLERANCE) {
                ny = third2 - h * 0.5f;
                snapGuideYs.add(third2);
            }
        }

        for (HudElement other : ctx.hudElements) {
            if (other == draggingHud || !other.isActive()) {
                continue;
            }
            float ox = other.getPixelX(hudW);
            float oy = other.getPixelY(hudH);
            float ow = other.getScaledWidth();
            float oh = other.getScaledHeight();

            if (snapGuideXs.isEmpty()) {
                if (Math.abs(nx - ox) <= SNAP_TOLERANCE) {
                    nx = ox;
                    snapGuideXs.add(ox);
                } else if (Math.abs((nx + w) - (ox + ow)) <= SNAP_TOLERANCE) {
                    nx = ox + ow - w;
                    snapGuideXs.add(ox + ow);
                }
            }
            if (snapGuideYs.isEmpty()) {
                if (Math.abs(ny - oy) <= SNAP_TOLERANCE) {
                    ny = oy;
                    snapGuideYs.add(oy);
                } else if (Math.abs((ny + h) - (oy + oh)) <= SNAP_TOLERANCE) {
                    ny = oy + oh - h;
                    snapGuideYs.add(oy + oh);
                }
            }
        }

        if (snapGuideXs.isEmpty()) {
            nx = Math.round(nx / SNAP_GRID_PX) * SNAP_GRID_PX;
        }
        if (snapGuideYs.isEmpty()) {
            ny = Math.round(ny / SNAP_GRID_PX) * SNAP_GRID_PX;
        }

        draggingHud.setPixelPosition(nx, ny, hudW, hudH);
    }

    // -------------------------------------------------------------------------
    // HUD Editor Outlines, Alignment Grid, Scrollable Drawer & Widget Inspector
    // -------------------------------------------------------------------------

    void renderOutlines(NanoVgEngine engine, AetherPalette palette, float hudW, float hudH) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        ctx.lastHudW = hudW;
        ctx.lastHudH = hudH;

        long nowNs = System.nanoTime();
        float dt = lastRenderNs == 0L ? (1f / 60f)
                : GuiContext.clamp((nowNs - lastRenderNs) / 1_000_000_000f, 0.001f, 0.05f);
        lastRenderNs = nowNs;

        toolbarTargets.clear();
        inspectorTargets.clear();
        gearBadgeTargets.clear();

        // 1. Optional Rule-of-Thirds & Center Screen Alignment Grid
        if (ctx.hudEditMode && showAlignmentGrid) {
            renderAlignmentGrid(vg, palette, hudW, hudH);
        }

        // 2. Active magnetic snap lines
        for (float gx : snapGuideXs) {
            Render2D.drawLine(vg, gx, 0f, gx, hudH, 1.0f, AetherPalette.withAlpha(palette.primary, 200));
        }
        for (float gy : snapGuideYs) {
            Render2D.drawLine(vg, 0f, gy, hudW, gy, 1.0f, AetherPalette.withAlpha(palette.primary, 200));
        }

        // 3. Widget outlines, scale tags, selection corners & gear badges
        for (HudElement el : ctx.hudElements) {
            if (!el.isActive()) {
                continue;
            }
            float ex = el.getPixelX(hudW);
            float ey = el.getPixelY(hudH);
            float ew = el.getScaledWidth();
            float eh = el.getScaledHeight();
            boolean dragging = el == draggingHud;
            boolean selected = ctx.hudEditMode && (el == selectedHud || el == inspectedHud);
            boolean hovered = Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, ex - 2f, ey - 20f, ew + 4f, eh + 24f)
                    && Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, ex - 2f, ey - 2f, ew + 22f, eh + 4f);

            int strokeCol = dragging
                    ? palette.primary
                    : (selected ? AetherPalette.withAlpha(palette.primary, 225)
                    : (hovered ? AetherPalette.withAlpha(palette.primary, 190)
                    : AetherPalette.withAlpha(palette.onSurface, 75)));
            Render2D.drawRoundedOutline(vg, ex - 2f, ey - 2f, ew + 4f, eh + 4f, 8f,
                    (dragging || selected) ? 1.5f : 1.0f, strokeCol);

            if (selected) {
                Render2D.drawCornerRect(vg, ex - 3f, ey - 3f, ew + 6f, eh + 6f, 6f, 1.8f, palette.primary);
            }

            if (hovered || dragging || selected) {
                String tag = el.getTitle();
                if (el.getScaleSetting() != null) {
                    tag += String.format(Locale.ROOT, "  %.2fx", el.getElementScale());
                }
                if (selected || dragging) {
                    tag += String.format(Locale.ROOT, "  [%d,%d]", Math.round(ex), Math.round(ey));
                }
                float tw = Render2D.measureTextBold(vg, tag, 8.0f) + 12f;
                float ty = ey > 22f ? ey - 19f : ey + eh + 4f;
                float tx = GuiContext.clamp(ex, 4f, Math.max(4f, hudW - tw - 22f));
                Render2D.drawRoundedRect(vg, tx, ty, tw, 15f, 4.5f, palette.darkMode ? 0xE014161F : 0xF0FFFFFF);
                Render2D.drawTextBold(vg, tag, tx + tw * 0.5f, ty + 7.5f, 8.0f,
                        palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

                // Clickable Gear Badge right next to the widget tag in HUD Edit Mode
                if (ctx.hudEditMode) {
                    float gx = tx + tw + 3f;
                    boolean gearHov = Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, gx, ty, 16f, 15f);
                    Render2D.drawRoundedRect(vg, gx, ty, 16f, 15f, 4.5f,
                            gearHov || el == inspectedHud ? palette.primary : (palette.darkMode ? 0xE014161F : 0xF0FFFFFF));
                    Render2D.drawIcon(vg, IconType.GEAR, gx + 8f, ty + 7.5f, 9.2f,
                            gearHov || el == inspectedHud ? palette.onPrimary : palette.onSurface);
                    gearBadgeTargets.add(new GuiContext.HitAction(gx, ty, 16f, 15f, () -> {
                        if (inspectedHud == el) {
                            closeInspector(mc);
                        } else {
                            openInspector(mc, el);
                        }
                    }));
                }
            }
        }

        if (!ctx.hudEditMode) {
            return;
        }

        // 4. Floating HUD Editor Top Toolbar
        renderFloatingToolbar(engine, palette, mc, hudW, hudH, dt);

        // 5. Inline Per-Widget Inspector Popover
        if (inspectedHud != null) {
            renderInspectorPopover(engine, palette, mc, inspectedHud, hudW, hudH, dt);
        }
    }

    private void renderAlignmentGrid(long vg, AetherPalette palette, float hudW, float hudH) {
        int thirdCol = AetherPalette.withAlpha(palette.onSurface, palette.darkMode ? 28 : 34);
        int centerCol = AetherPalette.withAlpha(palette.primary, palette.darkMode ? 76 : 92);

        float t1x = hudW / 3f;
        float t2x = hudW * 2f / 3f;
        float t1y = hudH / 3f;
        float t2y = hudH * 2f / 3f;
        Render2D.drawLine(vg, t1x, 0f, t1x, hudH, 0.8f, thirdCol);
        Render2D.drawLine(vg, t2x, 0f, t2x, hudH, 0.8f, thirdCol);
        Render2D.drawLine(vg, 0f, t1y, hudW, t1y, 0.8f, thirdCol);
        Render2D.drawLine(vg, 0f, t2y, hudW, t2y, 0.8f, thirdCol);

        float cx = hudW * 0.5f;
        float cy = hudH * 0.5f;
        Render2D.drawLine(vg, cx, 0f, cx, hudH, 0.9f, centerCol);
        Render2D.drawLine(vg, 0f, cy, hudW, cy, 0.9f, centerCol);
        Render2D.drawCircleOutline(vg, cx, cy, 6f, 1.0f, centerCol);

        int dotCol = AetherPalette.withAlpha(palette.primary, 110);
        Render2D.drawCircle(vg, t1x, t1y, 2.0f, dotCol);
        Render2D.drawCircle(vg, t2x, t1y, 2.0f, dotCol);
        Render2D.drawCircle(vg, t1x, t2y, 2.0f, dotCol);
        Render2D.drawCircle(vg, t2x, t2y, 2.0f, dotCol);
    }

    private void renderFloatingToolbar(
            NanoVgEngine engine,
            AetherPalette palette,
            MinecraftClient mc,
            float hudW, float hudH,
            float dt
    ) {
        long vg = engine.handle();
        float tbW = 368f;
        float tbH = 34f;
        float tbX = (hudW - tbW) * 0.5f;
        float tbY = 12f;

        Render2D.drawLiquidGlassPanel(engine, tbX, tbY, tbW, tbH, 10f, hudW, hudH, palette, 0.88f,
                ctx.hudMouseX, ctx.hudMouseY, 0.35f, true);

        float btnY = tbY + 5f;
        float btnH = 24f;

        // 1. Scrollable Widgets Drawer Toggle
        int activeWidgets = 0;
        for (HudElement el : ctx.hudElements) {
            if (el.isActive()) {
                activeWidgets++;
            }
        }
        float drawerBtnW = 120f;
        float drawerBtnX = tbX + 6f;
        String widgetsLbl = I18n.tr("Виджеты ", "Widgets ") + activeWidgets + "/" + ctx.hudElements.size()
                + (hudDrawerOpen ? " ▴" : " ▾");
        ctx.drawActionButtonAtCursor(vg, palette, drawerBtnX, btnY, drawerBtnW, btnH,
                widgetsLbl, hudDrawerOpen, false, ctx.hudMouseX, ctx.hudMouseY);
        toolbarTargets.add(new GuiContext.HitAction(drawerBtnX, btnY, drawerBtnW, btnH, () -> {
            hudDrawerOpen = !hudDrawerOpen;
            if (hudDrawerOpen) {
                inspectedHud = null;
            }
            ctx.playClick(mc);
        }));

        // 2. Rule-of-Thirds & Center Grid Toggle
        float gridBtnW = 48f;
        float gridBtnX = drawerBtnX + drawerBtnW + 5f;
        boolean gridHov = Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, gridBtnX, btnY, gridBtnW, btnH);
        Render2D.drawGlassChip(vg, I18n.tr("Сетка", "Grid"), IconType.GRID,
                gridBtnX, btnY, gridBtnW, btnH, 7f, showAlignmentGrid, gridHov ? 1f : 0f, palette);
        toolbarTargets.add(new GuiContext.HitAction(gridBtnX, btnY, gridBtnW, btnH, () -> {
            showAlignmentGrid = !showAlignmentGrid;
            ctx.playClick(mc);
        }));

        // 3. Reset Positions
        float resetBtnW = 104f;
        float resetBtnX = gridBtnX + gridBtnW + 5f;
        ctx.drawActionButtonAtCursor(vg, palette, resetBtnX, btnY, resetBtnW, btnH,
                I18n.tr("Сброс позиций", "Reset Layout"), false, false, ctx.hudMouseX, ctx.hudMouseY);
        toolbarTargets.add(new GuiContext.HitAction(resetBtnX, btnY, resetBtnW, btnH, () -> {
            for (HudElement el : ctx.hudElements) {
                el.resetPosition();
            }
            ctx.saveConfig();
            ctx.playClick(mc);
            ToastManager.get().push("HUD", I18n.tr("Позиции сброшены", "Layout reset"), palette.primary, 2.0f);
        }));

        // 4. Done
        float doneBtnX = resetBtnX + resetBtnW + 5f;
        float doneBtnW = tbW - (doneBtnX - tbX) - 6f;
        ctx.drawActionButtonAtCursor(vg, palette, doneBtnX, btnY, doneBtnW, btnH,
                I18n.tr("Готово", "Done"), true, false, ctx.hudMouseX, ctx.hudMouseY);
        toolbarTargets.add(new GuiContext.HitAction(doneBtnX, btnY, doneBtnW, btnH, () -> exitHudEditor(mc)));

        // Subtle bottom hint pill (includes RMB Inspector & Arrow micro-nudge!)
        String hint = I18n.tr(
                "ЛКМ: двигать · Колесо: масштаб · ПКМ/⚙: инспектор · Стрелки: 1px (Shift=8px) · Esc: назад",
                "LMB: Move · Wheel: Scale · RMB/⚙: Inspector · Arrows: 1px (Shift=8px) · Esc: Back"
        );
        float hw = Math.min(hudW - 24f, Render2D.measureText(vg, hint, 8.2f) + 20f);
        float hx = (hudW - hw) * 0.5f;
        float hy = tbY + tbH + 6f;
        Render2D.drawRoundedRect(vg, hx, hy, hw, 18f, 6f, palette.darkMode ? 0xBE12141C : 0xDCFFFFFF);
        Render2D.pushScissor(vg, hx + 6f, hy, hw - 12f, 18f);
        Render2D.drawText(vg, hint, hudW * 0.5f, hy + 9f, 8.2f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        // Scrollable Widgets Toggle Drawer (fits all 23+ widgets on any resolution)
        if (hudDrawerOpen) {
            renderScrollableWidgetDrawer(engine, palette, mc, tbX, tbY + tbH + 28f, tbW, hudW, hudH, dt);
        }
    }

    private void renderScrollableWidgetDrawer(
            NanoVgEngine engine,
            AetherPalette palette,
            MinecraftClient mc,
            float x, float y, float w,
            float hudW, float hudH,
            float dt
    ) {
        long vg = engine.handle();
        int cols = 2;
        int rows = (ctx.hudElements.size() + 1) / 2;
        float cellH = 25f;
        float rowStep = cellH + 4f;
        float contentH = rows * rowStep + 4f;
        float maxPanelH = Math.max(120f, Math.min(contentH + 12f, hudH - y - 16f));

        drawerX = x;
        drawerY = y;
        drawerW = w;
        drawerH = maxPanelH;

        float viewportY = y + 6f;
        float viewportH = maxPanelH - 12f;
        drawerMaxScroll = Math.max(0f, contentH - viewportH);
        drawerTargetScroll = GuiContext.clamp(drawerTargetScroll, 0f, drawerMaxScroll);
        drawerCurrentScroll += (drawerTargetScroll - drawerCurrentScroll) * Math.min(1f, dt * 16f);
        if (Math.abs(drawerTargetScroll - drawerCurrentScroll) < 0.25f) {
            drawerCurrentScroll = drawerTargetScroll;
        }
        drawerScrollActivity = Math.max(0f, drawerScrollActivity - dt * 1.4f);

        Render2D.drawLiquidGlassPanel(engine, x, y, w, maxPanelH, 10f, hudW, hudH, palette, 0.92f,
                ctx.hudMouseX, ctx.hudMouseY, 0.25f, true);

        float cellW = (w - 24f) * 0.5f;
        Render2D.pushScissor(vg, x + 4f, viewportY, w - 8f, viewportH);

        for (int i = 0; i < ctx.hudElements.size(); i++) {
            HudElement el = ctx.hudElements.get(i);
            int c = i % cols;
            int r = i / cols;
            float cx = x + 8f + c * (cellW + 4f);
            float cy = viewportY + r * rowStep - drawerCurrentScroll;
            if (cy + cellH < viewportY - 2f || cy > viewportY + viewportH + 2f) {
                continue;
            }

            boolean active = el.isActive();
            float clampedTop = Math.max(cy, viewportY);
            float clampedBot = Math.min(cy + cellH, viewportY + viewportH);
            boolean visibleHit = clampedBot > clampedTop + 0.5f;
            boolean hov = visibleHit && Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY,
                    cx, clampedTop, cellW, clampedBot - clampedTop);

            int fill = active
                    ? AetherPalette.withAlpha(palette.primary, hov ? 60 : 40)
                    : (hov ? (palette.darkMode ? 0x1AFFFFFF : 0x16000000) : (palette.darkMode ? 0x0CFFFFFF : 0x0A000000));
            Render2D.drawRoundedRect(vg, cx, cy, cellW, cellH, 6f, fill);
            Render2D.drawCircle(vg, cx + 10f, cy + cellH * 0.5f, 3.2f, active ? palette.primary : 0x668E95A8);

            float gearZoneW = 20f;
            Render2D.pushScissor(vg, cx + 18f, cy, Math.max(20f, cellW - 22f - gearZoneW), cellH);
            Render2D.drawText(vg, el.getTitle(), cx + 19f, cy + cellH * 0.5f, 8.5f,
                    active ? palette.onSurface : palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            // Mini gear button on right of each drawer cell to open Inspector directly
            float gx = cx + cellW - gearZoneW;
            boolean gearHov = visibleHit && Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY,
                    gx, clampedTop, gearZoneW, clampedBot - clampedTop);
            Render2D.drawIcon(vg, IconType.GEAR, gx + gearZoneW * 0.5f, cy + cellH * 0.5f, 9.2f,
                    gearHov ? palette.primary : AetherPalette.withAlpha(palette.onSurfaceVariant, 175));

            if (visibleHit) {
                float hitH = clampedBot - clampedTop;
                toolbarTargets.add(new GuiContext.HitAction(cx, clampedTop, cellW - gearZoneW, hitH, () -> {
                    boolean next = !el.isActive();
                    el.setActive(next);
                    if (next) {
                        selectedHud = el;
                    }
                    ctx.saveConfig();
                    ctx.playToggle(mc, next);
                }));
                toolbarTargets.add(new GuiContext.HitAction(gx, clampedTop, gearZoneW, hitH, () -> {
                    if (!el.isActive()) {
                        el.setActive(true);
                        ctx.saveConfig();
                    }
                    openInspector(mc, el);
                }));
            }
        }

        Render2D.popScissor(vg);
        GuiContext.drawScrollbar(vg, x + w - 4.5f, viewportY + 2f, viewportH - 4f,
                contentH, viewportH, drawerCurrentScroll, drawerMaxScroll, drawerScrollActivity, palette);
    }

    private void renderInspectorPopover(
            NanoVgEngine engine,
            AetherPalette palette,
            MinecraftClient mc,
            HudElement el,
            float hudW, float hudH,
            float dt
    ) {
        long vg = engine.handle();
        inspectorSpring.setTarget(1f);
        inspectorSpring.update(dt);
        float prog = GuiContext.clamp(inspectorSpring.getPos(), 0f, 1.05f);

        NumberSetting scaleSetting = el.getScaleSetting();
        Setting<?> quickSetting = resolvePrimaryWidgetOption(el.getId());

        inspW = 220f;
        inspH = 96f + (scaleSetting != null ? 32f : 0f) + (quickSetting != null ? 28f : 0f);

        float ex = el.getPixelX(hudW);
        float ey = el.getPixelY(hudH);
        float ew = el.getScaledWidth();
        float px = ex + ew + 10f;
        if (px + inspW > hudW - 10f) {
            px = ex - inspW - 10f;
        }
        inspX = GuiContext.clamp(px, 10f, Math.max(10f, hudW - inspW - 10f));
        inspY = GuiContext.clamp(ey, 10f, Math.max(10f, hudH - inspH - 10f));

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, GuiContext.clamp(prog, 0f, 1f));
        float popScale = 0.94f + 0.06f * prog;
        NanoVG.nvgTranslate(vg, inspX + inspW * 0.5f, inspY + inspH * 0.5f);
        NanoVG.nvgScale(vg, popScale, popScale);
        NanoVG.nvgTranslate(vg, -(inspX + inspW * 0.5f), -(inspY + inspH * 0.5f));

        Render2D.drawLiquidGlassPanel(engine, inspX, inspY, inspW, inspH, 10f, hudW, hudH, palette, 0.93f,
                ctx.hudMouseX, ctx.hudMouseY, 0.30f, true);

        // Header: Widget Title + Close button
        Render2D.pushScissor(vg, inspX + 10f, inspY + 4f, inspW - 36f, 22f);
        Render2D.drawTextBold(vg, el.getTitle(), inspX + 10f, inspY + 15f, 9.8f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        float closeX = inspX + inspW - 24f;
        boolean closeHov = Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, closeX, inspY + 5f, 18f, 18f);
        Render2D.drawRoundedRect(vg, closeX, inspY + 5f, 18f, 18f, 5f,
                closeHov ? AetherPalette.withAlpha(0xFFF43F5E, 46) : 0x00000000);
        Render2D.drawTextBold(vg, "×", closeX + 9f, inspY + 14f, 11f,
                closeHov ? 0xFFF43F5E : palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        inspectorTargets.add(new GuiContext.HitAction(closeX, inspY + 5f, 18f, 18f, () -> closeInspector(mc)));

        Render2D.drawLine(vg, inspX + 8f, inspY + 26f, inspX + inspW - 8f, inspY + 26f, 0.7f, palette.outline);

        float rowY = inspY + 31f;

        // Row 1: Visible toggle switch
        boolean active = el.isActive();
        Render2D.drawText(vg, I18n.tr("Отображать виджет", "Widget Active"), inspX + 10f, rowY + 10f, 8.8f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        ctx.drawPillSwitch(vg, inspX + inspW - 36f, rowY + 3f, 26f, 14f, active ? 1f : 0f, palette);
        inspectorTargets.add(new GuiContext.HitAction(inspX + 8f, rowY, inspW - 16f, 20f, () -> {
            boolean next = !el.isActive();
            el.setActive(next);
            ctx.saveConfig();
            ctx.playToggle(mc, next);
            if (!next) {
                ToastManager.get().push(el.getTitle(), I18n.tr("Виджет скрыт", "Widget hidden"), 0xFF8E95A8, 1.6f);
            }
        }));
        rowY += 24f;

        // Row 2: Scale Slider + 1.0x Reset Pill
        if (scaleSetting != null) {
            String scTxt = String.format(Locale.ROOT, "%.2fx", scaleSetting.getValue());
            Render2D.drawText(vg, I18n.tr("Масштаб: ", "Scale: ") + scTxt, inspX + 10f, rowY + 6f, 8.3f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            float oneX = inspX + inspW - 42f;
            boolean oneHov = Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, oneX, rowY - 1f, 32f, 15f);
            Render2D.drawRoundedRect(vg, oneX, rowY - 1f, 32f, 15f, 4.5f,
                    oneHov ? AetherPalette.withAlpha(palette.primary, 48) : (palette.darkMode ? 0x16FFFFFF : 0x14000000));
            Render2D.drawTextBold(vg, "1.0x", oneX + 16f, rowY + 6.5f, 7.8f,
                    oneHov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            inspectorTargets.add(new GuiContext.HitAction(oneX, rowY - 1f, 32f, 15f, () -> {
                scaleSetting.setValue(1.0);
                ctx.saveConfig();
                ctx.playClick(mc);
            }));

            inspScaleTrackX = inspX + 12f;
            inspScaleTrackW = inspW - 24f;
            float trackY = rowY + 19f;
            float ratio = GuiContext.clamp(
                    (float) ((scaleSetting.getValue() - scaleSetting.getMin())
                            / Math.max(1e-6, scaleSetting.getMax() - scaleSetting.getMin())),
                    0f, 1f
            );
            Render2D.drawRoundedRect(vg, inspScaleTrackX, trackY, inspScaleTrackW, 4f, 2f,
                    palette.darkMode ? 0x26FFFFFF : 0x24000000);
            Render2D.drawRoundedRect(vg, inspScaleTrackX, trackY, Math.max(4f, inspScaleTrackW * ratio), 4f, 2f, palette.primary);
            float kx = inspScaleTrackX + inspScaleTrackW * ratio;
            Render2D.drawCircle(vg, kx, trackY + 2f, 5.0f, 0xFFFFFFFF);
            Render2D.drawCircleOutline(vg, kx, trackY + 2f, 5.0f, 1.3f, palette.primary);
            rowY += 31f;
        }

        // Row 3: Quick inline widget style/toggle option if available
        if (quickSetting != null) {
            boolean qHov = Render2D.isHovered(ctx.hudMouseX, ctx.hudMouseY, inspX + 8f, rowY, inspW - 16f, 22f);
            Render2D.drawRoundedRect(vg, inspX + 8f, rowY, inspW - 16f, 22f, 6f,
                    qHov ? (palette.darkMode ? 0x1AFFFFFF : 0x16000000) : (palette.darkMode ? 0x10FFFFFF : 0x0C000000));
            String valLbl = quickSetting instanceof ModeSetting ms
                    ? ms.getDisplayValue()
                    : (quickSetting instanceof BooleanSetting bs ? (bs.isEnabled() ? "ON" : "OFF") : "");
            Render2D.pushScissor(vg, inspX + 13f, rowY, inspW - 82f, 22f);
            Render2D.drawText(vg, quickSetting.getName(), inspX + 14f, rowY + 11f, 8.3f,
                    palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            Render2D.drawTextBold(vg, valLbl, inspX + inspW - 14f, rowY + 11f, 8.2f,
                    palette.primary, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            final float qY = rowY;
            inspectorTargets.add(new GuiContext.HitAction(inspX + 8f, qY, inspW - 16f, 22f, () -> {
                if (quickSetting instanceof ModeSetting ms) {
                    ms.cycle(1);
                } else if (quickSetting instanceof BooleanSetting bs) {
                    bs.toggle();
                }
                ctx.saveConfig();
                ctx.playClick(mc);
            }));
            rowY += 27f;
        }

        // Row 4: Bottom action buttons (Reset Pos | Widget Settings ->)
        float btnW = (inspW - 22f) * 0.5f;
        float btnH = 22f;
        float b1X = inspX + 8f;
        float b2X = b1X + btnW + 6f;
        ctx.drawActionButtonAtCursor(vg, palette, b1X, rowY + 2f, btnW, btnH,
                I18n.tr("Сброс поз.", "Reset Pos"), false, false, ctx.hudMouseX, ctx.hudMouseY);
        inspectorTargets.add(new GuiContext.HitAction(b1X, rowY + 2f, btnW, btnH, () -> {
            el.resetPosition();
            ctx.saveConfig();
            ctx.playClick(mc);
        }));

        ctx.drawActionButtonAtCursor(vg, palette, b2X, rowY + 2f, btnW, btnH,
                I18n.tr("Настройки →", "Settings →"), true, false, ctx.hudMouseX, ctx.hudMouseY);
        inspectorTargets.add(new GuiContext.HitAction(b2X, rowY + 2f, btnW, btnH, () -> openFullWidgetSettings(mc, el)));

        NanoVG.nvgRestore(vg);
    }

    private Setting<?> resolvePrimaryWidgetOption(String widgetId) {
        if (widgetId == null) {
            return null;
        }
        HudModule h = ctx.moduleManager.hud;
        return switch (widgetId) {
            case "watermark" -> h.watermarkStyle;
            case "coords" -> h.coordsLayout;
            case "keystrokes" -> h.keystrokesShowCps;
            case "armor" -> h.armorStyle;
            case "arraylist" -> h.hideSystemModules;
            case "targethud" -> ctx.moduleManager.targetHud.cardStyle;
            case "potions" -> h.potionsLayout;
            case "cooldowns" -> h.cooldownsRadialRing;
            case "dynamic_island" -> h.islandShowMedia;
            case "session_stats" -> h.sessionShowCombat;
            case "media_player" -> h.mediaShowEqualizer;
            case "item_counter" -> h.itemCounterLayout;
            case "clock_memory" -> h.clock24h;
            case "stopwatch" -> h.stopwatchShowMillis;
            default -> null;
        };
    }

    private void openFullWidgetSettings(MinecraftClient mc, HudElement el) {
        String id = el.getId();
        resetState();
        ctx.hudEditMode = false;
        if ("targethud".equals(id)) {
            ctx.openModuleSettings(mc, ctx.moduleManager.targetHud);
            return;
        }
        Module hudMod = ctx.moduleManager.hud;
        Setting<?> opt = resolvePrimaryWidgetOption(id);
        String focusId = opt != null ? opt.getId()
                : (el.getScaleSetting() != null ? el.getScaleSetting().getId() : null);
        ctx.openModuleSettingsFocused(mc, hudMod, focusId);
    }
}
