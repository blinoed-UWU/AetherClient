package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class HitColorModule extends Module {
    public final ModeSetting targetType = addSetting(
            new ModeSetting("target_type", "Цели", "Все",
                    "Все", "Только игроки", "Только цель", "Только мобы")
                    .withEnOptions("All", "Players Only", "Target Only", "Mobs Only")
                    .<ModeSetting>withEn("Targets")
                    .<ModeSetting>withGroup("Фильтры", "Targets")
    );
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль вспышки", "3D Модель",
                    "3D Модель", "Пульсация", "Затухание")
                    .withEnOptions("Solid", "Pulse", "Fade")
                    .<ModeSetting>withEn("Flash Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
                    .<ModeSetting>withDesc("Сплошная окраска, пульсирующий отблеск или плавное затухание урона", "Solid tint, pulsing highlight, or smooth decay during hurtTime")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Статика",
                    "Статика", "Радуга", "Тема", "Градиент")
                    .withEnOptions("Static", "Rainbow", "Theme", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Цвет вспышки", 0xFFFF2E4C)
                    .<ColorSetting>withEn("Hit Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting secondaryColor = addSetting(
            new ColorSetting("sec_color", "Второй цвет (Градиент)", 0xFFF59E0B)
                    .<ColorSetting>withEn("Secondary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting highlightCrit = addSetting(
            new BooleanSetting("highlight_crit", "Особый цвет при крите", false)
                    .<BooleanSetting>withEn("Crit Flash Color")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting critColor = addSetting(
            new ColorSetting("crit_color", "Цвет крит-удара", 0xFFFBBF24)
                    .<ColorSetting>withEn("Critical Hit Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
                    .visibleIf(highlightCrit::isEnabled)
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting duration = addSetting(
            new NumberSetting("duration", "Длительность (с)", 0.35, 0.1, 1.0, 0.05)
                    .<NumberSetting>withEn("Duration (s)")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting intensity = addSetting(
            new NumberSetting("intensity", "Яркость", 0.80, 0.15, 1.0, 0.05)
                    .<NumberSetting>withEn("Intensity")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting throughWalls = addSetting(
            new BooleanSetting("through_walls", "Сквозь стены", false)
                    .<BooleanSetting>withEn("Through Walls")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );

    public HitColorModule() {
        super("hit_color", "Цвет урона", "Кастомная вспышка и свечение сущности при получении урона", Category.PLAYER);
        setEn("Hit Color", "Custom colored flash and glow on entities when damaged");
    }

    @Override
    public String getDisplaySuffix() {
        return style.getDisplayValue();
    }
}
