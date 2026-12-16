package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import org.lwjgl.nanovg.NanoVG;

/**
 * Displays the player's actual 3x9 main inventory (slots 9..35) with crisp real Minecraft item icons,
 * stack counts, and durability micro-bars.
 */
public final class InventoryHud extends HudElement {
    private static final int COLS = 9;
    private static final int ROWS = 3;
    private static final float SLOT = 19f;
    private static final float GAP = 2.5f;
    private static final float PAD = 7f;

    private final HudModule hudModule;

    public InventoryHud(HudModule hudModule) {
        super("inventory", "Инвентарь", 0.012f, 0.560f);
        setTitleEn("Inventory");
        this.hudModule = hudModule;
        this.width = PAD * 2f + COLS * SLOT + (COLS - 1) * GAP;
        this.height = PAD * 2f + ROWS * SLOT + (ROWS - 1) * GAP;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.inventory.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.inventory.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleInventory;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.width = PAD * 2f + COLS * SLOT + (COLS - 1) * GAP;
        this.height = PAD * 2f + ROWS * SLOT + (ROWS - 1) * GAP;
        this.elementScale = hudModule.scaleInventory.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        this.width = PAD * 2f + COLS * SLOT + (COLS - 1) * GAP;
        this.height = PAD * 2f + ROWS * SLOT + (ROWS - 1) * GAP;
        long vg = engine.handle();

        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        int cellBg = AetherPalette.withAlpha(palette.onSurface, palette.darkMode ? 16 : 18);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int slotIdx = 9 + row * COLS + col;
                float sx = x + PAD + col * (SLOT + GAP);
                float sy = y + PAD + row * (SLOT + GAP);
                Render2D.drawRoundedRect(vg, sx, sy, SLOT, SLOT, 4.5f, cellBg);

                ItemStack stack = mc.player != null ? mc.player.getInventory().getStack(slotIdx) : ItemStack.EMPTY;
                if (!stack.isEmpty()) {
                    float iconSz = 14f;
                    engine.textures().drawItemIcon(engine, mc, stack,
                            sx + (SLOT - iconSz) * 0.5f, sy + (SLOT - iconSz) * 0.5f, iconSz, palette);
                    if (stack.getCount() > 1) {
                        Render2D.drawTextBold(vg, Integer.toString(stack.getCount()),
                                sx + SLOT - 2f, sy + SLOT - 2.5f, 7.2f,
                                palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_BOTTOM);
                    }
                    if (stack.isDamageable() && stack.getMaxDamage() > 0 && stack.getDamage() > 0) {
                        float ratio = Math.max(0f, Math.min(1f, 1f - (float) stack.getDamage() / stack.getMaxDamage()));
                        int fillCol = ratio < 0.25f ? 0xFFEF4444 : (ratio < 0.55f ? 0xFFF59E0B : 0xFF34D399);
                        Render2D.drawRoundedRect(vg, sx + 2f, sy + SLOT - 3f, SLOT - 4f, 1.8f, 0.9f, 0x88000000);
                        Render2D.drawRoundedRect(vg, sx + 2f, sy + SLOT - 3f, (SLOT - 4f) * ratio, 1.8f, 0.9f, fillCol);
                    }
                }
            }
        }
    }
}
