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
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

/**
 * Displays active hit combo streak and true eye-to-hitbox surface reach with a decaying timeout bar.
 * Gates genuine hits against click spam, resets when the local player takes damage, and preserves
 * the last snapshot while {@link #enterAnim} smoothly fades out.
 */
public final class ComboCounterHud extends HudElement {
    private static final long COMBO_TIMEOUT_MS = 3000L;
    private static final long MIN_HIT_INTERVAL_MS = 180L;
    private static final double MAX_VALID_REACH = 6.5;

    private final HudModule hudModule;
    private int comboCount = 0;
    private double lastReach = 0.0;
    private long lastHitMs = 0L;
    private int lastTargetId = -1;
    private int prevLocalHurtTime = 0;
    private Object lastWorld;
    private float hitPunch = 0f;

    // Fade-out display snapshot so enterAnim eases out cleanly instead of snapping off
    private int snapshotCombo = 0;
    private double snapshotReach = 0.0;
    private float snapshotRemRatio = 0f;

    public ComboCounterHud(HudModule hudModule) {
        super("combo_counter", "Комбо и дистанция", 0.500f, 0.690f);
        setTitleEn("Combo & Reach");
        this.hudModule = hudModule;
        this.width = 148f;
        this.height = 32f;
    }

    public void onAttackEntity(Entity target, PlayerEntity player) {
        if (!(target instanceof LivingEntity living) || player == null || !living.isAlive()) return;
        double reach = computeBoxSurfaceReach(player, living);
        if (!Double.isFinite(reach) || reach > MAX_VALID_REACH) return;

        long now = System.currentTimeMillis();
        // Gate LMB click spam: enforce min interval, entity i-frame window, and attack cooldown progress
        if (lastHitMs > 0L && (now - lastHitMs) < MIN_HIT_INTERVAL_MS) return;
        if (living.getId() == lastTargetId && living.hurtTime > 4) return;
        if (lastHitMs > 0L && (now - lastHitMs) < 350L && player.getAttackCooldownProgress(0.5f) < 0.20f) return;

        if (now - lastHitMs > COMBO_TIMEOUT_MS || living.getId() != lastTargetId) {
            if (now - lastHitMs > COMBO_TIMEOUT_MS) {
                comboCount = 1;
            } else {
                comboCount++;
            }
        } else {
            comboCount++;
        }
        lastTargetId = living.getId();
        lastHitMs = now;
        lastReach = reach;
        hitPunch = 1f;

        snapshotCombo = comboCount;
        snapshotReach = lastReach;
        snapshotRemRatio = 1f;
    }

    private static double computeBoxSurfaceReach(PlayerEntity player, LivingEntity target) {
        Vec3d eye = player.getEyePos();
        Box box = target.getBoundingBox();
        double cx = Math.max(box.minX, Math.min(eye.x, box.maxX));
        double cy = Math.max(box.minY, Math.min(eye.y, box.maxY));
        double cz = Math.max(box.minZ, Math.min(eye.z, box.maxZ));
        double dx = eye.x - cx;
        double dy = eye.y - cy;
        double dz = eye.z - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public void onLocalPlayerDamaged() {
        if (comboCount > 0) {
            snapshotCombo = comboCount;
            snapshotReach = lastReach;
            snapshotRemRatio = 0f;
        }
        comboCount = 0;
        lastHitMs = 0L;
        lastTargetId = -1;
    }

    public int getComboCount() {
        expireIfTimedOut(System.currentTimeMillis());
        return comboCount;
    }

    public double getLastReach() {
        return lastReach;
    }

    private void expireIfTimedOut(long now) {
        if (comboCount > 0 && (now - lastHitMs) > COMBO_TIMEOUT_MS) {
            snapshotCombo = comboCount;
            snapshotReach = lastReach;
            snapshotRemRatio = 0f;
            comboCount = 0;
            lastTargetId = -1;
        }
    }

    private void checkLocalDamage(MinecraftClient mc) {
        if (mc == null || mc.player == null) {
            prevLocalHurtTime = 0;
            return;
        }
        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            prevLocalHurtTime = mc.player.hurtTime;
            comboCount = 0;
            lastHitMs = 0L;
            lastTargetId = -1;
            snapshotCombo = 0;
            return;
        }
        int ht = mc.player.hurtTime;
        if (ht > prevLocalHurtTime && ht > 0) {
            onLocalPlayerDamaged();
        }
        prevLocalHurtTime = ht;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        checkLocalDamage(mc);
        expireIfTimedOut(System.currentTimeMillis());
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
        checkLocalDamage(mc);
        expireIfTimedOut(System.currentTimeMillis());
        return comboCount > 0;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleComboCounter.asFloat();
        expireIfTimedOut(System.currentTimeMillis());
        this.width = 148f;
        this.height = 32f;
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        checkLocalDamage(mc);
        long now = System.currentTimeMillis();
        expireIfTimedOut(now);

        boolean usingSnapshot = false;
        int shownCombo;
        double shownReach;
        float remRatio;

        if (comboCount > 0) {
            shownCombo = comboCount;
            shownReach = lastReach;
            remRatio = Math.max(0f, Math.min(1f, 1f - (now - lastHitMs) / (float) COMBO_TIMEOUT_MS));
            snapshotCombo = shownCombo;
            snapshotReach = shownReach;
            snapshotRemRatio = remRatio;
        } else if (editMode) {
            shownCombo = 4;
            shownReach = 2.84;
            remRatio = 0.72f;
        } else if (snapshotCombo > 0 && enterAnim > 0.002f) {
            usingSnapshot = true;
            shownCombo = snapshotCombo;
            shownReach = snapshotReach;
            remRatio = snapshotRemRatio;
        } else {
            snapshotCombo = 0;
            return;
        }

        if (usingSnapshot && enterAnim <= 0.01f) {
            snapshotCombo = 0;
        }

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

        String label = I18n.tr("Комбо ", "Combo ") + shownCombo + "x";
        String reachStr = String.format(Locale.ROOT, "%.2f%s", shownReach, I18n.tr("м", "m"));

        Render2D.drawTextBold(vg, label, x + 10f, y + 13.5f, 9.8f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, reachStr, x + width - 10f, y + 13.5f, 9.2f, palette.onSurface,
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
