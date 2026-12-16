package dev.aetherclient.client.render;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.TridentItem;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Unified, zero-clutter renderer for all world-projected and screen-space visual modules.
 */
public final class VisualRenderer {
    /** Minimal lock-free object pool to avoid per-frame allocation churn in hot render paths. */
    private static final class Pool<T> {
        private final ArrayDeque<T> free = new ArrayDeque<>();
        private final Supplier<T> factory;
        private final Consumer<T> reset;

        Pool(Supplier<T> factory) {
            this(factory, null);
        }

        Pool(Supplier<T> factory, Consumer<T> reset) {
            this.factory = factory;
            this.reset = reset;
        }

        T acquire() {
            T v = free.pollLast();
            return v != null ? v : factory.get();
        }

        void release(T v) {
            if (reset != null) reset.accept(v);
            if (free.size() < 512) free.addLast(v);
        }
    }

    private static final class JumpCircle {
        double x, y, z;
        float age;
        float maxAge;
        float maxRadius;
    }

    private static final class TrailPoint {
        double x, y, z;
        long timeMs;
    }

    private static final class BreadcrumbPoint {
        double x, y, z;
        long timeMs;
    }

    private static final class HitSpark {
        double x, y, z;
        double vx, vy, vz;
        float age;
        float maxAge;
    }

    private static final class HitTint {
        Entity entity;
        long timeMs;
    }

    private static final class AmbientParticle {
        double x, y, z;
        float vx, vy, vz, size, phase;
    }

    private static final class FloatingDamage {
        LivingEntity target;
        double offsetX, offsetZ;
        double baseOffsetY;
        double riseY;
        double lastX, lastY, lastZ;
        float amount;
        boolean isHeal;
        float age;
        float maxAge;
        float vy;
    }

    private static final class WorldParticle {
        double x, y, z;
        double vx, vy, vz;
        float size;
        float rot;
        float spinSpeed;
        float age;
        float maxAge;
        float wobblePhase;
    }

    private static final class ActiveKillEffect {
        double x, y, z;
        float age;
        float maxAge;
        String type;
        int color;
        int secColor;
        float scale;
        double[] boltX;
        double[] boltY;
        double[] boltZ;
    }

    private static final class TotemRing {
        double x, y, z;
        float age;
        float maxAge;
        float maxRadius;
        int color;
    }

    private final WorldToScreen wts = new WorldToScreen();
    private final float[] ptScratch = new float[3];
    private final float[] ptScratch2 = new float[3];
    private final float[] ptScratch3 = new float[3];
    private final float[] ptScratch4 = new float[3];
    private final float[] segScratch = new float[4];
    private final float[] boxRect = new float[4];
    private final float[] arrowAnglesScratch = new float[64];
    private final Vector3f dirVec = new Vector3f();

    private static final int[][] CUBE_EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };
    private static final int[][] CUBE_FACES = {
            {0, 1, 2, 3}, // Bottom
            {4, 5, 6, 7}, // Top
            {0, 1, 5, 4}, // North
            {3, 2, 6, 7}, // South
            {0, 3, 7, 4}, // West
            {1, 2, 6, 5}  // East
    };
    private final float[][] boxCornersScratch = new float[8][3];
    private final boolean[] boxCornersVis = new boolean[8];
    private final float[] polyScratchX = new float[4];
    private final float[] polyScratchY = new float[4];
    private final float[] hatBaseScrX = new float[65];
    private final float[] hatBaseScrY = new float[65];
    private final float[] hatBaseDepth = new float[65];
    private final boolean[] hatBaseVis = new boolean[65];
    private final int[] hatOrderScratch = new int[65];
    private final float[][] targetMidPts = new float[6][2];
    private final boolean[] targetMidVis = new boolean[6];

    private final Pool<JumpCircle> jumpCirclePool = new Pool<>(JumpCircle::new, c -> {
        c.x = c.y = c.z = 0;
        c.age = c.maxAge = c.maxRadius = 0f;
    });
    private final Pool<TrailPoint> trailPointPool = new Pool<>(TrailPoint::new, t -> {
        t.x = t.y = t.z = 0;
        t.timeMs = 0L;
    });
    private final Pool<BreadcrumbPoint> breadcrumbPool = new Pool<>(BreadcrumbPoint::new, b -> {
        b.x = b.y = b.z = 0;
        b.timeMs = 0L;
    });
    private final Pool<HitSpark> hitSparkPool = new Pool<>(HitSpark::new, s -> {
        s.x = s.y = s.z = 0;
        s.vx = s.vy = s.vz = 0;
        s.age = s.maxAge = 0f;
    });
    private final Pool<AmbientParticle> particlePool = new Pool<>(AmbientParticle::new, p -> {
        p.x = p.y = p.z = 0;
        p.vx = p.vy = p.vz = p.size = p.phase = 0f;
    });
    private final Pool<FloatingDamage> floatingDamagePool = new Pool<>(FloatingDamage::new, f -> {
        f.target = null;
        f.offsetX = f.offsetZ = f.baseOffsetY = f.riseY = 0;
        f.lastX = f.lastY = f.lastZ = 0;
        f.amount = 0f;
        f.isHeal = false;
        f.age = f.maxAge = f.vy = 0f;
    });

    private final List<JumpCircle> jumpCircles = new ArrayList<>();
    private final List<TotemRing> totemRings = new ArrayList<>();
    private final Deque<TrailPoint> trailPoints = new ArrayDeque<>();
    private final Deque<BreadcrumbPoint> breadcrumbPoints = new ArrayDeque<>();
    private final List<HitSpark> hitSparks = new ArrayList<>();
    private final List<HitSpark> sprintSparks = new ArrayList<>();
    private final List<HitTint> hitTints = new ArrayList<>();
    private final List<AmbientParticle> ambientParticles = new ArrayList<>();
    private final List<AmbientParticle> snowParticles = new ArrayList<>();
    private final List<FloatingDamage> floatingDamages = new ArrayList<>();
    private final Pool<WorldParticle> worldParticlePool = new Pool<>(WorldParticle::new, p -> {
        p.x = p.y = p.z = 0;
        p.vx = p.vy = p.vz = 0;
        p.size = p.rot = p.spinSpeed = p.age = p.maxAge = p.wobblePhase = 0f;
    });
    private final List<WorldParticle> worldParticles = new ArrayList<>();
    private final List<ActiveKillEffect> activeKillEffects = new ArrayList<>();
    private final Set<Integer> deadEntitiesTriggered = new HashSet<>();
    private final Map<Integer, Float> trackedHealth = new HashMap<>();
    private final Set<Integer> trackedAliveIds = new HashSet<>();
    private final Random rng = new Random(0xAE7E4L);

    private boolean wasOnGround = true;
    private double prevYVelocity = 0.0;
    private ModuleManager lastModuleManager = null;
    private double lastTrailX, lastTrailY, lastTrailZ;
    private boolean hasLastTrail = false;
    private double lastCrumbX, lastCrumbY, lastCrumbZ;
    private boolean hasLastCrumb = false;
    private float prevPlayerHealth = -1f;
    private float damageFlash = 0f;
    private LivingEntity activeTarget = null;
    private long activeTargetMs = 0L;
    private float targetSpinAngle = 0f;
    // double accumulator: float time loses sub-second precision after ~4.6h
    // of uptime (ULP > 1s above 2^24), freezing cosmetic animations.
    private double globalTimeD = 0.0;
    private float globalTime = 0f;
    private Object lastWorldRef = null;
    private float prevYaw = Float.NaN;
    private float prevPitch = Float.NaN;
    private double prevCamX = 0.0;
    private double prevCamY = 0.0;
    private double prevCamZ = 0.0;
    // Motion blur exponential smoothing state
    private float mbSmoothOffX = Float.NaN;
    private float mbSmoothOffY = 0f;
    private float mbSmoothStrength = 0f;
    // Crosshair hitmarker, heartbeat timer, and smooth block overlay state
    private long hitmarkerTimeMs = 0L;
    private long heartbeatTimerMs = 0L;
    private double smoothBlockX = Double.NaN;
    private double smoothBlockY = 0.0;
    private double smoothBlockZ = 0.0;
    private double smoothBlockW = 1.0;
    private double smoothBlockH = 1.0;
    private double smoothBlockD = 1.0;
    private float smoothBlockAlpha = 0f;
    private float smoothAspect = Float.NaN;
    private float hotbarSlideSlot = 0f;
    private float tabOpenAnim = 0f;
    private float cameraShakeTimer = 0f;
    private float cameraShakeIntensity = 0f;

    private static Field cachedBreakProgressField = null;
    private static boolean breakProgressResolved = false;
    private static Field cachedTabHeaderField = null;
    private static Field cachedTabFooterField = null;
    private static boolean tabHeaderFooterResolved = false;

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
            hitmarkerTimeMs = System.currentTimeMillis();
            spawnHitSparks(living);
            if (!living.isAlive() || living.getHealth() <= 0f) {
                if (deadEntitiesTriggered.add(living.getId())) {
                    spawnKillEffect(living.getX(), living.getY(), living.getZ(), lastModuleManager, MinecraftClient.getInstance());
                }
            }
            HitTint tint = new HitTint();
            tint.entity = living;
            tint.timeMs = System.currentTimeMillis();
            hitTints.add(tint);
            while (hitTints.size() > 16) {
                hitTints.remove(0);
            }
        }
    }

    public void spawnKillEffect(double x, double y, double z, ModuleManager mm, MinecraftClient mc) {
        if (mm == null || mm.killEffect == null || !mm.killEffect.isEnabled()) return;
        ActiveKillEffect eff = new ActiveKillEffect();
        eff.x = x;
        eff.y = y;
        eff.z = z;
        eff.age = 0f;
        eff.maxAge = mm.killEffect.duration.asFloat();
        eff.type = mm.killEffect.effectType.getValue();
        eff.color = mm.killEffect.color.getValue();
        eff.secColor = mm.killEffect.secondaryColor.getValue();
        eff.scale = mm.killEffect.scale.asFloat();

        if ("Молния".equals(eff.type) || "Все сразу".equals(eff.type)) {
            int segments = 12;
            eff.boltX = new double[segments + 1];
            eff.boltY = new double[segments + 1];
            eff.boltZ = new double[segments + 1];
            double topY = y + 16.0 * eff.scale;
            for (int i = 0; i <= segments; i++) {
                double prog = (double) i / segments;
                eff.boltY[i] = topY - prog * (topY - y);
                if (i == 0 || i == segments) {
                    eff.boltX[i] = x;
                    eff.boltZ[i] = z;
                } else {
                    eff.boltX[i] = x + (rng.nextDouble() - 0.5) * 2.2 * eff.scale;
                    eff.boltZ[i] = z + (rng.nextDouble() - 0.5) * 2.2 * eff.scale;
                }
            }
        }
        activeKillEffects.add(eff);

        SoundEngine.get().playKillSound(mc, mm.killEffect.soundEffect.getValue(), 0.9f);

        if (mm.killEffect.screenShake.isEnabled()) {
            cameraShakeTimer = 1.0f;
            cameraShakeIntensity = 1.4f;
        }
    }


    private void spawnHitSparks(LivingEntity target) {
        double cx = target.getX();
        double cy = target.getY() + target.getHeight() * 0.55;
        double cz = target.getZ();
        int sparkCount = 24;
        float baseSpeed = 2.0f;
        float life = 0.55f;
        if (lastModuleManager != null && lastModuleManager.hitParticles != null) {
            sparkCount = (int) Math.round(lastModuleManager.hitParticles.count.getValue());
            baseSpeed = lastModuleManager.hitParticles.speed.asFloat() * 2.0f;
            life = lastModuleManager.hitParticles.lifetime.asFloat();
        }
        for (int i = 0; i < sparkCount; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double spd = (0.7 + rng.nextDouble() * 1.3) * baseSpeed;
            double vy = 0.8 + rng.nextDouble() * 2.2;
            HitSpark s = hitSparkPool.acquire();
            s.x = cx;
            s.y = cy;
            s.z = cz;
            s.vx = Math.cos(ang) * spd;
            s.vy = vy;
            s.vz = Math.sin(ang) * spd;
            s.age = 0f;
            s.maxAge = life * (0.8f + rng.nextFloat() * 0.4f);
            hitSparks.add(s);
        }
        while (hitSparks.size() > 160) {
            hitSparkPool.release(hitSparks.remove(0));
        }
    }

    public void reset() {
        for (JumpCircle c : jumpCircles) jumpCirclePool.release(c);
        for (TrailPoint t : trailPoints) trailPointPool.release(t);
        for (BreadcrumbPoint b : breadcrumbPoints) breadcrumbPool.release(b);
        for (HitSpark s : hitSparks) hitSparkPool.release(s);
        for (HitSpark s : sprintSparks) hitSparkPool.release(s);
        for (AmbientParticle p : ambientParticles) particlePool.release(p);
        for (AmbientParticle p : snowParticles) particlePool.release(p);
        for (FloatingDamage fd : floatingDamages) floatingDamagePool.release(fd);
        for (WorldParticle wp : worldParticles) worldParticlePool.release(wp);
        jumpCircles.clear();
        totemRings.clear();
        trailPoints.clear();
        breadcrumbPoints.clear();
        hitSparks.clear();
        sprintSparks.clear();
        hitTints.clear();
        ambientParticles.clear();
        snowParticles.clear();
        floatingDamages.clear();
        worldParticles.clear();
        activeKillEffects.clear();
        deadEntitiesTriggered.clear();
        trackedHealth.clear();
        trackedAliveIds.clear();
        activeTarget = null;
        prevPlayerHealth = -1f;
        damageFlash = 0f;
        hasLastTrail = false;
        hasLastCrumb = false;
        prevYaw = Float.NaN;
        prevPitch = Float.NaN;
        mbSmoothOffX = Float.NaN;
        mbSmoothStrength = 0f;
        prevYVelocity = 0.0;
        smoothBlockX = Double.NaN;
        smoothBlockAlpha = 0f;
        smoothAspect = Float.NaN;
        tabOpenAnim = 0f;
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
            prevPlayerHealth = mc.player.getHealth();
        }

        this.lastModuleManager = mm;
        if (cameraShakeTimer > 0f) {
            cameraShakeTimer = Math.max(0f, cameraShakeTimer - dt * 3.8f);
        }

        if (mm.hpCounter.isEnabled()) {
            updateHpTracking(mc, mm);
        }

        globalTimeD += dt;
        globalTime = (float) globalTimeD;
        float tickDelta = mc.getRenderTickCounter() != null ? mc.getRenderTickCounter().getTickProgress(true) : 1f;
        wts.prepare(mc, screenW, screenH, -1f, tickDelta);

        long vg = engine.handle();

        boolean needEntityLoop = mm.esp.isEnabled() || mm.tracers.isEnabled() || mm.arrows.isEnabled();
        if (needEntityLoop && wts.isValid()) {
            renderEntities(mc, mm, engine, palette, screenW, screenH, tickDelta);
        }

        if (mm.targetEsp.isEnabled() && wts.isValid()) {
            renderTargetEsp(mc, mm, vg, palette, tickDelta, dt);
        }

        if (mm.jumpCircles.isEnabled() && wts.isValid()) {
            renderJumpCircles(mc, mm, vg, palette, dt);
        } else if (!jumpCircles.isEmpty()) {
            for (JumpCircle jc : jumpCircles) jumpCirclePool.release(jc);
            jumpCircles.clear();
        }

        if (mm.totemEffects.isEnabled()) {
            var pop = mm.totemEffects.pollPendingRing();
            while (pop != null) {
                TotemRing tr = new TotemRing();
                tr.x = pop.x;
                tr.y = pop.y;
                tr.z = pop.z;
                tr.age = 0f;
                tr.maxAge = pop.duration;
                tr.maxRadius = pop.radius;
                tr.color = pop.color;
                totemRings.add(tr);
                pop = mm.totemEffects.pollPendingRing();
            }
            if (!totemRings.isEmpty() && wts.isValid()) {
                renderTotemRings(vg, dt);
            }
        } else if (!totemRings.isEmpty()) {
            totemRings.clear();
        }

        if (mm.trails.isEnabled() && wts.isValid()) {
            renderTrails(mc, mm, vg, palette, tickDelta);
        } else if (!trailPoints.isEmpty()) {
            for (TrailPoint tp : trailPoints) trailPointPool.release(tp);
            trailPoints.clear();
            hasLastTrail = false;
        }

        if (mm.hitParticles.isEnabled() && wts.isValid()) {
            renderHitSparks(mm, vg, palette, dt);
        } else if (!hitSparks.isEmpty()) {
            for (HitSpark hs : hitSparks) hitSparkPool.release(hs);
            hitSparks.clear();
        }

        if (mm.autoSprint.isEnabled() && mm.autoSprint.sprintParticles.isEnabled() && wts.isValid()) {
            renderSprintParticles(mc, mm, vg, dt);
        } else if (!sprintSparks.isEmpty()) {
            for (HitSpark sp : sprintSparks) hitSparkPool.release(sp);
            sprintSparks.clear();
        }

        if (mm.crosshair.isEnabled() && mc.currentScreen == null) {
            renderCustomCrosshair(mc, mm, vg, palette, screenW, screenH);
        }

        if (mm.ambience.isEnabled()) {
            renderAmbienceOverlays(mm, vg, screenW, screenH);
        }

        if (mm.damageVignette.isEnabled()) {
            renderDamageVignette(mc, mm, vg, dt, screenW, screenH);
        }

        if (mm.zoom.isEnabled() && mm.zoom.vignette.isEnabled()) {
            renderZoomVignette(mm, vg, screenW, screenH);
        }

        if (mm.particles.isEnabled() && wts.isValid()) {
            renderAmbientParticles(mc, mm, vg, palette, screenW, screenH, dt);
        } else if (!ambientParticles.isEmpty()) {
            for (AmbientParticle ap : ambientParticles) particlePool.release(ap);
            ambientParticles.clear();
        }

        boolean weatherSnow = mm.weather.isEnabled()
                && ("Снег".equals(mm.weather.mode.getValue()) || mm.weather.snowflakesEverywhere.isEnabled());
        if (weatherSnow && wts.isValid()) {
            renderWeatherSnow(mc, mm, vg, dt);
        } else if (!snowParticles.isEmpty()) {
            for (AmbientParticle sp : snowParticles) particlePool.release(sp);
            snowParticles.clear();
        }

        if (activeTarget != null && (!activeTarget.isAlive() || activeTarget.getHealth() <= 0f)) {
            if (deadEntitiesTriggered.add(activeTarget.getId())) {
                spawnKillEffect(activeTarget.getX(), activeTarget.getY(), activeTarget.getZ(), mm, mc);
            }
        }
        if (!deadEntitiesTriggered.isEmpty()) {
            deadEntitiesTriggered.removeIf(id -> mc.world.getEntityById(id) == null);
        }

        if (mm.worldParticles.isEnabled() && wts.isValid()) {
            renderWorldParticles(mc, mm, vg, palette, dt);
        } else if (!worldParticles.isEmpty()) {
            for (WorldParticle wp : worldParticles) worldParticlePool.release(wp);
            worldParticles.clear();
        }

        if (mm.killEffect.isEnabled() && wts.isValid()) {
            renderKillEffects(mc, mm, vg, palette, dt);
        } else if (!activeKillEffects.isEmpty()) {
            activeKillEffects.clear();
        }

        if (mm.chams.isEnabled() && wts.isValid()) {
            renderChams(mc, mm, vg, palette, tickDelta);
        }

        if (mm.breadcrumbs.isEnabled() && wts.isValid()) {
            renderBreadcrumbs(mc, mm, vg, palette, tickDelta);
        } else if (!breadcrumbPoints.isEmpty()) {
            for (BreadcrumbPoint b : breadcrumbPoints) breadcrumbPool.release(b);
            breadcrumbPoints.clear();
            hasLastCrumb = false;
        }

        if (mm.projectiles.isEnabled() && wts.isValid()) {
            renderProjectiles(mc, mm, vg, palette);
        }

        if (mm.itemEsp.isEnabled() && wts.isValid()) {
            renderItemEsp(mc, mm, vg, palette, tickDelta);
        }

        if (mm.blockOverlay.isEnabled() && wts.isValid()) {
            renderBlockOverlay(mc, mm, vg, palette, screenW, screenH, dt);
        }

        if (mm.holeEsp.isEnabled() && wts.isValid()) {
            renderHoleEsp(mc, mm, vg, palette, tickDelta);
        }

        if (mm.hitColor.isEnabled()) {
            renderHitTints(mc, mm, vg, palette, tickDelta);
        } else if (!hitTints.isEmpty()) {
            hitTints.clear();
        }

        if (mm.hpCounter.isEnabled() && wts.isValid()) {
            renderHpCounter(mc, mm, vg, palette, dt);
        } else if (!floatingDamages.isEmpty()) {
            for (FloatingDamage fd : floatingDamages) floatingDamagePool.release(fd);
            floatingDamages.clear();
        }

        if (mm.cosmetics.isEnabled() && wts.isValid()) {
            renderCosmetics(mc, mm, vg, palette, tickDelta);
        }

        if (mm.hitboxes.isEnabled() && wts.isValid()) {
            renderHitboxes(mc, mm, vg, tickDelta);
        }

        if (mm.chinaHat.isEnabled() && wts.isValid()) {
            renderChinaHat(mc, mm, vg, palette, tickDelta);
        }

        if (mm.pearlPredict.isEnabled() && wts.isValid()) {
            renderPearlPredict(mc, mm, vg, palette, tickDelta);
        }

        if (mm.tntTimer.isEnabled() && wts.isValid()) {
            renderTntTimer(mc, mm, vg, palette, tickDelta);
        }

        if (mm.timeChanger.isEnabled() && mm.timeChanger.skyboxTint.isEnabled() && !mm.customSky.isEnabled()) {
            renderSkyTint(mm, vg, palette, screenW, screenH);
        }

        if (mm.colorFilter.isEnabled()) {
            renderColorFilter(mm, vg, screenW, screenH);
        }

        if (mm.motionBlur.isEnabled()) {
            renderMotionBlur(mc, mm, engine, screenW, screenH, dt);
        }

        if (mm.scoreboard.isEnabled()) {
            renderCustomScoreboard(mc, mm, engine, palette, screenW, screenH);
        }

        if (mm.tabList.isEnabled()) {
            renderCustomTabList(mc, mm, engine, palette, screenW, screenH, dt);
        } else {
            tabOpenAnim = 0f;
        }

        if (mm.notifications.isEnabled()) {
            ToastManager.get().render(engine, palette, screenW, screenH, dt, mm.notifications);
        }

        if (mm.itemRadius.isEnabled() && wts.isValid()) {
            renderItemRadius(mc, mm, vg, palette, tickDelta);
        }

        if (mm.waypoints.isEnabled() && wts.isValid()) {
            renderWaypoints(mc, mm, vg, palette);
        }

        if (mm.customHotbar.isEnabled() && mc.currentScreen == null) {
            renderCustomHotbar(mc, mm, engine, palette, screenW, screenH, dt);
        }

        if (mm.saturationOverlay.isEnabled() && mc.currentScreen == null) {
            renderSaturationOverlay(mc, mm, engine, palette, screenW, screenH);
        }

        if (mm.hpFocus.isEnabled() && mc.currentScreen == null) {
            renderHpFocus(mc, mm, engine, palette, screenW, screenH);
        }

        if (mm.aspectRatio.isEnabled() && mm.aspectRatio.hudOnTop.isEnabled()) {
            renderAspectRatio(mm, vg, palette, screenW, screenH, dt);
        }
    }

    private void renderEntities(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float tickDelta
    ) {
        long vg = engine.handle();
        boolean espOn = mm.esp.isEnabled();
        boolean tracersOn = mm.tracers.isEnabled();
        boolean arrowsOn = mm.arrows.isEnabled();

        float espMaxDistSq = (float) (mm.esp.maxDistance.getValue() * mm.esp.maxDistance.getValue());
        float trMaxDistSq = (float) (mm.tracers.maxDistance.getValue() * mm.tracers.maxDistance.getValue());
        float arrMaxDistSq = (float) (mm.arrows.maxDistance.getValue() * mm.arrows.maxDistance.getValue());

        float trStartX = screenW * 0.5f;
        String trOrigin = mm.tracers.origin.getValue();
        float trStartY = switch (trOrigin) {
            case "Низ" -> screenH - 4f;
            case "Голова" -> screenH * 0.22f;
            default -> screenH * 0.5f;
        };

        Vec3d camPos = wts.getCamPos();
        int arrowCount = 0;

        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !e.isAlive() || mm.freecam.isDummy(e)) continue;
            boolean isPlayer = e instanceof PlayerEntity;
            boolean isHostile = e instanceof HostileEntity;
            boolean isPassive = e instanceof PassiveEntity;
            boolean isItem = e instanceof ItemEntity;
            if (!isPlayer && !isHostile && !isPassive && !isItem) continue;

            double dx = e.getX() - camPos.x;
            double dy = e.getY() - camPos.y;
            double dz = e.getZ() - camPos.z;
            double distSq = dx * dx + dy * dy + dz * dz;

            boolean isFriend = isPlayer && FriendsManager.get() != null
                    && FriendsManager.get().isFriend(e.getName().getString());
            boolean isFriendHurt = isFriend && e instanceof LivingEntity le && le.hurtTime > 0;

            int entityCol = isFriendHurt ? ((globalTime * 8 % 2 < 1) ? 0xFFFF1744 : 0xFFFF5252)
                    : (isFriend ? 0xFF34D399
                    : (isPlayer ? palette.primary
                    : (isHostile ? 0xFFFF6B7A : (isPassive ? 0xFF6CE5A8 : palette.tertiary))));

            Vec3d lerped = e.getLerpedPos(tickDelta);
            double ox = lerped.x - e.getX();
            double oy = lerped.y - e.getY();
            double oz = lerped.z - e.getZ();

            boolean canSee = canSeeEntity(mc, e);

            // 1. Tracers (tapered with soft glow for depth)
            if (tracersOn && distSq <= trMaxDistSq && (mm.tracers.throughWalls.isEnabled() || canSee)
                    && ((isPlayer && mm.tracers.players.isEnabled())
                    || (isHostile && mm.tracers.hostiles.isEnabled())
                    || (isPassive && mm.tracers.passives.isEnabled())
                    || (isItem && mm.tracers.items.isEnabled()))) {
                double targetY = mm.tracers.stemHead.isEnabled()
                        ? lerped.y + e.getEyeHeight(e.getPose())
                        : lerped.y + e.getHeight() * 0.5;
                if (wts.project(lerped.x, targetY, lerped.z, ptScratch)) {
                    float dist = (float) Math.sqrt(distSq);
                    float maxD = Math.max(1f, mm.tracers.maxDistance.asFloat());
                    float distT = Math.min(1f, dist / maxD);
                    int trCol = switch (mm.tracers.colorMode.getValue()) {
                        case "По дистанции", "Дистанция" -> AetherPalette.lerpArgb(
                                mm.tracers.closeColor.getValue(), mm.tracers.farColor.getValue(), distT);
                        case "Статика" -> isFriend ? mm.tracers.friendColor.getValue() : mm.tracers.color.getValue();
                        case "Радуга" -> AetherPalette.rainbow(globalTime * 0.6f + distT * 0.3f);
                        case "По здоровью", "Здоровье" -> (e instanceof LivingEntity le)
                                ? AetherPalette.lerpArgb(0xFFEF4444, 0xFF22C55E,
                                Math.max(0f, Math.min(1f, le.getHealth() / Math.max(1f, le.getMaxHealth()))))
                                : entityCol;
                        case "Команда / Друзья" -> isFriend ? mm.tracers.friendColor.getValue() : entityCol;
                        default -> entityCol;
                    };
                    float alpha = Math.max(0.18f, Math.min(0.88f, 1.0f - dist / (maxD * 1.1f)));
                    float width = mm.tracers.width.asFloat();
                    Render2D.drawTaperedLine(vg, trStartX, trStartY, ptScratch[0], ptScratch[1],
                            width, width * 0.32f,
                            AetherPalette.withAlpha(trCol, Math.round(alpha * 255f)),
                            AetherPalette.withAlpha(trCol, Math.round(alpha * 48f)));
                    if (mm.tracers.distanceText.isEnabled()) {
                        Render2D.drawTextBold(vg, Math.round(dist) + "m", ptScratch[0], ptScratch[1] - 8f, 8.0f,
                                AetherPalette.withAlpha(trCol, Math.round(alpha * 240f)),
                                NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_BOTTOM);
                    }
                }
            }

            Box bb = e.getBoundingBox().offset(ox, oy, oz).expand(0.06, 0.08, 0.06);
            boolean boxProjected = wts.projectBox(bb, boxRect, ptScratch);

            // 2. Arrows (true horizontal azimuth off-screen indicators with angular de-clustering)
            if (arrowsOn && distSq <= arrMaxDistSq && (mm.arrows.throughWalls.isEnabled() || canSee)
                    && ((isPlayer && mm.arrows.players.isEnabled())
                    || (isHostile && mm.arrows.hostiles.isEnabled())
                    || (isPassive && mm.arrows.passives.isEnabled()))) {
                boolean onScreen = boxProjected
                        && boxRect[2] >= 12f && boxRect[0] <= screenW - 12f
                        && boxRect[3] >= 12f && boxRect[1] <= screenH - 12f;
                if (!onScreen) {
                    wts.projectDirection(lerped.x, lerped.y + e.getHeight() * 0.5, lerped.z, dirVec);
                    float angle = WorldToScreen.computeHorizontalBearing(dirVec);
                    // 9-degree minimum angular separation to avoid stacked arrows
                    float minSep = 0.157f;
                    for (int pass = 0; pass < 3; pass++) {
                        for (int k = 0; k < arrowCount; k++) {
                            float diff = wrapRad(angle - arrowAnglesScratch[k]);
                            if (Math.abs(diff) < minSep) {
                                angle += (diff >= 0f ? 1f : -1f) * (minSep - Math.abs(diff));
                            }
                        }
                    }
                    if (arrowCount < arrowAnglesScratch.length) {
                        arrowAnglesScratch[arrowCount++] = angle;
                    }

                    float dist = (float) Math.sqrt(distSq);
                    float distT = Math.min(1f, dist / Math.max(1f, mm.arrows.maxDistance.asFloat()));
                    float r = mm.arrows.radius.asFloat();
                    float pulseScale = (mm.arrows.pulse.isEnabled() && dist < 16f)
                            ? (1f + 0.14f * (1f - dist / 16f) * (float) Math.sin(globalTime * 7.5))
                            : 1f;
                    float sz = mm.arrows.size.asFloat() * pulseScale;
                    float cosA = (float) Math.cos(angle);
                    float sinA = (float) Math.sin(angle);
                    float ax = screenW * 0.5f + cosA * r;
                    float ay = screenH * 0.5f + sinA * r;

                    int arrCol = switch (mm.arrows.colorMode.getValue()) {
                        case "Радуга" -> AetherPalette.rainbow(globalTime * 0.6f + distT * 0.3f);
                        case "По дистанции", "Дистанция" -> isFriend
                                ? mm.arrows.friendColor.getValue()
                                : AetherPalette.lerpArgb(0xFFEF4444, 0xFF38BDF8, distT);
                        case "Статика" -> isFriend ? mm.arrows.friendColor.getValue() : mm.arrows.color.getValue();
                        case "Команда / Друзья" -> isFriend ? mm.arrows.friendColor.getValue() : mm.arrows.color.getValue();
                        case "Тема" -> palette.primary;
                        default -> entityCol;
                    };

                    String aStyle = mm.arrows.arrowStyle.getValue();
                    if ("Свечение".equals(aStyle) || "Светящийся".equals(aStyle)) {
                        Render2D.drawCircle(vg, ax, ay, sz * 1.45f, AetherPalette.withAlpha(arrCol, 48));
                    }
                    NanoVG.nvgSave(vg);
                    NanoVG.nvgTranslate(vg, ax, ay);
                    NanoVG.nvgRotate(vg, angle + (float) (Math.PI * 0.5));
                    if ("Шеврон".equals(aStyle)) {
                        Render2D.drawLine(vg, -sz * 0.65f, sz * 0.45f, 0f, -sz * 0.55f, 2.0f, AetherPalette.withAlpha(arrCol, 235));
                        Render2D.drawLine(vg, 0f, -sz * 0.55f, sz * 0.65f, sz * 0.45f, 2.0f, AetherPalette.withAlpha(arrCol, 235));
                    } else if ("Точка с кольцом".equals(aStyle) || "Точка в кольце".equals(aStyle)) {
                        Render2D.drawRing(vg, 0f, 0f, sz * 0.58f, 1.4f, AetherPalette.withAlpha(arrCol, 215));
                        Render2D.drawCircle(vg, 0f, -sz * 0.30f, sz * 0.24f, AetherPalette.withAlpha(arrCol, 245));
                    } else {
                        drawFilledArrow(vg, sz, AetherPalette.withAlpha(arrCol, 228));
                    }
                    NanoVG.nvgRestore(vg);

                    // Radial outward placement for distance label & HP bar so bottom arrows never overlap text
                    float radialDist = r + sz + 9f;
                    float lx = screenW * 0.5f + cosA * radialDist;
                    float ly = screenH * 0.5f + sinA * radialDist;
                    if (mm.arrows.showDistanceText.isEnabled()) {
                        Render2D.drawTextBold(vg, Math.round(dist) + "m", lx, ly, 8.2f,
                                AetherPalette.withAlpha(palette.onSurface, 215),
                                NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                        ly += 8f;
                    }
                    if (mm.arrows.showHealthBar.isEnabled() && e instanceof LivingEntity le) {
                        float hpRatio = Math.max(0f, Math.min(1f, le.getHealth() / Math.max(1f, le.getMaxHealth())));
                        float bw = 18f;
                        Render2D.drawRoundedRect(vg, lx - bw * 0.5f, ly, bw, 2.4f, 1.2f, 0x88000000);
                        Render2D.drawRoundedRect(vg, lx - bw * 0.5f, ly, bw * hpRatio, 2.4f, 1.2f,
                                AetherPalette.lerpArgb(0xFFEF4444, 0xFF22C55E, hpRatio));
                    }
                }
            }

            // 3. 2D ESP
            if (!espOn || distSq > espMaxDistSq) continue;
            // Avoid duplicate boxes when dedicated ItemEsp is already active
            boolean allowItemEsp = isItem && mm.esp.items.isEnabled() && !mm.itemEsp.isEnabled();
            boolean allowEsp = (isPlayer && mm.esp.players.isEnabled())
                    || (isHostile && mm.esp.hostiles.isEnabled())
                    || (isPassive && mm.esp.passives.isEnabled())
                    || allowItemEsp;
            if (!allowEsp) continue;

            if (!mm.esp.throughWalls.isEnabled() && !canSee) continue;

            int drawCol = isFriend ? mm.esp.friendColor.getValue() : (isPlayer || isHostile ? mm.esp.enemyColor.getValue() : entityCol);
            if (mm.esp.colorByVisibility.isEnabled() && !canSee) {
                drawCol = isFriend ? 0xFF229E74 : (isPlayer ? 0xFF9E86E8 : (isHostile ? 0xFFC95361 : 0xFF589E7E));
            }

            if (!boxProjected) continue;

            float bx = boxRect[0];
            float by = boxRect[1];
            float bw = Math.max(8f, boxRect[2] - bx);
            float bh = Math.max(12f, boxRect[3] - by);

            if (mm.esp.filled.isEnabled()) {
                int fillA = (int) (mm.esp.fillAlpha.asFloat() * 255);
                Render2D.drawRoundedRect(vg, bx, by, bw, bh, 3f, AetherPalette.withAlpha(drawCol, fillA));
            }

            String style = mm.esp.boxStyle.getValue();
            if ("Стекло".equals(style)) {
                // Clean glass box: subtle wash + single crisp hairline border + gentle top sheen
                Render2D.drawRoundedRect(vg, bx, by, bw, bh, 4f, AetherPalette.withAlpha(drawCol, 22));
                Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 4f, 1.15f, AetherPalette.withAlpha(drawCol, 220));
                Render2D.drawRoundedRect(vg, bx + 1.5f, by + 1.5f, bw - 3f, Math.min(5f, bh * 0.14f), 2.5f,
                        AetherPalette.withAlpha(0xFFFFFFFF, 20));
            } else if ("Рамка".equals(style)) {
                Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 2.5f, 1.25f, AetherPalette.withAlpha(drawCol, 230));
            } else if ("Точки".equals(style)) {
                float dotR = 2.2f;
                Render2D.drawCircle(vg, bx, by, dotR, drawCol);
                Render2D.drawCircle(vg, bx + bw, by, dotR, drawCol);
                Render2D.drawCircle(vg, bx, by + bh, dotR, drawCol);
                Render2D.drawCircle(vg, bx + bw, by + bh, dotR, drawCol);
            } else if ("Скобка".equals(style)) {
                float bracketLen = Math.max(4f, Math.min(12f, Math.min(bw, bh) * 0.28f));
                Render2D.drawBracketRect(vg, bx, by, bw, bh, bracketLen, 1.5f, AetherPalette.withAlpha(drawCol, 235));
            } else {
                float cornerLen = Math.max(4f, Math.min(12f, Math.min(bw, bh) * 0.28f));
                Render2D.drawCornerRect(vg, bx, by, bw, bh, cornerLen, 1.5f, AetherPalette.withAlpha(drawCol, 235));
            }

            if (mm.esp.healthBar.isEnabled() && e instanceof LivingEntity living) {
                float maxHp = Math.max(1f, living.getMaxHealth());
                float currentHp = living.getHealth();
                float ratio = Math.max(0f, Math.min(1f, currentHp / maxHp));
                float barX = bx - 4.5f;
                float fillH = Math.max(2f, bh * ratio);
                Render2D.drawRoundedRect(vg, barX, by, 2.2f, bh, 1.1f, 0x88000000);
                int hpCol = ratio > 0.55f ? 0xFF5CE092 : (ratio > 0.25f ? 0xFFFFC857 : 0xFFFF5F6D);
                Render2D.drawRoundedRect(vg, barX, by + (bh - fillH), 2.2f, fillH, 1.1f, hpCol);

                if (mm.esp.showHpText.isEnabled()) {
                    String hpStr = String.valueOf((int) Math.ceil(currentHp));
                    float hpY = by + (bh - fillH);
                    Render2D.drawTextBold(vg, hpStr, barX - 3f, hpY, 7.5f, hpCol, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }

            if (isPlayer && e instanceof PlayerEntity pe) {
                float itemY = by + bh + 4f;
                if (mm.esp.showHeldItem.isEnabled()) {
                    ItemStack mainStack = pe.getMainHandStack();
                    if (!mainStack.isEmpty()) {
                        String itemName = mainStack.getName().getString();
                        int count = mainStack.getCount();
                        String itemText = count > 1 ? itemName + " x" + count : itemName;
                        float iconSz = 11f;
                        float textW = Render2D.measureTextBold(vg, itemText, 7.8f);
                        float totalW = iconSz + 3f + textW;
                        float startX = bx + bw * 0.5f - totalW * 0.5f;
                        engine.textures().drawItemIcon(engine, mc, mainStack, startX, itemY - 1f, iconSz, palette);
                        Render2D.drawTextBold(vg, itemText, startX + iconSz + 3f, itemY + 4.5f, 7.8f, 0xFFE2E8F0,
                                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                    }
                }
                if (mm.esp.showArmor.isEnabled()) {
                    float armX = bx + bw + 4f;
                    float armY = by;
                    EquipmentSlot[] eqSlots = {
                            EquipmentSlot.HEAD,
                            EquipmentSlot.CHEST,
                            EquipmentSlot.LEGS,
                            EquipmentSlot.FEET
                    };
                    for (EquipmentSlot eq : eqSlots) {
                        ItemStack armStack = pe.getEquippedStack(eq);
                        if (!armStack.isEmpty()) {
                            engine.textures().drawItemIcon(engine, mc, armStack, armX, armY, 12f, palette);
                            if (armStack.isDamageable() && armStack.getMaxDamage() > 0) {
                                float dur = Math.max(0f, Math.min(1f, 1f - (float) armStack.getDamage() / armStack.getMaxDamage()));
                                int dCol = dur > 0.5f ? 0xFF34D399 : (dur > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
                                Render2D.drawRoundedRect(vg, armX, armY + 12f, 12f, 1.5f, 0.7f, 0x88000000);
                                Render2D.drawRoundedRect(vg, armX, armY + 12f, 12f * dur, 1.5f, 0.7f, dCol);
                            }
                            armY += 15f;
                        }
                    }
                }
            }

            if (mm.esp.nametags.isEnabled()) {
                String label = e.getName().getString();
                if (isPlayer && mm.nameProtect.isEnabled()) {
                    if (e == mc.player && mm.nameProtect.maskInNametag.isEnabled()) {
                        label = mm.nameProtect.mask(label);
                    } else if (e != mc.player && mm.nameProtect.maskOthers.isEnabled()) {
                        label = mm.nameProtect.mask(label);
                    }
                }
                if (isFriend) label = "[F] " + label;
                float dist = (float) Math.sqrt(distSq);
                String tag = label + " " + Math.round(dist) + "m";
                float tw = Render2D.measureTextBold(vg, tag, 9.0f) + 10f;
                float tx = bx + bw * 0.5f - tw * 0.5f;
                float ty = by - 16f;
                int bgCol = isFriend ? 0xD0064E3B : AetherPalette.withAlpha(palette.surface, 185);
                Render2D.drawRoundedRect(vg, tx, ty, tw, 13f, 4.5f, bgCol);
                Render2D.drawRoundedOutline(vg, tx, ty, tw, 13f, 4.5f, 0.75f,
                        isFriend ? 0x5534D399 : AetherPalette.withAlpha(palette.outline, 100));
                Render2D.drawTextBold(vg, tag, bx + bw * 0.5f, ty + 6.5f, 9.0f,
                        isFriend ? (isFriendHurt ? 0xFFFF5252 : 0xFF34D399) : palette.onSurface,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }

            if (isFriendHurt) {
                Render2D.drawRoundedOutline(vg, bx - 1.5f, by - 1.5f, bw + 3f, bh + 3f, 3.5f, 1.6f, 0xFFFF3B5C);
                String alert = I18n.tr("ТИМЕЙТ В БОЮ", "ALLY IN COMBAT");
                float aw = Render2D.measureTextBold(vg, alert, 8.2f) + 12f;
                float ax = bx + bw * 0.5f - aw * 0.5f;
                float ay = by - (mm.esp.nametags.isEnabled() ? 32f : 16f);
                Render2D.drawRoundedRect(vg, ax, ay, aw, 13f, 4f, 0xE6B91C1C);
                Render2D.drawTextBold(vg, alert, bx + bw * 0.5f, ay + 6.5f, 8.2f, 0xFFFFFFFF,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }

    private void renderTargetEsp(
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float tickDelta,
            float dt
    ) {
        long now = System.currentTimeMillis();
        if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && living.isAlive()) {
            activeTarget = living;
            activeTargetMs = now;
        }
        if (activeTarget == null || !activeTarget.isAlive() || now - activeTargetMs > 3000L) return;

        targetSpinAngle += dt * mm.targetEsp.speed.asFloat() * 2.2f;
        Vec3d pos = activeTarget.getLerpedPos(tickDelta);
        double pulse = mm.targetEsp.pulsing.isEnabled()
                ? (1.0 + 0.12 * Math.sin(targetSpinAngle * mm.targetEsp.pulseSpeed.asFloat()))
                : 1.0;
        double rad = mm.targetEsp.radius.getValue() * pulse;
        double h = mm.targetEsp.height.getValue();
        float thick = mm.targetEsp.thickness.asFloat();
        int segs = Math.max(16, Math.min(64, mm.targetEsp.points.getValue().intValue()));
        boolean glow = mm.targetEsp.glow.isEnabled();

        int pCol = palette.resolvePalette(mm.targetEsp.palette.getValue(), mm.targetEsp.primaryColor.getValue(), globalTime, 1.0f);
        int sCol = palette.resolvePalette(mm.targetEsp.palette.getValue(), mm.targetEsp.secondaryColor.getValue(), globalTime, 1.0f);
        String style = mm.targetEsp.style.getValue();

        switch (style) {
            case "Цилиндр Jello" -> {
                int rings = Math.max(1, mm.targetEsp.ringCount.getValue().intValue());
                for (int r = 0; r < rings; r++) {
                    double yFrac = rings == 1 ? 0.5 : (double) r / (rings - 1);
                    double yLevel = pos.y + yFrac * h + Math.sin(targetSpinAngle * 2.0 + r * 1.5) * 0.08;
                    int ringCol = AetherPalette.lerpArgb(pCol, sCol, (float) yFrac);
                    boolean hasPrev = false;
                    float px = 0f, py = 0f;
                    for (int i = 0; i <= segs; i++) {
                        double a = targetSpinAngle + (i * Math.PI * 2.0 / segs);
                        double wx = pos.x + Math.cos(a) * rad;
                        double wz = pos.z + Math.sin(a) * rad;
                        if (wts.project(wx, yLevel, wz, ptScratch)) {
                            if (hasPrev) {
                                if (glow) Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], thick + 3.0f, AetherPalette.withAlpha(ringCol, 50));
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], thick, AetherPalette.withAlpha(ringCol, 220));
                            }
                            px = ptScratch[0]; py = ptScratch[1]; hasPrev = true;
                        } else {
                            hasPrev = false;
                        }
                    }
                }
                // Vertical ribs connecting top and bottom rings
                int ribCount = 6;
                for (int i = 0; i < ribCount; i++) {
                    double a = targetSpinAngle + (i * Math.PI * 2.0 / ribCount);
                    double wx = pos.x + Math.cos(a) * rad;
                    double wz = pos.z + Math.sin(a) * rad;
                    if (wts.project(wx, pos.y, wz, ptScratch) && wts.project(wx, pos.y + h, wz, ptScratch2)) {
                        if (glow) Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], thick + 2.0f, AetherPalette.withAlpha(pCol, 40));
                        Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], thick * 0.85f, AetherPalette.withAlpha(sCol, 180));
                    }
                }
            }
            case "Кольцо" -> {
                int rings = Math.max(1, mm.targetEsp.ringCount.getValue().intValue());
                for (int r = 0; r < rings; r++) {
                    double tilt = (r * 0.45) - 0.2;
                    double rRad = rad * (1.0 + r * 0.2);
                    double cy = pos.y + activeTarget.getHeight() * (0.35 + r * 0.3) + Math.sin(targetSpinAngle * 1.5 + r) * 0.1;
                    int col = AetherPalette.lerpArgb(pCol, sCol, (float) r / Math.max(1, rings - 1));
                    boolean hasPrev = false;
                    float px = 0f, py = 0f;
                    for (int i = 0; i <= segs; i++) {
                        double a = targetSpinAngle * (r % 2 == 0 ? 1.0 : -1.0) + (i * Math.PI * 2.0 / segs);
                        double wx = pos.x + Math.cos(a) * rRad;
                        double wz = pos.z + Math.sin(a) * rRad;
                        double wy = cy + Math.sin(a) * Math.sin(tilt) * rRad * 0.5;
                        if (wts.project(wx, wy, wz, ptScratch)) {
                            if (hasPrev) {
                                if (glow) Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], thick + 3.0f, AetherPalette.withAlpha(col, 60));
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], thick, AetherPalette.withAlpha(col, 235));
                            }
                            px = ptScratch[0]; py = ptScratch[1]; hasPrev = true;
                        } else {
                            hasPrev = false;
                        }
                    }
                }
            }
            case "Призма" -> {
                double apexTopY = pos.y + h + 0.25;
                double apexBotY = pos.y - 0.1;
                double midY = pos.y + h * 0.5;
                int vCount = 6;
                float[][] midPts = targetMidPts;
                boolean[] midVis = targetMidVis;
                java.util.Arrays.fill(midVis, false);
                boolean topVis = wts.project(pos.x, apexTopY, pos.z, ptScratch);
                float topX = ptScratch[0], topY = ptScratch[1];
                boolean botVis = wts.project(pos.x, apexBotY, pos.z, ptScratch2);
                float botX = ptScratch2[0], botY = ptScratch2[1];

                for (int i = 0; i < vCount; i++) {
                    double a = targetSpinAngle + (i * Math.PI * 2.0 / vCount);
                    double vx = pos.x + Math.cos(a) * rad;
                    double vz = pos.z + Math.sin(a) * rad;
                    if (wts.project(vx, midY, vz, ptScratch3)) {
                        midPts[i][0] = ptScratch3[0];
                        midPts[i][1] = ptScratch3[1];
                        midVis[i] = true;
                    }
                }
                for (int i = 0; i < vCount; i++) {
                    int next = (i + 1) % vCount;
                    if (midVis[i] && midVis[next]) {
                        Render2D.drawLine(vg, midPts[i][0], midPts[i][1], midPts[next][0], midPts[next][1], thick, AetherPalette.withAlpha(sCol, 220));
                    }
                    if (topVis && midVis[i]) {
                        if (glow) Render2D.drawLine(vg, topX, topY, midPts[i][0], midPts[i][1], thick + 2.5f, AetherPalette.withAlpha(pCol, 50));
                        Render2D.drawLine(vg, topX, topY, midPts[i][0], midPts[i][1], thick * 0.9f, AetherPalette.withAlpha(pCol, 220));
                    }
                    if (botVis && midVis[i]) {
                        Render2D.drawLine(vg, botX, botY, midPts[i][0], midPts[i][1], thick * 0.9f, AetherPalette.withAlpha(sCol, 190));
                    }
                }
            }
            case "Кристалл Sims" -> {
                double cY = pos.y + activeTarget.getHeight() + 0.5 + Math.sin(targetSpinAngle * 2.0) * 0.12;
                double cRad = 0.28 * rad;
                double topY = cY + 0.48;
                double botY = cY - 0.48;
                int sides = 6;
                float[][] cPts = targetMidPts;
                boolean[] cVis = targetMidVis;
                java.util.Arrays.fill(cVis, false);
                boolean topVis = wts.project(pos.x, topY, pos.z, ptScratch);
                float topX = ptScratch[0], topYScr = ptScratch[1];
                boolean botVis = wts.project(pos.x, botY, pos.z, ptScratch2);
                float botX = ptScratch2[0], botYScr = ptScratch2[1];

                for (int i = 0; i < sides; i++) {
                    double a = targetSpinAngle * 1.5 + (i * Math.PI * 2.0 / sides);
                    double cx = pos.x + Math.cos(a) * cRad;
                    double cz = pos.z + Math.sin(a) * cRad;
                    if (wts.project(cx, cY, cz, ptScratch3)) {
                        cPts[i][0] = ptScratch3[0];
                        cPts[i][1] = ptScratch3[1];
                        cVis[i] = true;
                    }
                }
                for (int i = 0; i < sides; i++) {
                    int next = (i + 1) % sides;
                    if (cVis[i] && cVis[next]) {
                        Render2D.drawLine(vg, cPts[i][0], cPts[i][1], cPts[next][0], cPts[next][1], thick, AetherPalette.withAlpha(pCol, 240));
                    }
                    if (topVis && cVis[i]) {
                        if (glow) Render2D.drawLine(vg, topX, topYScr, cPts[i][0], cPts[i][1], thick + 2f, AetherPalette.withAlpha(pCol, 70));
                        Render2D.drawLine(vg, topX, topYScr, cPts[i][0], cPts[i][1], thick * 0.9f, AetherPalette.withAlpha(pCol, 240));
                    }
                    if (botVis && cVis[i]) {
                        Render2D.drawLine(vg, botX, botYScr, cPts[i][0], cPts[i][1], thick * 0.9f, AetherPalette.withAlpha(sCol, 220));
                    }
                }
            }
            case "Спираль ДНК" -> {
                int helixSteps = 32;
                boolean prev1 = false, prev2 = false;
                float p1x = 0, p1y = 0, p2x = 0, p2y = 0;
                for (int step = 0; step <= helixSteps; step++) {
                    double frac = (double) step / helixSteps;
                    double y = pos.y + frac * h;
                    double a = targetSpinAngle + frac * Math.PI * 4.0;
                    double x1 = pos.x + Math.cos(a) * rad;
                    double z1 = pos.z + Math.sin(a) * rad;
                    double x2 = pos.x + Math.cos(a + Math.PI) * rad;
                    double z2 = pos.z + Math.sin(a + Math.PI) * rad;

                    boolean vis1 = wts.project(x1, y, z1, ptScratch);
                    float cur1x = ptScratch[0], cur1y = ptScratch[1];
                    boolean vis2 = wts.project(x2, y, z2, ptScratch2);
                    float cur2x = ptScratch2[0], cur2y = ptScratch2[1];

                    int col1 = AetherPalette.lerpArgb(pCol, sCol, (float) frac);
                    int col2 = AetherPalette.lerpArgb(sCol, pCol, (float) frac);

                    if (prev1 && vis1) {
                        if (glow) Render2D.drawLine(vg, p1x, p1y, cur1x, cur1y, thick + 2.5f, AetherPalette.withAlpha(col1, 50));
                        Render2D.drawLine(vg, p1x, p1y, cur1x, cur1y, thick, AetherPalette.withAlpha(col1, 230));
                    }
                    if (prev2 && vis2) {
                        if (glow) Render2D.drawLine(vg, p2x, p2y, cur2x, cur2y, thick + 2.5f, AetherPalette.withAlpha(col2, 50));
                        Render2D.drawLine(vg, p2x, p2y, cur2x, cur2y, thick, AetherPalette.withAlpha(col2, 230));
                    }

                    // Horizontal connecting rung
                    if (step % 3 == 0 && vis1 && vis2) {
                        Render2D.drawLine(vg, cur1x, cur1y, cur2x, cur2y, thick * 0.8f, AetherPalette.withAlpha(0xFFE2E8F0, 160));
                    }

                    if (vis1) { p1x = cur1x; p1y = cur1y; prev1 = true; } else prev1 = false;
                    if (vis2) { p2x = cur2x; p2y = cur2y; prev2 = true; } else prev2 = false;
                }
            }
            case "Маячок" -> {
                double beamTopY = pos.y + 10.0;
                double bRad = rad * 0.45;
                int beamRays = 4;
                for (int i = 0; i < beamRays; i++) {
                    double a = (i * Math.PI * 2.0 / beamRays);
                    double rx = pos.x + Math.cos(a) * bRad;
                    double rz = pos.z + Math.sin(a) * bRad;
                    if (wts.project(rx, pos.y, rz, ptScratch) && wts.project(rx, beamTopY, rz, ptScratch2)) {
                        if (glow) Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], thick + 3f, AetherPalette.withAlpha(pCol, 40));
                        Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], thick, AetherPalette.withAlpha(pCol, 190));
                    }
                }
                // Ascending pulse rings
                for (int p = 0; p < 3; p++) {
                    double ringY = pos.y + ((globalTime * 3.5 + p * 3.3) % 10.0);
                    boolean hasPrev = false;
                    float px = 0f, py = 0f;
                    for (int i = 0; i <= segs; i++) {
                        double a = targetSpinAngle * 2.0 + (i * Math.PI * 2.0 / segs);
                        double wx = pos.x + Math.cos(a) * rad;
                        double wz = pos.z + Math.sin(a) * rad;
                        if (wts.project(wx, ringY, wz, ptScratch)) {
                            if (hasPrev) {
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], thick * 0.85f, AetherPalette.withAlpha(sCol, 175));
                            }
                            px = ptScratch[0]; py = ptScratch[1]; hasPrev = true;
                        } else {
                            hasPrev = false;
                        }
                    }
                }
            }
            default -> { // "Призрак"
                int orbs = 10;
                for (int i = 0; i < orbs; i++) {
                    double a = targetSpinAngle + (i * Math.PI * 2.0 / orbs);
                    double ox = pos.x + Math.cos(a) * rad;
                    double oz = pos.z + Math.sin(a) * rad;
                    double oy = pos.y + activeTarget.getHeight() * 0.5 + Math.sin(a * 2.0 + targetSpinAngle) * 0.25;
                    if (wts.project(ox, oy, oz, ptScratch)) {
                        float r = 4.2f - (i % 3) * 0.7f;
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], r + 2.5f, AetherPalette.withAlpha(pCol, 65));
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], r, i % 2 == 0 ? pCol : sCol);
                    }
                }
            }
        }

        // Orbit particles
        if (mm.targetEsp.orbitParticles.isEnabled()) {
            int sparkCount = 6;
            for (int i = 0; i < sparkCount; i++) {
                double sa = targetSpinAngle * (1.1 + i * 0.25) + i * 1.05;
                double sRad = rad * (0.8 + 0.35 * Math.sin(sa * 0.7));
                double sx = pos.x + Math.cos(sa) * sRad;
                double sz = pos.z + Math.sin(sa) * sRad;
                double sy = pos.y + activeTarget.getHeight() * 0.5 + Math.sin(sa * 1.8) * 0.45;
                if (wts.project(sx, sy, sz, ptScratch)) {
                    int sc = i % 2 == 0 ? pCol : sCol;
                    Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 3.8f, AetherPalette.withAlpha(sc, 80));
                    Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 1.8f, AetherPalette.withAlpha(0xFFFFFFFF, 230));
                }
            }
        }
    }

    private void renderJumpCircles(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float dt) {
        boolean onGround = mc.player.isOnGround();
        double vy = mc.player.getVelocity().y;
        if (wasOnGround && !onGround && vy > 0.08) {
            JumpCircle jc = jumpCirclePool.acquire();
            jc.x = mc.player.getX();
            jc.y = mc.player.getY() + 0.04;
            jc.z = mc.player.getZ();
            jc.age = 0f;
            jc.maxAge = mm.jumpCircles.duration.asFloat();
            jc.maxRadius = mm.jumpCircles.maxRadius.asFloat();
            jumpCircles.add(jc);
            if (jumpCircles.size() > 16) jumpCirclePool.release(jumpCircles.remove(0));
            if (mm.jumpCircles.soundEffect.isEnabled()) {
                SoundEngine.get().playJumpRipple(mc, mm.jumpCircles.soundVolume.asFloat());
            }
        } else if (!wasOnGround && onGround && mm.jumpCircles.landingRipple.isEnabled() && prevYVelocity < -0.12) {
            JumpCircle jc = jumpCirclePool.acquire();
            jc.x = mc.player.getX();
            jc.y = mc.player.getY() + 0.04;
            jc.z = mc.player.getZ();
            jc.age = 0f;
            jc.maxAge = mm.jumpCircles.duration.asFloat() * 1.15f;
            jc.maxRadius = mm.jumpCircles.maxRadius.asFloat() * 1.25f;
            jumpCircles.add(jc);
            if (jumpCircles.size() > 16) jumpCirclePool.release(jumpCircles.remove(0));
            if (mm.jumpCircles.soundEffect.isEnabled()) {
                SoundEngine.get().playJumpRipple(mc, mm.jumpCircles.soundVolume.asFloat() * 0.7f);
            }
        }
        wasOnGround = onGround;
        prevYVelocity = vy;

        String style = mm.jumpCircles.style.getValue();
        String palName = mm.jumpCircles.palette.getValue();
        int baseCol = palette.resolvePalette(palName, mm.jumpCircles.color.getValue(), mm.jumpCircles.secondaryColor.getValue(), globalTime, 1.0f);
        int secCol = palette.resolveSecondaryPalette(palName, mm.jumpCircles.color.getValue(), mm.jumpCircles.secondaryColor.getValue(), globalTime, 1.0f);
        float th = mm.jumpCircles.thickness.asFloat();
        boolean glow = mm.jumpCircles.glow.isEnabled();

        Iterator<JumpCircle> it = jumpCircles.iterator();
        while (it.hasNext()) {
            JumpCircle c = it.next();
            c.age += dt;
            if (c.age >= c.maxAge) {
                it.remove();
                jumpCirclePool.release(c);
                continue;
            }
            float p = c.age / c.maxAge;
            float ease = 1f - (1f - p) * (1f - p);
            float baseR = c.maxRadius * (0.20f + 0.80f * ease);
            int alpha = Math.round((1f - p) * 230f);
            int segs = "Шестигранник".equals(style) ? 6 : ("Звезда / Всплеск".equals(style) ? 16 : 32);
            int ringsCount = Math.max(1, mm.jumpCircles.ringsCount.getValue().intValue());
            if ("Двойное кольцо".equals(style)) {
                ringsCount = Math.max(2, ringsCount);
            }
            double spinOff = ("Шлейф рун".equals(style) || "Целестиал".equals(style) || "Шестигранник".equals(style))
                    ? (c.age * 1.1) : 0.0;

            for (int ring = 0; ring < ringsCount; ring++) {
                float r = baseR * (1f - ring * 0.22f);
                if (r <= 0.05f) continue;
                int ringAlpha = Math.max(20, Math.round(alpha * (1f - ring * 0.25f)));
                boolean hasPrev = false;
                float px = 0f, py = 0f;
                for (int i = 0; i <= segs; i++) {
                    double a = spinOff * (ring % 2 == 0 ? 1.0 : -1.0) + i * Math.PI * 2.0 / segs;
                    float segR = r;
                    if ("Звезда / Всплеск".equals(style)) {
                        segR = r * (i % 2 == 0 ? 1.12f : 0.72f);
                    }
                    double wx = c.x + Math.cos(a) * segR;
                    double wz = c.z + Math.sin(a) * segR;
                    if (wts.project(wx, c.y, wz, ptScratch)) {
                        if (hasPrev) {
                            int col = AetherPalette.lerpArgb(baseCol, secCol, (float) i / segs);
                            if ("Стекло".equals(style)) {
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], th * (1f - p * 0.3f), AetherPalette.withAlpha(col, ringAlpha));
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], th * 2.0f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(ringAlpha * 0.20f)));
                            } else if ("Импульс".equals(style) || "Шоковая волна".equals(style)) {
                                float pulseTh = th * (1.2f + 1.1f * (float) Math.sin(p * Math.PI));
                                if (glow) {
                                    Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], pulseTh * 2.4f, AetherPalette.withAlpha(col, Math.round(ringAlpha * 0.28f)));
                                }
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], pulseTh, AetherPalette.withAlpha(col, ringAlpha));
                            } else if ("Сетка".equals(style)) {
                                if (i % 2 == 0) {
                                    Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], th, AetherPalette.withAlpha(col, ringAlpha));
                                }
                            } else if ("Шлейф рун".equals(style)) {
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], th * 0.9f, AetherPalette.withAlpha(col, ringAlpha));
                                if (i % 4 == 0) {
                                    Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 2.2f, AetherPalette.withAlpha(secCol, ringAlpha));
                                }
                            } else {
                                if (glow) {
                                    Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], th * 2.5f, AetherPalette.withAlpha(col, Math.round(ringAlpha * 0.34f)));
                                }
                                Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], th * (1f - p * 0.32f), AetherPalette.withAlpha(col, ringAlpha));
                            }
                        }
                        px = ptScratch[0];
                        py = ptScratch[1];
                        hasPrev = true;
                    } else {
                        hasPrev = false;
                    }
                }
            }

            // Clean geometric inner accent for Celestial (no tacky brand lettering)
            if ("Целестиал".equals(style)) {
                float rInner = baseR * 0.62f;
                int innerTicks = 8;
                for (int k = 0; k < innerTicks; k++) {
                    double la = spinOff + k * Math.PI * 2.0 / innerTicks;
                    if (wts.project(c.x + Math.cos(la) * rInner, c.y, c.z + Math.sin(la) * rInner, ptScratch)
                            && wts.project(c.x + Math.cos(la) * baseR, c.y, c.z + Math.sin(la) * baseR, ptScratch2)) {
                        Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                                Math.max(1f, th * 0.55f), AetherPalette.withAlpha(secCol, Math.round(alpha * 0.55f)));
                    }
                }
            }

            if (mm.jumpCircles.burstParticles.isEnabled()) {
                int bCount = Math.max(4, mm.jumpCircles.burstCount.getValue().intValue());
                for (int b = 0; b < bCount; b++) {
                    double ba = (b * Math.PI * 2.0 / bCount) + p * 0.8;
                    double by = c.y + Math.sin(p * Math.PI) * 0.35;
                    if (wts.project(c.x + Math.cos(ba) * baseR * 1.05, by, c.z + Math.sin(ba) * baseR * 1.05, ptScratch)) {
                        int bCol = b % 2 == 0 ? baseCol : secCol;
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 2.0f * (1f - p * 0.5f), AetherPalette.withAlpha(bCol, alpha));
                    }
                }
            }
        }
    }

    private void renderTotemRings(long vg, float dt) {
        Iterator<TotemRing> it = totemRings.iterator();
        while (it.hasNext()) {
            TotemRing r = it.next();
            r.age += dt;
            if (r.age >= r.maxAge) {
                it.remove();
                continue;
            }
            float p = r.age / r.maxAge;
            float ease = 1f - (1f - p) * (1f - p);
            float rad = r.maxRadius * (0.18f + 0.82f * ease);
            int alpha = Math.round((1f - p) * 240f);
            int segs = 32;
            boolean hasPrev = false;
            float px = 0f, py = 0f;
            for (int i = 0; i <= segs; i++) {
                double a = i * Math.PI * 2.0 / segs;
                if (wts.project(r.x + Math.cos(a) * rad, r.y + 0.08 + p * 0.35, r.z + Math.sin(a) * rad, ptScratch)) {
                    if (hasPrev) {
                        Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], 5.0f * (1f - p * 0.4f),
                                AetherPalette.withAlpha(r.color, Math.round(alpha * 0.32f)));
                        Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], 2.2f,
                                AetherPalette.withAlpha(r.color, alpha));
                    }
                    px = ptScratch[0];
                    py = ptScratch[1];
                    hasPrev = true;
                } else {
                    hasPrev = false;
                }
            }
        }
    }

    private void renderSprintParticles(MinecraftClient mc, ModuleManager mm, long vg, float dt) {
        if (mc.player.isSprinting() && mc.player.isOnGround() && rng.nextFloat() < dt * 28f) {
            HitSpark sp = hitSparkPool.acquire();
            sp.x = mc.player.getX() + (rng.nextDouble() - 0.5) * 0.38;
            sp.y = mc.player.getY() + 0.06;
            sp.z = mc.player.getZ() + (rng.nextDouble() - 0.5) * 0.38;
            sp.vx = (rng.nextDouble() - 0.5) * 0.65;
            sp.vy = 0.35 + rng.nextDouble() * 0.55;
            sp.vz = (rng.nextDouble() - 0.5) * 0.65;
            sp.age = 0f;
            sp.maxAge = 0.36f;
            sprintSparks.add(sp);
            while (sprintSparks.size() > 64) {
                hitSparkPool.release(sprintSparks.remove(0));
            }
        }
        int pCol = mm.autoSprint.particleColor.getValue();
        Iterator<HitSpark> it = sprintSparks.iterator();
        while (it.hasNext()) {
            HitSpark s = it.next();
            s.age += dt;
            if (s.age >= s.maxAge) {
                it.remove();
                hitSparkPool.release(s);
                continue;
            }
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.z += s.vz * dt;
            s.vy -= 1.8 * dt;
            if (wts.project(s.x, s.y, s.z, ptScratch)) {
                float alpha = 1f - (s.age / s.maxAge);
                Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 2.2f * alpha + 0.6f,
                        AetherPalette.withAlpha(pCol, Math.round(alpha * 200f)));
            }
        }
    }

    private void renderTrails(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        Vec3d p = mc.player.getLerpedPos(tickDelta);
        double ty = p.y + mm.trails.yOffset.asFloat();
        if (!hasLastTrail || Math.hypot(p.x - lastTrailX, p.z - lastTrailZ) > 0.12 || Math.abs(ty - lastTrailY) > 0.12) {
            TrailPoint tp = trailPointPool.acquire();
            tp.x = p.x;
            tp.y = ty;
            tp.z = p.z;
            tp.timeMs = System.currentTimeMillis();
            trailPoints.addLast(tp);
            lastTrailX = p.x;
            lastTrailY = ty;
            lastTrailZ = p.z;
            hasLastTrail = true;
        }
        int maxLen = Math.max(8, (int) Math.round(mm.trails.length.getValue()));
        while (trailPoints.size() > maxLen) {
            trailPointPool.release(trailPoints.removeFirst());
        }
        long now = System.currentTimeMillis();
        long fadeMs = (long) (mm.trails.fadeTime.asFloat() * 1000f);
        while (!trailPoints.isEmpty() && now - trailPoints.peekFirst().timeMs > fadeMs) {
            trailPointPool.release(trailPoints.removeFirst());
        }

        if (trailPoints.size() < 2) return;
        float w = mm.trails.width.asFloat();
        String style = mm.trails.style.getValue();
        String palName = mm.trails.palette.getValue();
        int baseCol = palette.resolvePalette(palName, mm.trails.color.getValue(), mm.trails.secondaryColor.getValue(), globalTime, 1.0f);
        int secCol = palette.resolveSecondaryPalette(palName, mm.trails.color.getValue(), mm.trails.secondaryColor.getValue(), globalTime, 1.0f);
        boolean glow = mm.trails.glow.isEnabled();
        boolean interp = mm.trails.interpolate.isEnabled();
        int idx = 0;
        int total = trailPoints.size();
        boolean hasPrev = false;
        float px = 0f, py = 0f;
        float ppx = 0f, ppy = 0f;
        boolean hasPrev2 = false;

        for (TrailPoint tp : trailPoints) {
            float t = (float) idx / Math.max(1, total - 1);
            if (wts.project(tp.x, tp.y, tp.z, ptScratch)) {
                int col = AetherPalette.lerpArgb(secCol, baseCol, t);
                int alpha = Math.round(t * 235f);
                float nx = ptScratch[0];
                float ny = ptScratch[1];
                if (hasPrev) {
                    if (interp && hasPrev2) {
                        // Quadratic Bezier midpoint smoothing through (ppx,ppy) -> (px,py) -> (nx,ny)
                        float m1x = (ppx + px) * 0.5f;
                        float m1y = (ppy + py) * 0.5f;
                        float m2x = (px + nx) * 0.5f;
                        float m2y = (py + ny) * 0.5f;
                        drawTrailSegment(vg, style, m1x, m1y, m2x, m2y, w, t, total, col, secCol, alpha, glow, idx);
                    } else {
                        drawTrailSegment(vg, style, px, py, nx, ny, w, t, total, col, secCol, alpha, glow, idx);
                    }
                }
                ppx = px;
                ppy = py;
                hasPrev2 = hasPrev;
                px = nx;
                py = ny;
                hasPrev = true;
            } else {
                hasPrev = false;
                hasPrev2 = false;
            }
            idx++;
        }
    }

    private void drawTrailSegment(
            long vg, String style, float x0, float y0, float x1, float y1,
            float w, float t, int total, int col, int secCol, int alpha, boolean glow, int idx
    ) {
        float wCur = w * (0.35f + 0.65f * t);
        float wPrev = w * (0.35f + 0.65f * Math.max(0f, t - 1f / Math.max(1, total - 1)));
        switch (style) {
            case "Лента" -> Render2D.drawTaperedLine(vg, x0, y0, x1, y1, wCur, wPrev,
                    AetherPalette.withAlpha(col, alpha), AetherPalette.withAlpha(col, Math.round(alpha * 0.25f)));
            case "Двойная лента" -> {
                Render2D.drawLine(vg, x0, y0 - 2.5f, x1, y1 - 2.5f, wCur * 0.65f, AetherPalette.withAlpha(col, alpha));
                Render2D.drawLine(vg, x0, y0 + 2.5f, x1, y1 + 2.5f, wCur * 0.65f, AetherPalette.withAlpha(secCol, alpha));
            }
            case "Квантовый след" -> {
                if (glow) Render2D.drawLine(vg, x0, y0, x1, y1, wCur * 2.2f, AetherPalette.withAlpha(col, Math.round(alpha * 0.28f)));
                if (idx % 2 == 0) {
                    Render2D.drawLine(vg, x0, y0, x1, y1, wCur, AetherPalette.withAlpha(col, alpha));
                } else {
                    Render2D.drawCircle(vg, x1, y1, wCur * 0.65f, AetherPalette.withAlpha(secCol, alpha));
                }
            }
            case "Электрическая дуга" -> {
                float jitter = (float) Math.sin(idx * 2.7 + globalTime * 14.0) * (2.5f + w * 0.5f);
                float mx = (x0 + x1) * 0.5f + jitter;
                float my = (y0 + y1) * 0.5f - jitter * 0.6f;
                if (glow) {
                    Render2D.drawLine(vg, x0, y0, mx, my, wCur * 2.0f, AetherPalette.withAlpha(col, Math.round(alpha * 0.30f)));
                    Render2D.drawLine(vg, mx, my, x1, y1, wCur * 2.0f, AetherPalette.withAlpha(col, Math.round(alpha * 0.30f)));
                }
                Render2D.drawLine(vg, x0, y0, mx, my, Math.max(1f, wCur * 0.6f), AetherPalette.withAlpha(0xFFFFFFFF, alpha));
                Render2D.drawLine(vg, mx, my, x1, y1, Math.max(1f, wCur * 0.6f), AetherPalette.withAlpha(col, alpha));
            }
            case "Неон" -> {
                if (glow) {
                    Render2D.drawLine(vg, x0, y0, x1, y1, w * 2.4f, AetherPalette.withAlpha(col, Math.round(alpha * 0.35f)));
                }
                Render2D.drawLine(vg, x0, y0, x1, y1, wCur, AetherPalette.withAlpha(col, alpha));
            }
            case "Точки" -> Render2D.drawCircle(vg, x1, y1, w * 0.7f, AetherPalette.withAlpha(col, alpha));
            default -> { // "Стекло"
                Render2D.drawLine(vg, x0, y0, x1, y1, wCur, AetherPalette.withAlpha(col, alpha));
                Render2D.drawLine(vg, x0, y0, x1, y1, w * 0.45f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 0.32f)));
            }
        }
    }

    private void renderHitSparks(ModuleManager mm, long vg, AetherPalette palette, float dt) {
        float sz = mm.hitParticles.size.asFloat();
        String shape = mm.hitParticles.shape.getValue();
        boolean gravity = mm.hitParticles.gravity.isEnabled();
        float gravScale = mm.hitParticles.gravityScale.asFloat();
        boolean glow = mm.hitParticles.glow.isEnabled();
        boolean bounce = mm.hitParticles.bounce.isEnabled();
        boolean fadeScale = mm.hitParticles.fadeScale.isEnabled();

        int primaryCol = palette.resolvePalette(mm.hitParticles.palette.getValue(), mm.hitParticles.color.getValue(), globalTime, 1.0f);
        int secondaryCol = palette.resolvePalette(mm.hitParticles.palette.getValue(), mm.hitParticles.secondaryColor.getValue(), globalTime, 1.0f);

        Iterator<HitSpark> it = hitSparks.iterator();
        while (it.hasNext()) {
            HitSpark s = it.next();
            s.age += dt;
            if (s.age >= s.maxAge) {
                it.remove();
                hitSparkPool.release(s);
                continue;
            }
            if (gravity) {
                s.vy -= 5.0 * gravScale * dt;
            }
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.z += s.vz * dt;

            if (bounce && s.y <= (activeTarget != null ? activeTarget.getY() : 0.0) && s.vy < 0) {
                s.vy = -s.vy * 0.55;
                s.vx *= 0.8;
                s.vz *= 0.8;
            }

            if (wts.project(s.x, s.y, s.z, ptScratch)) {
                float alpha = 1f - (s.age / s.maxAge);
                int col = "Тема".equals(mm.hitParticles.palette.getValue())
                        ? AetherPalette.lerpArgb(palette.tertiary, palette.primary, alpha)
                        : AetherPalette.lerpArgb(primaryCol, secondaryCol, 1f - alpha);
                float currentSz = fadeScale ? sz * (0.4f + 0.6f * alpha) : sz;
                int colAlpha = AetherPalette.withAlpha(col, Math.round(alpha * 240f));
                float sx = ptScratch[0];
                float sy = ptScratch[1];

                switch (shape) {
                    case "Звездочки" -> {
                        if (glow) {
                            Render2D.drawLine(vg, sx - currentSz * 1.5f, sy, sx + currentSz * 1.5f, sy, 2.5f, AetherPalette.withAlpha(col, Math.round(alpha * 70f)));
                            Render2D.drawLine(vg, sx, sy - currentSz * 1.5f, sx, sy + currentSz * 1.5f, 2.5f, AetherPalette.withAlpha(col, Math.round(alpha * 70f)));
                        }
                        Render2D.drawLine(vg, sx - currentSz, sy, sx + currentSz, sy, 1.6f, colAlpha);
                        Render2D.drawLine(vg, sx, sy - currentSz, sx, sy + currentSz, 1.6f, colAlpha);
                    }
                    case "Пузыри" -> {
                        Render2D.drawRing(vg, sx, sy, currentSz, 1.2f, colAlpha);
                        Render2D.drawCircle(vg, sx - currentSz * 0.35f, sy - currentSz * 0.35f, currentSz * 0.28f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 220f)));
                    }
                    case "Капли" -> {
                        Render2D.drawLine(vg, sx, sy, sx + (float) s.vx * 1.2f, sy + (float) s.vy * 1.2f + currentSz * 1.5f, 1.8f, colAlpha);
                    }
                    case "Огонь" -> {
                        int fireCol = AetherPalette.lerpArgb(col, 0xFFFFD54F, alpha);
                        Render2D.drawCircle(vg, sx, sy, currentSz * 1.8f, AetherPalette.withAlpha(fireCol, Math.round(alpha * 60f)));
                        Render2D.drawCircle(vg, sx, sy, currentSz, AetherPalette.withAlpha(fireCol, Math.round(alpha * 230f)));
                    }
                    case "Молния" -> {
                        float off1 = (float) Math.sin(s.age * 20.0) * currentSz * 0.6f;
                        float off2 = -(float) Math.cos(s.age * 20.0) * currentSz * 0.6f;
                        Render2D.drawLine(vg, sx - currentSz, sy - currentSz, sx + off1, sy, 1.5f, colAlpha);
                        Render2D.drawLine(vg, sx + off1, sy, sx + off2, sy + currentSz * 0.5f, 1.5f, colAlpha);
                        Render2D.drawLine(vg, sx + off2, sy + currentSz * 0.5f, sx + currentSz, sy + currentSz, 1.5f, colAlpha);
                    }
                    case "Сердечки" -> {
                        float r = currentSz * 0.5f;
                        int heartCol = AetherPalette.withAlpha(0xFFFF4081, Math.round(alpha * 240f));
                        Render2D.drawCircle(vg, sx - r * 0.5f, sy - r * 0.4f, r * 0.55f, heartCol);
                        Render2D.drawCircle(vg, sx + r * 0.5f, sy - r * 0.4f, r * 0.55f, heartCol);
                        Render2D.drawLine(vg, sx - r, sy - r * 0.2f, sx, sy + r, 1.4f, heartCol);
                        Render2D.drawLine(vg, sx + r, sy - r * 0.2f, sx, sy + r, 1.4f, heartCol);
                    }
                    case "Кровь / Редстоун" -> {
                        int bloodCol = AetherPalette.withAlpha(0xFFDC2626, Math.round(alpha * 250f));
                        Render2D.drawRoundedRect(vg, sx - currentSz * 0.5f, sy - currentSz * 0.5f, currentSz, currentSz, 0f, bloodCol);
                    }
                    case "Магические руны" -> {
                        float rot = s.age * 4.0f;
                        float cos = (float) Math.cos(rot) * currentSz;
                        float sin = (float) Math.sin(rot) * currentSz;
                        Render2D.drawLine(vg, sx - cos, sy - sin, sx - sin, sy + cos, 1.4f, colAlpha);
                        Render2D.drawLine(vg, sx - sin, sy + cos, sx + cos, sy + sin, 1.4f, colAlpha);
                        Render2D.drawLine(vg, sx + cos, sy + sin, sx + sin, sy - cos, 1.4f, colAlpha);
                        Render2D.drawLine(vg, sx + sin, sy - cos, sx - cos, sy - sin, 1.4f, colAlpha);
                    }
                    default -> { // "Искры"
                        if (glow) {
                            Render2D.drawCircle(vg, sx, sy, currentSz * 2.2f, AetherPalette.withAlpha(col, Math.round(alpha * 70f)));
                        }
                        Render2D.drawCircle(vg, sx, sy, currentSz, colAlpha);
                    }
                }
            }
        }
    }

    private void renderCustomCrosshair(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float screenW, float screenH) {
        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f;
        boolean onTarget = mm.crosshair.targetHighlight.isEnabled()
                && mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity;
        int themeCol = palette.resolvePalette(mm.crosshair.palette.getValue(), mm.crosshair.color.getValue(),
                globalTime, mm.crosshair.rainbowSpeed.asFloat());
        int targetCol = mm.crosshair.targetColor.getValue();
        int col = onTarget ? targetCol : themeCol;
        int accent = onTarget ? targetCol : palette.primary;

        float sz = mm.crosshair.size.asFloat();
        float g = mm.crosshair.gap.asFloat();
        float thick = mm.crosshair.thickness.asFloat();
        String style = mm.crosshair.style.getValue();
        boolean outline = mm.crosshair.outline.isEnabled();
        float outW = outline ? mm.crosshair.outlineWidth.asFloat() : 0f;
        int outCol = 0xEE000000;

        boolean isDynamicStyle = "Динамик".equals(style);
        // Dynamic movement spread (always subtle in "Динамик" style, or when dynamicSpread is enabled)
        if ((isDynamicStyle || mm.crosshair.dynamicSpread.isEnabled()) && mc.player != null) {
            double spd = Math.hypot(mc.player.getX() - mc.player.lastRenderX, mc.player.getZ() - mc.player.lastRenderZ);
            g += (float) Math.min(10.0, spd * (isDynamicStyle ? 26.0 : 20.0));
        }

        // Attack recoil expansion
        if ((isDynamicStyle || mm.crosshair.zoomOnAttack.isEnabled()) && mc.player != null) {
            float cooldownProg = mc.player.getAttackCooldownProgress(0f);
            if (cooldownProg < 0.99f) {
                g += (1f - cooldownProg) * (isDynamicStyle ? 7.5f : 5.5f);
            }
        }

        switch (style) {
            case "Точка" -> {
                float dotR = mm.crosshair.dotRadius.asFloat();
                if (outline) Render2D.drawCircle(vg, cx, cy, dotR + outW, outCol);
                Render2D.drawCircle(vg, cx, cy, dotR, accent);
                Render2D.drawRing(vg, cx, cy, dotR + 1.8f, thick, AetherPalette.withAlpha(col, 160));
            }
            case "Кольцо" -> {
                if (outline) Render2D.drawRing(vg, cx, cy, sz + g * 0.5f, thick + outW * 2f, outCol);
                Render2D.drawRing(vg, cx, cy, sz + g * 0.5f, thick, AetherPalette.withAlpha(col, 225));
                if (mm.crosshair.centerDot.isEnabled()) {
                    if (outline) Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat() + outW, outCol);
                    Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat(), accent);
                }
            }
            case "Шеврон" -> {
                if (outline) {
                    Render2D.drawLine(vg, cx - sz, cy + sz * 0.6f, cx, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx, cy, cx + sz, cy + sz * 0.6f, thick + outW * 2f, outCol);
                }
                Render2D.drawLine(vg, cx - sz, cy + sz * 0.6f, cx, cy, thick, col);
                Render2D.drawLine(vg, cx, cy, cx + sz, cy + sz * 0.6f, thick, col);
                if (mm.crosshair.centerDot.isEnabled()) {
                    if (outline) Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat() + outW, outCol);
                    Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat(), accent);
                }
            }
            case "T-образный" -> {
                if (outline) {
                    Render2D.drawLine(vg, cx - g - sz, cy, cx - g, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx + g, cy, cx + g + sz, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx, cy + g, cx, cy + g + sz, thick + outW * 2f, outCol);
                }
                Render2D.drawLine(vg, cx - g - sz, cy, cx - g, cy, thick, col);
                Render2D.drawLine(vg, cx + g, cy, cx + g + sz, cy, thick, col);
                Render2D.drawLine(vg, cx, cy + g, cx, cy + g + sz, thick, col);
                if (mm.crosshair.centerDot.isEnabled()) {
                    if (outline) Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat() + outW, outCol);
                    Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat(), accent);
                }
            }
            case "Окружность с перекрестием" -> {
                if (outline) {
                    Render2D.drawRing(vg, cx, cy, sz + g * 0.5f, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx - g - sz, cy, cx - g, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx + g, cy, cx + g + sz, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx, cy - g - sz, cx, cy - g, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx, cy + g, cx, cy + g + sz, thick + outW * 2f, outCol);
                }
                Render2D.drawRing(vg, cx, cy, sz + g * 0.5f, thick, AetherPalette.withAlpha(col, 180));
                Render2D.drawLine(vg, cx - g - sz, cy, cx - g, cy, thick, col);
                Render2D.drawLine(vg, cx + g, cy, cx + g + sz, cy, thick, col);
                Render2D.drawLine(vg, cx, cy - g - sz, cx, cy - g, thick, col);
                Render2D.drawLine(vg, cx, cy + g, cx, cy + g + sz, thick, col);
                if (mm.crosshair.centerDot.isEnabled()) {
                    if (outline) Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat() + outW, outCol);
                    Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat(), accent);
                }
            }
            case "Треугольник" -> {
                float triH = sz * 1.3f;
                float triHalfW = sz * 0.85f;
                if (outline) {
                    Render2D.drawLine(vg, cx, cy - triH * 0.5f, cx - triHalfW, cy + triH * 0.5f, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx - triHalfW, cy + triH * 0.5f, cx + triHalfW, cy + triH * 0.5f, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx + triHalfW, cy + triH * 0.5f, cx, cy - triH * 0.5f, thick + outW * 2f, outCol);
                }
                Render2D.drawLine(vg, cx, cy - triH * 0.5f, cx - triHalfW, cy + triH * 0.5f, thick, col);
                Render2D.drawLine(vg, cx - triHalfW, cy + triH * 0.5f, cx + triHalfW, cy + triH * 0.5f, thick, col);
                Render2D.drawLine(vg, cx + triHalfW, cy + triH * 0.5f, cx, cy - triH * 0.5f, thick, col);
                if (mm.crosshair.centerDot.isEnabled()) {
                    if (outline) Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat() + outW, outCol);
                    Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat(), accent);
                }
            }
            default -> { // "Крест" и "Динамик"
                if (outline) {
                    Render2D.drawLine(vg, cx - g - sz, cy, cx - g, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx + g, cy, cx + g + sz, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx, cy - g - sz, cx, cy - g, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx, cy + g, cx, cy + g + sz, thick + outW * 2f, outCol);
                }
                Render2D.drawLine(vg, cx - g - sz, cy, cx - g, cy, thick, col);
                Render2D.drawLine(vg, cx + g, cy, cx + g + sz, cy, thick, col);
                Render2D.drawLine(vg, cx, cy - g - sz, cx, cy - g, thick, col);
                Render2D.drawLine(vg, cx, cy + g, cx, cy + g + sz, thick, col);
                if (mm.crosshair.centerDot.isEnabled()) {
                    if (outline) Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat() + outW, outCol);
                    Render2D.drawCircle(vg, cx, cy, mm.crosshair.dotRadius.asFloat(), accent);
                }
            }
        }

        // Cooldown arc
        if (mm.crosshair.cooldownArc.isEnabled() && mc.player != null) {
            float prog = mc.player.getAttackCooldownProgress(0.5f);
            if (prog < 0.99f) {
                float r = sz + g + 3.5f;
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    NVGColor c = NanoVgEngine.argbToNvg(accent, NVGColor.malloc(stack));
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx, cy, r, (float) (-Math.PI * 0.5), (float) (-Math.PI * 0.5 + prog * Math.PI * 2.0), NanoVG.NVG_CW);
                    NanoVG.nvgStrokeWidth(vg, 1.6f);
                    NanoVG.nvgStrokeColor(vg, c);
                    NanoVG.nvgStroke(vg);
                }
            }
        }

        // Hitmarker animation
        if (mm.crosshair.hitmarker.isEnabled()) {
            long elapsed = System.currentTimeMillis() - hitmarkerTimeMs;
            if (elapsed < 240L) {
                float hitProg = 1f - (float) elapsed / 240f;
                float hitLen = 4.5f + (1f - hitProg) * 3f;
                float hitGap = 3.5f + (1f - hitProg) * 2.5f;
                int baseHitCol = mm.crosshair.hitmarkerColor.getValue();
                int hitCol = AetherPalette.withAlpha(baseHitCol, Math.round(255f * hitProg));
                Render2D.drawLine(vg, cx - hitGap - hitLen, cy - hitGap - hitLen, cx - hitGap, cy - hitGap, 1.8f, hitCol);
                Render2D.drawLine(vg, cx + hitGap, cy - hitGap, cx + hitGap + hitLen, cy - hitGap - hitLen, 1.8f, hitCol);
                Render2D.drawLine(vg, cx - hitGap - hitLen, cy + hitGap + hitLen, cx - hitGap, cy + hitGap, 1.8f, hitCol);
                Render2D.drawLine(vg, cx + hitGap, cy + hitGap, cx + hitGap + hitLen, cy + hitGap + hitLen, 1.8f, hitCol);
            }
        }
    }

    private void renderAmbienceOverlays(ModuleManager mm, long vg, float screenW, float screenH) {
        if (mm.ambience.customLightmap.isEnabled()) {
            int toneCol = switch (mm.ambience.lightmapTone.getValue()) {
                case "Теплый / Закатный" -> 0x16FF9E57;
                case "Киберпанк" -> 0x188B5CF6;
                case "Сепия" -> 0x1CC89B62;
                case "Черно-белый" -> 0x1E1A1D24;
                default -> 0x144F8CFF; // "Холодный / Лунный"
            };
            Render2D.drawRoundedRect(vg, 0f, 0f, screenW, screenH, 0f, toneCol);
        }
        if (mm.ambience.customFog.isEnabled()) {
            float dens = Math.max(0.2f, Math.min(3.0f, mm.ambience.fogDistance.asFloat()));
            int mistA = Math.min(58, Math.round(dens * 16f));
            int topMist = AetherPalette.withAlpha(mm.ambience.fogColor.getValue(), mistA);
            int botMist = AetherPalette.withAlpha(mm.ambience.fogColor.getValue(), Math.round(mistA * 0.35f));
            Render2D.drawRoundedGradient(vg, 0f, 0f, screenW, screenH * 0.45f, 0f, topMist, botMist, true);
        }
        if (mm.ambience.vignette.isEnabled()) {
            drawEdgeVignette(vg, screenW, screenH,
                    AetherPalette.withAlpha(mm.ambience.vignetteColor.getValue(),
                            Math.round(mm.ambience.vignetteAlpha.asFloat() * 220f)));
        }
    }

    private void renderZoomVignette(ModuleManager mm, long vg, float screenW, float screenH) {
        float prog = mm.zoom.getZoomBlend();
        if (prog <= 0.02f) return;
        int alpha = Math.min(185, Math.round(prog * 155f));
        drawEdgeVignette(vg, screenW, screenH, AetherPalette.withAlpha(0xFF040508, alpha));
    }

    private void renderDamageVignette(MinecraftClient mc, ModuleManager mm, long vg, float dt, float screenW, float screenH) {
        float hp = mc.player.getHealth();
        if (prevPlayerHealth >= 0f && hp < prevPlayerHealth - 0.1f && mm.damageVignette.onHit.isEnabled()) {
            damageFlash = 1.0f;
        }
        prevPlayerHealth = hp;
        damageFlash = Math.max(0f, damageFlash - dt * 2.4f);

        float lowRatio = 0f;
        float threshold = mm.damageVignette.lowHpThreshold.asFloat();
        if (mm.damageVignette.lowHp.isEnabled() && hp < threshold) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(globalTime * mm.damageVignette.pulseSpeed.asFloat() * 2.2);
            lowRatio = (threshold - hp) / Math.max(1f, threshold) * pulse;
            long now = System.currentTimeMillis();
            if (mm.damageVignette.heartbeatSound.isEnabled() && pulse > 0.94f && (now - heartbeatTimerMs) > 780L) {
                heartbeatTimerMs = now;
                SoundEngine.get().playHeartbeat(mc, 0.38f);
            }
        }

        boolean friendHurt = false;
        if (mc.world != null && FriendsManager.get() != null) {
            for (PlayerEntity pl : mc.world.getPlayers()) {
                if (pl != mc.player && FriendsManager.get().isFriend(pl.getName().getString()) && pl.hurtTime > 0) {
                    friendHurt = true;
                    break;
                }
            }
        }

        float strength = Math.max(damageFlash, lowRatio);
        if (friendHurt) strength = Math.max(strength, 0.45f);
        strength *= mm.damageVignette.intensity.asFloat();
        if (strength > 0.02f) {
            int baseCol = friendHurt && damageFlash < 0.2f
                    ? 0xFFFF1744
                    : (lowRatio > damageFlash ? mm.damageVignette.lowHpColor.getValue() : mm.damageVignette.hitColor.getValue());
            float modeMul = switch (mm.damageVignette.blendMode.getValue()) {
                case "Кровавый", "Кровь", "Неон" -> 195f;
                case "Кинематографичный" -> 125f;
                default -> 155f;
            };
            drawEdgeVignette(vg, screenW, screenH, AetherPalette.withAlpha(baseCol, Math.min(245, Math.round(strength * modeMul))));
        }
    }

    private void renderAmbientParticles(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float screenW, float screenH, float dt) {
        if (mc.player == null || !wts.isValid()) return;
        int targetCount = Math.max(6, (int) Math.round(mm.particles.count.getValue()));
        String style = mm.particles.style.getValue();
        float spd = mm.particles.speed.asFloat();
        float cfgSize = mm.particles.size.asFloat();
        boolean isSnow = "Снег".equals(style);
        boolean isBokeh = "Боке".equals(style);
        boolean isSakura = "Сакура".equals(style);
        boolean isRising = "Угли".equals(style) || "Пузыри".equals(style) || "Светлячки".equals(style);
        boolean glow = mm.particles.glow.isEnabled();

        while (ambientParticles.size() < targetCount) {
            AmbientParticle p = particlePool.acquire();
            p.x = mc.player.getX() + (rng.nextFloat() - 0.5f) * 26.0;
            p.y = mc.player.getY() + rng.nextFloat() * 8.0 - 1.0;
            p.z = mc.player.getZ() + (rng.nextFloat() - 0.5f) * 26.0;
            p.vx = (rng.nextFloat() - 0.5f) * 0.9f;
            p.vy = isRising ? (0.35f + rng.nextFloat() * 0.7f) : -(0.65f + rng.nextFloat() * 1.1f);
            p.vz = (rng.nextFloat() - 0.5f) * 0.9f;
            p.size = 0.65f + rng.nextFloat() * 0.75f;
            p.phase = rng.nextFloat() * 6.28f;
            ambientParticles.add(p);
        }
        while (ambientParticles.size() > targetCount) {
            particlePool.release(ambientParticles.remove(ambientParticles.size() - 1));
        }

        float wind = mm.particles.windForce.asFloat();
        boolean randCols = !isSnow && mm.particles.randomColors.isEnabled();
        boolean worldSp = mm.particles.worldSpace.isEnabled();
        int customCol = mm.particles.color.getValue();

        for (AmbientParticle p : ambientParticles) {
            p.phase += dt * 1.6f;
            p.x += (p.vx + wind + Math.sin(p.phase) * 0.25) * spd * dt;
            p.y += p.vy * spd * dt;
            p.z += (p.vz + Math.cos(p.phase) * 0.25) * spd * dt;

            double dx = p.x - mc.player.getX();
            double dy = p.y - mc.player.getY();
            double dz = p.z - mc.player.getZ();
            if (Math.abs(dx) > 16.0 || Math.abs(dz) > 16.0 || dy > 9.0 || dy < -3.0) {
                p.x = mc.player.getX() + (rng.nextFloat() - 0.5f) * 26.0;
                p.y = mc.player.getY() + (isRising ? -1.0 : 8.5) + rng.nextFloat() * 2.0;
                p.z = mc.player.getZ() + (rng.nextFloat() - 0.5f) * 26.0;
            }

            boolean visible = !worldSp || wts.project(p.x, p.y, p.z, ptScratch);
            if (!visible) continue;

            float px = worldSp ? ptScratch[0] : (float) (((p.phase * 73.0 + p.x * 19.0) % screenW + screenW) % screenW);
            float py = worldSp ? ptScratch[1] : (float) (((p.phase * 41.0 + p.y * 23.0) % screenH + screenH) % screenH);
            float depth = worldSp ? Math.max(0.8f, ptScratch[2]) : 2.2f;
            float screenSz = Math.max(1.2f, Math.min(22f, p.size * cfgSize * 2.4f / depth));
            float pulse = 0.55f + 0.45f * (float) Math.sin(p.phase * 1.3f);
            int baseCol = isSnow ? 0xFFFFFFFF
                    : (isSakura ? 0xFFFF8FAB
                    : ("Угли".equals(style) ? AetherPalette.lerpArgb(0xFFFF4500, 0xFFFFD166, pulse)
                    : (randCols ? AetherPalette.rainbow(p.phase * 0.2f) : customCol)));

            if (isBokeh) {
                Render2D.drawCircle(vg, px, py, screenSz * 2.3f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 32f)));
                Render2D.drawRing(vg, px, py, screenSz * 2.3f, 0.9f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 65f)));
            } else if ("Звёздная пыль".equals(style)) {
                if (glow) Render2D.drawCircle(vg, px, py, screenSz * 1.9f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 44f)));
                Render2D.drawLine(vg, px - screenSz, py, px + screenSz, py, 1.1f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 220f)));
                Render2D.drawLine(vg, px, py - screenSz, px, py + screenSz, 1.1f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 220f)));
            } else if ("Электричество".equals(style)) {
                float jx = (float) Math.sin(p.phase * 6.0) * screenSz;
                float jy = (float) Math.cos(p.phase * 6.0) * screenSz;
                if (glow) Render2D.drawLine(vg, px - jx, py - jy, px + jx, py + jy, 2.8f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 55f)));
                Render2D.drawLine(vg, px - jx, py - jy, px + jx, py + jy, 1.2f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(pulse * 230f)));
            } else if ("Пузыри".equals(style)) {
                Render2D.drawRing(vg, px, py, screenSz, 1.1f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 195f)));
                Render2D.drawCircle(vg, px - screenSz * 0.3f, py - screenSz * 0.3f, screenSz * 0.22f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(pulse * 190f)));
            } else if (isSakura) {
                float cos = (float) Math.cos(p.phase) * screenSz;
                float sin = (float) Math.sin(p.phase) * screenSz * 0.5f;
                Render2D.drawLine(vg, px - cos, py - sin, px + cos, py + sin, Math.max(1.5f, screenSz * 0.65f), AetherPalette.withAlpha(baseCol, Math.round(pulse * 215f)));
            } else {
                if (glow) {
                    Render2D.drawCircle(vg, px, py, screenSz * 1.7f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 42f)));
                }
                Render2D.drawCircle(vg, px, py, screenSz, AetherPalette.withAlpha(baseCol, Math.round(pulse * 205f)));
            }
        }
    }

    private void renderWeatherSnow(MinecraftClient mc, ModuleManager mm, long vg, float dt) {
        if (mc.player == null || !wts.isValid()) return;
        int targetCount = Math.max(20, Math.round(150f * mm.weather.snowDensity.asFloat()));
        while (snowParticles.size() < targetCount) {
            AmbientParticle p = particlePool.acquire();
            p.x = mc.player.getX() + (rng.nextFloat() - 0.5f) * 28.0;
            p.y = mc.player.getY() + rng.nextFloat() * 10.0 - 1.0;
            p.z = mc.player.getZ() + (rng.nextFloat() - 0.5f) * 28.0;
            p.vx = (rng.nextFloat() - 0.5f) * 0.6f;
            p.vy = -(0.9f + rng.nextFloat() * 1.2f);
            p.vz = (rng.nextFloat() - 0.5f) * 0.6f;
            p.size = 1.6f + rng.nextFloat() * 2.2f;
            p.phase = rng.nextFloat() * 6.28f;
            snowParticles.add(p);
        }
        while (snowParticles.size() > targetCount) {
            particlePool.release(snowParticles.remove(snowParticles.size() - 1));
        }

        for (AmbientParticle p : snowParticles) {
            p.phase += dt * 1.5f;
            p.x += (p.vx + Math.sin(p.phase) * 0.25) * dt;
            p.y += p.vy * dt;
            p.z += (p.vz + Math.cos(p.phase) * 0.25) * dt;
            double dx = p.x - mc.player.getX();
            double dy = p.y - mc.player.getY();
            double dz = p.z - mc.player.getZ();
            if (Math.abs(dx) > 16.0 || Math.abs(dz) > 16.0 || dy < -3.0 || dy > 11.0) {
                p.x = mc.player.getX() + (rng.nextFloat() - 0.5f) * 28.0;
                p.y = mc.player.getY() + 9.0 + rng.nextFloat() * 2.0;
                p.z = mc.player.getZ() + (rng.nextFloat() - 0.5f) * 28.0;
            }
            if (wts.project(p.x, p.y, p.z, ptScratch)) {
                float depth = Math.max(0.8f, ptScratch[2]);
                float sz = Math.max(1.1f, Math.min(8f, p.size * 7.5f / depth));
                Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], sz, 0xCCFFFFFF);
            }
        }
    }

    private void renderWorldParticles(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float dt) {
        if (mc.player == null || !wts.isValid()) return;
        int targetCount = (int) Math.round(mm.worldParticles.count.getValue());
        float radius = mm.worldParticles.radius.asFloat();
        float fallSpeed = mm.worldParticles.fallSpeed.asFloat();
        float wind = mm.worldParticles.windDrift.asFloat();
        float pSize = mm.worldParticles.size.asFloat();
        boolean glow = mm.worldParticles.glow.isEnabled();
        boolean spin = mm.worldParticles.spin.isEnabled();
        String style = mm.worldParticles.style.getValue();

        int pCol = palette.resolvePalette(mm.worldParticles.palette.getValue(), mm.worldParticles.color.getValue(), globalTime, 1.0f);
        int sCol = palette.resolvePalette(mm.worldParticles.palette.getValue(), mm.worldParticles.secondaryColor.getValue(), globalTime, 1.0f);

        while (worldParticles.size() < targetCount) {
            WorldParticle p = worldParticlePool.acquire();
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double r = rng.nextDouble() * radius;
            p.x = mc.player.getX() + Math.cos(ang) * r;
            p.y = mc.player.getY() + (rng.nextDouble() - 0.2) * 12.0;
            p.z = mc.player.getZ() + Math.sin(ang) * r;
            p.vx = (rng.nextDouble() - 0.5) * 0.4 + wind;
            p.vy = ("Угли".equals(style) || "Пузыри".equals(style))
                    ? (0.3 + rng.nextDouble() * 0.6) * fallSpeed
                    : -(0.3 + rng.nextDouble() * 0.7) * fallSpeed;
            p.vz = (rng.nextDouble() - 0.5) * 0.4;
            p.size = pSize * (0.7f + rng.nextFloat() * 0.6f);
            p.rot = rng.nextFloat() * 6.28f;
            p.spinSpeed = (rng.nextFloat() - 0.5f) * 3.5f;
            p.age = 0f;
            p.maxAge = 4.0f + rng.nextFloat() * 6.0f;
            p.wobblePhase = rng.nextFloat() * 6.28f;
            worldParticles.add(p);
        }
        while (worldParticles.size() > targetCount) {
            worldParticlePool.release(worldParticles.remove(worldParticles.size() - 1));
        }

        Iterator<WorldParticle> it = worldParticles.iterator();
        while (it.hasNext()) {
            WorldParticle p = it.next();
            p.age += dt;
            if (p.age >= p.maxAge) {
                it.remove();
                worldParticlePool.release(p);
                continue;
            }
            p.wobblePhase += dt * 2.0f;
            p.rot += spin ? p.spinSpeed * dt : 0f;
            p.x += (p.vx + Math.sin(p.wobblePhase) * 0.35) * dt;
            p.y += p.vy * dt;
            p.z += (p.vz + Math.cos(p.wobblePhase) * 0.35) * dt;

            double dx = p.x - mc.player.getX();
            double dy = p.y - mc.player.getY();
            double dz = p.z - mc.player.getZ();
            if (dx * dx + dz * dz > radius * radius || dy > 12.0 || dy < -4.0) {
                it.remove();
                worldParticlePool.release(p);
                continue;
            }

            if (wts.project(p.x, p.y, p.z, ptScratch)) {
                float alpha = 1.0f;
                if (p.age < 0.6f) alpha = p.age / 0.6f;
                else if (p.age > p.maxAge - 0.8f) alpha = (p.maxAge - p.age) / 0.8f;

                float depth = Math.max(0.6f, ptScratch[2]);
                float sz = Math.max(1.0f, Math.min(20f, p.size * 8.5f / depth));
                float sx = ptScratch[0];
                float sy = ptScratch[1];

                int col = AetherPalette.lerpArgb(pCol, sCol, 0.5f + 0.5f * (float) Math.sin(p.wobblePhase));
                int colAlpha = AetherPalette.withAlpha(col, Math.round(alpha * 220f));

                switch (style) {
                    case "Сакура" -> {
                        float cos = (float) Math.cos(p.rot) * sz;
                        float sin = (float) Math.sin(p.rot) * sz * 0.55f;
                        int sakuraCol = AetherPalette.withAlpha(0xFFFF85A1, Math.round(alpha * 230f));
                        Render2D.drawLine(vg, sx - cos, sy - sin, sx + cos, sy + sin, sz * 0.7f, sakuraCol);
                    }
                    case "Светлячки" -> {
                        float pulse = 0.5f + 0.5f * (float) Math.sin(p.wobblePhase * 2.2f);
                        int fireflyCol = AetherPalette.withAlpha(0xFFE2F952, Math.round(alpha * pulse * 250f));
                        if (glow) Render2D.drawCircle(vg, sx, sy, sz * 2.5f, AetherPalette.withAlpha(0xFFE2F952, Math.round(alpha * pulse * 60f)));
                        Render2D.drawCircle(vg, sx, sy, sz, fireflyCol);
                    }
                    case "Звёздная пыль" -> {
                        if (glow) Render2D.drawCircle(vg, sx, sy, sz * 2.0f, AetherPalette.withAlpha(col, Math.round(alpha * 55f)));
                        Render2D.drawLine(vg, sx - sz, sy, sx + sz, sy, 1.2f, colAlpha);
                        Render2D.drawLine(vg, sx, sy - sz, sx, sy + sz, 1.2f, colAlpha);
                    }
                    case "Угли" -> {
                        int emberCol = AetherPalette.lerpArgb(0xFFFF4500, 0xFFFFD700, 0.5f + 0.5f * (float) Math.sin(p.wobblePhase));
                        if (glow) Render2D.drawCircle(vg, sx, sy, sz * 2.2f, AetherPalette.withAlpha(emberCol, Math.round(alpha * 50f)));
                        Render2D.drawCircle(vg, sx, sy, sz, AetherPalette.withAlpha(emberCol, Math.round(alpha * 235f)));
                    }
                    case "Снежинки" -> {
                        int snowCol = AetherPalette.withAlpha(0xFFF1F5F9, Math.round(alpha * 240f));
                        Render2D.drawCircle(vg, sx, sy, sz * 0.9f, snowCol);
                    }
                    case "Руны" -> {
                        float cos = (float) Math.cos(p.rot) * sz;
                        float sin = (float) Math.sin(p.rot) * sz;
                        Render2D.drawLine(vg, sx - cos, sy - sin, sx + sin, sy - cos, 1.3f, colAlpha);
                        Render2D.drawLine(vg, sx + sin, sy - cos, sx + cos, sy + sin, 1.3f, colAlpha);
                        Render2D.drawLine(vg, sx + cos, sy + sin, sx - sin, sy + cos, 1.3f, colAlpha);
                        Render2D.drawLine(vg, sx - sin, sy + cos, sx - cos, sy - sin, 1.3f, colAlpha);
                    }
                    default -> { // "Пузыри"
                        Render2D.drawRing(vg, sx, sy, sz, 1.2f, colAlpha);
                        Render2D.drawCircle(vg, sx - sz * 0.35f, sy - sz * 0.35f, sz * 0.25f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 200f)));
                    }
                }
            }
        }
    }

    private void renderKillEffects(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float dt) {
        if (!wts.isValid()) return;
        boolean glow = mm.killEffect.glow.isEnabled();

        Iterator<ActiveKillEffect> it = activeKillEffects.iterator();
        while (it.hasNext()) {
            ActiveKillEffect eff = it.next();
            eff.age += dt;
            if (eff.age >= eff.maxAge) {
                it.remove();
                continue;
            }
            float prog = eff.age / eff.maxAge;
            float alpha = 1.0f - prog;
            int colAlpha = AetherPalette.withAlpha(eff.color, Math.round(alpha * 255f));
            int secColAlpha = AetherPalette.withAlpha(eff.secColor, Math.round(alpha * 255f));

            boolean doLightning = "Молния".equals(eff.type) || "Все сразу".equals(eff.type);
            boolean doWave = "Взрывная волна".equals(eff.type) || "Все сразу".equals(eff.type);
            boolean doWings = "Ангельские крылья".equals(eff.type) || "Все сразу".equals(eff.type);
            boolean doBlood = "Кровавый всплеск".equals(eff.type);
            boolean doSoul = "Череп души".equals(eff.type);

            if (doLightning && eff.boltX != null) {
                boolean prevVis = false;
                float px = 0, py = 0;
                for (int i = 0; i < eff.boltX.length; i++) {
                    if (wts.project(eff.boltX[i], eff.boltY[i], eff.boltZ[i], ptScratch)) {
                        if (prevVis) {
                            if (glow) Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], 7.0f, AetherPalette.withAlpha(eff.color, Math.round(alpha * 80f)));
                            Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], 3.0f, colAlpha);
                            Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], 1.2f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 250f)));
                        }
                        px = ptScratch[0]; py = ptScratch[1]; prevVis = true;
                    } else {
                        prevVis = false;
                    }
                }
            }

            if (doWave) {
                double waveR = (prog * 3.8 + 0.3) * eff.scale;
                int segs = 24;
                boolean prevVis = false;
                float px = 0, py = 0;
                for (int i = 0; i <= segs; i++) {
                    double a = (i * Math.PI * 2.0 / segs);
                    double wx = eff.x + Math.cos(a) * waveR;
                    double wz = eff.z + Math.sin(a) * waveR;
                    if (wts.project(wx, eff.y + 0.08, wz, ptScratch)) {
                        if (prevVis) {
                            if (glow) Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], 6.0f, AetherPalette.withAlpha(eff.secColor, Math.round(alpha * 60f)));
                            Render2D.drawLine(vg, px, py, ptScratch[0], ptScratch[1], 2.4f, secColAlpha);
                        }
                        px = ptScratch[0]; py = ptScratch[1]; prevVis = true;
                    } else {
                        prevVis = false;
                    }
                }
            }

            if (doWings) {
                double wy = eff.y + prog * 2.6 * eff.scale;
                if (wts.project(eff.x, wy, eff.z, ptScratch)) {
                    float cx = ptScratch[0];
                    float cy = ptScratch[1];
                    float spread = (0.5f + prog * 0.8f) * 35.0f * eff.scale;
                    float wingH = (1.0f - prog * 0.3f) * 30.0f * eff.scale;
                    Render2D.drawLine(vg, cx, cy, cx - spread * 0.5f, cy - wingH, 2.5f, colAlpha);
                    Render2D.drawLine(vg, cx - spread * 0.5f, cy - wingH, cx - spread, cy - wingH * 0.3f, 2.0f, colAlpha);
                    Render2D.drawLine(vg, cx, cy, cx + spread * 0.5f, cy - wingH, 2.5f, colAlpha);
                    Render2D.drawLine(vg, cx + spread * 0.5f, cy - wingH, cx + spread, cy - wingH * 0.3f, 2.0f, colAlpha);
                    if (glow) {
                        Render2D.drawCircle(vg, cx, cy - wingH * 0.6f, spread * 0.6f, AetherPalette.withAlpha(eff.color, Math.round(alpha * 45f)));
                    }
                }
            }

            if (doBlood) {
                int dropCount = 18;
                for (int i = 0; i < dropCount; i++) {
                    double a = (i * Math.PI * 2.0 / dropCount);
                    double dDist = (prog * 2.5 + 0.2) * eff.scale;
                    double bx = eff.x + Math.cos(a) * dDist;
                    double bz = eff.z + Math.sin(a) * dDist;
                    double by = eff.y + 0.5 + Math.sin(prog * 3.14) * 1.2 - prog * 1.8;
                    if (wts.project(bx, by, bz, ptScratch)) {
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 2.8f * (1f - prog * 0.5f), AetherPalette.withAlpha(0xFFDC2626, Math.round(alpha * 240f)));
                    }
                }
            }

            if (doSoul) {
                double sy = eff.y + prog * 2.2 * eff.scale;
                if (wts.project(eff.x, sy, eff.z, ptScratch)) {
                    float sx = ptScratch[0];
                    float syScr = ptScratch[1];
                    float sR = 12.0f * eff.scale;
                    Render2D.drawCircle(vg, sx, syScr, sR, AetherPalette.withAlpha(0xFF67E8F9, Math.round(alpha * 160f)));
                    Render2D.drawCircle(vg, sx - sR * 0.35f, syScr - sR * 0.1f, sR * 0.22f, AetherPalette.withAlpha(0xFF0F172A, Math.round(alpha * 220f)));
                    Render2D.drawCircle(vg, sx + sR * 0.35f, syScr - sR * 0.1f, sR * 0.22f, AetherPalette.withAlpha(0xFF0F172A, Math.round(alpha * 220f)));
                }
            }
        }
    }

    private void renderChams(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        Vec3d cam = wts.getCamPos();
        float maxDistSq = mm.chams.maxDistance.asFloat() * mm.chams.maxDistance.asFloat();
        int col = palette.resolvePalette(mm.chams.palette.getValue(), mm.chams.color.getValue(), globalTime, mm.chams.colorSpeed.asFloat());
        String shape = mm.chams.shape.getValue();
        float thickness = mm.chams.thickness.asFloat();
        int fillAlpha = Math.round(mm.chams.opacity.asFloat() * 255f);
        boolean espActive = mm.esp.isEnabled();
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !e.isAlive() || mm.freecam.isDummy(e)) continue;
            boolean isPlayer = e instanceof PlayerEntity;
            boolean isHostile = e instanceof HostileEntity;
            boolean isPassive = e instanceof PassiveEntity;
            boolean allow = (isPlayer && mm.chams.players.isEnabled())
                    || (isHostile && mm.chams.hostiles.isEnabled())
                    || (isPassive && mm.chams.passives.isEnabled());
            if (!allow) continue;

            boolean canSee = canSeeEntity(mc, e);
            if (!mm.chams.throughWalls.isEnabled() && !canSee) continue;

            int drawCol = col;
            if (mm.chams.colorByVis.isEnabled() && !canSee) {
                drawCol = isPlayer ? 0xFF9E86E8 : (isHostile ? 0xFFC95361 : 0xFF589E7E);
            }

            double dx = e.getX() - cam.x;
            double dy = e.getY() - cam.y;
            double dz = e.getZ() - cam.z;
            if (dx * dx + dy * dy + dz * dz > maxDistSq) continue;
            Vec3d lerped = e.getLerpedPos(tickDelta);
            double ox = lerped.x - e.getX();
            double oy = lerped.y - e.getY();
            double oz = lerped.z - e.getZ();
            Box bb = e.getBoundingBox().offset(ox, oy, oz).expand(0.05, 0.06, 0.05);
            if (!wts.projectBox(bb, boxRect, ptScratch)) continue;
            float bx = boxRect[0];
            float by = boxRect[1];
            float bw = Math.max(8f, boxRect[2] - bx);
            float bh = Math.max(12f, boxRect[3] - by);

            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float depthT = Math.min(1f, dist / Math.max(1f, mm.chams.maxDistance.asFloat()));
            float fillA = fillAlpha * (1f - 0.45f * depthT);
            float rimA = 195f + 50f * depthT;

            switch (shape) {
                case "Силуэт" -> {
                    // Clean translucent capsule silhouette without boxy outer border
                    float rad = Math.min(bw * 0.42f, 12f);
                    Render2D.drawRoundedGradient(vg, bx, by, bw, bh, rad,
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 1.15f)),
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.55f)), true);
                    if (!espActive) {
                        Render2D.drawRoundedOutline(vg, bx, by, bw, bh, rad, Math.max(1f, thickness * 0.85f),
                                AetherPalette.withAlpha(drawCol, Math.round(rimA * 0.85f)));
                    }
                }
                case "Свечение" -> {
                    if (fillA > 1f) {
                        Render2D.drawRoundedRect(vg, bx, by, bw, bh, 4f, AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.75f)));
                    }
                    Render2D.drawGlowBox(vg, bx, by, bw, bh, 4f, thickness * 1.25f, AetherPalette.withAlpha(drawCol, Math.round(rimA)));
                }
                case "Стекло" -> {
                    if (fillA > 1f) {
                        Render2D.drawRoundedGradient(vg, bx, by, bw, bh, 4f,
                                AetherPalette.withAlpha(drawCol, Math.round(fillA)),
                                AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.45f)), true);
                    }
                    Render2D.drawRoundedRect(vg, bx + 1.5f, by + 1.5f, bw - 3f, Math.min(5f, bh * 0.14f), 2.5f,
                            AetherPalette.withAlpha(0xFFFFFFFF, Math.round(24f * (1f - depthT * 0.4f))));
                    if (!espActive) {
                        Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 4f, thickness, AetherPalette.withAlpha(drawCol, Math.round(rimA)));
                    }
                }
                default -> { // "Коробка", "Углы", "Скобка"
                    if (fillA > 1f) {
                        Render2D.drawRoundedRect(vg, bx, by, bw, bh, 3f, AetherPalette.withAlpha(drawCol, Math.round(fillA)));
                    }
                    if (!espActive) {
                        drawShapeOutline(vg, shape, bx, by, bw, bh, thickness, AetherPalette.withAlpha(drawCol, Math.round(rimA)));
                    }
                }
            }
        }
    }

    private void renderBreadcrumbs(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        Vec3d p = mc.player.getLerpedPos(tickDelta);
        double ty = p.y + 0.08;
        if (!hasLastCrumb || Math.hypot(p.x - lastCrumbX, p.z - lastCrumbZ) > 0.35) {
            BreadcrumbPoint b = breadcrumbPool.acquire();
            b.x = p.x;
            b.y = ty;
            b.z = p.z;
            b.timeMs = System.currentTimeMillis();
            breadcrumbPoints.addLast(b);
            lastCrumbX = p.x;
            lastCrumbY = ty;
            lastCrumbZ = p.z;
            hasLastCrumb = true;
        }
        int maxPts = Math.max(20, (int) Math.round(mm.breadcrumbs.maxPoints.getValue()));
        while (breadcrumbPoints.size() > maxPts) {
            breadcrumbPool.release(breadcrumbPoints.removeFirst());
        }
        long now = System.currentTimeMillis();
        long fadeMs = (long) (mm.breadcrumbs.fadeSeconds.asFloat() * 1000f);
        while (!breadcrumbPoints.isEmpty() && now - breadcrumbPoints.peekFirst().timeMs > fadeMs) {
            breadcrumbPool.release(breadcrumbPoints.removeFirst());
        }
        if (breadcrumbPoints.size() < 2) return;
        int col = palette.resolvePalette(mm.breadcrumbs.palette.getValue(), mm.breadcrumbs.color.getValue(), globalTime, mm.breadcrumbs.colorSpeed.asFloat());
        float w = mm.breadcrumbs.width.asFloat();
        String style = mm.breadcrumbs.style.getValue();
        int idx = 0;
        int total = breadcrumbPoints.size();
        boolean prev = false;
        float px0 = 0f;
        float py0 = 0f;
        for (BreadcrumbPoint b : breadcrumbPoints) {
            float t = (float) idx / Math.max(1, total - 1);
            if (wts.project(b.x, b.y, b.z, ptScratch)) {
                int a = Math.round((0.35f + 0.65f * t) * 225f);
                switch (style) {
                    case "Неоновый шлейф" -> {
                        if (prev) {
                            Render2D.drawLine(vg, px0, py0, ptScratch[0], ptScratch[1], w * 2.4f, AetherPalette.withAlpha(col, Math.round(a * 0.28f)));
                            Render2D.drawLine(vg, px0, py0, ptScratch[0], ptScratch[1], w * 0.85f, AetherPalette.withAlpha(col, a));
                        }
                    }
                    case "Светящиеся искры" -> {
                        float r = w * (0.6f + 0.6f * t);
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], r * 2.0f, AetherPalette.withAlpha(col, Math.round(a * 0.25f)));
                        Render2D.drawLine(vg, ptScratch[0] - r, ptScratch[1], ptScratch[0] + r, ptScratch[1], 1.1f, AetherPalette.withAlpha(0xFFFFFFFF, a));
                        Render2D.drawLine(vg, ptScratch[0], ptScratch[1] - r, ptScratch[0], ptScratch[1] + r, 1.1f, AetherPalette.withAlpha(0xFFFFFFFF, a));
                    }
                    case "Квантовый след" -> {
                        if (prev && idx % 2 == 0) {
                            Render2D.drawLine(vg, px0, py0, ptScratch[0], ptScratch[1], w * 0.9f, AetherPalette.withAlpha(col, a));
                        } else {
                            Render2D.drawRing(vg, ptScratch[0], ptScratch[1], w * 0.9f, 1.0f, AetherPalette.withAlpha(col, a));
                        }
                    }
                    case "Точки" -> {
                        float r = w * (0.65f + 0.65f * t);
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], r * 1.9f, AetherPalette.withAlpha(col, Math.round(a * 0.18f)));
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], r, AetherPalette.withAlpha(col, a));
                    }
                    default -> { // "Лента"
                        if (prev) {
                            float wHead = w * (0.4f + 0.6f * t);
                            float wTail = w * (0.4f + 0.6f * Math.max(0f, t - 1f / Math.max(1, total - 1)));
                            Render2D.drawTaperedLine(vg, px0, py0, ptScratch[0], ptScratch[1], wHead, wTail,
                                    AetherPalette.withAlpha(col, a), AetherPalette.withAlpha(col, Math.round(a * 0.22f)));
                        }
                    }
                }
                px0 = ptScratch[0];
                py0 = ptScratch[1];
                prev = true;
            } else {
                prev = false;
            }
            idx++;
        }
    }

    private void renderProjectiles(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette) {
        if (mc.player == null || mc.world == null) return;

        ItemStack main = mc.player.getMainHandStack();
        ItemStack off = mc.player.getOffHandStack();
        ItemStack held = !main.isEmpty() ? main : off;
        Item item = held.getItem();
        boolean isBow = item instanceof BowItem;
        boolean isCrossbow = item instanceof CrossbowItem;
        boolean isPearl = item == Items.ENDER_PEARL;
        boolean isSnowball = item == Items.SNOWBALL;
        boolean isEgg = item == Items.EGG;
        boolean isTrident = item instanceof TridentItem;
        boolean isPotion = item == Items.SPLASH_POTION || item == Items.LINGERING_POTION;
        boolean hasProjectile = isBow || isCrossbow || isPearl || isSnowball || isEgg || isTrident || isPotion;

        String typeFilter = mm.projectiles.type.getValue();
        boolean filterMatch = switch (typeFilter) {
            case "Лук" -> isBow || isCrossbow;
            case "Жемчуг" -> isPearl;
            case "Снежки" -> isSnowball || isEgg;
            default -> true;
        };

        // Deduplicate held pearl trajectory when PearlPredict is already rendering it
        boolean pearlHandledByPredict = isPearl && mm.pearlPredict.isEnabled() && mm.pearlPredict.predictInHand.isEnabled();

        int col = palette.resolvePalette(mm.projectiles.palette.getValue(), mm.projectiles.color.getValue(), globalTime, mm.projectiles.colorSpeed.asFloat());
        float thickness = mm.projectiles.thickness.asFloat();

        if (!pearlHandledByPredict && filterMatch && (!mm.projectiles.onlyHeld.isEnabled() || hasProjectile)) {
            double initialSpeed;
            double gravity;
            if (isBow) {
                int useTicks = mc.player.getItemUseTime();
                float pull = BowItem.getPullProgress(useTicks);
                if (pull < 0.15f) pull = 1.0f;
                initialSpeed = pull * 3.0;
                gravity = 0.05000000074505806;
            } else if (isCrossbow) {
                initialSpeed = 3.15;
                gravity = 0.05;
            } else if (isPearl || isSnowball || isEgg) {
                initialSpeed = 1.5;
                gravity = 0.03;
            } else if (isTrident) {
                initialSpeed = 2.5;
                gravity = 0.05;
            } else if (isPotion) {
                initialSpeed = 0.55;
                gravity = 0.05;
            } else {
                initialSpeed = 2.0;
                gravity = 0.04;
            }

            final double drag = 0.9900000095367432;
            gravity *= mm.projectiles.gravityScale.asFloat();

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
                RaycastContext ctx = new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player);
                BlockHitResult hit = mc.world.raycast(ctx);
                boolean collided = hit.getType() != net.minecraft.util.hit.HitResult.Type.MISS;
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

                if (wts.project(px, py, pz, ptScratch)) {
                    float t = (float) i / dots;
                    float alpha = 255f * (1f - t * 0.5f);
                    if (prev) {
                        Render2D.drawTaperedLine(vg, sx0, sy0, ptScratch[0], ptScratch[1],
                                thickness * (1f - t * 0.5f), thickness * (1f - (t + 1f / dots) * 0.5f),
                                AetherPalette.withAlpha(col, Math.round(alpha)),
                                AetherPalette.withAlpha(col, Math.round(alpha * 0.2f)));
                    }
                    Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 1.6f + (1f - t) * 0.8f, AetherPalette.withAlpha(col, Math.round(alpha)));
                    if (isPearl && mm.projectiles.pearlParticles.isEnabled() && i % 2 == 0) {
                        Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 3.6f * (1f - t * 0.4f), AetherPalette.withAlpha(col, Math.round(alpha * 0.35f)));
                    }
                    sx0 = ptScratch[0];
                    sy0 = ptScratch[1];
                    lastX = ptScratch[0];
                    lastY = ptScratch[1];
                    prev = true;
                    hasImpact = true;
                } else {
                    prev = false;
                }

                if (collided) break;
            }

            if (hasImpact) {
                float pulse = 0.75f + 0.25f * (float) Math.sin(globalTime * 5.0);
                Render2D.drawRing(vg, lastX, lastY, 5.5f * pulse, 1.3f, AetherPalette.withAlpha(col, 150));
                Render2D.drawCircle(vg, lastX, lastY, 2.2f, AetherPalette.withAlpha(col, 210));
                if (mm.projectiles.hitLandingCircle.isEnabled()) {
                    float landR = mm.projectiles.landingRadius.asFloat();
                    drawHolographicGroundDisc(vg, px, py, pz, landR, 1.8f, col, true, 30);
                }
                if (mm.projectiles.showDistance.isEnabled()) {
                    String distStr = String.format(java.util.Locale.ROOT, "%.1fm", eye.distanceTo(new Vec3d(px, py, pz)));
                    Render2D.drawTextBold(vg, distStr, lastX, lastY - 9f, 9.2f, AetherPalette.withAlpha(0xFFFFFFFF, 220), NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }

        if (mm.projectiles.trackInFlight.isEnabled()) {
            for (Entity e : mc.world.getEntities()) {
                if (!(e instanceof ProjectileEntity proj) || !proj.isAlive()) continue;
                // Avoid double-drawing in-flight Ender Pearls when PearlPredict is active
                if (proj instanceof EnderPearlEntity && mm.pearlPredict.isEnabled() && mm.pearlPredict.otherPlayers.isEnabled()) {
                    continue;
                }
                Vec3d vel = proj.getVelocity();
                if (vel.lengthSquared() < 0.01) continue;

                Vec3d pos = new Vec3d(proj.getX(), proj.getY(), proj.getZ());
                double tpx = pos.x;
                double tpy = pos.y;
                double tpz = pos.z;
                double tvx = vel.x;
                double tvy = vel.y;
                double tvz = vel.z;

                int pCol = (proj.getOwner() == mc.player) ? 0xFF38BDF8 : 0xFFF43F5E;
                boolean pPrev = false;
                float psx0 = 0f, psy0 = 0f;
                float plastX = 0f, plastY = 0f;
                boolean pImpact = false;

                for (int s = 0; s < 24; s++) {
                    tpx += tvx;
                    tpy += tvy;
                    tpz += tvz;
                    tvy -= 0.035;
                    tvx *= 0.99;
                    tvy *= 0.99;
                    tvz *= 0.99;
                    if (wts.project(tpx, tpy, tpz, ptScratch)) {
                        if (pPrev) {
                            Render2D.drawLine(vg, psx0, psy0, ptScratch[0], ptScratch[1], 1.5f, AetherPalette.withAlpha(pCol, 180));
                        }
                        psx0 = ptScratch[0];
                        psy0 = ptScratch[1];
                        plastX = ptScratch[0];
                        plastY = ptScratch[1];
                        pPrev = true;
                        pImpact = true;
                    } else {
                        pPrev = false;
                    }
                }
                if (pImpact) {
                    Render2D.drawRing(vg, plastX, plastY, 4.0f, 1.2f, AetherPalette.withAlpha(pCol, 200));
                    Render2D.drawCircle(vg, plastX, plastY, 1.8f, pCol);
                    if (mm.projectiles.showDistance.isEnabled()) {
                        String name = (proj.getOwner() == mc.player) ? "Свой" : "Враг";
                        Render2D.drawTextBold(vg, name, plastX, plastY - 8f, 8.5f, AetherPalette.withAlpha(pCol, 240), NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                    }
                }
            }
        }
    }

    private void renderItemEsp(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        Vec3d cam = wts.getCamPos();
        float maxDistSq = mm.itemEsp.maxDistance.asFloat() * mm.itemEsp.maxDistance.asFloat();
        int col = palette.resolvePalette(mm.itemEsp.palette.getValue(), mm.itemEsp.color.getValue(), globalTime, mm.itemEsp.colorSpeed.asFloat());
        String shape = mm.itemEsp.shape.getValue();
        float thickness = mm.itemEsp.thickness.asFloat();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item)) continue;
            if (!mm.itemEsp.throughWalls.isEnabled() && !canSeeEntity(mc, item)) continue;
            double dx = item.getX() - cam.x;
            double dy = item.getY() - cam.y;
            double dz = item.getZ() - cam.z;
            if (dx * dx + dy * dy + dz * dz > maxDistSq) continue;
            Vec3d lerped = item.getLerpedPos(tickDelta);
            Box bb = new Box(lerped.x - 0.24, lerped.y, lerped.z - 0.24, lerped.x + 0.24, lerped.y + 0.48, lerped.z + 0.24);
            if (!wts.projectBox(bb, boxRect, ptScratch)) continue;
            float bx = boxRect[0];
            float by = boxRect[1];
            float bw = Math.max(6f, boxRect[2] - bx);
            float bh = Math.max(6f, boxRect[3] - by);
            if (mm.itemEsp.glow.isEnabled()) {
                // Liquid-glass glow: soft halo + wash + specular top edge
                Render2D.drawGlowBox(vg, bx, by, bw, bh, 3f, thickness * 1.5f, AetherPalette.withAlpha(col, 55));
                Render2D.drawRoundedRect(vg, bx, by, bw, bh, 3f, AetherPalette.withAlpha(col, 22));
                Render2D.drawRoundedRect(vg, bx + 1f, by + 1f, bw - 2f, Math.min(4f, bh * 0.18f), 2f,
                        AetherPalette.withAlpha(0xFFFFFFFF, 22));
            }
            drawShapeOutline(vg, shape, bx, by, bw, bh, thickness, AetherPalette.withAlpha(col, 225));
            if (mm.itemEsp.showName.isEnabled() || mm.itemEsp.showCount.isEnabled()) {
                ItemStack stack = item.getStack();
                String label = "";
                if (mm.itemEsp.showName.isEnabled()) label = stack.getName().getString();
                if (mm.itemEsp.showCount.isEnabled() && stack.getCount() > 1) label += " x" + stack.getCount();
                if (!label.isEmpty()) {
                    float tw = Render2D.measureTextBold(vg, label, 8.6f) + 10f;
                    float tx = bx + bw * 0.5f - tw * 0.5f;
                    float ty = by - 13f;
                    Render2D.drawRoundedRect(vg, tx, ty, tw, 12f, 4f, AetherPalette.withAlpha(palette.surface, 185));
                    Render2D.drawTextBold(vg, label, bx + bw * 0.5f, ty + 6f, 8.6f, palette.onSurface,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }
    }

    private void render3DBox(
            long vg,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            int lineCol, float thickness,
            int fillCol, boolean isCorners, float cornerRatio
    ) {
        double[] xs = {minX, maxX, maxX, minX, minX, maxX, maxX, minX};
        double[] ys = {minY, minY, minY, minY, maxY, maxY, maxY, maxY};
        double[] zs = {minZ, minZ, maxZ, maxZ, minZ, minZ, maxZ, maxZ};

        int visibleCount = 0;
        for (int i = 0; i < 8; i++) {
            boxCornersVis[i] = wts.project(xs[i], ys[i], zs[i], boxCornersScratch[i]);
            if (boxCornersVis[i]) visibleCount++;
        }

        int fillAlpha = (fillCol >>> 24) & 0xFF;
        if (fillAlpha > 2 && visibleCount >= 4) {
            for (int[] face : CUBE_FACES) {
                if (boxCornersVis[face[0]] && boxCornersVis[face[1]] && boxCornersVis[face[2]] && boxCornersVis[face[3]]) {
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
                float x0, y0, x1, y1;
                if (boxCornersVis[i0] && boxCornersVis[i1]) {
                    x0 = boxCornersScratch[i0][0];
                    y0 = boxCornersScratch[i0][1];
                    x1 = boxCornersScratch[i1][0];
                    y1 = boxCornersScratch[i1][1];
                } else if (wts.projectClippedSegment(xs[i0], ys[i0], zs[i0], xs[i1], ys[i1], zs[i1], segScratch)) {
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

    private void renderBlockOverlay(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float screenW, float screenH, float dt) {
        HitResult target = mc.crosshairTarget;
        boolean hasBlock = target instanceof BlockHitResult hit && !mc.world.getBlockState(hit.getBlockPos()).isAir();
        BlockHitResult blockHit = hasBlock ? (BlockHitResult) target : null;
        BlockPos currentPos = blockHit != null ? blockHit.getBlockPos() : null;

        boolean canSee = true;
        if (blockHit != null && !mm.blockOverlay.throughWalls.isEnabled()) {
            Vec3d hitPos = blockHit.getPos();
            canSee = canSeePos(mc, hitPos.x, hitPos.y, hitPos.z);
        }

        if (hasBlock && canSee) {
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
        int baseCol = palette.resolvePalette(palName, mm.blockOverlay.color.getValue(), mm.blockOverlay.secondaryColor.getValue(), globalTime, mm.blockOverlay.colorSpeed.asFloat());
        int secCol = palette.resolveSecondaryPalette(palName, mm.blockOverlay.color.getValue(), mm.blockOverlay.secondaryColor.getValue(), globalTime, mm.blockOverlay.colorSpeed.asFloat());

        if (smoothBlockAlpha > 0.01f && !Double.isNaN(smoothBlockX)) {
            double bMinX = smoothBlockX - smoothBlockW * 0.5;
            double bMinY = smoothBlockY - smoothBlockH * 0.5;
            double bMinZ = smoothBlockZ - smoothBlockD * 0.5;
            double bMaxX = smoothBlockX + smoothBlockW * 0.5;
            double bMaxY = smoothBlockY + smoothBlockH * 0.5;
            double bMaxZ = smoothBlockZ + smoothBlockD * 0.5;

            String shape = mm.blockOverlay.shape.getValue();
            int alphaCol = AetherPalette.withAlpha(baseCol, Math.round(240f * smoothBlockAlpha));
            int fillCol = 0;
            if (mm.blockOverlay.fill.isEnabled() || "Заливка + Рамка".equals(shape) || "Голограмма".equals(shape)) {
                float fillA = mm.blockOverlay.fillAlpha.asFloat() * smoothBlockAlpha;
                fillCol = AetherPalette.withAlpha(
                        "Голограмма".equals(shape) ? secCol : baseCol,
                        Math.round(Math.min(180f, fillA))
                );
            }

            boolean isCorners = "Углы".equals(shape) || "Скобка".equals(shape);
            float cornerRatio = "Скобка".equals(shape) ? 0.22f : mm.blockOverlay.cornerSize.asFloat();
            float thickness = mm.blockOverlay.thickness.asFloat();

            if (mm.blockOverlay.glow.isEnabled() || "Свечение".equals(shape)) {
                render3DBox(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ,
                        AetherPalette.withAlpha(secCol, Math.round(68f * smoothBlockAlpha)),
                        thickness * 2.4f, 0, isCorners, cornerRatio);
            }
            render3DBox(vg, bMinX, bMinY, bMinZ, bMaxX, bMaxY, bMaxZ, alphaCol, thickness, fillCol, isCorners, cornerRatio);

            if ("Голограмма".equals(shape)) {
                // Animated horizontal scan ring inside the targeted block
                double scanT = (globalTime * 0.9) % 1.0;
                double scanY = bMinY + scanT * (bMaxY - bMinY);
                render3DBox(vg, bMinX, scanY, bMinZ, bMaxX, scanY, bMaxZ,
                        AetherPalette.withAlpha(secCol, Math.round(220f * smoothBlockAlpha)),
                        Math.max(1.2f, thickness * 0.9f), 0, false, 0f);
            }
        }

        if (mm.blockOverlay.showBreak.isEnabled()) {
            float progress = readBreakProgress(mc);
            if (progress > 0.005f) {
                float rad = mm.blockOverlay.breakRadius.asFloat();
                String bStyle = mm.blockOverlay.breakStyle.getValue();
                int progCol = AetherPalette.lerpArgb(baseCol, secCol, progress);
                if ("Полоса".equals(bStyle) || "Полоска".equals(bStyle)) {
                    float bw = 64f;
                    float bh = 5f;
                    float bx = screenW * 0.5f - bw * 0.5f;
                    float by = screenH * 0.5f + 18f;
                    Render2D.drawRoundedRect(vg, bx, by, bw, bh, 2.5f, AetherPalette.withAlpha(0xFF000000, 120));
                    Render2D.drawRoundedRect(vg, bx, by, bw * Math.min(1f, progress), bh, 2.5f, progCol);
                } else if ("Всплывающий текст".equals(bStyle) || "Текст %".equals(bStyle)) {
                    String pct = Math.round(progress * 100f) + "%";
                    float ty = screenH * 0.5f + 18f;
                    Render2D.drawTextBold(vg, pct, screenW * 0.5f, ty, 10.5f,
                            progCol, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                } else {
                    if ("Пульсирующий бокс".equals(bStyle) && !Double.isNaN(smoothBlockX)) {
                        double scale = 0.25 + 0.75 * progress;
                        double hw = smoothBlockW * 0.5 * scale;
                        double hh = smoothBlockH * 0.5 * scale;
                        double hd = smoothBlockD * 0.5 * scale;
                        render3DBox(vg, smoothBlockX - hw, smoothBlockY - hh, smoothBlockZ - hd,
                                smoothBlockX + hw, smoothBlockY + hh, smoothBlockZ + hd,
                                progCol, 1.5f, AetherPalette.withAlpha(progCol, 45), false, 0f);
                    }
                    Render2D.drawArc(vg, screenW * 0.5f, screenH * 0.5f, rad, 3.6f,
                            (float) (-Math.PI * 0.5), (float) (Math.PI * 2.0), AetherPalette.withAlpha(0xFF000000, 90));
                    Render2D.drawArc(vg, screenW * 0.5f, screenH * 0.5f, rad, 2.6f,
                            (float) (-Math.PI * 0.5), (float) (progress * Math.PI * 2.0), progCol);
                    float endA = (float) (-Math.PI * 0.5 + progress * Math.PI * 2.0);
                    Render2D.drawCircle(vg, screenW * 0.5f + (float) Math.cos(endA) * rad,
                            screenH * 0.5f + (float) Math.sin(endA) * rad, 2.8f, progCol);
                }
            }
        }
    }

    public void renderAspectRatioBars(ModuleManager mm, long vg, AetherPalette palette, float screenW, float screenH, float dt) {
        renderAspectRatio(mm, vg, palette, screenW, screenH, dt);
    }

    private void renderAspectRatio(ModuleManager mm, long vg, AetherPalette palette, float screenW, float screenH, float dt) {
        if (!mm.aspectRatio.cinemaBars.isEnabled()) return;
        float currentRatio = screenW / Math.max(1f, screenH);
        float targetRatio = mm.aspectRatio.getTargetRatio();
        if (Float.isNaN(smoothAspect) || !mm.aspectRatio.smoothTransition.isEnabled()) {
            smoothAspect = targetRatio;
        } else {
            float speed = mm.aspectRatio.transitionSpeed.asFloat();
            smoothAspect += (targetRatio - smoothAspect) * Math.min(1f, dt * speed);
        }

        if (Math.abs(currentRatio - smoothAspect) < 0.01f) return;

        float barAlpha = mm.aspectRatio.barOpacity.asFloat();
        int barCol = AetherPalette.withAlpha(0xFF000000, Math.round(255f * barAlpha));
        int rimCol = AetherPalette.withAlpha(palette.primary, Math.round(180f * barAlpha));

        if (smoothAspect > currentRatio) {
            float visibleH = screenW / smoothAspect;
            float barH = (screenH - visibleH) * 0.5f;
            if (barH > 0.5f) {
                Render2D.drawRoundedRect(vg, 0f, 0f, screenW, barH, 0f, barCol);
                if (mm.aspectRatio.frostedBorders.isEnabled()) {
                    Render2D.drawLine(vg, 0, barH, screenW, barH, 1.5f, rimCol);
                    Render2D.drawGlowBox(vg, 0, barH - 2f, screenW, 4f, 1f, 3f, AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
                Render2D.drawRoundedRect(vg, 0f, screenH - barH, screenW, barH, 0f, barCol);
                if (mm.aspectRatio.frostedBorders.isEnabled()) {
                    Render2D.drawLine(vg, 0, screenH - barH, screenW, screenH - barH, 1.5f, rimCol);
                    Render2D.drawGlowBox(vg, 0, screenH - barH - 2f, screenW, 4f, 1f, 3f, AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
            }
        } else {
            float visibleW = screenH * smoothAspect;
            float barW = (screenW - visibleW) * 0.5f;
            if (barW > 0.5f) {
                Render2D.drawRoundedRect(vg, 0f, 0f, barW, screenH, 0f, barCol);
                if (mm.aspectRatio.frostedBorders.isEnabled()) {
                    Render2D.drawLine(vg, barW, 0, barW, screenH, 1.5f, rimCol);
                    Render2D.drawGlowBox(vg, barW - 2f, 0, 4f, screenH, 1f, 3f, AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
                Render2D.drawRoundedRect(vg, screenW - barW, 0f, barW, screenH, 0f, barCol);
                if (mm.aspectRatio.frostedBorders.isEnabled()) {
                    Render2D.drawLine(vg, screenW - barW, 0, screenW - barW, screenH, 1.5f, rimCol);
                    Render2D.drawGlowBox(vg, screenW - barW - 2f, 0, 4f, screenH, 1f, 3f, AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
            }
        }
    }

    private void renderItemRadius(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.player == null || mc.world == null) return;
        String mode = mm.itemRadius.target.getValue();
        float baseR = mm.itemRadius.radius.asFloat();
        float pulse = mm.itemRadius.pulsate.isEnabled()
                ? 1f + 0.08f * (float) Math.sin(globalTime * mm.itemRadius.pulseSpeed.asFloat() * 3.0)
                : 1f;
        float r = baseR * pulse;
        int col = palette.resolvePalette(mm.itemRadius.palette.getValue(), mm.itemRadius.color.getValue(), globalTime, 1.0f);
        float thick = mm.itemRadius.thickness.asFloat();
        boolean fill = mm.itemRadius.fill.isEnabled();
        int fillA = Math.round(mm.itemRadius.fillAlpha.asFloat());

        if ("Игрок".equals(mode) || "Оба".equals(mode)) {
            Vec3d pp = mc.player.getLerpedPos(tickDelta);
            drawHolographicGroundDisc(vg, pp.x, pp.y + 0.02, pp.z, r, thick, col, fill, fillA);
        }

        if ("Предметы".equals(mode) || "Оба".equals(mode)) {
            boolean throughWalls = mm.itemRadius.throughWalls.isEnabled();
            for (Entity e : mc.world.getEntities()) {
                if (!(e instanceof ItemEntity item)) continue;
                if (!throughWalls && !mc.player.canSee(item)) continue;
                if (mc.player.squaredDistanceTo(item) > 256.0) continue;

                Vec3d ip = item.getLerpedPos(tickDelta);
                float itemR = 0.85f * pulse;
                drawHolographicGroundDisc(vg, ip.x, ip.y + 0.02, ip.z, itemR, thick * 0.85f, col, fill, Math.round(fillA * 0.7f));

                if (mm.itemRadius.showItemCount.isEnabled() && wts.project(ip.x, ip.y + 0.55, ip.z, ptScratch)) {
                    ItemStack stack = item.getStack();
                    String badge = stack.getName().getString();
                    if (stack.getCount() > 1) badge += " ×" + stack.getCount();
                    float bw = Render2D.measureText(vg, badge, 8.5f) + 12f;
                    float bh = 15f;
                    float bx = ptScratch[0] - bw * 0.5f;
                    float by = ptScratch[1] - bh * 0.5f;
                    Render2D.drawGlowBox(vg, bx, by, bw, bh, 4f, 2f, AetherPalette.withAlpha(col, 50));
                    Render2D.drawRoundedRect(vg, bx, by, bw, bh, 4f, AetherPalette.withAlpha(palette.surface, 215));
                    Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 4f, 1.2f, AetherPalette.withAlpha(col, 190));
                    Render2D.drawText(vg, badge, ptScratch[0], by + bh * 0.5f, 8.5f, palette.onSurface,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }
    }

    private void drawHolographicGroundDisc(long vg, double cx, double cy, double cz, float radius, float thickness, int col, boolean fill, int fillAlpha) {
        int segments = 32;
        boolean hasPrev = false;
        float prevX = 0f, prevY = 0f;
        float firstX = 0f, firstY = 0f;

        for (int i = 0; i <= segments; i++) {
            double angle = (Math.PI * 2.0) * i / segments;
            double px = cx + Math.cos(angle) * radius;
            double pz = cz + Math.sin(angle) * radius;
            if (!wts.project(px, cy, pz, ptScratch)) {
                hasPrev = false;
                continue;
            }
            if (hasPrev) {
                Render2D.drawLine(vg, prevX, prevY, ptScratch[0], ptScratch[1], thickness, col);
            } else if (i == 0) {
                firstX = ptScratch[0];
                firstY = ptScratch[1];
            }
            prevX = ptScratch[0];
            prevY = ptScratch[1];
            hasPrev = true;
        }
        if (hasPrev && firstX != 0f) {
            Render2D.drawLine(vg, prevX, prevY, firstX, firstY, thickness, col);
        }

        if (fill && fillAlpha > 2 && wts.project(cx, cy, cz, ptScratch)) {
            Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], radius * 5.0f, AetherPalette.withAlpha(col, fillAlpha));
        }
    }

    private void renderHoleEsp(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        int r = Math.min(20, (int) Math.round(mm.holeEsp.radius.getValue()));
        BlockPos p = mc.player.getBlockPos();
        BlockPos.Mutable m = new BlockPos.Mutable();
        int col = palette.resolvePalette(mm.holeEsp.palette.getValue(), mm.holeEsp.color.getValue(), globalTime, mm.holeEsp.colorSpeed.asFloat());
        float thickness = mm.holeEsp.thickness.asFloat();
        String shape = mm.holeEsp.shape.getValue();
        boolean bedrock = mm.holeEsp.bedrockOnly.isEnabled();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                for (int dy = -3; dy <= 2; dy++) {
                    int bx = p.getX() + dx;
                    int by = p.getY() + dy;
                    int bz = p.getZ() + dz;
                    if (!isSafeHole(mc, m, bx, by, bz, bedrock)) continue;
                    if (!mm.holeEsp.throughWalls.isEnabled() && !canSeePos(mc, bx + 0.5, by + 0.6, bz + 0.5)) continue;
                    int lineCol = AetherPalette.withAlpha(col, 225);
                    int fillCol = AetherPalette.withAlpha(col, 38);
                    boolean isCorners = "Углы".equals(shape) || "Скобка".equals(shape);
                    float cornerRatio = "Скобка".equals(shape) ? 0.22f : 0.35f;
                    if ("Свечение".equals(shape)) {
                        render3DBox(vg, bx, by, bz, bx + 1.0, by + 0.9, bz + 1.0,
                                AetherPalette.withAlpha(col, 65), thickness * 2.4f, 0, false, 0f);
                    }
                    render3DBox(vg, bx, by, bz, bx + 1.0, by + 0.9, bz + 1.0, lineCol, thickness, fillCol, isCorners, cornerRatio);
                }
            }
        }
    }

    private boolean canSeeEntity(MinecraftClient mc, Entity e) {
        if (mc.player == null || mc.world == null || e == null) return false;
        Vec3d cam = wts != null && wts.isValid() ? wts.getCamPos() : mc.player.getEyePos();
        // 1. Eye position
        Vec3d eye = e.getEyePos();
        if (hasLineOfSight(mc, cam, eye)) return true;
        // 2. Center/chest position
        Vec3d center = new Vec3d(e.getX(), e.getY() + e.getHeight() * 0.5, e.getZ());
        if (hasLineOfSight(mc, cam, center)) return true;
        // 3. Feet position
        Vec3d feet = new Vec3d(e.getX(), e.getY() + 0.15, e.getZ());
        return hasLineOfSight(mc, cam, feet);
    }

    private boolean hasLineOfSight(MinecraftClient mc, Vec3d from, Vec3d to) {
        if (from.squaredDistanceTo(to) < 0.1) return true;
        net.minecraft.world.RaycastContext ctx = new net.minecraft.world.RaycastContext(
                from, to,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE,
                mc.player
        );
        BlockHitResult hit = mc.world.raycast(ctx);
        if (hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS) return true;
        return hit.getPos().squaredDistanceTo(to) <= 0.36;
    }

    private boolean canSeePos(MinecraftClient mc, double x, double y, double z) {
        if (mc.player == null || mc.world == null) return false;
        Vec3d eye = wts != null && wts.isValid() ? wts.getCamPos() : mc.player.getEyePos();
        Vec3d target = new Vec3d(x, y, z);
        return hasLineOfSight(mc, eye, target);
    }

    private boolean isSafeHole(MinecraftClient mc, BlockPos.Mutable m, int x, int y, int z, boolean bedrockOnly) {
        // Interior must have 2 air blocks for a player to stand in
        m.set(x, y, z);
        if (!mc.world.getBlockState(m).isAir()) return false;
        m.set(x, y + 1, z);
        if (!mc.world.getBlockState(m).isAir()) return false;

        // Solid blast-resistant floor underneath
        m.set(x, y - 1, z);
        if (!isHoleWallBlock(mc.world.getBlockState(m), bedrockOnly)) return false;

        // All 4 horizontal walls must be bedrock (or bedrock/obsidian)
        m.set(x + 1, y, z);
        if (!isHoleWallBlock(mc.world.getBlockState(m), bedrockOnly)) return false;
        m.set(x - 1, y, z);
        if (!isHoleWallBlock(mc.world.getBlockState(m), bedrockOnly)) return false;
        m.set(x, y, z + 1);
        if (!isHoleWallBlock(mc.world.getBlockState(m), bedrockOnly)) return false;
        m.set(x, y, z - 1);
        return isHoleWallBlock(mc.world.getBlockState(m), bedrockOnly);
    }

    private static boolean isHoleWallBlock(BlockState state, boolean bedrockOnly) {
        var b = state.getBlock();
        if (b == Blocks.BEDROCK) return true;
        return !bedrockOnly && (b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN || b == Blocks.NETHERITE_BLOCK);
    }

    private void renderHitTints(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        // Hit color is applied directly to the 3D entity models via HitColorApplier (NativeImage OverlayTexture).
        // 2D bounding boxes and frames are intentionally omitted to only recolor the entity model.
    }

    private void renderCosmetics(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.player == null || mc.world == null) return;

        // 1. Render on local player
        renderPlayerCosmetics(mc.player, mc, mm, vg, palette, tickDelta, true);

        // 2. Render on all friends if enabled
        if (mm.cosmetics.showOnFriends.isEnabled() && dev.aetherclient.client.friend.FriendsManager.get() != null) {
            for (PlayerEntity p : mc.world.getPlayers()) {
                if (p != mc.player && dev.aetherclient.client.friend.FriendsManager.get().isFriend(p.getName().getString())) {
                    renderPlayerCosmetics(p, mc, mm, vg, palette, tickDelta, false);
                }
            }
        }
    }

    private void renderPlayerCosmetics(PlayerEntity player, MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta, boolean isLocal) {
        boolean isFirstPerson = isLocal && mc.options.getPerspective().isFirstPerson();
        if (isFirstPerson && !mm.cosmetics.firstPerson.isEnabled()) return;

        Vec3d lp = player.getLerpedPos(tickDelta);
        double ox = lp.x - player.getX();
        double oy = lp.y - player.getY();
        double oz = lp.z - player.getZ();

        float headYaw = net.minecraft.util.math.MathHelper.lerp(tickDelta, player.lastHeadYaw, player.headYaw);
        float bodyYaw = net.minecraft.util.math.MathHelper.lerp(tickDelta, player.lastBodyYaw, player.bodyYaw);
        float pitch = net.minecraft.util.math.MathHelper.lerp(tickDelta, player.lastPitch, player.getPitch());

        double headX, headY, headZ;
        double bodyX, bodyY, bodyZ;

        if (isFirstPerson) {
            Vec3d rot = player.getRotationVector();
            headX = player.getX() + rot.x * 0.35;
            headY = player.getEyeY() + mm.cosmetics.firstPersonOffsetY.asFloat() + rot.y * 0.35;
            headZ = player.getZ() + rot.z * 0.35;
            bodyX = headX;
            bodyY = headY - 0.35;
            bodyZ = headZ;
        } else {
            headX = player.getX() + ox;
            headY = player.getEyeY() + oy;
            headZ = player.getZ() + oz;
            bodyX = player.getX() + ox;
            bodyY = player.getY() + player.getHeight() * 0.65 + oy;
            bodyZ = player.getZ() + oz;
        }

        float size = mm.cosmetics.size.asFloat();
        float speed = mm.cosmetics.speed.asFloat();
        double spin = globalTime * speed * 2.5;
        int col = palette.resolvePalette(mm.cosmetics.palette.getValue(), mm.cosmetics.color.getValue(), globalTime, mm.cosmetics.colorSpeed.asFloat());
        float opacity = mm.cosmetics.opacity.asFloat();
        if (mm.cosmetics.pulse.isEnabled()) {
            opacity *= 0.8f + 0.2f * (float) Math.sin(globalTime * 3.5);
        }
        int alpha = Math.round(opacity * 255f);
        col = AetherPalette.withAlpha(col, alpha);
        int secCol = AetherPalette.withAlpha(mm.cosmetics.secondaryColor.getValue(), alpha);
        boolean glow = mm.cosmetics.glow.isEnabled();

        // 1. Head Slot (Rotates with headYaw + pitch)
        String head = mm.cosmetics.headSlot.getValue();
        switch (head) {
            case "Нимб" -> renderHalo(vg, headX, headY, headZ, headYaw, pitch, size, spin, col, secCol, alpha, glow);
            case "Рога демона" -> renderDemonHorns(vg, headX, headY, headZ, headYaw, pitch, size, col, secCol, alpha, glow);
            case "Шляпа" -> renderHat(vg, headX, headY, headZ, headYaw, pitch, size, spin, col, secCol, alpha, glow);
            case "Корона" -> renderCrown(vg, headX, headY, headZ, headYaw, pitch, size, spin, col, secCol, alpha, glow);
            case "Кошачьи ушки" -> renderCatEars(vg, headX, headY, headZ, headYaw, pitch, size, col, secCol, alpha);
            case "Маска / Бандана" -> renderMask(vg, headX, headY, headZ, headYaw, pitch, size, col, alpha);
            default -> {
            }
        }

        // 2. Body / Back Slot (Sticks to bodyYaw)
        String body = mm.cosmetics.bodySlot.getValue();
        if (body.startsWith("Крылья")) {
            boolean demon = body.contains("Демонические");
            boolean dragon = body.contains("Дракон");
            boolean fairy = body.contains("Фея");
            renderWings(vg, bodyX, bodyY, bodyZ, bodyYaw, size, col, secCol, alpha, mm.cosmetics.flapSpeed.asFloat(), demon, dragon, fairy, glow);
        } else if ("Хвост дракона".equals(body)) {
            renderDragonTail(vg, bodyX, bodyY - 0.45, bodyZ, bodyYaw, size, col, secCol, alpha, glow);
        } else if ("Плащ".equals(body)) {
            renderCape(vg, bodyX, bodyY, bodyZ, bodyYaw, size, col, secCol, alpha, glow);
        }

        // 3. Arms Slot
        String arms = mm.cosmetics.armsSlot.getValue();
        if (!"Нет".equals(arms)) {
            renderArmsCosmetic(vg, bodyX, bodyY, bodyZ, bodyYaw, size, col, secCol, alpha, glow, arms);
        }

        // 4. Legs Slot
        String legs = mm.cosmetics.legsSlot.getValue();
        if (!"Нет".equals(legs)) {
            renderLegsCosmetic(vg, bodyX, bodyY - 0.7, bodyZ, bodyYaw, size, col, secCol, alpha, glow, legs);
        }

        // 5. Aura Slot
        String aura = mm.cosmetics.auraSlot.getValue();
        if ("Орбитальные сферы".equals(aura)) {
            renderOrbitingSpheres(vg, bodyX, bodyY, bodyZ, size, spin, col, secCol, alpha, glow);
        } else if ("Аура пламени".equals(aura)) {
            renderFlameAura(vg, bodyX, bodyY, bodyZ, size, spin, col, alpha);
        } else if ("Световой вихрь".equals(aura)) {
            renderVortexAura(vg, bodyX, bodyY, bodyZ, size, spin, col, alpha, glow);
        }
    }

    private boolean projectHead(double rx, double ry, double rz, double cx, double cy, double cz, float headYaw, float pitch, float[] out) {
        double cosP = Math.cos(Math.toRadians(pitch));
        double sinP = Math.sin(Math.toRadians(pitch));
        double y1 = ry * cosP - rz * sinP;
        double z1 = ry * sinP + rz * cosP;

        double cosY = Math.cos(Math.toRadians(-headYaw));
        double sinY = Math.sin(Math.toRadians(-headYaw));
        double x2 = rx * cosY + z1 * sinY;
        double z2 = -rx * sinY + z1 * cosY;

        return wts.project(cx + x2, cy + y1, cz + z2, out);
    }

    private boolean projectBody(double rx, double ry, double rz, double cx, double cy, double cz, float bodyYaw, float[] out) {
        double cosY = Math.cos(Math.toRadians(-bodyYaw));
        double sinY = Math.sin(Math.toRadians(-bodyYaw));
        double x2 = rx * cosY + rz * sinY;
        double z2 = -rx * sinY + rz * cosY;

        return wts.project(cx + x2, cy + ry, cz + z2, out);
    }

    /** 3D Solid Volumetric Toroidal Halo with dual glowing face layers */
    private void renderHalo(long vg, double cx, double cy, double cz, float headYaw, float pitch, float size, double spin, int col, int secCol, int alpha, boolean glow) {
        double rIn = 0.28 * size;
        double rOut = 0.42 * size;
        double hTop = 0.34 * size;
        double hBot = 0.29 * size;
        int segs = 16;
        int fillCol = AetherPalette.withAlpha(col, Math.round(alpha * 0.45f));
        int outCol = col;

        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs + spin * 0.4;
            double a1 = (i + 1) * Math.PI * 2.0 / segs + spin * 0.4;

            double cos0 = Math.cos(a0), sin0 = Math.sin(a0);
            double cos1 = Math.cos(a1), sin1 = Math.sin(a1);

            // Top quad face
            if (projectHead(rIn * cos0, hTop, rIn * sin0, cx, cy, cz, headYaw, pitch, ptScratch)
                    && projectHead(rOut * cos0, hTop, rOut * sin0, cx, cy, cz, headYaw, pitch, ptScratch2)
                    && projectHead(rOut * cos1, hTop, rOut * sin1, cx, cy, cz, headYaw, pitch, ptScratch3)
                    && projectHead(rIn * cos1, hTop, rIn * sin1, cx, cy, cz, headYaw, pitch, ptScratch4)) {
                Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], fillCol, outCol, 1.2f);
            }

            // Outer rim vertical face
            if (projectHead(rOut * cos0, hTop, rOut * sin0, cx, cy, cz, headYaw, pitch, ptScratch)
                    && projectHead(rOut * cos0, hBot, rOut * sin0, cx, cy, cz, headYaw, pitch, ptScratch2)
                    && projectHead(rOut * cos1, hBot, rOut * sin1, cx, cy, cz, headYaw, pitch, ptScratch3)
                    && projectHead(rOut * cos1, hTop, rOut * sin1, cx, cy, cz, headYaw, pitch, ptScratch4)) {
                int rimCol = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.55f));
                Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], rimCol, outCol, 1.0f);
            }
        }
    }

    /** 3D Solid Faceted Curved Demon Horns */
    private void renderDemonHorns(long vg, double cx, double cy, double cz, float headYaw, float pitch, float size, int col, int secCol, int alpha, boolean glow) {
        int baseFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.75f));
        int midFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.85f));

        for (int side = -1; side <= 1; side += 2) {
            // Base ring (4 vertices)
            double bx = side * 0.20 * size, by = 0.18 * size, bz = 0.10 * size;
            double bw = 0.045 * size;

            // Mid ring (4 vertices) curving back and up
            double mx = side * 0.33 * size, my = 0.38 * size, mz = -0.06 * size;
            double mw = 0.030 * size;

            // Tip
            double tx = side * 0.40 * size, ty = 0.54 * size, tz = -0.22 * size;

            double[][] bPts = {
                    {bx - bw * side, by, bz - bw},
                    {bx + bw * side, by, bz - bw},
                    {bx + bw * side, by, bz + bw},
                    {bx - bw * side, by, bz + bw}
            };

            double[][] mPts = {
                    {mx - mw * side, my, mz - mw},
                    {mx + mw * side, my, mz - mw},
                    {mx + mw * side, my, mz + mw},
                    {mx - mw * side, my, mz + mw}
            };

            // Base to Mid quad faces
            for (int k = 0; k < 4; k++) {
                int next = (k + 1) % 4;
                if (projectHead(bPts[k][0], bPts[k][1], bPts[k][2], cx, cy, cz, headYaw, pitch, ptScratch)
                        && projectHead(bPts[next][0], bPts[next][1], bPts[next][2], cx, cy, cz, headYaw, pitch, ptScratch2)
                        && projectHead(mPts[next][0], mPts[next][1], mPts[next][2], cx, cy, cz, headYaw, pitch, ptScratch3)
                        && projectHead(mPts[k][0], mPts[k][1], mPts[k][2], cx, cy, cz, headYaw, pitch, ptScratch4)) {
                    Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                            ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], baseFill, col, 1.4f);
                }
            }

            // Mid to Tip triangular faces
            if (projectHead(tx, ty, tz, cx, cy, cz, headYaw, pitch, ptScratch)) {
                float tipX = ptScratch[0], tipY = ptScratch[1];
                for (int k = 0; k < 4; k++) {
                    int next = (k + 1) % 4;
                    if (projectHead(mPts[k][0], mPts[k][1], mPts[k][2], cx, cy, cz, headYaw, pitch, ptScratch2)
                            && projectHead(mPts[next][0], mPts[next][1], mPts[next][2], cx, cy, cz, headYaw, pitch, ptScratch3)) {
                        Render2D.drawFilledPoly3(vg, ptScratch2[0], ptScratch2[1], ptScratch3[0], ptScratch3[1],
                                tipX, tipY, midFill, secCol, 1.4f);
                    }
                }
                Render2D.drawCircle(vg, tipX, tipY, 2.5f * size, 0xFFFFFFFF);
            }
        }
    }

    /** 3D Solid Wizard / Fedora Hat with solid brim and cone faces */
    private void renderHat(long vg, double cx, double cy, double cz, float headYaw, float pitch, float size, double spin, int col, int secCol, int alpha, boolean glow) {
        double apexY = 0.65 * size;
        double baseR = 0.44 * size;
        double brimY = 0.18 * size;
        int segs = 12;
        int fillCol = AetherPalette.withAlpha(col, Math.round(alpha * 0.70f));

        if (projectHead(0, apexY, -0.10 * size, cx, cy, cz, headYaw, pitch, ptScratch)) {
            float ax = ptScratch[0], ay = ptScratch[1];
            for (int i = 0; i < segs; i++) {
                double a0 = i * Math.PI * 2.0 / segs;
                double a1 = (i + 1) * Math.PI * 2.0 / segs;

                if (projectHead(Math.cos(a0) * baseR, brimY, Math.sin(a0) * baseR, cx, cy, cz, headYaw, pitch, ptScratch2)
                        && projectHead(Math.cos(a1) * baseR, brimY, Math.sin(a1) * baseR, cx, cy, cz, headYaw, pitch, ptScratch3)) {
                    Render2D.drawFilledPoly3(vg, ptScratch2[0], ptScratch2[1], ptScratch3[0], ptScratch3[1],
                            ax, ay, i % 2 == 0 ? fillCol : AetherPalette.withAlpha(secCol, Math.round(alpha * 0.60f)), col, 1.2f);
                }
            }
        }
    }

    /** 3D Solid Imperial Crown with faceted cylinder base, peaks and jewels */
    private void renderCrown(long vg, double cx, double cy, double cz, float headYaw, float pitch, float size, double spin, int col, int secCol, int alpha, boolean glow) {
        double baseR = 0.33 * size;
        double botY = 0.16 * size;
        double topY = 0.25 * size;
        int segs = 10;
        int goldFill = AetherPalette.withAlpha(0xFFFFD700, Math.round(alpha * 0.85f));
        int goldOutline = 0xFFFFA000;

        // Cylindrical band quads
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs + spin * 0.2;
            double a1 = (i + 1) * Math.PI * 2.0 / segs + spin * 0.2;

            if (projectHead(Math.cos(a0) * baseR, botY, Math.sin(a0) * baseR, cx, cy, cz, headYaw, pitch, ptScratch)
                    && projectHead(Math.cos(a1) * baseR, botY, Math.sin(a1) * baseR, cx, cy, cz, headYaw, pitch, ptScratch2)
                    && projectHead(Math.cos(a1) * baseR, topY, Math.sin(a1) * baseR, cx, cy, cz, headYaw, pitch, ptScratch3)
                    && projectHead(Math.cos(a0) * baseR, topY, Math.sin(a0) * baseR, cx, cy, cz, headYaw, pitch, ptScratch4)) {
                Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], goldFill, goldOutline, 1.2f);
            }
        }

        // 5 Solid Triangular Peaks + Jewel Gems
        int peaks = 5;
        for (int i = 0; i < peaks; i++) {
            double aMid = i * Math.PI * 2.0 / peaks + spin * 0.2;
            double aLeft = aMid - 0.28;
            double aRight = aMid + 0.28;
            double peakH = topY + 0.15 * size;

            if (projectHead(Math.cos(aLeft) * baseR, topY, Math.sin(aLeft) * baseR, cx, cy, cz, headYaw, pitch, ptScratch)
                    && projectHead(Math.cos(aRight) * baseR, topY, Math.sin(aRight) * baseR, cx, cy, cz, headYaw, pitch, ptScratch2)
                    && projectHead(Math.cos(aMid) * (baseR * 1.08), peakH, Math.sin(aMid) * (baseR * 1.08), cx, cy, cz, headYaw, pitch, ptScratch3)) {
                Render2D.drawFilledPoly3(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], goldFill, goldOutline, 1.4f);
                float gemX = ptScratch3[0], gemY = ptScratch3[1];
                Render2D.drawCircle(vg, gemX, gemY, 3.2f * size, col);
                Render2D.drawCircle(vg, gemX, gemY, 1.6f * size, 0xFFFFFFFF);
            }
        }
    }

    /** 3D Solid Cat Ears with depth prism and pastel inner ear */
    private void renderCatEars(long vg, double cx, double cy, double cz, float headYaw, float pitch, float size, int col, int secCol, int alpha) {
        double upY = 0.18 * size;
        int outerFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.85f));
        int innerFill = AetherPalette.withAlpha(0xFFFF80AB, Math.round(alpha * 0.90f));

        for (int side = -1; side <= 1; side += 2) {
            double inX = side * 0.08 * size, inY = upY, inZ = 0.02 * size;
            double tipX = side * 0.28 * size, tipY = upY + 0.30 * size, tipZ = -0.04 * size;
            double exX = side * 0.32 * size, exY = upY, exZ = 0.02 * size;

            // Outer triangular ear face
            if (projectHead(inX, inY, inZ, cx, cy, cz, headYaw, pitch, ptScratch)
                    && projectHead(exX, exY, exZ, cx, cy, cz, headYaw, pitch, ptScratch2)
                    && projectHead(tipX, tipY, tipZ, cx, cy, cz, headYaw, pitch, ptScratch3)) {
                Render2D.drawFilledPoly3(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], outerFill, col, 1.6f);

                // Inset inner ear
                double iInX = inX * 0.75 + tipX * 0.25;
                double iExX = exX * 0.75 + tipX * 0.25;
                double iTipX = tipX * 0.85 + (inX + exX) * 0.075;
                double iTipY = upY + 0.22 * size;

                if (projectHead(iInX, inY + 0.03 * size, inZ, cx, cy, cz, headYaw, pitch, ptScratch)
                        && projectHead(iExX, exY + 0.03 * size, exZ, cx, cy, cz, headYaw, pitch, ptScratch2)
                        && projectHead(iTipX, iTipY, tipZ, cx, cy, cz, headYaw, pitch, ptScratch4)) {
                    Render2D.drawFilledPoly3(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                            ptScratch4[0], ptScratch4[1], innerFill, 0xFFFF80AB, 1.0f);
                }
            }
        }
    }

    /** 3D Solid Tactical Mask */
    private void renderMask(long vg, double cx, double cy, double cz, float headYaw, float pitch, float size, int col, int alpha) {
        double mY = -0.08 * size;
        double frontZ = 0.24 * size;
        int maskFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.75f));

        if (projectHead(-0.20 * size, mY, frontZ * 0.8, cx, cy, cz, headYaw, pitch, ptScratch)
                && projectHead(0.20 * size, mY, frontZ * 0.8, cx, cy, cz, headYaw, pitch, ptScratch2)
                && projectHead(0.18 * size, mY - 0.16 * size, frontZ * 0.7, cx, cy, cz, headYaw, pitch, ptScratch3)
                && projectHead(-0.18 * size, mY - 0.16 * size, frontZ * 0.7, cx, cy, cz, headYaw, pitch, ptScratch4)) {
            Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                    ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], maskFill, col, 1.4f);
        }
    }

    /** 3D Articulated Solid Polygon Wings with real physics flapping wave */
    private void renderWings(long vg, double cx, double cy, double cz, float bodyYaw, float size, int col, int secCol, int alpha, float flapSpeed, boolean demon, boolean dragon, boolean fairy, boolean glow) {
        float flap = (float) Math.sin(globalTime * flapSpeed * 4.5f);
        double flapZ = flap * 0.32 * size;
        int membraneFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.55f));
        int membraneMidFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.60f));
        int boneCol = glow ? 0xFFFFFFFF : secCol;

        if (fairy) {
            int upperFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.42f));
            int lowerFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.36f));
            for (int side = -1; side <= 1; side += 2) {
                double rX = side * 0.10 * size, rY = 0.04 * size, rZ = -0.18 * size;
                double u1X = side * 0.72 * size, u1Y = 0.56 * size, u1Z = -0.28 * size + flapZ * 1.1;
                double u2X = side * 1.15 * size, u2Y = 0.28 * size, u2Z = -0.34 * size + flapZ * 1.5;
                double midX = side * 0.55 * size, midY = -0.02 * size, midZ = -0.24 * size + flapZ * 0.8;
                double l1X = side * 0.88 * size, l1Y = -0.34 * size, l1Z = -0.30 * size + flapZ * 1.2;
                double l2X = side * 0.35 * size, l2Y = -0.42 * size, l2Z = -0.22 * size + flapZ * 0.6;
                if (projectBody(rX, rY, rZ, cx, cy, cz, bodyYaw, ptScratch)
                        && projectBody(u1X, u1Y, u1Z, cx, cy, cz, bodyYaw, ptScratch2)
                        && projectBody(u2X, u2Y, u2Z, cx, cy, cz, bodyYaw, ptScratch3)
                        && projectBody(midX, midY, midZ, cx, cy, cz, bodyYaw, ptScratch4)) {
                    Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                            ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], upperFill, boneCol, glow ? 1.6f : 1.0f);
                }
                if (projectBody(rX, rY - 0.06 * size, rZ, cx, cy, cz, bodyYaw, ptScratch)
                        && projectBody(midX, midY, midZ, cx, cy, cz, bodyYaw, ptScratch2)
                        && projectBody(l1X, l1Y, l1Z, cx, cy, cz, bodyYaw, ptScratch3)
                        && projectBody(l2X, l2Y, l2Z, cx, cy, cz, bodyYaw, ptScratch4)) {
                    Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                            ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], lowerFill, col, glow ? 1.4f : 0.9f);
                }
            }
            return;
        }

        for (int side = -1; side <= 1; side += 2) {
            // Wing root at shoulder blades
            double rX = side * 0.12 * size, rY = 0.05 * size, rZ = -0.18 * size;
            // Elbow joint
            double eX = side * 0.60 * size, eY = (demon ? 0.48 : (dragon ? 0.52 : 0.40)) * size, eZ = -0.26 * size + flapZ * 0.7;
            // Outer wrist
            double wX = side * 1.05 * size, wY = (demon ? 0.68 : (dragon ? 0.75 : 0.55)) * size, wZ = -0.34 * size + flapZ * 1.3;
            // Wing tip
            double tX = side * 1.45 * size, tY = (demon ? 0.52 : (dragon ? 0.65 : 0.45)) * size, tZ = -0.42 * size + flapZ * 1.8;

            // Trailing feather/membrane nodes
            double f1X = side * 1.20 * size, f1Y = 0.10 * size, f1Z = -0.36 * size + flapZ * 1.4;
            double f2X = side * 0.80 * size, f2Y = -0.12 * size, f2Z = -0.28 * size + flapZ * 0.9;
            double f3X = side * 0.42 * size, f3Y = -0.22 * size, f3Z = -0.22 * size + flapZ * 0.5;

            // Panel 1 (Inner Membrane): Triangle Root -> Elbow -> F3
            if (projectBody(rX, rY, rZ, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ptScratch2)
                    && projectBody(f3X, f3Y, f3Z, cx, cy, cz, bodyYaw, ptScratch3)) {
                Render2D.drawFilledPoly3(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], membraneFill, col, 1.4f);
            }

            // Panel 2 (Middle Membrane): Quad Elbow -> Wrist -> F2 -> F3
            if (projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(wX, wY, wZ, cx, cy, cz, bodyYaw, ptScratch2)
                    && projectBody(f2X, f2Y, f2Z, cx, cy, cz, bodyYaw, ptScratch3)
                    && projectBody(f3X, f3Y, f3Z, cx, cy, cz, bodyYaw, ptScratch4)) {
                Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], membraneMidFill, secCol, 1.4f);
            }

            // Panel 3 (Outer Membrane): Quad Wrist -> Tip -> F1 -> F2
            if (projectBody(wX, wY, wZ, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(tX, tY, tZ, cx, cy, cz, bodyYaw, ptScratch2)
                    && projectBody(f1X, f1Y, f1Z, cx, cy, cz, bodyYaw, ptScratch3)
                    && projectBody(f2X, f2Y, f2Z, cx, cy, cz, bodyYaw, ptScratch4)) {
                Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], membraneFill, col, 1.4f);
            }

            // Structural Bone Spars with Glowing Trim
            if (projectBody(rX, rY, rZ, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ptScratch2)) {
                Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], 3.2f, boneCol);
            }
            if (projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(wX, wY, wZ, cx, cy, cz, bodyYaw, ptScratch2)) {
                Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], 2.8f, boneCol);
            }
            if (projectBody(wX, wY, wZ, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(tX, tY, tZ, cx, cy, cz, bodyYaw, ptScratch2)) {
                Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], 2.4f, boneCol);
            }

            // Demon / Dragon Claw Talons at joints
            if (demon || dragon) {
                if (projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ptScratch)
                        && projectBody(eX + side * 0.08 * size, eY + 0.10 * size, eZ, cx, cy, cz, bodyYaw, ptScratch2)) {
                    Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], 3.0f, 0xFFFFFFFF);
                }
            }
        }
    }

    /** 3D Solid Segmented Dragon Tail with dorsal spikes */
    private void renderDragonTail(long vg, double cx, double cy, double cz, float bodyYaw, float size, int col, int secCol, int alpha, boolean glow) {
        int segCount = 5;
        int tailFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.70f));
        int spikeFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.90f));

        for (int i = 0; i < segCount - 1; i++) {
            double sway0 = Math.sin(globalTime * 3.2 + i * 0.7) * (0.09 * (i + 1)) * size;
            double sway1 = Math.sin(globalTime * 3.2 + (i + 1) * 0.7) * (0.09 * (i + 2)) * size;

            double w0 = (0.14 - i * 0.02) * size;
            double w1 = (0.14 - (i + 1) * 0.02) * size;

            double y0 = -i * 0.16 * size;
            double y1 = -(i + 1) * 0.16 * size;

            double z0 = -0.18 * size - (i * 0.18 * size);
            double z1 = -0.18 * size - ((i + 1) * 0.18 * size);

            // Quad vertebrae segment
            if (projectBody(sway0 - w0, y0, z0, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(sway0 + w0, y0, z0, cx, cy, cz, bodyYaw, ptScratch2)
                    && projectBody(sway1 + w1, y1, z1, cx, cy, cz, bodyYaw, ptScratch3)
                    && projectBody(sway1 - w1, y1, z1, cx, cy, cz, bodyYaw, ptScratch4)) {
                Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], tailFill, col, 1.2f);
            }

            // Dorsal Spike triangle
            if (projectBody(sway0 - w0 * 0.5, y0, z0, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(sway0 + w0 * 0.5, y0, z0, cx, cy, cz, bodyYaw, ptScratch2)
                    && projectBody(sway0, y0 + 0.12 * size, z0, cx, cy, cz, bodyYaw, ptScratch3)) {
                Render2D.drawFilledPoly3(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], spikeFill, 0xFFFFFFFF, 1.0f);
            }
        }
    }

    /** 3D Solid Waving Cloth Cape Grid */
    private void renderCape(long vg, double cx, double cy, double cz, float bodyYaw, float size, int col, int secCol, int alpha, boolean glow) {
        int rows = 4;
        int cols = 3;
        int capeFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.75f));
        int capeBorder = 0xFFFFD700; // Gold trim

        for (int r = 0; r < rows; r++) {
            double fracY0 = (double) r / rows;
            double fracY1 = (double) (r + 1) / rows;

            double y0 = 0.05 * size - fracY0 * 0.90 * size;
            double y1 = 0.05 * size - fracY1 * 0.90 * size;

            double wave0 = Math.sin(globalTime * 3.5 + fracY0 * 4.0) * 0.08 * size;
            double wave1 = Math.sin(globalTime * 3.5 + fracY1 * 4.0) * 0.08 * size;

            double z0 = -0.20 * size - fracY0 * 0.16 * size + wave0;
            double z1 = -0.20 * size - fracY1 * 0.16 * size + wave1;

            for (int c = 0; c < cols; c++) {
                double fracX0 = (double) c / cols * 2.0 - 1.0;
                double fracX1 = (double) (c + 1) / cols * 2.0 - 1.0;

                double x0_0 = fracX0 * (0.24 * size);
                double x1_0 = fracX1 * (0.24 * size);
                double x0_1 = fracX0 * (0.28 * size);
                double x1_1 = fracX1 * (0.28 * size);

                if (projectBody(x0_0, y0, z0, cx, cy, cz, bodyYaw, ptScratch)
                        && projectBody(x1_0, y0, z0, cx, cy, cz, bodyYaw, ptScratch2)
                        && projectBody(x1_1, y1, z1, cx, cy, cz, bodyYaw, ptScratch3)
                        && projectBody(x0_1, y1, z1, cx, cy, cz, bodyYaw, ptScratch4)) {
                    int border = (r == rows - 1 || c == 0 || c == cols - 1) ? capeBorder : col;
                    Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                            ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], capeFill, border, 1.2f);
                }
            }
        }
    }

    private void renderArmsCosmetic(long vg, double cx, double cy, double cz, float bodyYaw, float size, int col, int secCol, int alpha, boolean glow, String mode) {
        double armY = -0.15 * size;
        int bandFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.80f));

        for (int side = -1; side <= 1; side += 2) {
            double ax = side * 0.38 * size;
            double bw = 0.09 * size;
            if ("Когти".equals(mode)) {
                double handY = armY - 0.24 * size;
                for (int c = -1; c <= 1; c++) {
                    double czOff = c * 0.04 * size;
                    if (projectBody(ax, handY, czOff, cx, cy, cz, bodyYaw, ptScratch)
                            && projectBody(ax + side * 0.05 * size, handY - 0.16 * size, czOff + 0.08 * size, cx, cy, cz, bodyYaw, ptScratch2)) {
                        Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                                glow ? 2.4f : 1.5f, AetherPalette.withAlpha(secCol, alpha));
                    }
                }
            } else if ("Браслеты".equals(mode)) {
                double wristY = armY - 0.16 * size;
                if (projectBody(ax - bw, wristY, 0, cx, cy, cz, bodyYaw, ptScratch)
                        && projectBody(ax + bw, wristY, 0, cx, cy, cz, bodyYaw, ptScratch2)
                        && projectBody(ax + bw, wristY - 0.06 * size, 0, cx, cy, cz, bodyYaw, ptScratch3)
                        && projectBody(ax - bw, wristY - 0.06 * size, 0, cx, cy, cz, bodyYaw, ptScratch4)) {
                    Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                            ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1],
                            AetherPalette.withAlpha(secCol, Math.round(alpha * 0.85f)), col, glow ? 1.8f : 1.1f);
                }
            } else { // "Митенки / Рукава"
                if (projectBody(ax - bw, armY, 0, cx, cy, cz, bodyYaw, ptScratch)
                        && projectBody(ax + bw, armY, 0, cx, cy, cz, bodyYaw, ptScratch2)
                        && projectBody(ax + bw, armY - 0.18 * size, 0, cx, cy, cz, bodyYaw, ptScratch3)
                        && projectBody(ax - bw, armY - 0.18 * size, 0, cx, cy, cz, bodyYaw, ptScratch4)) {
                    Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                            ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], bandFill, secCol, 1.4f);
                }
            }
        }
    }

    private void renderLegsCosmetic(long vg, double cx, double cy, double cz, float bodyYaw, float size, int col, int secCol, int alpha, boolean glow, String mode) {
        if ("Огненная поступь".equals(mode)) {
            int embers = 8;
            for (int i = 0; i < embers; i++) {
                double a = globalTime * 2.8 + i * (Math.PI * 2.0 / embers);
                double r = 0.28 * size;
                double fy = -0.58 * size + ((globalTime * 0.9 + i * 0.12) % 0.35) * size;
                if (projectBody(Math.cos(a) * r, fy, Math.sin(a) * r, cx, cy, cz, bodyYaw, ptScratch)) {
                    int fCol = AetherPalette.lerpArgb(col, 0xFFFFB703, (i % 3) * 0.35f);
                    if (glow) Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 4.2f * size, AetherPalette.withAlpha(fCol, Math.round(alpha * 0.28f)));
                    Render2D.drawCircle(vg, ptScratch[0], ptScratch[1], 2.1f * size, AetherPalette.withAlpha(fCol, alpha));
                }
            }
            return;
        }
        double legTopY = -0.40 * size;
        int bandFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.80f));

        for (int side = -1; side <= 1; side += 2) {
            double lx = side * 0.18 * size;
            double bw = 0.08 * size;

            if (projectBody(lx - bw, legTopY, 0, cx, cy, cz, bodyYaw, ptScratch)
                    && projectBody(lx + bw, legTopY, 0, cx, cy, cz, bodyYaw, ptScratch2)
                    && projectBody(lx + bw, legTopY - 0.16 * size, 0, cx, cy, cz, bodyYaw, ptScratch3)
                    && projectBody(lx - bw, legTopY - 0.16 * size, 0, cx, cy, cz, bodyYaw, ptScratch4)) {
                Render2D.drawFilledPoly4(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1],
                        ptScratch3[0], ptScratch3[1], ptScratch4[0], ptScratch4[1], bandFill, col, 1.4f);
            }
        }
    }

    private void renderOrbitingSpheres(long vg, double cx, double cy, double cz, float size, double spin, int col, int secCol, int alpha, boolean glow) {
        int count = 4;
        double orbR = 0.55 * size;
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2.0 / count + spin;
            double ox = Math.cos(a) * orbR;
            double oy = Math.sin(a * 2.0 + spin) * 0.12 * size;
            double oz = Math.sin(a) * orbR;
            if (wts.project(cx + ox, cy + oy, cz + oz, ptScratch)) {
                float sx = ptScratch[0], sy = ptScratch[1];
                float r = 4.5f * size;
                if (glow) {
                    Render2D.drawCircle(vg, sx, sy, r * 2.4f, AetherPalette.withAlpha(col, Math.round(alpha * 0.30f)));
                    Render2D.drawRing(vg, sx, sy, r * 1.6f, 1.2f, AetherPalette.withAlpha(secCol, Math.round(alpha * 0.70f)));
                }
                Render2D.drawCircle(vg, sx, sy, r, i % 2 == 0 ? col : secCol);
                Render2D.drawCircle(vg, sx - r * 0.25f, sy - r * 0.25f, r * 0.4f, 0xFFFFFFFF);
            }
        }
    }

    private void renderFlameAura(long vg, double cx, double cy, double cz, float size, double spin, int col, int alpha) {
        int embers = 16;
        double auraR = 0.45 * size;
        for (int i = 0; i < embers; i++) {
            double t = (globalTime * 1.2 + (double) i / embers) % 1.0;
            double a = i * 2.4 + spin * 0.5;
            double ox = Math.cos(a) * (auraR * (0.8 + 0.3 * Math.sin(t * 6.28)));
            double oy = (-0.6 * size) + t * (1.2 * size);
            double oz = Math.sin(a) * (auraR * (0.8 + 0.3 * Math.sin(t * 6.28)));
            if (wts.project(cx + ox, cy + oy, cz + oz, ptScratch)) {
                float sx = ptScratch[0], sy = ptScratch[1];
                float flameA = (1f - (float) t) * alpha;
                float r = (3.6f - (float) t * 2.2f) * size;
                int flameCol = AetherPalette.lerpArgb(col, 0xFFFFE57F, (float) t);
                Render2D.drawCircle(vg, sx, sy, r * 1.8f, AetherPalette.withAlpha(flameCol, Math.round(flameA * 0.35f)));
                Render2D.drawCircle(vg, sx, sy, r, AetherPalette.withAlpha(flameCol, Math.round(flameA)));
            }
        }
    }

    private void renderVortexAura(long vg, double cx, double cy, double cz, float size, double spin, int col, int alpha, boolean glow) {
        int trails = 3;
        double radius = 0.50 * size;
        for (int t = 0; t < trails; t++) {
            double phase = t * (Math.PI * 2.0 / trails);
            boolean prev = false;
            float px0 = 0f, py0 = 0f;
            for (int i = 0; i <= 16; i++) {
                double frac = (double) i / 16.0;
                double a = frac * Math.PI * 3.0 + spin * 1.5 + phase;
                double r = radius * (1.0 - frac * 0.5);
                double vx = Math.cos(a) * r;
                double vy = (-0.5 + frac * 1.2) * size;
                double vz = Math.sin(a) * r;
                if (wts.project(cx + vx, cy + vy, cz + vz, ptScratch)) {
                    if (prev) {
                        Render2D.drawLine(vg, px0, py0, ptScratch[0], ptScratch[1], 2.2f, AetherPalette.withAlpha(col, Math.round(alpha * (1f - (float) frac * 0.5f))));
                    }
                    px0 = ptScratch[0]; py0 = ptScratch[1]; prev = true;
                } else prev = false;
            }
        }
    }

    /** 3D Entity Hitboxes and Eye Vector Visualization */
    private void renderHitboxes(MinecraftClient mc, ModuleManager mm, long vg, float tickDelta) {
        if (mc.world == null || mc.player == null) return;
        int lineCol = mm.hitboxes.color.getValue();
        float thick = mm.hitboxes.lineWidth.asFloat();
        int fillAlpha = mm.hitboxes.fill.isEnabled() ? Math.round(mm.hitboxes.fillAlpha.asFloat() * 255f) : 0;
        boolean showEye = mm.hitboxes.eyeVector.isEnabled();
        int eyeCol = mm.hitboxes.eyeColor.getValue();
        boolean invisibleOk = mm.hitboxes.invisible.isEnabled();
        boolean playersOnly = mm.hitboxes.playersOnly.isEnabled();
        boolean throughWalls = mm.hitboxes.throughWalls.isEnabled();
        double expand = mm.hitboxes.expand.getValue();
        String shape = mm.hitboxes.shape.getValue();

        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
            if (!(e instanceof LivingEntity) || mm.freecam.isDummy(e)) continue;
            if (playersOnly && !(e instanceof PlayerEntity)) continue;
            if (e.isInvisible() && !invisibleOk) continue;
            if (!throughWalls && !canSeeEntity(mc, e)) continue;

            Vec3d lerped = e.getLerpedPos(tickDelta);
            double ox = lerped.x - e.getX();
            double oy = lerped.y - e.getY();
            double oz = lerped.z - e.getZ();
            Box bb = e.getBoundingBox().offset(ox, oy, oz);
            if (expand > 0.001) {
                bb = bb.expand(expand);
            }

            int boxCol = lineCol;
            if (mm.hitboxes.healthColor.isEnabled() && e instanceof LivingEntity le) {
                float hpRatio = Math.max(0f, Math.min(1f, le.getHealth() / Math.max(1f, le.getMaxHealth())));
                boxCol = AetherPalette.lerpArgb(0xFFEF4444, 0xFF22C55E, hpRatio);
            }
            int boxFill = AetherPalette.withAlpha(boxCol, fillAlpha);

            if ("Цилиндр".equals(shape)) {
                double cx = (bb.minX + bb.maxX) * 0.5;
                double cz = (bb.minZ + bb.maxZ) * 0.5;
                float r = (float) ((bb.maxX - bb.minX) * 0.5);
                drawHolographicGroundDisc(vg, cx, bb.minY, cz, r, thick, boxCol, false, 0);
                drawHolographicGroundDisc(vg, cx, bb.maxY, cz, r, thick, boxCol, false, 0);
                for (int k = 0; k < 4; k++) {
                    double a = k * Math.PI * 0.5;
                    double rx = cx + Math.cos(a) * r;
                    double rz = cz + Math.sin(a) * r;
                    if (wts.projectClippedSegment(rx, bb.minY, rz, rx, bb.maxY, rz, segScratch)) {
                        Render2D.drawLine(vg, segScratch[0], segScratch[1], segScratch[2], segScratch[3], thick, boxCol);
                    }
                }
            } else {
                boolean isCorners = "Углы".equals(shape);
                if ("Свечение".equals(shape)) {
                    render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                            AetherPalette.withAlpha(boxCol, 65), thick * 2.4f, 0, false, 0f);
                }
                render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                        boxCol, thick, boxFill, isCorners, 0.28f);
            }

            if (showEye) {
                Vec3d rot = e.getRotationVector();
                double eyeLen = mm.hitboxes.eyeVectorLength.asFloat();
                double eyeX = lerped.x;
                double eyeY = e.getEyeY() + oy;
                double eyeZ = lerped.z;
                double targetX = eyeX + rot.x * eyeLen;
                double targetY = eyeY + rot.y * eyeLen;
                double targetZ = eyeZ + rot.z * eyeLen;

                if (wts.projectClippedSegment(eyeX, eyeY, eyeZ, targetX, targetY, targetZ, segScratch)) {
                    Render2D.drawLine(vg, segScratch[0], segScratch[1], segScratch[2], segScratch[3], 1.7f, eyeCol);
                    if (wts.project(targetX, targetY, targetZ, ptScratch2)) {
                        Render2D.drawCircle(vg, ptScratch2[0], ptScratch2[1], 2.6f, eyeCol);
                        Render2D.drawCircle(vg, ptScratch2[0], ptScratch2[1], 1.3f, 0xFFFFFFFF);
                    }
                }
            }
            if (mm.hitboxes.facingAngle.isEnabled()) {
                double yawRad = Math.toRadians(e.getYaw() + 90f);
                double spread = 0.45;
                double r = 0.85;
                if (wts.project(lerped.x, lerped.y + 0.05, lerped.z, ptScratch)
                        && wts.project(lerped.x + Math.cos(yawRad - spread) * r, lerped.y + 0.05, lerped.z + Math.sin(yawRad - spread) * r, ptScratch2)
                        && wts.project(lerped.x + Math.cos(yawRad + spread) * r, lerped.y + 0.05, lerped.z + Math.sin(yawRad + spread) * r, ptScratch3)) {
                    Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch2[0], ptScratch2[1], 1.4f, AetherPalette.withAlpha(eyeCol, 190));
                    Render2D.drawLine(vg, ptScratch[0], ptScratch[1], ptScratch3[0], ptScratch3[1], 1.4f, AetherPalette.withAlpha(eyeCol, 190));
                }
            }
        }
    }

    private void spawnFloatingDamage(LivingEntity target, float amt, boolean isHeal, ModuleManager mm) {
        if (!mm.hpCounter.isEnabled()) return;
        FloatingDamage fd = floatingDamagePool.acquire();
        fd.target = target;
        fd.offsetX = (rng.nextDouble() - 0.5) * 0.35;
        fd.offsetZ = (rng.nextDouble() - 0.5) * 0.35;
        fd.baseOffsetY = target.getHeight() + 0.22 + rng.nextDouble() * 0.16;
        fd.riseY = 0.0;
        fd.lastX = target.getX() + fd.offsetX;
        fd.lastY = target.getY() + fd.baseOffsetY;
        fd.lastZ = target.getZ() + fd.offsetZ;
        fd.amount = amt;
        fd.isHeal = isHeal;
        fd.age = 0f;
        fd.maxAge = mm.hpCounter.duration.asFloat();
        fd.vy = 0.78f + rng.nextFloat() * 0.35f;
        floatingDamages.add(fd);
        while (floatingDamages.size() > 40) {
            floatingDamagePool.release(floatingDamages.remove(0));
        }
    }

    private void updateHpTracking(MinecraftClient mc, ModuleManager mm) {
        if (mc.world == null || mc.player == null) return;
        boolean firstPerson = mc.options.getPerspective().isFirstPerson();
        trackedAliveIds.clear();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity living) || !living.isAlive() || mm.freecam.isDummy(e)) continue;
            if (e == mc.player && firstPerson) continue;
            if (e.squaredDistanceTo(mc.player) > 1024.0) continue; // 32m max range
            int id = living.getId();
            trackedAliveIds.add(id);
            float hp = living.getHealth();
            Float prev = trackedHealth.put(id, hp);
            if (prev != null && Math.abs(hp - prev) > 0.08f) {
                float diff = prev - hp;
                boolean isHeal = diff < 0f;
                spawnFloatingDamage(living, Math.abs(diff), isHeal, mm);
            }
        }
        trackedHealth.keySet().removeIf(id -> !trackedAliveIds.contains(id));
    }

    private void renderHpCounter(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float dt) {
        if (floatingDamages.isEmpty()) return;
        float scaleMod = mm.hpCounter.scale.asFloat();
        boolean signs = mm.hpCounter.showPlusMinus.isEnabled();
        boolean throughWalls = mm.hpCounter.throughWalls.isEnabled();
        int customDmgCol = mm.hpCounter.damageColor.getValue();
        int customHealCol = mm.hpCounter.healColor.getValue();
        String palName = mm.hpCounter.palette.getValue();

        Iterator<FloatingDamage> it = floatingDamages.iterator();
        while (it.hasNext()) {
            FloatingDamage fd = it.next();
            fd.age += dt;
            if (fd.age >= fd.maxAge) {
                it.remove();
                floatingDamagePool.release(fd);
                continue;
            }
            fd.riseY += fd.vy * dt;
            fd.vy = Math.max(0.1f, fd.vy - 0.9f * dt);

            double curX, curY, curZ;
            if (fd.target != null && fd.target.isAlive() && !fd.target.isRemoved()) {
                curX = fd.target.getX() + fd.offsetX;
                curY = fd.target.getY() + fd.baseOffsetY + fd.riseY;
                curZ = fd.target.getZ() + fd.offsetZ;
                fd.lastX = curX;
                fd.lastY = curY;
                fd.lastZ = curZ;
            } else {
                fd.target = null;
                fd.lastY += fd.vy * dt;
                curX = fd.lastX;
                curY = fd.lastY;
                curZ = fd.lastZ;
            }

            if (!throughWalls && !canSeePos(mc, curX, curY, curZ)) {
                continue;
            }

            if (wts.project(curX, curY, curZ, ptScratch)) {
                float sx = ptScratch[0];
                float sy = ptScratch[1];
                float life = fd.age / fd.maxAge;
                float pop = Math.min(1f, fd.age * 8f);
                float alpha = (1f - (life * life)) * pop;
                int a255 = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
                if (a255 <= 4) continue;

                String text;
                int color;
                if (fd.isHeal) {
                    text = (signs ? "+" : "") + String.format(java.util.Locale.ROOT, "%.1f", fd.amount);
                    color = palette.resolvePalette(palName, customHealCol, globalTime, 1.0f);
                } else {
                    text = (signs ? "-" : "") + String.format(java.util.Locale.ROOT, "%.1f", fd.amount);
                    color = palette.resolvePalette(palName, customDmgCol, globalTime, 1.0f);
                }

                float fontSize = Math.max(7.5f, Math.round(10.5f * scaleMod * 2f) * 0.5f);
                float tw = Render2D.measureTextBold(vg, text, fontSize) + 8f;
                float th = fontSize + 4f;

                Render2D.drawShadow(vg, sx - tw * 0.5f, sy - th * 0.5f, tw, th, 4f, 6f, AetherPalette.withAlpha(0x000000, Math.round(a255 * 0.45f)));
                Render2D.drawRoundedRect(vg, sx - tw * 0.5f, sy - th * 0.5f, tw, th, 4f, AetherPalette.withAlpha(palette.surfaceContainerHigh, Math.round(a255 * 0.85f)));
                Render2D.drawRoundedOutline(vg, sx - tw * 0.5f, sy - th * 0.5f, tw, th, 4f, 1f, AetherPalette.withAlpha(color, Math.round(a255 * 0.75f)));

                Render2D.drawTextBold(vg, text, sx, sy, fontSize, AetherPalette.withAlpha(color, a255),
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }

    private void renderSkyTint(ModuleManager mm, long vg, AetherPalette palette, float screenW, float screenH) {
        float a = mm.timeChanger.tintOpacity.asFloat();
        int top = AetherPalette.withAlpha(mm.timeChanger.topColor.getValue(), Math.round(a * 255f));
        int bot = AetherPalette.withAlpha(mm.timeChanger.bottomColor.getValue(), Math.round(a * 255f));
        Render2D.drawRoundedGradient(vg, 0f, 0f, screenW, screenH, 0f, top, bot, true);
    }

    private void renderColorFilter(ModuleManager mm, long vg, float screenW, float screenH) {
        float a = mm.colorFilter.intensity.asFloat();
        int col = AetherPalette.withAlpha(mm.colorFilter.filterArgb(), Math.round(a * 110f));
        Render2D.drawRoundedRect(vg, 0f, 0f, screenW, screenH, 0f, col);

        float contrast = mm.colorFilter.contrastOverlay.asFloat();
        if (contrast > 0.01f) {
            int shadowA = Math.min(115, Math.round(contrast * 185f));
            Render2D.drawRoundedGradient(vg, 0f, screenH * 0.72f, screenW, screenH * 0.28f, 0f,
                    0x00000000, AetherPalette.withAlpha(0xFF000000, shadowA), true);
        }
        float vig = mm.colorFilter.vignetteStrength.asFloat();
        if (vig > 0.01f) {
            drawEdgeVignette(vg, screenW, screenH, AetherPalette.withAlpha(0xFF06070B, Math.min(200, Math.round(vig * 210f))));
        }
    }

    private void renderMotionBlur(MinecraftClient mc, ModuleManager mm, NanoVgEngine engine, float screenW, float screenH, float dt) {
        if (mc.player == null) return;
        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();
        Vec3d cam = wts.getCamPos();
        if (Float.isNaN(prevYaw)) {
            prevYaw = yaw;
            prevPitch = pitch;
            prevCamX = cam.x;
            prevCamY = cam.y;
            prevCamZ = cam.z;
            return;
        }
        float dYaw = wrapDeg(yaw - prevYaw);
        float dPitch = pitch - prevPitch;
        double camDx = cam.x - prevCamX;
        double camDy = cam.y - prevCamY;
        double camDz = cam.z - prevCamZ;
        prevYaw = yaw;
        prevPitch = pitch;
        prevCamX = cam.x;
        prevCamY = cam.y;
        prevCamZ = cam.z;

        float sens = mm.motionBlur.sensitivity.asFloat();
        float transSpeed = (float) Math.hypot(camDx, Math.hypot(camDy, camDz)) * 20f * sens;
        float angMag = (float) Math.hypot(dYaw, dPitch) * sens;
        if (mm.motionBlur.onlyMoving.isEnabled() && transSpeed < 0.08f) {
            angMag = 0f;
        }
        String mode = mm.motionBlur.blurMode.getValue();
        float modeMul = switch (mode) {
            case "Радиальный" -> 1.25f;
            case "Аккумуляционный", "Накопление" -> 1.12f;
            default -> 1.0f;
        };
        float strength = Math.min(0.85f, (angMag * 0.06f + transSpeed * 0.02f) * modeMul) * mm.motionBlur.strength.asFloat();
        float rawOffX = -dYaw * sens * 1.5f;
        float rawOffY = -dPitch * sens * 1.5f;

        if (Float.isNaN(mbSmoothOffX)) {
            mbSmoothOffX = rawOffX;
            mbSmoothOffY = rawOffY;
            mbSmoothStrength = strength;
        } else {
            float decay = ("Аккумуляционный".equals(mode) || "Накопление".equals(mode)) ? 6.5f : 14f;
            float k = Math.min(1f, dt * decay);
            mbSmoothOffX += (rawOffX - mbSmoothOffX) * k;
            mbSmoothOffY += (rawOffY - mbSmoothOffY) * k;
            mbSmoothStrength += (strength - mbSmoothStrength) * Math.min(1f, dt * (decay * 0.8f));
        }

        if (mbSmoothStrength <= 0.015f || engine == null || engine.blurImage() == 0) return;

        int taps = Math.max(1, Math.min(4, Math.round(mm.motionBlur.samples.asFloat() / 4f)));
        float baseAlpha = Math.min(0.68f, mbSmoothStrength * 1.15f) / taps;
        for (int t = 1; t <= taps; t++) {
            float frac = (float) t / taps;
            Render2D.drawMotionBlurPass(engine, screenW, screenH, mbSmoothOffX * frac, mbSmoothOffY * frac, baseAlpha);
        }

        if (mm.motionBlur.chromaticAberration.isEnabled()) {
            float chrom = mm.motionBlur.chromaticIntensity.asFloat() * mbSmoothStrength;
            int fringeA = Math.min(48, Math.round(chrom * 32f));
            if (fringeA > 2) {
                long vg = engine.handle();
                Render2D.drawScreenEdgeGradient(vg, screenW, screenH, AetherPalette.withAlpha(0xFFFF3366, fringeA), true, true);
                Render2D.drawScreenEdgeGradient(vg, screenW, screenH, AetherPalette.withAlpha(0xFF38BDF8, fringeA), true, false);
            }
        }
    }

    private void renderCustomScoreboard(MinecraftClient mc, ModuleManager mm, NanoVgEngine engine, AetherPalette palette, float screenW, float screenH) {
        List<String[]> rows = mm.scoreboard.readRows(mc);
        String title = mm.scoreboard.readTitle(mc);
        if (rows.isEmpty() && (title == null || title.isEmpty())) return;

        String myName = mc.player != null ? mc.player.getName().getString() : null;
        if (mm.nameProtect.isEnabled() && mm.nameProtect.maskInScoreboard.isEnabled() && myName != null) {
            title = mm.nameProtect.filterText(title, myName);
            for (String[] r : rows) {
                if (r[0] != null) r[0] = mm.nameProtect.filterText(r[0], myName);
                if (r[1] != null) r[1] = mm.nameProtect.filterText(r[1], myName);
            }
        }

        long vg = engine.handle();
        boolean showScores = mm.scoreboard.redScores.isEnabled();
        String pos = mm.scoreboard.position.getValue();
        int accent = palette.resolvePalette(mm.scoreboard.palette.getValue(), mm.scoreboard.color.getValue(), globalTime, mm.scoreboard.colorSpeed.asFloat());
        float sc = Math.max(0.6f, Math.min(1.6f, mm.scoreboard.scale.asFloat()));
        float rowH = 16f;
        float titleH = (mm.scoreboard.showTitle.isEnabled() && title != null && !title.isEmpty()) ? 22f : 0f;
        float maxW = 72f;
        for (String[] r : rows) {
            float rw = Render2D.measureTextBold(vg, r[0], 9.4f) + 20f;
            if (showScores && r[1] != null && !r[1].isEmpty()) {
                rw += Render2D.measureTextBold(vg, r[1], 9.2f) + 12f;
            }
            maxW = Math.max(maxW, rw);
        }
        if (titleH > 0f) maxW = Math.max(maxW, Render2D.measureTextBold(vg, title, 10.0f) + 22f);
        float w = Math.min(240f, maxW + 6f);
        float h = titleH + rows.size() * rowH + 10f;
        float sw = w * sc;
        float sh = h * sc;

        float x;
        float y;
        if ("Левый".equals(pos)) {
            x = 10f + mm.scoreboard.offsetX.asFloat();
            y = (screenH - sh) * 0.5f + mm.scoreboard.offsetY.asFloat();
        } else if ("По центру".equals(pos)) {
            x = (screenW - sw) * 0.5f + mm.scoreboard.offsetX.asFloat();
            y = 48f + mm.scoreboard.offsetY.asFloat();
        } else { // "Правый"
            x = screenW - sw - 10f + mm.scoreboard.offsetX.asFloat();
            y = (screenH - sh) * 0.5f + mm.scoreboard.offsetY.asFloat();
        }
        x = Math.max(4f, Math.min(screenW - sw - 4f, x));
        y = Math.max(4f, Math.min(screenH - sh - 4f, y));

        float rad = mm.scoreboard.roundedCorners.isEnabled() ? mm.scoreboard.cornerRadius.asFloat() : 0f;

        NanoVG.nvgSave(vg);
        NanoVG.nvgTranslate(vg, x, y);
        NanoVG.nvgScale(vg, sc, sc);
        Render2D.drawLiquidGlassPanel(engine, 0f, 0f, w, h, rad, screenW, screenH, palette,
                mm.scoreboard.opacity.asFloat(), -999f, -999f, 0f, mm.scoreboard.blur.isEnabled());
        Render2D.drawRoundedRect(vg, 8f, 0f, w - 16f, 2f, 1f, accent);
        float cy = 8f;
        if (titleH > 0f) {
            Render2D.drawTextBold(vg, title, w * 0.5f, cy + 5f, 10.0f, accent,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            cy += titleH;
        }
        int rowTextCol = mm.scoreboard.textColor.getValue();
        for (String[] r : rows) {
            Render2D.drawTextBold(vg, r[0], 10f, cy + rowH * 0.5f, 9.4f, rowTextCol,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            if (showScores && r[1] != null && !r[1].isEmpty()) {
                Render2D.drawTextBold(vg, r[1], w - 10f, cy + rowH * 0.5f, 9.2f, 0xFFFF5F6D,
                        NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            }
            cy += rowH;
        }
        NanoVG.nvgRestore(vg);
    }

    private void renderCustomTabList(MinecraftClient mc, ModuleManager mm, NanoVgEngine engine, AetherPalette palette, float screenW, float screenH, float dt) {
        boolean held = mc.options != null && mc.options.playerListKey != null && mc.options.playerListKey.isPressed()
                && mc.currentScreen == null;
        float targetAnim = held ? 1f : 0f;
        tabOpenAnim += (targetAnim - tabOpenAnim) * Math.min(1f, dt * 16f);
        if (tabOpenAnim < 0.02f) {
            tabOpenAnim = 0f;
            return;
        }
        if (mc.getNetworkHandler() == null) return;
        var players = mc.getNetworkHandler().getPlayerList();
        if (players.isEmpty()) return;

        long vg = engine.handle();
        int accent = palette.resolvePalette(mm.tabList.palette.getValue(), mm.tabList.color.getValue(), globalTime, mm.tabList.colorSpeed.asFloat());
        int friendCol = mm.tabList.friendColor.getValue();
        int cols = Math.max(1, Math.min(6, (int) Math.round(mm.tabList.columns.getValue())));
        int maxShown = Math.min(players.size(), cols * 18);
        int rows = (maxShown + cols - 1) / cols;
        float cellW = 148f;
        float cellH = 22f;

        String headerText = null;
        String footerText = null;
        if (mm.tabList.showHeader.isEnabled()) {
            headerText = readTabHeaderFooter(mc, true);
            footerText = readTabHeaderFooter(mc, false);
        }
        float headerH = mm.tabList.showHeader.isEnabled() ? (headerText != null && !headerText.isEmpty() ? 34f : 22f) : 0f;
        float footerH = (footerText != null && !footerText.isEmpty()) ? 18f : 0f;

        float w = Math.min(screenW - 24f, cols * cellW + 16f);
        float actualCellW = (w - 16f) / cols;
        float h = headerH + rows * cellH + footerH + 16f;
        float x = (screenW - w) * 0.5f;
        float y = 16f - (1f - tabOpenAnim) * 14f;
        float rad = mm.tabList.cornerRadius.asFloat();

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, tabOpenAnim);
        Render2D.drawLiquidGlassPanel(engine, x, y, w, h, rad, screenW, screenH, palette,
                mm.tabList.opacity.asFloat(), -999f, -999f, 0f, mm.tabList.blur.isEnabled());
        Render2D.drawRoundedRect(vg, x + 16f, y, w - 32f, 2f, 1f, accent);

        if (headerH > 0f) {
            String srv = mc.getCurrentServerEntry() != null ? mc.getCurrentServerEntry().address : "Singleplayer";
            Render2D.drawTextBold(vg, srv + "  ·  " + players.size(),
                    x + w * 0.5f, y + 13f, 9.2f, accent, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            if (headerText != null && !headerText.isEmpty()) {
                Render2D.pushScissor(vg, x + 10f, y + 20f, w - 20f, 14f);
                Render2D.drawText(vg, headerText, x + w * 0.5f, y + 26f, 8.2f, palette.onSurfaceVariant,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);
            }
        }

        boolean showHeads = mm.tabList.showHeads.isEnabled();
        boolean hiFriends = mm.tabList.highlightFriends.isEnabled();
        boolean pingNum = mm.tabList.pingAsNumber.isEnabled();
        int i = 0;
        for (PlayerListEntry e : players) {
            if (i >= maxShown) break;
            int col = i % cols;
            int row = i / cols;
            float cx = x + 8f + col * actualCellW;
            float cy = y + 8f + headerH + row * cellH;
            String rawName = profileName(e);
            String name = rawName;
            String myName = mc.player != null ? mc.player.getName().getString() : null;
            if (mm.nameProtect.isEnabled() && mm.nameProtect.maskInTab.isEnabled() && myName != null && name.equalsIgnoreCase(myName)) {
                name = mm.nameProtect.mask(name);
            }
            boolean isFriend = hiFriends && FriendsManager.get() != null
                    && FriendsManager.get().isFriend(rawName);
            if (isFriend) {
                Render2D.drawRoundedRect(vg, cx + 2f, cy + 1f, actualCellW - 4f, cellH - 2f, 5f,
                        AetherPalette.withAlpha(friendCol, 42));
            }
            float textOffset = 8f;
            if (showHeads) {
                engine.textures().drawPlayerHead(engine, mc, e, cx + 5f, cy + 4f, 14f, 3.5f, palette, rawName);
                textOffset = 23f;
            }
            float pingReserved = mm.tabList.showPing.isEnabled() ? (pingNum ? 38f : 26f) : 8f;
            Render2D.pushScissor(vg, cx + textOffset - 1f, cy, Math.max(12f, actualCellW - textOffset - pingReserved), cellH);
            Render2D.drawTextBold(vg, name, cx + textOffset, cy + cellH * 0.5f, 9.4f,
                    isFriend ? friendCol : palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            if (mm.tabList.showPing.isEnabled()) {
                int ping = e.getLatency();
                int pingCol = ping > 140 ? 0xFFFFB4AB : (ping > 60 ? palette.tertiary : palette.primary);
                if (pingNum) {
                    Render2D.drawTextBold(vg, ping + "ms", cx + actualCellW - 6f, cy + cellH * 0.5f, 8.6f, pingCol,
                            NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                } else {
                    int bars = ping <= 0 ? 4 : (ping < 70 ? 4 : (ping < 140 ? 3 : (ping < 250 ? 2 : 1)));
                    for (int b = 0; b < 4; b++) {
                        float bh = 3.5f + b * 2.0f;
                        int bCol = b < bars ? pingCol : AetherPalette.withAlpha(palette.onSurfaceVariant, 70);
                        Render2D.drawRoundedRect(vg, cx + actualCellW - 20f + b * 3.5f, cy + 15f - bh, 2.2f, bh, 0.8f, bCol);
                    }
                }
            }
            i++;
        }

        if (footerH > 0f) {
            Render2D.pushScissor(vg, x + 10f, y + h - footerH - 4f, w - 20f, footerH);
            Render2D.drawText(vg, footerText, x + w * 0.5f, y + h - footerH * 0.5f - 4f, 8.2f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
        }
        NanoVG.nvgRestore(vg);
    }

    private static String readTabHeaderFooter(MinecraftClient mc, boolean header) {
        try {
            if (mc.inGameHud == null || mc.inGameHud.getPlayerListHud() == null) return null;
            Object tabHud = mc.inGameHud.getPlayerListHud();
            if (!tabHeaderFooterResolved) {
                tabHeaderFooterResolved = true;
                for (Field f : tabHud.getClass().getDeclaredFields()) {
                    if (!Text.class.isAssignableFrom(f.getType())) continue;
                    String fn = f.getName();
                    f.setAccessible(true);
                    if (fn.equals("field_2153") || fn.equals("header")) {
                        cachedTabHeaderField = f;
                    } else if (fn.equals("field_2154") || fn.equals("footer")) {
                        cachedTabFooterField = f;
                    }
                }
            }
            Field target = header ? cachedTabHeaderField : cachedTabFooterField;
            if (target == null) return null;
            Object val = target.get(tabHud);
            if (val instanceof Text t) {
                String raw = t.getString().replace('\n', ' ').trim();
                return raw.isEmpty() ? null : raw;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String profileName(PlayerListEntry entry) {
        try {
            Object profile = entry.getProfile();
            if (profile == null) return "?";
            // MC 1.21.11 (Authlib 7) GameProfile is a record with name()
            for (Method m : profile.getClass().getMethods()) {
                if ((m.getName().equals("name") || m.getName().equals("getName"))
                        && m.getParameterCount() == 0 && m.getReturnType() == String.class) {
                    Object name = m.invoke(profile);
                    if (name instanceof String s && !s.isEmpty()) return s;
                }
            }
        } catch (Throwable ignored) {
        }
        return "?";
    }

    private static void drawShapeOutline(long vg, String shape, float x, float y, float w, float h, float thickness, int argb) {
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

    private static float wrapDeg(float deg) {
        float d = deg % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    private static float wrapRad(float rad) {
        float pi = (float) Math.PI;
        float twoPi = pi * 2f;
        float r = rad % twoPi;
        if (r > pi) r -= twoPi;
        if (r < -pi) r += twoPi;
        return r;
    }

    private static float readBreakProgress(MinecraftClient mc) {
        try {
            Object im = mc.interactionManager;
            if (im == null) return 0f;
            if (!breakProgressResolved) {
                breakProgressResolved = true;
                for (Field f : im.getClass().getDeclaredFields()) {
                    if (f.getType() != float.class) continue;
                    String fn = f.getName();
                    if (fn.equals("field_3715") || fn.equals("currentBreakingProgress")) {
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

    private static void drawEdgeVignette(long vg, float w, float h, int edgeArgb) {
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

    private static void drawFilledArrow(long vg, float sz, int argb) {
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

    private void renderChinaHat(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.player == null) return;
        boolean isFirstPerson = mc.options.getPerspective().isFirstPerson();
        if (isFirstPerson && !mm.chinaHat.firstPerson.isEnabled()) return;

        Vec3d lerped = mc.player.getLerpedPos(tickDelta);
        double px = lerped.x;
        double py = lerped.y;
        double pz = lerped.z;
        double eyeH = mc.player.getEyeHeight(mc.player.getPose());

        float radius = mm.chinaHat.radius.asFloat();
        float height = mm.chinaHat.height.asFloat();
        float offY = mm.chinaHat.offsetY.asFloat();
        float rSpeed = mm.chinaHat.rainbowSpeed.asFloat();
        int baseColor = mm.chinaHat.rainbow.isEnabled()
                ? AetherPalette.rainbow(globalTime * rSpeed)
                : mm.chinaHat.color.getValue();
        int tipColor = mm.chinaHat.colorTip.getValue();

        double bob = mm.chinaHat.bobbing.isEnabled() ? Math.sin(globalTime * 8.0) * mm.chinaHat.bobHeight.asFloat() : 0.0;
        double spinAngle = globalTime * mm.chinaHat.spinSpeed.asFloat() * 2.0;

        int segments = Math.max(12, Math.min(64, (int) mm.chinaHat.segments.asFloat()));
        String style = mm.chinaHat.style.getValue();
        int layersCount = mm.chinaHat.layers.isEnabled()
                ? Math.max(1, Math.min(4, mm.chinaHat.layerCount.getValue().intValue()))
                : 1;
        if ("Многоярусный".equals(style)) {
            layersCount = Math.max(3, layersCount);
        }

        for (int layer = 0; layer < layersCount; layer++) {
            float lRadius = layer > 0 ? radius * (1.0f - layer * 0.20f) : radius;
            float lHeight = layer > 0 ? height * (1.0f - layer * 0.14f) : height;
            double baseY = py + eyeH + 0.38 + offY + bob + (layer * 0.09);
            double tipY = baseY + lHeight;

            if ("Шляпа ведьмы".equals(style)) {
                lHeight *= 1.6f;
                tipY = baseY + lHeight;
            } else if ("Зонтик".equals(style)) {
                lRadius *= 1.22f;
                lHeight *= 0.65f;
                tipY = baseY + lHeight;
            }

            if ("Нимб / Ореол".equals(style)) {
                double haloY = baseY + 0.15;
                float[] hScrX = hatBaseScrX;
                float[] hScrY = hatBaseScrY;
                boolean[] hVis = hatBaseVis;
                Arrays.fill(hVis, 0, segments + 1, false);
                for (int i = 0; i <= segments; i++) {
                    double angle = spinAngle + (2.0 * Math.PI * (i % segments)) / segments;
                    double bx = px + Math.cos(angle) * (radius * 0.65);
                    double bz = pz + Math.sin(angle) * (radius * 0.65);
                    if (wts.project(bx, haloY, bz, ptScratch)) {
                        hScrX[i] = ptScratch[0];
                        hScrY[i] = ptScratch[1];
                        hVis[i] = true;
                    }
                }
                for (int i = 0; i < segments; i++) {
                    if (hVis[i] && hVis[i + 1]) {
                        int c = AetherPalette.lerpArgb(baseColor, tipColor, (float) i / segments);
                        if (mm.chinaHat.glow.isEnabled()) Render2D.drawLine(vg, hScrX[i], hScrY[i], hScrX[i + 1], hScrY[i + 1], 5.0f, AetherPalette.withAlpha(c, 70));
                        Render2D.drawLine(vg, hScrX[i], hScrY[i], hScrX[i + 1], hScrY[i + 1], 2.2f, AetherPalette.withAlpha(c, 240));
                    }
                }
                continue;
            }

            if (!wts.project(px, tipY, pz, ptScratch)) continue;
            float tipScrX = ptScratch[0];
            float tipScrY = ptScratch[1];

            float[] baseScrX = hatBaseScrX;
            float[] baseScrY = hatBaseScrY;
            float[] baseDepth = hatBaseDepth;
            boolean[] baseVis = hatBaseVis;
            Arrays.fill(baseVis, 0, segments + 1, false);

            for (int i = 0; i <= segments; i++) {
                double angle = spinAngle + (2.0 * Math.PI * (i % segments)) / segments;
                double rSeg = "Зонтик".equals(style) ? lRadius * (i % 2 == 0 ? 1.0f : 0.90f) : lRadius;
                double bx = px + Math.cos(angle) * rSeg;
                double bz = pz + Math.sin(angle) * rSeg;
                if (wts.project(bx, baseY, bz, ptScratch2)) {
                    baseScrX[i] = ptScratch2[0];
                    baseScrY[i] = ptScratch2[1];
                    baseDepth[i] = ptScratch2[2];
                    baseVis[i] = true;
                } else {
                    baseVis[i] = false;
                }
            }

            // Painter's algorithm: depth-sort triangles back-to-front by view Z
            int drawCount = 0;
            for (int i = 0; i < segments; i++) {
                if (baseVis[i] && baseVis[i + 1]) {
                    hatOrderScratch[drawCount++] = i;
                }
            }
            for (int a = 1; a < drawCount; a++) {
                int key = hatOrderScratch[a];
                float keyZ = (baseDepth[key] + baseDepth[key + 1]) * 0.5f;
                int b = a - 1;
                while (b >= 0 && ((baseDepth[hatOrderScratch[b]] + baseDepth[hatOrderScratch[b] + 1]) * 0.5f) < keyZ) {
                    hatOrderScratch[b + 1] = hatOrderScratch[b];
                    b--;
                }
                hatOrderScratch[b + 1] = key;
            }

            int fillA = layer > 0 ? 0x62 : 0x52;
            for (int k = 0; k < drawCount; k++) {
                int i = hatOrderScratch[k];
                float frac = (float) i / segments;
                int segCol = AetherPalette.lerpArgb(baseColor, tipColor, 0.35f + 0.35f * (float) Math.sin(frac * Math.PI * 2.0));
                int triFill = AetherPalette.withAlpha(segCol, fillA);
                Render2D.drawFilledPoly3(vg, tipScrX, tipScrY, baseScrX[i], baseScrY[i],
                        baseScrX[i + 1], baseScrY[i + 1], triFill, 0, 0f);
                if ("Зонтик".equals(style) && i % 4 == 0) {
                    Render2D.drawLine(vg, tipScrX, tipScrY, baseScrX[i], baseScrY[i], 1.1f, AetherPalette.withAlpha(tipColor, 185));
                }
            }

            int rimColor = AetherPalette.withAlpha(baseColor, 235);
            if (mm.chinaHat.glow.isEnabled()) {
                int glowCol = AetherPalette.withAlpha(tipColor, 80);
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    NVGColor cGlow = NanoVgEngine.argbToNvg(glowCol, NVGColor.malloc(stack));
                    NanoVG.nvgBeginPath(vg);
                    boolean started = false;
                    for (int i = 0; i <= segments; i++) {
                        if (!baseVis[i]) { started = false; continue; }
                        if (!started) { NanoVG.nvgMoveTo(vg, baseScrX[i], baseScrY[i]); started = true; }
                        else { NanoVG.nvgLineTo(vg, baseScrX[i], baseScrY[i]); }
                    }
                    NanoVG.nvgStrokeWidth(vg, 5.0f);
                    NanoVG.nvgStrokeColor(vg, cGlow);
                    NanoVG.nvgStroke(vg);
                }
            }

            try (MemoryStack stack = MemoryStack.stackPush()) {
                NVGColor cRim = NanoVgEngine.argbToNvg(rimColor, NVGColor.malloc(stack));
                NanoVG.nvgBeginPath(vg);
                boolean started = false;
                for (int i = 0; i <= segments; i++) {
                    if (!baseVis[i]) { started = false; continue; }
                    if (!started) { NanoVG.nvgMoveTo(vg, baseScrX[i], baseScrY[i]); started = true; }
                    else { NanoVG.nvgLineTo(vg, baseScrX[i], baseScrY[i]); }
                }
                NanoVG.nvgStrokeWidth(vg, layer > 0 ? 1.4f : 2.1f);
                NanoVG.nvgStrokeColor(vg, cRim);
                NanoVG.nvgStroke(vg);
            }
        }
    }

    private void renderPearlPredict(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.world == null || mc.player == null) return;

        List<Vec3d[]> pathsToDraw = new ArrayList<>();
        List<double[]> impacts = new ArrayList<>();

        if (mm.pearlPredict.otherPlayers.isEnabled()) {
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity pearl) {
                    simulatePearl(mc, pearl.getLerpedPos(tickDelta), pearl.getVelocity(), pathsToDraw, impacts);
                }
            }
        }

        if (mm.pearlPredict.predictInHand.isEnabled()) {
            boolean holding = mc.player.getMainHandStack().isOf(Items.ENDER_PEARL) || mc.player.getOffHandStack().isOf(Items.ENDER_PEARL);
            if (holding) {
                Vec3d eye = mc.player.getEyePos();
                Vec3d rot = mc.player.getRotationVector();
                Vec3d vel = rot.multiply(1.5);
                simulatePearl(mc, eye, vel, pathsToDraw, impacts);
            }
        }

        if (pathsToDraw.isEmpty()) return;

        int lineColor = mm.pearlPredict.color.getValue();
        float lineW = mm.pearlPredict.lineWidth.asFloat();
        boolean hasGlow = mm.pearlPredict.glow.isEnabled();
        boolean hasGradient = mm.pearlPredict.gradient.isEnabled();

        for (int pIdx = 0; pIdx < pathsToDraw.size(); pIdx++) {
            Vec3d[] path = pathsToDraw.get(pIdx);
            if (mm.pearlPredict.trajectory.isEnabled() && path.length > 1) {
                if (hasGlow) {
                    try (MemoryStack stack = MemoryStack.stackPush()) {
                        int glowCol = AetherPalette.withAlpha(lineColor, 45);
                        NVGColor cGlow = NanoVgEngine.argbToNvg(glowCol, NVGColor.malloc(stack));
                        NanoVG.nvgBeginPath(vg);
                        boolean started = false;
                        for (Vec3d pt : path) {
                            if (wts.project(pt.x, pt.y, pt.z, ptScratch)) {
                                if (!started) { NanoVG.nvgMoveTo(vg, ptScratch[0], ptScratch[1]); started = true; }
                                else { NanoVG.nvgLineTo(vg, ptScratch[0], ptScratch[1]); }
                            } else { started = false; }
                        }
                        NanoVG.nvgStrokeWidth(vg, lineW + 4.0f);
                        NanoVG.nvgStrokeColor(vg, cGlow);
                        NanoVG.nvgStroke(vg);
                    }
                }

                if (hasGradient) {
                    for (int s = 0; s < path.length - 1; s++) {
                        float progress = (float) s / (float) (path.length - 1);
                        int segCol = AetherPalette.lerpArgb(lineColor, 0xFFFFFFFF, progress * 0.7f);
                        if (wts.project(path[s].x, path[s].y, path[s].z, ptScratch)
                                && wts.project(path[s + 1].x, path[s + 1].y, path[s + 1].z, ptScratch2)) {
                            try (MemoryStack stack = MemoryStack.stackPush()) {
                                NVGColor cSeg = NanoVgEngine.argbToNvg(segCol, NVGColor.malloc(stack));
                                NanoVG.nvgBeginPath(vg);
                                NanoVG.nvgMoveTo(vg, ptScratch[0], ptScratch[1]);
                                NanoVG.nvgLineTo(vg, ptScratch2[0], ptScratch2[1]);
                                NanoVG.nvgStrokeWidth(vg, lineW);
                                NanoVG.nvgStrokeColor(vg, cSeg);
                                NanoVG.nvgStroke(vg);
                            }
                        }
                    }
                } else {
                    try (MemoryStack stack = MemoryStack.stackPush()) {
                        NVGColor cLine = NanoVgEngine.argbToNvg(lineColor, NVGColor.malloc(stack));
                        NanoVG.nvgBeginPath(vg);
                        boolean started = false;
                        for (Vec3d pt : path) {
                            if (wts.project(pt.x, pt.y, pt.z, ptScratch)) {
                                if (!started) { NanoVG.nvgMoveTo(vg, ptScratch[0], ptScratch[1]); started = true; }
                                else { NanoVG.nvgLineTo(vg, ptScratch[0], ptScratch[1]); }
                            } else { started = false; }
                        }
                        NanoVG.nvgStrokeWidth(vg, lineW);
                        NanoVG.nvgStrokeColor(vg, cLine);
                        NanoVG.nvgStroke(vg);
                    }
                }
            }

            if (pIdx < impacts.size()) {
                double[] imp = impacts.get(pIdx);
                double ix = imp[0], iy = imp[1], iz = imp[2];
                double seconds = imp[3];

                if (mm.pearlPredict.landingRing.isEnabled()) {
                    int ringSegs = 24;
                    float ringR = mm.pearlPredict.ringSize.asFloat();
                    try (MemoryStack stack = MemoryStack.stackPush()) {
                        NVGColor cRing = NanoVgEngine.argbToNvg(lineColor, NVGColor.malloc(stack));
                        NanoVG.nvgBeginPath(vg);
                        boolean rStarted = false;
                        for (int s = 0; s <= ringSegs; s++) {
                            double a = (2.0 * Math.PI * (s % ringSegs)) / ringSegs;
                            double rx = ix + Math.cos(a) * ringR;
                            double rz = iz + Math.sin(a) * ringR;
                            if (wts.project(rx, iy + 0.05, rz, ptScratch2)) {
                                if (!rStarted) { NanoVG.nvgMoveTo(vg, ptScratch2[0], ptScratch2[1]); rStarted = true; }
                                else { NanoVG.nvgLineTo(vg, ptScratch2[0], ptScratch2[1]); }
                            } else { rStarted = false; }
                        }
                        NanoVG.nvgStrokeWidth(vg, 2.2f);
                        NanoVG.nvgStrokeColor(vg, cRing);
                        NanoVG.nvgStroke(vg);
                    }
                }

                if (mm.pearlPredict.impactBox.isEnabled()) {
                    Box impBox = new Box(ix - 0.2, iy, iz - 0.2, ix + 0.2, iy + 0.4, iz + 0.2);
                    if (wts.projectBox(impBox, boxRect, ptScratch)) {
                        Render2D.drawRoundedRect(vg, boxRect[0], boxRect[1], boxRect[2] - boxRect[0], boxRect[3] - boxRect[1], 2f, AetherPalette.withAlpha(lineColor, 40));
                        Render2D.drawRoundedOutline(vg, boxRect[0], boxRect[1], boxRect[2] - boxRect[0], boxRect[3] - boxRect[1], 2f, 1.2f, lineColor);
                    }
                }

                if (mm.pearlPredict.showTimer.isEnabled() && wts.project(ix, iy + 0.35, iz, ptScratch)) {
                    String timeText = String.format(java.util.Locale.ROOT, "%.1fs", seconds);
                    float tx = ptScratch[0];
                    float ty = ptScratch[1];
                    float badgeW = 34f;
                    float badgeH = 16f;
                    Render2D.drawRoundedRect(vg, tx - badgeW * 0.5f, ty - badgeH * 0.5f, badgeW, badgeH, 4f, 0xCC0F172A);
                    Render2D.drawRoundedOutline(vg, tx - badgeW * 0.5f, ty - badgeH * 0.5f, badgeW, badgeH, 4f, 1f, lineColor);
                    Render2D.drawTextBold(vg, timeText, tx, ty + 0.5f, 9.0f, 0xFFFFFFFF,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }
        }
    }

    private void simulatePearl(MinecraftClient mc, Vec3d startPos, Vec3d startVel, List<Vec3d[]> pathsOut, List<double[]> impactsOut) {
        Vec3d pos = startPos;
        Vec3d vel = startVel;
        List<Vec3d> pts = new ArrayList<>();
        pts.add(pos);

        double hitX = pos.x, hitY = pos.y, hitZ = pos.z;
        int hitTick = 0;

        for (int step = 0; step < 160; step++) {
            Vec3d nextPos = pos.add(vel);
            RaycastContext ctx = new RaycastContext(
                    pos, nextPos,
                    RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE,
                    mc.player
            );
            BlockHitResult bhr = mc.world.raycast(ctx);
            if (bhr != null && bhr.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
                pts.add(bhr.getPos());
                hitX = bhr.getPos().x;
                hitY = bhr.getPos().y;
                hitZ = bhr.getPos().z;
                hitTick = step + 1;
                break;
            }

            pts.add(nextPos);
            pos = nextPos;
            vel = vel.multiply(0.99).subtract(0, 0.03, 0);

            if (pos.y < -64.0) {
                hitX = pos.x;
                hitY = pos.y;
                hitZ = pos.z;
                hitTick = step + 1;
                break;
            }
        }

        pathsOut.add(pts.toArray(new Vec3d[0]));
        impactsOut.add(new double[]{hitX, hitY, hitZ, hitTick / 20.0});
    }

    private void renderWaypoints(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette) {
        if (mc.player == null || mc.world == null) return;
        String curDim = mc.world.getRegistryKey().getValue().toString();
        String curWorld = dev.aetherclient.client.module.impl.WaypointsModule.resolveCurrentWorldKey(mc);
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
                    && wts.projectClippedSegment(wx, wy, wz, wx, wy + 52.0, wz, segScratch)) {
                Render2D.drawTaperedLine(vg, segScratch[0], segScratch[1], segScratch[2], segScratch[3],
                        3.2f * sc, 0.7f * sc, AetherPalette.withAlpha(col, 140), AetherPalette.withAlpha(col, 0));
            }

            if (wts.project(wx, wy + 1.2, wz, ptScratch)) {
                float sx = ptScratch[0];
                float sy = ptScratch[1];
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

    private void renderCustomHotbar(MinecraftClient mc, ModuleManager mm, NanoVgEngine engine, AetherPalette palette, float screenW, float screenH, float dt) {
        if (mc.player == null) return;
        long vg = engine.handle();
        int sel = mc.player.getInventory().getSelectedSlot();
        if (mm.customHotbar.smoothSlide.isEnabled()) {
            hotbarSlideSlot += (sel - hotbarSlideSlot) * Math.min(1f, dt * mm.customHotbar.slideSpeed.asFloat());
        } else {
            hotbarSlideSlot = sel;
        }

        float slotW = 34f;
        float slotH = 34f;
        float pad = 5f;
        float w = 9 * slotW + pad * 2f;
        float h = slotH + pad * 2f;
        float x = (screenW - w) * 0.5f;
        float y = screenH - h - 8f;
        float r = mm.customHotbar.cornerRadius.asFloat();
        int accent = mm.customHotbar.accentColor.getValue();
        String style = mm.customHotbar.style.getValue();
        float opacity = mm.customHotbar.opacity.asFloat();

        if ("Минимал".equals(style)) {
            Render2D.drawRoundedRect(vg, x, y, w, h, r, AetherPalette.withAlpha(palette.surfaceContainer, Math.round(opacity * 235f)));
            Render2D.drawRoundedOutline(vg, x + 0.5f, y + 0.5f, w - 1f, h - 1f, Math.max(0f, r - 0.5f), 0.85f, palette.outline);
        } else {
            Render2D.drawHudGlass(engine, x, y, w, h, r, screenW, screenH, palette, opacity);
            if ("Неон".equals(style)) {
                Render2D.drawGlowBox(vg, x, y, w, h, r, 1.3f, AetherPalette.withAlpha(accent, 195));
            }
        }

        float selX = x + pad + hotbarSlideSlot * slotW;
        float selY = y + pad;
        float innerR = Math.max(3f, r - 3f);
        Render2D.drawRoundedRect(vg, selX + 1.5f, selY + 1.5f, slotW - 3f, slotH - 3f, innerR,
                AetherPalette.withAlpha(accent, "Минимал".equals(style) ? 45 : 70));
        Render2D.drawRoundedOutline(vg, selX + 1.5f, selY + 1.5f, slotW - 3f, slotH - 3f, innerR,
                1.3f, AetherPalette.withAlpha(accent, 225));

        for (int i = 0; i < 9; i++) {
            float sx = x + pad + i * slotW;
            ItemStack st = mc.player.getInventory().getStack(i);
            drawHotbarSlotContent(engine, mc, palette, st, sx, selY, slotW, slotH, i == sel,
                    mm.customHotbar.showSlotNumbers.isEnabled() ? String.valueOf(i + 1) : null, accent);
        }

        // Offhand slot on the left when holding an offhand item
        ItemStack off = mc.player.getOffHandStack();
        if (!off.isEmpty()) {
            float offX = x - h - 6f;
            if ("Минимал".equals(style)) {
                Render2D.drawRoundedRect(vg, offX, y, h, h, r, AetherPalette.withAlpha(palette.surfaceContainer, Math.round(opacity * 235f)));
                Render2D.drawRoundedOutline(vg, offX + 0.5f, y + 0.5f, h - 1f, h - 1f, Math.max(0f, r - 0.5f), 0.85f, palette.outline);
            } else {
                Render2D.drawHudGlass(engine, offX, y, h, h, r, screenW, screenH, palette, opacity);
            }
            drawHotbarSlotContent(engine, mc, palette, off, offX + pad, selY, slotW, slotH, false, "F", accent);
        }
    }

    private static void drawHotbarSlotContent(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette, ItemStack st,
            float sx, float sy, float slotW, float slotH, boolean selected, String badge, int accent
    ) {
        long vg = engine.handle();
        if (!st.isEmpty()) {
            float iconSz = 18f;
            float ix = sx + (slotW - iconSz) * 0.5f;
            float iy = sy + (slotH - iconSz) * 0.5f - (st.isDamageable() && st.getDamage() > 0 ? 1.5f : 0f);
            engine.textures().drawItemIcon(engine, mc, st, ix, iy, iconSz, palette);
            if (st.getCount() > 1) {
                Render2D.drawTextBold(vg, String.valueOf(st.getCount()), sx + slotW - 4.5f, sy + slotH - 4f, 7.6f,
                        palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_BOTTOM);
            }
            if (st.isDamageable() && st.getMaxDamage() > 0 && st.getDamage() > 0) {
                float dur = Math.max(0f, Math.min(1f, 1f - (float) st.getDamage() / st.getMaxDamage()));
                int dCol = dur > 0.5f ? 0xFF34D399 : (dur > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
                float bw = slotW - 10f;
                Render2D.drawRoundedRect(vg, sx + 5f, sy + slotH - 4.5f, bw, 2.0f, 1f, 0x88000000);
                Render2D.drawRoundedRect(vg, sx + 5f, sy + slotH - 4.5f, bw * dur, 2.0f, 1f, dCol);
            }
        }
        if (badge != null) {
            Render2D.drawText(vg, badge, sx + 4.5f, sy + 4.0f, 7.0f,
                    selected ? accent : AetherPalette.withAlpha(palette.onSurfaceVariant, 145),
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_TOP);
        }
    }

    private void renderTntTimer(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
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
            float progress = 0f; // 0 = just lit, 1 = boom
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
                drawHolographicGroundDisc(vg, pos.x, pos.y + 0.05, pos.z, blastR, 1.6f,
                        AetherPalette.withAlpha(timerCol, 190), false, 0);
            }

            if (wts.project(pos.x, pos.y + labelYOff, pos.z, ptScratch)) {
                float sx = ptScratch[0];
                float sy = ptScratch[1];
                String label = twoDec
                        ? String.format(Locale.ROOT, "%.2fs", remainingSec)
                        : String.format(Locale.ROOT, "%.1fs", remainingSec);
                float fontSize = 9.5f * sc;
                float arcPad = showArc ? 14f * sc : 0f;
                float tw = Render2D.measureTextBold(vg, label, fontSize) + 12f * sc + arcPad;
                float th = 17f * sc;
                float bx = sx - tw * 0.5f;
                float by = sy - th * 0.5f;

                Render2D.drawRoundedRect(vg, bx, by, tw, th, 5f * sc, AetherPalette.withAlpha(palette.surfaceContainerHigh, 220));
                Render2D.drawRoundedOutline(vg, bx, by, tw, th, 5f * sc, 1.0f, AetherPalette.withAlpha(timerCol, 200));
                if (showArc) {
                    float acx = bx + 9f * sc;
                    float acy = sy;
                    float ar = 4.6f * sc;
                    Render2D.drawRing(vg, acx, acy, ar, 1.4f, AetherPalette.withAlpha(palette.onSurfaceVariant, 70));
                    Render2D.drawArc(vg, acx, acy, ar, 1.6f, (float) (-Math.PI * 0.5),
                            (float) ((1f - progress) * Math.PI * 2.0), timerCol);
                }
                Render2D.drawTextBold(vg, label, bx + arcPad + (tw - arcPad) * 0.5f, sy, fontSize, timerCol,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }

    private void renderSaturationOverlay(MinecraftClient mc, ModuleManager mm, NanoVgEngine engine, AetherPalette palette, float screenW, float screenH) {
        if (mc.player == null || mc.player.isCreative() || mc.player.isSpectator()) return;
        HungerManager hm = mc.player.getHungerManager();
        if (hm == null) return;

        int food = hm.getFoodLevel();
        float sat = hm.getSaturationLevel();

        ItemStack held = mc.player.getMainHandStack();
        FoodComponent foodComp = held.get(DataComponentTypes.FOOD);
        if (foodComp == null) {
            held = mc.player.getOffHandStack();
            foodComp = held.get(DataComponentTypes.FOOD);
        }

        boolean showBar = mm.saturationOverlay.showSaturationBar.isEnabled();
        boolean showPreview = mm.saturationOverlay.showFoodPreview.isEnabled() && foodComp != null;
        boolean showNum = mm.saturationOverlay.showNumericBadge.isEnabled();
        if (!showBar && !showPreview && !showNum) return;

        long vg = engine.handle();
        float barW = 86f;
        float barH = 5.5f;
        float baseY = mm.customHotbar.isEnabled() ? (screenH - 64f) : (screenH - 52f);
        float baseX = screenW * 0.5f + 8f;
        int satCol = mm.saturationOverlay.color.getValue();

        float satRatio = Math.max(0f, Math.min(1f, sat / 20f));
        float foodRatio = Math.max(0f, Math.min(1f, food / 20f));

        if (showBar || showPreview) {
            Render2D.drawRoundedRect(vg, baseX, baseY, barW, barH, 2.75f, AetherPalette.withAlpha(palette.surfaceContainer, 195));
            Render2D.drawRoundedOutline(vg, baseX, baseY, barW, barH, 2.75f, 0.7f, palette.outline);

            // Base food fill (subtle)
            if (foodRatio > 0.01f) {
                Render2D.drawRoundedRect(vg, baseX + 0.5f, baseY + 0.5f, (barW - 1f) * foodRatio, barH - 1f, 2.2f,
                        AetherPalette.withAlpha(0xFF94A3B8, 70));
            }
            // Active saturation bar
            if (showBar && satRatio > 0.01f) {
                Render2D.drawRoundedRect(vg, baseX + 0.5f, baseY + 0.5f, (barW - 1f) * satRatio, barH - 1f, 2.2f,
                        AetherPalette.withAlpha(satCol, 225));
            }
            // Pulsing preview for held food
            if (showPreview && foodComp != null) {
                float pulse = 0.45f + 0.55f * (float) Math.sin(globalTime * mm.saturationOverlay.pulseSpeed.asFloat() * 3.0);
                float nextFood = Math.min(20f, food + foodComp.nutrition());
                float nextSat = Math.min(nextFood, sat + foodComp.saturation());
                float previewRatio = Math.max(satRatio, Math.min(1f, nextSat / 20f));
                if (previewRatio > satRatio + 0.005f) {
                    float px = baseX + 0.5f + (barW - 1f) * satRatio;
                    float pw = (barW - 1f) * (previewRatio - satRatio);
                    Render2D.drawRoundedRect(vg, px, baseY + 0.5f, pw, barH - 1f, 1.8f,
                            AetherPalette.withAlpha(0xFF34D399, Math.round(185f * pulse)));
                }
            }
        }

        if (showNum) {
            String txt = String.format(Locale.ROOT, "%.1f", sat);
            if (showPreview && foodComp != null) {
                txt += String.format(Locale.ROOT, " (+%d)", foodComp.nutrition());
            }
            Render2D.drawTextBold(vg, txt, baseX + barW, baseY - 4f, 7.6f, satCol,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_BOTTOM);
        }
    }

    private void renderHpFocus(MinecraftClient mc, ModuleManager mm, NanoVgEngine engine, AetherPalette palette, float screenW, float screenH) {
        if (mc.player == null) return;
        LivingEntity display = null;
        if (mm.hpFocus.showOnTarget.isEnabled() && mc.crosshairTarget instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le && le.isAlive()) {
            display = le;
        } else if (mm.hpFocus.showOwnLowHp.isEnabled() && mc.player.getHealth() <= mm.hpFocus.lowHpThreshold.asFloat()) {
            display = mc.player;
        }
        if (display == null) return;

        long vg = engine.handle();
        float miningBump = (mm.blockOverlay.isEnabled() && mm.blockOverlay.showBreak.isEnabled() && readBreakProgress(mc) > 0.01f) ? 18f : 0f;
        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f + mm.hpFocus.offsetY.asFloat() + miningBump;
        float maxHp = Math.max(1f, display.getMaxHealth());
        float hp = Math.max(0f, display.getHealth());
        float ratio = Math.min(1f, hp / maxHp);
        int hpCol = ratio > 0.55f ? 0xFF22C55E : (ratio > 0.25f ? 0xFFF59E0B : 0xFFEF4444);

        if ("Дуга".equals(mm.hpFocus.style.getValue())) {
            float rad = mm.hpFocus.offsetY.asFloat() + miningBump;
            Render2D.drawArc(vg, cx, screenH * 0.5f, rad, 2.5f, (float) (Math.PI * 0.2), (float) (Math.PI * 0.6 * ratio), hpCol);
            Render2D.drawTextBold(vg, String.format(Locale.ROOT, "%.1f", hp), cx, cy + 8f, 8.5f,
                    hpCol, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        } else {
            float pw = 88f;
            float ph = 18f;
            float px = cx - pw * 0.5f;
            Render2D.drawHudGlass(engine, px, cy, pw, ph, ph * 0.5f, screenW, screenH, palette, mm.hpFocus.opacity.asFloat());
            float barW = pw - 34f;
            Render2D.drawRoundedRect(vg, px + 7f, cy + ph * 0.5f - 2.5f, barW, 5f, 2.5f, 0x66000000);
            Render2D.drawRoundedRect(vg, px + 7f, cy + ph * 0.5f - 2.5f, barW * ratio, 5f, 2.5f, hpCol);
            Render2D.drawTextBold(vg, String.format(Locale.ROOT, "%.0f", hp), px + pw - 8f, cy + ph * 0.5f, 8.5f,
                    palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        }
    }
}
