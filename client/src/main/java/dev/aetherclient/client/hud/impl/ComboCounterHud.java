package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

/**
 * Displays active hit combo streak and last hit reach distance with a decaying timeout bar.
 * Automatically hides when combo resets to zero outside edit mode.
 */
public final class ComboCounterHud extends HudElement {
    private static final long COMBO_TIMEOUT_MS = 3000L;

    private final HudModule hudModule;
    private int comboCount = 0;
    private float lastReach = 0f;
    private long lastHitMs = 0L;
    private float hitPunch = 0f;

    public ComboCounterHud(HudModule hudModule) {
        super("combo_counter", "Комбо и дистанция", 0.500f, 0.690f);
        setTitleEn("Combo & Reach");
        this.hudModule = hudModule;
        this.width = 142f;
        this.height = 32f;
    }

    public void onAttackEntity(Entity target, PlayerEntity player) {
        if (!(target instanceof LivingEntity) || player == null) return;
        long now = System.currentTimeMillis();
        if (now - lastHitMs > COMBO_TIMEOUT_MS) {
            comboCount = 1;
        } else {
            comboCount++;
        }
        lastHitMs = now;
        hitPunch = 1f;
        lastReach = (float) player.getEyePos().distanceTo(
                new Vec3d(target.getX(), target.getY() + target.getHeight() * 0.5, target.getZ())
        );
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.comboCounter.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.comboCounter.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleComboCounter;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (System.currentTimeMillis() - lastHitMs > COMBO_TIMEOUT_MS) {
            comboCount = 0;
        }
        return comboCount > 0;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleComboCounter.asFloat();
        if (System.currentTimeMillis() - lastHitMs > COMBO_TIMEOUT_MS) {
            comboCount = 0;
        }
        this.width = 142f;
        this.height = 32f;
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        long now = System.currentTimeMillis();
        if (now - lastHitMs > COMBO_TIMEOUT_MS) {
            comboCount = 0;
        }
        if (comboCount == 0 && !editMode) return;

        hitPunch = Math.max(0f, hitPunch - dt * 6.5f);
        long vg = engine.handle();

        float punchScale = 1f + hitPunch * 0.06f;
        NanoVG.nvgSave(vg);
        if (punchScale > 1.001f) {
            float cx = x + width * 0.5f;
            float cy = y + height * 0.5f;
            NanoVG.nvgTranslate(vg, cx, cy);
            NanoVG.nvgScale(vg, punchScale, punchScale);
            NanoVG.nvgTranslate(vg, -cx, -cy);
        }

        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        int shownCombo = (editMode && comboCount == 0) ? 4 : comboCount;
        float shownReach = (editMode && comboCount == 0) ? 2.8f : lastReach;
        float remRatio = (editMode && comboCount == 0)
                ? 0.72f
                : Math.max(0f, Math.min(1f, 1f - (now - lastHitMs) / (float) COMBO_TIMEOUT_MS));

        String label = I18n.tr("Комбо ", "Combo ") + shownCombo + "x";
        String reachStr = String.format(Locale.ROOT, "%.1fm", shownReach);

        Render2D.drawTextBold(vg, label, x + 10f, y + 13.5f, 9.8f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, reachStr, x + width - 10f, y + 13.5f, 9.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        // Decaying combo timeout bar
        float barX = x + 10f;
        float barY = y + height - 6.5f;
        float barW = width - 20f;
        Render2D.drawRoundedRect(vg, barX, barY, barW, 2.2f, 1.1f, AetherPalette.withAlpha(palette.onSurface, 26));
        if (remRatio > 0.01f) {
            Render2D.drawRoundedGradient(vg, barX, barY, barW * remRatio, 2.2f, 1.1f, palette.primary, palette.tertiary, false);
        }

        NanoVG.nvgRestore(vg);
    }
}
