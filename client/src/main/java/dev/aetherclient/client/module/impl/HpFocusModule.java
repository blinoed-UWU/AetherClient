package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Compact HP & absorption indicator rendered near the crosshair for targets or low HP.
 */
public final class HpFocusModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль индикатора", "Пилюля", "Пилюля", "Дуга").withEn("Indicator Style")
    );
    public final BooleanSetting showOnTarget = addSetting(new BooleanSetting("on_target", "Здоровье цели", true).withEn("Show Target HP"));
    public final BooleanSetting showOwnLowHp = addSetting(new BooleanSetting("own_low_hp", "Своё при низком HP", true).withEn("Show Own Low HP"));
    public final NumberSetting lowHpThreshold = addSetting(new NumberSetting("low_hp", "Порог низкого HP", 10.0, 4.0, 16.0, 1.0).withEn("Low HP Threshold"));
    public final NumberSetting offsetY = addSetting(new NumberSetting("offset_y", "Отступ от прицела", 22.0, 12.0, 48.0, 2.0).withEn("Crosshair Offset Y"));
    public final NumberSetting opacity = addSetting(new NumberSetting("opacity", "Прозрачность", 0.78, 0.3, 0.95, 0.05).withEn("Opacity"));

    public HpFocusModule() {
        super("hp_focus", "HP Фокус", "Аккуратный индикатор здоровья цели или низкого HP прямо под прицелом", Category.PLAYER);
        setEn("HP Focus", "Clean Liquid Glass health indicator beneath the crosshair for targets or low HP");
    }
}
