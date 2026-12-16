package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * AppleSkin-style saturation bar, exhaustion indicator, and held-food restore preview.
 */
public final class SaturationOverlayModule extends Module {
    public final BooleanSetting showSaturationBar = addSetting(new BooleanSetting("sat_bar", "Полоса насыщения", true).withEn("Saturation Bar"));
    public final BooleanSetting showFoodPreview = addSetting(new BooleanSetting("food_preview", "Превью еды в руке", true).withEn("Held Food Preview"));
    public final BooleanSetting showNumericBadge = addSetting(new BooleanSetting("numeric", "Числовые значения", true).withEn("Numeric Values"));
    public final NumberSetting pulseSpeed = addSetting(new NumberSetting("pulse_speed", "Скорость пульсации", 1.6, 0.5, 3.5, 0.1).withEn("Pulse Speed"));
    public final ColorSetting color = addSetting(new ColorSetting("color", "Цвет насыщения", 0xFFFBBF24).withEn("Saturation Color"));

    public SaturationOverlayModule() {
        super("saturation_overlay", "Насыщение и еда", "Показывает уровень скрытого насыщения и сколько восстановит еда в руке", Category.HUD);
        setEn("Saturation Overlay", "Displays hidden saturation bar and held food hunger/saturation restoration preview");
    }
}
