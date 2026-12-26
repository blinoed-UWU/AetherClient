package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class ChinaHatModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Форма шляпы", "Классический конус",
                    "Классический конус", "Шляпа ведьмы", "Нимб / Ореол", "Многоярусный", "Зонтик")
                    .withEnOptions("Classic Cone", "Witch Hat", "Halo Ring", "Tiered", "Umbrella")
                    .<ModeSetting>withEn("Hat Shape")
                    .<ModeSetting>withGroup("Геометрия", "Geometry")
    );
    public final NumberSetting radius = addSetting(
            new NumberSetting("radius", "Радиус шляпы", 0.65, 0.3, 1.6, 0.05)
                    .<NumberSetting>withEn("Hat Radius")
                    .<NumberSetting>withGroup("Геометрия", "Geometry")
    );
    public final NumberSetting height = addSetting(
            new NumberSetting("height", "Высота конуса", 0.28, 0.05, 0.8, 0.02)
                    .<NumberSetting>withEn("Cone Height")
                    .<NumberSetting>withGroup("Геометрия", "Geometry")
    );
    public final NumberSetting offsetY = addSetting(
            new NumberSetting("offset_y", "Высота над головой", 0.0, -0.3, 0.8, 0.05)
                    .<NumberSetting>withEn("Vertical Offset")
                    .<NumberSetting>withGroup("Геометрия", "Geometry")
    );
    public final BooleanSetting layers = addSetting(
            new BooleanSetting("layers", "3D Объём (слои)", true)
                    .<BooleanSetting>withEn("Double Layers")
                    .<BooleanSetting>withGroup("Геометрия", "Geometry")
    );
    public final NumberSetting layerCount = addSetting(
            new NumberSetting("layer_count", "Количество слоёв", 2.0, 1.0, 4.0, 1.0)
                    .<NumberSetting>withEn("Layer Count")
                    .<NumberSetting>withGroup("Геометрия", "Geometry")
                    .visibleIf(layers::isEnabled)
    );
    public final NumberSetting segments = addSetting(
            new NumberSetting("segments", "Детализация", 32.0, 16.0, 64.0, 4.0)
                    .<NumberSetting>withEn("Segments")
                    .<NumberSetting>withGroup("Геометрия", "Geometry")
    );
    public final NumberSetting spinSpeed = addSetting(
            new NumberSetting("spin_speed", "Скорость вращения", 1.0, 0.0, 4.0, 0.1)
                    .<NumberSetting>withEn("Spin Speed")
                    .<NumberSetting>withGroup("Анимация", "Motion")
    );
    public final BooleanSetting bobbing = addSetting(
            new BooleanSetting("bobbing", "Покачивание при ходьбе", true)
                    .<BooleanSetting>withEn("Walking Bobbing")
                    .<BooleanSetting>withGroup("Анимация", "Motion")
    );
    public final NumberSetting bobHeight = addSetting(
            new NumberSetting("bob_height", "Амплитуда покачивания", 0.08, 0.02, 0.2, 0.01)
                    .<NumberSetting>withEn("Bob Amplitude")
                    .<NumberSetting>withGroup("Анимация", "Motion")
                    .visibleIf(bobbing::isEnabled)
    );
    public final BooleanSetting firstPerson = addSetting(
            new BooleanSetting("first_person", "Вид от 1-го лица", false)
                    .<BooleanSetting>withEn("First Person")
                    .<BooleanSetting>withGroup("Анимация", "Motion")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Цвет обода", 0xCC7C5CFF)
                    .<ColorSetting>withEn("Rim Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting colorTip = addSetting(
            new ColorSetting("color_tip", "Цвет вершины", 0xEE38BDF8)
                    .<ColorSetting>withEn("Tip Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting rainbow = addSetting(
            new BooleanSetting("rainbow", "Радужный режим", false)
                    .<BooleanSetting>withEn("Rainbow")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting rainbowSpeed = addSetting(
            new NumberSetting("rainbow_speed", "Скорость радуги", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Rainbow Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
                    .visibleIf(rainbow::isEnabled)
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновое свечение", true)
                    .<BooleanSetting>withEn("Glow")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );

    public ChinaHatModule() {
        super("china_hat", "Китайская шляпа", "3D коническая шляпка над головой с градиентом, покачиванием, слоями и неоном", Category.PLAYER);
        setEn("China Hat", "3D conical hat above head with gradient, walking bobbing, multiple layers and glow");
    }
}
