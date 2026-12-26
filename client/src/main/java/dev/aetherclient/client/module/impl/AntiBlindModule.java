package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffects;

/**
 * Relieves visual screen-darkening and FOV distortion effects cleanly without
 * removing gameplay-affecting server status effects (Slowness/Mining Fatigue).
 */
public final class AntiBlindModule extends Module {
    public final BooleanSetting removeBlindness = addSetting(
            new BooleanSetting("blindness", "Убрать слепоту", true)
                    .<BooleanSetting>withEn("Remove Blindness")
                    .<BooleanSetting>withGroup("Затемнение", "Darkening")
    );
    public final BooleanSetting removeDarkness = addSetting(
            new BooleanSetting("darkness", "Убрать тьму", true)
                    .<BooleanSetting>withEn("Remove Darkness")
                    .<BooleanSetting>withGroup("Затемнение", "Darkening")
    );
    public final BooleanSetting removeNausea = addSetting(
            new BooleanSetting("nausea", "Убрать тошноту (рендер)", true)
                    .<BooleanSetting>withEn("Hide Nausea Overlay")
                    .<BooleanSetting>withGroup("Искажения", "Distortion")
                    .<BooleanSetting>withDesc("Скрывает эффект вращения экрана от тошноты через чистый рендер-хук", "Suppresses nausea swirl overlay cleanly via render hook")
    );
    public final BooleanSetting removeSlownessFov = addSetting(
            new BooleanSetting("slowness_fov", "Убрать сужение FOV", true)
                    .<BooleanSetting>withEn("Fix Slowness FOV")
                    .<BooleanSetting>withGroup("Искажения", "Distortion")
                    .<BooleanSetting>withDesc("Не даёт эффекту замедления сужать угол обзора камеры", "Prevents Slowness status effect from shrinking your camera FOV")
    );
    public final BooleanSetting removeBadOmen = addSetting(
            new BooleanSetting("bad_omen", "Скрыть иконку дурного знамения", false)
                    .<BooleanSetting>withEn("Hide Bad Omen")
                    .<BooleanSetting>withGroup("Иконки", "Icons")
    );

    public AntiBlindModule() {
        super("antiblind", "Анти-тьма", "Убирает слепоту, эффект тьмы, искажения тошноты и сужение FOV при замедлении", Category.CLIENT);
        setEn("AntiBlind", "Removes blindness, darkness, nausea distortion, and slowness FOV shrink cleanly");
    }

    public float adjustSlownessFov(MinecraftClient mc, float multiplier) {
        if (!isEnabled() || !removeSlownessFov.isEnabled() || mc == null || mc.player == null) {
            return multiplier;
        }
        if (multiplier < 1.0f && mc.player.hasStatusEffect(StatusEffects.SLOWNESS)) {
            return 1.0f;
        }
        return multiplier;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;
        if (removeBlindness.isEnabled() && mc.player.hasStatusEffect(StatusEffects.BLINDNESS)) {
            mc.player.removeStatusEffect(StatusEffects.BLINDNESS);
        }
        if (removeDarkness.isEnabled() && mc.player.hasStatusEffect(StatusEffects.DARKNESS)) {
            mc.player.removeStatusEffect(StatusEffects.DARKNESS);
        }
        if (removeNausea.isEnabled() && mc.player.hasStatusEffect(StatusEffects.NAUSEA)) {
            mc.player.removeStatusEffect(StatusEffects.NAUSEA);
        }
        if (removeBadOmen.isEnabled() && mc.player.hasStatusEffect(StatusEffects.BAD_OMEN)) {
            mc.player.removeStatusEffect(StatusEffects.BAD_OMEN);
        }
    }
}
