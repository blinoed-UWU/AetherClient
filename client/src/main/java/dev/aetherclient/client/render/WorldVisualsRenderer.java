package dev.aetherclient.client.render;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.WaypointsModule;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.projectile.AbstractWindChargeEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.entity.projectile.thrown.ExperienceBottleEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.TridentItem;
import net.minecraft.item.WindChargeItem;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.RaycastContext;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Renders world-anchored 3D overlays: ChunkBorders (+ light-level 0 hostile spawn markers),
 * tick-cached HoleESP (1x1, 2x1, 2x2 up to radius 32), smooth BlockOverlay (+ clicked face modes),
 * zero-alloc PearlPredict (+ real 3D impact box & entity collision), Projectiles (+ offhand,
 * Wind Charge, per-projectile physics & in-flight raycasts), Waypoints, ItemRadius, and TNTTimer.
 */
final class WorldVisualsRenderer {
    private static final int HOLE_BEDROCK = 0;
    private static final int HOLE_OBSIDIAN = 1;
    private static final int HOLE_MIXED = 2;
    private static final int MAX_CACHED_HOLES = 320;
    private static final int HOLE_GRID_STRIDE = 68; // supports radius up to 32 (+2 margin)
    private static final int HOLE_Y_RANGE = 9;     // dy in [-4..+4]

    private static final int MAX_LIGHT_MARKERS = 512;
    private static final int MAX_PEARL_TRACKS = 16;
    private static final int MAX_PEARL_STEPS = 160;

    private static final class PearlTrack {
        final double[] px = new double[MAX_PEARL_STEPS + 1];
        final double[] py = new double[MAX_PEARL_STEPS + 1];
        final double[] pz = new double[MAX_PEARL_STEPS + 1];
        int count;
        double hitX;
        double hitY;
        double hitZ;
        double etaSec;
        boolean self;
        String ownerName;
        int entityId;
        long simulatedTick;
        double startX;
        double startY;
        double startZ;
    }

    private final VisualRenderer ctx;

    // HoleESP 6-tick cache
    private final int[] holeMinX = new int[MAX_CACHED_HOLES];
    private final int[] holeY = new int[MAX_CACHED_HOLES];
    private final int[] holeMinZ = new int[MAX_CACHED_HOLES];
    private final int[] holeSpanX = new int[MAX_CACHED_HOLES];
    private final int[] holeSpanZ = new int[MAX_CACHED_HOLES];
    private final int[] holeKind = new int[MAX_CACHED_HOLES];
    private final boolean[] holeVisited = new boolean[HOLE_Y_RANGE * HOLE_GRID_STRIDE * HOLE_GRID_STRIDE];
    private final BlockPos.Mutable holeMut = new BlockPos.Mutable();
    private int holeCount = 0;
    private long lastHoleScanTick = -999L;
    private int lastHoleOriginX = Integer.MIN_VALUE;
    private int lastHoleOriginY = Integer.MIN_VALUE;
    private int lastHoleOriginZ = Integer.MIN_VALUE;
    private int lastHoleRadius = -1;
    private boolean lastHoleBedrockOnly = false;
    private boolean lastHoleDoubles = false;

    // ChunkBorders light-0 10-tick cache
    private final int[] lightX = new int[MAX_LIGHT_MARKERS];
    private final int[] lightY = new int[MAX_LIGHT_MARKERS];
    private final int[] lightZ = new int[MAX_LIGHT_MARKERS];
    private final boolean[] lightAlwaysSpawn = new boolean[MAX_LIGHT_MARKERS];
    private final BlockPos.Mutable lightMut = new BlockPos.Mutable();
    private final BlockPos.Mutable lightUp1 = new BlockPos.Mutable();
    private final BlockPos.Mutable lightUp2 = new BlockPos.Mutable();
    private int lightMarkerCount = 0;
    private long lastLightScanTick = -999L;
    private int lastLightOriginX = Integer.MIN_VALUE;
    private int lastLightOriginY = Integer.MIN_VALUE;
    private int lastLightOriginZ = Integer.MIN_VALUE;
    private int lastLightRadius = -1;

    // PearlPredict reusable track buffers & entity cache
    private final PearlTrack[] pearlTracks = new PearlTrack[MAX_PEARL_TRACKS];
    private final PearlTrack[] pearlEntityCache = new PearlTrack[MAX_PEARL_TRACKS];

    // Smooth BlockOverlay state
    private double smoothBlockX = Double.NaN;
    private double smoothBlockY = 0.0;
    private double smoothBlockZ = 0.0;
    private double smoothBlockW = 1.0;
    private double smoothBlockH = 1.0;
    private double smoothBlockD = 1.0;
    private float smoothBlockAlpha = 0f;
    private Direction lastHoveredSide = Direction.UP;

    WorldVisualsRenderer(VisualRenderer ctx) {
        this.ctx = ctx;
        for (int i = 0; i < MAX_PEARL_TRACKS; i++) {
            pearlTracks[i] = new PearlTrack();
            pearlEntityCache[i] = new PearlTrack();
            pearlEntityCache[i].entityId = -1;
        }
    }

    void reset() {
        holeCount = 0;
        lastHoleScanTick = -999L;
        lastHoleOriginX = Integer.MIN_VALUE;
        lightMarkerCount = 0;
        lastLightScanTick = -999L;
        lastLightOriginX = Integer.MIN_VALUE;
        smoothBlockX = Double.NaN;
        smoothBlockAlpha = 0f;
        for (PearlTrack cached : pearlEntityCache) {
            cached.entityId = -1;
            cached.ownerName = null;
        }
    }

    // -------------------------------------------------------------------------
    // 1. ChunkBordersModule (16x16 grid, 3x3 neighbor chunks, Y-16 subchunks, Light 0 markers)
    // -------------------------------------------------------------------------

    void renderChunkBorders(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette) {
        if (mc.player == null || mc.world == null) return;

        int playerBlockX = MathHelper.floor(mc.player.getX());
        int playerBlockY = MathHelper.floor(mc.player.getY());
        int playerBlockZ = MathHelper.floor(mc.player.getZ());
        int chunkX = playerBlockX >> 4;
        int chunkZ = playerBlockZ >> 4;

        int worldMinY = mc.world.getBottomY();
        int worldMaxY = worldMinY + mc.world.getHeight();
        int halfRange = Math.max(8, ((int) Math.round(mm.chunkBorders.heightRange.getValue() * 0.5) / 4) * 4);
        int centerSectionY = (playerBlockY >> 4) << 4;
        int minY = Math.max(worldMinY, centerSectionY - halfRange);
        int maxY = Math.min(worldMaxY, centerSectionY + 16 + halfRange);

        float lineW = mm.chunkBorders.lineWidth.asFloat();
        float opacity = mm.chunkBorders.opacity.asFloat();
        String palMode = mm.chunkBorders.palette.getValue();
        int primaryBase = palette.resolvePalette(palMode, mm.chunkBorders.primaryColor.getValue(),
                mm.chunkBorders.gridColor.getValue(), ctx.globalTime, 0.8f);
        int gridBase = "Статика".equals(palMode)
                ? mm.chunkBorders.gridColor.getValue()
                : palette.resolveSecondaryPalette(palMode, mm.chunkBorders.primaryColor.getValue(),
                mm.chunkBorders.gridColor.getValue(), ctx.globalTime, 0.8f);

        int primaryCol = AetherPalette.withAlpha(primaryBase, Math.round(230f * opacity));
        int gridCol = AetherPalette.withAlpha(gridBase, Math.round(130f * opacity));
        int subChunkCol = AetherPalette.withAlpha(
                AetherPalette.lerpArgb(primaryBase, 0xFFFACC15, 0.45f),
                Math.round(215f * opacity)
        );

        String mode = mm.chunkBorders.mode.getValue();
        boolean is3x3 = "Сетка 3x3".equals(mode);
        boolean isSubchunks = "Субчанки (Y16)".equals(mode);

        // Optional 3x3 outer neighbor chunk outlines
        if (is3x3) {
            int neighborCol = AetherPalette.withAlpha(gridBase, Math.round(95f * opacity));
            for (int dcx = -1; dcx <= 1; dcx++) {
                for (int dcz = -1; dcz <= 1; dcz++) {
                    if (dcx == 0 && dcz == 0) continue;
                    double nMinX = (chunkX + dcx) << 4;
                    double nMinZ = (chunkZ + dcz) << 4;
                    double nMaxX = nMinX + 16.0;
                    double nMaxZ = nMinZ + 16.0;
                    drawVerticalLine(vg, nMinX, minY, maxY, nMinZ, lineW * 0.8f, neighborCol);
                    drawVerticalLine(vg, nMaxX, minY, maxY, nMinZ, lineW * 0.8f, neighborCol);
                    drawVerticalLine(vg, nMaxX, minY, maxY, nMaxZ, lineW * 0.8f, neighborCol);
                    drawVerticalLine(vg, nMinX, minY, maxY, nMaxZ, lineW * 0.8f, neighborCol);
                    drawHorizontalRect(vg, nMinX, nMinZ, nMaxX, nMaxZ, centerSectionY, lineW * 0.75f, neighborCol);
                    drawHorizontalRect(vg, nMinX, nMinZ, nMaxX, nMaxZ, centerSectionY + 16.0, lineW * 0.75f, neighborCol);
                }
            }
        }

        double cMinX = chunkX << 4;
        double cMinZ = chunkZ << 4;
        double cMaxX = cMinX + 16.0;
        double cMaxZ = cMinZ + 16.0;

        // Vertical 4-block subdivisions along the 4 chunk walls
        for (int step = 4; step < 16; step += 4) {
            float subW = (step == 8) ? lineW * 0.9f : lineW * 0.65f;
            drawVerticalLine(vg, cMinX + step, minY, maxY, cMinZ, subW, gridCol);
            drawVerticalLine(vg, cMinX + step, minY, maxY, cMaxZ, subW, gridCol);
            drawVerticalLine(vg, cMinX, minY, maxY, cMinZ + step, subW, gridCol);
            drawVerticalLine(vg, cMaxX, minY, maxY, cMinZ + step, subW, gridCol);
        }

        // Horizontal Y-rings (every 4 blocks; bold glowing rings on Y%16==0 subchunk boundaries)
        int startY = (minY >> 2) << 2;
        for (int y = startY; y <= maxY; y += 4) {
            boolean sectionBoundary = (y & 15) == 0;
            if (sectionBoundary) {
                float secW = isSubchunks ? lineW * 1.45f : lineW * 1.15f;
                int secCol = isSubchunks ? subChunkCol : primaryCol;
                if (isSubchunks) {
                    drawHorizontalRect(vg, cMinX, cMinZ, cMaxX, cMaxZ, y, secW * 2.2f,
                            AetherPalette.withAlpha(secCol, Math.round(55f * opacity)));
                }
                drawHorizontalRect(vg, cMinX, cMinZ, cMaxX, cMaxZ, y, secW, secCol);
            } else {
                drawHorizontalRect(vg, cMinX, cMinZ, cMaxX, cMaxZ, y, lineW * 0.65f, gridCol);
            }
        }

        // 4 Corner Pillars
        if (mm.chunkBorders.showCorners.isEnabled()) {
            int glowPillar = AetherPalette.withAlpha(primaryBase, Math.round(70f * opacity));
            float pillarW = lineW * 1.45f;
            double[][] corners = {
                    {cMinX, cMinZ},
                    {cMaxX, cMinZ},
                    {cMaxX, cMaxZ},
                    {cMinX, cMaxZ}
            };
            for (double[] corner : corners) {
                drawVerticalLine(vg, corner[0], minY, maxY, corner[1], pillarW * 2.4f, glowPillar);
                drawVerticalLine(vg, corner[0], minY, maxY, corner[1], pillarW, primaryCol);
            }
        }

        // Optional Minecraft 1.21 Hostile Spawn Light-Level 0 Ground Overlay
        if (mm.chunkBorders.spawnLightOverlay.isEnabled()) {
            updateSpawnLightCache(mc, mm, playerBlockX, playerBlockY, playerBlockZ);
            for (int i = 0; i < lightMarkerCount; i++) {
                double bx = lightX[i];
                double by = lightY[i] + 0.03;
                double bz = lightZ[i];
                int crossCol = lightAlwaysSpawn[i]
                        ? AetherPalette.withAlpha(0xFFEF4444, Math.round(220f * opacity))
                        : AetherPalette.withAlpha(0xFFF59E0B, Math.round(200f * opacity));
                draw3DSegment(vg, bx + 0.18, by, bz + 0.18, bx + 0.82, by, bz + 0.82, lineW * 1.05f, crossCol);
                draw3DSegment(vg, bx + 0.82, by, bz + 0.18, bx + 0.18, by, bz + 0.82, lineW * 1.05f, crossCol);
            }
        }
    }

    private void updateSpawnLightCache(MinecraftClient mc, ModuleManager mm, int px, int py, int pz) {
        int r = Math.max(4, Math.min(24, (int) Math.round(mm.chunkBorders.lightRadius.getValue())));
        long tick = mc.world.getTime();
        int movedSq = (px - lastLightOriginX) * (px - lastLightOriginX)
                + (py - lastLightOriginY) * (py - lastLightOriginY)
                + (pz - lastLightOriginZ) * (pz - lastLightOriginZ);
        if (Math.abs(tick - lastLightScanTick) < 10L && movedSq < 4 && r == lastLightRadius) {
            return;
        }
        lastLightScanTick = tick;
        lastLightOriginX = px;
        lastLightOriginY = py;
        lastLightOriginZ = pz;
        lastLightRadius = r;
        lightMarkerCount = 0;

        int rSq = r * r;
        int minWorldY = mc.world.getBottomY();
        int maxWorldY = minWorldY + mc.world.getHeight() - 2;

        for (int dy = -4; dy <= 3 && lightMarkerCount < MAX_LIGHT_MARKERS; dy++) {
            int y = py + dy;
            if (y <= minWorldY || y >= maxWorldY) continue;
            for (int dx = -r; dx <= r && lightMarkerCount < MAX_LIGHT_MARKERS; dx++) {
                for (int dz = -r; dz <= r && lightMarkerCount < MAX_LIGHT_MARKERS; dz++) {
                    if (dx * dx + dz * dz > rSq) continue;
                    int x = px + dx;
                    int z = pz + dz;
                    lightMut.set(x, y - 1, z);
                    BlockState floor = mc.world.getBlockState(lightMut);
                    if (floor.isAir() || floor.isOf(Blocks.BEDROCK) || floor.isOf(Blocks.BARRIER)) continue;
                    if (!floor.isSideSolidFullSquare(mc.world, lightMut, Direction.UP)) continue;

                    lightUp1.set(x, y, z);
                    BlockState air1 = mc.world.getBlockState(lightUp1);
                    if (!air1.getCollisionShape(mc.world, lightUp1).isEmpty() || !air1.getFluidState().isEmpty()) {
                        continue;
                    }
                    if (mc.world.getLightLevel(LightType.BLOCK, lightUp1) > 0) {
                        continue;
                    }
                    lightUp2.set(x, y + 1, z);
                    BlockState air2 = mc.world.getBlockState(lightUp2);
                    if (!air2.getCollisionShape(mc.world, lightUp2).isEmpty() || !air2.getFluidState().isEmpty()) {
                        continue;
                    }

                    int sky = mc.world.getLightLevel(LightType.SKY, lightUp1);
                    lightX[lightMarkerCount] = x;
                    lightY[lightMarkerCount] = y;
                    lightZ[lightMarkerCount] = z;
                    lightAlwaysSpawn[lightMarkerCount] = (sky == 0);
                    lightMarkerCount++;
                }
            }
        }
    }

    private void drawVerticalLine(long vg, double x, double minY, double maxY, double z, float width, int argb) {
        draw3DSegment(vg, x, minY, z, x, maxY, z, width, argb);
    }

    private void drawHorizontalRect(
            long vg, double minX, double minZ, double maxX, double maxZ,
            double y, float width, int argb
    ) {
        draw3DSegment(vg, minX, y, minZ, maxX, y, minZ, width, argb);
        draw3DSegment(vg, maxX, y, minZ, maxX, y, maxZ, width, argb);
        draw3DSegment(vg, maxX, y, maxZ, minX, y, maxZ, width, argb);
        draw3DSegment(vg, minX, y, maxZ, minX, y, minZ, width, argb);
    }

    private void draw3DSegment(
            long vg,
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            float width, int argb
    ) {
        if (ctx.wts.projectClippedSegment(x0, y0, z0, x1, y1, z1, ctx.segScratch)) {
            Render2D.drawLine(vg, ctx.segScratch[0], ctx.segScratch[1],
                    ctx.segScratch[2], ctx.segScratch[3], width, argb);
        }
    }

    // -------------------------------------------------------------------------
    // 2. HoleEspModule (Throttled 6-tick cache, full radius up to 32, 1x1 + 2x1 + 2x2)
    // -------------------------------------------------------------------------

    void renderHoleEsp(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette) {
        if (mc.player == null || mc.world == null) return;

        updateHoleCacheIfNeeded(mc, mm);
        if (holeCount == 0) return;

        String palMode = mm.holeEsp.palette.getValue();
        float colSpd = mm.holeEsp.colorSpeed.asFloat();
        int dynCol = palette.resolvePalette(palMode, mm.holeEsp.color.getValue(), ctx.globalTime, colSpd);
        int bedrockCol = mm.holeEsp.bedrockColor.getValue();
        int obsidianCol = mm.holeEsp.obsidianColor.getValue();
        int mixedCol = mm.holeEsp.mixedColor.getValue();

        float thickness = mm.holeEsp.thickness.asFloat();
        double boxH = mm.holeEsp.holeHeight.getValue();
        int fillAlpha = Math.max(0, Math.min(230, Math.round(mm.holeEsp.fillAlpha.asFloat() * 255f)));
        boolean glow = mm.holeEsp.glow.isEnabled();
        boolean throughWalls = mm.holeEsp.throughWalls.isEnabled();
        String shape = mm.holeEsp.shape.getValue();
        boolean isCorners = "Углы".equals(shape) || "Скобка".equals(shape);
        float cornerRatio = "Скобка".equals(shape) ? 0.22f : 0.35f;

        for (int i = 0; i < holeCount; i++) {
            int bx = holeMinX[i];
            int by = holeY[i];
            int bz = holeMinZ[i];
            int sx = holeSpanX[i];
            int sz = holeSpanZ[i];

            if (!throughWalls && !ctx.canSeePos(mc, bx + sx * 0.5, by + 0.55, bz + sz * 0.5)) {
                continue;
            }

            int typeBase = switch (holeKind[i]) {
                case HOLE_BEDROCK -> bedrockCol;
                case HOLE_OBSIDIAN -> obsidianCol;
                default -> mixedCol;
            };
            int col = "Статика".equals(palMode) ? typeBase : AetherPalette.lerpArgb(typeBase, dynCol, 0.45f);

            int lineCol = AetherPalette.withAlpha(col, 230);
            int fillCol = AetherPalette.withAlpha(col, fillAlpha);

            if (glow || "Свечение".equals(shape)) {
                ctx.render3DBox(vg, bx, by, bz, bx + sx, by + boxH, bz + sz,
                        AetherPalette.withAlpha(col, 62), thickness * 2.4f, 0, isCorners, cornerRatio);
            }
            ctx.render3DBox(vg, bx, by, bz, bx + sx, by + boxH, bz + sz,
                    lineCol, thickness, fillCol, isCorners, cornerRatio);
        }
    }

    private void updateHoleCacheIfNeeded(MinecraftClient mc, ModuleManager mm) {
        int r = Math.max(5, Math.min(32, (int) Math.round(mm.holeEsp.radius.getValue())));
        boolean bedrockOnly = mm.holeEsp.bedrockOnly.isEnabled();
        boolean allowDoubles = mm.holeEsp.doubleHoles.isEnabled();
        BlockPos p = mc.player.getBlockPos();
        int px = p.getX();
        int py = p.getY();
        int pz = p.getZ();
        long tick = mc.world.getTime();

        int movedSq = (px - lastHoleOriginX) * (px - lastHoleOriginX)
                + (py - lastHoleOriginY) * (py - lastHoleOriginY)
                + (pz - lastHoleOriginZ) * (pz - lastHoleOriginZ);
        if (Math.abs(tick - lastHoleScanTick) < 6L
                && movedSq < 4
                && r == lastHoleRadius
                && bedrockOnly == lastHoleBedrockOnly
                && allowDoubles == lastHoleDoubles) {
            return;
        }

        lastHoleScanTick = tick;
        lastHoleOriginX = px;
        lastHoleOriginY = py;
        lastHoleOriginZ = pz;
        lastHoleRadius = r;
        lastHoleBedrockOnly = bedrockOnly;
        lastHoleDoubles = allowDoubles;
        holeCount = 0;

        Arrays.fill(holeVisited, false);
        int rSq = r * r;
        int minWorldY = mc.world.getBottomY() + 1;
        int maxWorldY = mc.world.getBottomY() + mc.world.getHeight() - 3;

        for (int dy = -4; dy <= 4 && holeCount < MAX_CACHED_HOLES; dy++) {
            int by = py + dy;
            if (by < minWorldY || by > maxWorldY) continue;
            int yIdx = dy + 4;

            for (int dx = -r; dx <= r && holeCount < MAX_CACHED_HOLES; dx++) {
                for (int dz = -r; dz <= r && holeCount < MAX_CACHED_HOLES; dz++) {
                    if (dx * dx + dz * dz > rSq) continue;
                    int gx = dx + 33;
                    int gz = dz + 33;
                    int vIdx = (yIdx * HOLE_GRID_STRIDE + gx) * HOLE_GRID_STRIDE + gz;
                    if (holeVisited[vIdx]) continue;

                    int bx = px + dx;
                    int bz = pz + dz;
                    if (!isPassableHoleInterior(mc, bx, by, bz)) continue;

                    // 1. Check 1x1 safe hole first
                    int kind1x1 = classifyRectangularHole(mc, bx, by, bz, 1, 1, bedrockOnly);
                    if (kind1x1 >= 0) {
                        holeVisited[vIdx] = true;
                        recordHole(bx, by, bz, 1, 1, kind1x1);
                        continue;
                    }

                    if (!allowDoubles) continue;

                    // 2. Check 2x2 quad hole
                    if (dx + 1 <= r && dz + 1 <= r
                            && !holeVisited[(yIdx * HOLE_GRID_STRIDE + (gx + 1)) * HOLE_GRID_STRIDE + gz]
                            && !holeVisited[(yIdx * HOLE_GRID_STRIDE + gx) * HOLE_GRID_STRIDE + (gz + 1)]
                            && !holeVisited[(yIdx * HOLE_GRID_STRIDE + (gx + 1)) * HOLE_GRID_STRIDE + (gz + 1)]) {
                        int kind2x2 = classifyRectangularHole(mc, bx, by, bz, 2, 2, bedrockOnly);
                        if (kind2x2 >= 0) {
                            holeVisited[vIdx] = true;
                            holeVisited[(yIdx * HOLE_GRID_STRIDE + (gx + 1)) * HOLE_GRID_STRIDE + gz] = true;
                            holeVisited[(yIdx * HOLE_GRID_STRIDE + gx) * HOLE_GRID_STRIDE + (gz + 1)] = true;
                            holeVisited[(yIdx * HOLE_GRID_STRIDE + (gx + 1)) * HOLE_GRID_STRIDE + (gz + 1)] = true;
                            recordHole(bx, by, bz, 2, 2, kind2x2);
                            continue;
                        }
                    }

                    // 3. Check 2x1 (+X) double hole
                    if (dx + 1 <= r && !holeVisited[(yIdx * HOLE_GRID_STRIDE + (gx + 1)) * HOLE_GRID_STRIDE + gz]) {
                        int kind2x1 = classifyRectangularHole(mc, bx, by, bz, 2, 1, bedrockOnly);
                        if (kind2x1 >= 0) {
                            holeVisited[vIdx] = true;
                            holeVisited[(yIdx * HOLE_GRID_STRIDE + (gx + 1)) * HOLE_GRID_STRIDE + gz] = true;
                            recordHole(bx, by, bz, 2, 1, kind2x1);
                            continue;
                        }
                    }

                    // 4. Check 1x2 (+Z) double hole
                    if (dz + 1 <= r && !holeVisited[(yIdx * HOLE_GRID_STRIDE + gx) * HOLE_GRID_STRIDE + (gz + 1)]) {
                        int kind1x2 = classifyRectangularHole(mc, bx, by, bz, 1, 2, bedrockOnly);
                        if (kind1x2 >= 0) {
                            holeVisited[vIdx] = true;
                            holeVisited[(yIdx * HOLE_GRID_STRIDE + gx) * HOLE_GRID_STRIDE + (gz + 1)] = true;
                            recordHole(bx, by, bz, 1, 2, kind1x2);
                        }
                    }
                }
            }
        }
    }

    private void recordHole(int x, int y, int z, int spanX, int spanZ, int kind) {
        if (holeCount >= MAX_CACHED_HOLES) return;
        holeMinX[holeCount] = x;
        holeY[holeCount] = y;
        holeMinZ[holeCount] = z;
        holeSpanX[holeCount] = spanX;
        holeSpanZ[holeCount] = spanZ;
        holeKind[holeCount] = kind;
        holeCount++;
    }

    private boolean isPassableHoleInterior(MinecraftClient mc, int x, int y, int z) {
        holeMut.set(x, y, z);
        if (!mc.world.getBlockState(holeMut).getCollisionShape(mc.world, holeMut).isEmpty()) return false;
        holeMut.set(x, y + 1, z);
        return mc.world.getBlockState(holeMut).getCollisionShape(mc.world, holeMut).isEmpty();
    }

    /**
     * Validates an sx * sz hole at (x, y, z) and classifies its blast-resistant walls/floor.
     *
     * @return {@code -1} if unsafe; {@link #HOLE_BEDROCK}, {@link #HOLE_OBSIDIAN}, or {@link #HOLE_MIXED} if valid
     */
    private int classifyRectangularHole(
            MinecraftClient mc,
            int x, int y, int z,
            int sx, int sz,
            boolean bedrockOnly
    ) {
        boolean sawBedrock = false;
        boolean sawObsidian = false;

        // Interior air & floor check
        for (int ix = 0; ix < sx; ix++) {
            for (int iz = 0; iz < sz; iz++) {
                if ((ix > 0 || iz > 0) && !isPassableHoleInterior(mc, x + ix, y, z + iz)) {
                    return -1;
                }
                int floorMat = classifyWallBlock(mc, x + ix, y - 1, z + iz, bedrockOnly);
                if (floorMat < 0) return -1;
                if (floorMat == HOLE_BEDROCK) sawBedrock = true;
                else sawObsidian = true;
            }
        }

        // North & South perimeter walls
        for (int ix = 0; ix < sx; ix++) {
            int north = classifyWallBlock(mc, x + ix, y, z - 1, bedrockOnly);
            if (north < 0) return -1;
            if (north == HOLE_BEDROCK) sawBedrock = true;
            else sawObsidian = true;

            int south = classifyWallBlock(mc, x + ix, y, z + sz, bedrockOnly);
            if (south < 0) return -1;
            if (south == HOLE_BEDROCK) sawBedrock = true;
            else sawObsidian = true;
        }

        // West & East perimeter walls
        for (int iz = 0; iz < sz; iz++) {
            int west = classifyWallBlock(mc, x - 1, y, z + iz, bedrockOnly);
            if (west < 0) return -1;
            if (west == HOLE_BEDROCK) sawBedrock = true;
            else sawObsidian = true;

            int east = classifyWallBlock(mc, x + sx, y, z + iz, bedrockOnly);
            if (east < 0) return -1;
            if (east == HOLE_BEDROCK) sawBedrock = true;
            else sawObsidian = true;
        }

        if (sawBedrock && sawObsidian) return HOLE_MIXED;
        return sawBedrock ? HOLE_BEDROCK : HOLE_OBSIDIAN;
    }

    private int classifyWallBlock(MinecraftClient mc, int x, int y, int z, boolean bedrockOnly) {
        holeMut.set(x, y, z);
        Block b = mc.world.getBlockState(holeMut).getBlock();
        if (b == Blocks.BEDROCK || b == Blocks.BARRIER || b == Blocks.REINFORCED_DEEPSLATE) {
            return HOLE_BEDROCK;
        }
        if (!bedrockOnly && (b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN
                || b == Blocks.NETHERITE_BLOCK || b == Blocks.ENDER_CHEST || b == Blocks.ANCIENT_DEBRIS)) {
            return HOLE_OBSIDIAN;
        }
        return -1;
    }

    // -------------------------------------------------------------------------
    // 3. BlockOverlayModule (smooth lerped bounds, sidesMode, mining progress)
    // -------------------------------------------------------------------------

    void renderBlockOverlay(
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
        HitResult target = mc.crosshairTarget;
        boolean hasBlock = target instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && !mc.world.getBlockState(hit.getBlockPos()).isAir();
        BlockHitResult blockHit = hasBlock ? (BlockHitResult) target : null;
        BlockPos currentPos = blockHit != null ? blockHit.getBlockPos() : null;

        boolean canSee = true;
        if (blockHit != null && !mm.blockOverlay.throughWalls.isEnabled()) {
            Vec3d hitPos = blockHit.getPos();
            canSee = ctx.canSeePos(mc, hitPos.x, hitPos.y, hitPos.z);
        }

        if (hasBlock && canSee) {
            lastHoveredSide = blockHit.getSide();
            smoothBlockAlpha = Math.min(1f, smoothBlockAlpha + dt * 7.5f);
            Box targetBox = null;
            BlockState state = mc.world.getBlockState(currentPos);
            List<Box> shapes = state.getOutlineShape(mc.world, currentPos).getBoundingBoxes();
            if (!shapes.isEmpty()) {
                double minX = Double.POSITIVE_INFINITY;
                double minY = Double.POSITIVE_INFINITY;
                double minZ = Double.POSITIVE_INFINITY;
                double maxX = Double.NEGATIVE_INFINITY;
                double maxY = Double.NEGATIVE_INFINITY;
                double maxZ = Double.NEGATIVE_INFINITY;
                for (Box sb : shapes) {
                    if (sb.minX < minX) minX = sb.minX;
                    if (sb.minY < minY) minY = sb.minY;
                    if (sb.minZ < minZ) minZ = sb.minZ;
                    if (sb.maxX > maxX) maxX = sb.maxX;
                    if (sb.maxY > maxY) maxY = sb.maxY;
                    if (sb.maxZ > maxZ) maxZ = sb.maxZ;
                }
                targetBox = new Box(
                        currentPos.getX() + minX, currentPos.getY() + minY, currentPos.getZ() + minZ,
                        currentPos.getX() + maxX, currentPos.getY() + maxY, currentPos.getZ() + maxZ
                );
            }
            if (targetBox == null) {
                targetBox = new Box(currentPos.getX(), currentPos.getY(), currentPos.getZ(),
                        currentPos.getX() + 1.0, currentPos.getY() + 1.0, currentPos.getZ() + 1.0);
            }
            double targetCx = (targetBox.minX + targetBox.maxX) * 0.5;
            double targetCy = (targetBox.minY + targetBox.maxY) * 0.5;
            double targetCz = (targetBox.minZ + targetBox.maxZ) * 0.5;
            double targetW = targetBox.maxX - targetBox.minX;
            double targetH = targetBox.maxY - targetBox.minY;
            double targetD = targetBox.maxZ - targetBox.minZ;

            if (Double.isNaN(smoothBlockX) || !mm.blockOverlay.smoothTransition.isEnabled()) {
                smoothBlockX = targetCx;
                smoothBlockY = targetCy;
                smoothBlockZ = targetCz;
                smoothBlockW = targetW;
                smoothBlockH = targetH;
                smoothBlockD = targetD;
            } else {
                float speed = mm.blockOverlay.transitionSpeed.asFloat();
                float factor = Math.min(1f, dt * speed);
                smoothBlockX += (targetCx - smoothBlockX) * factor;
                smoothBlockY += (targetCy - smoothBlockY) * factor;
                smoothBlockZ += (targetCz - smoothBlockZ) * factor;
                smoothBlockW += (targetW - smoothBlockW) * factor;
                smoothBlockH += (targetH - smoothBlockH) * factor;
                smoothBlockD += (targetD - smoothBlockD) * factor;
            }
        } else {
            smoothBlockAlpha = Math.max(0f, smoothBlockAlpha - dt * 7.5f);
            if (smoothBlockAlpha <= 0.001f) {
                smoothBlockX = Double.NaN;
            }
        }

        String palName = mm.blockOverlay.palette.getValue();
        int baseCol = palette.resolvePalette(palName, mm.blockOverlay.color.getValue(),
                mm.blockOverlay.secondaryColor.getValue(), ctx.globalTime, mm.blockOverlay.colorSpeed.asFloat());
        int secCol = palette.resolveSecondaryPalette(palName, mm.blockOverlay.color.getValue(),
                mm.blockOverlay.secondaryColor.getValue(), ctx.globalTime, mm.blockOverlay.colorSpeed.asFloat());
        float breakProg = mm.blockOverlay.showBreak.isEnabled() ? VisualRenderer.readBreakProgress(mc) : 0f;

        if (smoothBlockAlpha > 0.01f && !Double.isNaN(smoothBlockX)) {
            double bMinX = smoothBlockX - smoothBlockW * 0.5;
            double bMinY = smoothBlockY - smoothBlockH * 0.5;
            double bMinZ = smoothBlockZ - smoothBlockD * 0.5;
            double bMaxX = smoothBlockX + smoothBlockW * 0.5;
            double bMaxY = smoothBlockY + smoothBlockH * 0.5;
            double bMaxZ = smoothBlockZ + smoothBlockD * 0.5;

            String shape = mm.blockOverlay.shape.getValue();
            String sidesMode = mm.blockOverlay.sidesMode.getValue();
            int alphaCol = AetherPalette.withAlpha(baseCol, Math.round(240f * smoothBlockAlpha));
            int fillCol = 0;
            if (mm.blockOverlay.fill.isEnabled() || "Заливка + Рамка".equals(shape) || "Голограмма".equals(shape)) {
                float fillA = (mm.blockOverlay.fillAlpha.asFloat() + breakProg * 55f) * smoothBlockAlpha;
                fillCol = AetherPalette.withAlpha(
                        "Голограмма".equals(shape) ? secCol : baseCol,
                        Math.round(Math.min(200f, fillA))
                );
            }

            boolean isCorners = "Углы".equals(shape) || "Скобка".equals(shape);
            float cornerRatio = "Скобка".equals(shape) ? 0.22f : mm.blockOverlay.cornerSize.asFloat();
            float thickness = mm.blockOverlay.thickness.asFloat();
            boolean hasGlow = mm.blockOverlay.glow.isEnabled() || "Свечение".equals(shape);

            if ("Нажатая грань".equals(sidesMode)) {
                if (hasGlow) {
                    ctx.render3DBoxFace(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                            lastHoveredSide,
                            AetherPalette.withAlpha(secCol, Math.round(75f * smoothBlockAlpha)),
                            thickness * 2.4f, 0);
                }
                ctx.render3DBoxFace(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                        lastHoveredSide, alphaCol, thickness, fillCol);
            } else if ("Контур + грань".equals(sidesMode)) {
                if (hasGlow) {
                    ctx.render3DBox(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                            AetherPalette.withAlpha(secCol, Math.round(62f * smoothBlockAlpha)),
                            thickness * 2.3f, 0, isCorners, cornerRatio);
                }
                ctx.render3DBox(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                        alphaCol, thickness, 0, isCorners, cornerRatio);
                int faceFill = fillCol != 0 ? fillCol : AetherPalette.withAlpha(secCol, Math.round(68f * smoothBlockAlpha));
                ctx.render3DBoxFace(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                        lastHoveredSide, AetherPalette.withAlpha(secCol, Math.round(230f * smoothBlockAlpha)),
                        thickness * 1.15f, faceFill);
            } else { // "Все грани"
                if (hasGlow) {
                    ctx.render3DBox(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                            AetherPalette.withAlpha(secCol, Math.round(68f * smoothBlockAlpha)),
                            thickness * 2.4f, 0, isCorners, cornerRatio);
                }
                ctx.render3DBox(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                        alphaCol, thickness, fillCol, isCorners, cornerRatio);
            }

            if ("Голограмма".equals(shape)) {
                double scanT = (ctx.globalTime * 0.9) % 1.0;
                double scanY = bMinY + scanT * (bMaxY - bMinY);
                ctx.render3DBox(vg, bMinX, scanY, bMinZ, bMaxX, scanY, bMaxZ,
                        AetherPalette.withAlpha(secCol, Math.round(220f * smoothBlockAlpha)),
                        Math.max(1.2f, thickness * 0.9f), 0, false, 0f);
            }
        }

        if (breakProg > 0.005f) {
            float rad = mm.blockOverlay.breakRadius.asFloat();
            String bStyle = mm.blockOverlay.breakStyle.getValue();
            int progCol = AetherPalette.lerpArgb(baseCol, secCol, breakProg);
            if ("Полоса".equals(bStyle) || "Полоска".equals(bStyle)) {
                float bw = 64f;
                float bh = 5f;
                float bx = screenW * 0.5f - bw * 0.5f;
                float by = screenH * 0.5f + 18f;
                Render2D.drawRoundedRect(vg, bx, by, bw, bh, 2.5f, AetherPalette.withAlpha(0xFF000000, 120));
                Render2D.drawRoundedRect(vg, bx, by, bw * Math.min(1f, breakProg), bh, 2.5f, progCol);
            } else if ("Всплывающий текст".equals(bStyle) || "Текст %".equals(bStyle)) {
                String pct = Math.round(breakProg * 100f) + "%";
                Render2D.drawTextBold(vg, pct, screenW * 0.5f, screenH * 0.5f + 18f, 10.5f,
                        progCol, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            } else {
                if ("Пульсирующий бокс".equals(bStyle) && !Double.isNaN(smoothBlockX)) {
                    double scale = 0.22 + 0.78 * breakProg;
                    double hw = smoothBlockW * 0.5 * scale;
                    double hh = smoothBlockH * 0.5 * scale;
                    double hd = smoothBlockD * 0.5 * scale;
                    ctx.render3DBox(vg, smoothBlockX - hw, smoothBlockY - hh, smoothBlockZ - hd,
                            smoothBlockX + hw, smoothBlockY + hh, smoothBlockZ + hd,
                            progCol, 1.5f, AetherPalette.withAlpha(progCol, 52), false, 0f);
                }
                Render2D.drawRadialProgressRing(vg, screenW * 0.5f, screenH * 0.5f, rad, 2.6f,
                        breakProg, AetherPalette.withAlpha(0xFF000000, 95), progCol, true);
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. PearlPredictModule (Zero-alloc simulation, 3D impact box, entity collision, ETA + owner)
    // -------------------------------------------------------------------------

    void renderPearlPredict(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.world == null || mc.player == null) return;

        int trackCount = 0;
        long worldTick = mc.world.getTime();
        boolean checkEntities = mm.pearlPredict.entityCollision.isEnabled();

        if (mm.pearlPredict.otherPlayers.isEnabled()) {
            for (Entity e : mc.world.getEntities()) {
                if (!(e instanceof EnderPearlEntity pearl) || !pearl.isAlive()) continue;
                if (trackCount >= MAX_PEARL_TRACKS - 1) break;
                Entity owner = pearl.getOwner();
                boolean isSelf = owner == mc.player;
                String ownerName = null;
                if (owner != null) {
                    ownerName = owner.getName().getString();
                    if (mm.nameProtect.isEnabled()) {
                        if (isSelf && mm.nameProtect.maskInNametag.isEnabled()) {
                            ownerName = mm.nameProtect.mask(ownerName);
                        } else if (!isSelf && mm.nameProtect.maskOthers.isEnabled()) {
                            ownerName = mm.nameProtect.mask(ownerName);
                        }
                    }
                }
                Vec3d lerped = pearl.getLerpedPos(tickDelta);
                PearlTrack dst = pearlTracks[trackCount++];
                copyOrSimulateInFlightPearl(mc, pearl, lerped, worldTick, checkEntities, isSelf, ownerName, dst);
            }
        }

        if (mm.pearlPredict.predictInHand.isEnabled() && trackCount < MAX_PEARL_TRACKS) {
            boolean holding = mc.player.getMainHandStack().isOf(Items.ENDER_PEARL)
                    || mc.player.getOffHandStack().isOf(Items.ENDER_PEARL);
            if (holding) {
                Vec3d eye = mc.player.getEyePos();
                Vec3d vel = mc.player.getRotationVector().multiply(1.5);
                PearlTrack dst = pearlTracks[trackCount++];
                simulatePearlInto(mc, eye.x, eye.y, eye.z, vel.x, vel.y, vel.z,
                        mc.player, checkEntities, true, null, dst);
            }
        }

        if (trackCount == 0) return;

        String palMode = mm.pearlPredict.palette.getValue();
        int selfCol = palette.resolvePalette(palMode, mm.pearlPredict.color.getValue(), ctx.globalTime, 1.0f);
        int enemyCol = mm.pearlPredict.enemyColor.getValue();
        float lineW = mm.pearlPredict.lineWidth.asFloat();
        boolean hasGlow = mm.pearlPredict.glow.isEnabled();
        boolean hasGradient = mm.pearlPredict.gradient.isEnabled();
        boolean showOwner = mm.pearlPredict.showOwnerName.isEnabled();
        boolean showTimer = mm.pearlPredict.showTimer.isEnabled();

        for (int pIdx = 0; pIdx < trackCount; pIdx++) {
            PearlTrack tr = pearlTracks[pIdx];
            int lineColor = tr.self ? selfCol : enemyCol;

            if (mm.pearlPredict.trajectory.isEnabled() && tr.count > 1) {
                if (hasGlow) {
                    strokePearlPath(vg, tr, AetherPalette.withAlpha(lineColor, 48), lineW + 4.0f);
                }
                if (hasGradient) {
                    for (int s = 0; s < tr.count - 1; s++) {
                        float progress = (float) s / (float) (tr.count - 1);
                        int segCol = AetherPalette.lerpArgb(lineColor, 0xFFFFFFFF, progress * 0.65f);
                        if (ctx.wts.projectClippedSegment(
                                tr.px[s], tr.py[s], tr.pz[s],
                                tr.px[s + 1], tr.py[s + 1], tr.pz[s + 1],
                                ctx.segScratch)) {
                            Render2D.drawLine(vg, ctx.segScratch[0], ctx.segScratch[1],
                                    ctx.segScratch[2], ctx.segScratch[3], lineW, segCol);
                        }
                    }
                } else {
                    strokePearlPath(vg, tr, lineColor, lineW);
                }
            }

            double ix = tr.hitX;
            double iy = tr.hitY;
            double iz = tr.hitZ;

            if (mm.pearlPredict.landingRing.isEnabled()) {
                float baseR = mm.pearlPredict.ringSize.asFloat();
                float pulse = mm.pearlPredict.pulseRing.isEnabled()
                        ? (0.86f + 0.18f * (float) Math.sin(ctx.globalTime * 5.2))
                        : 1.0f;
                ctx.drawHolographicGroundDisc(vg, ix, iy + 0.04, iz, baseR * pulse,
                        2.1f, lineColor, true, 34);
                if (mm.pearlPredict.pulseRing.isEnabled()) {
                    float wave = (ctx.globalTime * 0.85f) % 1.0f;
                    ctx.drawHolographicGroundDisc(vg, ix, iy + 0.045, iz, baseR * (0.4f + wave * 0.9f),
                            1.2f, AetherPalette.withAlpha(lineColor, Math.round((1f - wave) * 180f)), false, 0);
                }
            }

            // Real 3D impact box (fixing old 2D rect bug)
            if (mm.pearlPredict.impactBox.isEnabled()) {
                if (hasGlow) {
                    ctx.render3DBox(vg, ix - 0.25, iy, iz - 0.25, ix + 0.25, iy + 0.50, iz + 0.25,
                            AetherPalette.withAlpha(lineColor, 60), 3.4f, 0, false, 0f);
                }
                ctx.render3DBox(vg, ix - 0.25, iy, iz - 0.25, ix + 0.25, iy + 0.50, iz + 0.25,
                        AetherPalette.withAlpha(lineColor, 230), 1.45f,
                        AetherPalette.withAlpha(lineColor, 48), false, 0f);
            }

            if ((showTimer || (showOwner && tr.ownerName != null))
                    && ctx.wts.project(ix, iy + 0.62, iz, ctx.ptScratch)) {
                String timePart = showTimer ? String.format(Locale.ROOT, "%.1fs", tr.etaSec) : "";
                String ownerPart = (showOwner && tr.ownerName != null && !tr.ownerName.isEmpty()) ? tr.ownerName : "";
                String badgeText;
                if (!ownerPart.isEmpty() && !timePart.isEmpty()) {
                    badgeText = ownerPart + " · " + timePart;
                } else if (!ownerPart.isEmpty()) {
                    badgeText = ownerPart;
                } else {
                    badgeText = timePart;
                }
                if (!badgeText.isEmpty()) {
                    float tx = ctx.ptScratch[0];
                    float ty = ctx.ptScratch[1];
                    float badgeW = Math.max(34f, Render2D.measureTextBold(vg, badgeText, 8.8f) + 12f);
                    float badgeH = 16f;
                    Render2D.drawRoundedRect(vg, tx - badgeW * 0.5f, ty - badgeH * 0.5f, badgeW, badgeH,
                            4.5f, AetherPalette.withAlpha(palette.surfaceContainerHigh, 215));
                    Render2D.drawRoundedOutline(vg, tx - badgeW * 0.5f, ty - badgeH * 0.5f, badgeW, badgeH,
                            4.5f, 1.0f, AetherPalette.withAlpha(lineColor, 210));
                    Render2D.drawTextBold(vg, badgeText, tx, ty + 0.4f, 8.8f, palette.onSurface,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }
    }

    private void strokePearlPath(long vg, PearlTrack tr, int argb, float strokeWidth) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor cLine = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            boolean started = false;
            for (int i = 0; i < tr.count; i++) {
                if (ctx.wts.project(tr.px[i], tr.py[i], tr.pz[i], ctx.ptScratch)) {
                    if (!started) {
                        NanoVG.nvgMoveTo(vg, ctx.ptScratch[0], ctx.ptScratch[1]);
                        started = true;
                    } else {
                        NanoVG.nvgLineTo(vg, ctx.ptScratch[0], ctx.ptScratch[1]);
                    }
                } else {
                    started = false;
                }
            }
            NanoVG.nvgStrokeWidth(vg, strokeWidth);
            NanoVG.nvgStrokeColor(vg, cLine);
            NanoVG.nvgStroke(vg);
        }
    }

    private void copyOrSimulateInFlightPearl(
            MinecraftClient mc,
            EnderPearlEntity pearl,
            Vec3d lerped,
            long worldTick,
            boolean checkEntities,
            boolean isSelf,
            String ownerName,
            PearlTrack dst
    ) {
        int id = pearl.getId();
        PearlTrack slot = null;
        PearlTrack freeSlot = pearlEntityCache[0];
        long oldestTick = Long.MAX_VALUE;
        for (PearlTrack c : pearlEntityCache) {
            if (c.entityId == id) {
                slot = c;
                break;
            }
            if (c.simulatedTick < oldestTick) {
                oldestTick = c.simulatedTick;
                freeSlot = c;
            }
        }
        if (slot == null) {
            slot = freeSlot;
        }
        boolean cacheHit = slot.entityId == id && Math.abs(worldTick - slot.simulatedTick) <= 1L;
        if (!cacheHit) {
            Vec3d vel = pearl.getVelocity();
            simulatePearlInto(mc, pearl.getX(), pearl.getY(), pearl.getZ(),
                    vel.x, vel.y, vel.z, pearl.getOwner(), checkEntities, isSelf, ownerName, slot);
            slot.entityId = id;
            slot.simulatedTick = worldTick;
        }
        // Copy cached path while anchoring point[0] smoothly to current lerped render position
        dst.count = slot.count;
        if (slot.count > 0) {
            System.arraycopy(slot.px, 0, dst.px, 0, slot.count);
            System.arraycopy(slot.py, 0, dst.py, 0, slot.count);
            System.arraycopy(slot.pz, 0, dst.pz, 0, slot.count);
            dst.px[0] = lerped.x;
            dst.py[0] = lerped.y;
            dst.pz[0] = lerped.z;
        }
        dst.hitX = slot.hitX;
        dst.hitY = slot.hitY;
        dst.hitZ = slot.hitZ;
        dst.etaSec = slot.etaSec;
        dst.self = isSelf;
        dst.ownerName = ownerName;
    }

    private void simulatePearlInto(
            MinecraftClient mc,
            double startX, double startY, double startZ,
            double vx, double vy, double vz,
            Entity ignoreEntity,
            boolean checkEntities,
            boolean isSelf,
            String ownerName,
            PearlTrack out
    ) {
        double x = startX;
        double y = startY;
        double z = startZ;
        out.px[0] = x;
        out.py[0] = y;
        out.pz[0] = z;
        out.startX = x;
        out.startY = y;
        out.startZ = z;
        int len = 1;
        double hitX = x;
        double hitY = y;
        double hitZ = z;
        int hitTick = 0;
        Entity rayEntity = ignoreEntity != null ? ignoreEntity : mc.player;
        int minWorldY = mc.world.getBottomY();

        for (int step = 0; step < MAX_PEARL_STEPS; step++) {
            double nx = x + vx;
            double ny = y + vy;
            double nz = z + vz;
            Vec3d from = new Vec3d(x, y, z);
            Vec3d to = new Vec3d(nx, ny, nz);

            BlockHitResult bhr = mc.world.raycast(new RaycastContext(
                    from, to,
                    RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE,
                    rayEntity
            ));
            boolean hitBlock = bhr != null && bhr.getType() == HitResult.Type.BLOCK;
            Vec3d bestHit = hitBlock ? bhr.getPos() : null;
            double bestDistSq = bestHit != null ? from.squaredDistanceTo(bestHit) : Double.POSITIVE_INFINITY;

            if (checkEntities) {
                Box segBox = new Box(Math.min(x, nx), Math.min(y, ny), Math.min(z, nz),
                        Math.max(x, nx), Math.max(y, ny), Math.max(z, nz)).expand(0.35);
                List<Entity> candidates = mc.world.getOtherEntities(rayEntity, segBox,
                        ent -> ent instanceof LivingEntity && ent.isAlive() && !ent.isSpectator());
                for (Entity cand : candidates) {
                    Optional<Vec3d> eHit = cand.getBoundingBox().expand(0.25).raycast(from, to);
                    if (eHit.isPresent()) {
                        double dSq = from.squaredDistanceTo(eHit.get());
                        if (dSq < bestDistSq) {
                            bestDistSq = dSq;
                            bestHit = eHit.get();
                        }
                    }
                }
            }

            if (bestHit != null) {
                out.px[len] = bestHit.x;
                out.py[len] = bestHit.y;
                out.pz[len] = bestHit.z;
                len++;
                hitX = bestHit.x;
                hitY = bestHit.y;
                hitZ = bestHit.z;
                hitTick = step + 1;
                break;
            }

            out.px[len] = nx;
            out.py[len] = ny;
            out.pz[len] = nz;
            len++;
            x = nx;
            y = ny;
            z = nz;
            vx *= 0.99;
            vy = vy * 0.99 - 0.03;
            vz *= 0.99;

            if (y < minWorldY) {
                hitX = x;
                hitY = y;
                hitZ = z;
                hitTick = step + 1;
                break;
            }
            hitX = x;
            hitY = y;
            hitZ = z;
            hitTick = step + 1;
        }

        out.count = len;
        out.hitX = hitX;
        out.hitY = hitY;
        out.hitZ = hitZ;
        out.etaSec = hitTick / 20.0;
        out.self = isSelf;
        out.ownerName = ownerName;
    }

    // -------------------------------------------------------------------------
    // 5. ProjectilesModule (offhand check, Wind Charge, real drag/gravity, in-flight raycasts)
    // -------------------------------------------------------------------------

    void renderProjectiles(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette) {
        if (mc.player == null || mc.world == null) return;

        boolean allowWindCharge = mm.projectiles.windChargeSupport.isEnabled();
        ItemStack main = mc.player.getMainHandStack();
        ItemStack off = mc.player.getOffHandStack();
        ItemStack held;
        if (isSupportedProjectileItem(main.getItem(), allowWindCharge)) {
            held = main;
        } else if (mm.projectiles.checkOffhand.isEnabled() && isSupportedProjectileItem(off.getItem(), allowWindCharge)) {
            held = off;
        } else {
            held = main;
        }

        Item item = held.getItem();
        boolean isBow = item instanceof BowItem;
        boolean isCrossbow = item instanceof CrossbowItem;
        boolean isPearl = item == Items.ENDER_PEARL;
        boolean isSnowball = item == Items.SNOWBALL;
        boolean isEgg = item == Items.EGG;
        boolean isTrident = item instanceof TridentItem;
        boolean isPotion = item == Items.SPLASH_POTION || item == Items.LINGERING_POTION;
        boolean isXpBottle = item == Items.EXPERIENCE_BOTTLE;
        boolean isWindCharge = allowWindCharge && (item instanceof WindChargeItem || item == Items.WIND_CHARGE);
        boolean hasProjectile = isBow || isCrossbow || isPearl || isSnowball || isEgg
                || isTrident || isPotion || isXpBottle || isWindCharge;

        String typeFilter = mm.projectiles.type.getValue();
        boolean filterMatch = switch (typeFilter) {
            case "Лук" -> isBow || isCrossbow || isTrident;
            case "Жемчуг" -> isPearl;
            case "Снежки" -> isSnowball || isEgg || isPotion || isXpBottle;
            case "Ветровой заряд" -> isWindCharge;
            default -> true;
        };

        boolean pearlHandledByPredict = isPearl && mm.pearlPredict.isEnabled() && mm.pearlPredict.predictInHand.isEnabled();

        int selfCol = palette.resolvePalette(mm.projectiles.palette.getValue(), mm.projectiles.color.getValue(),
                ctx.globalTime, mm.projectiles.colorSpeed.asFloat());
        int enemyCol = mm.projectiles.enemyColor.getValue();
        float thickness = mm.projectiles.thickness.asFloat();
        float gravScale = mm.projectiles.gravityScale.asFloat();

        if (!pearlHandledByPredict && filterMatch && (!mm.projectiles.onlyHeld.isEnabled() || hasProjectile)) {
            double initialSpeed;
            double gravity;
            double drag = 0.99;
            if (isBow) {
                int useTicks = mc.player.getItemUseTime();
                float pull = BowItem.getPullProgress(useTicks);
                if (pull < 0.15f) pull = 1.0f;
                initialSpeed = pull * 3.0;
                gravity = 0.05;
            } else if (isCrossbow) {
                initialSpeed = 3.15;
                gravity = 0.05;
            } else if (isTrident) {
                initialSpeed = 2.5;
                gravity = 0.05;
            } else if (isPearl || isSnowball || isEgg) {
                initialSpeed = 1.5;
                gravity = 0.03;
            } else if (isPotion) {
                initialSpeed = 0.5;
                gravity = 0.05;
            } else if (isXpBottle) {
                initialSpeed = 0.7;
                gravity = 0.07;
            } else if (isWindCharge) {
                initialSpeed = 1.5;
                gravity = 0.0;
                drag = 0.95;
            } else {
                initialSpeed = 2.0;
                gravity = 0.04;
            }
            gravity *= gravScale;

            double yawRad = Math.toRadians(mc.player.getYaw());
            double pitchRad = Math.toRadians(mc.player.getPitch());
            double cosP = Math.cos(pitchRad);
            double dirX = -Math.sin(yawRad) * cosP;
            double dirY = -Math.sin(pitchRad);
            double dirZ = Math.cos(yawRad) * cosP;

            Vec3d eye = mc.player.getEyePos();
            double px = eye.x;
            double py = eye.y;
            double pz = eye.z;
            double vx = dirX * initialSpeed;
            double vy = dirY * initialSpeed;
            double vz = dirZ * initialSpeed;

            int dots = Math.max(16, (int) Math.round(mm.projectiles.dots.getValue()));
            boolean prev = false;
            float sx0 = 0f;
            float sy0 = 0f;
            float lastX = 0f;
            float lastY = 0f;
            boolean hasImpact = false;

            for (int i = 0; i < dots; i++) {
                double nextX = px + vx;
                double nextY = py + vy;
                double nextZ = pz + vz;

                Vec3d from = new Vec3d(px, py, pz);
                Vec3d to = new Vec3d(nextX, nextY, nextZ);
                BlockHitResult hit = mc.world.raycast(new RaycastContext(
                        from, to,
                        RaycastContext.ShapeType.COLLIDER,
                        RaycastContext.FluidHandling.NONE,
                        mc.player
                ));
                boolean collided = hit.getType() != HitResult.Type.MISS;
                if (collided) {
                    Vec3d hitPos = hit.getPos();
                    nextX = hitPos.x;
                    nextY = hitPos.y;
                    nextZ = hitPos.z;
                }

                px = nextX;
                py = nextY;
                pz = nextZ;
                vy -= gravity;
                vx *= drag;
                vy *= drag;
                vz *= drag;

                if (ctx.wts.project(px, py, pz, ctx.ptScratch)) {
                    float t = (float) i / dots;
                    float alpha = 255f * (1f - t * 0.5f);
                    if (prev) {
                        Render2D.drawTaperedLine(vg, sx0, sy0, ctx.ptScratch[0], ctx.ptScratch[1],
                                thickness * (1f - t * 0.5f), thickness * (1f - (t + 1f / dots) * 0.5f),
                                AetherPalette.withAlpha(selfCol, Math.round(alpha)),
                                AetherPalette.withAlpha(selfCol, Math.round(alpha * 0.2f)));
                    }
                    Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                            1.6f + (1f - t) * 0.8f, AetherPalette.withAlpha(selfCol, Math.round(alpha)));
                    if (isPearl && mm.projectiles.pearlParticles.isEnabled() && i % 2 == 0) {
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                3.6f * (1f - t * 0.4f), AetherPalette.withAlpha(selfCol, Math.round(alpha * 0.35f)));
                    }
                    sx0 = ctx.ptScratch[0];
                    sy0 = ctx.ptScratch[1];
                    lastX = ctx.ptScratch[0];
                    lastY = ctx.ptScratch[1];
                    prev = true;
                    hasImpact = true;
                } else {
                    prev = false;
                }

                if (collided) break;
            }

            if (hasImpact) {
                float pulse = 0.75f + 0.25f * (float) Math.sin(ctx.globalTime * 5.0);
                Render2D.drawRing(vg, lastX, lastY, 5.5f * pulse, 1.3f, AetherPalette.withAlpha(selfCol, 150));
                Render2D.drawCircle(vg, lastX, lastY, 2.2f, AetherPalette.withAlpha(selfCol, 210));
                if (mm.projectiles.hitLandingCircle.isEnabled()) {
                    float landR = mm.projectiles.landingRadius.asFloat();
                    ctx.drawHolographicGroundDisc(vg, px, py + 0.03, pz, landR, 1.8f, selfCol, true, 32);
                }
                if (mm.projectiles.showDistance.isEnabled()) {
                    String distStr = String.format(Locale.ROOT, "%.1fm", eye.distanceTo(new Vec3d(px, py, pz)));
                    Render2D.drawTextBold(vg, distStr, lastX, lastY - 9f, 9.2f,
                            AetherPalette.withAlpha(0xFFFFFFFF, 220),
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }

        if (mm.projectiles.trackInFlight.isEnabled()) {
            for (Entity e : mc.world.getEntities()) {
                if (!(e instanceof ProjectileEntity proj) || !proj.isAlive()) continue;
                if (proj instanceof EnderPearlEntity && mm.pearlPredict.isEnabled() && mm.pearlPredict.otherPlayers.isEnabled()) {
                    continue;
                }
                if (proj instanceof AbstractWindChargeEntity && !allowWindCharge) {
                    continue;
                }
                Vec3d vel = proj.getVelocity();
                if (vel.lengthSquared() < 0.01) continue;

                double tpx = proj.getX();
                double tpy = proj.getY();
                double tpz = proj.getZ();
                double tvx = vel.x;
                double tvy = vel.y;
                double tvz = vel.z;

                double pGrav;
                double pDrag = 0.99;
                if (proj instanceof AbstractWindChargeEntity) {
                    pGrav = 0.0;
                    pDrag = 0.95;
                } else if (proj instanceof ExperienceBottleEntity) {
                    pGrav = 0.07;
                } else if (proj instanceof PersistentProjectileEntity || proj instanceof TridentEntity || proj instanceof PotionEntity) {
                    pGrav = 0.05;
                } else {
                    pGrav = 0.03;
                }
                pGrav *= gravScale;

                boolean isSelfOwner = proj.getOwner() == mc.player;
                int pCol = isSelfOwner ? selfCol : enemyCol;
                boolean pPrev = false;
                float psx0 = 0f;
                float psy0 = 0f;
                float plastX = 0f;
                float plastY = 0f;
                boolean pImpact = false;

                for (int s = 0; s < 36; s++) {
                    double nx = tpx + tvx;
                    double ny = tpy + tvy;
                    double nz = tpz + tvz;

                    BlockHitResult bhr = mc.world.raycast(new RaycastContext(
                            new Vec3d(tpx, tpy, tpz),
                            new Vec3d(nx, ny, nz),
                            RaycastContext.ShapeType.COLLIDER,
                            RaycastContext.FluidHandling.NONE,
                            proj
                    ));
                    boolean collided = bhr.getType() != HitResult.Type.MISS;
                    if (collided) {
                        Vec3d hitPos = bhr.getPos();
                        nx = hitPos.x;
                        ny = hitPos.y;
                        nz = hitPos.z;
                    }

                    tpx = nx;
                    tpy = ny;
                    tpz = nz;
                    tvy -= pGrav;
                    tvx *= pDrag;
                    tvy *= pDrag;
                    tvz *= pDrag;

                    if (ctx.wts.project(tpx, tpy, tpz, ctx.ptScratch)) {
                        if (pPrev) {
                            Render2D.drawLine(vg, psx0, psy0, ctx.ptScratch[0], ctx.ptScratch[1],
                                    1.5f, AetherPalette.withAlpha(pCol, 190));
                        }
                        psx0 = ctx.ptScratch[0];
                        psy0 = ctx.ptScratch[1];
                        plastX = ctx.ptScratch[0];
                        plastY = ctx.ptScratch[1];
                        pPrev = true;
                        pImpact = true;
                    } else {
                        pPrev = false;
                    }
                    if (collided) break;
                }
                if (pImpact) {
                    Render2D.drawRing(vg, plastX, plastY, 4.2f, 1.2f, AetherPalette.withAlpha(pCol, 210));
                    Render2D.drawCircle(vg, plastX, plastY, 1.8f, pCol);
                    if (mm.projectiles.hitLandingCircle.isEnabled()) {
                        ctx.drawHolographicGroundDisc(vg, tpx, tpy + 0.03, tpz,
                                mm.projectiles.landingRadius.asFloat() * 0.75f, 1.4f, pCol, true, 24);
                    }
                    boolean wantOwner = mm.projectiles.showOwnerLabel.isEnabled();
                    boolean wantDist = mm.projectiles.showDistance.isEnabled();
                    if (wantOwner || wantDist) {
                        String ownerBadge = isSelfOwner
                                ? I18n.tr("Свой", "Self")
                                : I18n.tr("Враг", "Enemy");
                        String distBadge = String.format(Locale.ROOT, "%.0fm",
                                mc.player.getEyePos().distanceTo(new Vec3d(tpx, tpy, tpz)));
                        String tag = (wantOwner && wantDist)
                                ? (ownerBadge + " · " + distBadge)
                                : (wantOwner ? ownerBadge : distBadge);
                        Render2D.drawTextBold(vg, tag, plastX, plastY - 8.5f, 8.5f,
                                AetherPalette.withAlpha(pCol, 240),
                                NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                    }
                }
            }
        }
    }

    private static boolean isSupportedProjectileItem(Item item, boolean allowWindCharge) {
        return item instanceof BowItem
                || item instanceof CrossbowItem
                || item instanceof TridentItem
                || item == Items.ENDER_PEARL
                || item == Items.SNOWBALL
                || item == Items.EGG
                || item == Items.SPLASH_POTION
                || item == Items.LINGERING_POTION
                || item == Items.EXPERIENCE_BOTTLE
                || (allowWindCharge && (item instanceof WindChargeItem || item == Items.WIND_CHARGE));
    }

    // -------------------------------------------------------------------------
    // 6. ItemRadiusModule, WaypointsModule, TNTTimerModule
    // -------------------------------------------------------------------------

    void renderItemRadius(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.player == null || mc.world == null) return;
        String mode = mm.itemRadius.target.getValue();
        float baseR = mm.itemRadius.radius.asFloat();
        float pulse = mm.itemRadius.pulsate.isEnabled()
                ? 1f + 0.08f * (float) Math.sin(ctx.globalTime * mm.itemRadius.pulseSpeed.asFloat() * 3.0)
                : 1f;
        float r = baseR * pulse;
        int col = palette.resolvePalette(mm.itemRadius.palette.getValue(), mm.itemRadius.color.getValue(),
                ctx.globalTime, 1.0f);
        float thick = mm.itemRadius.thickness.asFloat();
        boolean fill = mm.itemRadius.fill.isEnabled();
        int fillA = Math.round(mm.itemRadius.fillAlpha.asFloat());

        if ("Игрок".equals(mode) || "Оба".equals(mode)) {
            Vec3d pp = mc.player.getLerpedPos(tickDelta);
            ctx.drawHolographicGroundDisc(vg, pp.x, pp.y + 0.02, pp.z, r, thick, col, fill, fillA);
        }

        if ("Предметы".equals(mode) || "Оба".equals(mode)) {
            boolean throughWalls = mm.itemRadius.throughWalls.isEnabled();
            for (Entity e : mc.world.getEntities()) {
                if (!(e instanceof ItemEntity item)) continue;
                if (!throughWalls && !mc.player.canSee(item)) continue;
                if (mc.player.squaredDistanceTo(item) > 256.0) continue;

                Vec3d ip = item.getLerpedPos(tickDelta);
                float itemR = 0.85f * pulse;
                ctx.drawHolographicGroundDisc(vg, ip.x, ip.y + 0.02, ip.z, itemR,
                        thick * 0.85f, col, fill, Math.round(fillA * 0.7f));

                if (mm.itemRadius.showItemCount.isEnabled() && ctx.wts.project(ip.x, ip.y + 0.55, ip.z, ctx.ptScratch)) {
                    ItemStack stack = item.getStack();
                    String badge = stack.getName().getString();
                    if (stack.getCount() > 1) badge += " ×" + stack.getCount();
                    float bw = Render2D.measureText(vg, badge, 8.5f) + 12f;
                    float bh = 15f;
                    float bx = ctx.ptScratch[0] - bw * 0.5f;
                    float by = ctx.ptScratch[1] - bh * 0.5f;
                    Render2D.drawGlowBox(vg, bx, by, bw, bh, 4f, 2f, AetherPalette.withAlpha(col, 50));
                    Render2D.drawRoundedRect(vg, bx, by, bw, bh, 4f, AetherPalette.withAlpha(palette.surface, 215));
                    Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 4f, 1.2f, AetherPalette.withAlpha(col, 190));
                    Render2D.drawText(vg, badge, ctx.ptScratch[0], by + bh * 0.5f, 8.5f, palette.onSurface,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }
    }

    void renderWaypoints(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette) {
        if (mc.player == null || mc.world == null) return;
        String curDim = mc.world.getRegistryKey().getValue().toString();
        String curWorld = WaypointsModule.resolveCurrentWorldKey(mc);
        boolean allowNetherConv = mm.waypoints.netherConversion.isEnabled();
        double maxDist = mm.waypoints.maxDistance.getValue();
        float sc = mm.waypoints.scale.asFloat();
        String style = mm.waypoints.style.getValue();
        int defaultCol = mm.waypoints.color.getValue();

        for (var wp : mm.waypoints.getWaypoints()) {
            if (!wp.visible) continue;
            if (wp.worldKey != null && !wp.worldKey.isEmpty() && !"global".equals(wp.worldKey)
                    && !curWorld.equals(wp.worldKey)) {
                continue;
            }

            double wx = wp.x;
            double wy = wp.y;
            double wz = wp.z;
            String dimTag = "";
            if (!curDim.equals(wp.dimension)) {
                if (!allowNetherConv) continue;
                if (curDim.contains("overworld") && wp.dimension != null && wp.dimension.contains("nether")) {
                    wx *= 8.0;
                    wz *= 8.0;
                    dimTag = " [N]";
                } else if (curDim.contains("nether") && wp.dimension != null && wp.dimension.contains("overworld")) {
                    wx /= 8.0;
                    wz /= 8.0;
                    dimTag = " [OW]";
                } else {
                    continue;
                }
            }

            double dist = Math.hypot(wx - mc.player.getX(), Math.hypot(wy - mc.player.getY(), wz - mc.player.getZ()));
            if (dist > maxDist) continue;
            int col = wp.color != 0 ? wp.color : defaultCol;

            if (mm.waypoints.showBeam.isEnabled()
                    && ctx.wts.projectClippedSegment(wx, wy, wz, wx, wy + 52.0, wz, ctx.segScratch)) {
                Render2D.drawTaperedLine(vg, ctx.segScratch[0], ctx.segScratch[1],
                        ctx.segScratch[2], ctx.segScratch[3],
                        3.2f * sc, 0.7f * sc, AetherPalette.withAlpha(col, 140), AetherPalette.withAlpha(col, 0));
            }

            if (ctx.wts.project(wx, wy + 1.2, wz, ctx.ptScratch)) {
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];
                float r = 7.2f * sc;
                if ("Кольцо".equals(style)) {
                    Render2D.drawRing(vg, sx, sy, r, 1.9f * sc, col);
                    Render2D.drawCircle(vg, sx, sy, r * 0.38f, AetherPalette.withAlpha(0xFFFFFFFF, 220));
                } else if ("Маяк".equals(style)) {
                    Render2D.drawCircle(vg, sx, sy, r * 1.35f, AetherPalette.withAlpha(col, 60));
                    Render2D.drawCircle(vg, sx, sy, r * 0.62f, col);
                } else { // "Ромб"
                    Render2D.drawLine(vg, sx, sy - r, sx + r, sy, 1.9f * sc, col);
                    Render2D.drawLine(vg, sx + r, sy, sx, sy + r, 1.9f * sc, col);
                    Render2D.drawLine(vg, sx, sy + r, sx - r, sy, 1.9f * sc, col);
                    Render2D.drawLine(vg, sx - r, sy, sx, sy - r, 1.9f * sc, col);
                }
                String label = (mm.waypoints.showDistance.isEnabled()
                        ? wp.name + " · " + Math.round(dist) + "m"
                        : wp.name) + dimTag;
                float tw = Render2D.measureTextBold(vg, label, 8.6f * sc) + 10f;
                Render2D.drawRoundedRect(vg, sx - tw * 0.5f, sy - r - 18f * sc, tw, 13f * sc, 4f,
                        AetherPalette.withAlpha(palette.surface, 200));
                Render2D.drawRoundedOutline(vg, sx - tw * 0.5f, sy - r - 18f * sc, tw, 13f * sc, 4f,
                        0.75f, AetherPalette.withAlpha(col, 140));
                Render2D.drawTextBold(vg, label, sx, sy - r - 11.5f * sc, 8.6f * sc, col,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }

    void renderTntTimer(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.world == null || mc.player == null) return;
        double maxDistSq = mm.tntTimer.maxDistance.getValue() * mm.tntTimer.maxDistance.getValue();
        float sc = mm.tntTimer.scale.asFloat();
        boolean twoDec = "0.01s".equals(mm.tntTimer.decimals.getValue());
        boolean showRing = mm.tntTimer.showBlastRing.isEnabled();
        boolean showArc = mm.tntTimer.showProgressRing.isEnabled();
        boolean showCreepers = mm.tntTimer.showCreepers.isEnabled();

        for (Entity e : mc.world.getEntities()) {
            if (!e.isAlive() || e.squaredDistanceTo(mc.player) > maxDistSq) continue;

            float remainingSec = -1f;
            float progress = 0f;
            float blastR = 4.0f;
            double labelYOff = e.getHeight() + 0.45;

            if (e instanceof TntEntity tnt) {
                int fuse = Math.max(0, tnt.getFuse());
                remainingSec = Math.max(0f, (fuse - tickDelta) / 20f);
                progress = Math.max(0f, Math.min(1f, 1f - remainingSec / 4.0f));
                blastR = 4.0f;
            } else if (showCreepers && e instanceof CreeperEntity creeper) {
                float fuseProg = creeper.getLerpedFuseTime(tickDelta);
                if (fuseProg > 0.01f || creeper.isIgnited() || creeper.getFuseSpeed() > 0) {
                    progress = Math.max(0f, Math.min(1f, fuseProg));
                    remainingSec = Math.max(0f, (1f - progress) * 1.5f);
                    blastR = creeper.isCharged() ? 6.0f : 3.0f;
                }
            }
            if (remainingSec < 0f) continue;

            Vec3d pos = e.getLerpedPos(tickDelta);
            int timerCol = progress < 0.5f
                    ? AetherPalette.lerpArgb(0xFF34D399, 0xFFF59E0B, progress * 2f)
                    : AetherPalette.lerpArgb(0xFFF59E0B, 0xFFEF4444, (progress - 0.5f) * 2f);

            if (showRing) {
                ctx.drawHolographicGroundDisc(vg, pos.x, pos.y + 0.05, pos.z, blastR, 1.6f,
                        AetherPalette.withAlpha(timerCol, 190), false, 0);
            }

            if (ctx.wts.project(pos.x, pos.y + labelYOff, pos.z, ctx.ptScratch)) {
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];
                String label = twoDec
                        ? String.format(Locale.ROOT, "%.2fs", remainingSec)
                        : String.format(Locale.ROOT, "%.1fs", remainingSec);
                float fontSize = 9.5f * sc;
                float arcPad = showArc ? 14f * sc : 0f;
                float tw = Render2D.measureTextBold(vg, label, fontSize) + 12f * sc + arcPad;
                float th = 17f * sc;
                float bx = sx - tw * 0.5f;
                float by = sy - th * 0.5f;

                Render2D.drawRoundedRect(vg, bx, by, tw, th, 5f * sc,
                        AetherPalette.withAlpha(palette.surfaceContainerHigh, 220));
                Render2D.drawRoundedOutline(vg, bx, by, tw, th, 5f * sc, 1.0f,
                        AetherPalette.withAlpha(timerCol, 200));
                if (showArc) {
                    Render2D.drawRadialProgressRing(vg, bx + 9f * sc, sy, 4.6f * sc, 1.6f,
                            1f - progress, AetherPalette.withAlpha(palette.onSurfaceVariant, 70), timerCol);
                }
                Render2D.drawTextBold(vg, label, bx + arcPad + (tw - arcPad) * 0.5f, sy, fontSize, timerCol,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }
}
