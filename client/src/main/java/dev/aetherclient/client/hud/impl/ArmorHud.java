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

public final class ArmorHud extends HudElement {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND,
            EquipmentSlot.OFFHAND
    };
    private static final String[] SLOT_NAMES = {"Шлем", "Грудь", "Поножи", "Ботинки", "Рука", "Левая"};
    private static final String[] SLOT_NAMES_EN = {"Helmet", "Chest", "Legs", "Boots", "Main", "Offhand"};

    private final HudModule hudModule;

    public ArmorHud(HudModule hudModule) {
        super("armor", "Броня и руки", 0.660f, 0.905f);
        setTitleEn("Armor & Hands");
        this.hudModule = hudModule;
        this.width = 144f;
        this.height = 36f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.armor.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.armor.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleArmor;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        return countEquipped(mc) > 0;
    }

    private static int countEquipped(MinecraftClient mc) {
        int count = 0;
        if (mc != null && mc.player != null) {
            for (EquipmentSlot slot : SLOTS) {
                if (!mc.player.getEquippedStack(slot).isEmpty()) count++;
            }
        }
        return count;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleArmor.asFloat();
        int count = countEquipped(mc);
        int visible = count > 0 ? count : 4;
        String style = hudModule.armorStyle.getValue();
        if ("Горизонтальный".equals(style) || "Компактный".equals(style)) {
            float tileW = "Компактный".equals(style) ? 28f : 36f;
            this.width = 12f + visible * tileW + Math.max(0, visible - 1) * 4f;
            this.height = "Компактный".equals(style) ? 34f : 42f;
        } else { // "Подробный Pro"
            this.width = 156f;
            this.height = 12f + visible * 21f;
        }
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        int count = countEquipped(mc);
        boolean sample = editMode && count == 0;
        int visible = sample ? 4 : count;
        if (visible == 0) return;

        long vg = engine.handle();
        String style = hudModule.armorStyle.getValue();

        if ("Горизонтальный".equals(style) || "Компактный".equals(style)) {
            boolean compact = "Компактный".equals(style);
            float tileW = compact ? 28f : 36f;
            this.width = 12f + visible * tileW + Math.max(0, visible - 1) * 4f;
            this.height = compact ? 34f : 42f;

            Render2D.drawHudGlass(engine, x, y, width, height, 9f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

            float curX = x + 6f;
            if (sample) {
                for (int i = 0; i < 4; i++) {
                    drawTile(engine, mc, palette, ItemStack.EMPTY, curX, y + 5f, tileW, height - 10f,
                            0.85f - i * 0.16f, (85 - i * 16) + "%", compact);
                    curX += tileW + 4f;
                }
                return;
            }
            for (EquipmentSlot slot : SLOTS) {
                ItemStack st = mc.player.getEquippedStack(slot);
                if (st.isEmpty()) continue;
                float ratio = 1f;
                String label;
                if (st.isDamageable() && st.getMaxDamage() > 0) {
                    int rem = Math.max(0, st.getMaxDamage() - st.getDamage());
                    ratio = Math.max(0f, Math.min(1f, rem / (float) st.getMaxDamage()));
                    label = Math.round(ratio * 100f) + "%";
                } else {
                    label = st.getCount() > 1 ? String.valueOf(st.getCount()) : "";
                }
                drawTile(engine, mc, palette, st, curX, y + 5f, tileW, height - 10f, ratio, label, compact);
                curX += tileW + 4f;
            }
            return;
        }

        // "Подробный Pro" vertical rows with icons + durability + hits
        float rowH = 21f;
        this.width = 156f;
        this.height = 12f + visible * rowH;
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        float cy = y + 7f;
        if (sample) {
            for (int i = 0; i < 4; i++) {
                drawDetailedRow(engine, mc, palette, ItemStack.EMPTY, x + 8f, cy, width - 16f,
                        I18n.tr(SLOT_NAMES[i], SLOT_NAMES_EN[i]), 0.85f - i * 0.15f, (85 - i * 15) + "%");
                cy += rowH;
            }
            return;
        }

        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = mc.player.getEquippedStack(SLOTS[i]);
            if (stack.isEmpty()) continue;
            float ratio = 1f;
            String statText;
            if (stack.isDamageable() && stack.getMaxDamage() > 0) {
                int rem = Math.max(0, stack.getMaxDamage() - stack.getDamage());
                ratio = Math.max(0f, Math.min(1f, rem / (float) stack.getMaxDamage()));
                statText = Math.round(ratio * 100f) + "% · " + rem;
            } else {
                statText = stack.getCount() + I18n.tr(" шт", "x");
            }
            drawDetailedRow(engine, mc, palette, stack, x + 8f, cy, width - 16f,
                    I18n.tr(SLOT_NAMES[i], SLOT_NAMES_EN[i]), ratio, statText);
            cy += rowH;
        }
    }

    private void drawTile(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette, ItemStack st,
            float tx, float ty, float tw, float th, float ratio, String label, boolean compact
    ) {
        long vg = engine.handle();
        Render2D.drawRoundedRect(vg, tx, ty, tw, th, 6f, AetherPalette.withAlpha(palette.onSurface, 14));
        float iconSz = 16f;
        float ix = tx + (tw - iconSz) * 0.5f;
        float iy = ty + (compact ? 2f : 3f);
        if (!st.isEmpty()) {
            engine.textures().drawItemIcon(engine, mc, st, ix, iy, iconSz, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SHIELD, tx + tw * 0.5f, iy + 8f, 12f, palette.primary);
        }
        int barCol = ratio < 0.25f ? 0xFFEF4444 : (ratio < 0.55f ? 0xFFF59E0B : palette.primary);
        if (!compact && !label.isEmpty()) {
            Render2D.drawTextBold(vg, label, tx + tw * 0.5f, ty + th - 9f, 7.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        }
        float bw = tw - 6f;
        Render2D.drawRoundedRect(vg, tx + 3f, ty + th - 3.5f, bw, 2.2f, 1.1f, AetherPalette.withAlpha(palette.onSurface, 28));
        Render2D.drawRoundedRect(vg, tx + 3f, ty + th - 3.5f, Math.max(2f, bw * ratio), 2.2f, 1.1f, barCol);
    }

    private void drawDetailedRow(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette, ItemStack st,
            float rx, float ry, float rw, String label, float ratio, String stat
    ) {
        long vg = engine.handle();
        if (!st.isEmpty()) {
            engine.textures().drawItemIcon(engine, mc, st, rx, ry + 2f, 15f, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SHIELD, rx + 7.5f, ry + 9.5f, 12f, palette.primary);
        }
        float tx = rx + 20f;
        float tw = rw - 20f;
        Render2D.drawText(vg, label, tx, ry + 6.5f, 9.2f, palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawText(vg, stat, rx + rw, ry + 6.5f, 8.8f, palette.onSurfaceVariant, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        float barY = ry + 14f;
        Render2D.drawRoundedRect(vg, tx, barY, tw, 2.6f, 1.3f, AetherPalette.withAlpha(palette.onSurface, 28));
        int fillColor = ratio < 0.25f ? 0xFFEF4444 : (ratio < 0.55f ? 0xFFF59E0B : palette.primary);
        Render2D.drawRoundedRect(vg, tx, barY, Math.max(2.6f, tw * ratio), 2.6f, 1.3f, fillColor);
    }
}
