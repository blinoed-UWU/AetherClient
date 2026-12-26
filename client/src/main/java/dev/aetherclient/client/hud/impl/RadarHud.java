package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

/**
 * Clean circular mini-radar with accurate forward-up orientation, radial rim clamping,
 * rotating N/E/S/W compass bezel, player FOV cone, and color-coded friend/player/hostile markers.
 */
public final class RadarHud extends HudElement {
    private static final String[] DIRS_RU = {"С", "В", "Ю", "З"};
    private static final String[] DIRS_EN = {"N", "E", "S", "W"};
    // World cardinal unit vectors (dx, dz): North (0, -1), East (+1, 0), South (0, +1), West (-1, 0)
    private static final double[][] WORLD_DIRS = {{0.0, -1.0}, {1.0, 0.0}, {0.0, 1.0}, {-1.0, 0.0}};

    private final HudModule hudModule;
    private ModuleManager moduleManager;

    public RadarHud(HudModule hudModule) {
        super("radar", "Мини-радар", 0.012f, 0.305f);
        setTitleEn("Mini Radar");
        this.hudModule = hudModule;
        this.width = 108f;
        this.height = 108f;
    }

    public void setModuleManager(ModuleManager mm) {
        this.moduleManager = mm;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.radar.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.radar.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleRadar;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.width = 108f;
        this.height = 108f;
        this.elementScale = hudModule.scaleRadar.asFloat();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        this.width = 108f;
        this.height = 108f;
        long vg = engine.handle();
        float radius = width * 0.5f;
        float cx = x + radius;
        float cy = y + radius;

        // True circular Liquid Glass dial
        Render2D.drawHudGlass(engine, x, y, width, height, radius, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        float plotR = radius - 11f;
        float maxDotR = plotR - 1.8f;
        float range = 48f;

        // Concentric rings & crosshairs
        int gridCol = AetherPalette.withAlpha(palette.outline, 70);
        Render2D.drawRing(vg, cx, cy, plotR, 0.75f, gridCol);
        Render2D.drawRing(vg, cx, cy, plotR * 0.5f, 0.7f, AetherPalette.withAlpha(palette.outline, 48));
        Render2D.drawLine(vg, cx - plotR, cy, cx + plotR, cy, 0.65f, AetherPalette.withAlpha(palette.outline, 52));
        Render2D.drawLine(vg, cx, cy - plotR, cx, cy + plotR, 0.65f, AetherPalette.withAlpha(palette.outline, 52));

        // Subtle player FOV cone pointing forward (up, -Y)
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor coneCol = NanoVgEngine.argbToNvg(AetherPalette.withAlpha(palette.primary, 28), NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, cx, cy);
            NanoVG.nvgArc(vg, cx, cy, plotR, (float) (-Math.PI * 0.5 - 0.52), (float) (-Math.PI * 0.5 + 0.52), NanoVG.NVG_CW);
            NanoVG.nvgClosePath(vg);
            NanoVG.nvgFillColor(vg, coneCol);
            NanoVG.nvgFill(vg);
        }

        float yawDeg = mc.player != null ? mc.player.getYaw() : 0f;
        double yawRad = Math.toRadians(yawDeg);
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);

        // Rotating perimeter N/E/S/W ticks with forward = -Y (up) and right = +X
        float labelR = radius - 5.5f;
        for (int i = 0; i < 4; i++) {
            double rx = -(WORLD_DIRS[i][0] * cos + WORLD_DIRS[i][1] * sin);
            double ry = WORLD_DIRS[i][0] * sin - WORLD_DIRS[i][1] * cos;
            float lx = cx + (float) rx * labelR;
            float ly = cy + (float) ry * labelR;
            boolean isNorth = (i == 0);
            Render2D.drawTextBold(vg, I18n.tr(DIRS_RU[i], DIRS_EN[i]), lx, ly, 7.0f,
                    isNorth ? palette.primary : AetherPalette.withAlpha(palette.onSurfaceVariant, 190),
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        }

        // Entity markers with radial edge clamping (distant markers clamp to rim with slight dim)
        ModuleManager mm = this.moduleManager;
        if (mm == null && AetherClientMain.getInstance() != null) {
            mm = AetherClientMain.getInstance().getModuleManager();
        }
        if (mc.player != null && mc.world != null) {
            float tickDelta = mc.getRenderTickCounter() != null ? mc.getRenderTickCounter().getTickProgress(true) : 1f;
            Vec3d selfPos = mc.player.getLerpedPos(tickDelta);
            FriendsManager fm = FriendsManager.get();
            for (Entity e : mc.world.getEntities()) {
                if (e == mc.player || !e.isAlive()) continue;
                if (mm != null && mm.freecam.isDummy(e)) continue;
                boolean isPlayer = e instanceof PlayerEntity;
                boolean isHostile = e instanceof HostileEntity;
                if (!isPlayer && !isHostile) continue;

                Vec3d ep = e.getLerpedPos(tickDelta);
                double dx = ep.x - selfPos.x;
                double dz = ep.z - selfPos.z;
                double rx = -(dx * cos + dz * sin);
                double ry = dx * sin - dz * cos;

                float px = (float) (rx / range) * plotR;
                float py = (float) (ry / range) * plotR;
                float distPx = (float) Math.hypot(px, py);
                boolean clamped = false;
                if (distPx > maxDotR) {
                    float inv = maxDotR / distPx;
                    px *= inv;
                    py *= inv;
                    clamped = true;
                }

                boolean isFriend = isPlayer && fm != null && fm.isFriend(e.getName().getString());
                int baseCol = isFriend ? 0xFF34D399 : (isPlayer ? palette.primary : 0xFFFF6B7A);
                int dotCol = clamped ? AetherPalette.withAlpha(baseCol, isPlayer ? 165 : 120) : baseCol;
                float dotRadius = isPlayer ? (clamped ? 2.3f : 2.8f) : (clamped ? 1.7f : 2.1f);
                Render2D.drawCircle(vg, cx + px, cy + py, dotRadius, dotCol);
                if (clamped && isPlayer) {
                    Render2D.drawCircleOutline(vg, cx + px, cy + py, dotRadius + 1.0f, 0.7f,
                            AetherPalette.withAlpha(baseCol, 110));
                }
            }
        }

        // Center directional player chevron pointing forward (up)
        Render2D.drawFilledPoly3(vg, cx, cy - 4.2f, cx + 3.2f, cy + 3.2f, cx - 3.2f, cy + 3.2f,
                palette.onSurface, palette.primary, 0.8f);
    }
}
