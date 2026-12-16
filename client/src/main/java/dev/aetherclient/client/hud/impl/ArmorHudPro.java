package dev.aetherclient.client.hud.impl;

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

public final class ArmorHudPro extends HudElement {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] NAMES_RU = {"Шлем", "Грудь", "Поножи", "Ботинки"};
    private static final String[] NAMES_EN = {"Helmet", "Chest", "Legs", "Boots"};

    private final HudModule hudModule;

    public ArmorHudPro(HudModule hudModule) {
        super("armorpro", "Броня Pro", 0.988f, 0.860f);
        setTitleEn("Armor Pro");
        this.hudModule = hudModule;
        this.width = 162f;
        this.height = 96f;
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
        return equippedCount(mc) > 0;
    }

    private static int equippedCount(MinecraftClient mc) {
        int c = 0;
        if (mc != null && mc.player != null) {
            for (EquipmentSlot slot : SLOTS) {
                if (!mc.player.getEquippedStack(slot).isEmpty()) c++;
            }
        }
        return c;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        int rows = Math.max(1, equippedCount(mc));
        this.width = 162f;
        this.height = 12f + rows * 21f;
        this.elementScale = hudModule.scaleArmorPro.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        int count = equippedCount(mc);
        int rows = (editMode && count == 0) ? 4 : count;
        if (rows == 0) return;

        this.width = 162f;
        this.height = 12f + rows * 21f;

        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        float cy = y + 7f;
        if (editMode && count == 0) {
            for (int i = 0; i < 4; i++) {
                drawRow(engine, mc, palette, ItemStack.EMPTY, x + 8f, cy, width - 16f,
                        I18n.tr(NAMES_RU[i], NAMES_EN[i]), 0.82f - i * 0.14f, 245 - i * 40);
                cy += 21f;
            }
            return;
        }

        if (mc.player == null) return;
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = mc.player.getEquippedStack(SLOTS[i]);
            if (stack.isEmpty()) continue;
            float ratio = 1f;
            int hits = -1;
            if (stack.isDamageable() && stack.getMaxDamage() > 0) {
                int rem = Math.max(0, stack.getMaxDamage() - stack.getDamage());
                ratio = (float) rem / stack.getMaxDamage();
                hits = rem;
            }
            drawRow(engine, mc, palette, stack, x + 8f, cy, width - 16f,
                    I18n.tr(NAMES_RU[i], NAMES_EN[i]), ratio, hits);
            cy += 21f;
        }
    }

    private void drawRow(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette, ItemStack stack,
            float rx, float ry, float rw, String label, float ratio, int hits
    ) {
        long vg = engine.handle();
        if (!stack.isEmpty()) {
            engine.textures().drawItemIcon(engine, mc, stack, rx, ry + 2f, 15f, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SHIELD, rx + 7.5f, ry + 9.5f, 12f, palette.primary);
        }
        float tx = rx + 20f;
        float tw = rw - 20f;
        Render2D.drawText(vg, label, tx, ry + 6.5f, 9.2f, palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        String right = hits >= 0
                ? Math.round(ratio * 100f) + "%  ·  " + hits
                : "100%";
        Render2D.drawText(vg, right, rx + rw, ry + 6.5f, 8.8f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        float barY = ry + 14f;
        Render2D.drawRoundedRect(vg, tx, barY, tw, 2.8f, 1.4f, AetherPalette.withAlpha(palette.onSurface, 28));
        int fillCol = ratio < 0.25f ? 0xFFEF4444 : (ratio < 0.55f ? 0xFFF59E0B : palette.primary);
        Render2D.drawRoundedRect(vg, tx, barY, Math.max(2.8f, tw * ratio), 2.8f, 1.4f, fillCol);
    }
}
