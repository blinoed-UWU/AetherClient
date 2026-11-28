package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

/**
 * Apple Dynamic Island-inspired top pill displaying live FPS, server/world context,
 * and expanding smoothly when targeting an entity.
 */
public final class DynamicIslandHud extends HudElement {
    private final HudModule hudModule;
    private float animWidth = 152f;

    public DynamicIslandHud(HudModule hudModule) {
        super("dynamic_island", "Dynamic Island", 0.5f, 0.022f);
        setTitleEn("Dynamic Island");
        this.hudModule = hudModule;
        this.width = 152f;
        this.height = 26f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.dynamicIsland.isEnabled();
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleDynamicIsland.asFloat();
        boolean hasTarget = mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult ehr
                && ehr.getEntity() instanceof net.minecraft.entity.LivingEntity;
        float targetW = hasTarget ? 210f : 156f;
        animWidth += (targetW - animWidth) * 0.2f;
        this.width = animWidth;
        this.height = 26f;
    }

    @Override
    public void render(MinecraftClient mc, NanoVgEngine engine, AetherPalette palette, float x, float y, float screenW, float screenH, boolean editMode, float dt) {
        long vg = engine.handle();
        float r = height * 0.5f;
        Render2D.drawLiquidGlassPanel(engine, x, y, width, height, r, screenW, screenH, palette,
                Math.min(0.92f, hudModule.glassOpacity.asFloat() + 0.12f), -999f, -999f, 0f);

        // Status dot
        Render2D.drawCircle(vg, x + 13f, y + height * 0.5f, 3.2f, palette.primary);

        int fps = mc.getCurrentFps();
        String leftText = "Aether · " + fps + " FPS";
        Render2D.drawTextBold(vg, leftText, x + 22f, y + height * 0.5f, 9.5f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        if (mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult ehr
                && ehr.getEntity() instanceof net.minecraft.entity.LivingEntity le) {
            String hp = String.format("%.0f HP", le.getHealth());
            Render2D.drawTextBold(vg, hp, x + width - 12f, y + height * 0.5f, 9.2f, palette.tertiary,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        } else if (editMode) {
            Render2D.drawText(vg, I18n.tr("Остров", "Island"), x + width - 12f, y + height * 0.5f, 8.5f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        }
    }
}
