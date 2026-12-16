package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

public final class FullbrightModule extends Module {
    public final ModeSetting mode = addSetting(new ModeSetting("mode", "Способ", "Гамма", "Гамма", "Ночное зрение").withEn("Mode"));
    public final BooleanSetting autoToggle = addSetting(new BooleanSetting("auto_toggle", "Авто-включение", false).withEn("Auto Toggle"));
    public final ModeSetting autoCondition = addSetting(
            new ModeSetting("auto_cond", "Условие авто", "В темноте", "В темноте", "Ночью", "Под землей")
                    .<ModeSetting>withEn("Auto Condition").visibleIf(autoToggle::isEnabled)
    );
    public final NumberSetting lightThreshold = addSetting(
            new NumberSetting("light_threshold", "Порог света", 7.0, 0.0, 15.0, 1.0)
                    .<NumberSetting>withEn("Light Threshold").visibleIf(autoToggle::isEnabled)
    );
    public final NumberSetting gammaLevel = addSetting(
            new NumberSetting("gamma_level", "Уровень гаммы", 14.0, 2.0, 20.0, 1.0)
                    .<NumberSetting>withEn("Gamma Level").visibleIf(() -> "Гамма".equals(mode.getValue()))
    );

    private boolean appliedNightVision = false;
    private double savedGamma = -1.0;
    private int debounceTicks = 0;
    private boolean lastActiveState = true;

    public FullbrightModule() {
        super("fullbright", "Яркость", "Полное освещение пещер и ночи с авто-включением в темноте", Category.WORLD);
        setEn("Fullbright", "Full cave and night brightness with automatic darkness detection");
    }

    @Override
    protected void onDisable() {
        debounceTicks = 0;
        lastActiveState = true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.player != null && appliedNightVision) {
            StatusEffectInstance cur = mc.player.getStatusEffect(StatusEffects.NIGHT_VISION);
            if (cur != null && cur.getDuration() <= 425 && !cur.shouldShowIcon()) {
                mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            }
            appliedNightVision = false;
        }
        if (mc != null && mc.options != null && savedGamma >= 0.0) {
            double safe = Math.max(0.0, Math.min(1.0, savedGamma));
            mc.options.getGamma().setValue(safe);
            savedGamma = -1.0;
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;

        boolean active = true;
        if (autoToggle.isEnabled() && mc.world != null) {
            net.minecraft.util.math.BlockPos eyePos = net.minecraft.util.math.BlockPos.ofFloored(mc.player.getEyePos());
            net.minecraft.util.math.BlockPos feetPos = mc.player.getBlockPos();
            int light = Math.max(mc.world.getLightLevel(eyePos), mc.world.getLightLevel(feetPos));
            int thresh = (int) Math.round(lightThreshold.getValue());

            boolean conditionMet = switch (autoCondition.getValue()) {
                case "Ночью" -> !mc.world.isDay();
                case "Под землей" -> mc.player.getY() < 58 || light <= thresh;
                default -> lastActiveState ? (light <= thresh + 2) : (light <= thresh);
            };

            if (conditionMet) {
                debounceTicks = 0;
                lastActiveState = true;
            } else {
                debounceTicks++;
                if (debounceTicks > 20) {
                    lastActiveState = false;
                }
            }
            active = lastActiveState;
        }

        if (!active) {
            if (appliedNightVision) {
                StatusEffectInstance cur = mc.player.getStatusEffect(StatusEffects.NIGHT_VISION);
                if (cur != null && cur.getDuration() <= 425 && !cur.shouldShowIcon()) {
                    mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                }
                appliedNightVision = false;
            }
            if (mc.options != null && savedGamma >= 0.0) {
                mc.options.getGamma().setValue(Math.max(0.0, Math.min(1.0, savedGamma)));
                savedGamma = -1.0;
            }
            return;
        }

        if ("Ночное зрение".equals(mode.getValue())) {
            if (mc.options != null && savedGamma >= 0.0) {
                mc.options.getGamma().setValue(Math.max(0.0, Math.min(1.0, savedGamma)));
                savedGamma = -1.0;
            }
            StatusEffectInstance current = mc.player.getStatusEffect(StatusEffects.NIGHT_VISION);
            if (current == null || (appliedNightVision && current.getDuration() < 260)) {
                mc.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 420, 0, false, false, false));
                appliedNightVision = true;
            }
        } else {
            if (appliedNightVision) {
                StatusEffectInstance cur = mc.player.getStatusEffect(StatusEffects.NIGHT_VISION);
                if (cur != null && cur.getDuration() <= 425 && !cur.shouldShowIcon()) {
                    mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                }
                appliedNightVision = false;
            }
            if (mc.options != null) {
                if (savedGamma < 0.0) {
                    double curVal = mc.options.getGamma().getValue();
                    savedGamma = (curVal >= 0.0 && curVal <= 1.0) ? curVal : 1.0;
                }
                forceOptionGamma(mc.options.getGamma(), gammaLevel.asFloat());
            }
        }
    }

    @Override
    public String getDisplaySuffix() {
        return mode.getValue();
    }

    private static void forceOptionGamma(Object simpleOption, double target) {
        for (String name : new String[]{"field_37868", "value"}) {
            try {
                var field = simpleOption.getClass().getDeclaredField(name);
                field.setAccessible(true);
                field.set(simpleOption, target);
                return;
            } catch (Throwable ignored) {}
        }
    }
}
