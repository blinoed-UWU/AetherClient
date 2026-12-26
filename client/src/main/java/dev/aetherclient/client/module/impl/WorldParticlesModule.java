package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class WorldParticlesModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Тип частиц", "Сакура",
                    "Сакура", "Светлячки", "Звёздная пыль", "Угли", "Снежинки", "Руны", "Пузыри")
                    .withEnOptions("Sakura", "Fireflies", "Stardust", "Embers", "Snowflakes", "Runes", "Bubbles")
                    .<ModeSetting>withEn("Particle Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Радуга", "Градиент", "Огонь/Угли")
                    .withEnOptions("Theme", "Static", "Rainbow", "Gradient", "Fire/Embers")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Основной цвет", 0xFFFF77A9)
                    .<ColorSetting>withEn("Primary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting secondaryColor = addSetting(
            new ColorSetting("sec_color", "Второй цвет", 0xFF60A5FA)
                    .<ColorSetting>withEn("Secondary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting count = addSetting(
            new NumberSetting("count", "Количество частиц", 64.0, 16.0, 180.0, 4.0)
                    .<NumberSetting>withEn("Particle Count")
                    .<NumberSetting>withGroup("Поведение", "Motion")
    );
    public final NumberSetting radius = addSetting(
            new NumberSetting("radius", "Радиус спавна", 16.0, 6.0, 32.0, 2.0)
                    .<NumberSetting>withEn("Spawn Radius")
                    .<NumberSetting>withGroup("Поведение", "Motion")
    );
    public final NumberSetting fallSpeed = addSetting(
            new NumberSetting("fall_speed", "Скорость падения", 0.65, 0.1, 2.5, 0.05)
                    .<NumberSetting>withEn("Fall Speed")
                    .<NumberSetting>withGroup("Поведение", "Motion")
    );
    public final NumberSetting windDrift = addSetting(
            new NumberSetting("wind", "Сила ветра", 0.35, -1.5, 1.5, 0.05)
                    .<NumberSetting>withEn("Wind Drift")
                    .<NumberSetting>withGroup("Поведение", "Motion")
    );
    public final NumberSetting size = addSetting(
            new NumberSetting("size", "Размер частиц", 3.2, 1.0, 9.0, 0.2)
                    .<NumberSetting>withEn("Size")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновый ореол", true)
                    .<BooleanSetting>withEn("Glow Halo")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting spin = addSetting(
            new BooleanSetting("spin", "Вращение частиц", true)
                    .<BooleanSetting>withEn("Rotate Particles")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );

    public WorldParticlesModule() {
        super("world_particles", "Мировые частицы", "Атмосферные 3D частицы вокруг игрока: лепестки сакуры, светлячки, звёздная пыль", Category.WORLD);
        setEn("World Particles", "Atmospheric 3D world particles around player: sakura petals, fireflies, stardust, embers");
    }

    @Override
    public String getDisplaySuffix() {
        return style.getDisplayValue();
    }
}
