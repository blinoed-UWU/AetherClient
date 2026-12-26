package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class TargetHudModule extends Module {
    public final ModeSetting positionMode = addSetting(
            new ModeSetting("pos_mode", "Позиция", "Экран (HUD)",
                    "Экран (HUD)", "Под ногами", "Над головой", "Сбоку")
                    .withEnOptions("Screen (HUD)", "Under Feet", "Above Head", "Side")
                    .<ModeSetting>withEn("Position Mode")
                    .<ModeSetting>withGroup("Расположение", "Positioning")
                    .<ModeSetting>withDesc("Фиксированная карточка HUD или привязка к цели в 3D", "Fixed HUD widget or anchored to the target in 3D space")
    );
    public final ModeSetting cardStyle = addSetting(
            new ModeSetting("card_style", "Стиль карточки", "Стекло",
                    "Стекло", "Целестиал", "Компакт", "Киберспорт", "Круг")
                    .withEnOptions("Glass", "Celestial", "Compact", "Esports", "Circle")
                    .<ModeSetting>withEn("Card Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ModeSetting barStyle = addSetting(
            new ModeSetting("bar_style", "Стиль полосы", "Градиент",
                    "Градиент", "Акцент", "Сегменты", "Сплошной", "Волна")
                    .withEnOptions("Gradient", "Accent", "Segments", "Solid", "Wave")
                    .<ModeSetting>withEn("Bar Style")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting smoothFollow = addSetting(
            new BooleanSetting("smooth_follow", "Плавное следование", true)
                    .<BooleanSetting>withEn("Smooth Follow")
                    .<BooleanSetting>withGroup("Расположение", "Positioning")
                    .visibleIf(() -> !"Экран (HUD)".equals(positionMode.getValue()))
    );
    public final NumberSetting followSpeed = addSetting(
            new NumberSetting("follow_speed", "Скорость следования", 18.0, 5.0, 35.0, 1.0)
                    .<NumberSetting>withEn("Follow Speed")
                    .<NumberSetting>withGroup("Расположение", "Positioning")
                    .visibleIf(() -> !"Экран (HUD)".equals(positionMode.getValue()))
    );
    public final BooleanSetting scaleByDistance = addSetting(
            new BooleanSetting("scale_dist", "Масштаб по дистанции", true)
                    .<BooleanSetting>withEn("Scale by Distance")
                    .<BooleanSetting>withGroup("Расположение", "Positioning")
                    .visibleIf(() -> !"Экран (HUD)".equals(positionMode.getValue()))
    );
    public final BooleanSetting showArmor = addSetting(
            new BooleanSetting("show_armor", "Показ брони", true)
                    .<BooleanSetting>withEn("Show Armor")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting showDistance = addSetting(
            new BooleanSetting("show_dist", "Показ дистанции", true)
                    .<BooleanSetting>withEn("Show Distance")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting showAbsorption = addSetting(
            new BooleanSetting("show_absorb", "Золотые сердца", true)
                    .<BooleanSetting>withEn("Absorption Hearts")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting onlyPlayers = addSetting(
            new BooleanSetting("only_players", "Только игроки", false)
                    .<BooleanSetting>withEn("Players Only")
                    .<BooleanSetting>withGroup("Фильтры", "Filters")
    );
    public final NumberSetting holdSeconds = addSetting(
            new NumberSetting("hold_seconds", "Удержание (с)", 2.5, 0.5, 6.0, 0.5)
                    .<NumberSetting>withEn("Hold Time (s)")
                    .<NumberSetting>withGroup("Фильтры", "Filters")
    );

    public TargetHudModule() {
        super("targethud", "Target HUD", "Информативная карточка цели: на экране или над целью", Category.HUD);
        setEn("Target HUD", "Informative target card: on-screen or anchored to entity");
        setEnabled(true);
    }

    @Override
    public String getDisplaySuffix() {
        return cardStyle.getDisplayValue();
    }
}
