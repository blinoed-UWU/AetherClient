package dev.aetherclient.client.module.impl;

import dev.aetherclient.bridge.AetherBridge;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

import java.util.Locale;

public final class ItemPhysicsModule extends Module {
    public final ModeSetting axis = addSetting(
            new ModeSetting("axis", "Ось вращения", "Горизонтальная Y",
                    "Горизонтальная Y", "Кувырок X", "Все 3D оси")
                    .withEnOptions("Horizontal Y", "Tumble X", "All 3D Axes")
                    .<ModeSetting>withEn("Rotation Axis")
                    .<ModeSetting>withGroup("Вращение и форма", "Motion & Pose")
    );
    public final NumberSetting spinSpeed = addSetting(
            new NumberSetting("spin_speed", "Скорость вращения (об/с)", 1.5, 0.1, 6.0, 0.1)
                    .<NumberSetting>withEn("Spin Speed (rev/s)")
                    .<NumberSetting>withGroup("Вращение и форма", "Motion & Pose")
    );
    public final BooleanSetting layFlat = addSetting(
            new BooleanSetting("lay_flat", "Лежать плашмя на земле", false)
                    .<BooleanSetting>withEn("Lay Flat on Ground")
                    .<BooleanSetting>withGroup("Вращение и форма", "Motion & Pose")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб предметов", 1.0, 0.4, 2.5, 0.05)
                    .<NumberSetting>withEn("Item Scale")
                    .<NumberSetting>withGroup("Вращение и форма", "Motion & Pose")
    );
    public final BooleanSetting bobbing = addSetting(
            new BooleanSetting("bobbing", "Левитация (покачивание)", true)
                    .<BooleanSetting>withEn("Floating Bobbing")
                    .<BooleanSetting>withGroup("Анимация", "Animation")
    );
    public final NumberSetting bobHeight = addSetting(
            new NumberSetting("bob_height", "Амплитуда покачивания", 0.12, 0.02, 0.4, 0.02)
                    .<NumberSetting>withEn("Bob Amplitude")
                    .<NumberSetting>withGroup("Анимация", "Animation")
                    .visibleIf(bobbing::isEnabled)
    );
    public final BooleanSetting glowRare = addSetting(
            new BooleanSetting("glow_rare", "Свечение редких предметов", true)
                    .<BooleanSetting>withEn("Glow Rare Items")
                    .<BooleanSetting>withGroup("Подсветка", "Highlights")
    );
    public final ColorSetting rareColor = addSetting(
            new ColorSetting("rare_col", "Цвет подсветки ценного лута", 0xFFFFD700)
                    .<ColorSetting>withEn("Rare Item Color")
                    .<ColorSetting>withGroup("Подсветка", "Highlights")
                    .visibleIf(glowRare::isEnabled)
    );

    public ItemPhysicsModule() {
        super("item_physics", "Физика предметов", "Реалистичное вращение, кувырок, лежание на земле и свечение редкого лута", Category.UTILITY);
        setEn("Item Physics", "Realistic dropped item spinning, tumbling, flat floor alignment and rare loot glow");
    }

    /**
     * Smooth high-frequency spin angle in degrees (updated per frame, avoiding 20 TPS stutter and radian/degree mismatch).
     */
    public float computeSpinDegrees(double elapsedSeconds) {
        return (float) ((elapsedSeconds * spinSpeed.asFloat() * 360.0) % 360.0);
    }

    @Override
    protected void onDisable() {
        AetherBridge.setItemSpinAngle(0f);
    }

    @Override
    public String getDisplaySuffix() {
        return String.format(Locale.ROOT, "%.1f %s", spinSpeed.getValue(), I18n.tr("об/с", "rev/s"));
    }
}
