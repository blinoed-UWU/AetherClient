package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Zero-flicker client-side time override powered by World.getTimeOfDay bytecode hook.
 */
public final class TimeChangerModule extends Module {
    public final ModeSetting preset = addSetting(
            new ModeSetting("preset", "Пресет", "Кастом", "Кастом", "День", "Полдень", "Закат", "Ночь", "Полночь").withEn("Preset")
    );
    public final BooleanSetting customTime = addSetting(new BooleanSetting("custom_time", "Своё время", true).withEn("Custom Time"));
    public final NumberSetting timeOfDay = addSetting(
            new NumberSetting("time_of_day", "Время суток", 12650.0, 0.0, 24000.0, 100.0)
                    .<NumberSetting>withEn("Time of Day").visibleIf(() -> customTime.isEnabled() && "Кастом".equals(preset.getValue()))
    );
    public final NumberSetting timeSpeed = addSetting(
            new NumberSetting("time_speed", "Скорость времени", 0.0, 0.0, 10.0, 0.5)
                    .<NumberSetting>withEn("Time Speed").visibleIf(() -> customTime.isEnabled() && "Кастом".equals(preset.getValue()))
    );
    public final BooleanSetting skyboxTint = addSetting(new BooleanSetting("sky_tint", "Тонировка неба", false).withEn("Skybox Tint"));
    public final ColorSetting topColor = addSetting(
            new ColorSetting("top_color", "Верхний цвет", 0xFF4A3BFF).<ColorSetting>withEn("Top Color").visibleIf(skyboxTint::isEnabled)
    );
    public final ColorSetting bottomColor = addSetting(
            new ColorSetting("bottom_color", "Нижний цвет", 0xFF0B0B2B).<ColorSetting>withEn("Bottom Color").visibleIf(skyboxTint::isEnabled)
    );
    public final NumberSetting tintOpacity = addSetting(
            new NumberSetting("tint_opacity", "Плотность тона", 0.35, 0.05, 0.85, 0.05).<NumberSetting>withEn("Tint Opacity").visibleIf(skyboxTint::isEnabled)
    );

    private long accumulatedTime = -1L;

    public TimeChangerModule() {
        super("time_changer", "Время суток", "Плавная клиентская смена времени суток без мерцания и тонировка неба", Category.WORLD);
        setEn("Time Changer", "Zero-flicker client-side time of day presets and skybox tint");
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || !customTime.isEnabled()) return;
        if ("Кастом".equals(preset.getValue())) {
            if (accumulatedTime < 0L) {
                accumulatedTime = timeOfDay.getValue().longValue();
            }
            if (timeSpeed.getValue() > 0.01) {
                accumulatedTime = (accumulatedTime + Math.round(timeSpeed.getValue() * 20.0)) % 24000L;
            } else {
                accumulatedTime = timeOfDay.getValue().longValue();
            }
        }
    }

    public long resolveOverrideTime(long originalTime) {
        if (!isEnabled() || !customTime.isEnabled()) {
            return originalTime;
        }
        return switch (preset.getValue()) {
            case "День" -> 1000L;
            case "Полдень" -> 6000L;
            case "Закат" -> 12500L;
            case "Ночь" -> 14000L;
            case "Полночь" -> 18000L;
            default -> accumulatedTime >= 0L ? accumulatedTime : timeOfDay.getValue().longValue();
        };
    }

    @Override
    protected void onDisable() {
        accumulatedTime = -1L;
    }

    @Override
    public String getDisplaySuffix() {
        return customTime.isEnabled() ? formatTime(resolveOverrideTime(timeOfDay.getValue().longValue())) : "";
    }

    private static String formatTime(double ticks) {
        long t = ((long) ticks) % 24000L;
        long hours = ((t / 1000L) + 6L) % 24L;
        long minutes = (t % 1000L) * 60L / 1000L;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", hours, minutes);
    }
}
