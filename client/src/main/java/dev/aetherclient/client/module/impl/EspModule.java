package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class EspModule extends Module {
    public final ModeSetting boxStyle = addSetting(
            new ModeSetting("style", "Стиль бокса", "Стекло",
                    "Стекло", "Углы", "Рамка", "Точки", "Скобка")
                    .withEnOptions("Glass", "Corners", "Box", "Dots", "Bracket")
                    .<ModeSetting>withEn("Box Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting filled = addSetting(
            new BooleanSetting("filled", "Заливка бокса", false)
                    .<BooleanSetting>withEn("Filled Box")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting fillAlpha = addSetting(
            new NumberSetting("fill_alpha", "Прозрачность заливки", 0.15, 0.05, 0.6, 0.05)
                    .<NumberSetting>withEn("Fill Alpha")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
                    .visibleIf(filled::isEnabled)
    );
    public final BooleanSetting colorByVisibility = addSetting(
            new BooleanSetting("color_vis", "Цвет по видимости", true)
                    .<BooleanSetting>withEn("Color by Visibility")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting friendColor = addSetting(
            new ColorSetting("col_friend", "Цвет друзей", 0xFF10B981)
                    .<ColorSetting>withEn("Friend Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting enemyColor = addSetting(
            new ColorSetting("col_enemy", "Цвет врагов", 0xFFF43F5E)
                    .<ColorSetting>withEn("Enemy Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final BooleanSetting healthBar = addSetting(
            new BooleanSetting("health_bar", "Полоса HP", true)
                    .<BooleanSetting>withEn("Health Bar")
                    .<BooleanSetting>withGroup("Информация", "Info Tags")
    );
    public final BooleanSetting showHpText = addSetting(
            new BooleanSetting("hp_text", "Числовой HP", true)
                    .<BooleanSetting>withEn("Numeric HP")
                    .<BooleanSetting>withGroup("Информация", "Info Tags")
    );
    public final BooleanSetting showArmor = addSetting(
            new BooleanSetting("armor", "Показывать броню", true)
                    .<BooleanSetting>withEn("Show Armor")
                    .<BooleanSetting>withGroup("Информация", "Info Tags")
    );
    public final BooleanSetting showHeldItem = addSetting(
            new BooleanSetting("held_item", "Предмет в руке", true)
                    .<BooleanSetting>withEn("Held Item")
                    .<BooleanSetting>withGroup("Информация", "Info Tags")
    );
    public final BooleanSetting nametags = addSetting(
            new BooleanSetting("nametags", "Имена и дистанция", true)
                    .<BooleanSetting>withEn("Names & Distance")
                    .<BooleanSetting>withGroup("Информация", "Info Tags")
    );
    public final BooleanSetting players = addSetting(
            new BooleanSetting("players", "Игроки", true)
                    .<BooleanSetting>withEn("Players")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting hostiles = addSetting(
            new BooleanSetting("hostiles", "Враждебные", true)
                    .<BooleanSetting>withEn("Hostiles")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting passives = addSetting(
            new BooleanSetting("passives", "Мирные", false)
                    .<BooleanSetting>withEn("Passives")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting items = addSetting(
            new BooleanSetting("items", "Предметы", false)
                    .<BooleanSetting>withEn("Items")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final BooleanSetting throughWalls = addSetting(
            new BooleanSetting("through_walls", "Сквозь стены", false)
                    .<BooleanSetting>withEn("Through Walls")
                    .<BooleanSetting>withGroup("Фильтры", "Targets")
    );
    public final NumberSetting maxDistance = addSetting(
            new NumberSetting("max_distance", "Дистанция", 256.0, 16.0, 512.0, 8.0)
                    .<NumberSetting>withEn("Max Distance")
                    .<NumberSetting>withGroup("Фильтры", "Targets")
    );

    public EspModule() {
        super("esp", "ESP 2D", "Подсветка игроков, мобов и предметов в стиле Liquid Glass (бокс, полоса HP, броня, предметы в руке, подсветка друзей)", Category.VISUAL);
        setEn("2D ESP", "Liquid Glass entity and item highlights with armor, held items, numeric HP and friend recognition");
    }

    @Override
    public String getDisplaySuffix() {
        return boxStyle.getDisplayValue();
    }
}
