package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffects;

/**
 * Granular control over dynamic FOV multipliers (sprint, speed potion, slowness, bow, flying)
 * via clean AbstractClientPlayerEntity.getFovMultiplier hook without modifying status effects.
 */
public final class DynamicFovModule extends Module {
    public final BooleanSetting lockFov = addSetting(new BooleanSetting("lock_fov", "Зафиксировать FOV (1.0x)", false).withEn("Lock Static FOV"));
    public final NumberSetting sprintBoost = addSetting(
            new NumberSetting("sprint_boost", "Множитель при спринте", 0.5, 0.0, 1.5, 0.1)
                    .<NumberSetting>withEn("Sprint FOV Factor").visibleIf(() -> !lockFov.isEnabled())
    );
    public final NumberSetting speedPotionFactor = addSetting(
            new NumberSetting("speed_factor", "Множитель зелья скорости", 0.5, 0.0, 1.5, 0.1)
                    .<NumberSetting>withEn("Speed Potion Factor").visibleIf(() -> !lockFov.isEnabled())
    );
    public final BooleanSetting ignoreSlowness = addSetting(new BooleanSetting("ignore_slowness", "Игнорировать замедление", true).withEn("Ignore Slowness FOV"));
    public final BooleanSetting bowZoom = addSetting(new BooleanSetting("bow_zoom", "Сохранять зум лука", true).withEn("Keep Bow Zoom"));
    public final NumberSetting flyingBoost = addSetting(
            new NumberSetting("fly_boost", "Множитель при полёте", 0.5, 0.0, 1.5, 0.1)
                    .<NumberSetting>withEn("Flying FOV Factor").visibleIf(() -> !lockFov.isEnabled())
    );

    public DynamicFovModule() {
        super("dynamic_fov", "Динамический FOV", "Точный контроль изменения угла обзора при спринте, зельях скорости/замедления и луке", Category.WORLD);
        setEn("Dynamic FOV", "Fine-grained control over sprint, speed, slowness, bow, and flight FOV scaling");
    }

    public float computeMultiplier(MinecraftClient mc, float originalMultiplier) {
        if (!isEnabled() || mc == null || mc.player == null) {
            return originalMultiplier;
        }
        boolean drawingBow = mc.player.isUsingItem()
                && mc.player.getActiveItem() != null
                && mc.player.getActiveItem().getItem().getTranslationKey().contains("bow");
        if (drawingBow && bowZoom.isEnabled()) {
            return originalMultiplier;
        }
        if (lockFov.isEnabled()) {
            return 1.0f;
        }
        if (ignoreSlowness.isEnabled() && originalMultiplier < 1.0f && mc.player.hasStatusEffect(StatusEffects.SLOWNESS)) {
            return 1.0f;
        }
        float delta = originalMultiplier - 1.0f;
        if (delta > 0f) {
            float factor = 1.0f;
            if (mc.player.getAbilities().flying) {
                factor *= flyingBoost.asFloat();
            } else if (mc.player.hasStatusEffect(StatusEffects.SPEED)) {
                factor *= speedPotionFactor.asFloat();
            } else if (mc.player.isSprinting()) {
                factor *= sprintBoost.asFloat();
            }
            return 1.0f + delta * factor;
        }
        return originalMultiplier;
    }
}
