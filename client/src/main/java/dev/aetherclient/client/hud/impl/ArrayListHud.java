package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

/**
 * Animated active-module list using frame-deduplicated toggle transitions, primitive zero-allocation
 * sorting, lightweight HUD glass, and optional hiding of system/HUD modules.
 */
public final class ArrayListHud extends HudElement {
    private final ModuleManager moduleManager;
    private final HudModule hudModule;

    private final List<Module> scratchItems = new ArrayList<>();
    private final List<Module> sortedScratch = new ArrayList<>();
    private float[] scratchWidths = new float[32];
    private float[] scratchNameWidths = new float[32];
    private int[] orderScratch = new int[32];

    public ArrayListHud(ModuleManager moduleManager, HudModule hudModule) {
        super("arraylist", "Список модулей", 0.988f, 0.018f);
        setTitleEn("Module List");
        this.moduleManager = moduleManager;
        this.hudModule = hudModule;
        this.width = 140f;
        this.height = 80f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.arrayList.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.arrayList.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleArrayList;
    }

    private boolean isListed(Module m) {
        if (m == moduleManager.clickGui || m == moduleManager.hud) return false;
        if (hudModule.hideSystemModules.isEnabled()) {
            Category c = m.getCategory();
            if (c == Category.CLIENT || c == Category.HUD) return false;
        }
        return true;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        long vg = engine.handle();
        float maxW = 0f;
        float totalH = 0f;
        float rowH = 19f;
        float rowGap = 2.5f;
        int count = 0;
        for (Module m : moduleManager.getModules()) {
            if (!isListed(m)) continue;
            if (m.isEnabled() || m.toggleAnim > 0.02f) {
                maxW = Math.max(maxW, measureModuleWidth(vg, m));
                float anim = m.toggleAnim > 0.02f ? m.toggleAnim : (m.isEnabled() ? 1f : 0f);
                totalH += (rowH + rowGap) * anim;
                count++;
            }
        }
        if (count == 0) {
            this.width = 114f;
            this.height = 24f;
        } else {
            this.width = Math.max(84f, maxW);
            this.height = Math.max(20f, totalH - rowGap);
        }
        this.elementScale = hudModule.scaleArrayList.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        long vg = engine.handle();
        long frameId = AetherClientMain.getCurrentFrameId();
        List<Module> items = this.scratchItems;
        items.clear();
        for (Module m : moduleManager.getModules()) {
            if (!isListed(m)) continue;
            m.stepToggleAnim(frameId, dt, 14f);
            if (m.toggleAnim > 0.02f || (editMode && items.size() < 2)) {
                items.add(m);
            }
        }

        if (items.isEmpty()) {
            this.width = 114f;
            this.height = 24f;
            return;
        }

        int n = items.size();
        if (scratchWidths.length < n) {
            int cap = Math.max(32, n * 2);
            scratchWidths = new float[cap];
            scratchNameWidths = new float[cap];
            orderScratch = new int[cap];
        }
        for (int i = 0; i < n; i++) {
            Module m = items.get(i);
            orderScratch[i] = i;
            float nameW = Render2D.measureTextBold(vg, m.getName(), 10.2f);
            scratchNameWidths[i] = nameW;
            String suffix = m.getDisplaySuffix();
            float totalW = nameW + 18f;
            if (!suffix.isEmpty()) {
                totalW += 5f + Render2D.measureText(vg, suffix, 9.4f);
            }
            scratchWidths[i] = totalW;
        }
        // Primitive insertion sort descending by width (zero allocations)
        for (int i = 1; i < n; i++) {
            int keyIdx = orderScratch[i];
            float keyW = scratchWidths[keyIdx];
            int j = i - 1;
            while (j >= 0 && scratchWidths[orderScratch[j]] < keyW) {
                orderScratch[j + 1] = orderScratch[j];
                j--;
            }
            orderScratch[j + 1] = keyIdx;
        }
        List<Module> sorted = this.sortedScratch;
        sorted.clear();
        for (int i = 0; i < n; i++) {
            sorted.add(items.get(orderScratch[i]));
        }

        float maxW = 0f;
        float totalH = 0f;
        float rowH = 19f;
        float rowGap = 2.5f;
        for (int i = 0; i < n; i++) {
            float w = scratchWidths[orderScratch[i]];
            if (w > maxW) maxW = w;
            float anim = editMode ? Math.max(0.75f, sorted.get(i).toggleAnim) : sorted.get(i).toggleAnim;
            totalH += (rowH + rowGap) * anim;
        }
        this.width = Math.max(84f, maxW);
        this.height = Math.max(20f, totalH - rowGap);

        boolean alignRight = getNormX() >= 0.5f;
        float curY = y;

        for (int i = 0; i < n; i++) {
            int origIdx = orderScratch[i];
            Module m = sorted.get(i);
            float anim = editMode ? Math.max(0.75f, m.toggleAnim) : m.toggleAnim;
            float w = scratchWidths[origIdx];
            float nameW = scratchNameWidths[origIdx];
            float rowX = alignRight ? (x + width - w) : x;
            float slideOffset = alignRight ? (1f - anim) * 14f : -(1f - anim) * 14f;

            NanoVG.nvgSave(vg);
            NanoVG.nvgGlobalAlpha(vg, Math.max(0f, Math.min(1f, anim)));
            Render2D.drawHudGlass(engine, rowX + slideOffset, curY, w, rowH, 6f, screenW, screenH, palette,
                    hudModule.glassOpacity.asFloat());

            float accentX = alignRight ? (rowX + slideOffset + w - 2.4f) : (rowX + slideOffset);
            Render2D.drawRoundedRect(vg, accentX, curY + 3.5f, 2.4f, rowH - 7f, 1.2f, palette.primary);

            String suffix = m.getDisplaySuffix();
            float textX = rowX + slideOffset + (alignRight ? 7.5f : 9f);
            Render2D.drawTextBold(vg, m.getName(), textX, curY + rowH * 0.5f + 0.5f, 10.2f,
                    palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            if (!suffix.isEmpty()) {
                Render2D.drawText(vg, suffix, textX + nameW + 5f, curY + rowH * 0.5f + 0.5f, 9.4f,
                        palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            }
            NanoVG.nvgRestore(vg);

            curY += (rowH + rowGap) * anim;
        }
    }

    private float measureModuleWidth(long vg, Module m) {
        String suffix = m.getDisplaySuffix();
        float w = Render2D.measureTextBold(vg, m.getName(), 10.2f) + 18f;
        if (!suffix.isEmpty()) {
            w += 5f + Render2D.measureText(vg, suffix, 9.4f);
        }
        return w;
    }
}
