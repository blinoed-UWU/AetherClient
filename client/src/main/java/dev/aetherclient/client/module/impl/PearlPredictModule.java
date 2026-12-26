package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Predicts and renders the 3D trajectory and landing impact location
 * for thrown Ender Pearls (and held pearls) with arc simulation and landing rings.
 */
public final class PearlPredictModule extends Module {
    public final BooleanSetting trajectory = addSetting(
            new BooleanSetting("trajectory", "Линия траектории", true)
                    .<BooleanSetting>withEn("Trajectory Line")
                    .<BooleanSetting>withGroup("Траектория", "Trajectory")
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Статика",
                    "Статика", "Тема", "Радуга", "Градиент")
                    .withEnOptions("Static", "Theme", "Rainbow", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Цвет траектории", 0xFF38BDF8)
                    .<ColorSetting>withEn("Arc Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting enemyColor = addSetting(
            new ColorSetting("enemy_color", "Цвет жемчуга врагов", 0xFFF43F5E)
                    .<ColorSetting>withEn("Enemy Pearl Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting gradient = addSetting(
            new BooleanSetting("gradient", "Плавный градиент", true)
                    .<BooleanSetting>withEn("Fade Gradient")
                    .<BooleanSetting>withGroup("Траектория", "Trajectory")
    );
    public final NumberSetting lineWidth = addSetting(
            new NumberSetting("width", "Толщина линии", 2.5, 1.0, 5.0, 0.5)
                    .<NumberSetting>withEn("Line Width")
                    .<NumberSetting>withGroup("Траектория", "Trajectory")
    );
    public final BooleanSetting landingRing = addSetting(
            new BooleanSetting("landing_ring", "Круг приземления", true)
                    .<BooleanSetting>withEn("Landing Ring")
                    .<BooleanSetting>withGroup("Точка удара", "Impact Marker")
    );
    public final NumberSetting ringSize = addSetting(
            new NumberSetting("ring_size", "Размер круга", 0.8, 0.3, 1.8, 0.1)
                    .<NumberSetting>withEn("Ring Radius")
                    .<NumberSetting>withGroup("Точка удара", "Impact Marker")
                    .visibleIf(landingRing::isEnabled)
    );
    public final BooleanSetting pulseRing = addSetting(
            new BooleanSetting("pulse_ring", "Пульсация кольца", true)
                    .<BooleanSetting>withEn("Pulsing Landing Ring")
                    .<BooleanSetting>withGroup("Точка удара", "Impact Marker")
                    .visibleIf(landingRing::isEnabled)
    );
    public final BooleanSetting impactBox = addSetting(
            new BooleanSetting("impact_box", "3D бокс на блоке", true)
                    .<BooleanSetting>withEn("3D Impact Box")
                    .<BooleanSetting>withGroup("Точка удара", "Impact Marker")
    );
    public final BooleanSetting showTimer = addSetting(
            new BooleanSetting("timer", "Таймер до удара", true)
                    .<BooleanSetting>withEn("Impact Countdown")
                    .<BooleanSetting>withGroup("Информация", "Labels")
    );
    public final BooleanSetting showOwnerName = addSetting(
            new BooleanSetting("show_owner", "Имя владельца", true)
                    .<BooleanSetting>withEn("Show Owner Name")
                    .<BooleanSetting>withGroup("Информация", "Labels")
    );
    public final BooleanSetting predictInHand = addSetting(
            new BooleanSetting("in_hand", "Прогноз из руки", true)
                    .<BooleanSetting>withEn("Predict In Hand")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting otherPlayers = addSetting(
            new BooleanSetting("other_players", "Жемчуг врагов", true)
                    .<BooleanSetting>withEn("Track Other Players")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting entityCollision = addSetting(
            new BooleanSetting("entity_collision", "Столкновение с сущностями", true)
                    .<BooleanSetting>withEn("Entity Hit Detection")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновый ореол", true)
                    .<BooleanSetting>withEn("Glow")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );

    public PearlPredictModule() {
        super("pearl_predict", "Траектория жемчуга", "Физическая баллистическая дуга, круг приземления, 3D бокс и таймер до удара", Category.VISUAL);
        setEn("Pearl Predict", "Ballistic arc prediction, landing circle, 3D impact box and countdown timer");
        setEnabled(true);
    }
}
