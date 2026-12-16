package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class HudModule extends Module {
    public final BooleanSetting watermark = addSetting(new BooleanSetting("watermark", "Водяной знак", true).withEn("Watermark"));
    public final BooleanSetting coords = addSetting(new BooleanSetting("coords", "Координаты", true).withEn("Coordinates"));
    public final BooleanSetting keystrokes = addSetting(new BooleanSetting("keystrokes", "Keystrokes и CPS", true).withEn("Keystrokes & CPS"));
    public final BooleanSetting armor = addSetting(new BooleanSetting("armor", "Броня и руки", true).withEn("Armor & Hands"));
    public final ModeSetting armorStyle = addSetting(
            new ModeSetting("armor_style", "Стиль брони", "Компактный", "Компактный", "Горизонтальный", "Подробный Pro")
                    .<ModeSetting>withEn("Armor Style").visibleIf(armor::isEnabled)
    );
    public final BooleanSetting arrayList = addSetting(new BooleanSetting("arraylist", "Список модулей", true).withEn("Module List"));
    public final BooleanSetting hideSystemModules = addSetting(
            new BooleanSetting("hide_system_mods", "Скрывать системные модули", true)
                    .<BooleanSetting>withEn("Hide System Modules").visibleIf(arrayList::isEnabled)
    );
    public final BooleanSetting potions = addSetting(new BooleanSetting("potions", "Эффекты зелий", true).withEn("Potions"));
    public final BooleanSetting radar = addSetting(new BooleanSetting("radar", "Мини-радар", false).withEn("Mini Radar"));
    public final BooleanSetting stats = addSetting(new BooleanSetting("stats", "Скорость и статус", false).withEn("Speed & Stats"));
    public final BooleanSetting compass = addSetting(new BooleanSetting("compass", "Компас", false).withEn("Compass"));
    public final BooleanSetting speedometer = addSetting(new BooleanSetting("speedometer", "Спидометр", false).withEn("Speedometer"));
    public final BooleanSetting fpsPing = addSetting(new BooleanSetting("fps_ping", "График FPS/пинг", false).withEn("FPS & Ping Graph"));
    public final BooleanSetting inventory = addSetting(new BooleanSetting("inventory", "Инвентарь (3x9)", false).withEn("Inventory (3x9)"));
    public final BooleanSetting armorPro = addSetting(new BooleanSetting("armor_pro", "Броня Pro (отдельно)", false).withEn("Armor Pro (Separate)"));
    public final BooleanSetting cooldowns = addSetting(new BooleanSetting("cooldowns", "Кулдауны", true).withEn("Cooldowns"));
    public final BooleanSetting hotkeys = addSetting(new BooleanSetting("hotkeys", "Бинды", false).withEn("Keybinds"));
    public final BooleanSetting dynamicIsland = addSetting(new BooleanSetting("dynamic_island", "Dynamic Island", false).withEn("Dynamic Island"));
    public final BooleanSetting sessionStats = addSetting(new BooleanSetting("session_stats", "Статистика сессии", false).withEn("Session Stats"));
    public final BooleanSetting comboCounter = addSetting(new BooleanSetting("combo_counter", "Комбо и дистанция", true).withEn("Combo & Reach"));
    public final BooleanSetting blurHud = addSetting(new BooleanSetting("hud_blur", "Размытие виджетов", true).withEn("Widget Blur"));
    public final NumberSetting glassOpacity = addSetting(new NumberSetting("hud_opacity", "Плотность стекла", 0.68, 0.25, 0.92, 0.02).withEn("Glass Opacity"));
    public final NumberSetting scaleWatermark = addSetting(new NumberSetting("scale_watermark", "Масштаб: Знак", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Watermark"));
    public final NumberSetting scaleCoords = addSetting(new NumberSetting("scale_coords", "Масштаб: Коорд", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Coords"));
    public final NumberSetting scaleKeystrokes = addSetting(new NumberSetting("scale_keystrokes", "Масштаб: Keystrokes", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Keystrokes"));
    public final NumberSetting scaleArmor = addSetting(new NumberSetting("scale_armor", "Масштаб: Броня", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Armor"));
    public final NumberSetting scaleArrayList = addSetting(new NumberSetting("scale_arraylist", "Масштаб: Список", 1.0, 0.6, 2.0, 0.05).withEn("Scale: ArrayList"));
    public final NumberSetting scaleTarget = addSetting(new NumberSetting("scale_target", "Масштаб: Цель", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Target"));
    public final NumberSetting scalePotions = addSetting(new NumberSetting("scale_potions", "Масштаб: Зелья", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Potions"));
    public final NumberSetting scaleRadar = addSetting(new NumberSetting("scale_radar", "Масштаб: Радар", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Radar"));
    public final NumberSetting scaleStats = addSetting(new NumberSetting("scale_stats", "Масштаб: Статус", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Stats"));
    public final NumberSetting scaleCompass = addSetting(new NumberSetting("scale_compass", "Масштаб: Компас", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Compass"));
    public final NumberSetting scaleSpeedometer = addSetting(new NumberSetting("scale_speed", "Масштаб: Спидометр", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Speedometer"));
    public final NumberSetting scaleFpsPing = addSetting(new NumberSetting("scale_fps_ping", "Масштаб: FPS/пинг", 1.0, 0.6, 2.0, 0.05).withEn("Scale: FPS/Ping"));
    public final NumberSetting scaleInventory = addSetting(new NumberSetting("scale_inventory", "Масштаб: Инвентарь", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Inventory"));
    public final NumberSetting scaleArmorPro = addSetting(new NumberSetting("scale_armor_pro", "Масштаб: Броня Pro", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Armor Pro"));
    public final NumberSetting scaleCooldowns = addSetting(new NumberSetting("scale_cooldowns", "Масштаб: Кулдауны", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Cooldowns"));
    public final NumberSetting scaleHotkeys = addSetting(new NumberSetting("scale_hotkeys", "Масштаб: Бинды", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Hotkeys"));
    public final NumberSetting scaleDynamicIsland = addSetting(new NumberSetting("scale_dynamic_island", "Масштаб: Dynamic Island", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Dynamic Island"));
    public final NumberSetting scaleSessionStats = addSetting(new NumberSetting("scale_session_stats", "Масштаб: Сессия", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Session"));
    public final NumberSetting scaleComboCounter = addSetting(new NumberSetting("scale_combo", "Масштаб: Комбо", 1.0, 0.6, 2.0, 0.05).withEn("Scale: Combo"));
    public final NumberSetting hudScale = addSetting(new NumberSetting("hud_scale", "Масштаб HUD", 1.0, 0.65, 1.80, 0.05).withEn("Global HUD Scale"));

    public HudModule() {
        super("hud", "HUD", "Информационные виджеты на экране", Category.HUD);
        setEn("HUD", "On-screen informational widgets");
        setEnabled(true);
    }
}
