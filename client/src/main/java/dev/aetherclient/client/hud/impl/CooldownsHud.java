package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CooldownsHud extends HudElement {
    private final HudModule hudModule;

    private record TrackedCooldown(Item item, String nameRu, String nameEn, int color) {}

    private static List<TrackedCooldown> tracked;

    private static List<TrackedCooldown> getTracked() {
        if (tracked == null) {
            tracked = List.of(
                    new TrackedCooldown(Items.ENDER_PEARL, "Жемчуг", "Pearl", 0xFF38BDF8),
                    new TrackedCooldown(Items.GOLDEN_APPLE, "Яблоко", "GApple", 0xFFFBBF24),
                    new TrackedCooldown(Items.ENCHANTED_GOLDEN_APPLE, "Чарка", "Ench GApple", 0xFFD946EF),
                    new TrackedCooldown(Items.CHORUS_FRUIT, "Хорус", "Chorus", 0xFFC084FC),
                    new TrackedCooldown(Items.WIND_CHARGE, "Ветер", "Wind Charge", 0xFFCBD5E1),
                    new TrackedCooldown(Items.SHIELD, "Щит", "Shield", 0xFF94A3B8),
                    new TrackedCooldown(Items.MACE, "Булава", "Mace", 0xFFF97316)
            );
        }
        return tracked;
    }

    private final List<ActiveCd> activeList = new ArrayList<>();

    private static final class ActiveCd {
        ItemStack stack;
        String label;
        float progress;
        int color;
    }

    public CooldownsHud(HudModule hudModule) {
        super("cooldowns", "Кулдауны предметов", 0.500f, 0.800f);
        setTitleEn("Item Cooldowns");
        this.hudModule = hudModule;
        this.width = 156f;
        this.height = 36f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.cooldowns.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.cooldowns.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleCooldowns;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (mc == null || mc.player == null) return false;
        var mgr = mc.player.getItemCooldownManager();
        for (TrackedCooldown t : getTracked()) {
            if (mgr.getCooldownProgress(t.item().getDefaultStack(), 0f) > 0.001f) {
                return true;
            }
        }
        return false;
    }

    private void collectCooldowns(MinecraftClient mc) {
        activeList.clear();
        if (mc != null && mc.player != null) {
            var itemCooldowns = mc.player.getItemCooldownManager();
            for (TrackedCooldown t : getTracked()) {
                ItemStack def = t.item().getDefaultStack();
                float cd = itemCooldowns.getCooldownProgress(def, 0f);
                if (cd > 0.001f) {
                    ActiveCd a = new ActiveCd();
                    a.stack = def;
                    a.label = I18n.tr(t.nameRu(), t.nameEn());
                    a.progress = cd;
                    a.color = t.color();
                    activeList.add(a);
                }
            }
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleCooldowns.asFloat();
        collectCooldowns(mc);
        long vg = engine.handle();
        if (activeList.isEmpty()) {
            this.width = 156f;
            this.height = 36f;
            return;
        }
        float totalW = 12f;
        for (ActiveCd cd : activeList) {
            float labelW = Math.max(Render2D.measureTextBold(vg, cd.label, 8.8f), 26f);
            totalW += 26f + labelW + 14f;
        }
        this.width = Math.max(96f, totalW);
        this.height = 36f;
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        collectCooldowns(mc);
        if (activeList.isEmpty() && !editMode) return;

        long vg = engine.handle();
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        if (activeList.isEmpty()) {
            Render2D.drawText(vg, I18n.tr("Кулдауны (пусто)", "Cooldowns (idle)"),
                    x + width * 0.5f, y + height * 0.5f, 9.4f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            return;
        }

        float curX = x + 10f;
        float centerY = y + height * 0.5f;
        for (ActiveCd cd : activeList) {
            float rad = 11.5f;
            float cx = curX + rad;
            float cy = centerY;

            Render2D.drawCircleOutline(vg, cx, cy, rad, 2.2f, AetherPalette.withAlpha(palette.onSurface, 26));
            float sweepRad = (float) (cd.progress * Math.PI * 2.0);
            if (sweepRad > 0.03f) {
                Render2D.drawArc(vg, cx, cy, rad, 2.3f, (float) (-Math.PI * 0.5), sweepRad, cd.color);
            }
            engine.textures().drawItemIcon(engine, mc, cd.stack, cx - 7f, cy - 7f, 14f, palette);

            float textX = cx + rad + 6f;
            Render2D.drawTextBold(vg, cd.label, textX, cy - 4.5f, 8.8f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            String pct = String.format(Locale.ROOT, "%.0f%%", cd.progress * 100f);
            Render2D.drawText(vg, pct, textX, cy + 5.5f, 8.0f, cd.color,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            float labelW = Math.max(Render2D.measureTextBold(vg, cd.label, 8.8f), 26f);
            curX += 26f + labelW + 14f;
        }
    }
}
