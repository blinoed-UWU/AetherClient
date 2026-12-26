package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class KillEffectModule extends Module {
    public final ModeSetting effectType = addSetting(
            new ModeSetting("effect", "Тип эффекта", "Молния",
                    "Молния", "Взрывная волна", "Ангельские крылья", "Кровавый всплеск", "Череп души", "Все сразу")
                    .withEnOptions("Lightning", "Shockwave", "Angel Wings", "Crimson Burst", "Soul Skull", "All Effects")
                    .<ModeSetting>withEn("Effect Type")
                    .<ModeSetting>withGroup("Эффект", "Effect")
    );
    public final ModeSetting soundEffect = addSetting(
            new ModeSetting("sound", "Звук при убийстве", "Громовой раскат",
                    "Громовой раскат", "Колокол", "Колокольный перезвон", "Взрыв", "Без звука")
                    .withEnOptions("Thunderclap", "Bell", "Chime", "Explosion", "Silent")
                    .<ModeSetting>withEn("Kill Sound")
                    .<ModeSetting>withGroup("Эффект", "Effect")
    );
    public final ColorSetting color = addSetting(
            new ColorSetting("color", "Цвет эффекта", 0xFF60A5FA)
                    .<ColorSetting>withEn("Effect Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final ColorSetting secondaryColor = addSetting(
            new ColorSetting("sec_color", "Второй цвет", 0xFFEC4899)
                    .<ColorSetting>withEn("Secondary Color")
                    .<ColorSetting>withGroup("Цвета", "Colors")
    );
    public final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Масштаб эффекта", 1.2, 0.5, 3.0, 0.1)
                    .<NumberSetting>withEn("Effect Scale")
                    .<NumberSetting>withGroup("Параметры", "Tuning")
    );
    public final NumberSetting duration = addSetting(
            new NumberSetting("duration", "Длительность (с)", 1.2, 0.4, 3.0, 0.1)
                    .<NumberSetting>withEn("Duration (s)")
                    .<NumberSetting>withGroup("Параметры", "Tuning")
    );
    public final BooleanSetting screenShake = addSetting(
            new BooleanSetting("screen_shake", "Тряска экрана", false)
                    .<BooleanSetting>withEn("Screen Shake")
                    .<BooleanSetting>withGroup("Параметры", "Tuning")
    );
    public final BooleanSetting glow = addSetting(
            new BooleanSetting("glow", "Неоновый ореол", true)
                    .<BooleanSetting>withEn("Glow Halo")
                    .<BooleanSetting>withGroup("Цвета", "Colors")
    );

    public KillEffectModule() {
        super("kill_effect", "Эффект убийства", "Зрелищный визуальный спецэффект и звук при ликвидации цели", Category.PLAYER);
        setEn("Kill Effect", "Spectacular visual kill effect (lightning, shockwave, wings) and sound on kill");
    }

    @Override
    public String getDisplaySuffix() {
        return effectType.getDisplayValue();
    }
}
