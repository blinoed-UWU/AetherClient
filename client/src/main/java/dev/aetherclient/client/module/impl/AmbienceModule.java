package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class AmbienceModule extends Module {
    public final BooleanSetting customTime = addSetting(new BooleanSetting("custom_time", "Своё время суток", true).withEn("Custom Time"));
    public final ModeSetting timePreset = addSetting(
            new ModeSetting("time_preset", "Пресет времени", "Закат",
                    "День", "Полдень", "Золотой час", "Закат", "Ночь", "Полночь", "Кастом")
                    .<ModeSetting>withEn("Time Preset").visibleIf(customTime::isEnabled)
    );
    public final NumberSetting customHour = addSetting(
            new NumberSetting("custom_hour", "Тики времени (0-24k)", 12650.0, 0.0, 24000.0, 200.0)
                    .<NumberSetting>withEn("Custom Time Ticks").visibleIf(() -> customTime.isEnabled() && "Кастом".equals(timePreset.getValue()))
    );
    public final BooleanSetting customFog = addSetting(new BooleanSetting("custom_fog", "Атмосферная дымка", true).withEn("Atmospheric Mist"));
    public final ColorSetting fogColor = addSetting(
            new ColorSetting("fog_col", "Цвет дымки", 0xFF1E1B4B)
                    .<ColorSetting>withEn("Mist Color").visibleIf(customFog::isEnabled)
    );
    public final NumberSetting fogDistance = addSetting(
            new NumberSetting("fog_dist", "Плотность дымки", 1.0, 0.2, 3.0, 0.1)
                    .<NumberSetting>withEn("Mist Density").visibleIf(customFog::isEnabled)
    );
    public final BooleanSetting vignette = addSetting(new BooleanSetting("vignette", "Виньетка экрана", true).withEn("Screen Vignette"));
    public final NumberSetting vignetteAlpha = addSetting(
            new NumberSetting("vignette_alpha", "Сила виньетки", 0.32, 0.05, 0.85, 0.05)
                    .<NumberSetting>withEn("Vignette Strength").visibleIf(vignette::isEnabled)
    );
    public final ColorSetting vignetteColor = addSetting(
            new ColorSetting("vignette_col", "Цвет виньетки", 0xFF0A0A14)
                    .<ColorSetting>withEn("Vignette Color").visibleIf(vignette::isEnabled)
    );
    public final BooleanSetting customLightmap = addSetting(new BooleanSetting("custom_lightmap", "Тонировка освещения мира", true).withEn("World Lightmap Tint"));
    public final ModeSetting lightmapTone = addSetting(
            new ModeSetting("lightmap_tone", "Цветовой тон мира", "Холодный / Лунный",
                    "Холодный / Лунный", "Теплый / Закатный", "Киберпанк", "Сепия", "Черно-белый")
                    .<ModeSetting>withEn("Lightmap Tone").visibleIf(customLightmap::isEnabled)
    );

    public AmbienceModule() {
        super("ambience", "Атмосфера", "Настройка времени суток, атмосферной дымки, тонировки освещения и мягкой виньетки", Category.WORLD);
        setEn("Ambience", "Custom world time of day, atmospheric mist, world lightmap tone and screen vignette");
    }

    public long resolveOverrideTime(long originalTime) {
        if (!isEnabled() || !customTime.isEnabled()) {
            return originalTime;
        }
        return switch (timePreset.getValue()) {
            case "День" -> 1000L;
            case "Полдень" -> 6000L;
            case "Золотой час" -> 11500L;
            case "Закат" -> 12650L;
            case "Ночь" -> 15000L;
            case "Полночь" -> 18000L;
            case "Кастом" -> customHour.getValue().longValue();
            default -> 12650L;
        };
    }

    public int resolveLightmapTintArgb() {
        return switch (lightmapTone.getValue()) {
            case "Теплый / Закатный" -> 0xFFFF9B54;
            case "Киберпанк" -> 0xFFB5179E;
            case "Сепия" -> 0xFFC89B4B;
            case "Черно-белый" -> 0xFF94A3B8;
            default -> 0xFF60A5FA; // Холодный / Лунный
        };
    }
}
