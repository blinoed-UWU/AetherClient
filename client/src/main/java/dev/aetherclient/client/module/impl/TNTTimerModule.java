package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

/**
 * Displays a crisp countdown timer badge and optional 3D blast radius ring
 * above primed TNT entities and swelling creepers.
 */
public final class TNTTimerModule extends Module {
    public final BooleanSetting showCreepers = addSetting(new BooleanSetting("creepers", "Таймер криперов", true).withEn("Show Creepers"));
    public final BooleanSetting showBlastRing = addSetting(new BooleanSetting("blast_ring", "Кольцо зоны взрыва", true).withEn("Blast Radius Ring"));
    public final BooleanSetting showProgressRing = addSetting(new BooleanSetting("progress_ring", "Кольцо прогресса", true).withEn("Fuse Progress Arc"));
    public final ModeSetting decimals = addSetting(new ModeSetting("decimals", "Точность", "0.01s", "0.1s", "0.01s").withEn("Precision"));
    public final NumberSetting maxDistance = addSetting(new NumberSetting("max_dist", "Макс. дистанция", 48.0, 8.0, 96.0, 4.0).withEn("Max Distance"));
    public final NumberSetting scale = addSetting(new NumberSetting("scale", "Масштаб", 1.0, 0.7, 1.6, 0.05).withEn("Scale"));

    public TNTTimerModule() {
        super("tnt_timer", "Таймер ТНТ", "Обратный отсчёт до взрыва над подожжённым ТНТ и криперами с радиусом поражения", Category.HUD);
        setEn("TNT Timer", "Floating fuse countdown and blast radius indicator above primed TNT and creepers");
    }
}
