package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;

public final class HitSoundModule extends Module {
    public final ModeSetting sound = addSetting(
            new ModeSetting("sound", "Звук хита", "Glass Tap",
                    "Glass Tap", "Marimba", "Soft Bell", "Bubble", "Crisp Tick", "Chime", "Skeet", "Neverlose", "Minecraft")
                    .withEn("Hit Sound")
    );
    public final NumberSetting volume = addSetting(new NumberSetting("volume", "Громкость", 0.75, 0.1, 1.0, 0.05).withEn("Volume"));
    public final NumberSetting pitch = addSetting(new NumberSetting("pitch", "Высота (Pitch)", 1.0, 0.5, 2.0, 0.05).withEn("Pitch"));
    public final NumberSetting pitchRandomness = addSetting(new NumberSetting("pitch_jitter", "Случайный pitch (±)", 0.06, 0.0, 0.25, 0.02).withEn("Pitch Variance"));
    public final BooleanSetting critBoost = addSetting(new BooleanSetting("crit_boost", "Ярче при крит-ударе", true).withEn("Crit Pitch Boost"));

    public HitSoundModule() {
        super("hit_sound", "Звук удара", "Чистый студийный щелчок или мягкий звон при попадании по сущности", Category.PLAYER);
        setEn("Hit Sound", "Crisp studio acoustic feedback upon landing hits");
    }

    @Override
    public String getDisplaySuffix() {
        return sound.getValue();
    }
}
