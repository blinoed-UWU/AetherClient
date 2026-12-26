package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class ChamsModule extends Module {
    public final ModeSetting shape = addSetting(
            new ModeSetting("shape", "Форма", "Стекло",
                    "Стекло", "Свечение", "Силуэт", "Коробка", "Углы", "Скобка")
                    .withEnOptions("Glass", "Glow", "Silhouette", "Box", "Corners", "Bracket")
                    .<ModeSetting>withEn("Shape")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Статика",
                    "Статика", "Радуга", "Тема", "Градиент")
                    .withEnOptions("Static", "Rainbow", "Theme", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting friendColor = addSetting(
            new ColorSetting("friend_color", "Цвет друзей", 0xFF10B981)
                    .<ColorSetting>withEn("Friend Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting enemyColor = addSetting(
            new ColorSetting("enemy_color", "Цвет врагов", 0xFFF43F5E)
                    .<ColorSetting>withEn("Enemy Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Плотность заливки", 0.32, 0.05, 0.85, 0.01)
                    .<NumberSetting>withEn("Fill Opacity")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting thickness = addSetting(
            new NumberSetting("thickness", "Толщина линии", 1.8, 0.6, 4.0, 0.1)
                    .<NumberSetting>withEn("Line Thickness")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting wireframe = addSetting(
            new BooleanSetting("wireframe", "3D каркас", false)
                    .<BooleanSetting>withEn("3D Wireframe")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting pulse = addSetting(
            new BooleanSetting("pulse", "Пульсация свечения", false)
                    .<BooleanSetting>withEn("Pulse Glow")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting distanceFade = addSetting(
            new BooleanSetting("distance_fade", "Затухание по дистанции", true)
                    .<BooleanSetting>withEn("Distance Fade")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final NumberSetting maxDistance = addSetting(
            new NumberSetting("max_distance", "Дистанция", 64.0, 16.0, 160.0, 4.0)
                    .<NumberSetting>withEn("Max Distance")
                    .<NumberSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting throughWalls = addSetting(
            new BooleanSetting("through_walls", "Сквозь стены", false)
                    .<BooleanSetting>withEn("Through Walls")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting colorByVis = addSetting(
            new BooleanSetting("color_vis", "Цвет по видимости", true)
                    .<BooleanSetting>withEn("Color by Visibility")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting players = addSetting(
            new BooleanSetting("players", "Игроки", true)
                    .<BooleanSetting>withEn("Players")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting hostiles = addSetting(
            new BooleanSetting("hostiles", "Враждебные", true)
                    .<BooleanSetting>withEn("Hostiles")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting passives = addSetting(
            new BooleanSetting("passives", "Мирные", false)
                    .<BooleanSetting>withEn("Passives")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );

    public ChamsModule() {
        super("chams", "Chams", "Эстетичная силуэтная подсветка сущностей в стиле Liquid Glass", Category.VISUAL);
        setEn("Chams", "Aesthetic silhouette entity highlight in Liquid Glass style");
    }
}
