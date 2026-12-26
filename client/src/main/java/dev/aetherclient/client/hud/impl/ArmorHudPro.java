package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated Pro Armor HUD card showing exact durability percentages, remaining hits,
 * compact enchantment abbreviations ({@code P4 U3 M}), low-durability (<20%) pulse,
 * matched 4-row edit-mode sizing, and smooth cached snapshot fade-out.
 */
public final class ArmorHudPro extends HudElement {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] NAMES_RU = {"Шлем", "Грудь", "Поножи", "Ботинки"};
    private static final String[] NAMES_EN = {"Helmet", "Chest", "Legs", "Boots"};
    private static final String[] SAMPLE_ENCH = {"P4 U3 M", "P4 U3 M", "P4 Sw3", "P4 FF4"};

    private static final class ProRow {
        int slotIdx;
        ItemStack stack;
        float ratio = 1f;
        int hits = -1;
        String enchants = "";
        boolean lowDur = false;
    }

    private final HudModule hudModule;
    private final ProRow[] livePool = new ProRow[SLOTS.length];
    private final ProRow[] snapshotPool = new ProRow[SLOTS.length];
    private final List<ProRow> liveRows = new ArrayList<>(SLOTS.length);
    private final List<ProRow> snapshotRows = new ArrayList<>(SLOTS.length);

    private float lowPulsePhase = 0f;
    private long preparedFrameId = -1L;

    public ArmorHudPro(HudModule hudModule) {
        super("armorpro", "Броня Pro", 0.988f, 0.860f);
        setTitleEn("Armor Pro");
        this.hudModule = hudModule;
        this.width = 176f;
        this.height = 96f;
        for (int i = 0; i < SLOTS.length; i++) {
            livePool[i] = new ProRow();
            snapshotPool[i] = new ProRow();
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.armorPro.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.armorPro.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleArmorPro;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (mc != null && mc.player != null) {
            for (EquipmentSlot slot : SLOTS) {
                if (!mc.player.getEquippedStack(slot).isEmpty()) return true;
            }
        }
        return false;
    }

    private void collectRows(MinecraftClient mc) {
        liveRows.clear();
        if (mc != null && mc.player != null) {
            int idx = 0;
            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack stack = mc.player.getEquippedStack(SLOTS[i]);
                if (stack.isEmpty()) continue;
                ProRow r = livePool[idx++];
                r.slotIdx = i;
                r.stack = stack;
                r.enchants = ArmorHud.formatCompactEnchantments(stack);
                if (stack.isDamageable() && stack.getMaxDamage() > 0) {
                    int rem = Math.max(0, stack.getMaxDamage() - stack.getDamage());
                    r.ratio = Math.max(0f, Math.min(1f, (float) rem / stack.getMaxDamage()));
                    r.hits = rem;
                    r.lowDur = r.ratio < 0.20f;
                } else {
                    r.ratio = 1f;
                    r.hits = -1;
                    r.lowDur = false;
                }
                liveRows.add(r);
            }
        }
        if (!liveRows.isEmpty()) {
            snapshotRows.clear();
            for (int i = 0; i < liveRows.size(); i++) {
                ProRow src = liveRows.get(i);
                ProRow dst = snapshotPool[i];
                dst.slotIdx = src.slotIdx;
                dst.stack = src.stack;
                dst.ratio = src.ratio;
                dst.hits = src.hits;
                dst.enchants = src.enchants;
                dst.lowDur = src.lowDur;
                snapshotRows.add(dst);
            }
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleArmorPro.asFloat();
        collectRows(mc);
        int rows;
        if (!liveRows.isEmpty()) {
            rows = liveRows.size();
        } else if (!snapshotRows.isEmpty() && enterAnim > 0.005f) {
            rows = snapshotRows.size();
        } else {
            // Exact match with editMode's 4 sample rows (eliminates height jump/clipping)
            rows = 4;
        }
        this.width = 176f;
        this.height = 12f + rows * 21f;
        preparedFrameId = AetherClientMain.getCurrentFrameId();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        lowPulsePhase += dt * 6.5f;
        long frameId = AetherClientMain.getCurrentFrameId();
        if (preparedFrameId != frameId) {
            collectRows(mc);
        }

        List<ProRow> drawRows = liveRows;
        boolean sample = false;
        if (drawRows.isEmpty()) {
            if (editMode) {
                sample = true;
            } else if (!snapshotRows.isEmpty() && enterAnim > 0.002f) {
                drawRows = snapshotRows;
                if (enterAnim <= 0.01f) {
                    snapshotRows.clear();
                }
            } else {
                snapshotRows.clear();
                return;
            }
        }

        int rowCount = sample ? 4 : drawRows.size();
        this.width = 176f;
        this.height = 12f + rowCount * 21f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(lowPulsePhase);

        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        float cy = y + 6f;
        if (sample) {
            for (int i = 0; i < 4; i++) {
                float r = 0.82f - i * 0.22f;
                drawRow(engine, mc, palette, null, x + 8f, cy, width - 16f,
                        I18n.tr(NAMES_RU[i], NAMES_EN[i]), SAMPLE_ENCH[i], r, 245 - i * 65, r < 0.20f, pulse);
                cy += 21f;
            }
            return;
        }

        for (ProRow row : drawRows) {
            drawRow(engine, mc, palette, row.stack, x + 8f, cy, width - 16f,
                    I18n.tr(NAMES_RU[row.slotIdx], NAMES_EN[row.slotIdx]),
                    row.enchants, row.ratio, row.hits, row.lowDur, pulse);
            cy += 21f;
        }
    }

    private void drawRow(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette, ItemStack stack,
            float rx, float ry, float rw, String label, String enchants,
            float ratio, int hits, boolean lowDur, float pulse
    ) {
        long vg = engine.handle();
        if (lowDur) {
            Render2D.drawRoundedRect(vg, rx - 3f, ry, rw + 6f, 19.5f, 5f,
                    AetherPalette.withAlpha(0xFFEF4444, Math.round(15f + 24f * pulse)));
        }
        if (stack != null && !stack.isEmpty()) {
            engine.textures().drawItemIcon(engine, mc, stack, rx, ry + 2f, 15f, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SHIELD, rx + 7.5f, ry + 9.5f, 12f, palette.primary);
        }
        float tx = rx + 20f;
        float tw = rw - 20f;
        Render2D.drawText(vg, label, tx, ry + 6.5f, 9.0f, palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        String right = hits >= 0
                ? Math.round(ratio * 100f) + "% · " + hits
                : "100%";

        if (!enchants.isEmpty()) {
            float lblW = Render2D.measureText(vg, label, 9.0f);
            float rightW = Render2D.measureText(vg, right, 8.6f);
            float avail = Math.max(0f, tw - lblW - rightW - 10f);
            if (avail > 14f) {
                Render2D.pushScissor(vg, tx + lblW + 5f, ry, avail, 13f);
                Render2D.drawTextBold(vg, enchants, tx + lblW + 5f, ry + 6.5f, 7.6f, palette.tertiary,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);
            }
        }

        int fillCol = lowDur
                ? AetherPalette.lerpArgb(0xFFEF4444, 0xFFFCA5A5, pulse)
                : (ratio < 0.25f ? 0xFFEF4444 : (ratio < 0.55f ? 0xFFF59E0B : palette.primary));
        Render2D.drawText(vg, right, rx + rw, ry + 6.5f, 8.6f,
                lowDur ? fillCol : palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        float barY = ry + 14.2f;
        Render2D.drawRoundedRect(vg, tx, barY, tw, 2.8f, 1.4f, AetherPalette.withAlpha(palette.onSurface, 28));
        Render2D.drawRoundedRect(vg, tx, barY, Math.max(2.8f, tw * ratio), 2.8f, 1.4f, fillCol);
    }
}
