package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class CrosshairModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль прицела", "Динамик",
                    "Динамик", "Крест", "Точка", "Кольцо", "Шеврон",
                    "T-образный", "Окружность с перекрестием", "Треугольник")
                    .withEnOptions("Dynamic", "Cross", "Dot", "Ring", "Chevron",
                            "T-Shape", "Circle Cross", "Triangle")
                    .<ModeSetting>withEn("Style")
                    .<ModeSetting>withGroup("Форма", "Shape")
    );
    public final BooleanSetting centerDot = addSetting(
            new BooleanSetting("center_dot", "Точка в центре", true)
                    .<BooleanSetting>withEn("Center Dot")
                    .<BooleanSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting dotRadius = addSetting(
            new NumberSetting("dot_radius", "Радиус точки", 1.2, 0.5, 3.5, 0.1)
                    .<NumberSetting>withEn("Dot Radius")
                    .<NumberSetting>withGroup("Форма", "Shape")
                    .visibleIf(centerDot::isEnabled)
    );
    public final NumberSetting thickness = addSetting(
            new NumberSetting("thickness", "Толщина линий", 1.5, 0.5, 4.0, 0.1)
                    .<NumberSetting>withEn("Thickness")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting size = addSetting(
            new NumberSetting("size", "Размер линий", 5.5, 2.5, 14.0, 0.5)
                    .<NumberSetting>withEn("Size")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting gap = addSetting(
            new NumberSetting("gap", "Зазор от центра", 3.0, 0.5, 10.0, 0.5)
                    .<NumberSetting>withEn("Gap")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final BooleanSetting outline = addSetting(
            new BooleanSetting("outline", "Черная обводка", true)
                    .<BooleanSetting>withEn("Black Outline")
                    .<BooleanSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting outlineWidth = addSetting(
            new NumberSetting("outline_w", "Толщина обводки", 1.0, 0.5, 2.5, 0.25)
                    .<NumberSetting>withEn("Outline Width")
                    .<NumberSetting>withGroup("Форма", "Shape")
                    .visibleIf(outline::isEnabled)
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Радуга", "Градиент")
                    .withEnOptions("Theme", "Static", "Rainbow", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Основной цвет", 0xFFFFFFFF)
                    .<ColorSetting>withEn("Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting targetColor = addSetting(
            new ColorSetting("col_target", "Цвет на цели", 0xFFFF2255)
                    .<ColorSetting>withEn("Target Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting hitmarkerColor = addSetting(
            new ColorSetting("col_hit", "Цвет хитмаркера", 0xFFFF4444)
                    .<ColorSetting>withEn("Hitmarker Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting rainbowSpeed = addSetting(
            new NumberSetting("rainbow_speed", "Скорость радуги", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Rainbow Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting dynamicSpread = addSetting(
            new BooleanSetting("dynamic_spread", "Разброс при движении", true)
                    .<BooleanSetting>withEn("Dynamic Spread on Move")
                    .<BooleanSetting>withGroup("Бой и динамика", "Combat & Dynamics")
    );
    public final BooleanSetting zoomOnAttack = addSetting(
            new BooleanSetting("zoom_on_attack", "Расширение при ударе", true)
                    .<BooleanSetting>withEn("Attack Recoil")
                    .<BooleanSetting>withGroup("Бой и динамика", "Combat & Dynamics")
    );
    public final BooleanSetting hitmarker = addSetting(
            new BooleanSetting("hitmarker", "Хитмаркер при ударе", true)
                    .<BooleanSetting>withEn("Hitmarker")
                    .<BooleanSetting>withGroup("Бой и динамика", "Combat & Dynamics")
    );
    public final BooleanSetting cooldownArc = addSetting(
            new BooleanSetting("cooldown_arc", "Индикатор к/д удара", true)
                    .<BooleanSetting>withEn("Cooldown Ring")
                    .<BooleanSetting>withGroup("Бой и динамика", "Combat & Dynamics")
    );
    public final BooleanSetting targetHighlight = addSetting(
            new BooleanSetting("target_highlight", "Подсветка при наведении", true)
                    .<BooleanSetting>withEn("Target Highlight")
                    .<BooleanSetting>withGroup("Бой и динамика", "Combat & Dynamics")
    );

    public CrosshairModule() {
        super("crosshair", "Прицел", "Кастомный киберспортивный прицел с хитмаркером, отдачей, обводкой и динамическим разбросом", Category.HUD);
        setEn("Crosshair", "Custom esports crosshair with hitmarker, attack recoil, black outline and dynamic spread");
    }

    @Override
    public String getDisplaySuffix() {
        return style.getDisplayValue();
    }
}
