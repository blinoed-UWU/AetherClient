package dev.aetherclient.client.render;

import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.lang.reflect.Field;
import java.util.Random;

/**
 * Facade and shared 3D-projection context coordinating all world-projected and screen-space
 * visual renderers ({@link EntityVisualsRenderer}, {@link WorldVisualsRenderer},
 * {@link CosmeticsRenderer}, {@link OverlayHudRenderer}, {@link ParticleVisualsRenderer}).
 */
public final class VisualRenderer {
    static final int[][] CUBE_EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };
    static final int[][] CUBE_FACES = {
            {0, 1, 2, 3}, // Bottom (DOWN)
            {4, 5, 6, 7}, // Top (UP)
            {0, 1, 5, 4}, // North
            {3, 2, 6, 7}, // South
            {0, 3, 7, 4}, // West
            {1, 2, 6, 5}  // East
    };

    final WorldToScreen wts = new WorldToScreen();
    final float[] ptScratch = new float[3];
    final float[] ptScratch2 = new float[3];
    final float[] ptScratch3 = new float[3];
    final float[] ptScratch4 = new float[3];
    final float[] segScratch = new float[4];
    final float[] boxRect = new float[4];
    final float[] edgeScratch = new float[4];
    final Vector3f dirVec = new Vector3f();
    final Random rng = new Random(0xAE7E4L);

    private final float[][] boxCornersScratch = new float[8][3];
    private final boolean[] boxCornersVis = new boolean[8];
    private final double[] boxXs = new double[8];
    private final double[] boxYs = new double[8];
    private final double[] boxZs = new double[8];
    private final float[] polyScratchX = new float[4];
    private final float[] polyScratchY = new float[4];
    private final float[] discPolyX = new float[40];
    private final float[] discPolyY = new float[40];

    private final EntityVisualsRenderer entityVisuals;
    private final WorldVisualsRenderer worldVisuals;
    private final CosmeticsRenderer cosmetics;
    private final OverlayHudRenderer overlayHud;
    private final ParticleVisualsRenderer particles;

    ModuleManager lastModuleManager = null;
    LivingEntity activeTarget = null;
    long activeTargetMs = 0L;
    long hitmarkerTimeMs = 0L;
    // Double accumulator prevents float precision loss after ~4.6h uptime.
    double globalTimeD = 0.0;
    float globalTime = 0f;
    float cameraShakeTimer = 0f;
    float cameraShakeIntensity = 0f;

    private Object lastWorldRef = null;
    private static Field cachedBreakProgressField = null;
    private static boolean breakProgressResolved = false;

    public VisualRenderer() {
        this.entityVisuals = new EntityVisualsRenderer(this);
        this.worldVisuals = new WorldVisualsRenderer(this);
        this.cosmetics = new CosmeticsRenderer(this);
        this.overlayHud = new OverlayHudRenderer(this);
        this.particles = new ParticleVisualsRenderer(this);
    }

    public WorldToScreen getWorldToScreen() {
        return wts;
    }

    public float getCameraShakeYaw() {
        if (cameraShakeTimer <= 0.001f) return 0f;
        return (float) Math.sin(globalTime * 48.0) * cameraShakeIntensity * cameraShakeTimer;
    }

    public float getCameraShakePitch() {
        if (cameraShakeTimer <= 0.001f) return 0f;
        return (float) Math.cos(globalTime * 41.0) * cameraShakeIntensity * 0.7f * cameraShakeTimer;
    }

    public void onAttackEntity(Entity target) {
        if (target instanceof LivingEntity living) {
            activeTarget = living;
            activeTargetMs = System.currentTimeMillis();
            hitmarkerTimeMs = activeTargetMs;
            particles.spawnHitSparks(living);
            if (!living.isAlive() || living.getHealth() <= 0f) {
                particles.triggerKillIfNew(living, lastModuleManager, MinecraftClient.getInstance());
            }
        }
    }

    public void spawnKillEffect(double x, double y, double z, ModuleManager mm, MinecraftClient mc) {
        particles.spawnKillEffect(x, y, z, mm, mc);
    }

    public void reset() {
        entityVisuals.reset();
        worldVisuals.reset();
        cosmetics.reset();
        overlayHud.reset();
        particles.reset();
        activeTarget = null;
        activeTargetMs = 0L;
        cameraShakeTimer = 0f;
        cameraShakeIntensity = 0f;
    }

    public void renderWorldVisuals(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
        if (mc == null || mc.world == null || mc.player == null) return;

        if (mc.world != lastWorldRef) {
            lastWorldRef = mc.world;
            reset();
            overlayHud.syncInitialPlayerHealth(mc.player.getHealth());
        }

        this.lastModuleManager = mm;
        if (cameraShakeTimer > 0f) {
            cameraShakeTimer = Math.max(0f, cameraShakeTimer - dt * 3.8f);
        }

        if (mm.hpCounter.isEnabled()) {
            particles.updateHpTracking(mc, mm);
        }

        globalTimeD += dt;
        globalTime = (float) globalTimeD;
        float tickDelta = mc.getRenderTickCounter() != null ? mc.getRenderTickCounter().getTickProgress(true) : 1f;
        wts.prepare(mc, screenW, screenH, -1f, tickDelta);

        long vg = engine.handle();

        // 1. Atmospheric sky overlays (behind world geometry overlays)
        if (mm.customSky.isEnabled()) {
            overlayHud.renderCustomSky(mc, mm, vg, palette, screenW, screenH, dt);
        } else if (mm.timeChanger.isEnabled() && mm.timeChanger.skyboxTint.isEnabled()) {
            overlayHud.renderSkyTint(mm, vg, screenW, screenH);
        }

        // 2. 3D world geometry overlays
        if (wts.isValid()) {
            if (mm.chunkBorders.isEnabled()) {
                worldVisuals.renderChunkBorders(mc, mm, vg, palette);
            }
            if (mm.holeEsp.isEnabled()) {
                worldVisuals.renderHoleEsp(mc, mm, vg, palette);
            }
            if (mm.blockOverlay.isEnabled()) {
                worldVisuals.renderBlockOverlay(mc, mm, vg, palette, screenW, screenH, dt);
            }
            if (mm.itemRadius.isEnabled()) {
                worldVisuals.renderItemRadius(mc, mm, vg, palette, tickDelta);
            }
            if (mm.waypoints.isEnabled()) {
                worldVisuals.renderWaypoints(mc, mm, vg, palette);
            }
            if (mm.pearlPredict.isEnabled()) {
                worldVisuals.renderPearlPredict(mc, mm, vg, palette, tickDelta);
            }
            if (mm.projectiles.isEnabled()) {
                worldVisuals.renderProjectiles(mc, mm, vg, palette);
            }
            if (mm.tntTimer.isEnabled()) {
                worldVisuals.renderTntTimer(mc, mm, vg, palette, tickDelta);
            }
        }

        // 3. 3D entity visuals & item highlights
        if (wts.isValid()) {
            if (mm.chams.isEnabled()) {
                entityVisuals.renderChams(mc, mm, vg, palette, tickDelta);
            }
            if (mm.esp.isEnabled() || mm.tracers.isEnabled() || mm.arrows.isEnabled()) {
                entityVisuals.renderEntities(mc, mm, engine, palette, screenW, screenH, tickDelta);
            }
            if (mm.targetEsp.isEnabled()) {
                entityVisuals.renderTargetEsp(mc, mm, vg, palette, tickDelta, dt);
            }
            if (mm.itemEsp.isEnabled() || (mm.itemPhysics.isEnabled() && mm.itemPhysics.glowRare.isEnabled())) {
                entityVisuals.renderItemEspAndRareGlow(mc, mm, engine, palette, tickDelta);
            }
            if (mm.hitboxes.isEnabled()) {
                entityVisuals.renderHitboxes(mc, mm, vg, tickDelta);
            }
        }

        // 4. 3D particle & motion systems
        particles.renderAll(mc, mm, vg, palette, screenW, screenH, tickDelta, dt);

        // Weather snow overlay (properly honors "Снегопад везде" via wantsSnowOverlay())
        if (mm.weather.wantsSnowOverlay() && wts.isValid()) {
            overlayHud.renderWeatherSnow(mc, mm, vg, dt);
        } else {
            overlayHud.clearSnowParticles();
        }

        // 5. 3D cosmetics & ChinaHat
        if (wts.isValid()) {
            if (mm.cosmetics.isEnabled()) {
                cosmetics.renderCosmetics(mc, mm, vg, palette, tickDelta);
            }
            if (mm.chinaHat.isEnabled()) {
                cosmetics.renderChinaHat(mc, mm, vg, palette, tickDelta);
            }
        }

        // 6. Screen-space post-processing & HUD overlays
        if (mm.ambience.isEnabled()) {
            overlayHud.renderAmbienceOverlays(mm, vg, screenW, screenH);
        }
        if (mm.colorFilter.isEnabled()) {
            overlayHud.renderColorFilter(mm, vg, screenW, screenH);
        }
        if (mm.motionBlur.isEnabled()) {
            overlayHud.renderMotionBlur(mc, mm, engine, screenW, screenH, dt);
        }
        if (mm.damageVignette.isEnabled()) {
            overlayHud.renderDamageVignette(mc, mm, vg, dt, screenW, screenH);
        }
        if (mm.zoom.vignette.isEnabled() && (mm.zoom.isEnabled() || mm.zoom.getZoomBlend() > 0.005f)) {
            overlayHud.renderZoomVignette(mm, vg, screenW, screenH);
        }
        if (mm.durabilityAlert.hasActiveBanner() || mm.durabilityAlert.hasActiveVignette()) {
            overlayHud.renderDurabilityAlert(mm, engine, palette, screenW, screenH);
        }
        if (mm.fpsReducer.isEcoActive() && mm.fpsReducer.showEcoBadge.isEnabled()) {
            overlayHud.renderEcoBadge(mm, engine, palette, screenW, screenH);
        }
        if (mm.crosshair.isEnabled() && mc.currentScreen == null) {
            overlayHud.renderCustomCrosshair(mc, mm, vg, palette, screenW, screenH);
        }
        if (mm.customBossbar.isEnabled()) {
            overlayHud.renderCustomBossbar(mc, mm, engine, palette, screenW, screenH, dt);
        }
        if (mm.scoreboard.isEnabled()) {
            overlayHud.renderCustomScoreboard(mc, mm, engine, palette, screenW, screenH, dt);
        }
        if (mm.tabList.isEnabled()) {
            overlayHud.renderCustomTabList(mc, mm, engine, palette, screenW, screenH, dt);
        } else {
            overlayHud.resetTabAnim();
        }
        if (mm.customHotbar.isEnabled() && mc.currentScreen == null) {
            overlayHud.renderCustomHotbar(mc, mm, engine, palette, screenW, screenH, tickDelta, dt);
        }
        if (mm.saturationOverlay.isEnabled() && mc.currentScreen == null) {
            overlayHud.renderSaturationOverlay(mc, mm, engine, palette, screenW, screenH);
        }
        if (mm.hpFocus.isEnabled() && mc.currentScreen == null) {
            overlayHud.renderHpFocus(mc, mm, engine, palette, screenW, screenH);
        }
        if (mm.notifications.isEnabled()) {
            ToastManager.get().render(engine, palette, screenW, screenH, dt, mm.notifications);
        }
        if (mm.aspectRatio.isEnabled() && mm.aspectRatio.hudOnTop.isEnabled()) {
            overlayHud.renderAspectRatio(mm, vg, palette, screenW, screenH, dt);
        }
    }

    public void renderAspectRatioBars(
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
        overlayHud.renderAspectRatio(mm, vg, palette, screenW, screenH, dt);
    }

    // -------------------------------------------------------------------------
    // Shared Package-Private 3D Geometry & Visibility Helpers
    // -------------------------------------------------------------------------

    void render3DBox(
            long vg,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            int lineCol, float thickness,
            int fillCol, boolean isCorners, float cornerRatio
    ) {
        boxXs[0] = minX; boxXs[1] = maxX; boxXs[2] = maxX; boxXs[3] = minX;
        boxXs[4] = minX; boxXs[5] = maxX; boxXs[6] = maxX; boxXs[7] = minX;
        boxYs[0] = minY; boxYs[1] = minY; boxYs[2] = minY; boxYs[3] = minY;
        boxYs[4] = maxY; boxYs[5] = maxY; boxYs[6] = maxY; boxYs[7] = maxY;
        boxZs[0] = minZ; boxZs[1] = minZ; boxZs[2] = maxZ; boxZs[3] = maxZ;
        boxZs[4] = minZ; boxZs[5] = minZ; boxZs[6] = maxZ; boxZs[7] = maxZ;

        int visibleCount = 0;
        for (int i = 0; i < 8; i++) {
            boxCornersVis[i] = wts.project(boxXs[i], boxYs[i], boxZs[i], boxCornersScratch[i]);
            if (boxCornersVis[i]) visibleCount++;
        }

        int fillAlpha = (fillCol >>> 24) & 0xFF;
        if (fillAlpha > 2 && visibleCount >= 4) {
            for (int[] face : CUBE_FACES) {
                if (boxCornersVis[face[0]] && boxCornersVis[face[1]]
                        && boxCornersVis[face[2]] && boxCornersVis[face[3]]) {
                    for (int fi = 0; fi < 4; fi++) {
                        polyScratchX[fi] = boxCornersScratch[face[fi]][0];
                        polyScratchY[fi] = boxCornersScratch[face[fi]][1];
                    }
                    Render2D.drawPolygon(vg, polyScratchX, polyScratchY, 4, fillCol);
                }
            }
        }

        int lineAlpha = (lineCol >>> 24) & 0xFF;
        if (lineAlpha > 2) {
            for (int[] edge : CUBE_EDGES) {
                int i0 = edge[0];
                int i1 = edge[1];
                float x0;
                float y0;
                float x1;
                float y1;
                if (boxCornersVis[i0] && boxCornersVis[i1]) {
                    x0 = boxCornersScratch[i0][0];
                    y0 = boxCornersScratch[i0][1];
                    x1 = boxCornersScratch[i1][0];
                    y1 = boxCornersScratch[i1][1];
                } else if (wts.projectClippedSegment(
                        boxXs[i0], boxYs[i0], boxZs[i0],
                        boxXs[i1], boxYs[i1], boxZs[i1],
                        segScratch)) {
                    x0 = segScratch[0];
                    y0 = segScratch[1];
                    x1 = segScratch[2];
                    y1 = segScratch[3];
                } else {
                    continue;
                }
                if (isCorners) {
                    float cr = Math.max(0.12f, Math.min(0.48f, cornerRatio));
                    float mx0 = x0 + (x1 - x0) * cr;
                    float my0 = y0 + (y1 - y0) * cr;
                    float mx1 = x1 + (x0 - x1) * cr;
                    float my1 = y1 + (y0 - y1) * cr;
                    Render2D.drawLine(vg, x0, y0, mx0, my0, thickness, lineCol);
                    Render2D.drawLine(vg, x1, y1, mx1, my1, thickness, lineCol);
                } else {
                    Render2D.drawLine(vg, x0, y0, x1, y1, thickness, lineCol);
                }
            }
        }
    }

    /**
     * Renders a single highlighted face of a 3D AABB (used by BlockOverlay's Clicked Face / Outline + Face modes).
     */
    void render3DBoxFace(
            long vg,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            Direction side,
            int lineCol, float thickness,
            int fillCol
    ) {
        if (side == null) return;
        boxXs[0] = minX; boxXs[1] = maxX; boxXs[2] = maxX; boxXs[3] = minX;
        boxXs[4] = minX; boxXs[5] = maxX; boxXs[6] = maxX; boxXs[7] = minX;
        boxYs[0] = minY; boxYs[1] = minY; boxYs[2] = minY; boxYs[3] = minY;
        boxYs[4] = maxY; boxYs[5] = maxY; boxYs[6] = maxY; boxYs[7] = maxY;
        boxZs[0] = minZ; boxZs[1] = minZ; boxZs[2] = maxZ; boxZs[3] = maxZ;
        boxZs[4] = minZ; boxZs[5] = minZ; boxZs[6] = maxZ; boxZs[7] = maxZ;

        int faceIdx = switch (side) {
            case DOWN -> 0;
            case UP -> 1;
            case NORTH -> 2;
            case SOUTH -> 3;
            case WEST -> 4;
            case EAST -> 5;
        };
        int[] face = CUBE_FACES[faceIdx];
        boolean allVis = true;
        for (int fi = 0; fi < 4; fi++) {
            int ci = face[fi];
            if (wts.project(boxXs[ci], boxYs[ci], boxZs[ci], boxCornersScratch[ci])) {
                polyScratchX[fi] = boxCornersScratch[ci][0];
                polyScratchY[fi] = boxCornersScratch[ci][1];
            } else {
                allVis = false;
            }
        }
        if (allVis && ((fillCol >>> 24) & 0xFF) > 2) {
            Render2D.drawPolygon(vg, polyScratchX, polyScratchY, 4, fillCol);
        }
        if (((lineCol >>> 24) & 0xFF) > 2) {
            for (int fi = 0; fi < 4; fi++) {
                int i0 = face[fi];
                int i1 = face[(fi + 1) & 3];
                if (wts.projectClippedSegment(
                        boxXs[i0], boxYs[i0], boxZs[i0],
                        boxXs[i1], boxYs[i1], boxZs[i1],
                        segScratch)) {
                    Render2D.drawLine(vg, segScratch[0], segScratch[1], segScratch[2], segScratch[3], thickness, lineCol);
                }
            }
        }
    }

    /**
     * Draws a perspective-accurate 3D horizontal ground disc (outline + true projected polygon fill,
     * never a flat pixel-radius 2D circle).
     */
    void drawHolographicGroundDisc(
            long vg,
            double cx, double cy, double cz,
            float radius, float thickness,
            int col, boolean fill, int fillAlpha
    ) {
        int segments = 32;
        int polyCount = 0;

        for (int i = 0; i < segments; i++) {
            double angle = (Math.PI * 2.0) * i / segments;
            double px = cx + Math.cos(angle) * radius;
            double pz = cz + Math.sin(angle) * radius;
            if (wts.project(px, cy, pz, ptScratch)) {
                discPolyX[polyCount] = ptScratch[0];
                discPolyY[polyCount] = ptScratch[1];
                polyCount++;
            }
        }

        if (fill && fillAlpha > 2 && polyCount >= 3) {
            Render2D.drawPolygon(vg, discPolyX, discPolyY, polyCount, AetherPalette.withAlpha(col, fillAlpha));
        }

        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0) * i / segments;
            double a1 = (Math.PI * 2.0) * ((i + 1) % segments) / segments;
            double x0 = cx + Math.cos(a0) * radius;
            double z0 = cz + Math.sin(a0) * radius;
            double x1 = cx + Math.cos(a1) * radius;
            double z1 = cz + Math.sin(a1) * radius;
            if (wts.projectClippedSegment(x0, cy, z0, x1, cy, z1, segScratch)) {
                Render2D.drawLine(vg, segScratch[0], segScratch[1], segScratch[2], segScratch[3], thickness, col);
            }
        }
    }

    boolean canSeeEntity(MinecraftClient mc, Entity e) {
        if (mc.player == null || mc.world == null || e == null) return false;
        Vec3d cam = wts.isValid() ? wts.getCamPos() : mc.player.getEyePos();
        Vec3d eye = e.getEyePos();
        if (hasLineOfSight(mc, cam, eye)) return true;
        Vec3d center = new Vec3d(e.getX(), e.getY() + e.getHeight() * 0.5, e.getZ());
        if (hasLineOfSight(mc, cam, center)) return true;
        Vec3d feet = new Vec3d(e.getX(), e.getY() + 0.15, e.getZ());
        return hasLineOfSight(mc, cam, feet);
    }

    boolean hasLineOfSight(MinecraftClient mc, Vec3d from, Vec3d to) {
        if (from.squaredDistanceTo(to) < 0.1) return true;
        RaycastContext ctx = new RaycastContext(
                from, to,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        );
        BlockHitResult hit = mc.world.raycast(ctx);
        if (hit.getType() == HitResult.Type.MISS) return true;
        return hit.getPos().squaredDistanceTo(to) <= 0.36;
    }

    boolean canSeePos(MinecraftClient mc, double x, double y, double z) {
        if (mc.player == null || mc.world == null) return false;
        Vec3d eye = wts.isValid() ? wts.getCamPos() : mc.player.getEyePos();
        return hasLineOfSight(mc, eye, new Vec3d(x, y, z));
    }

    static void drawShapeOutline(long vg, String shape, float x, float y, float w, float h, float thickness, int argb) {
        switch (shape) {
            case "Углы" -> {
                float len = Math.max(4f, Math.min(12f, Math.min(w, h) * 0.28f));
                Render2D.drawCornerRect(vg, x, y, w, h, len, thickness, argb);
            }
            case "Свечение" -> Render2D.drawGlowBox(vg, x, y, w, h, 4f, thickness, argb);
            case "Скобка" -> {
                float len = Math.max(4f, Math.min(12f, Math.min(w, h) * 0.28f));
                Render2D.drawBracketRect(vg, x, y, w, h, len, thickness, argb);
            }
            default -> Render2D.drawRoundedOutline(vg, x, y, w, h, 4f, thickness, argb);
        }
    }

    static float wrapDeg(float deg) {
        float d = deg % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    static float wrapRad(float rad) {
        float pi = (float) Math.PI;
        float twoPi = pi * 2f;
        float r = rad % twoPi;
        if (r > pi) r -= twoPi;
        if (r < -pi) r += twoPi;
        return r;
    }

    static float readBreakProgress(MinecraftClient mc) {
        try {
            Object im = mc.interactionManager;
            if (im == null) return 0f;
            if (!breakProgressResolved) {
                breakProgressResolved = true;
                for (Field f : im.getClass().getDeclaredFields()) {
                    if (f.getType() != float.class) continue;
                    String fn = f.getName();
                    if ("field_3715".equals(fn) || "currentBreakingProgress".equals(fn)) {
                        f.setAccessible(true);
                        cachedBreakProgressField = f;
                        break;
                    }
                }
            }
            if (cachedBreakProgressField != null) {
                float v = cachedBreakProgressField.getFloat(im);
                return Math.max(0f, Math.min(1f, v));
            }
        } catch (Throwable ignored) {
        }
        return 0f;
    }

    static void drawEdgeVignette(long vg, float w, float h, int edgeArgb) {
        if (((edgeArgb >>> 24) & 0xFF) == 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor inner = NanoVgEngine.argbToNvg(0x00000000, NVGColor.malloc(stack));
            NVGColor outer = NanoVgEngine.argbToNvg(edgeArgb, NVGColor.malloc(stack));
            NVGPaint paint = NVGPaint.malloc(stack);
            float rad = Math.max(w, h) * 0.62f;
            NanoVG.nvgRadialGradient(vg, w * 0.5f, h * 0.5f, rad * 0.35f, rad, inner, outer, paint);
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRect(vg, 0f, 0f, w, h);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }
    }

    static void drawFilledArrow(long vg, float sz, int argb) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor col = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgMoveTo(vg, 0f, -sz);
            NanoVG.nvgLineTo(vg, sz * 0.72f, sz * 0.72f);
            NanoVG.nvgLineTo(vg, 0f, sz * 0.32f);
            NanoVG.nvgLineTo(vg, -sz * 0.72f, sz * 0.72f);
            NanoVG.nvgClosePath(vg);
            NanoVG.nvgFillColor(vg, col);
            NanoVG.nvgFill(vg);
        }
    }
}
