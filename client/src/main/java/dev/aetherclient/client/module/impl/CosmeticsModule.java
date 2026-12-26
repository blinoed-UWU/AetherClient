package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class CosmeticsModule extends Module {
    public final ModeSetting headSlot = addSetting(
            new ModeSetting("head_slot", "Голова", "Нимб",
                    "Нимб", "Рога демона", "Шляпа", "Корона", "Кошачьи ушки", "Маска / Бандана", "Нет")
                    .withEnOptions("Halo", "Demon Horns", "Hat", "Crown", "Cat Ears", "Mask / Bandana", "None")
                    .<ModeSetting>withEn("Head Slot")
                    .<ModeSetting>withGroup("Слоты косметики", "Cosmetic Slots")
    );
    public final ModeSetting bodySlot = addSetting(
            new ModeSetting("body_slot", "Тело / Спина", "Крылья (Ангельские)",
                    "Крылья (Ангельские)", "Крылья (Демонические)", "Крылья (Дракон)", "Крылья (Фея)", "Хвост дракона", "Плащ", "Нет")
                    .withEnOptions("Angel Wings", "Demon Wings", "Dragon Wings", "Fairy Wings", "Dragon Tail", "Cape", "None")
                    .<ModeSetting>withEn("Body / Back Slot")
                    .<ModeSetting>withGroup("Слоты косметики", "Cosmetic Slots")
    );
    public final ModeSetting armsSlot = addSetting(
            new ModeSetting("arms_slot", "Руки", "Митенки / Рукава",
                    "Митенки / Рукава", "Браслеты", "Когти", "Нет")
                    .withEnOptions("Sleeves / Mittens", "Bracelets", "Claws", "None")
                    .<ModeSetting>withEn("Arms Slot")
                    .<ModeSetting>withGroup("Слоты косметики", "Cosmetic Slots")
    );
    public final ModeSetting legsSlot = addSetting(
            new ModeSetting("legs_slot", "Ноги", "Чулки",
                    "Чулки", "Огненная поступь", "Нет")
                    .withEnOptions("Stockings", "Flame Stride", "None")
                    .<ModeSetting>withEn("Legs Slot")
                    .<ModeSetting>withGroup("Слоты косметики", "Cosmetic Slots")
    );
    public final ModeSetting auraSlot = addSetting(
            new ModeSetting("aura_slot", "Аура", "Орбитальные сферы",
                    "Орбитальные сферы", "Аура пламени", "Световой вихрь", "Нет")
                    .withEnOptions("Orbit Spheres", "Flame Aura", "Light Vortex", "None")
                    .<ModeSetting>withEn("Aura Slot")
                    .<ModeSetting>withGroup("Слоты косметики", "Cosmetic Slots")
    );

    public final BooleanSetting firstPerson = addSetting(
            new BooleanSetting("first_person", "От первого лица", false)
                    .<BooleanSetting>withEn("First Person View")
                    .<BooleanSetting>withGroup("Отображение", "Visibility")
    );
    public final NumberSetting firstPersonOffsetY = addSetting(
            new NumberSetting("fp_offset_y", "Высота от 1-го лица", 0.05, -0.4, 0.6, 0.05)
                    .<NumberSetting>withEn("1st Person Height Offset")
                    .<NumberSetting>withGroup("Отображение", "Visibility")
                    .visibleIf(firstPerson::isEnabled)
    );
    public final BooleanSetting showOnFriends = addSetting(
            new BooleanSetting("show_on_friends", "Отображать на друзьях", true)
                    .<BooleanSetting>withEn("Show on Friends")
                    .<BooleanSetting>withGroup("Отображение", "Visibility")
    );
    public final NumberSetting maxFriendDistance = addSetting(
            new NumberSetting("friend_dist", "Дистанция на друзьях", 48.0, 12.0, 128.0, 4.0)
                    .<NumberSetting>withEn("Max Friend Distance")
                    .<NumberSetting>withGroup("Отображение", "Visibility")
                    .visibleIf(showOnFriends::isEnabled)
    );

    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Статика", "Радуга", "Тема", "Градиент")
                    .withEnOptions("Static", "Rainbow", "Theme", "Gradient")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Акцентный цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Accent Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting secondaryColor = addSetting(
            new ColorSetting("sec_color", "Второй цвет (Основа)", 0xFF38BDF8)
                    .<ColorSetting>withEn("Secondary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Прозрачность", 0.90, 0.2, 1.0, 0.05)
                    .<NumberSetting>withEn("Opacity")
                    .<NumberSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновый ореол", true)
                    .<BooleanSetting>withEn("Neon Glow")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );

    public final NumberSetting size = addSetting(
            new NumberSetting("size", "Размер", 1.0, 0.4, 2.5, 0.05)
                    .<NumberSetting>withEn("Size")
                    .<NumberSetting>withGroup("Анимация", "Motion")
    );
    public final NumberSetting flapSpeed = addSetting(
            new NumberSetting("flap_speed", "Скорость махов", 1.2, 0.3, 3.0, 0.1)
                    .<NumberSetting>withEn("Flap Speed")
                    .<NumberSetting>withGroup("Анимация", "Motion")
    );
    public final NumberSetting speed = addSetting(
            new NumberSetting("speed", "Скорость вращения", 1.0, 0.1, 3.0, 0.1)
                    .<NumberSetting>withEn("Spin Speed")
                    .<NumberSetting>withGroup("Анимация", "Motion")
    );
    public final BooleanSetting pulse = addSetting(
            new BooleanSetting("pulse", "Пульсация", true)
                    .<BooleanSetting>withEn("Pulse")
                    .<BooleanSetting>withGroup("Анимация", "Motion")
    );

    public CosmeticsModule() {
        super("cosmetics", "Косметика", "Премиум 3D косметика: крылья ангела/демона/дракона, рога, хвост, ушки, нимб, плащ и ауры", Category.PLAYER);
        setEn("Cosmetics", "Premium 3D cosmetics: wings, horns, dragon tail, ears, halo, cape and auras");
    }
}
