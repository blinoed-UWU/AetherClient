package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

/**
 * Dynamic Island-inspired top pill displaying live FPS, server/world context,
 * and smoothly expanding with scissor clipping when targeting an entity.
 */
public final class DynamicIslandHud extends HudElement {
    private final HudModule hudModule;
    private float animWidth = 158f;
    private float targetWidth = 158f;

    public DynamicIslandHud(HudModule hudModule) {
        super("dynamic_island", "Dynamic Island", 0.500f, 0.018f);
        setTitleEn("Dynamic Island");
        this.hudModule = hudModule;
        this.width = 158f;
        this.height = 26f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.dynamicIsland.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.dynamicIsland.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleDynamicIsland;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleDynamicIsland.asFloat();
        boolean hasTarget = mc != null && mc.crosshairTarget instanceof EntityHitResult ehr
                && ehr.getEntity() instanceof LivingEntity;
        targetWidth = hasTarget ? 218f : 158f;
        this.width = animWidth;
        this.height = 26f;
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        animWidth += (targetWidth - animWidth) * Math.min(1f, dt * 11f);
        this.width = animWidth;
        long vg = engine.handle();
        float r = height * 0.5f;

        Render2D.drawHudGlass(engine, x, y, width, height, r, screenW, screenH, palette,
                Math.min(0.92f, hudModule.glassOpacity.asFloat() + 0.10f));

        Render2D.pushScissor(vg, x + 2f, y, width - 4f, height);

        Render2D.drawCircle(vg, x + 13f, y + height * 0.5f, 3.0f, palette.primary);

        int fps = mc.getCurrentFps();
        String leftText = "Aether · " + fps + " FPS";
        Render2D.drawTextBold(vg, leftText, x + 22f, y + height * 0.5f, 9.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        if (mc.crosshairTarget instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) {
            String tName = le.getName().getString();
            if (tName.length() > 10) tName = tName.substring(0, 9) + "…";
            String right = String.format(Locale.ROOT, "%s %.0f", tName, le.getHealth());
            Render2D.drawTextBold(vg, right, x + width - 11f, y + height * 0.5f, 9.0f, palette.tertiary,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        } else if (editMode) {
            Render2D.drawText(vg, I18n.tr("Остров", "Island"), x + width - 11f, y + height * 0.5f, 8.4f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        }

        Render2D.popScissor(vg);
    }
}
