package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.KeybindSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import org.lwjgl.glfw.GLFW;

public final class ClickGuiModule extends Module {
    public final ModeSetting language = addSetting(
            new ModeSetting("language", "Язык", "RU", "RU", "EN")
                    .<ModeSetting>withEn("Language")
                    .<ModeSetting>withGroup("Язык и тема", "Language & Theme")
    );
    public final BooleanSetting syncTheme = addSetting(
            new BooleanSetting("sync_theme", "Тема из лаунчера", true)
                    .<BooleanSetting>withEn("Sync Launcher Theme")
                    .<BooleanSetting>withGroup("Язык и тема", "Language & Theme")
                    .<BooleanSetting>withDesc("Автоматически подтягивает акцент и режим Dark/Light из AetherLauncher", "Automatically syncs accent color and Dark/Light mode from AetherLauncher")
    );
    public final ModeSetting themePreset = addSetting(
            new ModeSetting("theme_preset", "Пресет темы", "Custom",
                    "Custom", "Obsidian Violet", "Glacier Cyan", "Sakura Quartz",
                    "Emerald Moss", "Amber Dusk", "Monochrome Frost")
                    .withRuOptions("Свой цвет", "Обсидиан Фиолет", "Ледник Циан", "Сакура Кварц",
                            "Изумрудный Мох", "Янтарный Закат", "Монохром Иней")
                    .<ModeSetting>withEn("Theme Preset")
                    .<ModeSetting>withGroup("Язык и тема", "Language & Theme")
                    .<ModeSetting>withDesc("Фирменные цветовые палитры интерфейса", "Curated signature theme palettes for ClickGUI and HUD")
                    .visibleIf(() -> !syncTheme.isEnabled())
    );
    public final ModeSetting glassMaterial = addSetting(
            new ModeSetting("glass_material", "Материал поверхности", "Liquid Glass",
                    "Liquid Glass", "Frosted Matte", "OLED Dark")
                    .withRuOptions("Жидкое стекло", "Матовое стекло", "OLED Тёмный")
                    .<ModeSetting>withEn("Glass Material")
                    .<ModeSetting>withGroup("Поверхность и масштаб", "Surface & Scale")
                    .<ModeSetting>withDesc("Фактура стеклянных панелей: Liquid Glass, Frosted Matte или глубокий OLED", "Surface shader feel: Liquid Glass, Frosted Matte, or deep OLED Dark")
    );
    public final BooleanSetting darkMode = addSetting(
            new BooleanSetting("dark_mode", "Тёмная тема", true)
                    .<BooleanSetting>withEn("Dark Mode")
                    .<BooleanSetting>withGroup("Язык и тема", "Language & Theme")
                    .visibleIf(() -> !syncTheme.isEnabled())
    );
    public final ColorSetting accentColor = addSetting(
            new ColorSetting("accent_color", "Акцентный цвет", 0xFF7C5CFF)
                    .<ColorSetting>withEn("Accent Color")
                    .<ColorSetting>withGroup("Язык и тема", "Language & Theme")
                    .visibleIf(() -> !syncTheme.isEnabled() && "Custom".equals(themePreset.getValue()))
    );
    public final NumberSetting guiScale = addSetting(
            new NumberSetting("gui_scale", "Масштаб меню", 1.0, 0.70, 1.65, 0.05)
                    .<NumberSetting>withEn("Menu Scale")
                    .<NumberSetting>withGroup("Поверхность и масштаб", "Surface & Scale")
    );
    public final NumberSetting blurRadius = addSetting(
            new NumberSetting("blur_radius", "Размытие фона", 10.0, 0.0, 18.0, 0.5)
                    .<NumberSetting>withEn("Blur Radius")
                    .<NumberSetting>withGroup("Поверхность и масштаб", "Surface & Scale")
    );
    public final NumberSetting glassOpacity = addSetting(
            new NumberSetting("glass_opacity", "Плотность стекла", 0.78, 0.35, 0.94, 0.02)
                    .<NumberSetting>withEn("Glass Opacity")
                    .<NumberSetting>withGroup("Поверхность и масштаб", "Surface & Scale")
    );
    public final NumberSetting cornerRadius = addSetting(
            new NumberSetting("corner_radius", "Скругление", 14.0, 8.0, 22.0, 1.0)
                    .<NumberSetting>withEn("Corner Radius")
                    .<NumberSetting>withGroup("Поверхность и масштаб", "Surface & Scale")
    );
    public final BooleanSetting uiSounds = addSetting(
            new BooleanSetting("ui_sounds", "Звуки интерфейса", true)
                    .<BooleanSetting>withEn("UI Sounds")
                    .<BooleanSetting>withGroup("Звуки и управление", "Audio & Controls")
    );
    public final NumberSetting soundVolume = addSetting(
            new NumberSetting("sound_volume", "Громкость звуков", 0.45, 0.05, 1.0, 0.05)
                    .<NumberSetting>withEn("Sound Volume")
                    .<NumberSetting>withGroup("Звуки и управление", "Audio & Controls")
                    .visibleIf(uiSounds::isEnabled)
    );
    public final BooleanSetting middleClickFriend = addSetting(
            new BooleanSetting("mmb_friend", "СКМ — друг по игроку", true)
                    .<BooleanSetting>withEn("Middle-Click Friend")
                    .<BooleanSetting>withGroup("Звуки и управление", "Audio & Controls")
    );
    public final KeybindSetting panicKey = addSetting(
            new KeybindSetting("panic_key", "Клавиша анхука (паника)", GLFW.GLFW_KEY_UNKNOWN)
                    .<KeybindSetting>withEn("Panic / Unhook Key")
                    .<KeybindSetting>withGroup("Звуки и управление", "Audio & Controls")
    );

    public ClickGuiModule() {
        super("clickgui", "Меню", "Главное окно настроек и редактор HUD", Category.CLIENT, GLFW.GLFW_KEY_RIGHT_SHIFT);
        setEn("ClickGUI", "Main settings window and HUD editor");
    }

    public int resolveThemeSeedArgb() {
        return switch (themePreset.getValue()) {
            case "Obsidian Violet" -> 0xFF7C5CFF;
            case "Glacier Cyan" -> 0xFF38BDF8;
            case "Sakura Quartz" -> 0xFFF472B6;
            case "Emerald Moss" -> 0xFF10B981;
            case "Amber Dusk" -> 0xFFF59E0B;
            case "Monochrome Frost" -> 0xFFD4D8E4;
            default -> accentColor.getValue();
        };
    }
}
