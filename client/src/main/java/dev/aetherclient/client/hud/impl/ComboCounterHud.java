package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

/**
 * Displays active hit combo streak and last hit reach distance in Liquid Glass style.
 */
public final class ComboCounterHud extends HudElement {
    private final HudModule hudModule;
    private int comboCount = 0;
    private float lastReach = 0f;
    private long lastHitMs = 0L;

    public ComboCounterHud(HudModule hudModule) {
        super("combo_counter", "Комбо и дистанция", 0.015f, 0.34f);
        setTitleEn("Combo & Reach");
        this.hudModule = hudModule;
        this.width = 136f;
        this.height = 30f;
    }

    public void onAttackEntity(Entity target, PlayerEntity player) {
        if (!(target instanceof LivingEntity) || player == null) return;
        long now = System.currentTimeMillis();
        if (now - lastHitMs > 3000L) {
            comboCount = 1;
        } else {
            comboCount++;
        }
        lastHitMs = now;
        lastReach = (float) player.getEyePos().distanceTo(
                new net.minecraft.util.math.Vec3d(target.getX(), target.getY() + target.getHeight() * 0.5, target.getZ())
        );
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.comboCounter.isEnabled();
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleComboCounter.asFloat();
        if (System.currentTimeMillis() - lastHitMs > 3000L) {
            comboCount = 0;
        }
        this.width = 138f;
        this.height = 30f;
    }

    @Override
    public void render(MinecraftClient mc, NanoVgEngine engine, AetherPalette palette, float x, float y, float screenW, float screenH, boolean editMode, float dt) {
        long vg = engine.handle();
        Render2D.drawLiquidGlassPanel(engine, x, y, width, height, 9f, screenW, screenH, palette,
                hudModule.glassOpacity.asFloat(), -999f, -999f, 0f);

        int shownCombo = (editMode && comboCount == 0) ? 4 : comboCount;
        float shownReach = (editMode && comboCount == 0) ? 2.8f : lastReach;
        String label = I18n.tr("Комбо ", "Combo ") + shownCombo + "x";
        String reachStr = String.format(Locale.ROOT, "%.1fm", shownReach);

        Render2D.drawTextBold(vg, label, x + 10f, y + height * 0.5f, 9.8f,
                shownCombo > 0 ? palette.primary : palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, reachStr, x + width - 10f, y + height * 0.5f, 9.5f,
                palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }
}
