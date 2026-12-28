package dev.aetherclient.client.gui;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.Render2D.IconType;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;

import java.util.List;

/**
 * Minimalist Material You + Liquid Glass ClickGUI orchestrator coordinating dedicated
 * cohesive views ({@link ModulesView}, {@link ModuleSettingsView}, {@link HudEditorOverlay},
 * {@link ThemeTab}, {@link WaypointsTab}, {@link ConfigsTab}, {@link FriendsTab}, {@link InfoTab},
 * and {@link CommandPaletteOverlay}).
 */
public final class ClickGuiController {
    private static final float OPEN_DURATION_SEC = 0.34f;
    private static final float CLOSE_DURATION_SEC = 0.24f;

    private final GuiContext ctx;
    private final ModuleSettingsView settingsView;
    private final ModulesView modulesView;
    private final HudEditorOverlay hudEditor;
    private final ThemeTab themeTab;
    private final WaypointsTab waypointsTab;
    private final ConfigsTab configsTab;
    private final FriendsTab friendsTab;
    private final InfoTab infoTab;
    private final CommandPaletteOverlay commandPalette;

    private final Spring tabPillXSpring = new Spring(300f, 27f);
    private final Spring tabPillWSpring = new Spring(300f, 27f);
    private boolean tabSpringsInitialized = false;
    private final float[] tabHoverAnim = new float[GuiContext.TAB_COUNT];

    public ClickGuiController(
            ModuleManager moduleManager,
            ConfigManager configManager,
            List<HudElement> hudElements,
            SoundEngine soundEngine,
            Runnable unloadCallback
    ) {
        this.ctx = new GuiContext(moduleManager, configManager, hudElements, soundEngine, unloadCallback);
        this.settingsView = new ModuleSettingsView(ctx);
        this.modulesView = new ModulesView(ctx, settingsView);
        this.hudEditor = new HudEditorOverlay(ctx);
        this.themeTab = new ThemeTab(ctx);
        this.waypointsTab = new WaypointsTab(ctx);
        this.configsTab = new ConfigsTab(ctx);
        this.friendsTab = new FriendsTab(ctx);
        this.infoTab = new InfoTab(ctx);
        this.commandPalette = new CommandPaletteOverlay(ctx);
    }

    public boolean isOpen() {
        return ctx.open;
    }

    public boolean isCapturingTextOrBind() {
        return ctx.open && (ctx.focusedInput != GuiContext.FOCUS_NONE
                || ctx.listeningKeybind != null
                || commandPalette.isOpen());
    }

    public boolean isHudEditMode() {
        return ctx.open && ctx.hudEditMode;
    }

    public boolean isVisibleOrAnimating() {
        return ctx.open || ctx.rawOpen > 0.004f;
    }

    public float getBlurFactor() {
        return ctx.openAnim;
    }

    public void open(MinecraftClient mc) {
        openMenu(mc);
    }

    public void close(MinecraftClient mc) {
        closeMenu(mc, true);
    }

    public void toggle(MinecraftClient mc) {
        if (ctx.open) {
            closeMenu(mc, true);
        } else if (mc == null || mc.currentScreen == null) {
            openMenu(mc);
        }
    }

    private void openMenu(MinecraftClient mc) {
        ctx.open = true;
        ctx.hudEditMode = false;
        hudEditor.resetState();
        commandPalette.forceClose();
        ctx.focusedInput = GuiContext.FOCUS_NONE;
        ctx.listeningKeybind = null;
        ctx.draggingSlider = null;
        ctx.colorPicker.stopDragging();
        ctx.contextModule = null;
        ctx.unloadArmedUntilMs = 0L;
        ctx.resetTooltip();
        modulesView.triggerStaggerReveal();
        if (mc != null && !(mc.currentScreen instanceof AetherMenuScreen)) {
            mc.setScreen(new AetherMenuScreen(() -> {
                if (ctx.open) {
                    closeMenu(mc, false);
                }
            }));
        }
        ctx.soundEngine.playOpen(mc, ctx.soundsEnabled(), ctx.soundVolume());
    }

    private void closeMenu(MinecraftClient mc, boolean restoreScreen) {
        if (!ctx.open) {
            return;
        }
        ctx.open = false;
        ctx.hudEditMode = false;
        hudEditor.resetState();
        commandPalette.forceClose();
        ctx.focusedInput = GuiContext.FOCUS_NONE;
        ctx.listeningKeybind = null;
        ctx.draggingSlider = null;
        ctx.colorPicker.stopDragging();
        ctx.contextModule = null;
        ctx.unloadArmedUntilMs = 0L;
        ctx.resetTooltip();
        ctx.saveConfig();
        if (restoreScreen && mc != null && mc.currentScreen instanceof AetherMenuScreen) {
            mc.setScreen(null);
        }
        ctx.soundEngine.playClose(mc, ctx.soundsEnabled(), ctx.soundVolume());
    }

    public void forceCloseImmediate(MinecraftClient mc) {
        ctx.open = false;
        ctx.hudEditMode = false;
        ctx.rawOpen = 0f;
        ctx.openAnim = 0f;
        hudEditor.resetState();
        commandPalette.forceClose();
        ctx.focusedInput = GuiContext.FOCUS_NONE;
        ctx.listeningKeybind = null;
        ctx.draggingSlider = null;
        ctx.colorPicker.close();
        ctx.contextModule = null;
        ctx.unloadArmedUntilMs = 0L;
        ctx.resetTooltip();
        if (mc != null && mc.currentScreen instanceof AetherMenuScreen) {
            mc.setScreen(null);
        }
    }

    public void onCursorMove(double uiX, double uiY, double hudX, double hudY, float hudW, float hudH) {
        ctx.mouseX = (float) uiX;
        ctx.mouseY = (float) uiY;
        ctx.hudMouseX = (float) hudX;
        ctx.hudMouseY = (float) hudY;

        if (ctx.draggingSlider != null) {
            GuiContext.updateSliderFromCursor(ctx.draggingSlider, ctx.sliderTrackX, ctx.sliderTrackW, ctx.mouseX);
        }
        ctx.colorPicker.onCursorMove(ctx.mouseX, ctx.mouseY);
        hudEditor.onCursorMove(hudW, hudH);
    }

    public boolean onKey(MinecraftClient mc, int key, int scancode, int modifiers, int action) {
        Integer rawGuiKey = ctx.moduleManager.clickGui.getKeybind().getValue();
        int guiKey = (rawGuiKey == null || rawGuiKey == GLFW.GLFW_KEY_UNKNOWN || rawGuiKey == 0)
                ? GLFW.GLFW_KEY_RIGHT_SHIFT
                : rawGuiKey;

        // Toggle ClickGUI open/close when not capturing a keybind and not typing in an input
        if (action == GLFW.GLFW_PRESS && ctx.listeningKeybind == null
                && ctx.focusedInput == GuiContext.FOCUS_NONE && !commandPalette.isOpen() && key == guiKey) {
            if (ctx.open) {
                closeMenu(mc, true);
            } else if (mc != null && mc.currentScreen == null) {
                openMenu(mc);
            }
            return true;
        }

        if (!ctx.open) {
            return false;
        }

        if (action != GLFW.GLFW_PRESS && action != GLFW.GLFW_REPEAT) {
            return true;
        }

        // Keybind capture mode
        if (ctx.listeningKeybind != null && action == GLFW.GLFW_PRESS) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                ctx.listeningKeybind.setValue(GLFW.GLFW_KEY_UNKNOWN);
            } else {
                ctx.listeningKeybind.setValue(key);
            }
            ctx.listeningKeybind = null;
            ctx.saveConfig();
            ctx.playClick(mc);
            return true;
        }

        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;

        // Universal Ctrl+K Command Palette toggle (works from any tab AND from HUD Editor)
        if (ctrl && key == GLFW.GLFW_KEY_K && action == GLFW.GLFW_PRESS) {
            if (commandPalette.isOpen()) {
                commandPalette.close(mc, true);
            } else {
                hudEditor.resetState();
                commandPalette.open(mc);
            }
            return true;
        }

        // Route all keys to Command Palette while open
        if (commandPalette.isOpen()) {
            return commandPalette.onKey(mc, key, modifiers, action);
        }

        // Ctrl+F focuses quick module search
        if (ctrl && key == GLFW.GLFW_KEY_F && !ctx.hudEditMode) {
            ctx.activeTopTab = GuiContext.TAB_MODULES;
            if (ctx.settingsModule != null) {
                ctx.closeModuleSettings(mc);
            }
            ctx.focusedInput = GuiContext.FOCUS_SEARCH;
            return true;
        }

        // Ctrl+V paste into active text field
        if (ctrl && key == GLFW.GLFW_KEY_V && ctx.focusedInput != GuiContext.FOCUS_NONE) {
            String clip = GuiContext.readClipboard(mc);
            if (clip != null && !clip.isEmpty()) {
                appendToFocusedInput(clip.replace("\r", "").replace("\n", ""));
            }
            return true;
        }

        // HUD Edit Mode keyboard shortcuts (Esc & 1px/8px Arrow micro-nudge)
        if (ctx.hudEditMode) {
            if (hudEditor.onKey(mc, key, modifiers, action)) {
                return true;
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (ctx.contextModule != null) {
                ctx.contextModule = null;
                return true;
            }
            if (ctx.focusedInput != GuiContext.FOCUS_NONE) {
                if (ctx.focusedInput == GuiContext.FOCUS_SEARCH && !ctx.searchQuery.isEmpty()) {
                    ctx.searchQuery = "";
                }
                ctx.focusedInput = GuiContext.FOCUS_NONE;
                return true;
            }
            if (ctx.settingsModule != null) {
                ctx.closeModuleSettings(mc);
                return true;
            }
            closeMenu(mc, true);
            return true;
        }

        if (ctx.focusedInput != GuiContext.FOCUS_NONE) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                backspaceFocusedInput();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                submitFocusedInput(mc);
                return true;
            }
            return true;
        }

        return true;
    }

    public boolean onChar(int codepoint, String str) {
        if (!ctx.open || ctx.listeningKeybind != null) {
            return false;
        }
        if (commandPalette.isOpen()) {
            return commandPalette.onChar(codepoint, str);
        }
        if (ctx.hudEditMode || ctx.focusedInput == GuiContext.FOCUS_NONE) {
            return false;
        }
        if (codepoint < 32 || codepoint == 127) {
            return true;
        }
        String text = (str != null && !str.isEmpty()) ? str : new String(Character.toChars(codepoint));
        appendToFocusedInput(text);
        return true;
    }

    public boolean onMouseButton(
            MinecraftClient mc,
            int button,
            int action,
            float uiW,
            float uiH,
            float hudW,
            float hudH
    ) {
        if (!ctx.open) {
            return false;
        }

        // Keybind capture accepts middle/side mouse buttons
        if (ctx.listeningKeybind != null && action == GLFW.GLFW_PRESS) {
            if (button >= GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                ctx.listeningKeybind.setValue(-100 - button);
                ctx.listeningKeybind = null;
                ctx.saveConfig();
                ctx.playClick(mc);
            } else {
                ctx.listeningKeybind = null;
            }
            return true;
        }

        if (action == GLFW.GLFW_RELEASE) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                boolean hadSliderDrag = ctx.draggingSlider != null;
                boolean hadColorDrag = ctx.colorPicker.stopDragging();
                boolean hadHudDrag = hudEditor.onMouseRelease(button);
                ctx.draggingSlider = null;
                if ((hadSliderDrag || hadColorDrag) && !hadHudDrag) {
                    ctx.saveConfig();
                }
            }
            return true;
        }

        if (action != GLFW.GLFW_PRESS) {
            return true;
        }

        // Command Palette modal captures all mouse clicks while open
        if (commandPalette.isOpen()) {
            return commandPalette.onMousePress(mc, button);
        }

        // HUD Edit Mode mouse interaction
        if (ctx.hudEditMode) {
            return hudEditor.onMousePress(mc, button, hudW, hudH);
        }

        // Context menu takes priority over underlying views
        if (ctx.contextModule != null) {
            if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, ctx.contextX, ctx.contextY, ctx.contextW, ctx.contextH)) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    handleContextMenuClick(mc);
                }
            } else {
                ctx.contextModule = null;
            }
            return true;
        }

        // Unfocus inputs when clicking elsewhere (specific input targets will re-focus)
        ctx.focusedInput = GuiContext.FOCUS_NONE;

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            // Viewport-clamped inline color picker drag zones
            if (ctx.colorPicker.onMousePress(ctx.mouseX, ctx.mouseY)) {
                return true;
            }

            // Viewport-clamped sliders
            for (int i = ctx.sliderBoxes.size() - 1; i >= 0; i--) {
                GuiContext.SliderBox box = ctx.sliderBoxes.get(i);
                if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, box.x(), box.y(), box.w(), box.h())) {
                    ctx.draggingSlider = box.setting();
                    ctx.sliderTrackX = box.trackX();
                    ctx.sliderTrackW = box.trackW();
                    GuiContext.updateSliderFromCursor(box.setting(), box.trackX(), box.trackW(), ctx.mouseX);
                    return true;
                }
            }

            // Standard click targets (last added = top-most priority)
            for (int i = ctx.clickTargets.size() - 1; i >= 0; i--) {
                GuiContext.HitAction hit = ctx.clickTargets.get(i);
                if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().run();
                    return true;
                }
            }

            // Clicking outside modal closes ClickGUI cleanly
            if (!Render2D.isHovered(ctx.mouseX, ctx.mouseY, ctx.pX, ctx.pY, ctx.pW, ctx.pH)) {
                closeMenu(mc, true);
            }
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            for (int i = ctx.rightClickTargets.size() - 1; i >= 0; i--) {
                GuiContext.HitAction hit = ctx.rightClickTargets.get(i);
                if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().run();
                    return true;
                }
            }
            // Fallback slider RMB reset if slider box extends outside row click target
            for (int i = ctx.sliderBoxes.size() - 1; i >= 0; i--) {
                GuiContext.SliderBox box = ctx.sliderBoxes.get(i);
                if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, box.x(), box.y(), box.w(), box.h())) {
                    ctx.resetSettingWithFeedback(mc, box.setting());
                    return true;
                }
            }
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            for (int i = ctx.middleClickTargets.size() - 1; i >= 0; i--) {
                GuiContext.HitAction hit = ctx.middleClickTargets.get(i);
                if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().run();
                    return true;
                }
            }
            return true;
        }

        return true;
    }

    public boolean onChatHudMouseButton(MinecraftClient mc, int button, int action, float hudW, float hudH) {
        return hudEditor.onChatHudMouseButton(mc, button, action, hudW, hudH);
    }

    public boolean onScroll(double vertical) {
        if (!ctx.open) {
            return false;
        }

        if (commandPalette.isOpen()) {
            return commandPalette.onScroll(vertical);
        }

        if (ctx.hudEditMode) {
            return hudEditor.onScroll(vertical);
        }

        // Hovering a slider adjusts it finely by +-1 step
        for (int i = ctx.sliderBoxes.size() - 1; i >= 0; i--) {
            GuiContext.SliderBox box = ctx.sliderBoxes.get(i);
            if (Render2D.isHovered(ctx.mouseX, ctx.mouseY, box.x(), box.y(), box.w(), box.h())) {
                double step = box.setting().getStep() > 0
                        ? box.setting().getStep()
                        : (box.setting().getMax() - box.setting().getMin()) * 0.05;
                box.setting().setValue(box.setting().getValue() + (vertical > 0 ? step : -step));
                ctx.saveConfig();
                return true;
            }
        }

        ctx.targetScroll = GuiContext.clamp(ctx.targetScroll - (float) vertical * 30f, 0f, ctx.maxScroll);
        ctx.scrollActivity = 1f;
        return true;
    }

    // -------------------------------------------------------------------------
    // Main Render Pass (ClickGUI Modal + Context Menu + Tooltips + Command Palette)
    // -------------------------------------------------------------------------

    public void render(NanoVgEngine engine, AetherPalette palette, float screenW, float screenH, float dt) {
        float speed = ctx.open ? (1f / OPEN_DURATION_SEC) : (1f / CLOSE_DURATION_SEC);
        ctx.rawOpen = ctx.open ? Math.min(1f, ctx.rawOpen + dt * speed) : Math.max(0f, ctx.rawOpen - dt * speed);
        ctx.openAnim = ctx.open ? GuiContext.easeOutCubic(ctx.rawOpen) : GuiContext.easeInCubic(ctx.rawOpen);

        if (ctx.rawOpen <= 0.004f || ctx.hudEditMode) {
            return;
        }

        ctx.beginFrame(screenW, screenH, dt);
        long vg = engine.handle();

        // Smooth scroll damping
        ctx.currentScroll += (ctx.targetScroll - ctx.currentScroll) * Math.min(1f, dt * 16f);
        if (Math.abs(ctx.targetScroll - ctx.currentScroll) < 0.25f) {
            ctx.currentScroll = ctx.targetScroll;
        }
        ctx.scrollActivity = Math.max(0f, ctx.scrollActivity - dt * 1.4f);

        ctx.settingsSpring.setTarget(ctx.settingsModule != null ? 1f : 0f);
        ctx.settingsSpring.update(dt);
        ctx.contextSpring.setTarget(ctx.contextModule != null ? 1f : 0f);
        ctx.contextSpring.update(dt);

        // Backdrop subtle dimming
        int dimAlpha = Math.round(ctx.openAnim * (palette.darkMode ? 88f : 42f));
        Render2D.drawRoundedRect(vg, 0f, 0f, screenW, screenH, 0f, dimAlpha << 24);

        ctx.pW = Math.min(720f, Math.max(460f, screenW - 28f));
        ctx.pH = Math.min(468f, Math.max(310f, screenH - 28f));
        ctx.pX = Math.round((screenW - ctx.pW) * 0.5f);
        ctx.pY = Math.round((screenH - ctx.pH) * 0.5f);

        float scale = 0.94f + 0.06f * GuiContext.easeOutBack(ctx.rawOpen);
        float slideY = (1f - ctx.openAnim) * 14f;
        float radius = ctx.moduleManager.clickGui.cornerRadius.asFloat();
        float opacity = ctx.moduleManager.clickGui.glassOpacity.asFloat();

        boolean paletteModalActive = commandPalette.isOpen();
        if (paletteModalActive) {
            ctx.hitsEnabled = false;
        }

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, GuiContext.clamp(ctx.openAnim, 0f, 1f));
        NanoVG.nvgTranslate(vg, ctx.pX + ctx.pW * 0.5f, ctx.pY + ctx.pH * 0.5f + slideY);
        NanoVG.nvgScale(vg, scale, scale);
        NanoVG.nvgTranslate(vg, -(ctx.pX + ctx.pW * 0.5f), -(ctx.pY + ctx.pH * 0.5f));

        // Main Liquid Glass Panel
        Render2D.drawLiquidGlassPanel(
                engine, ctx.pX, ctx.pY, ctx.pW, ctx.pH, radius, screenW, screenH,
                palette, opacity, ctx.mouseX, ctx.mouseY, paletteModalActive ? 0.15f : 0.55f, true
        );

        float headerH = 42f;
        renderTopBar(engine, palette, ctx.pX, ctx.pY, ctx.pW, headerH, dt);
        Render2D.drawLine(vg, ctx.pX + 10f, ctx.pY + headerH, ctx.pX + ctx.pW - 10f, ctx.pY + headerH,
                0.8f, palette.outline);

        float footerH = 22f;
        float contentTop = ctx.pY + headerH + 8f;
        float contentH = ctx.pH - headerH - footerH - 14f;

        switch (ctx.activeTopTab) {
            case GuiContext.TAB_MODULES -> modulesView.render(engine, palette,
                    ctx.pX, contentTop, ctx.pW, contentH, screenW, screenH, dt);
            case GuiContext.TAB_THEME -> themeTab.render(engine, palette,
                    ctx.pX + 12f, contentTop, ctx.pW - 24f, contentH, screenW, screenH, dt);
            case GuiContext.TAB_WAYPOINTS -> waypointsTab.render(engine, palette,
                    ctx.pX + 12f, contentTop, ctx.pW - 24f, contentH);
            case GuiContext.TAB_CONFIGS -> configsTab.render(engine, palette,
                    ctx.pX + 12f, contentTop, ctx.pW - 24f, contentH, screenW, screenH, dt);
            case GuiContext.TAB_FRIENDS -> friendsTab.render(engine, palette,
                    ctx.pX + 12f, contentTop, ctx.pW - 24f, contentH);
            case GuiContext.TAB_INFO -> infoTab.render(engine, palette,
                    ctx.pX + 12f, contentTop, ctx.pW - 24f, contentH);
            default -> modulesView.render(engine, palette,
                    ctx.pX, contentTop, ctx.pW, contentH, screenW, screenH, dt);
        }

        renderStatusFooter(vg, palette, ctx.pX, ctx.pY + ctx.pH - footerH, ctx.pW, footerH);

        if (ctx.contextModule != null || ctx.contextSpring.getPos() > 0.02f) {
            renderContextMenu(engine, palette);
        }

        NanoVG.nvgRestore(vg);

        // Top-layer floating hover tooltip (outside panel transform & scissors)
        if (!paletteModalActive) {
            ctx.renderPendingTooltip(engine, palette, screenW, screenH, dt);
        } else {
            ctx.resetTooltip();
        }

        // Universal Ctrl+K Command Palette Modal
        if (commandPalette.isVisibleOrAnimating()) {
            commandPalette.render(engine, palette, screenW, screenH, dt);
        }
    }

    public void renderHudEditorOutlines(NanoVgEngine engine, AetherPalette palette, float hudW, float hudH) {
        hudEditor.renderOutlines(engine, palette, hudW, hudH);
    }

    private void renderStatusFooter(long vg, AetherPalette palette, float x, float y, float w, float h) {
        Render2D.drawLine(vg, x + 10f, y, x + w - 10f, y, 0.7f, palette.outline);
        float midY = y + h * 0.5f;

        int totalMods = ctx.moduleManager.getModules().size();
        int activeMods = 0;
        for (Module mod : ctx.moduleManager.getModules()) {
            if (mod.isEnabled()) {
                activeMods++;
            }
        }

        // Left: active counter + material indicator
        Render2D.drawCircle(vg, x + 16f, midY, 2.6f, palette.success != 0 ? palette.success : 0xFF34D399);
        String activeTxt = activeMods + "/" + totalMods + " " + I18n.tr("активно", "active");
        Render2D.drawTextBold(vg, activeTxt, x + 23f, midY, 7.6f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        float matX = x + 28f + Render2D.measureTextBold(vg, activeTxt, 7.6f);
        String matName = palette.getGlassMaterial() != null
                ? palette.getGlassMaterial().displayName(!I18n.isEn())
                : "Liquid Glass";
        Render2D.drawText(vg, "  ·  " + matName, matX, midY, 7.5f,
                AetherPalette.withAlpha(palette.onSurfaceVariant, 165),
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        // Right: compact keyboard hints
        String guiKeyLabel = ctx.moduleManager.clickGui.getKeybind().getKeyLabel();
        if (guiKeyLabel == null || guiKeyLabel.isEmpty() || "NONE".equalsIgnoreCase(guiKeyLabel)) {
            guiKeyLabel = "RShift";
        }
        String hints = guiKeyLabel + " " + I18n.tr("меню", "menu")
                + "   ·   Ctrl+K " + I18n.tr("поиск", "spotlight")
                + "   ·   " + I18n.tr("ПКМ сброс / опции", "RMB reset / options");
        Render2D.drawText(vg, hints, x + w - 13f, midY, 7.5f,
                AetherPalette.withAlpha(palette.onSurfaceVariant, 175),
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }

    // -------------------------------------------------------------------------
    // Top Bar (Brand | 7 Spring-Animated Tabs | Search | Ctrl+K | Theme | Unload)
    // -------------------------------------------------------------------------

    private void renderTopBar(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h,
            float dt
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        // Brand mark
        float logoSize = 20f;
        float lx = x + 12f;
        float ly = y + (h - logoSize) * 0.5f;
        Render2D.drawLogo(engine, lx, ly, logoSize, 6f);
        Render2D.drawTextBold(vg, "Aether", lx + logoSize + 7f, y + h * 0.5f, 12.0f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        // Right-side utility buttons (right to left)
        float btnSize = 24f;
        float btnY = y + (h - btnSize) * 0.5f;
        float rightCursor = x + w - 12f;

        // 1. Two-click safety Unload button
        float unloadX = rightCursor - btnSize;
        boolean unloadArmed = System.currentTimeMillis() < ctx.unloadArmedUntilMs;
        boolean unloadHover = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, unloadX, btnY, btnSize, btnSize);
        int unloadBg = unloadArmed
                ? 0xCCF43F5E
                : (unloadHover ? AetherPalette.withAlpha(0xFFF43F5E, 46) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
        int unloadFg = unloadArmed ? 0xFFFFFFFF : (unloadHover ? 0xFFF43F5E : palette.onSurfaceVariant);
        Render2D.drawRoundedRect(vg, unloadX, btnY, btnSize, btnSize, 7f, unloadBg);
        Render2D.drawIcon(vg, IconType.UNLOAD, unloadX + btnSize * 0.5f, btnY + btnSize * 0.5f, 11.5f, unloadFg);
        if (unloadHover) {
            ctx.requestTooltip("top:unload", I18n.tr("Выгрузка Aether", "Unload Aether"),
                    I18n.tr("Двойное нажатие для чистой выгрузки из игры", "Double-click to cleanly unhook from Minecraft"),
                    ctx.mouseX, ctx.mouseY);
        }
        ctx.addClick(unloadX, btnY, btnSize, btnSize, () -> {
            long now = System.currentTimeMillis();
            if (now < ctx.unloadArmedUntilMs) {
                ctx.unloadArmedUntilMs = 0L;
                closeMenu(mc, true);
                if (ctx.unloadCallback != null) {
                    ctx.unloadCallback.run();
                }
            } else {
                ctx.unloadArmedUntilMs = now + 3500L;
                ctx.playClick(mc);
                ToastManager.get().push(
                        I18n.tr("Выгрузка Aether", "Unload Aether"),
                        I18n.tr("Нажмите ещё раз для подтверждения", "Click again to confirm"),
                        0xFFF43F5E, 3.2f
                );
            }
        });
        rightCursor = unloadX - 5f;

        // 2. Theme Dark/Light instant toggle button
        float themeX = rightCursor - btnSize;
        boolean themeHover = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, themeX, btnY, btnSize, btnSize);
        Render2D.drawRoundedRect(vg, themeX, btnY, btnSize, btnSize, 7f,
                themeHover ? AetherPalette.withAlpha(palette.primary, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
        Render2D.drawIcon(vg, IconType.THEME, themeX + btnSize * 0.5f, btnY + btnSize * 0.5f, 11.5f,
                themeHover ? palette.primary : palette.onSurfaceVariant);
        if (themeHover) {
            ctx.requestTooltip("top:theme", I18n.tr("Режим темы", "Theme Mode"),
                    I18n.tr("ЛКМ: Тёмная/Светлая · ПКМ: Галерея тем", "LMB: Dark/Light · RMB: Theme Gallery"),
                    ctx.mouseX, ctx.mouseY);
        }
        ctx.addClick(themeX, btnY, btnSize, btnSize, () -> {
            boolean nextDark = !palette.darkMode;
            ctx.moduleManager.clickGui.syncTheme.setValue(false);
            ctx.moduleManager.clickGui.darkMode.setValue(nextDark);
            ctx.saveConfig();
            ctx.playToggle(mc, nextDark);
        });
        ctx.addClippedRightClick(themeX, btnY, btnSize, btnSize, y, y + h,
                () -> ctx.switchTopTab(mc, GuiContext.TAB_THEME));
        rightCursor = themeX - 5f;

        // 3. Command Palette (Ctrl+K) trigger button
        float cmdX = rightCursor - btnSize;
        boolean cmdHover = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, cmdX, btnY, btnSize, btnSize);
        Render2D.drawRoundedRect(vg, cmdX, btnY, btnSize, btnSize, 7f,
                cmdHover ? AetherPalette.withAlpha(palette.primary, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
        Render2D.drawIcon(vg, IconType.COMMAND, cmdX + btnSize * 0.5f, btnY + btnSize * 0.5f, 11.5f,
                cmdHover ? palette.primary : palette.onSurfaceVariant);
        if (cmdHover) {
            ctx.requestTooltip("top:cmd", I18n.tr("Командная палитра (Ctrl+K)", "Command Palette (Ctrl+K)"),
                    I18n.tr("Мгновенный поиск по всем 77 модулям, настройкам, HUD и пресетам",
                            "Instant search across all 77 modules, settings, HUD widgets & presets"),
                    ctx.mouseX, ctx.mouseY);
        }
        ctx.addClick(cmdX, btnY, btnSize, btnSize, () -> commandPalette.open(mc));
        rightCursor = cmdX - 6f;

        // 4. Compact Search Input
        float searchW = Math.min(116f, Math.max(82f, w - 575f));
        float searchX = rightCursor - searchW;
        float searchH = 24f;
        float searchY = btnY;
        boolean searchHover = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, searchX, searchY, searchW, searchH);
        boolean searchActive = ctx.focusedInput == GuiContext.FOCUS_SEARCH;
        int searchBg = searchActive
                ? (palette.darkMode ? 0x22FFFFFF : 0xCCFFFFFF)
                : (searchHover ? (palette.darkMode ? 0x19FFFFFF : 0xA8FFFFFF) : (palette.darkMode ? 0x11FFFFFF : 0x7AFFFFFF));
        Render2D.drawRoundedRect(vg, searchX, searchY, searchW, searchH, 7f, searchBg);
        Render2D.drawRoundedOutline(vg, searchX + 0.4f, searchY + 0.4f, searchW - 0.8f, searchH - 0.8f, 6.6f, 0.8f,
                searchActive ? AetherPalette.withAlpha(palette.primary, 180) : palette.outline);
        Render2D.drawIcon(vg, IconType.SEARCH, searchX + 10.5f, searchY + searchH * 0.5f, 9.2f,
                searchActive ? palette.primary : palette.onSurfaceVariant);

        Render2D.pushScissor(vg, searchX + 19f, searchY,
                Math.max(10f, searchW - (ctx.searchQuery.isEmpty() ? 23f : 34f)), searchH);
        String displaySearch = ctx.searchQuery.isEmpty() && !searchActive
                ? I18n.tr("Поиск...", "Search...")
                : ctx.searchQuery + (searchActive && ((int) (ctx.timeSec * 2.2f) & 1) == 0 ? "|" : "");
        Render2D.drawText(vg, displaySearch, searchX + 20f, searchY + searchH * 0.5f, 9.0f,
                ctx.searchQuery.isEmpty() && !searchActive ? palette.onSurfaceVariant : palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        if (!ctx.searchQuery.isEmpty()) {
            float clearX = searchX + searchW - 16f;
            Render2D.drawText(vg, "×", clearX + 5f, searchY + searchH * 0.5f, 11f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            ctx.addClick(clearX, searchY, 16f, searchH, () -> {
                ctx.searchQuery = "";
                ctx.targetScroll = 0f;
                ctx.playClick(mc);
            });
        }
        ctx.addClick(searchX, searchY, searchW - (ctx.searchQuery.isEmpty() ? 0f : 16f), searchH, () -> {
            ctx.activeTopTab = GuiContext.TAB_MODULES;
            if (ctx.settingsModule != null) {
                ctx.closeModuleSettings(mc);
            }
            ctx.focusedInput = GuiContext.FOCUS_SEARCH;
            ctx.playClick(mc);
        });

        // 5. Seven Spring-Animated Center Navigation Tabs
        String[] tabLabels = {
                I18n.tr("Модули", "Modules"),
                "HUD",
                I18n.tr("Темы", "Themes"),
                I18n.tr("Метки", "Waypoints"),
                I18n.tr("Конфиги", "Configs"),
                I18n.tr("Друзья", "Friends"),
                I18n.tr("Инфо", "Info")
        };

        float tabsStartX = lx + logoSize + 54f;
        float tabsMaxRight = searchX - 8f;
        float tabY = btnY;
        float tabH = 24f;
        float[] tabXs = new float[GuiContext.TAB_COUNT];
        float[] tabWs = new float[GuiContext.TAB_COUNT];
        float totalTabsW = 0f;
        for (int i = 0; i < GuiContext.TAB_COUNT; i++) {
            float tw = Render2D.measureTextBold(vg, tabLabels[i], 8.9f) + 12f;
            tabWs[i] = tw;
            totalTabsW += tw + (i > 0 ? 2.5f : 0f);
        }
        float availTabsW = Math.max(120f, tabsMaxRight - tabsStartX);
        float compress = totalTabsW > availTabsW ? availTabsW / totalTabsW : 1f;
        float curX = tabsStartX;
        for (int i = 0; i < GuiContext.TAB_COUNT; i++) {
            tabWs[i] *= compress;
            tabXs[i] = curX;
            curX += tabWs[i] + 2.5f * compress;
        }

        // Spring-driven active tab pill
        float targetPillX = tabXs[ctx.activeTopTab];
        float targetPillW = tabWs[ctx.activeTopTab];
        if (!tabSpringsInitialized) {
            tabPillXSpring.snap(targetPillX);
            tabPillWSpring.snap(targetPillW);
            tabSpringsInitialized = true;
        } else {
            tabPillXSpring.setTarget(targetPillX);
            tabPillWSpring.setTarget(targetPillW);
            tabPillXSpring.update(dt);
            tabPillWSpring.update(dt);
        }
        float pillX = tabPillXSpring.getPos();
        float pillW = Math.max(18f, tabPillWSpring.getPos());

        Render2D.drawRoundedRect(vg, pillX, tabY, pillW, tabH, 7f,
                AetherPalette.withAlpha(palette.primary, palette.darkMode ? 48 : 36));
        Render2D.drawRoundedOutline(vg, pillX + 0.4f, tabY + 0.4f, pillW - 0.8f, tabH - 0.8f, 6.6f, 0.8f,
                AetherPalette.withAlpha(palette.primary, 130));

        for (int i = 0; i < GuiContext.TAB_COUNT; i++) {
            final int tabIdx = i;
            float tx = tabXs[i];
            float tw = tabWs[i];
            boolean hovered = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, tx, tabY, tw, tabH);
            tabHoverAnim[i] += ((hovered ? 1f : 0f) - tabHoverAnim[i]) * Math.min(1f, dt * 14f);

            if (i != ctx.activeTopTab && tabHoverAnim[i] > 0.02f) {
                Render2D.drawRoundedRect(vg, tx, tabY, tw, tabH, 7f,
                        AetherPalette.withAlpha(palette.onSurface, Math.round(tabHoverAnim[i] * 18f)));
            }

            int txtCol = i == ctx.activeTopTab
                    ? palette.onSurface
                    : AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onSurface, tabHoverAnim[i]);
            Render2D.pushScissor(vg, tx + 2f, tabY, Math.max(8f, tw - 4f), tabH);
            Render2D.drawTextBold(vg, tabLabels[i], tx + tw * 0.5f, tabY + tabH * 0.5f, 8.9f,
                    txtCol, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            ctx.addClick(tx, tabY, tw, tabH, () -> {
                if (tabIdx == GuiContext.TAB_HUD) {
                    hudEditor.resetState();
                }
                if (tabIdx == GuiContext.TAB_MODULES && ctx.activeTopTab != GuiContext.TAB_MODULES) {
                    modulesView.triggerStaggerReveal();
                }
                ctx.switchTopTab(mc, tabIdx);
            });
        }
    }

    // -------------------------------------------------------------------------
    // Context Menu (Shift+RMB on Module Card)
    // -------------------------------------------------------------------------

    private void renderContextMenu(NanoVgEngine engine, AetherPalette palette) {
        if (ctx.contextModule == null) {
            return;
        }
        long vg = engine.handle();
        float prog = GuiContext.clamp(ctx.contextSpring.getPos(), 0f, 1f);
        if (prog <= 0.02f) {
            return;
        }

        String[] items = {
                ctx.contextModule.isEnabled() ? I18n.tr("Выключить", "Disable") : I18n.tr("Включить", "Enable"),
                I18n.tr("Настройки", "Settings"),
                ctx.contextModule.favorite
                        ? I18n.tr("Убрать из избранного", "Remove Favorite")
                        : I18n.tr("В избранное", "Add Favorite"),
                I18n.tr("Назначить клавишу", "Bind Key"),
                I18n.tr("Сбросить настройки", "Reset Settings")
        };

        float rowH = 24f;
        ctx.contextH = items.length * rowH + 8f;

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, prog);
        int bg = palette.darkMode ? 0xF5151720 : 0xF7FFFFFF;
        Render2D.drawShadow(vg, ctx.contextX, ctx.contextY, ctx.contextW, ctx.contextH, 9f, 14f, 0x66000000);
        Render2D.drawRoundedRect(vg, ctx.contextX, ctx.contextY, ctx.contextW, ctx.contextH, 9f, bg);
        Render2D.drawRoundedOutline(vg, ctx.contextX, ctx.contextY, ctx.contextW, ctx.contextH, 9f, 0.9f,
                AetherPalette.withAlpha(palette.primary, 130));

        for (int i = 0; i < items.length; i++) {
            float ry = ctx.contextY + 4f + i * rowH;
            boolean hov = Render2D.isHovered(ctx.mouseX, ctx.mouseY, ctx.contextX + 4f, ry, ctx.contextW - 8f, rowH);
            if (hov) {
                Render2D.drawRoundedRect(vg, ctx.contextX + 4f, ry, ctx.contextW - 8f, rowH, 6f,
                        AetherPalette.withAlpha(palette.primary, 46));
            }
            Render2D.pushScissor(vg, ctx.contextX + 8f, ry, ctx.contextW - 16f, rowH);
            Render2D.drawText(vg, items[i], ctx.contextX + 12f, ry + rowH * 0.5f, 9.0f,
                    hov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
        }
        NanoVG.nvgRestore(vg);
    }

    private void handleContextMenuClick(MinecraftClient mc) {
        if (ctx.contextModule == null) {
            return;
        }
        float rowH = 24f;
        int idx = (int) Math.floor((ctx.mouseY - (ctx.contextY + 4f)) / rowH);
        if (idx < 0) {
            ctx.contextModule = null;
            return;
        }
        Module m = ctx.contextModule;
        ctx.contextModule = null;
        switch (idx) {
            case 0 -> {
                if (m != ctx.moduleManager.clickGui) {
                    m.toggle();
                    ctx.saveConfig();
                    ctx.playToggle(mc, m.isEnabled());
                }
            }
            case 1 -> ctx.openModuleSettings(mc, m);
            case 2 -> {
                m.favorite = !m.favorite;
                ctx.saveConfig();
                ctx.playClick(mc);
            }
            case 3 -> {
                ctx.listeningKeybind = m.getKeybind();
                ctx.playClick(mc);
            }
            case 4 -> {
                m.resetSettings();
                ctx.saveConfig();
                ctx.playClick(mc);
                ToastManager.get().push(m.getName(), I18n.tr("Настройки сброшены", "Settings reset"), 0xFFF59E0B, 2.0f);
            }
            default -> {
            }
        }
    }

    // -------------------------------------------------------------------------
    // Focused Text Input Helpers
    // -------------------------------------------------------------------------

    private void appendToFocusedInput(String text) {
        switch (ctx.focusedInput) {
            case GuiContext.FOCUS_SEARCH -> {
                if (ctx.searchQuery.length() < 32) {
                    ctx.searchQuery += text;
                    ctx.targetScroll = 0f;
                }
            }
            case GuiContext.FOCUS_CONFIG -> {
                if (ctx.newConfigName.length() < 28) {
                    ctx.newConfigName += text;
                }
            }
            case GuiContext.FOCUS_FRIEND -> {
                if (ctx.newFriendName.length() < 24) {
                    ctx.newFriendName += text;
                }
            }
            case GuiContext.FOCUS_WAYPOINT -> {
                if (ctx.newWaypointName.length() < 28) {
                    ctx.newWaypointName += text;
                }
            }
            default -> {
            }
        }
    }

    private void backspaceFocusedInput() {
        switch (ctx.focusedInput) {
            case GuiContext.FOCUS_SEARCH -> {
                if (!ctx.searchQuery.isEmpty()) {
                    ctx.searchQuery = ctx.searchQuery.substring(0, ctx.searchQuery.length() - 1);
                    ctx.targetScroll = 0f;
                }
            }
            case GuiContext.FOCUS_CONFIG -> {
                if (!ctx.newConfigName.isEmpty()) {
                    ctx.newConfigName = ctx.newConfigName.substring(0, ctx.newConfigName.length() - 1);
                }
            }
            case GuiContext.FOCUS_FRIEND -> {
                if (!ctx.newFriendName.isEmpty()) {
                    ctx.newFriendName = ctx.newFriendName.substring(0, ctx.newFriendName.length() - 1);
                }
            }
            case GuiContext.FOCUS_WAYPOINT -> {
                if (!ctx.newWaypointName.isEmpty()) {
                    ctx.newWaypointName = ctx.newWaypointName.substring(0, ctx.newWaypointName.length() - 1);
                }
            }
            default -> {
            }
        }
    }

    private void submitFocusedInput(MinecraftClient mc) {
        switch (ctx.focusedInput) {
            case GuiContext.FOCUS_CONFIG -> configsTab.saveProfileAction(mc);
            case GuiContext.FOCUS_FRIEND -> friendsTab.addFriendAction(mc);
            case GuiContext.FOCUS_WAYPOINT -> waypointsTab.addCurrentLocationWaypoint(mc);
            default -> ctx.focusedInput = GuiContext.FOCUS_NONE;
        }
    }
}
