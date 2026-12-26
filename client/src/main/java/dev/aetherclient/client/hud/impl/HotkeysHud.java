package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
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

/**
 * Active bound modules HUD with pooled zero-allocation measurement between
 * {@link #prepareSize} and {@link #render}, and smooth cached snapshot fade-out.
 */
public final class HotkeysHud extends HudElement {
    private static final int MAX_ROWS = 24;

    private static final class BindRow {
        String name = "";
        String keyLabel = "";
        float keyPillW = 24f;
    }

    private final ModuleManager moduleManager;
    private final HudModule hudModule;
    private final BindRow[] livePool = new BindRow[MAX_ROWS];
    private final BindRow[] snapshotPool = new BindRow[MAX_ROWS];
    private final List<BindRow> liveRows = new ArrayList<>(MAX_ROWS);
    private final List<BindRow> snapshotRows = new ArrayList<>(MAX_ROWS);

    private float cachedLiveMaxW = 136f;
    private float cachedSnapshotMaxW = 136f;
    private long preparedFrameId = -1L;

    public HotkeysHud(ModuleManager moduleManager, HudModule hudModule) {
        super("hotkeys", "Активные бинды", 0.012f, 0.440f);
        setTitleEn("Active Keybinds");
        this.moduleManager = moduleManager;
        this.hudModule = hudModule;
        this.width = 138f;
        this.height = 42f;
        for (int i = 0; i < MAX_ROWS; i++) {
            livePool[i] = new BindRow();
            snapshotPool[i] = new BindRow();
        }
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

    private boolean isBoundActive(Module m) {
        if (m == moduleManager.clickGui || !m.isEnabled() || m.getKeybind() == null) return false;
        Integer key = m.getKeybind().getValue();
        // Mouse binds use negative codes (-100..-115), keyboard binds are positive; GLFW_KEY_UNKNOWN is -1
        return key != null && key != GLFW.GLFW_KEY_UNKNOWN && key != 0;
    }

    private void collectAndMeasure(long vg) {
        liveRows.clear();
        float maxW = 136f;
        int idx = 0;
        for (Module m : moduleManager.getModules()) {
            if (!isBoundActive(m)) continue;
            BindRow row = livePool[idx++];
            row.name = m.getName();
            row.keyLabel = m.getKeybind().getKeyLabel();
            row.keyPillW = Render2D.measureTextBold(vg, row.keyLabel, 8.2f) + 10f;
            float nameW = Render2D.measureText(vg, row.name, 9.2f);
            float rowW = 22f + nameW + row.keyPillW + 14f;
            if (rowW > maxW) maxW = rowW;
            liveRows.add(row);
            if (idx >= MAX_ROWS) break;
        }
        cachedLiveMaxW = Math.min(220f, maxW);

        if (!liveRows.isEmpty()) {
            snapshotRows.clear();
            for (int i = 0; i < liveRows.size(); i++) {
                BindRow src = liveRows.get(i);
                BindRow dst = snapshotPool[i];
                dst.name = src.name;
                dst.keyLabel = src.keyLabel;
                dst.keyPillW = src.keyPillW;
                snapshotRows.add(dst);
            }
            cachedSnapshotMaxW = cachedLiveMaxW;
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleHotkeys.asFloat();
        collectAndMeasure(engine.handle());
        if (!liveRows.isEmpty()) {
            this.width = cachedLiveMaxW;
            this.height = 25f + liveRows.size() * 19f;
        } else if (!snapshotRows.isEmpty() && enterAnim > 0.005f) {
            this.width = cachedSnapshotMaxW;
            this.height = 25f + snapshotRows.size() * 19f;
        } else {
            this.width = 136f;
            this.height = 38f;
        }
        preparedFrameId = AetherClientMain.getCurrentFrameId();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        long vg = engine.handle();
        long frameId = AetherClientMain.getCurrentFrameId();
        if (preparedFrameId != frameId) {
            collectAndMeasure(vg);
        }

        List<BindRow> drawRows = liveRows;
        if (drawRows.isEmpty()) {
            if (editMode) {
                this.width = 136f;
                this.height = 38f;
            } else if (!snapshotRows.isEmpty() && enterAnim > 0.002f) {
                drawRows = snapshotRows;
                this.width = cachedSnapshotMaxW;
                this.height = 25f + drawRows.size() * 19f;
                if (enterAnim <= 0.01f) {
                    snapshotRows.clear();
                }
            } else {
                snapshotRows.clear();
                return;
            }
        } else {
            this.width = cachedLiveMaxW;
            this.height = 25f + drawRows.size() * 19f;
        }

        Render2D.drawHudGlass(engine, x, y, width, height, 9f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        Render2D.drawTextBold(vg, I18n.tr("Бинды", "Keybinds"), x + 10f, y + 12f, 9.4f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        if (drawRows.isEmpty()) {
            Render2D.drawText(vg, I18n.tr("Нет активных биндов", "No active binds"),
                    x + 10f, y + 27f, 8.8f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            return;
        }

        float rowY = y + 28f;
        for (BindRow row : drawRows) {
            Render2D.drawCircle(vg, x + 11f, rowY, 2.2f, palette.primary);
            float kw = row.keyPillW;
            float kx = x + width - kw - 8f;
            Render2D.pushScissor(vg, x + 18f, rowY - 8f, Math.max(16f, kx - (x + 22f)), 16f);
            Render2D.drawText(vg, row.name, x + 18f, rowY, 9.2f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            Render2D.drawRoundedRect(vg, kx, rowY - 6.5f, kw, 13f, 3.5f, AetherPalette.withAlpha(palette.primary, 32));
            Render2D.drawRoundedOutline(vg, kx, rowY - 6.5f, kw, 13f, 3.5f, 0.75f, AetherPalette.withAlpha(palette.primary, 130));
            Render2D.drawTextBold(vg, row.keyLabel, kx + kw * 0.5f, rowY, 8.2f, palette.primary,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            rowY += 19f;
        }
    }
}
