package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class ProjectilesModule extends Module {
    public final ModeSetting type = addSetting(
            new ModeSetting("type", "Тип снаряда", "Все",
                    "Все", "Лук", "Жемчуг", "Снежки", "Ветровой заряд")
                    .withEnOptions("All", "Bow / Crossbow", "Ender Pearl", "Snowball / Potion", "Wind Charge")
                    .<ModeSetting>withEn("Projectile Type")
                    .<ModeSetting>withGroup("Снаряды", "Projectiles")
    );
    public final BooleanSetting onlyHeld = addSetting(
            new BooleanSetting("only_held", "Только когда в руке", true)
                    .<BooleanSetting>withEn("Only When Held")
                    .<BooleanSetting>withGroup("Снаряды", "Projectiles")
    );
    public final BooleanSetting checkOffhand = addSetting(
            new BooleanSetting("check_offhand", "Проверять вторую руку", true)
                    .<BooleanSetting>withEn("Include Offhand")
                    .<BooleanSetting>withGroup("Снаряды", "Projectiles")
    );
    public final BooleanSetting trackInFlight = addSetting(
            new BooleanSetting("track_inflight", "Отслеживать летящие снаряды", true)
                    .<BooleanSetting>withEn("Track In-Flight Projectiles")
                    .<BooleanSetting>withGroup("Снаряды", "Projectiles")
    );
    public final BooleanSetting windChargeSupport = addSetting(
            new BooleanSetting("wind_charge", "Траектория Wind Charge", true)
                    .<BooleanSetting>withEn("Wind Charge Arc")
                    .<BooleanSetting>withGroup("Снаряды", "Projectiles")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Статика",
                    "Статика", "Радуга", "Тема", "Градиент")
                    .withEnOptions("Static", "Rainbow", "Theme", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Цвет своих снарядов", 0xFFF59E0B)
                    .<ColorSetting>withEn("Self Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting enemyColor = addSetting(
            new ColorSetting("enemy_color", "Цвет вражеских снарядов", 0xFFF43F5E)
                    .<ColorSetting>withEn("Enemy Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting dots = addSetting(
            new NumberSetting("dots", "Точек траектории", 48.0, 16.0, 96.0, 4.0)
                    .<NumberSetting>withEn("Trajectory Dots")
                    .<NumberSetting>withGroup("Отображение", "Rendering")
    );
    public final NumberSetting thickness = addSetting(
            new NumberSetting("thickness", "Толщина", 1.6, 0.6, 3.5, 0.1)
                    .<NumberSetting>withEn("Thickness")
                    .<NumberSetting>withGroup("Отображение", "Rendering")
    );
    public final NumberSetting gravityScale = addSetting(
            new NumberSetting("gravity", "Гравитация", 1.0, 0.5, 1.6, 0.05)
                    .<NumberSetting>withEn("Gravity Scale")
                    .<NumberSetting>withGroup("Отображение", "Rendering")
    );
    public final BooleanSetting showDistance = addSetting(
            new BooleanSetting("show_distance", "Показ дистанции", true)
                    .<BooleanSetting>withEn("Show Trajectory Distance")
                    .<BooleanSetting>withGroup("Отображение", "Rendering")
    );
    public final BooleanSetting showOwnerLabel = addSetting(
            new BooleanSetting("show_owner", "Подпись (Свой / Враг)", true)
                    .<BooleanSetting>withEn("Show Owner Badge")
                    .<BooleanSetting>withGroup("Отображение", "Rendering")
    );
    public final BooleanSetting pearlParticles = addSetting(
            new BooleanSetting("pearl_particles", "След за летящим жемчугом", true)
                    .<BooleanSetting>withEn("Pearl Flight Particles")
                    .<BooleanSetting>withGroup("Отображение", "Rendering")
    );
    public final BooleanSetting hitLandingCircle = addSetting(
            new BooleanSetting("landing_circle", "Круг в точке падения", true)
                    .<BooleanSetting>withEn("Landing Target Ring")
                    .<BooleanSetting>withGroup("Отображение", "Rendering")
    );
    public final NumberSetting landingRadius = addSetting(
            new NumberSetting("landing_radius", "Радиус точки падения", 1.2, 0.5, 3.0, 0.1)
                    .<NumberSetting>withEn("Landing Radius")
                    .<NumberSetting>withGroup("Отображение", "Rendering")
                    .visibleIf(hitLandingCircle::isEnabled)
    );

    public ProjectilesModule() {
        super("projectiles", "Траектории", "Расчёт и отрисовка траектории стрел, жемчуга, снежков и Wind Charge со следами частиц", Category.VISUAL);
        setEn("Projectiles", "Predicted ballistic trajectories for arrows, pearls, snowballs, and wind charges");
    }
}
