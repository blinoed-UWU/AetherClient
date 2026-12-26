package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

/**
 * PvP consumables counter tracking total inventory quantities (main 36 slots + offhand) of
 * 1.21 essentials with real {@code McTextureBridge} icons, curated presets, 3 layouts,
 * optional zero-hiding, and a pulsing red low-stock indicator.
 */
public final class ItemCounterHud extends HudElement {
    private static final int IDX_TOTEM = 0;
    private static final int IDX_GAPPLE = 1;
    private static final int IDX_EGAPPLE = 2;
    private static final int IDX_PEARL = 3;
    private static final int IDX_WIND = 4;
    private static final int IDX_ARROW = 5;
    private static final int IDX_XP = 6;
    private static final int IDX_COBWEB = 7;
    private static final int IDX_CRYSTAL = 8;
    private static final int TOTAL_KINDS = 9;

    private static final int[] PRESET_MACE = {
            IDX_TOTEM, IDX_WIND, IDX_PEARL, IDX_GAPPLE, IDX_EGAPPLE, IDX_COBWEB, IDX_XP
    };
    private static final int[] PRESET_CRYSTAL = {
            IDX_TOTEM, IDX_CRYSTAL, IDX_PEARL, IDX_GAPPLE, IDX_EGAPPLE, IDX_XP, IDX_COBWEB
    };
    private static final int[] PRESET_SMP = {
            IDX_TOTEM, IDX_GAPPLE, IDX_EGAPPLE, IDX_PEARL, IDX_WIND, IDX_ARROW, IDX_XP, IDX_COBWEB, IDX_CRYSTAL
    };

    private static final String[] LABELS_RU = {
            "Тотемы", "Яблоки", "Чарки", "Жемчуг", "Ветер", "Стрелы", "Опыт", "Паутина", "Кристаллы"
    };
    private static final String[] LABELS_EN = {
            "Totems", "GApples", "EGApples", "Pearls", "Wind", "Arrows", "XP", "Webs", "Crystals"
    };
    private static final int[] SAMPLE_COUNTS = {3, 24, 2, 16, 32, 64, 48, 12, 64};

    private static final class VisibleSlot {
        int kindIdx;
        ItemStack iconStack;
        int count;
    }

    private final HudModule hudModule;
    private final int[] counts = new int[TOTAL_KINDS];
    private ItemStack[] iconStacks;
    private final List<VisibleSlot> visibleSlots = new ArrayList<>(TOTAL_KINDS);
    private final List<VisibleSlot> cachedSnapshot = new ArrayList<>(TOTAL_KINDS);
    private final VisibleSlot[] slotPool = new VisibleSlot[TOTAL_KINDS];
    private final VisibleSlot[] snapshotPool = new VisibleSlot[TOTAL_KINDS];

    private float lowPulsePhase = 0f;
    private long preparedFrameCheck = -1L;

    public ItemCounterHud(HudModule hudModule) {
        super("item_counter", "Счётчик ресурсов", 0.988f, 0.360f);
        setTitleEn("Item Counter");
        this.hudModule = hudModule;
        this.width = 164f;
        this.height = 38f;
        for (int i = 0; i < TOTAL_KINDS; i++) {
            slotPool[i] = new VisibleSlot();
            snapshotPool[i] = new VisibleSlot();
        }
    }

    private ItemStack getIconStack(MinecraftClient mc, int kindIdx) {
        if (mc == null) {
            return null;
        }
        if (iconStacks == null) {
            iconStacks = new ItemStack[]{
                    Items.TOTEM_OF_UNDYING.getDefaultStack(),
                    Items.GOLDEN_APPLE.getDefaultStack(),
                    Items.ENCHANTED_GOLDEN_APPLE.getDefaultStack(),
                    Items.ENDER_PEARL.getDefaultStack(),
                    Items.WIND_CHARGE.getDefaultStack(),
                    Items.ARROW.getDefaultStack(),
                    Items.EXPERIENCE_BOTTLE.getDefaultStack(),
                    Items.COBWEB.getDefaultStack(),
                    Items.END_CRYSTAL.getDefaultStack()
            };
        }
        return iconStacks[kindIdx];
    }

    private int[] activePresetIndices() {
        String preset = hudModule.itemCounterPreset.getValue();
        if ("Crystal".equals(preset)) {
            return PRESET_CRYSTAL;
        }
        if ("SMP".equals(preset)) {
            return PRESET_SMP;
        }
        return PRESET_MACE;
    }

    private void scanInventoryCounts(MinecraftClient mc) {
        for (int i = 0; i < TOTAL_KINDS; i++) {
            counts[i] = 0;
        }
        if (mc == null || mc.player == null) {
            return;
        }
        PlayerInventory inv = mc.player.getInventory();
        // Main 36 inventory slots (0..35) + explicit offhand stack (avoids double-counting armor/offhand)
        for (int slot = 0; slot < 36; slot++) {
            accumulateStack(inv.getStack(slot));
        }
        accumulateStack(mc.player.getOffHandStack());
    }

    private void accumulateStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        Item item = stack.getItem();
        int c = stack.getCount();
        if (item == Items.TOTEM_OF_UNDYING) counts[IDX_TOTEM] += c;
        else if (item == Items.GOLDEN_APPLE) counts[IDX_GAPPLE] += c;
        else if (item == Items.ENCHANTED_GOLDEN_APPLE) counts[IDX_EGAPPLE] += c;
        else if (item == Items.ENDER_PEARL) counts[IDX_PEARL] += c;
        else if (item == Items.WIND_CHARGE) counts[IDX_WIND] += c;
        else if (item == Items.ARROW || item == Items.TIPPED_ARROW || item == Items.SPECTRAL_ARROW) counts[IDX_ARROW] += c;
        else if (item == Items.EXPERIENCE_BOTTLE) counts[IDX_XP] += c;
        else if (item == Items.COBWEB) counts[IDX_COBWEB] += c;
        else if (item == Items.END_CRYSTAL) counts[IDX_CRYSTAL] += c;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.showItemCounter.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.showItemCounter.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleItemCounter;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (!hudModule.itemCounterHideZero.isEnabled()) {
            return true;
        }
        scanInventoryCounts(mc);
        for (int idx : activePresetIndices()) {
            if (counts[idx] > 0) {
                return true;
            }
        }
        return false;
    }

    private void collectVisible(MinecraftClient mc, boolean allowSample) {
        scanInventoryCounts(mc);
        visibleSlots.clear();
        boolean hideZero = hudModule.itemCounterHideZero.isEnabled();
        int[] preset = activePresetIndices();
        int poolIdx = 0;
        for (int kind : preset) {
            int c = counts[kind];
            if (hideZero && c <= 0) continue;
            VisibleSlot s = slotPool[poolIdx++];
            s.kindIdx = kind;
            s.iconStack = getIconStack(mc, kind);
            s.count = c;
            visibleSlots.add(s);
        }
        if (!visibleSlots.isEmpty()) {
            cachedSnapshot.clear();
            for (int i = 0; i < visibleSlots.size(); i++) {
                VisibleSlot src = visibleSlots.get(i);
                VisibleSlot dst = snapshotPool[i];
                dst.kindIdx = src.kindIdx;
                dst.iconStack = src.iconStack;
                dst.count = src.count;
                cachedSnapshot.add(dst);
            }
        } else if (allowSample) {
            int limit = Math.min(4, preset.length);
            for (int i = 0; i < limit; i++) {
                int kind = preset[i];
                VisibleSlot s = slotPool[i];
                s.kindIdx = kind;
                s.iconStack = getIconStack(mc, kind);
                s.count = SAMPLE_COUNTS[kind];
                visibleSlots.add(s);
            }
        }
    }

    private void applyDimensionsForCount(int n) {
        int safeN = Math.max(1, n);
        String layout = hudModule.itemCounterLayout.getValue();
        if ("Вертикально".equals(layout)) {
            this.width = 122f;
            this.height = 10f + safeN * 20f;
        } else if ("Сетка".equals(layout)) {
            int cols = Math.min(3, safeN);
            int rows = (safeN + cols - 1) / cols;
            this.width = 10f + cols * 34f + Math.max(0, cols - 1) * 4f;
            this.height = 10f + rows * 32f + Math.max(0, rows - 1) * 4f;
        } else { // "Горизонтально"
            this.width = 10f + safeN * 32f + Math.max(0, safeN - 1) * 4f;
            this.height = 38f;
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleItemCounter.asFloat();
        collectVisible(mc, false);
        int count;
        if (!visibleSlots.isEmpty()) {
            count = visibleSlots.size();
        } else if (!cachedSnapshot.isEmpty() && enterAnim > 0.005f) {
            count = cachedSnapshot.size();
        } else {
            count = Math.min(4, activePresetIndices().length);
        }
        applyDimensionsForCount(count);
        preparedFrameCheck = dev.aetherclient.client.AetherClientMain.getCurrentFrameId();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        lowPulsePhase += dt * 7.0f;
        long frameId = dev.aetherclient.client.AetherClientMain.getCurrentFrameId();
        if (preparedFrameCheck != frameId) {
            collectVisible(mc, editMode);
        } else if (visibleSlots.isEmpty() && editMode) {
            collectVisible(mc, true);
        }

        List<VisibleSlot> drawList = visibleSlots;
        if (drawList.isEmpty()) {
            if (!editMode && !cachedSnapshot.isEmpty() && enterAnim > 0.002f) {
                drawList = cachedSnapshot;
                if (enterAnim <= 0.01f) {
                    cachedSnapshot.clear();
                }
            } else {
                cachedSnapshot.clear();
                return;
            }
        }

        applyDimensionsForCount(drawList.size());
        long vg = engine.handle();
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        int lowThresh = Math.max(1, (int) Math.round(hudModule.itemCounterLowThreshold.getValue()));
        float pulse = 0.5f + 0.5f * (float) Math.sin(lowPulsePhase);
        String layout = hudModule.itemCounterLayout.getValue();

        if ("Вертикально".equals(layout)) {
            float cy = y + 5f;
            for (VisibleSlot slot : drawList) {
                drawVerticalRow(engine, mc, palette, slot, x + 6f, cy, width - 12f, 18f, lowThresh, pulse);
                cy += 20f;
            }
        } else if ("Сетка".equals(layout)) {
            int cols = Math.min(3, drawList.size());
            for (int i = 0; i < drawList.size(); i++) {
                int col = i % cols;
                int row = i / cols;
                float tx = x + 5f + col * 38f;
                float ty = y + 5f + row * 36f;
                drawTile(engine, mc, palette, drawList.get(i), tx, ty, 34f, 32f, lowThresh, pulse);
            }
        } else {
            float tx = x + 5f;
            for (VisibleSlot slot : drawList) {
                drawTile(engine, mc, palette, slot, tx, y + 5f, 32f, 28f, lowThresh, pulse);
                tx += 36f;
            }
        }
    }

    private void drawTile(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette,
            VisibleSlot slot, float tx, float ty, float tw, float th, int lowThresh, float pulse
    ) {
        long vg = engine.handle();
        boolean isLow = slot.count <= lowThresh;
        int bgCol = isLow
                ? AetherPalette.withAlpha(0xFFEF4444, Math.round(18f + 26f * pulse))
                : AetherPalette.withAlpha(palette.onSurface, 14);
        Render2D.drawRoundedRect(vg, tx, ty, tw, th, 6f, bgCol);
        if (isLow) {
            Render2D.drawRoundedOutline(vg, tx + 0.4f, ty + 0.4f, tw - 0.8f, th - 0.8f, 5.6f, 0.85f,
                    AetherPalette.withAlpha(0xFFEF4444, Math.round(85f + 115f * pulse)));
        }

        float iconSz = 15f;
        if (slot.iconStack != null) {
            engine.textures().drawItemIcon(engine, mc, slot.iconStack,
                    tx + (tw - iconSz) * 0.5f, ty + 2.5f, iconSz, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SPARKLES, tx + tw * 0.5f, ty + 10f, 11f, palette.primary);
        }

        int countCol = isLow
                ? AetherPalette.lerpArgb(0xFFEF4444, 0xFFFFB4AB, pulse)
                : palette.onSurface;
        Render2D.drawTextBold(vg, Integer.toString(slot.count), tx + tw * 0.5f, ty + th - 5.2f, 8.2f,
                countCol, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
    }

    private void drawVerticalRow(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette,
            VisibleSlot slot, float rx, float ry, float rw, float rh, int lowThresh, float pulse
    ) {
        long vg = engine.handle();
        boolean isLow = slot.count <= lowThresh;
        if (isLow) {
            Render2D.drawRoundedRect(vg, rx, ry, rw, rh, 5f,
                    AetherPalette.withAlpha(0xFFEF4444, Math.round(16f + 24f * pulse)));
            Render2D.drawRoundedOutline(vg, rx + 0.4f, ry + 0.4f, rw - 0.8f, rh - 0.8f, 4.6f, 0.8f,
                    AetherPalette.withAlpha(0xFFEF4444, Math.round(80f + 100f * pulse)));
        }
        if (slot.iconStack != null) {
            engine.textures().drawItemIcon(engine, mc, slot.iconStack, rx + 3f, ry + (rh - 14f) * 0.5f, 14f, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SPARKLES, rx + 10f, ry + rh * 0.5f, 10f, palette.primary);
        }
        String name = I18n.tr(LABELS_RU[slot.kindIdx], LABELS_EN[slot.kindIdx]);
        Render2D.drawText(vg, name, rx + 21f, ry + rh * 0.5f + 0.3f, 8.8f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        int countCol = isLow
                ? AetherPalette.lerpArgb(0xFFEF4444, 0xFFFFB4AB, pulse)
                : palette.primary;
        Render2D.drawTextBold(vg, Integer.toString(slot.count), rx + rw - 4f, ry + rh * 0.5f + 0.3f, 9.0f,
                countCol, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }
}
