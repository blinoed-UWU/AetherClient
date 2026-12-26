package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class TracersModule extends Module {
    public final ModeSetting origin = addSetting(
            new ModeSetting("origin", "Начало линий", "Центр",
                    "Центр", "Низ", "Сверху", "Прицел", "Голова", "Край экрана")
                    .withEnOptions("Center", "Bottom", "Top", "Crosshair", "Head", "Screen Edge")
                    .<ModeSetting>withEn("Origin")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting width = addSetting(
            new NumberSetting("width", "Толщина линий", 1.4, 0.5, 4.0, 0.1)
                    .<NumberSetting>withEn("Thickness")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting offscreenArrows = addSetting(
            new BooleanSetting("offscreen_arrows", "Стрелки за спиной", true)
                    .<BooleanSetting>withEn("Off-Screen Edge Arrows")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
                    .<BooleanSetting>withDesc("Показывает стрелки по краям экрана для целей вне поля зрения", "Shows edge arrows for targets located behind the camera")
    );
    public final BooleanSetting distanceFade = addSetting(
            new BooleanSetting("distance_fade", "Затухание по дистанции", true)
                    .<BooleanSetting>withEn("Distance Alpha Fade")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting distanceScale = addSetting(
            new BooleanSetting("distance_scale", "Толщина по дистанции", false)
                    .<BooleanSetting>withEn("Scale Width by Distance")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting stemHead = addSetting(
            new BooleanSetting("stem_head", "Наводить в голову цели", false)
                    .<BooleanSetting>withEn("Target Head")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting distanceText = addSetting(
            new BooleanSetting("dist_text", "Показывать метры", true)
                    .<BooleanSetting>withEn("Show Distance")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ModeSetting colorMode = addSetting(
            new ModeSetting("color_mode", "Режим окраски", "По дистанции",
                    "По дистанции", "Статика", "Радуга", "По здоровью", "Команда / Друзья")
                    .withEnOptions("By Distance", "Static", "Rainbow", "By Health", "Team / Friends")
                    .<ModeSetting>withEn("Color Mode")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Статический цвет", 0xFFFF3366)
                    .<ColorSetting>withEn("Static Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting closeColor = addSetting(
            new ColorSetting("close_col", "Цвет близких целей", 0xFFFF2255)
                    .<ColorSetting>withEn("Close Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting farColor = addSetting(
            new ColorSetting("far_col", "Цвет дальних целей", 0xFF10B981)
                    .<ColorSetting>withEn("Far Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting friendColor = addSetting(
            new ColorSetting("friend_col", "Цвет друзей", 0xFF38BDF8)
                    .<ColorSetting>withEn("Friend Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting players = addSetting(
            new BooleanSetting("players", "Игроки", true)
                    .<BooleanSetting>withEn("Players")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting hostiles = addSetting(
            new BooleanSetting("hostiles", "Враждебные", false)
                    .<BooleanSetting>withEn("Hostiles")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting passives = addSetting(
            new BooleanSetting("passives", "Мирные", false)
                    .<BooleanSetting>withEn("Passives")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting items = addSetting(
            new BooleanSetting("items", "Выпавшие предметы", false)
                    .<BooleanSetting>withEn("Dropped Items")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting throughWalls = addSetting(
            new BooleanSetting("through_walls", "Сквозь стены", false)
                    .<BooleanSetting>withEn("Through Walls")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final NumberSetting maxDistance = addSetting(
            new NumberSetting("max_distance", "Макс. дистанция", 120.0, 16.0, 256.0, 8.0)
                    .<NumberSetting>withEn("Max Distance")
                    .<NumberSetting>withGroup("Фильтры", "Targets")
    );

    public TracersModule() {
        super("tracers", "Линии", "Трассировочные линии направления к игрокам, мобам и предметам с цветовым градиентом", Category.VISUAL);
        setEn("Tracers", "Direction tracer lines to players, mobs and items with distance color gradient");
    }
}
