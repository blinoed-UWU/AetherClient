package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class ColorFilterModule extends Module {
    public final ModeSetting mode = addSetting(
            new ModeSetting("mode", "Фильтр", "Тёплый",
                    "Тёплый", "Холодный", "Закат", "Киберпанк", "Сепия", "Кино", "Моно", "Кастом")
                    .withEn("Filter Preset")
    );
    public final ColorSetting customColor = addSetting(
            new ColorSetting("custom_color", "Свой оттенок", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Custom Tint").visibleIf(() -> "Кастом".equals(mode.getValue()))
    );
    public final NumberSetting intensity = addSetting(new NumberSetting("intensity", "Сила тона", 0.22, 0.02, 0.65, 0.02).withEn("Tint Strength"));
    public final NumberSetting vignetteStrength = addSetting(new NumberSetting("vignette", "Мягкая виньетка", 0.20, 0.0, 0.70, 0.05).withEn("Soft Vignette"));
    public final NumberSetting contrastOverlay = addSetting(new NumberSetting("contrast", "Глубина теней", 0.12, 0.0, 0.45, 0.03).withEn("Shadow Depth"));

    public ColorFilterModule() {
        super("color_filter", "Цветокоррекция", "Кинематографическая цветовая тонировка, глубина теней и мягкая виньетка", Category.WORLD);
        setEn("Color Filter", "Cinematic color grading presets, shadow depth, and soft vignette");
    }

    public int filterArgb() {
        return switch (mode.getValue()) {
            case "Холодный" -> 0xFF38BDF8;
            case "Закат" -> 0xFFFF6B35;
            case "Киберпанк" -> 0xFFEC4899;
            case "Сепия" -> 0xFFC89B4B;
            case "Кино" -> 0xFF1E3A5F;
            case "Моно" -> 0xFF9AA0B0;
            case "Кастом" -> customColor.getValue();
            default -> 0xFFFF9E5A;
        };
    }

    @Override
    public String getDisplaySuffix() {
        return mode.getValue();
    }
}
