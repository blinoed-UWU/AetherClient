package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class ItemEspModule extends Module {
    public final ModeSetting shape = addSetting(
            new ModeSetting("shape", "Форма", "Свечение",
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
            new ColorSetting("color", "Цвет", 0xFF10B981)
                    .<ColorSetting>withEn("Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting rarityColors = addSetting(
            new BooleanSetting("rarity_colors", "Цвет по редкости лута", true)
                    .<BooleanSetting>withEn("Rarity Colors")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
                    .<BooleanSetting>withDesc("Окрашивает подпись по редкости (Обычный / Редкий / Эпический)", "Colors labels by item rarity (Common / Uncommon / Rare / Epic)")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting thickness = addSetting(
            new NumberSetting("thickness", "Толщина", 1.5, 0.6, 3.5, 0.1)
                    .<NumberSetting>withEn("Thickness")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting showItemIcon = addSetting(
            new BooleanSetting("show_icon", "Иконка предмета", true)
                    .<BooleanSetting>withEn("Show Item Icon")
                    .<BooleanSetting>withGroup("Отображение", "Display")
    );
    public final BooleanSetting showName = addSetting(
            new BooleanSetting("show_name", "Название предмета", true)
                    .<BooleanSetting>withEn("Show Name")
                    .<BooleanSetting>withGroup("Отображение", "Display")
    );
    public final BooleanSetting showCount = addSetting(
            new BooleanSetting("show_count", "Количество", true)
                    .<BooleanSetting>withEn("Show Count")
                    .<BooleanSetting>withGroup("Отображение", "Display")
    );
    public final BooleanSetting clusterStacks = addSetting(
            new BooleanSetting("cluster_stacks", "Группировать близкие стаки", true)
                    .<BooleanSetting>withEn("Cluster Nearby Stacks")
                    .<BooleanSetting>withGroup("Отображение", "Display")
                    .<BooleanSetting>withDesc("Объединяет подписи одинаковых предметов рядом, чтобы не засорять экран", "Merges nearby identical item labels to reduce visual clutter")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Свечение", true)
                    .<BooleanSetting>withEn("Glow")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting beam = addSetting(
            new BooleanSetting("beam", "Луч над редким лутом", false)
                    .<BooleanSetting>withEn("Rare Loot Beam")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting valuablesOnly = addSetting(
            new BooleanSetting("valuables_only", "Скрывать мусорные блоки", false)
                    .<BooleanSetting>withEn("Filter Trash Items")
                    .<BooleanSetting>withGroup("Фильтры", "Filters")
    );
    public final BooleanSetting distanceFade = addSetting(
            new BooleanSetting("distance_fade", "Затухание по дистанции", true)
                    .<BooleanSetting>withEn("Distance Fade")
                    .<BooleanSetting>withGroup("Фильтры", "Filters")
    );
    public final NumberSetting maxDistance = addSetting(
            new NumberSetting("max_distance", "Дистанция", 48.0, 12.0, 120.0, 4.0)
                    .<NumberSetting>withEn("Max Distance")
                    .<NumberSetting>withGroup("Фильтры", "Filters")
    );
    public final BooleanSetting throughWalls = addSetting(
            new BooleanSetting("through_walls", "Сквозь стены", false)
                    .<BooleanSetting>withEn("Through Walls")
                    .<BooleanSetting>withGroup("Фильтры", "Filters")
    );

    public ItemEspModule() {
        super("item_esp", "ESP предметов", "Подсветка выпавших предметов с иконкой, редкостью, группировкой и количеством", Category.VISUAL);
        setEn("Item ESP", "Highlight dropped items with icons, rarity coloring, stack clustering and count");
    }
}
