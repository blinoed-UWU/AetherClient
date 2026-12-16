package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

public final class PotionsHud extends HudElement {
    private static final class PotionRow {
        RegistryEntry<StatusEffect> effect;
        String name;
        String time;
        int color;
        boolean low;
    }

    private final HudModule hudModule;
    private final List<PotionRow> rows = new ArrayList<>();
    private float pulsePhase = 0f;

    public PotionsHud(HudModule hudModule) {
        super("potions", "Эффекты зелий", 0.988f, 0.520f);
        setTitleEn("Potions");
        this.hudModule = hudModule;
        this.width = 154f;
        this.height = 54f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.potions.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.potions.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scalePotions;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        return mc != null && mc.player != null && !mc.player.getStatusEffects().isEmpty();
    }

    private void collectRows(MinecraftClient mc, boolean editMode) {
        rows.clear();
        if (mc != null && mc.player != null) {
            for (StatusEffectInstance inst : mc.player.getStatusEffects()) {
                PotionRow r = new PotionRow();
                r.effect = inst.getEffectType();
                String name = r.effect.value().getName().getString();
                if (inst.getAmplifier() > 0) {
                    name = name + " " + (inst.getAmplifier() + 1);
                }
                r.name = name;
                int dur = inst.getDuration();
                if (dur < 0 || dur >= 20 * 3600) {
                    r.time = "∞";
                    r.low = false;
                } else {
                    int sec = Math.max(0, dur / 20);
                    r.time = String.format("%d:%02d", sec / 60, sec % 60);
                    r.low = sec <= 10;
                }
                r.color = 0xFF000000 | (r.effect.value().getColor() & 0xFFFFFF);
                rows.add(r);
                if (rows.size() >= 7) break;
            }
        }
        if (rows.isEmpty() && editMode) {
            PotionRow r1 = new PotionRow();
            r1.name = I18n.tr("Скорость 2", "Speed 2");
            r1.time = "1:24";
            r1.color = 0xFF38BDF8;
            rows.add(r1);
            PotionRow r2 = new PotionRow();
            r2.name = I18n.tr("Сила 1", "Strength");
            r2.time = "0:48";
            r2.color = 0xFFF43F5E;
            rows.add(r2);
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scalePotions.asFloat();
        collectRows(mc, true);
        long vg = engine.handle();
        float maxW = 126f;
        for (PotionRow row : rows) {
            float rw = 26f + Render2D.measureTextBold(vg, row.name, 9.6f) + Render2D.measureTextBold(vg, row.time, 9.2f) + 18f;
            if (rw > maxW) maxW = rw;
        }
        this.width = Math.min(210f, maxW);
        this.height = Math.max(26f, 12f + rows.size() * 19f);
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        pulsePhase += dt * 7.5f;
        collectRows(mc, editMode);
        if (rows.isEmpty()) return;

        long vg = engine.handle();
        float maxW = 126f;
        for (PotionRow row : rows) {
            float rw = 26f + Render2D.measureTextBold(vg, row.name, 9.6f) + Render2D.measureTextBold(vg, row.time, 9.2f) + 18f;
            if (rw > maxW) maxW = rw;
        }
        this.width = Math.min(210f, maxW);
        this.height = 12f + rows.size() * 19f;

        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        float cy = y + 15.5f;
        for (PotionRow row : rows) {
            if (row.effect != null) {
                engine.textures().drawStatusEffectIcon(engine, mc, row.effect, x + 7f, cy - 7f, 14f);
            } else {
                Render2D.drawCircle(vg, x + 14f, cy, 4f, row.color);
            }
            Render2D.drawTextBold(vg, row.name, x + 26f, cy, 9.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            int timeCol = row.color;
            if (row.low) {
                float p = 0.5f + 0.5f * (float) Math.sin(pulsePhase);
                timeCol = AetherPalette.lerpArgb(0xFFEF4444, 0xFFFFB4AB, p);
            }
            Render2D.drawTextBold(vg, row.time, x + width - 9f, cy, 9.2f, timeCol,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            cy += 19f;
        }
    }
}
