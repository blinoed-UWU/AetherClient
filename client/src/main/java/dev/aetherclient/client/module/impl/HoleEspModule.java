package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class HoleEspModule extends Module {
    public final ModeSetting shape = addSetting(
            new ModeSetting("shape", "Форма", "Коробка",
                    "Коробка", "Углы", "Свечение", "Скобка")
                    .withEnOptions("Box", "Corners", "Glow", "Bracket")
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
            new ColorSetting("color", "Цвет (общий)", 0xFF5CE092)
                    .<ColorSetting>withEn("Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting bedrockColor = addSetting(
            new ColorSetting("bedrock_col", "Цвет бедрока", 0xFF10B981)
                    .<ColorSetting>withEn("Bedrock Hole Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting obsidianColor = addSetting(
            new ColorSetting("obsidian_col", "Цвет обсидиана", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Obsidian Hole Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting mixedColor = addSetting(
            new ColorSetting("mixed_col", "Цвет смешанной ямы", 0xFFF59E0B)
                    .<ColorSetting>withEn("Mixed Hole Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting thickness = addSetting(
            new NumberSetting("thickness", "Толщина", 1.7, 0.6, 3.5, 0.1)
                    .<NumberSetting>withEn("Thickness")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting holeHeight = addSetting(
            new NumberSetting("hole_height", "Высота подсветки", 0.35, 0.05, 1.2, 0.05)
                    .<NumberSetting>withEn("Highlight Height")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting fillAlpha = addSetting(
            new NumberSetting("fill_alpha", "Прозрачность заливки", 0.28, 0.0, 0.85, 0.02)
                    .<NumberSetting>withEn("Fill Opacity")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновое свечение", true)
                    .<BooleanSetting>withEn("Neon Glow")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting radius = addSetting(
            new NumberSetting("radius", "Радиус поиска", 12.0, 5.0, 32.0, 1.0)
                    .<NumberSetting>withEn("Search Radius")
                    .<NumberSetting>withGroup("Сканирование", "Scanning")
    );
    public final BooleanSetting doubleHoles = addSetting(
            new BooleanSetting("double_holes", "Ямы 2x1 и 2x2", true)
                    .<BooleanSetting>withEn("2x1 & 2x2 Double Holes")
                    .<BooleanSetting>withGroup("Сканирование", "Scanning")
    );
    public final BooleanSetting bedrockOnly = addSetting(
            new BooleanSetting("bedrock", "Только бедрок", false)
                    .<BooleanSetting>withEn("Bedrock Only")
                    .<BooleanSetting>withGroup("Сканирование", "Scanning")
    );
    public final BooleanSetting throughWalls = addSetting(
            new BooleanSetting("through_walls", "Сквозь стены", false)
                    .<BooleanSetting>withEn("Through Walls")
                    .<BooleanSetting>withGroup("Сканирование", "Scanning")
    );

    public HoleEspModule() {
        super("hole_esp", "Hole ESP", "Подсветка безопасных 1x1 и 2x2 ям (бедрок/обсидиан) с кэшированием", Category.VISUAL);
        setEn("Hole ESP", "Highlight safe 1x1 and 2x2 bedrock/obsidian holes with cached scanning");
    }
}
