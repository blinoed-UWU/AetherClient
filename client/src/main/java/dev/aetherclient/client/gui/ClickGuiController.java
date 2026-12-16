package dev.aetherclient.client.gui;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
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
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Minimalist Material You + Liquid Glass ClickGUI (680x440) and interactive HUD Editor
 * with dedicated module settings view, inline HSB+Alpha+Hex color picker, waypoints manager,
 * profiles manager, friends manager, and live client dashboard.
 */
public final class ClickGuiController {
    private static final float OPEN_DURATION_SEC = 0.34f;
    private static final float CLOSE_DURATION_SEC = 0.24f;
    private static final float SNAP_EDGE_MARGIN = 10f;
    private static final float SNAP_TOLERANCE = 6f;
    private static final float SNAP_GRID_PX = 4f;

    private static final int TAB_MODULES = 0;
    private static final int TAB_HUD = 1;
    private static final int TAB_WAYPOINTS = 2;
    private static final int TAB_CONFIGS = 3;
    private static final int TAB_FRIENDS = 4;
    private static final int TAB_INFO = 5;
    private static final int TAB_COUNT = 6;

    private static final int RAIL_ALL = 0;
    private static final int RAIL_FAVORITES = 1;
    private static final int RAIL_COUNT = 2 + Category.values().length;

    private static final int[] SWATCH_COLORS = {
            0xFF7C5CFF, 0xFF38BDF8, 0xFF10B981, 0xFFF43F5E,
            0xFFF59E0B, 0xFFEC4899, 0xFF6366F1, 0xFFF8FAFC
    };

    private static final int[] HUE_STOPS = {
            0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
            0xFF0000FF, 0xFFFF00FF, 0xFFFF0000
    };

    private final ModuleManager moduleManager;
    private final ConfigManager configManager;
    private final List<HudElement> hudElements;
    private final SoundEngine soundEngine;
    private final Runnable unloadCallback;

    private boolean open = false;
    private boolean hudEditMode = false;
    private boolean hudDrawerOpen = false;
    private float rawOpen = 0f;
    private float openAnim = 0f;
    private float timeSec = 0f;

    private int activeTopTab = TAB_MODULES;
    private float tabPillX = -1f;
    private float tabPillW = 0f;

    private int selectedRail = RAIL_ALL;
    private float railIndicatorY = -1f;
    private final float[] railHoverAnim = new float[RAIL_COUNT];
    private final float[] tabHoverAnim = new float[TAB_COUNT];
    private int lastHoveredRail = -1;
    private Module lastHoveredModule = null;

    // Text inputs (only one focused at a time)
    private static final int FOCUS_NONE = 0;
    private static final int FOCUS_SEARCH = 1;
    private static final int FOCUS_CONFIG = 2;
    private static final int FOCUS_FRIEND = 3;
    private static final int FOCUS_WAYPOINT = 4;
    private int focusedInput = FOCUS_NONE;

    private String searchQuery = "";
    private String newConfigName = "";
    private String newFriendName = "";
    private String newWaypointName = "";

    private long unloadArmedUntilMs = 0L;

    // Scroll state
    private float targetScroll = 0f;
    private float currentScroll = 0f;
    private float maxScroll = 0f;
    private float scrollActivity = 0f;

    // Cursor coordinates
    private float mouseX = 0f;
    private float mouseY = 0f;
    private float hudMouseX = 0f;
    private float hudMouseY = 0f;

    // Active interactions
    private NumberSetting draggingSlider = null;
    private float sliderTrackX = 0f;
    private float sliderTrackW = 1f;
    private KeybindSetting listeningKeybind = null;

    // Dedicated module settings sub-view
    private Module settingsModule = null;
    private final Spring settingsSpring = new Spring(260f, 24f);

    // Inline HSB + Alpha Color Picker
    private ColorSetting expandedColorSetting = null;
    private float pickerH = 0.72f;
    private float pickerS = 0.64f;
    private float pickerB = 1.0f;
    private float pickerA = 1.0f;
    private int draggingColorPart = 0; // 0=none, 1=SV, 2=Hue, 3=Alpha
    private float svBoxX, svBoxY, svBoxW, svBoxH;
    private float hueBarX, hueBarY, hueBarW, hueBarH;
    private float alphaBarX, alphaBarY, alphaBarW, alphaBarH;

    // Context menu (Shift+RMB on module card)
    private Module contextModule = null;
    private float contextX = 0f;
    private float contextY = 0f;
    private float contextW = 148f;
    private float contextH = 0f;
    private final Spring contextSpring = new Spring(240f, 22f);

    // HUD editor dragging & snapping
    private HudElement draggingHud = null;
    private float hudDragOffsetX = 0f;
    private float hudDragOffsetY = 0f;
    private boolean isChatDragging = false;
    private final List<Float> snapGuideXs = new ArrayList<>(4);
    private final List<Float> snapGuideYs = new ArrayList<>(4);

    // Cached panel bounds
    private float pX, pY, pW, pH;
    private float bodyX, bodyY, bodyW, bodyH;

    private record HitAction(float x, float y, float w, float h, Runnable action) {}
    private record SliderBox(NumberSetting setting, float x, float y, float w, float h, float trackX, float trackW) {}

    private final List<HitAction> clickTargets = new ArrayList<>(96);
    private final List<HitAction> rightClickTargets = new ArrayList<>(48);
    private final List<HitAction> middleClickTargets = new ArrayList<>(48);
    private final List<HitAction> hudToolbarTargets = new ArrayList<>(32);
    private final List<SliderBox> sliderBoxes = new ArrayList<>(24);
    private final List<Module> filteredScratch = new ArrayList<>(72);
    private final List<Setting<?>> visibleSettingsScratch = new ArrayList<>(24);

    public ClickGuiController(
            ModuleManager moduleManager,
            ConfigManager configManager,
            List<HudElement> hudElements,
            SoundEngine soundEngine,
            Runnable unloadCallback
    ) {
        this.moduleManager = moduleManager;
        this.configManager = configManager;
        this.hudElements = hudElements;
        this.soundEngine = soundEngine;
        this.unloadCallback = unloadCallback;
    }

    public boolean isOpen() {
        return open;
    }

    public boolean isHudEditMode() {
        return open && hudEditMode;
    }

    public boolean isVisibleOrAnimating() {
        return open || rawOpen > 0.004f;
    }

    public float getBlurFactor() {
        return openAnim;
    }

    private boolean soundsEnabled() {
        return moduleManager.clickGui.uiSounds.isEnabled();
    }

    private float soundVolume() {
        return moduleManager.clickGui.soundVolume.asFloat();
    }

    private void saveConfig() {
        configManager.saveClientConfig(moduleManager, hudElements);
    }

    private void openMenu(MinecraftClient mc) {
        open = true;
        hudEditMode = false;
        hudDrawerOpen = false;
        focusedInput = FOCUS_NONE;
        listeningKeybind = null;
        draggingSlider = null;
        draggingColorPart = 0;
        contextModule = null;
        unloadArmedUntilMs = 0L;
        if (mc != null && !(mc.currentScreen instanceof AetherMenuScreen)) {
            mc.setScreen(new AetherMenuScreen(() -> {
                if (open) {
                    closeMenu(mc, false);
                }
            }));
        }
        soundEngine.playOpen(mc, soundsEnabled(), soundVolume());
    }

    private void closeMenu(MinecraftClient mc, boolean restoreScreen) {
        if (!open) return;
        open = false;
        hudEditMode = false;
        hudDrawerOpen = false;
        focusedInput = FOCUS_NONE;
        listeningKeybind = null;
        draggingSlider = null;
        draggingColorPart = 0;
        draggingHud = null;
        contextModule = null;
        unloadArmedUntilMs = 0L;
        saveConfig();
        if (restoreScreen && mc != null && mc.currentScreen instanceof AetherMenuScreen) {
            mc.setScreen(null);
        }
        soundEngine.playClose(mc, soundsEnabled(), soundVolume());
    }

    public void forceCloseImmediate(MinecraftClient mc) {
        open = false;
        hudEditMode = false;
        hudDrawerOpen = false;
        rawOpen = 0f;
        openAnim = 0f;
        focusedInput = FOCUS_NONE;
        listeningKeybind = null;
        draggingSlider = null;
        draggingColorPart = 0;
        draggingHud = null;
        isChatDragging = false;
        contextModule = null;
        unloadArmedUntilMs = 0L;
        if (mc != null && mc.currentScreen instanceof AetherMenuScreen) {
            mc.setScreen(null);
        }
    }

    public void onCursorMove(double uiX, double uiY, double hudX, double hudY, float hudW, float hudH) {
        this.mouseX = (float) uiX;
        this.mouseY = (float) uiY;
        this.hudMouseX = (float) hudX;
        this.hudMouseY = (float) hudY;

        if (draggingSlider != null) {
            updateSliderFromCursor(draggingSlider, sliderTrackX, sliderTrackW, mouseX);
        }
        if (draggingColorPart != 0 && expandedColorSetting != null) {
            updateColorPickerFromCursor();
        }
        if (draggingHud != null && (hudEditMode || isChatDragging)) {
            updateDraggedHudPosition(hudW, hudH);
        }
    }

    public boolean onKey(MinecraftClient mc, int key, int scancode, int modifiers, int action) {
        int guiKey = moduleManager.clickGui.getKeybind().getValue();
        if (guiKey == GLFW.GLFW_KEY_UNKNOWN || guiKey == 0) {
            guiKey = GLFW.GLFW_KEY_RIGHT_SHIFT;
        }

        // Toggle ClickGUI open/close when not listening for a keybind and not typing
        if (action == GLFW.GLFW_PRESS && listeningKeybind == null && focusedInput == FOCUS_NONE && key == guiKey) {
            if (open) {
                closeMenu(mc, true);
            } else if (mc != null && mc.currentScreen == null) {
                openMenu(mc);
            }
            return true;
        }

        if (!open) {
            return false;
        }

        if (action != GLFW.GLFW_PRESS && action != GLFW.GLFW_REPEAT) {
            return true;
        }

        // Keybind capture mode
        if (listeningKeybind != null && action == GLFW.GLFW_PRESS) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                listeningKeybind.setValue(GLFW.GLFW_KEY_UNKNOWN);
            } else {
                listeningKeybind.setValue(key);
            }
            listeningKeybind = null;
            saveConfig();
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            return true;
        }

        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;

        // Ctrl+F focuses search inside Modules tab
        if (ctrl && key == GLFW.GLFW_KEY_F && !hudEditMode) {
            activeTopTab = TAB_MODULES;
            settingsModule = null;
            expandedColorSetting = null;
            focusedInput = FOCUS_SEARCH;
            return true;
        }

        // Ctrl+V paste into active text field
        if (ctrl && key == GLFW.GLFW_KEY_V && focusedInput != FOCUS_NONE) {
            String clip = readClipboard(mc);
            if (clip != null && !clip.isEmpty()) {
                appendToFocusedInput(clip.replace("\r", "").replace("\n", ""));
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (contextModule != null) {
                contextModule = null;
                return true;
            }
            if (focusedInput != FOCUS_NONE) {
                if (focusedInput == FOCUS_SEARCH && !searchQuery.isEmpty()) {
                    searchQuery = "";
                }
                focusedInput = FOCUS_NONE;
                return true;
            }
            if (hudEditMode) {
                hudEditMode = false;
                hudDrawerOpen = false;
                draggingHud = null;
                activeTopTab = TAB_MODULES;
                saveConfig();
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                return true;
            }
            if (settingsModule != null) {
                settingsModule = null;
                expandedColorSetting = null;
                targetScroll = 0f;
                currentScroll = 0f;
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                return true;
            }
            closeMenu(mc, true);
            return true;
        }

        if (focusedInput != FOCUS_NONE) {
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
        if (!open || hudEditMode || focusedInput == FOCUS_NONE || listeningKeybind != null) {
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
        if (!open) {
            return false;
        }

        // Keybind capture accepts mouse buttons (LMB/RMB ignored if clicking outside? Allow side/middle buttons)
        if (listeningKeybind != null && action == GLFW.GLFW_PRESS) {
            if (button >= GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                listeningKeybind.setValue(-100 - button);
            } else {
                listeningKeybind = null;
                return true;
            }
            listeningKeybind = null;
            saveConfig();
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            return true;
        }

        if (action == GLFW.GLFW_RELEASE) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                boolean hadDrag = draggingSlider != null || draggingColorPart != 0 || draggingHud != null;
                draggingSlider = null;
                draggingColorPart = 0;
                draggingHud = null;
                snapGuideXs.clear();
                snapGuideYs.clear();
                if (hadDrag) {
                    saveConfig();
                }
            }
            return true;
        }

        if (action != GLFW.GLFW_PRESS) {
            return true;
        }

        // HUD Edit Mode mouse interaction
        if (hudEditMode) {
            return handleHudEditMousePress(mc, button, hudW, hudH);
        }

        // Context menu takes absolute input priority (blocks clicks underneath)
        if (contextModule != null) {
            if (Render2D.isHovered(mouseX, mouseY, contextX, contextY, contextW, contextH)) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    handleContextMenuClick(mc);
                }
            } else {
                contextModule = null;
            }
            return true;
        }

        // Unfocus inputs when clicking elsewhere (specific input target will re-focus)
        focusedInput = FOCUS_NONE;

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            // Inline color picker drag zones
            if (expandedColorSetting != null && settingsModule != null) {
                if (Render2D.isHovered(mouseX, mouseY, svBoxX, svBoxY, svBoxW, svBoxH)) {
                    draggingColorPart = 1;
                    updateColorPickerFromCursor();
                    return true;
                }
                if (Render2D.isHovered(mouseX, mouseY, hueBarX, hueBarY - 3f, hueBarW, hueBarH + 6f)) {
                    draggingColorPart = 2;
                    updateColorPickerFromCursor();
                    return true;
                }
                if (Render2D.isHovered(mouseX, mouseY, alphaBarX, alphaBarY - 3f, alphaBarW, alphaBarH + 6f)) {
                    draggingColorPart = 3;
                    updateColorPickerFromCursor();
                    return true;
                }
            }

            // Sliders
            for (int i = sliderBoxes.size() - 1; i >= 0; i--) {
                SliderBox box = sliderBoxes.get(i);
                if (Render2D.isHovered(mouseX, mouseY, box.x, box.y, box.w, box.h)) {
                    draggingSlider = box.setting;
                    sliderTrackX = box.trackX;
                    sliderTrackW = box.trackW;
                    updateSliderFromCursor(box.setting, box.trackX, box.trackW, mouseX);
                    return true;
                }
            }

            // Standard click targets (last added = top-most priority)
            for (int i = clickTargets.size() - 1; i >= 0; i--) {
                HitAction hit = clickTargets.get(i);
                if (Render2D.isHovered(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                    hit.action.run();
                    return true;
                }
            }

            // Clicking outside modal closes ClickGUI cleanly
            if (!Render2D.isHovered(mouseX, mouseY, pX, pY, pW, pH)) {
                closeMenu(mc, true);
            }
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            // RMB on slider resets to default
            for (int i = sliderBoxes.size() - 1; i >= 0; i--) {
                SliderBox box = sliderBoxes.get(i);
                if (Render2D.isHovered(mouseX, mouseY, box.x, box.y, box.w, box.h)) {
                    box.setting.resetToDefault();
                    saveConfig();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                    return true;
                }
            }
            for (int i = rightClickTargets.size() - 1; i >= 0; i--) {
                HitAction hit = rightClickTargets.get(i);
                if (Render2D.isHovered(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                    hit.action.run();
                    return true;
                }
            }
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            for (int i = middleClickTargets.size() - 1; i >= 0; i--) {
                HitAction hit = middleClickTargets.get(i);
                if (Render2D.isHovered(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                    hit.action.run();
                    return true;
                }
            }
            return true;
        }

        return true;
    }

    public boolean onChatHudMouseButton(MinecraftClient mc, int button, int action, float hudW, float hudH) {
        if (open || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (action == GLFW.GLFW_RELEASE) {
            if (isChatDragging) {
                isChatDragging = false;
                draggingHud = null;
                snapGuideXs.clear();
                snapGuideYs.clear();
                saveConfig();
                return true;
            }
            return false;
        }
        if (action == GLFW.GLFW_PRESS) {
            for (int i = hudElements.size() - 1; i >= 0; i--) {
                HudElement el = hudElements.get(i);
                if (!el.isActive()) continue;
                float ex = el.getPixelX(hudW);
                float ey = el.getPixelY(hudH);
                if (Render2D.isHovered(hudMouseX, hudMouseY, ex, ey, el.getScaledWidth(), el.getScaledHeight())) {
                    draggingHud = el;
                    isChatDragging = true;
                    hudDragOffsetX = hudMouseX - ex;
                    hudDragOffsetY = hudMouseY - ey;
                    return true;
                }
            }
        }
        return false;
    }

    public boolean onScroll(double vertical) {
        if (!open) {
            return false;
        }

        // In HUD edit mode, scroll wheel scales the hovered widget cleanly
        if (hudEditMode) {
            MinecraftClient mc = MinecraftClient.getInstance();
            float hudScale = moduleManager.hud.hudScale.asFloat();
            float hudW = mc != null && mc.getWindow() != null ? mc.getWindow().getScaledWidth() / Math.max(0.5f, hudScale) : 1280f;
            float hudH = mc != null && mc.getWindow() != null ? mc.getWindow().getScaledHeight() / Math.max(0.5f, hudScale) : 720f;
            for (int i = hudElements.size() - 1; i >= 0; i--) {
                HudElement el = hudElements.get(i);
                if (!el.isActive()) continue;
                float ex = el.getPixelX(hudW);
                float ey = el.getPixelY(hudH);
                if (Render2D.isHovered(hudMouseX, hudMouseY, ex, ey, el.getScaledWidth(), el.getScaledHeight())) {
                    NumberSetting scaleSetting = el.getScaleSetting();
                    if (scaleSetting != null) {
                        double delta = vertical > 0 ? scaleSetting.getStep() : -scaleSetting.getStep();
                        scaleSetting.setValue(scaleSetting.getValue() + delta);
                        saveConfig();
                    }
                    return true;
                }
            }
            return true;
        }

        // Hovering a slider adjusts it finely by +-1 step
        for (int i = sliderBoxes.size() - 1; i >= 0; i--) {
            SliderBox box = sliderBoxes.get(i);
            if (Render2D.isHovered(mouseX, mouseY, box.x, box.y, box.w, box.h)) {
                double step = box.setting.getStep() > 0 ? box.setting.getStep() : (box.setting.getMax() - box.setting.getMin()) * 0.05;
                box.setting.setValue(box.setting.getValue() + (vertical > 0 ? step : -step));
                saveConfig();
                return true;
            }
        }

        targetScroll = clamp(targetScroll - (float) vertical * 30f, 0f, maxScroll);
        scrollActivity = 1f;
        return true;
    }

    private boolean handleHudEditMousePress(MinecraftClient mc, int button, float hudW, float hudH) {
        // Toolbar & drawer clicks first
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (int i = hudToolbarTargets.size() - 1; i >= 0; i--) {
                HitAction hit = hudToolbarTargets.get(i);
                if (Render2D.isHovered(hudMouseX, hudMouseY, hit.x, hit.y, hit.w, hit.h)) {
                    hit.action.run();
                    return true;
                }
            }
        }

        // Direct HUD widget interaction
        for (int i = hudElements.size() - 1; i >= 0; i--) {
            HudElement el = hudElements.get(i);
            if (!el.isActive()) continue;
            float ex = el.getPixelX(hudW);
            float ey = el.getPixelY(hudH);
            if (Render2D.isHovered(hudMouseX, hudMouseY, ex, ey, el.getScaledWidth(), el.getScaledHeight())) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    draggingHud = el;
                    hudDragOffsetX = hudMouseX - ex;
                    hudDragOffsetY = hudMouseY - ey;
                    hudDrawerOpen = false;
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    el.setActive(false);
                    saveConfig();
                    soundEngine.playToggle(mc, false, soundsEnabled(), soundVolume());
                    ToastManager.get().push(el.getTitle(), I18n.tr("Виджет скрыт", "Widget hidden"), 0xFF8E95A8, 1.8f);
                }
                return true;
            }
        }

        if (hudDrawerOpen) {
            hudDrawerOpen = false;
        }
        return true;
    }

    private void updateDraggedHudPosition(float hudW, float hudH) {
        if (draggingHud == null) return;
        float w = draggingHud.getScaledWidth();
        float h = draggingHud.getScaledHeight();
        float nx = hudMouseX - hudDragOffsetX;
        float ny = hudMouseY - hudDragOffsetY;

        snapGuideXs.clear();
        snapGuideYs.clear();

        // Screen center snap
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
        }

        // Widget-to-widget edge/center alignment
        for (HudElement other : hudElements) {
            if (other == draggingHud || !other.isActive()) continue;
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
    // Main Render Pass (ClickGUI Modal)
    // -------------------------------------------------------------------------

    public void render(NanoVgEngine engine, AetherPalette palette, float screenW, float screenH, float dt) {
        timeSec += dt;
        float speed = open ? (1f / OPEN_DURATION_SEC) : (1f / CLOSE_DURATION_SEC);
        rawOpen = open ? Math.min(1f, rawOpen + dt * speed) : Math.max(0f, rawOpen - dt * speed);
        openAnim = open ? easeOutCubic(rawOpen) : easeInCubic(rawOpen);

        if (rawOpen <= 0.004f || hudEditMode) {
            return;
        }

        long vg = engine.handle();
        clickTargets.clear();
        rightClickTargets.clear();
        middleClickTargets.clear();
        sliderBoxes.clear();

        // Smooth scroll damping
        currentScroll += (targetScroll - currentScroll) * Math.min(1f, dt * 16f);
        if (Math.abs(targetScroll - currentScroll) < 0.25f) {
            currentScroll = targetScroll;
        }
        scrollActivity = Math.max(0f, scrollActivity - dt * 1.4f);

        settingsSpring.setTarget(settingsModule != null ? 1f : 0f);
        settingsSpring.update(dt);
        contextSpring.setTarget(contextModule != null ? 1f : 0f);
        contextSpring.update(dt);

        // Backdrop subtle dimming
        int dimAlpha = Math.round(openAnim * (palette.darkMode ? 88f : 42f));
        Render2D.drawRoundedRect(vg, 0f, 0f, screenW, screenH, 0f, dimAlpha << 24);

        pW = Math.min(680f, Math.max(460f, screenW - 28f));
        pH = Math.min(440f, Math.max(300f, screenH - 28f));
        pX = Math.round((screenW - pW) * 0.5f);
        pY = Math.round((screenH - pH) * 0.5f);

        float scale = 0.94f + 0.06f * easeOutBack(rawOpen);
        float slideY = (1f - openAnim) * 14f;
        float radius = moduleManager.clickGui.cornerRadius.asFloat();
        float opacity = moduleManager.clickGui.glassOpacity.asFloat();

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, clamp(openAnim, 0f, 1f));
        NanoVG.nvgTranslate(vg, pX + pW * 0.5f, pY + pH * 0.5f + slideY);
        NanoVG.nvgScale(vg, scale, scale);
        NanoVG.nvgTranslate(vg, -(pX + pW * 0.5f), -(pY + pH * 0.5f));

        // Main Liquid Glass Panel
        Render2D.drawLiquidGlassPanel(
                engine, pX, pY, pW, pH, radius, screenW, screenH,
                palette, opacity, mouseX, mouseY, 0.55f, true
        );

        float headerH = 42f;
        renderTopBar(engine, palette, pX, pY, pW, headerH, dt);

        // Hairline divider under top bar
        Render2D.drawLine(vg, pX + 10f, pY + headerH, pX + pW - 10f, pY + headerH, 0.8f, palette.outline);

        float contentTop = pY + headerH + 8f;
        float contentH = pH - headerH - 16f;

        switch (activeTopTab) {
            case TAB_MODULES -> renderModulesTab(engine, palette, pX, contentTop, pW, contentH, screenW, screenH, dt);
            case TAB_WAYPOINTS -> renderWaypointsTab(engine, palette, pX + 12f, contentTop, pW - 24f, contentH, screenW, screenH);
            case TAB_CONFIGS -> renderConfigsTab(engine, palette, pX + 12f, contentTop, pW - 24f, contentH, screenW, screenH);
            case TAB_FRIENDS -> renderFriendsTab(engine, palette, pX + 12f, contentTop, pW - 24f, contentH, screenW, screenH);
            case TAB_INFO -> renderInfoTab(engine, palette, pX + 12f, contentTop, pW - 24f, contentH, screenW, screenH);
            default -> renderModulesTab(engine, palette, pX, contentTop, pW, contentH, screenW, screenH, dt);
        }

        // Opaque Context Menu overlay (Shift+RMB)
        if (contextModule != null || contextSpring.getPos() > 0.02f) {
            renderContextMenu(engine, palette);
        }

        NanoVG.nvgRestore(vg);
    }

    // -------------------------------------------------------------------------
    // Top Bar (Single Clean Row: Brand | 6 Tabs | Search | Theme | Unload)
    // -------------------------------------------------------------------------

    private void renderTopBar(NanoVgEngine engine, AetherPalette palette, float x, float y, float w, float h, float dt) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        // Brand mark
        float logoSize = 20f;
        float lx = x + 12f;
        float ly = y + (h - logoSize) * 0.5f;
        Render2D.drawLogo(engine, lx, ly, logoSize, 6f);
        Render2D.drawTextBold(vg, "Aether", lx + logoSize + 7f, y + h * 0.5f, 12.0f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        // Right-side utility buttons (right to left so they never overlap tabs)
        float btnSize = 24f;
        float btnY = y + (h - btnSize) * 0.5f;
        float rightCursor = x + w - 12f;

        // 2-click safety Unload icon button
        float unloadX = rightCursor - btnSize;
        boolean unloadArmed = System.currentTimeMillis() < unloadArmedUntilMs;
        boolean unloadHover = Render2D.isHovered(mouseX, mouseY, unloadX, btnY, btnSize, btnSize);
        int unloadBg = unloadArmed
                ? 0xCCF43F5E
                : (unloadHover ? AetherPalette.withAlpha(0xFFF43F5E, 46) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
        int unloadFg = unloadArmed ? 0xFFFFFFFF : (unloadHover ? 0xFFF43F5E : palette.onSurfaceVariant);
        Render2D.drawRoundedRect(vg, unloadX, btnY, btnSize, btnSize, 7f, unloadBg);
        Render2D.drawIcon(vg, IconType.UNLOAD, unloadX + btnSize * 0.5f, btnY + btnSize * 0.5f, 11.5f, unloadFg);
        clickTargets.add(new HitAction(unloadX, btnY, btnSize, btnSize, () -> {
            long now = System.currentTimeMillis();
            if (now < unloadArmedUntilMs) {
                unloadArmedUntilMs = 0L;
                closeMenu(mc, true);
                if (unloadCallback != null) {
                    unloadCallback.run();
                }
            } else {
                unloadArmedUntilMs = now + 3500L;
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                ToastManager.get().push(
                        I18n.tr("Выгрузка Aether", "Unload Aether"),
                        I18n.tr("Нажмите ещё раз для подтверждения", "Click again to confirm"),
                        0xFFF43F5E, 3.2f
                );
            }
        }));
        rightCursor = unloadX - 5f;

        // Theme Dark/Light instant toggle button
        float themeX = rightCursor - btnSize;
        boolean themeHover = Render2D.isHovered(mouseX, mouseY, themeX, btnY, btnSize, btnSize);
        int themeBg = themeHover
                ? AetherPalette.withAlpha(palette.primary, 48)
                : (palette.darkMode ? 0x12FFFFFF : 0x10000000);
        Render2D.drawRoundedRect(vg, themeX, btnY, btnSize, btnSize, 7f, themeBg);
        Render2D.drawIcon(vg, IconType.THEME, themeX + btnSize * 0.5f, btnY + btnSize * 0.5f, 11.5f,
                themeHover ? palette.primary : palette.onSurfaceVariant);
        clickTargets.add(new HitAction(themeX, btnY, btnSize, btnSize, () -> {
            boolean nextDark = !palette.darkMode;
            moduleManager.clickGui.syncTheme.setValue(false);
            moduleManager.clickGui.darkMode.setValue(nextDark);
            saveConfig();
            soundEngine.playToggle(mc, nextDark, soundsEnabled(), soundVolume());
        }));
        rightCursor = themeX - 6f;

        // Compact Search Input (non-overlapping)
        float searchW = Math.min(126f, Math.max(88f, w - 530f));
        float searchX = rightCursor - searchW;
        float searchH = 24f;
        float searchY = btnY;
        boolean searchHover = Render2D.isHovered(mouseX, mouseY, searchX, searchY, searchW, searchH);
        boolean searchActive = focusedInput == FOCUS_SEARCH;
        int searchBg = searchActive
                ? (palette.darkMode ? 0x22FFFFFF : 0xCCFFFFFF)
                : (searchHover ? (palette.darkMode ? 0x19FFFFFF : 0xA8FFFFFF) : (palette.darkMode ? 0x11FFFFFF : 0x7AFFFFFF));
        Render2D.drawRoundedRect(vg, searchX, searchY, searchW, searchH, 7f, searchBg);
        Render2D.drawRoundedOutline(vg, searchX + 0.4f, searchY + 0.4f, searchW - 0.8f, searchH - 0.8f, 6.6f, 0.8f,
                searchActive ? AetherPalette.withAlpha(palette.primary, 180) : palette.outline);
        Render2D.drawIcon(vg, IconType.SEARCH, searchX + 11f, searchY + searchH * 0.5f, 9.5f,
                searchActive ? palette.primary : palette.onSurfaceVariant);

        Render2D.pushScissor(vg, searchX + 20f, searchY, searchW - (searchQuery.isEmpty() ? 24f : 36f), searchH);
        String displaySearch = searchQuery.isEmpty() && !searchActive
                ? I18n.tr("Поиск...", "Search...")
                : searchQuery + (searchActive && ((int) (timeSec * 2.2f) & 1) == 0 ? "|" : "");
        Render2D.drawText(vg, displaySearch, searchX + 21f, searchY + searchH * 0.5f, 9.2f,
                searchQuery.isEmpty() && !searchActive ? palette.onSurfaceVariant : palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        if (!searchQuery.isEmpty()) {
            float clearX = searchX + searchW - 16f;
            Render2D.drawText(vg, "×", clearX + 5f, searchY + searchH * 0.5f, 11f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            clickTargets.add(new HitAction(clearX, searchY, 16f, searchH, () -> {
                searchQuery = "";
                targetScroll = 0f;
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            }));
        }
        clickTargets.add(new HitAction(searchX, searchY, searchW - (searchQuery.isEmpty() ? 0f : 16f), searchH, () -> {
            activeTopTab = TAB_MODULES;
            settingsModule = null;
            expandedColorSetting = null;
            focusedInput = FOCUS_SEARCH;
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        // 6 Center Navigation Tabs
        String[] tabLabels = {
                I18n.tr("Модули", "Modules"),
                "HUD",
                I18n.tr("Метки", "Waypoints"),
                I18n.tr("Конфиги", "Configs"),
                I18n.tr("Друзья", "Friends"),
                I18n.tr("Инфо", "Info")
        };

        float tabsStartX = lx + logoSize + 58f;
        float tabsMaxRight = searchX - 10f;
        float tabY = btnY;
        float tabH = 24f;
        float[] tabXs = new float[TAB_COUNT];
        float[] tabWs = new float[TAB_COUNT];
        float curX = tabsStartX;
        float totalTabsW = 0f;
        for (int i = 0; i < TAB_COUNT; i++) {
            float tw = Render2D.measureTextBold(vg, tabLabels[i], 9.2f) + 14f;
            tabWs[i] = tw;
            totalTabsW += tw + (i > 0 ? 3f : 0f);
        }
        float availTabsW = Math.max(120f, tabsMaxRight - tabsStartX);
        float compress = totalTabsW > availTabsW ? availTabsW / totalTabsW : 1f;
        for (int i = 0; i < TAB_COUNT; i++) {
            tabWs[i] *= compress;
            tabXs[i] = curX;
            curX += tabWs[i] + 3f * compress;
        }

        // Animated active tab pill
        float targetPillX = tabXs[activeTopTab];
        float targetPillW = tabWs[activeTopTab];
        if (tabPillX < 0f) {
            tabPillX = targetPillX;
            tabPillW = targetPillW;
        } else {
            float k = Math.min(1f, dt * 16f);
            tabPillX += (targetPillX - tabPillX) * k;
            tabPillW += (targetPillW - tabPillW) * k;
        }
        Render2D.drawRoundedRect(vg, tabPillX, tabY, tabPillW, tabH, 7f,
                AetherPalette.withAlpha(palette.primary, palette.darkMode ? 48 : 36));
        Render2D.drawRoundedOutline(vg, tabPillX + 0.4f, tabY + 0.4f, tabPillW - 0.8f, tabH - 0.8f, 6.6f, 0.8f,
                AetherPalette.withAlpha(palette.primary, 130));

        for (int i = 0; i < TAB_COUNT; i++) {
            final int tabIdx = i;
            float tx = tabXs[i];
            float tw = tabWs[i];
            boolean hovered = Render2D.isHovered(mouseX, mouseY, tx, tabY, tw, tabH);
            tabHoverAnim[i] += ((hovered ? 1f : 0f) - tabHoverAnim[i]) * Math.min(1f, dt * 14f);

            if (i != activeTopTab && tabHoverAnim[i] > 0.02f) {
                Render2D.drawRoundedRect(vg, tx, tabY, tw, tabH, 7f,
                        AetherPalette.withAlpha(palette.onSurface, Math.round(tabHoverAnim[i] * 18f)));
            }

            int txtCol = i == activeTopTab
                    ? palette.onSurface
                    : AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onSurface, tabHoverAnim[i]);
            Render2D.drawTextBold(vg, tabLabels[i], tx + tw * 0.5f, tabY + tabH * 0.5f, 9.1f,
                    txtCol, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            clickTargets.add(new HitAction(tx, tabY, tw, tabH, () -> {
                if (tabIdx == TAB_HUD) {
                    hudEditMode = true;
                    hudDrawerOpen = false;
                    contextModule = null;
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                } else {
                    if (activeTopTab != tabIdx || settingsModule != null) {
                        activeTopTab = tabIdx;
                        settingsModule = null;
                        expandedColorSetting = null;
                        contextModule = null;
                        targetScroll = 0f;
                        currentScroll = 0f;
                    }
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }
            }));
        }
    }

    // -------------------------------------------------------------------------
    // Tab 0: Modules (Left Rail + 2-Column Minimalist Cards OR Settings Sub-View)
    // -------------------------------------------------------------------------

    private void renderModulesTab(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH,
            float dt
    ) {
        long vg = engine.handle();
        float railW = 136f;
        float railX = x + 10f;

        renderLeftRail(engine, palette, railX, y, railW, h, dt);

        // Vertical hairline separator
        float sepX = railX + railW + 8f;
        Render2D.drawLine(vg, sepX, y + 2f, sepX, y + h - 2f, 0.8f, palette.outline);

        bodyX = sepX + 10f;
        bodyY = y;
        bodyW = (x + w - 12f) - bodyX;
        bodyH = h;

        if (settingsModule != null) {
            renderModuleSettingsView(engine, palette, settingsModule, bodyX, bodyY, bodyW, bodyH, screenW, screenH, dt);
        } else {
            renderModuleGrid(engine, palette, bodyX, bodyY, bodyW, bodyH, screenW, screenH, dt);
        }
    }

    private void renderLeftRail(NanoVgEngine engine, AetherPalette palette, float x, float y, float w, float h, float dt) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        Category[] cats = Category.values();

        float itemH = 29f;
        float gap = 3f;
        float targetIndY = y + selectedRail * (itemH + gap);
        if (railIndicatorY < 0f) {
            railIndicatorY = targetIndY;
        } else {
            railIndicatorY += (targetIndY - railIndicatorY) * Math.min(1f, dt * 16f);
        }

        // Active rail highlight pill
        Render2D.drawRoundedRect(vg, x, railIndicatorY, w, itemH, 8f,
                AetherPalette.withAlpha(palette.primary, palette.darkMode ? 42 : 30));
        Render2D.drawRoundedRect(vg, x + 2.5f, railIndicatorY + 6f, 2.5f, itemH - 12f, 1.25f, palette.primary);

        int hoveredNow = -1;
        for (int i = 0; i < RAIL_COUNT; i++) {
            final int idx = i;
            float iy = y + i * (itemH + gap);
            boolean hovered = contextModule == null && Render2D.isHovered(mouseX, mouseY, x, iy, w, itemH);
            if (hovered) hoveredNow = i;
            railHoverAnim[i] += ((hovered ? 1f : 0f) - railHoverAnim[i]) * Math.min(1f, dt * 14f);

            if (i != selectedRail && railHoverAnim[i] > 0.02f) {
                Render2D.drawRoundedRect(vg, x, iy, w, itemH, 8f,
                        AetherPalette.withAlpha(palette.onSurface, Math.round(railHoverAnim[i] * 14f)));
            }

            IconType icon;
            String label;
            int count;
            if (i == RAIL_ALL) {
                icon = IconType.ALL;
                label = I18n.tr("Все модули", "All Modules");
                count = moduleManager.getModules().size();
            } else if (i == RAIL_FAVORITES) {
                icon = IconType.STAR_FILLED;
                label = I18n.tr("Избранное", "Favorites");
                count = countFavoriteModules();
            } else {
                Category c = cats[i - 2];
                icon = iconForCategory(c);
                label = c.getDisplayName();
                count = countCategoryModules(c);
            }

            boolean sel = i == selectedRail;
            int iconCol = sel ? palette.primary : AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onSurface, railHoverAnim[i]);
            int textCol = sel ? palette.onSurface : AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.onSurface, railHoverAnim[i]);

            Render2D.drawIcon(vg, icon, x + 16f, iy + itemH * 0.5f, 11f, iconCol);
            Render2D.drawTextBold(vg, label, x + 28f, iy + itemH * 0.5f, 9.4f,
                    textCol, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.drawText(vg, String.valueOf(count), x + w - 8f, iy + itemH * 0.5f, 8.2f,
                    sel ? palette.primary : AetherPalette.withAlpha(palette.onSurfaceVariant, 165),
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            clickTargets.add(new HitAction(x, iy, w, itemH, () -> {
                selectedRail = idx;
                settingsModule = null;
                expandedColorSetting = null;
                targetScroll = 0f;
                currentScroll = 0f;
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            }));
        }

        if (hoveredNow != -1 && hoveredNow != lastHoveredRail) {
            soundEngine.playHover(soundsEnabled(), soundVolume());
        }
        lastHoveredRail = hoveredNow;

        // Compact active-modules status pill at bottom of rail
        int activeCount = 0;
        for (Module m : moduleManager.getModules()) {
            if (m.isEnabled()) activeCount++;
        }
        float footerH = 26f;
        float footerY = y + h - footerH;
        Render2D.drawRoundedRect(vg, x, footerY, w, footerH, 7f, palette.darkMode ? 0x10FFFFFF : 0x0E000000);
        Render2D.drawCircle(vg, x + 11f, footerY + footerH * 0.5f, 3f, palette.primary);
        Render2D.drawText(vg, I18n.tr("Активно: ", "Active: ") + activeCount + "/" + moduleManager.getModules().size(),
                x + 20f, footerY + footerH * 0.5f, 8.6f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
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

        filteredScratch.clear();
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        Category[] cats = Category.values();
        for (Module m : moduleManager.getModules()) {
            if (!query.isEmpty()) {
                boolean match = m.getName().toLowerCase(Locale.ROOT).contains(query)
                        || m.getDescription().toLowerCase(Locale.ROOT).contains(query)
                        || m.getId().toLowerCase(Locale.ROOT).contains(query);
                if (!match) continue;
            } else if (selectedRail == RAIL_FAVORITES) {
                if (!m.favorite) continue;
            } else if (selectedRail >= 2) {
                if (m.getCategory() != cats[selectedRail - 2]) continue;
            }
            filteredScratch.add(m);
        }

        if (filteredScratch.isEmpty()) {
            String emptyText = selectedRail == RAIL_FAVORITES
                    ? I18n.tr("Нет избранных модулей — нажмите ★ на карточке", "No favorite modules yet — click ★ on a card")
                    : I18n.tr("Ничего не найдено по запросу", "No modules matched your search");
            Render2D.drawText(vg, emptyText, x + w * 0.5f, y + h * 0.44f, 10.5f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            maxScroll = 0f;
            targetScroll = 0f;
            return;
        }

        int cols = w >= 390f ? 2 : 1;
        float gap = 8f;
        float scrollBarReserve = 6f;
        float cardW = (w - scrollBarReserve - gap * (cols - 1)) / cols;
        float cardH = 50f;
        int rows = (filteredScratch.size() + cols - 1) / cols;
        float contentH = rows * cardH + Math.max(0, rows - 1) * gap + 4f;
        maxScroll = Math.max(0f, contentH - h);
        targetScroll = clamp(targetScroll, 0f, maxScroll);

        Render2D.pushScissor(vg, x - 2f, y, w + 4f, h);

        Module hoveredCardNow = null;
        for (int i = 0; i < filteredScratch.size(); i++) {
            Module m = filteredScratch.get(i);
            int col = i % cols;
            int row = i / cols;
            float cx = x + col * (cardW + gap);
            float cy = y + row * (cardH + gap) - currentScroll;

            if (cy + cardH < y - 6f || cy > y + h + 6f) {
                continue;
            }

            boolean inViewport = mouseY >= y && mouseY <= y + h;
            boolean hovered = contextModule == null && inViewport && Render2D.isHovered(mouseX, mouseY, cx, cy, cardW, cardH);
            if (hovered) hoveredCardNow = m;

            m.hoverAnim += ((hovered ? 1f : 0f) - m.hoverAnim) * Math.min(1f, dt * 14f);
            m.toggleAnim += ((m.isEnabled() ? 1f : 0f) - m.toggleAnim) * Math.min(1f, dt * 13f);

            Render2D.drawFrostedGlassCard(
                    engine, cx, cy, cardW, cardH, 10f, screenW, screenH,
                    palette, m.toggleAnim, m.hoverAnim, mouseX, mouseY
            );

            // Icon badge
            float iconBox = 26f;
            float iconX = cx + 10f;
            float iconY = cy + (cardH - iconBox) * 0.5f;
            int badgeBg = AetherPalette.lerpArgb(
                    palette.darkMode ? 0x14FFFFFF : 0x12000000,
                    AetherPalette.withAlpha(palette.primary, palette.darkMode ? 62 : 46),
                    m.toggleAnim
            );
            int iconCol = AetherPalette.lerpArgb(palette.onSurfaceVariant, palette.primary, Math.max(m.toggleAnim, m.hoverAnim * 0.5f));
            Render2D.drawRoundedRect(vg, iconX, iconY, iconBox, iconBox, 7f, badgeBg);
            Render2D.drawIcon(vg, iconForModule(m), iconX + iconBox * 0.5f, iconY + iconBox * 0.5f, 11.5f, iconCol);

            // Right-side compact controls (right to left: Switch, Gear, Favorite Star)
            float switchW = 26f;
            float switchH = 14f;
            float switchX = cx + cardW - 10f - switchW;
            float switchY = cy + (cardH - switchH) * 0.5f;
            drawPillSwitch(vg, switchX, switchY, switchW, switchH, m.toggleAnim, palette);

            float rightLimit = switchX - 6f;

            boolean hasExtraSettings = m.getSettings().size() > 1;
            float gearX = 0f;
            float gearY = cy + (cardH - 18f) * 0.5f;
            if (hasExtraSettings) {
                gearX = rightLimit - 18f;
                boolean gearHov = hovered && Render2D.isHovered(mouseX, mouseY, gearX, gearY, 18f, 18f);
                if (gearHov) {
                    Render2D.drawRoundedRect(vg, gearX, gearY, 18f, 18f, 5f,
                            AetherPalette.withAlpha(palette.primary, 42));
                }
                Render2D.drawIcon(vg, IconType.GEAR, gearX + 9f, gearY + 9f, 10.5f,
                        gearHov ? palette.primary : palette.onSurfaceVariant);
                rightLimit = gearX - 3f;
            }

            float starX = rightLimit - 16f;
            float starY = cy + (cardH - 18f) * 0.5f;
            boolean starHov = hovered && Render2D.isHovered(mouseX, mouseY, starX, starY, 16f, 18f);
            if (m.favorite || hovered) {
                int starCol = m.favorite ? 0xFFF59E0B : (starHov ? palette.onSurface : AetherPalette.withAlpha(palette.onSurfaceVariant, 130));
                Render2D.drawIcon(vg, m.favorite ? IconType.STAR_FILLED : IconType.STAR,
                        starX + 8f, starY + 9f, 9.8f, starCol);
                rightLimit = starX - 4f;
            }

            // Keybind badge if bound or listening
            boolean listeningThis = listeningKeybind == m.getKeybind();
            int boundKey = m.getKeybind().getValue();
            boolean showKeyBadge = listeningThis || (boundKey != GLFW.GLFW_KEY_UNKNOWN && boundKey != 0);
            float titleX = iconX + iconBox + 9f;
            float textMaxW = Math.max(40f, rightLimit - titleX);

            Render2D.pushScissor(vg, titleX, cy + 4f, textMaxW, cardH - 8f);
            Render2D.drawTextBold(vg, m.getName(), titleX, cy + 17f, 10.3f,
                    m.isEnabled() ? palette.onSurface : AetherPalette.lerpArgb(palette.onSurface, palette.onSurfaceVariant, 0.18f),
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            if (showKeyBadge) {
                String kTxt = listeningThis ? "..." : m.getKeybind().getKeyLabel();
                float nameW = Render2D.measureTextBold(vg, m.getName(), 10.3f);
                float bx = titleX + nameW + 6f;
                float bw = Render2D.measureTextBold(vg, kTxt, 7.6f) + 8f;
                if (bx + bw < titleX + textMaxW) {
                    Render2D.drawRoundedRect(vg, bx, cy + 10.5f, bw, 13f, 4f,
                            listeningThis ? palette.primary : AetherPalette.withAlpha(palette.onSurface, 20));
                    Render2D.drawTextBold(vg, kTxt, bx + bw * 0.5f, cy + 17f, 7.6f,
                            listeningThis ? palette.onPrimary : palette.onSurfaceVariant,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }

            Render2D.drawText(vg, m.getDescription(), titleX, cy + 33f, 8.4f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            // Register hit targets clipped to scroll viewport
            if (cy + cardH > y && cy < y + h) {
                float hitY = Math.max(y, cy);
                float hitH = Math.min(y + h, cy + cardH) - hitY;

                // Card body toggle (registered first so sub-buttons override it)
                clickTargets.add(new HitAction(cx, hitY, cardW, hitH, () -> {
                    if (m == moduleManager.clickGui) {
                        openModuleSettings(mc, m);
                        return;
                    }
                    m.toggle();
                    saveConfig();
                    soundEngine.playToggle(mc, m.isEnabled(), soundsEnabled(), soundVolume());
                    if (moduleManager.notifications.isEnabled()) {
                        ToastManager.get().pushModuleToggle(m, moduleManager.notifications);
                    }
                }));

                // Star button
                clickTargets.add(new HitAction(starX, hitY, 16f, hitH, () -> {
                    m.favorite = !m.favorite;
                    saveConfig();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));

                // Gear button
                if (hasExtraSettings) {
                    clickTargets.add(new HitAction(gearX, hitY, 18f, hitH, () -> openModuleSettings(mc, m)));
                }

                // RMB: Shift+RMB -> context menu, plain RMB -> settings view
                rightClickTargets.add(new HitAction(cx, hitY, cardW, hitH, () -> {
                    long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
                    boolean shift = win != 0L && (GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                            || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
                    if (shift) {
                        contextModule = m;
                        contextX = Math.min(mouseX, pX + pW - contextW - 8f);
                        contextY = Math.min(mouseY, pY + pH - 134f);
                        soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                    } else {
                        openModuleSettings(mc, m);
                    }
                }));

                // MMB: quick keybind capture
                middleClickTargets.add(new HitAction(cx, hitY, cardW, hitH, () -> {
                    listeningKeybind = m.getKeybind();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
            }
        }

        Render2D.popScissor(vg);
        drawScrollbar(vg, x + w - 3f, y + 2f, h - 4f, contentH, h, palette);

        if (hoveredCardNow != null && hoveredCardNow != lastHoveredModule) {
            soundEngine.playHover(soundsEnabled(), soundVolume());
        }
        lastHoveredModule = hoveredCardNow;
    }

    private void openModuleSettings(MinecraftClient mc, Module m) {
        settingsModule = m;
        expandedColorSetting = null;
        draggingColorPart = 0;
        targetScroll = 0f;
        currentScroll = 0f;
        settingsSpring.snap(0f);
        soundEngine.playClick(mc, soundsEnabled(), soundVolume());
    }

    // -------------------------------------------------------------------------
    // Dedicated Module Settings Sub-View + Inline HSB+Alpha+Hex Color Picker
    // -------------------------------------------------------------------------

    private void renderModuleSettingsView(
            NanoVgEngine engine,
            AetherPalette palette,
            Module m,
            float x, float y, float w, float h,
            float screenW, float screenH,
            float dt
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        // Top breadcrumb header (32px)
        float topH = 30f;
        float backW = 64f;
        boolean backHov = Render2D.isHovered(mouseX, mouseY, x, y, backW, topH);
        Render2D.drawRoundedRect(vg, x, y, backW, topH, 7f,
                backHov ? AetherPalette.withAlpha(palette.primary, 42) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
        Render2D.drawTextBold(vg, "← " + I18n.tr("Назад", "Back"), x + backW * 0.5f, y + topH * 0.5f, 9.2f,
                backHov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        clickTargets.add(new HitAction(x, y, backW, topH, () -> {
            settingsModule = null;
            expandedColorSetting = null;
            draggingColorPart = 0;
            targetScroll = 0f;
            currentScroll = 0f;
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        // Module icon + title
        float titleX = x + backW + 10f;
        Render2D.drawIcon(vg, iconForModule(m), titleX + 7f, y + topH * 0.5f, 11.5f, palette.primary);
        Render2D.drawTextBold(vg, m.getName(), titleX + 20f, y + topH * 0.5f, 11.2f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        // Right controls: Reset button + live module toggle switch
        float rightEdge = x + w - 4f;
        if (m != moduleManager.clickGui) {
            m.toggleAnim += ((m.isEnabled() ? 1f : 0f) - m.toggleAnim) * Math.min(1f, dt * 13f);
            float swW = 28f;
            float swH = 15f;
            float swX = rightEdge - swW;
            float swY = y + (topH - swH) * 0.5f;
            drawPillSwitch(vg, swX, swY, swW, swH, m.toggleAnim, palette);
            clickTargets.add(new HitAction(swX - 4f, y, swW + 8f, topH, () -> {
                m.toggle();
                saveConfig();
                soundEngine.playToggle(mc, m.isEnabled(), soundsEnabled(), soundVolume());
            }));
            rightEdge = swX - 8f;
        }

        float resetW = 68f;
        float resetX = rightEdge - resetW;
        boolean resetHov = Render2D.isHovered(mouseX, mouseY, resetX, y + 2f, resetW, topH - 4f);
        Render2D.drawRoundedRect(vg, resetX, y + 2f, resetW, topH - 4f, 6f,
                resetHov ? AetherPalette.withAlpha(0xFFF59E0B, 42) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
        Render2D.drawTextBold(vg, I18n.tr("Сброс", "Reset"), resetX + resetW * 0.5f, y + topH * 0.5f, 8.8f,
                resetHov ? 0xFFF59E0B : palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        clickTargets.add(new HitAction(resetX, y + 2f, resetW, topH - 4f, () -> {
            m.resetSettings();
            if (expandedColorSetting != null) {
                syncPickerFromArgb(expandedColorSetting.getValue());
            }
            saveConfig();
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            ToastManager.get().push(m.getName(), I18n.tr("Настройки сброшены", "Settings reset"), 0xFFF59E0B, 2.0f);
        }));

        // Description line
        float descY = y + topH + 6f;
        Render2D.drawText(vg, m.getDescription(), x + 2f, descY + 6f, 8.8f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        float listY = descY + 18f;
        float listH = (y + h) - listY;

        visibleSettingsScratch.clear();
        for (Setting<?> s : m.getSettings()) {
            if (s.isVisible()) {
                visibleSettingsScratch.add(s);
            }
        }

        float rowGap = 6f;
        float totalH = 4f;
        for (Setting<?> s : visibleSettingsScratch) {
            totalH += settingRowHeight(s) + rowGap;
        }
        maxScroll = Math.max(0f, totalH - listH);
        targetScroll = clamp(targetScroll, 0f, maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);

        float curY = listY - currentScroll;
        float rowW = w - 6f;
        for (Setting<?> s : visibleSettingsScratch) {
            float rh = settingRowHeight(s);
            if (curY + rh >= listY - 4f && curY <= listY + listH + 4f) {
                renderSettingRow(engine, palette, s, x, curY, rowW, rh, listY, listY + listH, dt);
            }
            curY += rh + rowGap;
        }

        Render2D.popScissor(vg);
        drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    private float settingRowHeight(Setting<?> s) {
        if (s instanceof ColorSetting cs && cs == expandedColorSetting) {
            return 172f;
        }
        return 34f;
    }

    private void renderSettingRow(
            NanoVgEngine engine,
            AetherPalette palette,
            Setting<?> s,
            float x, float y, float w, float h,
            float clipTop, float clipBottom,
            float dt
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        boolean rowHov = mouseY >= clipTop && mouseY <= clipBottom && Render2D.isHovered(mouseX, mouseY, x, y, w, h);
        int bg = rowHov
                ? (palette.darkMode ? 0x16FFFFFF : 0x9CFFFFFF)
                : (palette.darkMode ? 0x0EFFFFFF : 0x72FFFFFF);
        Render2D.drawRoundedRect(vg, x, y, w, h, 8f, bg);
        Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, w - 0.8f, h - 0.8f, 7.6f, 0.8f, palette.outline);

        float headerH = 34f;
        float hitTop = Math.max(clipTop, y);
        float hitBottom = Math.min(clipBottom, y + headerH);
        float hitH = Math.max(0f, hitBottom - hitTop);

        Render2D.drawText(vg, s.getName(), x + 12f, y + headerH * 0.5f, 9.6f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        if (s instanceof BooleanSetting bs) {
            bs.animProgress += ((bs.isEnabled() ? 1f : 0f) - bs.animProgress) * Math.min(1f, dt * 14f);
            float swW = 28f;
            float swH = 15f;
            float swX = x + w - 12f - swW;
            float swY = y + (headerH - swH) * 0.5f;
            drawPillSwitch(vg, swX, swY, swW, swH, bs.animProgress, palette);
            if (hitH > 1f) {
                clickTargets.add(new HitAction(x, hitTop, w, hitH, () -> {
                    bs.toggle();
                    saveConfig();
                    soundEngine.playToggle(mc, bs.isEnabled(), soundsEnabled(), soundVolume());
                }));
            }
        } else if (s instanceof NumberSetting ns) {
            String valStr = ns.formatted();
            float valW = Render2D.measureTextBold(vg, valStr, 8.8f) + 12f;
            float valX = x + w - 10f - valW;
            Render2D.drawRoundedRect(vg, valX, y + 8f, valW, 18f, 5f,
                    palette.darkMode ? 0x14FFFFFF : 0x12000000);
            Render2D.drawTextBold(vg, valStr, valX + valW * 0.5f, y + headerH * 0.5f, 8.8f,
                    palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            float trackW = Math.min(156f, Math.max(96f, w * 0.34f));
            float trackX = valX - 10f - trackW;
            float trackY = y + headerH * 0.5f - 2f;
            float ratio = (float) ((ns.getValue() - ns.getMin()) / Math.max(1e-6, ns.getMax() - ns.getMin()));
            ratio = clamp(ratio, 0f, 1f);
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

            if (hitH > 1f) {
                sliderBoxes.add(new SliderBox(ns, trackX - 8f, hitTop, trackW + 16f, hitH, trackX, trackW));
            }
        } else if (s instanceof ModeSetting ms) {
            String val = ms.getValue();
            float chipW = Math.max(76f, Render2D.measureTextBold(vg, val, 8.8f) + 22f);
            float chipX = x + w - 10f - chipW;
            float chipY = y + 7f;
            boolean chipHov = rowHov && Render2D.isHovered(mouseX, mouseY, chipX, chipY, chipW, 20f);
            Render2D.drawRoundedRect(vg, chipX, chipY, chipW, 20f, 6f,
                    chipHov ? AetherPalette.withAlpha(palette.primary, 48) : (palette.darkMode ? 0x16FFFFFF : 0x14000000));
            Render2D.drawRoundedOutline(vg, chipX + 0.4f, chipY + 0.4f, chipW - 0.8f, 19.2f, 5.6f, 0.7f,
                    chipHov ? AetherPalette.withAlpha(palette.primary, 160) : palette.outline);
            Render2D.drawTextBold(vg, val, chipX + chipW * 0.5f, y + headerH * 0.5f, 8.8f,
                    palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            if (hitH > 1f) {
                clickTargets.add(new HitAction(x, hitTop, w, hitH, () -> {
                    ms.cycle(1);
                    saveConfig();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
                rightClickTargets.add(new HitAction(x, hitTop, w, hitH, () -> {
                    ms.cycle(-1);
                    saveConfig();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
            }
        } else if (s instanceof KeybindSetting ks) {
            boolean listening = listeningKeybind == ks;
            String label = listening ? I18n.tr("Нажмите клавишу...", "Press a key...") : ks.getKeyLabel();
            float pillW = Math.max(54f, Render2D.measureTextBold(vg, label, 8.8f) + 18f);
            float pillX = x + w - 10f - pillW;
            float pillY = y + 7f;
            Render2D.drawRoundedRect(vg, pillX, pillY, pillW, 20f, 6f,
                    listening ? palette.primary : (palette.darkMode ? 0x16FFFFFF : 0x14000000));
            Render2D.drawTextBold(vg, label, pillX + pillW * 0.5f, y + headerH * 0.5f, 8.8f,
                    listening ? palette.onPrimary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            if (hitH > 1f) {
                clickTargets.add(new HitAction(x, hitTop, w, hitH, () -> {
                    listeningKeybind = listening ? null : ks;
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
                rightClickTargets.add(new HitAction(x, hitTop, w, hitH, () -> {
                    ks.setValue(GLFW.GLFW_KEY_UNKNOWN);
                    listeningKeybind = null;
                    saveConfig();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
            }
        } else if (s instanceof ColorSetting cs) {
            int argb = cs.getValue();
            String hex = String.format(Locale.ROOT, "#%06X", argb & 0x00FFFFFF);
            float swatchSize = 18f;
            float swatchX = x + w - 12f - swatchSize;
            float swatchY = y + (headerH - swatchSize) * 0.5f;
            Render2D.drawRoundedRect(vg, swatchX, swatchY, swatchSize, swatchSize, 5f, argb);
            Render2D.drawRoundedOutline(vg, swatchX, swatchY, swatchSize, swatchSize, 5f, 1.0f,
                    palette.darkMode ? 0x55FFFFFF : 0x44000000);
            Render2D.drawText(vg, hex, swatchX - 8f, y + headerH * 0.5f, 8.6f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            if (hitH > 1f) {
                clickTargets.add(new HitAction(x, hitTop, w, hitH, () -> {
                    if (expandedColorSetting == cs) {
                        expandedColorSetting = null;
                        draggingColorPart = 0;
                    } else {
                        expandedColorSetting = cs;
                        syncPickerFromArgb(cs.getValue());
                    }
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
            }

            if (cs == expandedColorSetting) {
                renderInlineColorPicker(engine, palette, cs, x + 12f, y + headerH + 4f, w - 24f, clipTop, clipBottom);
            }
        }
    }

    private void renderInlineColorPicker(
            NanoVgEngine engine,
            AetherPalette palette,
            ColorSetting cs,
            float x, float y, float w,
            float clipTop, float clipBottom
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        // 2D Saturation x Brightness square on the left, Hue + Alpha + Swatches + Hex actions on the right
        float svW = Math.min(180f, w * 0.44f);
        float svH = 92f;
        svBoxX = x;
        svBoxY = y;
        svBoxW = svW;
        svBoxH = svH;

        int pureHue = 0xFF000000 | (Color.HSBtoRGB(pickerH, 1f, 1f) & 0x00FFFFFF);
        Render2D.drawRoundedRect(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, pureHue);
        // White -> transparent horizontally (Saturation)
        Render2D.drawRoundedGradient(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, 0xFFFFFFFF, 0x00FFFFFF, false);
        // Transparent -> black vertically (Brightness)
        Render2D.drawRoundedGradient(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, 0x00000000, 0xFF000000, true);
        Render2D.drawRoundedOutline(vg, svBoxX, svBoxY, svBoxW, svBoxH, 6f, 0.8f, palette.outline);

        float dotX = svBoxX + pickerS * svBoxW;
        float dotY = svBoxY + (1f - pickerB) * svBoxH;
        Render2D.drawCircleOutline(vg, dotX, dotY, 5.2f, 1.8f, 0xFFFFFFFF);
        Render2D.drawCircleOutline(vg, dotX, dotY, 6.4f, 0.8f, 0x99000000);

        // Right column
        float rx = x + svW + 12f;
        float rw = Math.max(120f, w - svW - 12f);

        // Hue rainbow strip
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

        // Alpha strip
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

        // Copy / Paste Hex buttons
        float btnY = y + 66f;
        float btnH = 24f;
        float halfW = (rw - 6f) * 0.5f;
        if (btnY + btnH > clipTop && btnY < clipBottom) {
            boolean copyHov = Render2D.isHovered(mouseX, mouseY, rx, btnY, halfW, btnH);
            Render2D.drawRoundedRect(vg, rx, btnY, halfW, btnH, 6f,
                    copyHov ? AetherPalette.withAlpha(palette.primary, 42) : (palette.darkMode ? 0x14FFFFFF : 0x12000000));
            Render2D.drawTextBold(vg, I18n.tr("Копир. HEX", "Copy HEX"), rx + halfW * 0.5f, btnY + btnH * 0.5f, 8.3f,
                    copyHov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            clickTargets.add(new HitAction(rx, Math.max(clipTop, btnY), halfW, btnH, () -> {
                String hexStr = String.format(Locale.ROOT, "#%08X", cs.getValue());
                writeClipboard(mc, hexStr);
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                ToastManager.get().push("HEX", I18n.tr("Скопировано: ", "Copied: ") + hexStr, cs.getValue(), 1.8f);
            }));

            float pasteX = rx + halfW + 6f;
            boolean pasteHov = Render2D.isHovered(mouseX, mouseY, pasteX, btnY, halfW, btnH);
            Render2D.drawRoundedRect(vg, pasteX, btnY, halfW, btnH, 6f,
                    pasteHov ? AetherPalette.withAlpha(palette.primary, 42) : (palette.darkMode ? 0x14FFFFFF : 0x12000000));
            Render2D.drawTextBold(vg, I18n.tr("Встав. HEX", "Paste HEX"), pasteX + halfW * 0.5f, btnY + btnH * 0.5f, 8.3f,
                    pasteHov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            clickTargets.add(new HitAction(pasteX, Math.max(clipTop, btnY), halfW, btnH, () -> {
                Integer parsed = parseHexColor(readClipboard(mc));
                if (parsed != null) {
                    cs.setValue(parsed);
                    syncPickerFromArgb(parsed);
                    saveConfig();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                } else {
                    ToastManager.get().push("HEX", I18n.tr("Неверный формат (#RRGGBB)", "Invalid format (#RRGGBB)"), 0xFFF43F5E, 2.0f);
                }
            }));
        }

        // Swatches row under SV square
        float swY = y + svH + 12f;
        float swRadius = 8f;
        if (swY + 18f > clipTop && swY < clipBottom) {
            for (int i = 0; i < SWATCH_COLORS.length; i++) {
                final int swatch = SWATCH_COLORS[i];
                float scx = x + swRadius + i * 24f;
                float scy = swY + swRadius;
                Render2D.drawCircle(vg, scx, scy, swRadius, swatch);
                if ((cs.getValue() & 0x00FFFFFF) == (swatch & 0x00FFFFFF)) {
                    Render2D.drawCircleOutline(vg, scx, scy, swRadius + 2f, 1.5f, 0xFFFFFFFF);
                }
                clickTargets.add(new HitAction(scx - swRadius - 2f, Math.max(clipTop, scy - swRadius - 2f),
                        swRadius * 2f + 4f, swRadius * 2f + 4f, () -> {
                    int alpha = Math.round(pickerA * 255f) << 24;
                    int next = alpha | (swatch & 0x00FFFFFF);
                    cs.setValue(next);
                    syncPickerFromArgb(next);
                    saveConfig();
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
            }
        }
    }

    private void drawHueBar(long vg, float x, float y, float w, float h) {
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

    private void syncPickerFromArgb(int argb) {
        pickerA = ((argb >>> 24) & 0xFF) / 255f;
        float[] hsb = Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
        pickerH = hsb[0];
        pickerS = hsb[1];
        pickerB = hsb[2];
    }

    private void updateColorPickerFromCursor() {
        if (expandedColorSetting == null) return;
        if (draggingColorPart == 1) {
            pickerS = clamp((mouseX - svBoxX) / Math.max(1f, svBoxW), 0f, 1f);
            pickerB = clamp(1f - (mouseY - svBoxY) / Math.max(1f, svBoxH), 0f, 1f);
        } else if (draggingColorPart == 2) {
            pickerH = clamp((mouseX - hueBarX) / Math.max(1f, hueBarW), 0f, 0.999f);
        } else if (draggingColorPart == 3) {
            pickerA = clamp((mouseX - alphaBarX) / Math.max(1f, alphaBarW), 0.05f, 1f);
        }
        int rgb = Color.HSBtoRGB(pickerH, pickerS, pickerB) & 0x00FFFFFF;
        int alpha = Math.round(pickerA * 255f) << 24;
        expandedColorSetting.setValue(alpha | rgb);
    }

    private static Integer parseHexColor(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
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

    // -------------------------------------------------------------------------
    // Context Menu (Shift+RMB on Module Card)
    // -------------------------------------------------------------------------

    private void renderContextMenu(NanoVgEngine engine, AetherPalette palette) {
        if (contextModule == null) return;
        long vg = engine.handle();
        float prog = clamp(contextSpring.getPos(), 0f, 1f);
        if (prog <= 0.02f) return;

        String[] items = {
                contextModule.isEnabled() ? I18n.tr("Выключить", "Disable") : I18n.tr("Включить", "Enable"),
                I18n.tr("Настройки", "Settings"),
                contextModule.favorite ? I18n.tr("Убрать из избранного", "Remove Favorite") : I18n.tr("В избранное", "Add Favorite"),
                I18n.tr("Назначить клавишу", "Bind Key"),
                I18n.tr("Сбросить настройки", "Reset Settings")
        };

        float rowH = 24f;
        contextH = items.length * rowH + 8f;

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, prog);
        int bg = palette.darkMode ? 0xF5151720 : 0xF7FFFFFF;
        Render2D.drawShadow(vg, contextX, contextY, contextW, contextH, 9f, 14f, 0x66000000);
        Render2D.drawRoundedRect(vg, contextX, contextY, contextW, contextH, 9f, bg);
        Render2D.drawRoundedOutline(vg, contextX, contextY, contextW, contextH, 9f, 0.9f,
                AetherPalette.withAlpha(palette.primary, 130));

        for (int i = 0; i < items.length; i++) {
            float ry = contextY + 4f + i * rowH;
            boolean hov = Render2D.isHovered(mouseX, mouseY, contextX + 4f, ry, contextW - 8f, rowH);
            if (hov) {
                Render2D.drawRoundedRect(vg, contextX + 4f, ry, contextW - 8f, rowH, 6f,
                        AetherPalette.withAlpha(palette.primary, 46));
            }
            Render2D.drawText(vg, items[i], contextX + 12f, ry + rowH * 0.5f, 9.0f,
                    hov ? palette.primary : palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        }
        NanoVG.nvgRestore(vg);
    }

    private void handleContextMenuClick(MinecraftClient mc) {
        if (contextModule == null) return;
        float rowH = 24f;
        int idx = (int) ((mouseY - (contextY + 4f)) / rowH);
        Module m = contextModule;
        contextModule = null;
        switch (idx) {
            case 0 -> {
                if (m != moduleManager.clickGui) {
                    m.toggle();
                    saveConfig();
                    soundEngine.playToggle(mc, m.isEnabled(), soundsEnabled(), soundVolume());
                }
            }
            case 1 -> openModuleSettings(mc, m);
            case 2 -> {
                m.favorite = !m.favorite;
                saveConfig();
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            }
            case 3 -> {
                listeningKeybind = m.getKeybind();
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            }
            case 4 -> {
                m.resetSettings();
                saveConfig();
                soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                ToastManager.get().push(m.getName(), I18n.tr("Настройки сброшены", "Settings reset"), 0xFFF59E0B, 2.0f);
            }
            default -> {
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tab 2: Waypoints Manager
    // -------------------------------------------------------------------------

    private void renderWaypointsTab(
            NanoVgEngine engine, AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        WaypointsModule wpMod = moduleManager.waypoints;

        // Top add bar
        float barH = 30f;
        float clearW = 76f;
        float addW = 128f;
        float inputW = w - addW - clearW - 14f;

        drawTextInput(vg, palette, x, y, inputW, barH, newWaypointName,
                I18n.tr("Название новой метки...", "New waypoint name..."),
                focusedInput == FOCUS_WAYPOINT);
        clickTargets.add(new HitAction(x, y, inputW, barH, () -> {
            focusedInput = FOCUS_WAYPOINT;
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        float addX = x + inputW + 7f;
        drawActionButton(vg, palette, addX, y, addW, barH, "+ " + I18n.tr("Добавить здесь", "Add Here"), true, false);
        clickTargets.add(new HitAction(addX, y, addW, barH, () -> addCurrentLocationWaypoint(mc)));

        float clearX = addX + addW + 7f;
        drawActionButton(vg, palette, clearX, y, clearW, barH, I18n.tr("Очистить", "Clear"), false, true);
        clickTargets.add(new HitAction(clearX, y, clearW, barH, () -> {
            wpMod.clearWaypoints();
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        float listY = y + barH + 10f;
        float listH = h - barH - 10f;
        List<WaypointsModule.Waypoint> list = wpMod.getWaypoints();

        if (list.isEmpty()) {
            Render2D.drawText(vg, I18n.tr("Нет сохранённых меток — создайте первую кнопкой выше или через .wp add <имя>",
                    "No waypoints yet — add one above or use .wp add <name>"),
                    x + w * 0.5f, listY + listH * 0.42f, 9.8f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            maxScroll = 0f;
            return;
        }

        float rowH = 38f;
        float gap = 6f;
        float totalH = list.size() * (rowH + gap);
        maxScroll = Math.max(0f, totalH - listH);
        targetScroll = clamp(targetScroll, 0f, maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            WaypointsModule.Waypoint wp = list.get(i);
            float ry = listY + i * (rowH + gap) - currentScroll;
            if (ry + rowH < listY - 4f || ry > listY + listH + 4f) continue;

            float rw = w - 6f;
            Render2D.drawRoundedRect(vg, x, ry, rw, rowH, 8f,
                    palette.darkMode ? 0x0FFFFFFF : 0x7EFFFFFF);
            Render2D.drawRoundedOutline(vg, x + 0.4f, ry + 0.4f, rw - 0.8f, rowH - 0.8f, 7.6f, 0.8f, palette.outline);

            Render2D.drawCircle(vg, x + 15f, ry + rowH * 0.5f, 4.5f, wp.visible ? wp.color : 0x668E95A8);
            Render2D.drawTextBold(vg, wp.name, x + 28f, ry + 13f, 9.8f,
                    wp.visible ? palette.onSurface : palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            String dimShort = wp.dimension.replace("minecraft:", "");
            String coords = String.format(Locale.ROOT, "X:%d  Y:%d  Z:%d  ·  %s",
                    Math.round(wp.x), Math.round(wp.y), Math.round(wp.z), dimShort);
            if (mc != null && mc.player != null) {
                double dist = Math.hypot(mc.player.getX() - wp.x, mc.player.getZ() - wp.z);
                coords += String.format(Locale.ROOT, "  (%.0fm)", dist);
            }
            Render2D.drawText(vg, coords, x + 28f, ry + 27f, 8.2f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            float delX = x + rw - 30f;
            float visX = delX - 28f;
            float btnY = ry + (rowH - 22f) * 0.5f;

            boolean visHov = Render2D.isHovered(mouseX, mouseY, visX, btnY, 22f, 22f);
            Render2D.drawRoundedRect(vg, visX, btnY, 22f, 22f, 6f,
                    visHov ? AetherPalette.withAlpha(palette.primary, 40) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
            Render2D.drawIcon(vg, IconType.EYE, visX + 11f, btnY + 11f, 10.5f,
                    wp.visible ? palette.primary : palette.onSurfaceVariant);

            boolean delHov = Render2D.isHovered(mouseX, mouseY, delX, btnY, 22f, 22f);
            Render2D.drawRoundedRect(vg, delX, btnY, 22f, 22f, 6f,
                    delHov ? AetherPalette.withAlpha(0xFFF43F5E, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
            Render2D.drawIcon(vg, IconType.TRASH, delX + 11f, btnY + 11f, 10.5f,
                    delHov ? 0xFFF43F5E : palette.onSurfaceVariant);

            if (ry + rowH > listY && ry < listY + listH) {
                float hitY = Math.max(listY, btnY);
                clickTargets.add(new HitAction(visX, hitY, 22f, 22f, () -> {
                    wp.visible = !wp.visible;
                    configManager.saveWaypoints(wpMod);
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
                clickTargets.add(new HitAction(delX, hitY, 22f, 22f, () -> {
                    wpMod.removeWaypointAt(idx);
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
            }
        }
        Render2D.popScissor(vg);
        drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    private void addCurrentLocationWaypoint(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) {
            ToastManager.get().push(I18n.tr("Метки", "Waypoints"),
                    I18n.tr("Войдите в мир для создания метки", "Join a world to add a waypoint"), 0xFFF59E0B, 2.2f);
            return;
        }
        String name = newWaypointName.trim().isEmpty()
                ? ("Point #" + (moduleManager.waypoints.getWaypoints().size() + 1))
                : newWaypointName.trim();
        String dim = mc.world.getRegistryKey().getValue().toString();
        String worldKey = WaypointsModule.resolveCurrentWorldKey(mc);
        moduleManager.waypoints.addWaypoint(
                name, mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ(),
                moduleManager.waypoints.color.getValue(), dim, worldKey
        );
        if (!moduleManager.waypoints.isEnabled()) {
            moduleManager.waypoints.setEnabled(true);
            saveConfig();
        }
        newWaypointName = "";
        focusedInput = FOCUS_NONE;
        soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        ToastManager.get().push(I18n.tr("Метка создана", "Waypoint Added"), name, moduleManager.waypoints.color.getValue(), 2.0f);
    }

    // -------------------------------------------------------------------------
    // Tab 3: Config Profiles & Curated Presets
    // -------------------------------------------------------------------------

    private void renderConfigsTab(
            NanoVgEngine engine, AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();

        // Top row: Save new profile input + Save button
        float barH = 30f;
        float saveW = 104f;
        float inputW = w - saveW - 8f;
        drawTextInput(vg, palette, x, y, inputW, barH, newConfigName,
                I18n.tr("Имя профиля (активный: ", "Profile name (active: ") + configManager.getActiveConfigName() + ")",
                focusedInput == FOCUS_CONFIG);
        clickTargets.add(new HitAction(x, y, inputW, barH, () -> {
            focusedInput = FOCUS_CONFIG;
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        float saveX = x + inputW + 8f;
        drawActionButton(vg, palette, saveX, y, saveW, barH, I18n.tr("Сохранить", "Save"), true, false);
        clickTargets.add(new HitAction(saveX, y, saveW, barH, () -> saveProfileAction(mc)));

        // Action strip: Export, Import, Minimal preset, Visuals+ preset, Reset All
        float stripY = y + barH + 8f;
        float stripH = 26f;
        int btnCount = 5;
        float gap = 6f;
        float bw = (w - gap * (btnCount - 1)) / btnCount;

        drawActionButton(vg, palette, x, stripY, bw, stripH, I18n.tr("Экспорт", "Export"), false, false);
        clickTargets.add(new HitAction(x, stripY, bw, stripH, () -> {
            String code = configManager.exportConfigCode(moduleManager, hudElements);
            writeClipboard(mc, code);
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            ToastManager.get().push(I18n.tr("Конфиг", "Config"), I18n.tr("Код скопирован в буфер", "Code copied to clipboard"), 0xFF10B981, 2.2f);
        }));

        drawActionButton(vg, palette, x + (bw + gap), stripY, bw, stripH, I18n.tr("Импорт", "Import"), false, false);
        clickTargets.add(new HitAction(x + (bw + gap), stripY, bw, stripH, () -> {
            String clip = readClipboard(mc);
            if (configManager.importConfigCode(clip, moduleManager, hudElements)) {
                saveConfig();
                soundEngine.playToggle(mc, true, soundsEnabled(), soundVolume());
                ToastManager.get().push(I18n.tr("Конфиг", "Config"), I18n.tr("Импортирован успешно", "Imported successfully"), 0xFF10B981, 2.2f);
            } else {
                ToastManager.get().push(I18n.tr("Конфиг", "Config"), I18n.tr("В буфере нет кода aether://", "No valid aether:// code in clipboard"), 0xFFF43F5E, 2.2f);
            }
        }));

        drawActionButton(vg, palette, x + (bw + gap) * 2f, stripY, bw, stripH, I18n.tr("Пресет: Минимал", "Preset: Minimal"), false, false);
        clickTargets.add(new HitAction(x + (bw + gap) * 2f, stripY, bw, stripH, () -> applyPreset(mc, false)));

        drawActionButton(vg, palette, x + (bw + gap) * 3f, stripY, bw, stripH, I18n.tr("Пресет: Визуалы+", "Preset: Visuals+"), false, false);
        clickTargets.add(new HitAction(x + (bw + gap) * 3f, stripY, bw, stripH, () -> applyPreset(mc, true)));

        drawActionButton(vg, palette, x + (bw + gap) * 4f, stripY, bw, stripH, I18n.tr("Сброс всего", "Reset All"), false, true);
        clickTargets.add(new HitAction(x + (bw + gap) * 4f, stripY, bw, stripH, () -> {
            for (Module m : moduleManager.getModules()) {
                m.resetSettings();
                m.setEnabled(false);
                m.favorite = false;
            }
            moduleManager.hud.setEnabled(true);
            moduleManager.notifications.setEnabled(true);
            for (HudElement el : hudElements) {
                el.resetPosition();
            }
            saveConfig();
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            ToastManager.get().push(I18n.tr("Сброс", "Reset"), I18n.tr("Модули и HUD сброшены (профили сохранены)", "Modules & HUD reset (profiles kept)"), 0xFFF59E0B, 2.5f);
        }));

        // Profiles list
        float listY = stripY + stripH + 10f;
        float listH = (y + h) - listY;
        List<String> configs = configManager.listAvailableConfigs();

        float rowH = 34f;
        float rGap = 6f;
        float totalH = configs.size() * (rowH + rGap);
        maxScroll = Math.max(0f, totalH - listH);
        targetScroll = clamp(targetScroll, 0f, maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);
        for (int i = 0; i < configs.size(); i++) {
            String cfg = configs.get(i);
            float ry = listY + i * (rowH + rGap) - currentScroll;
            if (ry + rowH < listY - 4f || ry > listY + listH + 4f) continue;

            boolean isActive = cfg.equals(configManager.getActiveConfigName());
            float rw = w - 6f;
            Render2D.drawRoundedRect(vg, x, ry, rw, rowH, 8f,
                    isActive ? AetherPalette.withAlpha(palette.primary, palette.darkMode ? 36 : 26)
                            : (palette.darkMode ? 0x0FFFFFFF : 0x7EFFFFFF));
            Render2D.drawRoundedOutline(vg, x + 0.4f, ry + 0.4f, rw - 0.8f, rowH - 0.8f, 7.6f, 0.8f,
                    isActive ? AetherPalette.withAlpha(palette.primary, 150) : palette.outline);

            Render2D.drawIcon(vg, IconType.FOLDER, x + 15f, ry + rowH * 0.5f, 11f,
                    isActive ? palette.primary : palette.onSurfaceVariant);
            Render2D.drawTextBold(vg, cfg + (isActive ? "  ·  " + I18n.tr("Активен", "Active") : ""),
                    x + 29f, ry + rowH * 0.5f, 9.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            float btnY = ry + 6f;
            float loadW = 76f;
            boolean canDel = !"client".equals(cfg);
            float delX = x + rw - 28f;
            float loadX = canDel ? delX - loadW - 6f : x + rw - loadW - 8f;

            drawActionButton(vg, palette, loadX, btnY, loadW, 22f, I18n.tr("Загрузить", "Load"), isActive, false);
            if (ry + rowH > listY && ry < listY + listH) {
                float hitY = Math.max(listY, btnY);
                clickTargets.add(new HitAction(loadX, hitY, loadW, 22f, () -> {
                    if (configManager.loadNamedConfig(cfg, moduleManager, hudElements)) {
                        soundEngine.playToggle(mc, true, soundsEnabled(), soundVolume());
                        ToastManager.get().push(I18n.tr("Профиль", "Profile"), I18n.tr("Загружен: ", "Loaded: ") + cfg, palette.primary, 2.0f);
                    }
                }));
                if (canDel) {
                    boolean dh = Render2D.isHovered(mouseX, mouseY, delX, btnY, 22f, 22f);
                    Render2D.drawRoundedRect(vg, delX, btnY, 22f, 22f, 6f,
                            dh ? AetherPalette.withAlpha(0xFFF43F5E, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
                    Render2D.drawIcon(vg, IconType.TRASH, delX + 11f, btnY + 11f, 10f,
                            dh ? 0xFFF43F5E : palette.onSurfaceVariant);
                    clickTargets.add(new HitAction(delX, hitY, 22f, 22f, () -> {
                        configManager.deleteNamedConfig(cfg);
                        soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                    }));
                }
            }
        }
        Render2D.popScissor(vg);
        drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    private void saveProfileAction(MinecraftClient mc) {
        String name = newConfigName.trim().isEmpty() ? configManager.getActiveConfigName() : newConfigName.trim();
        if (configManager.saveNamedConfig(name, moduleManager, hudElements)) {
            saveConfig();
            newConfigName = "";
            focusedInput = FOCUS_NONE;
            soundEngine.playToggle(mc, true, soundsEnabled(), soundVolume());
            ToastManager.get().push(I18n.tr("Профиль сохранён", "Profile Saved"), name, 0xFF10B981, 2.0f);
        }
    }

    private void applyPreset(MinecraftClient mc, boolean visualsRich) {
        for (Module m : moduleManager.getModules()) {
            if (m != moduleManager.clickGui) {
                m.setEnabled(false);
            }
        }
        moduleManager.hud.setEnabled(true);
        moduleManager.notifications.setEnabled(true);
        moduleManager.fullbright.setEnabled(true);
        moduleManager.zoom.setEnabled(true);
        moduleManager.autoSprint.setEnabled(true);
        moduleManager.chatEnhancements.setEnabled(true);
        moduleManager.shulkerPreview.setEnabled(true);
        if (visualsRich) {
            moduleManager.targetHud.setEnabled(true);
            moduleManager.customHotbar.setEnabled(true);
            moduleManager.tabList.setEnabled(true);
            moduleManager.scoreboard.setEnabled(true);
            moduleManager.jumpCircles.setEnabled(true);
            moduleManager.trails.setEnabled(true);
            moduleManager.hitParticles.setEnabled(true);
            moduleManager.hitSound.setEnabled(true);
            moduleManager.swingAnimation.setEnabled(true);
            moduleManager.viewmodel.setEnabled(true);
            moduleManager.tntTimer.setEnabled(true);
            moduleManager.saturationOverlay.setEnabled(true);
            moduleManager.waypoints.setEnabled(true);
        }
        for (HudElement el : hudElements) {
            el.resetPosition();
        }
        saveConfig();
        soundEngine.playToggle(mc, true, soundsEnabled(), soundVolume());
        ToastManager.get().push(
                I18n.tr("Пресет применён", "Preset Applied"),
                visualsRich ? I18n.tr("Визуалы+", "Visuals+") : I18n.tr("Минимал", "Minimal"),
                0xFF10B981, 2.2f
        );
    }

    // -------------------------------------------------------------------------
    // Tab 4: Friends Manager
    // -------------------------------------------------------------------------

    private void renderFriendsTab(
            NanoVgEngine engine, AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        FriendsManager fm = FriendsManager.get();

        float barH = 30f;
        float addW = 104f;
        float inputW = w - addW - 8f;
        drawTextInput(vg, palette, x, y, inputW, barH, newFriendName,
                I18n.tr("Ник игрока...", "Player username..."),
                focusedInput == FOCUS_FRIEND);
        clickTargets.add(new HitAction(x, y, inputW, barH, () -> {
            focusedInput = FOCUS_FRIEND;
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        float addX = x + inputW + 8f;
        drawActionButton(vg, palette, addX, y, addW, barH, "+ " + I18n.tr("Добавить", "Add"), true, false);
        clickTargets.add(new HitAction(addX, y, addW, barH, () -> addFriendAction(mc)));

        float cursorY = y + barH + 8f;

        // Nearby players quick-add row
        if (mc != null && mc.world != null && mc.player != null && fm != null) {
            List<String> nearby = new ArrayList<>();
            for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
                if (p == mc.player) continue;
                String name = p.getName().getString();
                if (!fm.isFriend(name) && !nearby.contains(name)) {
                    nearby.add(name);
                    if (nearby.size() >= 6) break;
                }
            }
            if (!nearby.isEmpty()) {
                Render2D.drawText(vg, I18n.tr("Рядом:", "Nearby:"), x + 2f, cursorY + 11f, 8.5f,
                        palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                float chipX = x + 48f;
                for (String name : nearby) {
                    float cw = Render2D.measureTextBold(vg, "+ " + name, 8.4f) + 14f;
                    if (chipX + cw > x + w) break;
                    drawActionButton(vg, palette, chipX, cursorY, cw, 22f, "+ " + name, false, false);
                    clickTargets.add(new HitAction(chipX, cursorY, cw, 22f, () -> {
                        fm.addFriend(name);
                        soundEngine.playToggle(mc, true, soundsEnabled(), soundVolume());
                    }));
                    chipX += cw + 5f;
                }
                cursorY += 30f;
            }
        }

        float listY = cursorY;
        float listH = (y + h) - listY;
        Set<String> friends = fm != null ? fm.getFriends() : Set.of();

        if (friends.isEmpty()) {
            Render2D.drawText(vg, I18n.tr("Список друзей пуст — добавьте ник выше или нажмите СКМ по игроку",
                    "Friends list is empty — add a username above or middle-click a player"),
                    x + w * 0.5f, listY + listH * 0.42f, 9.6f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            maxScroll = 0f;
            return;
        }

        List<String> friendList = new ArrayList<>(friends);
        float rowH = 34f;
        float gap = 6f;
        float totalH = friendList.size() * (rowH + gap);
        maxScroll = Math.max(0f, totalH - listH);
        targetScroll = clamp(targetScroll, 0f, maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);
        for (int i = 0; i < friendList.size(); i++) {
            String name = friendList.get(i);
            float ry = listY + i * (rowH + gap) - currentScroll;
            if (ry + rowH < listY - 4f || ry > listY + listH + 4f) continue;

            float rw = w - 6f;
            Render2D.drawRoundedRect(vg, x, ry, rw, rowH, 8f, palette.darkMode ? 0x0FFFFFFF : 0x7EFFFFFF);
            Render2D.drawRoundedOutline(vg, x + 0.4f, ry + 0.4f, rw - 0.8f, rowH - 0.8f, 7.6f, 0.8f, palette.outline);

            Render2D.drawIcon(vg, IconType.USER, x + 15f, ry + rowH * 0.5f, 11f, 0xFF10B981);
            Render2D.drawTextBold(vg, name, x + 29f, ry + rowH * 0.5f, 9.6f,
                    palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            float delX = x + rw - 28f;
            float btnY = ry + 6f;
            boolean dh = Render2D.isHovered(mouseX, mouseY, delX, btnY, 22f, 22f);
            Render2D.drawRoundedRect(vg, delX, btnY, 22f, 22f, 6f,
                    dh ? AetherPalette.withAlpha(0xFFF43F5E, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
            Render2D.drawIcon(vg, IconType.TRASH, delX + 11f, btnY + 11f, 10f,
                    dh ? 0xFFF43F5E : palette.onSurfaceVariant);

            if (ry + rowH > listY && ry < listY + listH) {
                clickTargets.add(new HitAction(delX, Math.max(listY, btnY), 22f, 22f, () -> {
                    fm.removeFriend(name);
                    soundEngine.playClick(mc, soundsEnabled(), soundVolume());
                }));
            }
        }
        Render2D.popScissor(vg);
        drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    private void addFriendAction(MinecraftClient mc) {
        FriendsManager fm = FriendsManager.get();
        String name = newFriendName.trim();
        if (fm != null && !name.isEmpty()) {
            fm.addFriend(name);
            newFriendName = "";
            focusedInput = FOCUS_NONE;
            soundEngine.playToggle(mc, true, soundsEnabled(), soundVolume());
            ToastManager.get().push(I18n.tr("Друзья", "Friends"), "+ " + name, 0xFF10B981, 2.0f);
        }
    }

    // -------------------------------------------------------------------------
    // Tab 5: Client Dashboard / Info
    // -------------------------------------------------------------------------

    private void renderInfoTab(
            NanoVgEngine engine, AetherPalette palette,
            float x, float y, float w, float h,
            float screenW, float screenH
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        maxScroll = 0f;

        float colGap = 12f;
        float leftW = (w - colGap) * 0.48f;
        float rightW = w - colGap - leftW;
        float rx = x + leftW + colGap;

        // Left Card: Profile & Live Telemetry
        Render2D.drawRoundedRect(vg, x, y, leftW, h, 10f, palette.darkMode ? 0x0EFFFFFF : 0x7AFFFFFF);
        Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, leftW - 0.8f, h - 0.8f, 9.6f, 0.8f, palette.outline);

        String playerName = mc != null && mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        if (moduleManager.nameProtect.isEnabled()) {
            playerName = moduleManager.nameProtect.mask(playerName);
        }
        engine.textures().drawPlayerHead(engine, mc, mc != null ? mc.player : null,
                x + 14f, y + 14f, 42f, 10f, 0f, palette, playerName);

        Render2D.drawTextBold(vg, playerName, x + 66f, y + 26f, 12.2f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawText(vg, "Aether Client · Fabric 1.21.11", x + 66f, y + 44f, 8.8f,
                palette.primary, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        int fps = mc != null ? mc.getCurrentFps() : 0;
        int ping = 0;
        if (mc != null && mc.player != null && mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
        float ramRatio = clamp(usedMb / (float) maxMb, 0f, 1f);

        int activeCount = 0;
        for (Module m : moduleManager.getModules()) {
            if (m.isEnabled()) activeCount++;
        }

        float statY = y + 74f;
        drawInfoStatRow(vg, palette, x + 14f, statY, leftW - 28f, "FPS", fps + " fps");
        drawInfoStatRow(vg, palette, x + 14f, statY + 30f, leftW - 28f, I18n.tr("Пинг", "Ping"), ping + " ms");
        drawInfoStatRow(vg, palette, x + 14f, statY + 60f, leftW - 28f, I18n.tr("Активные модули", "Active Modules"),
                activeCount + " / " + moduleManager.getModules().size());
        drawInfoStatRow(vg, palette, x + 14f, statY + 90f, leftW - 28f, I18n.tr("Профиль", "Active Profile"),
                configManager.getActiveConfigName());

        // RAM usage bar
        float ramY = statY + 130f;
        Render2D.drawText(vg, "RAM", x + 14f, ramY, 9.0f, palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, usedMb + " / " + maxMb + " MB", x + leftW - 14f, ramY, 8.8f,
                palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawRoundedRect(vg, x + 14f, ramY + 11f, leftW - 28f, 5f, 2.5f, palette.darkMode ? 0x22FFFFFF : 0x1E000000);
        Render2D.drawRoundedRect(vg, x + 14f, ramY + 11f, Math.max(6f, (leftW - 28f) * ramRatio), 5f, 2.5f,
                ramRatio > 0.85f ? 0xFFF43F5E : palette.primary);

        // Right Card: Hotkeys & Dot-Commands Cheat Sheet
        Render2D.drawRoundedRect(vg, rx, y, rightW, h, 10f, palette.darkMode ? 0x0EFFFFFF : 0x7AFFFFFF);
        Render2D.drawRoundedOutline(vg, rx + 0.4f, y + 0.4f, rightW - 0.8f, h - 0.8f, 9.6f, 0.8f, palette.outline);

        Render2D.drawTextBold(vg, I18n.tr("Горячие клавиши и команды", "Shortcuts & Commands"),
                rx + 14f, y + 22f, 10.6f, palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        String[][] tips = {
                {"RShift", I18n.tr("Открыть / закрыть меню", "Open / close menu")},
                {"Ctrl + F", I18n.tr("Быстрый поиск модулей", "Quick module search")},
                {I18n.tr("ПКМ", "RMB"), I18n.tr("Настройки модуля / Сброс слайдера", "Module settings / Reset slider")},
                {"Shift + " + I18n.tr("ПКМ", "RMB"), I18n.tr("Контекстное меню карточки", "Card context menu")},
                {I18n.tr("СКМ", "MMB"), I18n.tr("Бинд карточки / Друг по игроку", "Quick bind / Middle-click friend")},
                {I18n.tr("Колесо", "Scroll"), I18n.tr("Шаг слайдера / Масштаб HUD", "Slider step / HUD widget scale")},
                {".help", I18n.tr("Список чат-команд (.wp, .f, .cfg, .bind)", "Chat commands (.wp, .f, .cfg, .bind)")}
        };

        float ty = y + 46f;
        for (String[] tip : tips) {
            float kw = Math.max(54f, Render2D.measureTextBold(vg, tip[0], 8.2f) + 12f);
            Render2D.drawRoundedRect(vg, rx + 14f, ty - 9f, kw, 18f, 5f,
                    AetherPalette.withAlpha(palette.primary, palette.darkMode ? 40 : 28));
            Render2D.drawTextBold(vg, tip[0], rx + 14f + kw * 0.5f, ty, 8.2f,
                    palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.drawText(vg, tip[1], rx + 22f + kw, ty, 8.7f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            ty += 28f;
        }
    }

    private void drawInfoStatRow(long vg, AetherPalette palette, float x, float y, float w, String label, String val) {
        Render2D.drawText(vg, label, x, y, 9.2f, palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, val, x + w, y, 9.4f, palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawLine(vg, x, y + 13f, x + w, y + 13f, 0.7f, palette.outline);
    }

    // -------------------------------------------------------------------------
    // HUD Editor Outlines, Snap Guides & Floating Toolbar
    // -------------------------------------------------------------------------

    public void renderHudEditorOutlines(NanoVgEngine engine, AetherPalette palette, float hudW, float hudH) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        hudToolbarTargets.clear();

        // Active alignment snap guides
        for (float gx : snapGuideXs) {
            Render2D.drawLine(vg, gx, 0f, gx, hudH, 1.0f, AetherPalette.withAlpha(palette.primary, 195));
        }
        for (float gy : snapGuideYs) {
            Render2D.drawLine(vg, 0f, gy, hudW, gy, 1.0f, AetherPalette.withAlpha(palette.primary, 195));
        }

        // Widget outlines & live scale pills
        for (HudElement el : hudElements) {
            if (!el.isActive()) continue;
            float ex = el.getPixelX(hudW);
            float ey = el.getPixelY(hudH);
            float ew = el.getScaledWidth();
            float eh = el.getScaledHeight();
            boolean dragging = el == draggingHud;
            boolean hovered = Render2D.isHovered(hudMouseX, hudMouseY, ex, ey, ew, eh);

            int strokeCol = dragging
                    ? palette.primary
                    : (hovered ? AetherPalette.withAlpha(palette.primary, 200) : AetherPalette.withAlpha(palette.onSurface, 75));
            Render2D.drawRoundedOutline(vg, ex - 2f, ey - 2f, ew + 4f, eh + 4f, 8f, dragging ? 1.6f : 1.0f, strokeCol);

            if (hovered || dragging) {
                String tag = el.getTitle();
                if (el.getScaleSetting() != null) {
                    tag += String.format(Locale.ROOT, "  %.2fx", el.getElementScale());
                }
                float tw = Render2D.measureTextBold(vg, tag, 8.2f) + 12f;
                float ty = ey > 22f ? ey - 19f : ey + eh + 4f;
                Render2D.drawRoundedRect(vg, ex, ty, tw, 15f, 4f, palette.darkMode ? 0xDC14161F : 0xEBFFFFFF);
                Render2D.drawTextBold(vg, tag, ex + tw * 0.5f, ty + 7.5f, 8.2f,
                        palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }

        if (!hudEditMode) {
            return;
        }

        // Floating HUD Editor Toolbar (top-center)
        float tbW = 312f;
        float tbH = 34f;
        float tbX = (hudW - tbW) * 0.5f;
        float tbY = 12f;

        Render2D.drawLiquidGlassPanel(engine, tbX, tbY, tbW, tbH, 10f, hudW, hudH, palette, 0.86f,
                hudMouseX, hudMouseY, 0.35f, true);

        float btnY = tbY + 5f;
        float btnH = 24f;

        // 1. Widgets Drawer toggle
        float drawerBtnW = 104f;
        float drawerBtnX = tbX + 6f;
        drawActionButton(vg, palette, drawerBtnX, btnY, drawerBtnW, btnH,
                I18n.tr("Виджеты ", "Widgets ") + (hudDrawerOpen ? "▴" : "▾"), hudDrawerOpen, false);
        hudToolbarTargets.add(new HitAction(drawerBtnX, btnY, drawerBtnW, btnH, () -> {
            hudDrawerOpen = !hudDrawerOpen;
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        // 2. Reset Positions
        float resetBtnW = 104f;
        float resetBtnX = drawerBtnX + drawerBtnW + 6f;
        drawActionButton(vg, palette, resetBtnX, btnY, resetBtnW, btnH,
                I18n.tr("Сброс позиций", "Reset Layout"), false, false);
        hudToolbarTargets.add(new HitAction(resetBtnX, btnY, resetBtnW, btnH, () -> {
            for (HudElement el : hudElements) {
                el.resetPosition();
            }
            saveConfig();
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
            ToastManager.get().push("HUD", I18n.tr("Позиции сброшены", "Layout reset"), palette.primary, 2.0f);
        }));

        // 3. Done
        float doneBtnW = tbW - (resetBtnX + resetBtnW - tbX) - 12f;
        float doneBtnX = resetBtnX + resetBtnW + 6f;
        drawActionButton(vg, palette, doneBtnX, btnY, doneBtnW, btnH, I18n.tr("Готово", "Done"), true, false);
        hudToolbarTargets.add(new HitAction(doneBtnX, btnY, doneBtnW, btnH, () -> {
            hudEditMode = false;
            hudDrawerOpen = false;
            draggingHud = null;
            activeTopTab = TAB_MODULES;
            saveConfig();
            soundEngine.playClick(mc, soundsEnabled(), soundVolume());
        }));

        // Subtle bottom hint pill
        String hint = I18n.tr("ЛКМ: двигать  ·  Колесо: масштаб  ·  ПКМ: скрыть  ·  Esc: назад",
                "LMB: Move  ·  Wheel: Scale  ·  RMB: Hide  ·  Esc: Back");
        float hw = Render2D.measureText(vg, hint, 8.4f) + 20f;
        Render2D.drawRoundedRect(vg, (hudW - hw) * 0.5f, tbY + tbH + 6f, hw, 18f, 6f,
                palette.darkMode ? 0xB812141C : 0xD4FFFFFF);
        Render2D.drawText(vg, hint, hudW * 0.5f, tbY + tbH + 15f, 8.4f,
                palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

        // Widgets Toggle Drawer
        if (hudDrawerOpen) {
            int cols = 2;
            int rows = (hudElements.size() + 1) / 2;
            float dw = 312f;
            float cellH = 24f;
            float dh = rows * (cellH + 4f) + 12f;
            float dx = tbX;
            float dy = tbY + tbH + 28f;

            Render2D.drawLiquidGlassPanel(engine, dx, dy, dw, dh, 10f, hudW, hudH, palette, 0.90f,
                    hudMouseX, hudMouseY, 0.25f, true);

            float cellW = (dw - 20f) * 0.5f;
            for (int i = 0; i < hudElements.size(); i++) {
                HudElement el = hudElements.get(i);
                int c = i % cols;
                int r = i / cols;
                float cx = dx + 8f + c * (cellW + 4f);
                float cy = dy + 6f + r * (cellH + 4f);
                boolean active = el.isActive();
                boolean hov = Render2D.isHovered(hudMouseX, hudMouseY, cx, cy, cellW, cellH);

                int fill = active
                        ? AetherPalette.withAlpha(palette.primary, hov ? 58 : 38)
                        : (hov ? (palette.darkMode ? 0x1AFFFFFF : 0x16000000) : (palette.darkMode ? 0x0CFFFFFF : 0x0A000000));
                Render2D.drawRoundedRect(vg, cx, cy, cellW, cellH, 6f, fill);
                Render2D.drawCircle(vg, cx + 10f, cy + cellH * 0.5f, 3.2f, active ? palette.primary : 0x668E95A8);
                Render2D.drawText(vg, el.getTitle(), cx + 19f, cy + cellH * 0.5f, 8.6f,
                        active ? palette.onSurface : palette.onSurfaceVariant,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

                hudToolbarTargets.add(new HitAction(cx, cy, cellW, cellH, () -> {
                    el.setActive(!active);
                    saveConfig();
                    soundEngine.playToggle(mc, !active, soundsEnabled(), soundVolume());
                }));
            }
        }
    }

    // -------------------------------------------------------------------------
    // Shared Drawing & Input Helpers
    // -------------------------------------------------------------------------

    private void drawPillSwitch(long vg, float x, float y, float w, float h, float progress, AetherPalette palette) {
        float p = clamp(progress, 0f, 1f);
        int trackOff = palette.darkMode ? 0x2BFFFFFF : 0x29000000;
        int trackCol = AetherPalette.lerpArgb(trackOff, palette.primary, p);
        Render2D.drawRoundedRect(vg, x, y, w, h, h * 0.5f, trackCol);

        float knobR = (h - 4f) * 0.5f;
        float knobX = x + 2f + knobR + (w - 4f - knobR * 2f) * p;
        Render2D.drawCircle(vg, knobX, y + h * 0.5f, knobR, 0xFFFFFFFF);
    }

    private void drawTextInput(
            long vg, AetherPalette palette,
            float x, float y, float w, float h,
            String value, String placeholder, boolean focused
    ) {
        boolean hov = Render2D.isHovered(mouseX, mouseY, x, y, w, h);
        int bg = focused
                ? (palette.darkMode ? 0x20FFFFFF : 0xD4FFFFFF)
                : (hov ? (palette.darkMode ? 0x16FFFFFF : 0xA8FFFFFF) : (palette.darkMode ? 0x10FFFFFF : 0x7AFFFFFF));
        Render2D.drawRoundedRect(vg, x, y, w, h, 7f, bg);
        Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, w - 0.8f, h - 0.8f, 6.6f, 0.8f,
                focused ? AetherPalette.withAlpha(palette.primary, 190) : palette.outline);

        Render2D.pushScissor(vg, x + 8f, y, w - 16f, h);
        String txt = value.isEmpty() && !focused
                ? placeholder
                : value + (focused && ((int) (timeSec * 2.2f) & 1) == 0 ? "|" : "");
        Render2D.drawText(vg, txt, x + 10f, y + h * 0.5f, 9.2f,
                value.isEmpty() && !focused ? palette.onSurfaceVariant : palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
    }

    private void drawActionButton(
            long vg, AetherPalette palette,
            float x, float y, float w, float h,
            String label, boolean primary, boolean danger
    ) {
        boolean hov = Render2D.isHovered(hudEditMode ? hudMouseX : mouseX, hudEditMode ? hudMouseY : mouseY, x, y, w, h);
        int bg;
        int fg;
        if (primary) {
            bg = hov ? AetherPalette.lerpArgb(palette.primary, 0xFFFFFFFF, 0.14f) : palette.primary;
            fg = palette.onPrimary;
        } else if (danger) {
            bg = hov ? AetherPalette.withAlpha(0xFFF43F5E, 58) : AetherPalette.withAlpha(0xFFF43F5E, 26);
            fg = 0xFFF43F5E;
        } else {
            bg = hov ? AetherPalette.withAlpha(palette.primary, 40) : (palette.darkMode ? 0x14FFFFFF : 0x12000000);
            fg = hov ? palette.primary : palette.onSurface;
        }
        Render2D.drawRoundedRect(vg, x, y, w, h, 7f, bg);
        Render2D.drawTextBold(vg, label, x + w * 0.5f, y + h * 0.5f, 8.7f,
                fg, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
    }

    private void drawScrollbar(long vg, float x, float y, float viewH, float contentH, float visibleH, AetherPalette palette) {
        if (maxScroll <= 1f || contentH <= visibleH) return;
        float thumbH = Math.max(22f, viewH * (visibleH / contentH));
        float ratio = clamp(currentScroll / maxScroll, 0f, 1f);
        float thumbY = y + (viewH - thumbH) * ratio;
        int alpha = Math.round(55f + scrollActivity * 115f);
        Render2D.drawRoundedRect(vg, x, thumbY, 2.8f, thumbH, 1.4f, AetherPalette.withAlpha(palette.primary, alpha));
    }

    private void updateSliderFromCursor(NumberSetting ns, float trackX, float trackW, float cx) {
        double ratio = clamp((cx - trackX) / Math.max(1f, trackW), 0f, 1f);
        ns.setValue(ns.getMin() + ratio * (ns.getMax() - ns.getMin()));
    }

    private void appendToFocusedInput(String text) {
        switch (focusedInput) {
            case FOCUS_SEARCH -> {
                if (searchQuery.length() < 32) {
                    searchQuery += text;
                    targetScroll = 0f;
                }
            }
            case FOCUS_CONFIG -> {
                if (newConfigName.length() < 28) newConfigName += text;
            }
            case FOCUS_FRIEND -> {
                if (newFriendName.length() < 24) newFriendName += text;
            }
            case FOCUS_WAYPOINT -> {
                if (newWaypointName.length() < 28) newWaypointName += text;
            }
            default -> {
            }
        }
    }

    private void backspaceFocusedInput() {
        switch (focusedInput) {
            case FOCUS_SEARCH -> {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    targetScroll = 0f;
                }
            }
            case FOCUS_CONFIG -> {
                if (!newConfigName.isEmpty()) newConfigName = newConfigName.substring(0, newConfigName.length() - 1);
            }
            case FOCUS_FRIEND -> {
                if (!newFriendName.isEmpty()) newFriendName = newFriendName.substring(0, newFriendName.length() - 1);
            }
            case FOCUS_WAYPOINT -> {
                if (!newWaypointName.isEmpty()) newWaypointName = newWaypointName.substring(0, newWaypointName.length() - 1);
            }
            default -> {
            }
        }
    }

    private void submitFocusedInput(MinecraftClient mc) {
        switch (focusedInput) {
            case FOCUS_CONFIG -> saveProfileAction(mc);
            case FOCUS_FRIEND -> addFriendAction(mc);
            case FOCUS_WAYPOINT -> addCurrentLocationWaypoint(mc);
            default -> focusedInput = FOCUS_NONE;
        }
    }

    private int countFavoriteModules() {
        int c = 0;
        for (Module m : moduleManager.getModules()) {
            if (m.favorite) c++;
        }
        return c;
    }

    private int countCategoryModules(Category cat) {
        int c = 0;
        for (Module m : moduleManager.getModules()) {
            if (m.getCategory() == cat) c++;
        }
        return c;
    }

    private static IconType iconForCategory(Category c) {
        return switch (c) {
            case VISUAL -> IconType.EYE;
            case WORLD -> IconType.CAMERA;
            case PLAYER -> IconType.SPARKLES;
            case HUD -> IconType.HUD;
            case UTILITY -> IconType.SLIDERS;
            case CLIENT -> IconType.CLIENT;
        };
    }

    private static IconType iconForModule(Module m) {
        return switch (m.getId()) {
            case "esp", "chams", "hitboxes", "item_esp", "hole_esp", "block_overlay" -> IconType.EYE;
            case "tracers", "arrows" -> IconType.ARROW;
            case "target_esp", "crosshair", "hp_focus", "mace_helper" -> IconType.TARGET;
            case "waypoints" -> IconType.WAYPOINT;
            case "tnt_timer" -> IconType.TNT;
            case "saturation_overlay" -> IconType.FOOD;
            case "chat_enhancements" -> IconType.CHAT;
            case "zoom", "freelook", "freecam", "dynamic_fov", "aspect_ratio", "screenshot_pro", "motion_blur" -> IconType.CAMERA;
            case "fullbright", "time_changer", "weather", "custom_sky", "ambience", "color_filter" -> IconType.SUN;
            case "hit_sound" -> IconType.SOUND;
            case "viewmodel", "swing_animation", "item_physics", "item_radius" -> IconType.HAND;
            case "totem_effects", "kill_effect", "damage_vignette", "hp_counter" -> IconType.HEART;
            case "jump_circles", "trails", "breadcrumbs", "hit_particles", "particles", "world_particles" -> IconType.SPARKLES;
            case "projectiles", "pearl_predict", "click_pearl" -> IconType.RING;
            case "anti_blind", "no_render", "name_protect", "unhook" -> IconType.SHIELD;
            case "china_hat", "cosmetics", "hit_color" -> IconType.USER;
            case "hud", "target_hud", "custom_hotbar", "custom_scoreboard", "custom_tablist", "notifications" -> IconType.HUD;
            case "shulker_preview", "chest_stealer", "inv_arranger", "item_scroller", "fast_swap" -> IconType.FOLDER;
            case "auto_sprint", "auto_tool", "auto_tpaccept" -> IconType.FIRE;
            case "clickgui", "discord_rpc" -> IconType.CLIENT;
            default -> iconForCategory(m.getCategory());
        };
    }

    private static String readClipboard(MinecraftClient mc) {
        try {
            long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
            return win != 0L ? GLFW.glfwGetClipboardString(win) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void writeClipboard(MinecraftClient mc, String text) {
        try {
            long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
            if (win != 0L && text != null) {
                GLFW.glfwSetClipboardString(win, text);
            }
        } catch (Throwable ignored) {
        }
    }

    private static float easeOutCubic(float t) {
        float inv = 1f - clamp(t, 0f, 1f);
        return 1f - inv * inv * inv;
    }

    private static float easeInCubic(float t) {
        float c = clamp(t, 0f, 1f);
        return c * c * c;
    }

    private static float easeOutBack(float t) {
        float c = clamp(t, 0f, 1f) - 1f;
        return 1f + 1.55f * c * c * c + 0.55f * c * c;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
