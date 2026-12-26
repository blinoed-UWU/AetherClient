package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import org.lwjgl.glfw.GLFW;

public final class HudModule extends Module {
    // --- Core Widgets ---
    public final BooleanSetting watermark = addSetting(
            new BooleanSetting("watermark", "Водяной знак", true)
                    .<BooleanSetting>withEn("Watermark")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );
    public final BooleanSetting coords = addSetting(
            new BooleanSetting("coords", "Координаты", true)
                    .<BooleanSetting>withEn("Coordinates")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );
    public final BooleanSetting keystrokes = addSetting(
            new BooleanSetting("keystrokes", "Keystrokes и CPS", true)
                    .<BooleanSetting>withEn("Keystrokes & CPS")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );
    public final BooleanSetting armor = addSetting(
            new BooleanSetting("armor", "Броня и руки", true)
                    .<BooleanSetting>withEn("Armor & Hands")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );
    public final ModeSetting armorStyle = addSetting(
            new ModeSetting("armor_style", "Стиль брони", "Компактный",
                    "Компактный", "Горизонтальный", "Подробный Pro")
                    .withEnOptions("Compact", "Horizontal", "Detailed Pro")
                    .<ModeSetting>withEn("Armor Style")
                    .<ModeSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(armor::isEnabled)
    );
    public final BooleanSetting arrayList = addSetting(
            new BooleanSetting("arraylist", "Список модулей", true)
                    .<BooleanSetting>withEn("Module List")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );
    public final BooleanSetting hideSystemModules = addSetting(
            new BooleanSetting("hide_system_mods", "Скрывать системные модули", true)
                    .<BooleanSetting>withEn("Hide System Modules")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(arrayList::isEnabled)
    );
    public final BooleanSetting potions = addSetting(
            new BooleanSetting("potions", "Эффекты зелий", true)
                    .<BooleanSetting>withEn("Potions")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );
    public final BooleanSetting cooldowns = addSetting(
            new BooleanSetting("cooldowns", "Кулдауны", true)
                    .<BooleanSetting>withEn("Cooldowns")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );
    public final BooleanSetting comboCounter = addSetting(
            new BooleanSetting("combo_counter", "Комбо и дистанция", true)
                    .<BooleanSetting>withEn("Combo & Reach")
                    .<BooleanSetting>withGroup("Основные виджеты", "Core Widgets")
    );

    // --- Extra Widgets ---
    public final BooleanSetting radar = addSetting(
            new BooleanSetting("radar", "Мини-радар", false)
                    .<BooleanSetting>withEn("Mini Radar")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting stats = addSetting(
            new BooleanSetting("stats", "Скорость и статус", false)
                    .<BooleanSetting>withEn("Speed & Stats")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting compass = addSetting(
            new BooleanSetting("compass", "Компас", false)
                    .<BooleanSetting>withEn("Compass")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting speedometer = addSetting(
            new BooleanSetting("speedometer", "Спидометр", false)
                    .<BooleanSetting>withEn("Speedometer")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting fpsPing = addSetting(
            new BooleanSetting("fps_ping", "График FPS/пинг", false)
                    .<BooleanSetting>withEn("FPS & Ping Graph")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting inventory = addSetting(
            new BooleanSetting("inventory", "Инвентарь (3x9)", false)
                    .<BooleanSetting>withEn("Inventory (3x9)")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting armorPro = addSetting(
            new BooleanSetting("armor_pro", "Броня Pro (отдельно)", false)
                    .<BooleanSetting>withEn("Armor Pro (Separate)")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting hotkeys = addSetting(
            new BooleanSetting("hotkeys", "Бинды", false)
                    .<BooleanSetting>withEn("Keybinds")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting dynamicIsland = addSetting(
            new BooleanSetting("dynamic_island", "Dynamic Island", false)
                    .<BooleanSetting>withEn("Dynamic Island")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );
    public final BooleanSetting sessionStats = addSetting(
            new BooleanSetting("session_stats", "Статистика сессии", false)
                    .<BooleanSetting>withEn("Session Stats")
                    .<BooleanSetting>withGroup("Дополнительные виджеты", "Extra Widgets")
    );

    // --- 4 New Competitor HUD Widgets ---
    public final BooleanSetting showMediaPlayer = addSetting(
            new BooleanSetting("show_media_player", "Медиа-плеер (Now Playing)", false)
                    .<BooleanSetting>withEn("Media Player (Now Playing)")
                    .<BooleanSetting>withGroup("Новые виджеты", "New Widgets")
                    .<BooleanSetting>withDesc("Текущий трек MPRIS/SMTC с эквалайзером и прогрессом", "Live system Now Playing widget with equalizer and progress bar")
    );
    public final BooleanSetting showItemCounter = addSetting(
            new BooleanSetting("show_item_counter", "Счётчик PvP ресурсов", false)
                    .<BooleanSetting>withEn("PvP Item Counter")
                    .<BooleanSetting>withGroup("Новые виджеты", "New Widgets")
                    .<BooleanSetting>withDesc("Считает тотемы, яблоки, жемчуг, заряды ветра и кристаллы в инвентаре", "Tracks totems, gapples, pearls, wind charges, and crystals in inventory")
    );
    public final BooleanSetting showClockMemory = addSetting(
            new BooleanSetting("show_clock_memory", "Часы, день MC и ОЗУ/TPS", false)
                    .<BooleanSetting>withEn("Clock, MC Day & RAM/TPS")
                    .<BooleanSetting>withGroup("Новые виджеты", "New Widgets")
    );
    public final BooleanSetting showStopwatch = addSetting(
            new BooleanSetting("show_stopwatch", "Секундомер и круги", false)
                    .<BooleanSetting>withEn("Stopwatch & Laps")
                    .<BooleanSetting>withGroup("Новые виджеты", "New Widgets")
    );

    // --- HUD Surface & Global Scale ---
    public final BooleanSetting blurHud = addSetting(
            new BooleanSetting("hud_blur", "Размытие виджетов", true)
                    .<BooleanSetting>withEn("Widget Blur")
                    .<BooleanSetting>withGroup("Оформление HUD", "HUD Appearance")
    );
    public final NumberSetting glassOpacity = addSetting(
            new NumberSetting("hud_opacity", "Плотность стекла", 0.68, 0.25, 0.92, 0.02)
                    .<NumberSetting>withEn("Glass Opacity")
                    .<NumberSetting>withGroup("Оформление HUD", "HUD Appearance")
    );
    public final NumberSetting hudScale = addSetting(
            new NumberSetting("hud_scale", "Масштаб HUD", 1.0, 0.65, 1.80, 0.05)
                    .<NumberSetting>withEn("Global HUD Scale")
                    .<NumberSetting>withGroup("Оформление HUD", "HUD Appearance")
    );

    // --- Per-Widget Options (gated by widget toggle) ---
    public final ModeSetting watermarkStyle = addSetting(
            new ModeSetting("wm_style", "Знак: стиль", "Liquid Pill",
                    "Liquid Pill", "Minimal Glass", "Esports Bar")
                    .withRuOptions("Капсула Glass", "Минимал", "Киберспорт")
                    .<ModeSetting>withEn("Watermark: Style")
                    .<ModeSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(watermark::isEnabled)
    );
    public final BooleanSetting watermarkShowFps = addSetting(
            new BooleanSetting("wm_fps", "Знак: FPS", true)
                    .<BooleanSetting>withEn("Watermark: FPS")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(watermark::isEnabled)
    );
    public final BooleanSetting watermarkShowPing = addSetting(
            new BooleanSetting("wm_ping", "Знак: пинг", true)
                    .<BooleanSetting>withEn("Watermark: Ping")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(watermark::isEnabled)
    );
    public final BooleanSetting watermarkShowServer = addSetting(
            new BooleanSetting("wm_server", "Знак: сервер", true)
                    .<BooleanSetting>withEn("Watermark: Server")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(watermark::isEnabled)
    );
    public final BooleanSetting watermarkShowClock = addSetting(
            new BooleanSetting("wm_clock", "Знак: часы", false)
                    .<BooleanSetting>withEn("Watermark: Clock")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(watermark::isEnabled)
    );

    public final ModeSetting coordsLayout = addSetting(
            new ModeSetting("coords_layout", "Координаты: вид", "Столбец",
                    "Столбец", "В строку")
                    .withEnOptions("Stacked", "Horizontal")
                    .<ModeSetting>withEn("Coords: Layout")
                    .<ModeSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(coords::isEnabled)
    );
    public final BooleanSetting coordsShowBiome = addSetting(
            new BooleanSetting("coords_biome", "Координаты: биом", true)
                    .<BooleanSetting>withEn("Coords: Biome")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(coords::isEnabled)
    );
    public final BooleanSetting coordsShowChunk = addSetting(
            new BooleanSetting("coords_chunk", "Координаты: чанк", false)
                    .<BooleanSetting>withEn("Coords: Chunk")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(coords::isEnabled)
    );
    public final BooleanSetting coordsShowFacing = addSetting(
            new BooleanSetting("coords_facing", "Координаты: ось взгляда", true)
                    .<BooleanSetting>withEn("Coords: Facing Axis")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(coords::isEnabled)
    );

    public final BooleanSetting keystrokesShowCps = addSetting(
            new BooleanSetting("ks_cps", "Keystrokes: ЛКМ/ПКМ и CPS", true)
                    .<BooleanSetting>withEn("Keystrokes: LMB/RMB & CPS")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(keystrokes::isEnabled)
    );
    public final BooleanSetting keystrokesShowSpace = addSetting(
            new BooleanSetting("ks_space", "Keystrokes: пробел", true)
                    .<BooleanSetting>withEn("Keystrokes: Spacebar")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(keystrokes::isEnabled)
    );
    public final BooleanSetting keystrokesShowSneakSprint = addSetting(
            new BooleanSetting("ks_sneak_sprint", "Keystrokes: присед/спринт", false)
                    .<BooleanSetting>withEn("Keystrokes: Sneak/Sprint")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(keystrokes::isEnabled)
    );
    public final BooleanSetting keystrokesShowMousePad = addSetting(
            new BooleanSetting("ks_mouse_pad", "Keystrokes: трекер мыши", false)
                    .<BooleanSetting>withEn("Keystrokes: Mouse Pad")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(keystrokes::isEnabled)
    );

    public final ModeSetting potionsLayout = addSetting(
            new ModeSetting("potions_layout", "Зелья: вид", "Список",
                    "Список", "Компактная полоса")
                    .withEnOptions("List", "Compact Strip")
                    .<ModeSetting>withEn("Potions: Layout")
                    .<ModeSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(potions::isEnabled)
    );
    public final BooleanSetting potionsHideAmbient = addSetting(
            new BooleanSetting("potions_hide_ambient", "Зелья: скрывать маяк", false)
                    .<BooleanSetting>withEn("Potions: Hide Beacon")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(potions::isEnabled)
    );

    public final BooleanSetting cooldownsRadialRing = addSetting(
            new BooleanSetting("cd_radial", "Кулдауны: круговое кольцо", true)
                    .<BooleanSetting>withEn("Cooldowns: Radial Ring")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(cooldowns::isEnabled)
    );

    public final BooleanSetting sessionShowCombat = addSetting(
            new BooleanSetting("session_combat", "Сессия: K/D и тотемы", true)
                    .<BooleanSetting>withEn("Session: K/D & Totems")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(sessionStats::isEnabled)
    );

    public final BooleanSetting islandShowMedia = addSetting(
            new BooleanSetting("island_media", "Island: статус музыки", true)
                    .<BooleanSetting>withEn("Island: Now Playing")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(dynamicIsland::isEnabled)
    );
    public final BooleanSetting islandShowAlerts = addSetting(
            new BooleanSetting("island_alerts", "Island: алерты боя", true)
                    .<BooleanSetting>withEn("Island: Combat Alerts")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(dynamicIsland::isEnabled)
    );

    public final BooleanSetting mediaShowProgress = addSetting(
            new BooleanSetting("media_progress", "Плеер: прогресс", true)
                    .<BooleanSetting>withEn("Media: Progress Bar")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showMediaPlayer::isEnabled)
    );
    public final BooleanSetting mediaShowEqualizer = addSetting(
            new BooleanSetting("media_eq", "Плеер: эквалайзер", true)
                    .<BooleanSetting>withEn("Media: Equalizer")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showMediaPlayer::isEnabled)
    );
    public final BooleanSetting mediaHideWhenPaused = addSetting(
            new BooleanSetting("media_hide_paused", "Плеер: скрывать на паузе", true)
                    .<BooleanSetting>withEn("Media: Hide When Paused")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showMediaPlayer::isEnabled)
    );

    public final ModeSetting itemCounterLayout = addSetting(
            new ModeSetting("ic_layout", "Счётчик: раскладка", "Горизонтально",
                    "Горизонтально", "Вертикально", "Сетка")
                    .withEnOptions("Horizontal", "Vertical", "Grid")
                    .<ModeSetting>withEn("Item Counter: Layout")
                    .<ModeSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showItemCounter::isEnabled)
    );
    public final ModeSetting itemCounterPreset = addSetting(
            new ModeSetting("ic_preset", "Счётчик: набор", "1.21 Mace",
                    "1.21 Mace", "Crystal", "SMP")
                    .<ModeSetting>withEn("Item Counter: Preset")
                    .<ModeSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showItemCounter::isEnabled)
    );
    public final BooleanSetting itemCounterHideZero = addSetting(
            new BooleanSetting("ic_hide_zero", "Счётчик: скрывать пустые", true)
                    .<BooleanSetting>withEn("Item Counter: Hide Zero")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showItemCounter::isEnabled)
    );
    public final NumberSetting itemCounterLowThreshold = addSetting(
            new NumberSetting("ic_low_thresh", "Счётчик: порог тревоги", 4.0, 1.0, 16.0, 1.0)
                    .<NumberSetting>withEn("Item Counter: Low Stock")
                    .<NumberSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showItemCounter::isEnabled)
    );

    public final BooleanSetting clock24h = addSetting(
            new BooleanSetting("cm_24h", "Часы: 24-часовой формат", true)
                    .<BooleanSetting>withEn("Clock: 24-Hour Format")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showClockMemory::isEnabled)
    );
    public final BooleanSetting clockShowMcDay = addSetting(
            new BooleanSetting("cm_mc_day", "Часы: день мира", true)
                    .<BooleanSetting>withEn("Clock: MC Day")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showClockMemory::isEnabled)
    );
    public final BooleanSetting clockShowRam = addSetting(
            new BooleanSetting("cm_ram", "Часы: память JVM", true)
                    .<BooleanSetting>withEn("Clock: JVM RAM")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showClockMemory::isEnabled)
    );
    public final BooleanSetting clockShowTps = addSetting(
            new BooleanSetting("cm_tps", "Часы: TPS сервера", true)
                    .<BooleanSetting>withEn("Clock: Server TPS")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showClockMemory::isEnabled)
    );

    public final KeybindSetting stopwatchToggleKey = addSetting(
            new KeybindSetting("sw_toggle_key", "Секундомер: старт/пауза", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Stopwatch: Start/Pause")
                    .<KeybindSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showStopwatch::isEnabled)
    );
    public final KeybindSetting stopwatchResetKey = addSetting(
            new KeybindSetting("sw_reset_key", "Секундомер: сброс", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Stopwatch: Reset")
                    .<KeybindSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showStopwatch::isEnabled)
    );
    public final BooleanSetting stopwatchShowMillis = addSetting(
            new BooleanSetting("sw_millis", "Секундомер: миллисекунды", true)
                    .<BooleanSetting>withEn("Stopwatch: Millis")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showStopwatch::isEnabled)
    );
    public final BooleanSetting stopwatchAutoHideZero = addSetting(
            new BooleanSetting("sw_autohide", "Секундомер: скрывать на 00:00", true)
                    .<BooleanSetting>withEn("Stopwatch: Auto-Hide Zero")
                    .<BooleanSetting>withGroup("Настройки виджетов", "Widget Options")
                    .visibleIf(showStopwatch::isEnabled)
    );

    // --- Per-Widget Scales (strictly gated by widget toggle) ---
    public final NumberSetting scaleWatermark = addSetting(
            new NumberSetting("scale_watermark", "Масштаб: Знак", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Watermark")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(watermark::isEnabled)
    );
    public final NumberSetting scaleCoords = addSetting(
            new NumberSetting("scale_coords", "Масштаб: Коорд", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Coords")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(coords::isEnabled)
    );
    public final NumberSetting scaleKeystrokes = addSetting(
            new NumberSetting("scale_keystrokes", "Масштаб: Keystrokes", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Keystrokes")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(keystrokes::isEnabled)
    );
    public final NumberSetting scaleArmor = addSetting(
            new NumberSetting("scale_armor", "Масштаб: Броня", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Armor")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(armor::isEnabled)
    );
    public final NumberSetting scaleArrayList = addSetting(
            new NumberSetting("scale_arraylist", "Масштаб: Список", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: ArrayList")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(arrayList::isEnabled)
    );
    public final NumberSetting scaleTarget = addSetting(
            new NumberSetting("scale_target", "Масштаб: Цель", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Target")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
    );
    public final NumberSetting scalePotions = addSetting(
            new NumberSetting("scale_potions", "Масштаб: Зелья", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Potions")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(potions::isEnabled)
    );
    public final NumberSetting scaleRadar = addSetting(
            new NumberSetting("scale_radar", "Масштаб: Радар", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Radar")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(radar::isEnabled)
    );
    public final NumberSetting scaleStats = addSetting(
            new NumberSetting("scale_stats", "Масштаб: Статус", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Stats")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(stats::isEnabled)
    );
    public final NumberSetting scaleCompass = addSetting(
            new NumberSetting("scale_compass", "Масштаб: Компас", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Compass")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(compass::isEnabled)
    );
    public final NumberSetting scaleSpeedometer = addSetting(
            new NumberSetting("scale_speed", "Масштаб: Спидометр", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Speedometer")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(speedometer::isEnabled)
    );
    public final NumberSetting scaleFpsPing = addSetting(
            new NumberSetting("scale_fps_ping", "Масштаб: FPS/пинг", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: FPS/Ping")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(fpsPing::isEnabled)
    );
    public final NumberSetting scaleInventory = addSetting(
            new NumberSetting("scale_inventory", "Масштаб: Инвентарь", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Inventory")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(inventory::isEnabled)
    );
    public final NumberSetting scaleArmorPro = addSetting(
            new NumberSetting("scale_armor_pro", "Масштаб: Броня Pro", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Armor Pro")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(armorPro::isEnabled)
    );
    public final NumberSetting scaleCooldowns = addSetting(
            new NumberSetting("scale_cooldowns", "Масштаб: Кулдауны", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Cooldowns")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(cooldowns::isEnabled)
    );
    public final NumberSetting scaleHotkeys = addSetting(
            new NumberSetting("scale_hotkeys", "Масштаб: Бинды", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Hotkeys")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(hotkeys::isEnabled)
    );
    public final NumberSetting scaleDynamicIsland = addSetting(
            new NumberSetting("scale_dynamic_island", "Масштаб: Dynamic Island", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Dynamic Island")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(dynamicIsland::isEnabled)
    );
    public final NumberSetting scaleSessionStats = addSetting(
            new NumberSetting("scale_session_stats", "Масштаб: Сессия", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Session")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(sessionStats::isEnabled)
    );
    public final NumberSetting scaleComboCounter = addSetting(
            new NumberSetting("scale_combo", "Масштаб: Комбо", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Combo")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(comboCounter::isEnabled)
    );
    public final NumberSetting scaleMediaPlayer = addSetting(
            new NumberSetting("scale_media_player", "Масштаб: Плеер", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Media Player")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(showMediaPlayer::isEnabled)
    );
    public final NumberSetting scaleItemCounter = addSetting(
            new NumberSetting("scale_item_counter", "Масштаб: Счётчик", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Item Counter")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(showItemCounter::isEnabled)
    );
    public final NumberSetting scaleClockMemory = addSetting(
            new NumberSetting("scale_clock_memory", "Масштаб: Часы/ОЗУ", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Clock & RAM")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(showClockMemory::isEnabled)
    );
    public final NumberSetting scaleStopwatch = addSetting(
            new NumberSetting("scale_stopwatch", "Масштаб: Секундомер", 1.0, 0.6, 2.0, 0.05)
                    .<NumberSetting>withEn("Scale: Stopwatch")
                    .<NumberSetting>withGroup("Масштаб виджетов", "Widget Scales")
                    .visibleIf(showStopwatch::isEnabled)
    );

    public HudModule() {
        super("hud", "HUD", "Информационные виджеты на экране", Category.HUD);
        setEn("HUD", "On-screen informational widgets");
        setEnabled(true);
    }
}
