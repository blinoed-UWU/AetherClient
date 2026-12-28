package dev.aetherclient.client.gui;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.config.ConfigManager;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.module.setting.Setting;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.Render2D.IconType;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared ClickGUI state, layout metrics, viewport-clipped hit-target registration,
 * 350ms hover tooltip tracking, and common NanoVG drawing helpers.
 */
final class GuiContext {
    static final int TAB_MODULES = 0;
    static final int TAB_HUD = 1;
    static final int TAB_THEME = 2;
    static final int TAB_WAYPOINTS = 3;
    static final int TAB_CONFIGS = 4;
    static final int TAB_FRIENDS = 5;
    static final int TAB_INFO = 6;
    static final int TAB_COUNT = 7;

    static final int RAIL_ALL = 0;
    static final int RAIL_FAVORITES = 1;
    static final int RAIL_COUNT = 2 + Category.values().length;

    static final int FOCUS_NONE = 0;
    static final int FOCUS_SEARCH = 1;
    static final int FOCUS_CONFIG = 2;
    static final int FOCUS_FRIEND = 3;
    static final int FOCUS_WAYPOINT = 4;

    static final float TOOLTIP_DELAY_SEC = 0.35f;

    enum ModuleFilter {
        ALL,
        ENABLED,
        BOUND,
        MODIFIED
    }

    record HitAction(float x, float y, float w, float h, Runnable action) {
    }

    record SliderBox(NumberSetting setting, float x, float y, float w, float h, float trackX, float trackW) {
    }

    final ModuleManager moduleManager;
    final ConfigManager configManager;
    final List<HudElement> hudElements;
    final SoundEngine soundEngine;
    final Runnable unloadCallback;

    boolean open = false;
    boolean hudEditMode = false;
    float rawOpen = 0f;
    float openAnim = 0f;
    float timeSec = 0f;
    long frameId = 0L;

    int activeTopTab = TAB_MODULES;
    int selectedRail = RAIL_ALL;
    ModuleFilter moduleFilter = ModuleFilter.ALL;
    int focusedInput = FOCUS_NONE;

    String searchQuery = "";
    String newConfigName = "";
    String newFriendName = "";
    String newWaypointName = "";

    long unloadArmedUntilMs = 0L;

    // Smooth scroll state for main modal content
    float targetScroll = 0f;
    float currentScroll = 0f;
    float maxScroll = 0f;
    float scrollActivity = 0f;

    // Cursor coordinates in UI & HUD spaces
    float mouseX = 0f;
    float mouseY = 0f;
    float hudMouseX = 0f;
    float hudMouseY = 0f;
    float lastHudW = 1280f;
    float lastHudH = 720f;
    float lastScreenW = 1280f;
    float lastScreenH = 720f;

    // Cached panel bounds
    float pX;
    float pY;
    float pW;
    float pH;
    float bodyX;
    float bodyY;
    float bodyW;
    float bodyH;

    // Active interactions
    NumberSetting draggingSlider = null;
    float sliderTrackX = 0f;
    float sliderTrackW = 1f;
    KeybindSetting listeningKeybind = null;

    // Dedicated module settings sub-view with spring slide/crossfade
    Module settingsModule = null;
    Module lastSettingsModule = null;
    final Spring settingsSpring = new Spring(260f, 25f);
    String pendingFocusSettingId = null;
    String highlightedSettingId = null;
    float highlightFlashSec = 0f;

    // Context menu (Shift+RMB on module card)
    Module contextModule = null;
    float contextX = 0f;
    float contextY = 0f;
    float contextW = 152f;
    float contextH = 0f;
    final Spring contextSpring = new Spring(240f, 22f);

    // Hit targets rebuilt each frame
    boolean hitsEnabled = true;
    final List<HitAction> clickTargets = new ArrayList<>(128);
    final List<HitAction> rightClickTargets = new ArrayList<>(64);
    final List<HitAction> middleClickTargets = new ArrayList<>(48);
    final List<SliderBox> sliderBoxes = new ArrayList<>(32);

    // 350ms delayed hover tooltip tracker
    private String tooltipKey = null;
    private String tooltipTitle = null;
    private String tooltipBody = null;
    private float tooltipAnchorX = 0f;
    private float tooltipAnchorY = 0f;
    private float tooltipHoverSec = 0f;
    private boolean tooltipClaimedThisFrame = false;

    // Reusable spring for tactile click feedback on buttons/cards
    final ColorPickerPopup colorPicker;

    GuiContext(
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
        this.colorPicker = new ColorPickerPopup(this);
    }

    boolean soundsEnabled() {
        return moduleManager.clickGui.uiSounds.isEnabled();
    }

    float soundVolume() {
        return moduleManager.clickGui.soundVolume.asFloat();
    }

    void playClick(MinecraftClient mc) {
        soundEngine.playClick(mc, soundsEnabled(), soundVolume());
    }

    void playToggle(MinecraftClient mc, boolean enabled) {
        soundEngine.playToggle(mc, enabled, soundsEnabled(), soundVolume());
    }

    void playHover() {
        soundEngine.playHover(soundsEnabled(), soundVolume());
    }

    void saveConfig() {
        configManager.saveClientConfig(moduleManager, hudElements);
    }

    void resetScroll() {
        targetScroll = 0f;
        currentScroll = 0f;
        maxScroll = 0f;
    }

    void openModuleSettings(MinecraftClient mc, Module m) {
        openModuleSettingsFocused(mc, m, null);
    }

    void openModuleSettingsFocused(MinecraftClient mc, Module m, String settingId) {
        if (m == null) {
            return;
        }
        activeTopTab = TAB_MODULES;
        hudEditMode = false;
        contextModule = null;
        focusedInput = FOCUS_NONE;
        boolean wasOpenOnSame = settingsModule == m;
        settingsModule = m;
        lastSettingsModule = m;
        colorPicker.close();
        pendingFocusSettingId = settingId;
        if (settingId != null && !settingId.isEmpty()) {
            highlightedSettingId = settingId;
            highlightFlashSec = 1.6f;
        }
        if (!wasOpenOnSame) {
            resetScroll();
            settingsSpring.snap(0f);
            settingsSpring.setTarget(1f);
        }
        playClick(mc);
    }

    void closeModuleSettings(MinecraftClient mc) {
        if (settingsModule == null) {
            return;
        }
        lastSettingsModule = settingsModule;
        settingsModule = null;
        colorPicker.close();
        pendingFocusSettingId = null;
        resetScroll();
        settingsSpring.setTarget(0f);
        playClick(mc);
    }

    void switchTopTab(MinecraftClient mc, int tabIdx) {
        if (tabIdx == TAB_HUD) {
            hudEditMode = true;
            contextModule = null;
            focusedInput = FOCUS_NONE;
            colorPicker.close();
            playClick(mc);
            return;
        }
        hudEditMode = false;
        if (activeTopTab != tabIdx || settingsModule != null) {
            activeTopTab = tabIdx;
            settingsModule = null;
            lastSettingsModule = null;
            settingsSpring.snap(0f);
            colorPicker.close();
            contextModule = null;
            focusedInput = FOCUS_NONE;
            resetScroll();
        }
        playClick(mc);
    }

    void resetSettingWithFeedback(MinecraftClient mc, Setting<?> setting) {
        if (setting == null) {
            return;
        }
        setting.resetToDefault();
        if (setting == listeningKeybind) {
            listeningKeybind = null;
        }
        if (setting == colorPicker.getExpandedSetting()) {
            colorPicker.syncFromCurrentValue();
        }
        saveConfig();
        playClick(mc);
        ToastManager.get().push(
                setting.getName(),
                I18n.tr("Сброшено по умолчанию", "Reset to default"),
                0xFFF59E0B,
                1.6f
        );
    }

    // -------------------------------------------------------------------------
    // Frame Lifecycle & Viewport-Clipped Hit Target Registration
    // -------------------------------------------------------------------------

    void beginFrame(float screenW, float screenH, float dt) {
        long sharedFrameId = AetherClientMain.getCurrentFrameId();
        this.frameId = sharedFrameId > 0L ? sharedFrameId : (this.frameId + 1L);
        this.timeSec += dt;
        this.hitsEnabled = true;
        this.lastScreenW = screenW;
        this.lastScreenH = screenH;
        this.clickTargets.clear();
        this.rightClickTargets.clear();
        this.middleClickTargets.clear();
        this.sliderBoxes.clear();
        this.colorPicker.beginFrame();
        this.tooltipClaimedThisFrame = false;
        if (highlightFlashSec > 0f) {
            highlightFlashSec = Math.max(0f, highlightFlashSec - dt);
            if (highlightFlashSec <= 0f) {
                highlightedSettingId = null;
            }
        }
    }

    void addClick(float x, float y, float w, float h, Runnable action) {
        if (!hitsEnabled || w <= 0.5f || h <= 0.5f) {
            return;
        }
        clickTargets.add(new HitAction(x, y, w, h, action));
    }

    void addClippedClick(float x, float y, float w, float h, float clipTop, float clipBottom, Runnable action) {
        if (!hitsEnabled) {
            return;
        }
        float clampedTop = Math.max(y, clipTop);
        float clampedBot = Math.min(y + h, clipBottom);
        if (clampedBot <= clampedTop + 0.5f || w <= 0.5f) {
            return;
        }
        clickTargets.add(new HitAction(x, clampedTop, w, clampedBot - clampedTop, action));
    }

    void addClippedRightClick(float x, float y, float w, float h, float clipTop, float clipBottom, Runnable action) {
        if (!hitsEnabled) {
            return;
        }
        float clampedTop = Math.max(y, clipTop);
        float clampedBot = Math.min(y + h, clipBottom);
        if (clampedBot <= clampedTop + 0.5f || w <= 0.5f) {
            return;
        }
        rightClickTargets.add(new HitAction(x, clampedTop, w, clampedBot - clampedTop, action));
    }

    void addClippedMiddleClick(float x, float y, float w, float h, float clipTop, float clipBottom, Runnable action) {
        if (!hitsEnabled) {
            return;
        }
        float clampedTop = Math.max(y, clipTop);
        float clampedBot = Math.min(y + h, clipBottom);
        if (clampedBot <= clampedTop + 0.5f || w <= 0.5f) {
            return;
        }
        middleClickTargets.add(new HitAction(x, clampedTop, w, clampedBot - clampedTop, action));
    }

    void addClippedSlider(
            NumberSetting setting,
            float x, float y, float w, float h,
            float trackX, float trackW,
            float clipTop, float clipBottom
    ) {
        if (!hitsEnabled) {
            return;
        }
        float clampedTop = Math.max(y, clipTop);
        float clampedBot = Math.min(y + h, clipBottom);
        if (clampedBot <= clampedTop + 0.5f || w <= 0.5f) {
            return;
        }
        sliderBoxes.add(new SliderBox(setting, x, clampedTop, w, clampedBot - clampedTop, trackX, trackW));
    }

    boolean isHoveredClipped(float x, float y, float w, float h, float clipTop, float clipBottom) {
        if (!hitsEnabled || contextModule != null) {
            return false;
        }
        float clampedTop = Math.max(y, clipTop);
        float clampedBot = Math.min(y + h, clipBottom);
        if (clampedBot <= clampedTop + 0.5f || w <= 0.5f) {
            return false;
        }
        return Render2D.isHovered(mouseX, mouseY, x, clampedTop, w, clampedBot - clampedTop);
    }

    // -------------------------------------------------------------------------
    // 350ms Delayed Tooltip Support
    // -------------------------------------------------------------------------

    void requestTooltip(String key, String title, String body, float anchorX, float anchorY) {
        if (!hitsEnabled || key == null || (title == null && body == null)) {
            return;
        }
        if (draggingSlider != null || colorPicker.isDragging() || contextModule != null) {
            return;
        }
        tooltipClaimedThisFrame = true;
        if (!key.equals(tooltipKey)) {
            tooltipKey = key;
            tooltipHoverSec = 0f;
        }
        tooltipTitle = title;
        tooltipBody = body;
        tooltipAnchorX = anchorX;
        tooltipAnchorY = anchorY;
    }

    void resetTooltip() {
        tooltipKey = null;
        tooltipTitle = null;
        tooltipBody = null;
        tooltipHoverSec = 0f;
        tooltipClaimedThisFrame = false;
    }

    void renderPendingTooltip(NanoVgEngine engine, AetherPalette palette, float screenW, float screenH, float dt) {
        if (!tooltipClaimedThisFrame || draggingSlider != null || colorPicker.isDragging() || contextModule != null) {
            resetTooltip();
            return;
        }
        tooltipHoverSec += dt;
        if (tooltipHoverSec < TOOLTIP_DELAY_SEC) {
            return;
        }
        float fade = clamp((tooltipHoverSec - TOOLTIP_DELAY_SEC) / 0.12f, 0f, 1f);
        long vg = engine.handle();
        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, fade);
        Render2D.drawTooltipCard(engine, tooltipTitle, tooltipBody, tooltipAnchorX, tooltipAnchorY,
                244f, screenW, screenH, palette);
        NanoVG.nvgRestore(vg);
    }

    // -------------------------------------------------------------------------
    // Coordinate Projection (Matches AetherClientMain.resolveHudScale 1:1)
    // -------------------------------------------------------------------------

    float resolveHudScale(Window win) {
        int fbH = Math.max(1, win.getFramebufferHeight());
        float autoBase = Math.max(1.12f, Math.min(1.95f, (fbH / 1080f) * 1.38f));
        return Math.max(0.70f, autoBase * moduleManager.hud.hudScale.asFloat());
    }

    float resolveHudWidth(MinecraftClient mc) {
        if (mc != null && mc.getWindow() != null) {
            Window win = mc.getWindow();
            float scale = resolveHudScale(win);
            return Math.max(1, win.getFramebufferWidth()) / scale;
        }
        return lastHudW > 1f ? lastHudW : 1280f;
    }

    float resolveHudHeight(MinecraftClient mc) {
        if (mc != null && mc.getWindow() != null) {
            Window win = mc.getWindow();
            float scale = resolveHudScale(win);
            return Math.max(1, win.getFramebufferHeight()) / scale;
        }
        return lastHudH > 1f ? lastHudH : 720f;
    }

    // -------------------------------------------------------------------------
    // Shared UI Drawing Helpers
    // -------------------------------------------------------------------------

    void drawPillSwitch(long vg, float x, float y, float w, float h, float progress, AetherPalette palette) {
        float p = clamp(progress, 0f, 1f);
        int trackOff = palette.darkMode ? 0x2BFFFFFF : 0x29000000;
        int trackCol = AetherPalette.lerpArgb(trackOff, palette.primary, p);
        Render2D.drawRoundedRect(vg, x, y, w, h, h * 0.5f, trackCol);

        float knobR = (h - 4f) * 0.5f;
        float knobX = x + 2f + knobR + (w - 4f - knobR * 2f) * p;
        Render2D.drawCircle(vg, knobX, y + h * 0.5f, knobR, 0xFFFFFFFF);
    }

    void drawTextInput(
            long vg, AetherPalette palette,
            float x, float y, float w, float h,
            String value, String placeholder, boolean focused
    ) {
        boolean hov = hitsEnabled && Render2D.isHovered(mouseX, mouseY, x, y, w, h);
        int bg = focused
                ? (palette.darkMode ? 0x20FFFFFF : 0xD4FFFFFF)
                : (hov ? (palette.darkMode ? 0x16FFFFFF : 0xA8FFFFFF) : (palette.darkMode ? 0x10FFFFFF : 0x7AFFFFFF));
        Render2D.drawRoundedRect(vg, x, y, w, h, 7f, bg);
        Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, w - 0.8f, h - 0.8f, 6.6f, 0.8f,
                focused ? AetherPalette.withAlpha(palette.primary, 190) : palette.outline);

        Render2D.pushScissor(vg, x + 8f, y, Math.max(0f, w - 16f), h);
        String txt = value.isEmpty() && !focused
                ? placeholder
                : value + (focused && ((int) (timeSec * 2.2f) & 1) == 0 ? "|" : "");
        Render2D.drawText(vg, txt, x + 10f, y + h * 0.5f, 9.2f,
                value.isEmpty() && !focused ? palette.onSurfaceVariant : palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
    }

    void drawActionButton(
            long vg, AetherPalette palette,
            float x, float y, float w, float h,
            String label, boolean primary, boolean danger
    ) {
        drawActionButtonAtCursor(
                vg, palette, x, y, w, h, label, primary, danger,
                hudEditMode ? hudMouseX : mouseX,
                hudEditMode ? hudMouseY : mouseY
        );
    }

    void drawActionButtonAtCursor(
            long vg, AetherPalette palette,
            float x, float y, float w, float h,
            String label, boolean primary, boolean danger,
            float cx, float cy
    ) {
        boolean hov = (hudEditMode || hitsEnabled) && Render2D.isHovered(cx, cy, x, y, w, h);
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
        Render2D.pushScissor(vg, x + 4f, y, Math.max(0f, w - 8f), h);
        Render2D.drawTextBold(vg, label, x + w * 0.5f, y + h * 0.5f, 8.6f,
                fg, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
    }

    void drawScrollbar(long vg, float x, float y, float viewH, float contentH, float visibleH, AetherPalette palette) {
        drawScrollbar(vg, x, y, viewH, contentH, visibleH, currentScroll, maxScroll, scrollActivity, palette);
    }

    static void drawScrollbar(
            long vg,
            float x, float y, float viewH,
            float contentH, float visibleH,
            float scrollPos, float maxScrollPos, float activity,
            AetherPalette palette
    ) {
        if (maxScrollPos <= 1f || contentH <= visibleH || viewH <= 4f) {
            return;
        }
        float thumbH = Math.max(22f, viewH * (visibleH / contentH));
        float ratio = clamp(scrollPos / maxScrollPos, 0f, 1f);
        float thumbY = y + (viewH - thumbH) * ratio;
        int alpha = Math.round(55f + clamp(activity, 0f, 1f) * 115f);
        Render2D.drawRoundedRect(vg, x, thumbY, 2.8f, thumbH, 1.4f, AetherPalette.withAlpha(palette.primary, alpha));
    }

    static void updateSliderFromCursor(NumberSetting ns, float trackX, float trackW, float cx) {
        double ratio = clamp((cx - trackX) / Math.max(1f, trackW), 0f, 1f);
        ns.setValue(ns.getMin() + ratio * (ns.getMax() - ns.getMin()));
    }

    static String readClipboard(MinecraftClient mc) {
        try {
            long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
            return win != 0L ? GLFW.glfwGetClipboardString(win) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void writeClipboard(MinecraftClient mc, String text) {
        try {
            long win = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
            if (win != 0L && text != null) {
                GLFW.glfwSetClipboardString(win, text);
            }
        } catch (Throwable ignored) {
        }
    }

    static IconType iconForCategory(Category c) {
        return switch (c) {
            case VISUAL -> IconType.EYE;
            case WORLD -> IconType.CAMERA;
            case PLAYER -> IconType.SPARKLES;
            case HUD -> IconType.HUD;
            case UTILITY -> IconType.SLIDERS;
            case CLIENT -> IconType.CLIENT;
            default -> IconType.MODULES;
        };
    }

    static IconType iconForModule(Module m) {
        return switch (m.getId()) {
            case "esp", "chams", "hitboxes", "item_esp", "hole_esp", "block_overlay" -> IconType.EYE;
            case "tracers", "arrows" -> IconType.ARROW;
            case "target_esp", "crosshair", "hp_focus", "mace_helper" -> IconType.TARGET;
            case "waypoints" -> IconType.WAYPOINT;
            case "chunk_borders" -> IconType.GRID;
            case "tnt_timer" -> IconType.TNT;
            case "saturation_overlay" -> IconType.FOOD;
            case "chat_enhancements" -> IconType.CHAT;
            case "auto_text" -> IconType.COMMAND;
            case "zoom", "free_look", "freecam", "dynamic_fov", "aspect_ratio",
                    "screenshot_pro", "motion_blur", "camera_tweaks" -> IconType.CAMERA;
            case "fullbright", "time_changer", "weather", "custom_sky", "ambience" -> IconType.SUN;
            case "color_filter" -> IconType.THEME;
            case "hit_sound" -> IconType.SOUND;
            case "viewmodel", "swing_anim", "item_physics", "item_radius" -> IconType.HAND;
            case "totem_effects", "kill_effect", "damage_vignette", "hp_counter" -> IconType.HEART;
            case "durability_alert", "notifications" -> IconType.BELL;
            case "jump_circles", "trails", "breadcrumbs", "hit_particles",
                    "particles", "world_particles" -> IconType.SPARKLES;
            case "projectiles", "pearl_predict", "click_pearl" -> IconType.RING;
            case "antiblind", "no_render", "name_protect", "unhook" -> IconType.SHIELD;
            case "china_hat", "cosmetics", "hit_color" -> IconType.USER;
            case "toggle_sneak" -> IconType.PLAYER;
            case "hud", "targethud", "custom_hotbar", "scoreboard", "tablist", "custom_bossbar" -> IconType.HUD;
            case "shulker_preview", "chest_stealer", "inv_arranger", "item_scroller", "fast_swap" -> IconType.FOLDER;
            case "auto_sprint", "auto_tool", "auto_tp_accept" -> IconType.FIRE;
            case "fps_reducer" -> IconType.CLOCK;
            case "clickgui", "discord_rpc" -> IconType.CLIENT;
            default -> iconForCategory(m.getCategory());
        };
    }

    static float easeOutCubic(float t) {
        float inv = 1f - clamp(t, 0f, 1f);
        return 1f - inv * inv * inv;
    }

    static float easeInCubic(float t) {
        float c = clamp(t, 0f, 1f);
        return c * c * c;
    }

    static float easeOutBack(float t) {
        float c = clamp(t, 0f, 1f) - 1f;
        return 1f + 1.55f * c * c * c + 0.55f * c * c;
    }

    static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
