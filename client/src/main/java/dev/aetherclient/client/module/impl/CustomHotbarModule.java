package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Liquid Glass hotbar overlay with smoothly sliding active-slot indicator.
 */
public final class CustomHotbarModule extends Module {
    public final ModeSetting style = addSetting(
            new ModeSetting("style", "Стиль хотбара", "Liquid Glass", "Liquid Glass", "Минимал", "Неон").withEn("Hotbar Style")
    );
    public final BooleanSetting smoothSlide = addSetting(new BooleanSetting("smooth_slide", "Плавное скольжение", true).withEn("Smooth Slide"));
    public final NumberSetting slideSpeed = addSetting(new NumberSetting("slide_speed", "Скорость скольжения", 18.0, 6.0, 30.0, 1.0).withEn("Slide Speed"));
    public final NumberSetting opacity = addSetting(new NumberSetting("opacity", "Прозрачность", 0.68, 0.25, 0.92, 0.02).withEn("Opacity"));
    public final NumberSetting cornerRadius = addSetting(new NumberSetting("radius", "Скругление", 11.0, 4.0, 16.0, 1.0).withEn("Corner Radius"));
    public final BooleanSetting showSlotNumbers = addSetting(new BooleanSetting("slot_numbers", "Номера слотов", true).withEn("Slot Numbers"));
    public final ColorSetting accentColor = addSetting(new ColorSetting("accent", "Акцентный цвет", 0xFF7C5CFF).withEn("Accent Color"));

    public CustomHotbarModule() {
        super("custom_hotbar", "Стеклянный хотбар", "Современный Liquid Glass хотбар с плавным скользящим выделением активного слота", Category.HUD);
        setEn("Custom Hotbar", "Liquid Glass hotbar overlay with smoothly sliding active slot highlight");
    }
}
