package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffects;

/**
 * Pure render-side NoRender module wired via AetherBridge bytecode hooks.
 * Never mutates options.txt and never calls mc.player.setFireTicks(0).
 */
public final class NoRenderModule extends Module {
    public final BooleanSetting hideFire = addSetting(new BooleanSetting("fire", "Скрыть огонь на экране", true).withEn("Hide Fire Overlay"));
    public final NumberSetting lowFireOffset = addSetting(
            new NumberSetting("low_fire", "Опустить огонь (Low Fire)", -0.25, -0.50, 0.0, 0.05)
                    .<NumberSetting>withEn("Low Fire Offset").visibleIf(() -> !hideFire.isEnabled())
    );
    public final BooleanSetting hideHurtCam = addSetting(new BooleanSetting("hurtcam", "Убрать тряску урона", true).withEn("Hide Hurt Cam"));
    public final NumberSetting hurtCamStrength = addSetting(
            new NumberSetting("hurtcam_strength", "Сила тряски урона", 0.0, 0.0, 1.0, 0.1)
                    .<NumberSetting>withEn("Hurt Cam Strength").visibleIf(() -> !hideHurtCam.isEnabled())
    );
    public final BooleanSetting hideTotem = addSetting(new BooleanSetting("totem", "Скрыть анимацию тотема", true).withEn("Hide Totem Pop"));
    public final BooleanSetting hidePumpkin = addSetting(new BooleanSetting("pumpkin", "Скрыть тыкву и снег", true).withEn("Hide Pumpkin & Freeze"));
    public final BooleanSetting hidePortal = addSetting(new BooleanSetting("portal", "Скрыть анимацию портала", true).withEn("Hide Portal Distortion"));
    public final BooleanSetting hideElderGuardian = addSetting(new BooleanSetting("elder_guardian", "Убрать скример Стража", true).withEn("Hide Elder Guardian"));
    public final BooleanSetting hideUnderwater = addSetting(new BooleanSetting("underwater", "Убрать рябь под водой", true).withEn("Clear Underwater"));
    public final BooleanSetting hideBlindness = addSetting(new BooleanSetting("blindness", "Убрать слепоту", true).withEn("Hide Blindness"));
    public final BooleanSetting hideDarkness = addSetting(new BooleanSetting("darkness", "Убрать тьму", true).withEn("Hide Darkness"));
    public final BooleanSetting hideNausea = addSetting(new BooleanSetting("nausea", "Убрать тошноту", true).withEn("Hide Nausea"));
    public final BooleanSetting hideFog = addSetting(new BooleanSetting("fog", "Убрать туман", true).withEn("Hide Fog"));
    public final BooleanSetting hideBossBar = addSetting(new BooleanSetting("bossbar", "Скрыть полосу босса", false).withEn("Hide Boss Bar"));
    public final BooleanSetting hideRain = addSetting(new BooleanSetting("rain", "Убрать дождь", true).withEn("Hide Rain"));
    public final BooleanSetting hideExplosions = addSetting(new BooleanSetting("explosions", "Скрыть вспышки взрывов", true).withEn("Hide Explosion Flash"));
    public final BooleanSetting hideLightning = addSetting(new BooleanSetting("lightning", "Скрыть вспышки молний", true).withEn("Hide Lightning"));
    public final BooleanSetting hideArmorStands = addSetting(new BooleanSetting("armor_stands", "Игнорировать стойки брони", false).withEn("Ignore Armor Stands"));

    public NoRenderModule() {
        super("no_render", "No Render", "Скрывает огонь, анимацию тотема, тряску урона, тыкву, портал, полосу босса и дождь через чистые рендер-хуки", Category.CLIENT);
        setEn("No Render", "Cleanly suppresses fire, totem pop, hurt cam, pumpkin, portal, boss bar, and rain overlays");
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;
        // Pure visual client-side blindness/darkness relief (nausea, fire, hurtcam, rain, portals handled by render hooks)
        if (hideBlindness.isEnabled() && mc.player.hasStatusEffect(StatusEffects.BLINDNESS)) {
            mc.player.removeStatusEffect(StatusEffects.BLINDNESS);
        }
        if (hideDarkness.isEnabled() && mc.player.hasStatusEffect(StatusEffects.DARKNESS)) {
            mc.player.removeStatusEffect(StatusEffects.DARKNESS);
        }
    }
}
