package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Liquid Glass bossbar replacement for Minecraft boss bars with smooth HP easing,
 * theme-synced palettes, percentage display, and configurable stacking limit.
 */
public final class CustomBossbarModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль полосы", "Liquid Glass",
                    "Liquid Glass", "Минимал", "Компактная капсула")
                    .withEnOptions("Liquid Glass", "Minimal Bar", "Compact Pill")
                    .<ModeSetting>withEn("Bar Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
                    .<ModeSetting>withDesc("Визуальное оформление панели босса", "Visual layout of the boss bar panel")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Градиент", "Радуга", "Стекло")
                    .withEnOptions("Theme", "Static", "Gradient", "Rainbow", "Glass")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ColorSetting accentColor = addSetting(
            new ColorSetting("accent_color", "Акцентный цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Accent Color")
                    .<ColorSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting blur = addSetting(
            new BooleanSetting("blur", "Размытие фона", true)
                    .<BooleanSetting>withEn("Blur Background")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Плотность стекла", 0.70, 0.25, 0.95, 0.02)
                    .<NumberSetting>withEn("Glass Opacity")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб", 1.0, 0.6, 1.6, 0.05)
                    .<NumberSetting>withEn("Scale")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final NumberSetting offsetY = addSetting(
            new NumberSetting("offset_y", "Смещение по Y", 12.0, 0.0, 120.0, 2.0)
                    .<NumberSetting>withEn("Vertical Offset")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final NumberSetting maxBars = addSetting(
            new NumberSetting("max_bars", "Макс. полос", 3.0, 1.0, 5.0, 1.0)
                    .<NumberSetting>withEn("Max Bars")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final BooleanSetting smoothHp = addSetting(
            new BooleanSetting("smooth_hp", "Плавное HP", true)
                    .<BooleanSetting>withEn("Smooth HP Easing")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
                    .<BooleanSetting>withDesc("Плавно анимирует изменение здоровья босса", "Smoothly interpolates boss health changes")
    );
    public final BooleanSetting showPercent = addSetting(
            new BooleanSetting("show_percent", "Процент HP", true)
                    .<BooleanSetting>withEn("Show Percentage")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );

    public CustomBossbarModule() {
        super("custom_bossbar", "Кастомный боссбар", "Стеклянная замена ванильной полосы босса с плавным HP и палитрами", Category.HUD);
        setEn("Custom Bossbar", "Liquid Glass boss bar replacement with smooth HP easing and custom palettes");
    }

    @Override
    public String getDisplaySuffix() {
        return style.getDisplayValue();
    }
}
