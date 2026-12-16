package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

public final class HotkeysHud extends HudElement {
    private final ModuleManager moduleManager;
    private final HudModule hudModule;
    private final List<Module> activeKeyedModules = new ArrayList<>();

    public HotkeysHud(ModuleManager moduleManager, HudModule hudModule) {
        super("hotkeys", "Активные бинды", 0.012f, 0.440f);
        setTitleEn("Active Keybinds");
        this.moduleManager = moduleManager;
        this.hudModule = hudModule;
        this.width = 138f;
        this.height = 42f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.hotkeys.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.hotkeys.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleHotkeys;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        for (Module m : moduleManager.getModules()) {
            if (isBoundActive(m)) return true;
        }
        return false;
    }

    private static boolean isBoundActive(Module m) {
        if (!m.isEnabled() || m.getKeybind() == null) return false;
        Integer key = m.getKeybind().getValue();
        // Mouse binds use negative codes (-100..-107), keyboard binds are positive; GLFW_KEY_UNKNOWN is -1
        return key != null && key != GLFW.GLFW_KEY_UNKNOWN;
    }

    private void collectActive(long vg) {
        activeKeyedModules.clear();
        float maxW = 132f;
        for (Module m : moduleManager.getModules()) {
            if (isBoundActive(m)) {
                activeKeyedModules.add(m);
                float nameW = Render2D.measureText(vg, m.getName(), 9.2f);
                float keyW = Render2D.measureTextBold(vg, m.getKeybind().getKeyLabel(), 8.2f) + 10f;
                float w = 22f + nameW + keyW + 14f;
                if (w > maxW) maxW = w;
            }
        }
        this.width = Math.min(220f, maxW);
        this.height = activeKeyedModules.isEmpty() ? 38f : (25f + activeKeyedModules.size() * 19f);
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleHotkeys.asFloat();
        collectActive(engine.handle());
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        long vg = engine.handle();
        collectActive(vg);
        if (activeKeyedModules.isEmpty() && !editMode) return;

        Render2D.drawHudGlass(engine, x, y, width, height, 9f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        Render2D.drawTextBold(vg, I18n.tr("Бинды", "Keybinds"), x + 10f, y + 12f, 9.4f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        if (activeKeyedModules.isEmpty()) {
            Render2D.drawText(vg, I18n.tr("Нет активных биндов", "No active binds"),
                    x + 10f, y + 27f, 8.8f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            return;
        }

        float rowY = y + 28f;
        for (Module m : activeKeyedModules) {
            Render2D.drawCircle(vg, x + 11f, rowY, 2.2f, palette.primary);
            Render2D.drawText(vg, m.getName(), x + 18f, rowY, 9.2f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            String keyStr = m.getKeybind().getKeyLabel();
            float kw = Render2D.measureTextBold(vg, keyStr, 8.2f) + 10f;
            float kx = x + width - kw - 8f;
            Render2D.drawRoundedRect(vg, kx, rowY - 6.5f, kw, 13f, 3.5f, AetherPalette.withAlpha(palette.primary, 32));
            Render2D.drawRoundedOutline(vg, kx, rowY - 6.5f, kw, 13f, 3.5f, 0.75f, AetherPalette.withAlpha(palette.primary, 130));
            Render2D.drawTextBold(vg, keyStr, kx + kw * 0.5f, rowY, 8.2f, palette.primary,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            rowY += 19f;
        }
    }
}
