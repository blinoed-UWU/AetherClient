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
    public final BooleanSetting removeBlindness = addSetting(new BooleanSetting("blindness", "Убрать слепоту", true).withEn("Remove Blindness"));
    public final BooleanSetting removeDarkness = addSetting(new BooleanSetting("darkness", "Убрать тьму", true).withEn("Remove Darkness"));
    public final BooleanSetting removeNausea = addSetting(new BooleanSetting("nausea", "Убрать тошноту (рендер)", true).withEn("Hide Nausea Overlay"));
    public final BooleanSetting removeSlownessFov = addSetting(new BooleanSetting("slowness_fov", "Убрать сужение FOV", true).withEn("Fix Slowness FOV"));
    public final BooleanSetting removeBadOmen = addSetting(new BooleanSetting("bad_omen", "Скрыть иконку дурного знамения", false).withEn("Hide Bad Omen"));

    public AntiBlindModule() {
        super("antiblind", "Анти-тьма", "Убирает слепоту, эффект тьмы, искажения тошноты и сужение FOV при замедлении", Category.CLIENT);
        setEn("AntiBlind", "Removes blindness, darkness, nausea distortion, and slowness FOV shrink cleanly");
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
    }
}
