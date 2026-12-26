package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class CustomTabListModule extends Module {
    public final ModeSetting palette = addSetting(
            new ModeSetting("palette", "Палитра", "Тема",
                    "Тема", "Статика", "Радуга", "Градиент", "Киберпанк", "Стекло")
                    .withEnOptions("Theme", "Static", "Rainbow", "Gradient", "Cyberpunk", "Glass")
                    .<ModeSetting>withEn("Palette")
                    .<ModeSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Акцентный цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Accent Color")
                    .<ColorSetting>withGroup("Внешний вид", "Appearance")
    );
    public final ColorSetting friendColor = addSetting(
            new ColorSetting("friend_col", "Цвет друзей", 0xFF10B981)
                    .<ColorSetting>withEn("Friend Color")
                    .<ColorSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting colorSpeed = addSetting(
            new NumberSetting("color_speed", "Скорость цвета", 1.0, 0.2, 4.0, 0.1)
                    .<NumberSetting>withEn("Color Speed")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Плотность стекла", 0.60, 0.20, 0.95, 0.02)
                    .<NumberSetting>withEn("Glass Opacity")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting cornerRadius = addSetting(
            new NumberSetting("radius", "Радиус скругления", 8.0, 2.0, 20.0, 1.0)
                    .<NumberSetting>withEn("Corner Radius")
                    .<NumberSetting>withGroup("Внешний вид", "Appearance")
    );
    public final BooleanSetting blur = addSetting(
            new BooleanSetting("blur", "Размытие фона (Kawase)", true)
                    .<BooleanSetting>withEn("Blur Background")
                    .<BooleanSetting>withGroup("Внешний вид", "Appearance")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб таб-листа", 1.0, 0.65, 1.5, 0.05)
                    .<NumberSetting>withEn("Tab Scale")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final NumberSetting columns = addSetting(
            new NumberSetting("columns", "Макс. колонок", 3.0, 1.0, 6.0, 1.0)
                    .<NumberSetting>withEn("Max Columns")
                    .<NumberSetting>withGroup("Расположение", "Layout")
    );
    public final ModeSetting sortMode = addSetting(
            new ModeSetting("sort_mode", "Сортировка", "Ваниль (Команда)",
                    "Ваниль (Команда)", "Пинг", "Алфавит")
                    .withEnOptions("Vanilla (Team)", "Ping", "Alphabetical")
                    .<ModeSetting>withEn("Sort Order")
                    .<ModeSetting>withGroup("Расположение", "Layout")
    );
    public final BooleanSetting showPing = addSetting(
            new BooleanSetting("ping", "Отображать пинг", true)
                    .<BooleanSetting>withEn("Show Ping")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting pingAsNumber = addSetting(
            new BooleanSetting("ping_number", "Пинг числом (мс)", true)
                    .<BooleanSetting>withEn("Numeric Ping")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
                    .visibleIf(showPing::isEnabled)
    );
    public final BooleanSetting pingColorThresholds = addSetting(
            new BooleanSetting("ping_colors", "Цвет пинга по качеству", true)
                    .<BooleanSetting>withEn("Color-Coded Ping")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
                    .visibleIf(showPing::isEnabled)
    );
    public final BooleanSetting showHeader = addSetting(
            new BooleanSetting("header", "Шапка и подвал сервера", true)
                    .<BooleanSetting>withEn("Show Header & Footer")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting showHeads = addSetting(
            new BooleanSetting("heads", "Аватарки игроков", true)
                    .<BooleanSetting>withEn("Show Player Heads")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting showGamemodeBadge = addSetting(
            new BooleanSetting("gamemode_badge", "Значок режима (Spec)", true)
                    .<BooleanSetting>withEn("Gamemode Badges")
                    .<BooleanSetting>withGroup("Содержимое", "Content")
    );
    public final BooleanSetting highlightFriends = addSetting(
            new BooleanSetting("highlight_friends", "Выделять друзей", true)
                    .<BooleanSetting>withEn("Highlight Friends")
                    .<BooleanSetting>withGroup("Приватность и друзья", "Privacy & Friends")
    );
    public final BooleanSetting hideServerIp = addSetting(
            new BooleanSetting("hide_server_ip", "Скрывать IP сервера", false)
                    .<BooleanSetting>withEn("Hide Server IP")
                    .<BooleanSetting>withGroup("Приватность и друзья", "Privacy & Friends")
                    .<BooleanSetting>withDesc("Скрывает адрес сервера и домены в шапке таб-листа для стримов", "Masks server address and domains in the Tab header/footer for streaming")
    );

    public CustomTabListModule() {
        super("tablist", "Таб-лист", "Стилизованный список игроков в стиле Material 3 Liquid Glass с пингом числом и головами", Category.HUD);
        setEn("Tab List", "Material 3 styled player list with numeric ping, player heads and friend recognition");
    }
}
