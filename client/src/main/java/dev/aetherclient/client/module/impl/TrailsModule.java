package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class TrailsModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль шлейфа", "Стекло",
                    "Стекло", "Лента", "Неон", "Точки", "Двойная лента", "Квантовый след", "Электрическая дуга")
                    .withEnOptions("Glass", "Ribbon", "Neon", "Dots", "Double Ribbon", "Quantum Trail", "Electric Arc")
                    .<ModeSetting>withEn("Trail Style")
                    .<ModeSetting>withGroup("Форма", "Shape")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Радуга", "Градиент", "Огонь", "Неоновый закат")
                    .withEnOptions("Theme", "Static", "Rainbow", "Gradient", "Fire", "Neon Sunset")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Основной цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Primary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting secondaryColor = addSetting(
            new ColorSetting("sec_color", "Второй цвет (Градиент)", 0xFF38BDF8)
                    .<ColorSetting>withEn("Secondary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting length = addSetting(
            new NumberSetting("length", "Длина шлейфа", 36.0, 10.0, 120.0, 2.0)
                    .<NumberSetting>withEn("Trail Length")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting width = addSetting(
            new NumberSetting("width", "Толщина шлейфа", 2.8, 0.8, 7.0, 0.2)
                    .<NumberSetting>withEn("Width")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting fadeTime = addSetting(
            new NumberSetting("fade_time", "Время затухания (с)", 1.2, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Fade Time (s)")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновый ореол", true)
                    .<BooleanSetting>withEn("Glow")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting interpolate = addSetting(
            new BooleanSetting("interp", "Плавная сплайн-кривая", true)
                    .<BooleanSetting>withEn("Smooth Spline")
                    .<BooleanSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting yOffset = addSetting(
            new NumberSetting("y_offset", "Смещение по высоте", 0.1, -0.4, 1.4, 0.05)
                    .<NumberSetting>withEn("Height Offset")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );

    public TrailsModule() {
        super("trails", "Шлейф", "Плавная неоновая 3D лента и световой след за игроком в стиле Liquid Glass", Category.PLAYER);
        setEn("Trails", "Smooth glowing 3D ribbon and light trail behind player in Liquid Glass style");
    }

    @Override
    public String getDisplaySuffix() {
        return style.getDisplayValue();
    }
}
