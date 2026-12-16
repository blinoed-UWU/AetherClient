package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Zero-flicker client-side weather control powered by World.getRainGradient / getThunderGradient hooks.
 */
public final class WeatherModule extends Module {
    public final ModeSetting mode = addSetting(
            new ModeSetting("mode", "Тип погоды", "Чисто",
                    "Чисто", "Дождь", "Гроза", "Снег", "Снегопад везде")
                    .withEn("Weather Type")
    );
    public final NumberSetting rainStrength = addSetting(new NumberSetting("rain", "Интенсивность дождя", 1.0, 0.1, 1.0, 0.05).withEn("Rain Strength"));
    public final NumberSetting thunderStrength = addSetting(new NumberSetting("thunder", "Интенсивность грозы", 1.0, 0.1, 1.0, 0.05).withEn("Thunder Strength"));
    public final BooleanSetting disableLightningFlash = addSetting(new BooleanSetting("no_flash", "Убрать ослепление от молний", true).withEn("Disable Lightning Flash"));
    public final BooleanSetting disableThunderSound = addSetting(new BooleanSetting("mute_thunder", "Заглушить раскаты грома", false).withEn("Mute Thunder Sound"));
    public final NumberSetting rainVolume = addSetting(new NumberSetting("rain_vol", "Громкость звуков дождя", 0.75, 0.0, 1.0, 0.05).withEn("Rain Sound Volume"));
    public final BooleanSetting snowflakesEverywhere = addSetting(new BooleanSetting("snow_everywhere", "Снег во всех биомах", false).withEn("Snow in All Biomes"));
    public final NumberSetting snowDensity = addSetting(new NumberSetting("snow_density", "Плотность снежинок", 1.2, 0.5, 4.0, 0.1).withEn("Snow Density"));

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
        return 0f; // Clear / Snowfall everywhere suppresses rain particles cleanly
    }

    @Override
    public String getDisplaySuffix() {
        return mode.getValue();
    }
}
