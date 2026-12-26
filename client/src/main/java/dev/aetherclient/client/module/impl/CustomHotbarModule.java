package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Liquid Glass hotbar overlay with smoothly sliding active-slot indicator,
 * cooldown overlays, attack indicator, and held-item title display.
 */
public final class CustomHotbarModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль хотбара", "Liquid Glass",
                    "Liquid Glass", "Минимал", "Неон")
                    .withEnOptions("Liquid Glass", "Minimal", "Neon")
                    .<ModeSetting>withEn("Hotbar Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ModeSetting highlightStyle = addSetting(
            new ModeSetting("highlight_style", "Выделение слота", "Капсула",
                    "Капсула", "Подчёркивание", "Рамка", "Свечение")
                    .withEnOptions("Pill", "Underline", "Frame", "Glow")
                    .<ModeSetting>withEn("Slot Highlight")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Радуга", "Градиент")
                    .withEnOptions("Theme", "Static", "Rainbow", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ColorSetting accentColor = addSetting(
            new ColorSetting("accent", "Акцентный цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Accent Color")
                    .<ColorSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Прозрачность", 0.68, 0.25, 0.92, 0.02)
                    .<NumberSetting>withEn("Opacity")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting cornerRadius = addSetting(
            new NumberSetting("radius", "Скругление", 11.0, 4.0, 16.0, 1.0)
                    .<NumberSetting>withEn("Corner Radius")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб", 1.0, 0.7, 1.5, 0.05)
                    .<NumberSetting>withEn("Scale")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final NumberSetting yOffset = addSetting(
            new NumberSetting("y_offset", "Смещение по Y", 0.0, -40.0, 40.0, 1.0)
                    .<NumberSetting>withEn("Vertical Offset")
                    .<NumberSetting>withGroup("Расположение", "Layout")
                    .<NumberSetting>withDesc("Сдвигает хотбар вверх/вниз относительно нижнего края экрана", "Adjusts hotbar height relative to the bottom screen edge")
    );
    public final BooleanSetting leftHandOffhand = addSetting(
            new BooleanSetting("left_offhand", "Слот второй руки отдельно", true)
                    .<BooleanSetting>withEn("Separate Offhand Slot")
                    .<BooleanSetting>withGroup("Расположение", "Layout")
    );
    public final BooleanSetting smoothSlide = addSetting(
            new BooleanSetting("smooth_slide", "Плавное скольжение", true)
                    .<BooleanSetting>withEn("Smooth Slide")
                    .<BooleanSetting>withGroup("Анимация и детали", "Motion & Details")
    );
    public final NumberSetting slideSpeed = addSetting(
            new NumberSetting("slide_speed", "Скорость скольжения", 18.0, 6.0, 30.0, 1.0)
                    .<NumberSetting>withEn("Slide Speed")
                    .<NumberSetting>withGroup("Анимация и детали", "Motion & Details")
                    .visibleIf(smoothSlide::isEnabled)
    );
    public final BooleanSetting showSlotNumbers = addSetting(
            new BooleanSetting("slot_numbers", "Номера слотов", true)
                    .<BooleanSetting>withEn("Slot Numbers")
                    .<BooleanSetting>withGroup("Анимация и детали", "Motion & Details")
    );
    public final BooleanSetting showCooldowns = addSetting(
            new BooleanSetting("show_cooldowns", "Кулдауны на иконках", true)
                    .<BooleanSetting>withEn("Show Item Cooldowns")
                    .<BooleanSetting>withGroup("Анимация и детали", "Motion & Details")
    );
    public final BooleanSetting showAttackIndicator = addSetting(
            new BooleanSetting("attack_indicator", "Индикатор удара", true)
                    .<BooleanSetting>withEn("Attack Indicator")
                    .<BooleanSetting>withGroup("Анимация и детали", "Motion & Details")
    );
    public final BooleanSetting showHeldItemTitle = addSetting(
            new BooleanSetting("held_title", "Название предмета", true)
                    .<BooleanSetting>withEn("Held Item Title")
                    .<BooleanSetting>withGroup("Анимация и детали", "Motion & Details")
    );

    public CustomHotbarModule() {
        super("custom_hotbar", "Стеклянный хотбар", "Современный Liquid Glass хотбар с плавным скользящим выделением активного слота", Category.HUD);
        setEn("Custom Hotbar", "Liquid Glass hotbar overlay with smoothly sliding active slot highlight");
    }

    @Override
    public String getDisplaySuffix() {
        return style.getDisplayValue();
    }
}
