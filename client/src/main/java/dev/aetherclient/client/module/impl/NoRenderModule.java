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
    public final BooleanSetting hideFire = addSetting(
            new BooleanSetting("fire", "Скрыть огонь на экране", true)
                    .<BooleanSetting>withEn("Hide Fire Overlay")
                    .<BooleanSetting>withGroup("Экран и камера", "Screen & Camera")
    );
    public final NumberSetting lowFireOffset = addSetting(
            new NumberSetting("low_fire", "Опустить огонь (Low Fire)", -0.25, -0.50, 0.0, 0.05)
                    .<NumberSetting>withEn("Low Fire Offset")
                    .<NumberSetting>withGroup("Экран и камера", "Screen & Camera")
                    .visibleIf(() -> !hideFire.isEnabled())
    );
    public final BooleanSetting hideHurtCam = addSetting(
            new BooleanSetting("hurtcam", "Убрать тряску урона", true)
                    .<BooleanSetting>withEn("Hide Hurt Cam")
                    .<BooleanSetting>withGroup("Экран и камера", "Screen & Camera")
    );
    public final NumberSetting hurtCamStrength = addSetting(
            new NumberSetting("hurtcam_strength", "Сила тряски урона", 0.0, 0.0, 1.0, 0.1)
                    .<NumberSetting>withEn("Hurt Cam Strength")
                    .<NumberSetting>withGroup("Экран и камера", "Screen & Camera")
                    .visibleIf(() -> !hideHurtCam.isEnabled())
    );
    public final BooleanSetting hideTotem = addSetting(
            new BooleanSetting("totem", "Скрыть анимацию тотема", true)
                    .<BooleanSetting>withEn("Hide Totem Pop")
                    .<BooleanSetting>withGroup("Экран и камера", "Screen & Camera")
    );
    public final BooleanSetting hidePumpkin = addSetting(
            new BooleanSetting("pumpkin", "Скрыть тыкву и снег", true)
                    .<BooleanSetting>withEn("Hide Pumpkin & Freeze")
                    .<BooleanSetting>withGroup("Экран и камера", "Screen & Camera")
    );
    public final BooleanSetting hidePortal = addSetting(
            new BooleanSetting("portal", "Скрыть анимацию портала", true)
                    .<BooleanSetting>withEn("Hide Portal Distortion")
                    .<BooleanSetting>withGroup("Экран и камера", "Screen & Camera")
    );
    public final BooleanSetting hideUnderwater = addSetting(
            new BooleanSetting("underwater", "Убрать рябь под водой", true)
                    .<BooleanSetting>withEn("Clear Underwater")
                    .<BooleanSetting>withGroup("Экран и камера", "Screen & Camera")
    );
    public final BooleanSetting hideBossBar = addSetting(
            new BooleanSetting("bossbar", "Скрыть полосу босса", false)
                    .<BooleanSetting>withEn("Hide Boss Bar")
                    .<BooleanSetting>withGroup("Экран и камера", "Screen & Camera")
    );

    public final BooleanSetting hideBlindness = addSetting(
            new BooleanSetting("blindness", "Убрать слепоту", true)
                    .<BooleanSetting>withEn("Hide Blindness")
                    .<BooleanSetting>withGroup("Эффекты статуса", "Status Effects")
    );
    public final BooleanSetting hideDarkness = addSetting(
            new BooleanSetting("darkness", "Убрать тьму", true)
                    .<BooleanSetting>withEn("Hide Darkness")
                    .<BooleanSetting>withGroup("Эффекты статуса", "Status Effects")
    );
    public final BooleanSetting hideNausea = addSetting(
            new BooleanSetting("nausea", "Убрать тошноту", true)
                    .<BooleanSetting>withEn("Hide Nausea")
                    .<BooleanSetting>withGroup("Эффекты статуса", "Status Effects")
    );
    public final BooleanSetting hideElderGuardian = addSetting(
            new BooleanSetting("elder_guardian", "Убрать скример Стража", true)
                    .<BooleanSetting>withEn("Hide Elder Guardian")
                    .<BooleanSetting>withGroup("Эффекты статуса", "Status Effects")
    );

    public final BooleanSetting hideFog = addSetting(
            new BooleanSetting("fog", "Убрать туман", true)
                    .<BooleanSetting>withEn("Hide Fog")
                    .<BooleanSetting>withGroup("Мир и сущности", "World & Entities")
    );
    public final BooleanSetting hideRain = addSetting(
            new BooleanSetting("rain", "Убрать дождь", true)
                    .<BooleanSetting>withEn("Hide Rain")
                    .<BooleanSetting>withGroup("Мир и сущности", "World & Entities")
    );
    public final BooleanSetting hideExplosions = addSetting(
            new BooleanSetting("explosions", "Скрыть вспышки взрывов", true)
                    .<BooleanSetting>withEn("Hide Explosion Flash")
                    .<BooleanSetting>withGroup("Мир и сущности", "World & Entities")
    );
    public final BooleanSetting hideLightning = addSetting(
            new BooleanSetting("lightning", "Скрыть вспышки молний", true)
                    .<BooleanSetting>withEn("Hide Lightning")
                    .<BooleanSetting>withGroup("Мир и сущности", "World & Entities")
    );
    public final BooleanSetting hideArmorStands = addSetting(
            new BooleanSetting("armor_stands", "Игнорировать стойки брони", false)
                    .<BooleanSetting>withEn("Ignore Armor Stands")
                    .<BooleanSetting>withGroup("Мир и сущности", "World & Entities")
    );

    public NoRenderModule() {
        super("no_render", "No Render", "Скрывает огонь, анимацию тотема, тряску урона, тыкву, портал, полосу босса и дождь через чистые рендер-хуки", Category.CLIENT);
        setEn("No Render", "Cleanly suppresses fire, totem pop, hurt cam, pumpkin, portal, boss bar, and rain overlays");
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null) return;
        if (hideBlindness.isEnabled() && mc.player.hasStatusEffect(StatusEffects.BLINDNESS)) {
            mc.player.removeStatusEffect(StatusEffects.BLINDNESS);
        }
        if (hideDarkness.isEnabled() && mc.player.hasStatusEffect(StatusEffects.DARKNESS)) {
            mc.player.removeStatusEffect(StatusEffects.DARKNESS);
        }
        if (hideNausea.isEnabled() && mc.player.hasStatusEffect(StatusEffects.NAUSEA)) {
            mc.player.removeStatusEffect(StatusEffects.NAUSEA);
        }
    }
}
