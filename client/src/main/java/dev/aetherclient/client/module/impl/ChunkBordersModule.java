package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Pure 3D overlay displaying 16x16 chunk boundaries, Y-16 subchunk divisions,
 * and optional Minecraft 1.21 hostile-mob spawn light-level 0 ground markers.
 */
public final class ChunkBordersModule extends Module {
    public final ModeSetting mode = addSetting(
            new ModeSetting("mode", "Режим сетки", "Текущий чанк",
                    "Текущий чанк", "Сетка 3x3", "Субчанки (Y16)")
                    .withEnOptions("Current Chunk", "3x3 Grid", "Subchunks (Y16)")
                    .<ModeSetting>withEn("Grid Mode")
                    .<ModeSetting>withGroup("Сетка чанков", "Chunk Grid")
                    .<ModeSetting>withDesc("Область отображения границ чанков и секций", "Extent of chunk boundaries and Y-16 subchunk divisions")
    );
    public final NumberSetting heightRange = addSetting(
            new NumberSetting("height_range", "Диапазон высоты", 32.0, 8.0, 96.0, 4.0)
                    .<NumberSetting>withEn("Height Range")
                    .<NumberSetting>withGroup("Сетка чанков", "Chunk Grid")
    );
    public final NumberSetting lineWidth = addSetting(
            new NumberSetting("line_width", "Толщина линий", 1.5, 0.6, 3.5, 0.1)
                    .<NumberSetting>withEn("Line Width")
                    .<NumberSetting>withGroup("Сетка чанков", "Chunk Grid")
    );
    public final BooleanSetting showCorners = addSetting(
            new BooleanSetting("show_corners", "Угловые столбы", true)
                    .<BooleanSetting>withEn("Corner Pillars")
                    .<BooleanSetting>withGroup("Сетка чанков", "Chunk Grid")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Радуга", "Градиент")
                    .withEnOptions("Theme", "Static", "Rainbow", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting primaryColor = addSetting(
            new ColorSetting("primary_col", "Основной цвет", 0xFF38BDF8)
                    .<ColorSetting>withEn("Primary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting gridColor = addSetting(
            new ColorSetting("grid_col", "Цвет сетки", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Grid Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Прозрачность", 0.80, 0.20, 1.0, 0.05)
                    .<NumberSetting>withEn("Opacity")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting spawnLightOverlay = addSetting(
            new BooleanSetting("spawn_light_overlay", "Подсветка спавна (Свет 0)", false)
                    .<BooleanSetting>withEn("Spawn Light 0 Overlay")
                    .<BooleanSetting>withGroup("Освещение", "Spawn Lighting")
                    .<BooleanSetting>withDesc("Помечает блоки с уровнем освещения 0, где могут появляться мобы", "Highlights block light 0 surfaces where hostile mobs can spawn")
    );
    public final NumberSetting lightRadius = addSetting(
            new NumberSetting("light_radius", "Радиус проверки света", 12.0, 4.0, 24.0, 2.0)
                    .<NumberSetting>withEn("Light Check Radius")
                    .<NumberSetting>withGroup("Освещение", "Spawn Lighting")
                    .visibleIf(spawnLightOverlay::isEnabled)
    );

    public ChunkBordersModule() {
        super("chunk_borders", "Границы чанков", "Чистая 3D сетка границ чанков 16x16, субчанков и подсветка спавна мобов", Category.WORLD);
        setEn("Chunk Borders", "Clean 3D 16x16 chunk boundary grid, Y-16 subchunks, and light-level 0 spawn overlay");
    }

    @Override
    public String getDisplaySuffix() {
        return mode.getDisplayValue();
    }
}
