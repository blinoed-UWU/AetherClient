package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class BlockOverlayModule extends Module {
    public final ModeSetting shape = addSetting(
            new ModeSetting("shape", "Форма рамки", "Углы",
                    "Углы", "Коробка", "Свечение", "Скобка", "Заливка + Рамка", "Голограмма")
                    .withEnOptions("Corners", "Box", "Glow", "Bracket", "Fill + Outline", "Hologram")
                    .<ModeSetting>withEn("Shape")
                    .<ModeSetting>withGroup("Форма", "Shape")
    );
    public final ModeSetting sidesMode = addSetting(
            new ModeSetting("sides_mode", "Отображаемые грани", "Все грани",
                    "Все грани", "Нажатая грань", "Контур + грань")
                    .withEnOptions("All Faces", "Clicked Face", "Outline + Face")
                    .<ModeSetting>withEn("Rendered Sides")
                    .<ModeSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting thickness = addSetting(
            new NumberSetting("thickness", "Толщина линий", 1.8, 0.5, 5.0, 0.1)
                    .<NumberSetting>withEn("Thickness")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting cornerSize = addSetting(
            new NumberSetting("corner_size", "Размер углов", 0.35, 0.1, 1.0, 0.05)
                    .<NumberSetting>withEn("Corner Size")
                    .<NumberSetting>withGroup("Форма", "Shape")
    );
    public final BooleanSetting fill = addSetting(
            new BooleanSetting("fill", "Заливка граней", true)
                    .<BooleanSetting>withEn("Fill Faces")
                    .<BooleanSetting>withGroup("Форма", "Shape")
    );
    public final NumberSetting fillAlpha = addSetting(
            new NumberSetting("fill_alpha", "Прозрачность заливки", 36.0, 5.0, 180.0, 5.0)
                    .<NumberSetting>withEn("Fill Opacity")
                    .<NumberSetting>withGroup("Форма", "Shape")
                    .visibleIf(fill::isEnabled)
    );
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Статика",
                    "Статика", "Радуга", "Тема", "Градиент", "Огонь/Лава")
                    .withEnOptions("Static", "Rainbow", "Theme", "Gradient", "Fire/Lava")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Основной цвет", 0xFFFF5F6D)
                    .<ColorSetting>withEn("Primary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting secondaryColor = addSetting(
            new ColorSetting("sec_color", "Второй цвет (Градиент)", 0xFF38BDF8)
                    .<ColorSetting>withEn("Secondary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновое свечение", true)
                    .<BooleanSetting>withEn("Glow")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting showBreak = addSetting(
            new BooleanSetting("show_break", "Прогресс ломания", true)
                    .<BooleanSetting>withEn("Mining Progress")
                    .<BooleanSetting>withGroup("Прогресс ломания", "Break Progress")
    );
    public final ModeSetting breakStyle = addSetting(
            new ModeSetting("break_style", "Стиль прогресса", "Кольцо",
                    "Кольцо", "Полоса", "Пульсирующий бокс", "Всплывающий текст")
                    .withEnOptions("Ring", "Bar", "Pulsing Box", "Floating Text")
                    .<ModeSetting>withEn("Progress Style")
                    .<ModeSetting>withGroup("Прогресс ломания", "Break Progress")
                    .visibleIf(showBreak::isEnabled)
    );
    public final NumberSetting breakRadius = addSetting(
            new NumberSetting("break_radius", "Радиус кольца", 18.0, 8.0, 40.0, 1.0)
                    .<NumberSetting>withEn("Progress Ring Radius")
                    .<NumberSetting>withGroup("Прогресс ломания", "Break Progress")
                    .visibleIf(showBreak::isEnabled)
    );
    public final BooleanSetting smoothTransition = addSetting(
            new BooleanSetting("smooth_transition", "Плавный переход", true)
                    .<BooleanSetting>withEn("Smooth Transition")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final NumberSetting transitionSpeed = addSetting(
            new NumberSetting("transition_speed", "Скорость перехода", 10.0, 1.0, 25.0, 1.0)
                    .<NumberSetting>withEn("Transition Speed")
                    .<NumberSetting>withGroup("Поведение", "Behavior")
                    .visibleIf(smoothTransition::isEnabled)
    );
    public final BooleanSetting throughWalls = addSetting(
            new BooleanSetting("through_walls", "Сквозь стены", false)
                    .<BooleanSetting>withEn("Through Walls")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );

    public BlockOverlayModule() {
        super("block_overlay", "Блок-оверлей", "Кастомная анимированная рамка целевого блока с индикатором ломания, неоном и градиентом", Category.VISUAL);
        setEn("Block Overlay", "Custom animated targeted-block outline with mining progress, glow and gradients");
    }
}
