package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Zero-flicker client-side weather control powered by World.getRainGradient / getThunderGradient hooks.
 */
public final class WeatherModule extends Module {
    public final ModeSetting mode = addSetting(
            new ModeSetting("mode", "Тип погоды", "Чисто",
                    "Чисто", "Дождь", "Гроза", "Снег", "Снегопад везде")
                    .withEnOptions("Clear", "Rain", "Thunder", "Snow", "Snow Everywhere")
                    .<ModeSetting>withEn("Weather Type")
                    .<ModeSetting>withGroup("Погода", "Weather")
    );
    public final NumberSetting rainStrength = addSetting(
            new NumberSetting("rain", "Интенсивность дождя", 1.0, 0.1, 1.0, 0.05)
                    .<NumberSetting>withEn("Rain Strength")
                    .<NumberSetting>withGroup("Погода", "Weather")
    );
    public final NumberSetting thunderStrength = addSetting(
            new NumberSetting("thunder", "Интенсивность грозы", 1.0, 0.1, 1.0, 0.05)
                    .<NumberSetting>withEn("Thunder Strength")
                    .<NumberSetting>withGroup("Погода", "Weather")
    );
    public final BooleanSetting disableLightningFlash = addSetting(
            new BooleanSetting("no_flash", "Убрать ослепление от молний", true)
                    .<BooleanSetting>withEn("Disable Lightning Flash")
                    .<BooleanSetting>withGroup("Погода", "Weather")
    );
    public final BooleanSetting disableThunderSound = addSetting(
            new BooleanSetting("mute_thunder", "Заглушить раскаты грома", false)
                    .<BooleanSetting>withEn("Mute Thunder Sound")
                    .<BooleanSetting>withGroup("Звуки", "Audio")
    );
    public final BooleanSetting disableRainSound = addSetting(
            new BooleanSetting("mute_rain", "Заглушить звук дождя", false)
                    .<BooleanSetting>withEn("Mute Rain Sound")
                    .<BooleanSetting>withGroup("Звуки", "Audio")
    );
    public final NumberSetting rainVolume = addSetting(
            new NumberSetting("rain_vol", "Громкость звуков дождя", 0.75, 0.0, 1.0, 0.05)
                    .<NumberSetting>withEn("Rain Sound Volume")
                    .<NumberSetting>withGroup("Звуки", "Audio")
                    .visibleIf(() -> !disableRainSound.isEnabled())
    );
    public final BooleanSetting snowflakesEverywhere = addSetting(
            new BooleanSetting("snow_everywhere", "Снег во всех биомах", false)
                    .<BooleanSetting>withEn("Snow in All Biomes")
                    .<BooleanSetting>withGroup("Снегопад", "Snowfall")
    );
    public final NumberSetting snowDensity = addSetting(
            new NumberSetting("snow_density", "Плотность снежинок", 1.2, 0.5, 4.0, 0.1)
                    .<NumberSetting>withEn("Snow Density")
                    .<NumberSetting>withGroup("Снегопад", "Snowfall")
    );
    public final NumberSetting snowSpeed = addSetting(
            new NumberSetting("snow_speed", "Скорость падения снега", 1.0, 0.3, 3.0, 0.1)
                    .<NumberSetting>withEn("Snow Fall Speed")
                    .<NumberSetting>withGroup("Снегопад", "Snowfall")
    );
    public final ColorSetting snowColor = addSetting(
            new ColorSetting("snow_color", "Оттенок снежинок", 0xFFEAF4FF)
                    .<ColorSetting>withEn("Snowflake Tint")
                    .<ColorSetting>withGroup("Снегопад", "Snowfall")
    );

    public WeatherModule() {
        super("weather", "Погода", "Клиентский контроль погоды без мерцания: ясное небо, дождь, гроза и снегопад", Category.WORLD);
        setEn("Weather", "Zero-flicker client-side weather control: clear sky, rain, thunder, and snowfall");
    }

    public boolean wantsSnowOverlay() {
        if (!isEnabled()) return false;
        String m = mode.getValue();
        return "Снег".equals(m) || "Снегопад везде".equals(m) || snowflakesEverywhere.isEnabled();
    }

    public float modifyGradient(boolean thunder, float original) {
        if (!isEnabled()) return original;
        String m = mode.getValue();
        if (thunder) {
            if ("Гроза".equals(m)) {
                return disableLightningFlash.isEnabled() ? 0f : thunderStrength.asFloat();
            }
            return 0f;
        }
        if ("Дождь".equals(m) || "Гроза".equals(m)) {
            return rainStrength.asFloat();
        }
        return 0f;
    }

    @Override
    public String getDisplaySuffix() {
        return mode.getDisplayValue();
    }
}
