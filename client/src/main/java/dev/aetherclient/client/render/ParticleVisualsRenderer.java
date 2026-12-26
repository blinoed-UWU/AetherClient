package dev.aetherclient.client.render;

import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Pooled zero-churn 3D particle, trail, ripple, kill-effect, and floating damage/heal renderer:
 * JumpCircles, TotemRings, Trails, Breadcrumbs, HitParticles, SprintParticles, AmbientParticles,
 * WorldParticles, KillEffects, and HpCounter.
 */
final class ParticleVisualsRenderer {
    static final class Pool<T> {
        private final ArrayDeque<T> free = new ArrayDeque<>();
        private final Supplier<T> factory;
        private final Consumer<T> reset;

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
        double x;
        double y;
        double z;
        float age;
        float maxAge;
        float maxRadius;
    }

    private static final class TrailPoint {
        double x;
        double y;
        double z;
        long timeMs;
    }

    private static final class BreadcrumbPoint {
        double x;
        double y;
        double z;
        long timeMs;
    }

    private static final class HitSpark {
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
        float age;
        float maxAge;
    }

    static final class AmbientParticle {
        double x;
        double y;
        double z;
        float vx;
        float vy;
        float vz;
        float size;
        float phase;
    }

    private static final class FloatingDamage {
        LivingEntity target;
        double offsetX;
        double offsetZ;
        double baseOffsetY;
        double riseY;
        double lastX;
        double lastY;
        double lastZ;
        float amount;
        boolean isHeal;
        float age;
        float maxAge;
        float vy;
    }

    private static final class WorldParticle {
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
        float size;
        float rot;
        float spinSpeed;
        float age;
        float maxAge;
        float wobblePhase;
    }

    private static final class ActiveKillEffect {
        double x;
        double y;
        double z;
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
        double x;
        double y;
        double z;
        float age;
        float maxAge;
        float maxRadius;
        int color;
    }

    private final VisualRenderer ctx;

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
    private final Pool<WorldParticle> worldParticlePool = new Pool<>(WorldParticle::new, p -> {
        p.x = p.y = p.z = 0;
        p.vx = p.vy = p.vz = 0;
        p.size = p.rot = p.spinSpeed = p.age = p.maxAge = p.wobblePhase = 0f;
    });

    private final List<JumpCircle> jumpCircles = new ArrayList<>();
    private final List<TotemRing> totemRings = new ArrayList<>();
    private final Deque<TrailPoint> trailPoints = new ArrayDeque<>();
    private final Deque<BreadcrumbPoint> breadcrumbPoints = new ArrayDeque<>();
    private final List<HitSpark> hitSparks = new ArrayList<>();
    private final List<HitSpark> sprintSparks = new ArrayList<>();
    private final List<AmbientParticle> ambientParticles = new ArrayList<>();
    private final List<FloatingDamage> floatingDamages = new ArrayList<>();
    private final List<WorldParticle> worldParticles = new ArrayList<>();
    private final List<ActiveKillEffect> activeKillEffects = new ArrayList<>();
    private final Set<Integer> deadEntitiesTriggered = new HashSet<>();
    private final Map<Integer, Float> trackedHealth = new HashMap<>();
    private final Set<Integer> trackedAliveIds = new HashSet<>();

    private boolean wasOnGround = true;
    private double prevYVelocity = 0.0;
    private double lastTrailX;
    private double lastTrailY;
    private double lastTrailZ;
    private boolean hasLastTrail = false;
    private double lastCrumbX;
    private double lastCrumbY;
    private double lastCrumbZ;
    private boolean hasLastCrumb = false;

    ParticleVisualsRenderer(VisualRenderer ctx) {
        this.ctx = ctx;
    }

    void reset() {
        for (JumpCircle c : jumpCircles) jumpCirclePool.release(c);
        for (TrailPoint t : trailPoints) trailPointPool.release(t);
        for (BreadcrumbPoint b : breadcrumbPoints) breadcrumbPool.release(b);
        for (HitSpark s : hitSparks) hitSparkPool.release(s);
        for (HitSpark s : sprintSparks) hitSparkPool.release(s);
        for (AmbientParticle p : ambientParticles) particlePool.release(p);
        for (FloatingDamage fd : floatingDamages) floatingDamagePool.release(fd);
        for (WorldParticle wp : worldParticles) worldParticlePool.release(wp);
        jumpCircles.clear();
        totemRings.clear();
        trailPoints.clear();
        breadcrumbPoints.clear();
        hitSparks.clear();
        sprintSparks.clear();
        ambientParticles.clear();
        floatingDamages.clear();
        worldParticles.clear();
        activeKillEffects.clear();
        deadEntitiesTriggered.clear();
        trackedHealth.clear();
        trackedAliveIds.clear();
        hasLastTrail = false;
        hasLastCrumb = false;
        wasOnGround = true;
        prevYVelocity = 0.0;
    }

    void triggerKillIfNew(LivingEntity target, ModuleManager mm, MinecraftClient mc) {
        if (deadEntitiesTriggered.add(target.getId())) {
            spawnKillEffect(target.getX(), target.getY(), target.getZ(), mm, mc);
        }
    }

    void spawnKillEffect(double x, double y, double z, ModuleManager mm, MinecraftClient mc) {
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
                    eff.boltX[i] = x + (ctx.rng.nextDouble() - 0.5) * 2.2 * eff.scale;
                    eff.boltZ[i] = z + (ctx.rng.nextDouble() - 0.5) * 2.2 * eff.scale;
                }
            }
        }
        activeKillEffects.add(eff);

        SoundEngine.get().playKillSound(mc, mm.killEffect.soundEffect.getValue(), 0.9f);

        if (mm.killEffect.screenShake.isEnabled()) {
            ctx.cameraShakeTimer = 1.0f;
            ctx.cameraShakeIntensity = 1.4f;
        }
    }

    void spawnHitSparks(LivingEntity target) {
        double cx = target.getX();
        double cy = target.getY() + target.getHeight() * 0.55;
        double cz = target.getZ();
        int sparkCount = 24;
        float baseSpeed = 2.0f;
        float life = 0.55f;
        ModuleManager mm = ctx.lastModuleManager;
        if (mm != null && mm.hitParticles != null) {
            sparkCount = (int) Math.round(mm.hitParticles.count.getValue());
            baseSpeed = mm.hitParticles.speed.asFloat() * 2.0f;
            life = mm.hitParticles.lifetime.asFloat();
        }
        for (int i = 0; i < sparkCount; i++) {
            double ang = ctx.rng.nextDouble() * Math.PI * 2.0;
            double spd = (0.7 + ctx.rng.nextDouble() * 1.3) * baseSpeed;
            double vy = 0.8 + ctx.rng.nextDouble() * 2.2;
            HitSpark s = hitSparkPool.acquire();
            s.x = cx;
            s.y = cy;
            s.z = cz;
            s.vx = Math.cos(ang) * spd;
            s.vy = vy;
            s.vz = Math.sin(ang) * spd;
            s.age = 0f;
            s.maxAge = life * (0.8f + ctx.rng.nextFloat() * 0.4f);
            hitSparks.add(s);
        }
        while (hitSparks.size() > 160) {
            hitSparkPool.release(hitSparks.remove(0));
        }
    }

    void renderAll(
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float screenW,
            float screenH,
            float tickDelta,
            float dt
    ) {
        boolean valid = ctx.wts.isValid();

        if (mm.jumpCircles.isEnabled() && valid) {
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
            if (!totemRings.isEmpty() && valid) {
                renderTotemRings(vg, dt);
            }
        } else if (!totemRings.isEmpty()) {
            totemRings.clear();
        }

        if (mm.trails.isEnabled() && valid) {
            renderTrails(mc, mm, vg, palette, tickDelta);
        } else if (!trailPoints.isEmpty()) {
            for (TrailPoint tp : trailPoints) trailPointPool.release(tp);
            trailPoints.clear();
            hasLastTrail = false;
        }

        if (mm.breadcrumbs.isEnabled() && valid) {
            renderBreadcrumbs(mc, mm, vg, palette, tickDelta);
        } else if (!breadcrumbPoints.isEmpty()) {
            for (BreadcrumbPoint b : breadcrumbPoints) breadcrumbPool.release(b);
            breadcrumbPoints.clear();
            hasLastCrumb = false;
        }

        if (mm.hitParticles.isEnabled() && valid) {
            renderHitSparks(mm, vg, palette, dt);
        } else if (!hitSparks.isEmpty()) {
            for (HitSpark hs : hitSparks) hitSparkPool.release(hs);
            hitSparks.clear();
        }

        if (mm.autoSprint.isEnabled() && mm.autoSprint.sprintParticles.isEnabled() && valid) {
            renderSprintParticles(mc, mm, vg, dt);
        } else if (!sprintSparks.isEmpty()) {
            for (HitSpark sp : sprintSparks) hitSparkPool.release(sp);
            sprintSparks.clear();
        }

        if (mm.particles.isEnabled() && valid) {
            renderAmbientParticles(mc, mm, vg, screenW, screenH, dt);
        } else if (!ambientParticles.isEmpty()) {
            for (AmbientParticle ap : ambientParticles) particlePool.release(ap);
            ambientParticles.clear();
        }

        if (ctx.activeTarget != null && (!ctx.activeTarget.isAlive() || ctx.activeTarget.getHealth() <= 0f)) {
            triggerKillIfNew(ctx.activeTarget, mm, mc);
        }
        if (!deadEntitiesTriggered.isEmpty()) {
            deadEntitiesTriggered.removeIf(id -> mc.world.getEntityById(id) == null);
        }

        if (mm.worldParticles.isEnabled() && valid) {
            renderWorldParticles(mc, mm, vg, palette, dt);
        } else if (!worldParticles.isEmpty()) {
            for (WorldParticle wp : worldParticles) worldParticlePool.release(wp);
            worldParticles.clear();
        }

        if (mm.killEffect.isEnabled() && valid) {
            renderKillEffects(mm, vg, dt);
        } else if (!activeKillEffects.isEmpty()) {
            activeKillEffects.clear();
        }

        if (mm.hpCounter.isEnabled() && valid) {
            renderHpCounter(mc, mm, vg, palette, dt);
        } else if (!floatingDamages.isEmpty()) {
            for (FloatingDamage fd : floatingDamages) floatingDamagePool.release(fd);
            floatingDamages.clear();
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
        int baseCol = palette.resolvePalette(palName, mm.jumpCircles.color.getValue(),
                mm.jumpCircles.secondaryColor.getValue(), ctx.globalTime, 1.0f);
        int secCol = palette.resolveSecondaryPalette(palName, mm.jumpCircles.color.getValue(),
                mm.jumpCircles.secondaryColor.getValue(), ctx.globalTime, 1.0f);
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
                float px = 0f;
                float py = 0f;
                for (int i = 0; i <= segs; i++) {
                    double a = spinOff * (ring % 2 == 0 ? 1.0 : -1.0) + i * Math.PI * 2.0 / segs;
                    float segR = r;
                    if ("Звезда / Всплеск".equals(style)) {
                        segR = r * (i % 2 == 0 ? 1.12f : 0.72f);
                    }
                    double wx = c.x + Math.cos(a) * segR;
                    double wz = c.z + Math.sin(a) * segR;
                    if (ctx.wts.project(wx, c.y, wz, ctx.ptScratch)) {
                        if (hasPrev) {
                            int col = AetherPalette.lerpArgb(baseCol, secCol, (float) i / segs);
                            if ("Стекло".equals(style)) {
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        th * (1f - p * 0.3f), AetherPalette.withAlpha(col, ringAlpha));
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        th * 2.0f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(ringAlpha * 0.20f)));
                            } else if ("Импульс".equals(style) || "Шоковая волна".equals(style)) {
                                float pulseTh = th * (1.2f + 1.1f * (float) Math.sin(p * Math.PI));
                                if (glow) {
                                    Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                            pulseTh * 2.4f, AetherPalette.withAlpha(col, Math.round(ringAlpha * 0.28f)));
                                }
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        pulseTh, AetherPalette.withAlpha(col, ringAlpha));
                            } else if ("Сетка".equals(style)) {
                                if (i % 2 == 0) {
                                    Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                            th, AetherPalette.withAlpha(col, ringAlpha));
                                }
                            } else if ("Шлейф рун".equals(style)) {
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        th * 0.9f, AetherPalette.withAlpha(col, ringAlpha));
                                if (i % 4 == 0) {
                                    Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                            2.2f, AetherPalette.withAlpha(secCol, ringAlpha));
                                }
                            } else {
                                if (glow) {
                                    Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                            th * 2.5f, AetherPalette.withAlpha(col, Math.round(ringAlpha * 0.34f)));
                                }
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        th * (1f - p * 0.32f), AetherPalette.withAlpha(col, ringAlpha));
                            }
                        }
                        px = ctx.ptScratch[0];
                        py = ctx.ptScratch[1];
                        hasPrev = true;
                    } else {
                        hasPrev = false;
                    }
                }
            }

            if ("Целестиал".equals(style)) {
                float rInner = baseR * 0.62f;
                int innerTicks = 8;
                for (int k = 0; k < innerTicks; k++) {
                    double la = spinOff + k * Math.PI * 2.0 / innerTicks;
                    if (ctx.wts.project(c.x + Math.cos(la) * rInner, c.y, c.z + Math.sin(la) * rInner, ctx.ptScratch)
                            && ctx.wts.project(c.x + Math.cos(la) * baseR, c.y, c.z + Math.sin(la) * baseR, ctx.ptScratch2)) {
                        Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                ctx.ptScratch2[0], ctx.ptScratch2[1],
                                Math.max(1f, th * 0.55f), AetherPalette.withAlpha(secCol, Math.round(alpha * 0.55f)));
                    }
                }
            }

            if (mm.jumpCircles.burstParticles.isEnabled()) {
                int bCount = Math.max(4, mm.jumpCircles.burstCount.getValue().intValue());
                for (int b = 0; b < bCount; b++) {
                    double ba = (b * Math.PI * 2.0 / bCount) + p * 0.8;
                    double by = c.y + Math.sin(p * Math.PI) * 0.35;
                    if (ctx.wts.project(c.x + Math.cos(ba) * baseR * 1.05, by, c.z + Math.sin(ba) * baseR * 1.05, ctx.ptScratch)) {
                        int bCol = b % 2 == 0 ? baseCol : secCol;
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                2.0f * (1f - p * 0.5f), AetherPalette.withAlpha(bCol, alpha));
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
            float px = 0f;
            float py = 0f;
            for (int i = 0; i <= segs; i++) {
                double a = i * Math.PI * 2.0 / segs;
                if (ctx.wts.project(r.x + Math.cos(a) * rad, r.y + 0.08 + p * 0.35, r.z + Math.sin(a) * rad, ctx.ptScratch)) {
                    if (hasPrev) {
                        Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                5.0f * (1f - p * 0.4f), AetherPalette.withAlpha(r.color, Math.round(alpha * 0.32f)));
                        Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                2.2f, AetherPalette.withAlpha(r.color, alpha));
                    }
                    px = ctx.ptScratch[0];
                    py = ctx.ptScratch[1];
                    hasPrev = true;
                } else {
                    hasPrev = false;
                }
            }
        }
    }

    private void renderSprintParticles(MinecraftClient mc, ModuleManager mm, long vg, float dt) {
        if (mc.player.isSprinting() && mc.player.isOnGround() && ctx.rng.nextFloat() < dt * 28f) {
            HitSpark sp = hitSparkPool.acquire();
            sp.x = mc.player.getX() + (ctx.rng.nextDouble() - 0.5) * 0.38;
            sp.y = mc.player.getY() + 0.06;
            sp.z = mc.player.getZ() + (ctx.rng.nextDouble() - 0.5) * 0.38;
            sp.vx = (ctx.rng.nextDouble() - 0.5) * 0.65;
            sp.vy = 0.35 + ctx.rng.nextDouble() * 0.55;
            sp.vz = (ctx.rng.nextDouble() - 0.5) * 0.65;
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
            if (ctx.wts.project(s.x, s.y, s.z, ctx.ptScratch)) {
                float alpha = 1f - (s.age / s.maxAge);
                Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], 2.2f * alpha + 0.6f,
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
        int baseCol = palette.resolvePalette(palName, mm.trails.color.getValue(),
                mm.trails.secondaryColor.getValue(), ctx.globalTime, 1.0f);
        int secCol = palette.resolveSecondaryPalette(palName, mm.trails.color.getValue(),
                mm.trails.secondaryColor.getValue(), ctx.globalTime, 1.0f);
        boolean glow = mm.trails.glow.isEnabled();
        boolean interp = mm.trails.interpolate.isEnabled();
        int idx = 0;
        int total = trailPoints.size();
        boolean hasPrev = false;
        float px = 0f;
        float py = 0f;
        float ppx = 0f;
        float ppy = 0f;
        boolean hasPrev2 = false;

        for (TrailPoint tp : trailPoints) {
            float t = (float) idx / Math.max(1, total - 1);
            if (ctx.wts.project(tp.x, tp.y, tp.z, ctx.ptScratch)) {
                int col = AetherPalette.lerpArgb(secCol, baseCol, t);
                int alpha = Math.round(t * 235f);
                float nx = ctx.ptScratch[0];
                float ny = ctx.ptScratch[1];
                if (hasPrev) {
                    if (interp && hasPrev2) {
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
                if (glow) {
                    Render2D.drawLine(vg, x0, y0, x1, y1, wCur * 2.2f,
                            AetherPalette.withAlpha(col, Math.round(alpha * 0.28f)));
                }
                if (idx % 2 == 0) {
                    Render2D.drawLine(vg, x0, y0, x1, y1, wCur, AetherPalette.withAlpha(col, alpha));
                } else {
                    Render2D.drawCircle(vg, x1, y1, wCur * 0.65f, AetherPalette.withAlpha(secCol, alpha));
                }
            }
            case "Электрическая дуга" -> {
                float jitter = (float) Math.sin(idx * 2.7 + ctx.globalTime * 14.0) * (2.5f + w * 0.5f);
                float mx = (x0 + x1) * 0.5f + jitter;
                float my = (y0 + y1) * 0.5f - jitter * 0.6f;
                if (glow) {
                    Render2D.drawLine(vg, x0, y0, mx, my, wCur * 2.0f,
                            AetherPalette.withAlpha(col, Math.round(alpha * 0.30f)));
                    Render2D.drawLine(vg, mx, my, x1, y1, wCur * 2.0f,
                            AetherPalette.withAlpha(col, Math.round(alpha * 0.30f)));
                }
                Render2D.drawLine(vg, x0, y0, mx, my, Math.max(1f, wCur * 0.6f), AetherPalette.withAlpha(0xFFFFFFFF, alpha));
                Render2D.drawLine(vg, mx, my, x1, y1, Math.max(1f, wCur * 0.6f), AetherPalette.withAlpha(col, alpha));
            }
            case "Неон" -> {
                if (glow) {
                    Render2D.drawLine(vg, x0, y0, x1, y1, w * 2.4f,
                            AetherPalette.withAlpha(col, Math.round(alpha * 0.35f)));
                }
                Render2D.drawLine(vg, x0, y0, x1, y1, wCur, AetherPalette.withAlpha(col, alpha));
            }
            case "Точки" -> Render2D.drawCircle(vg, x1, y1, w * 0.7f, AetherPalette.withAlpha(col, alpha));
            default -> { // "Стекло"
                Render2D.drawLine(vg, x0, y0, x1, y1, wCur, AetherPalette.withAlpha(col, alpha));
                Render2D.drawLine(vg, x0, y0, x1, y1, w * 0.45f,
                        AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 0.32f)));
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
        int col = palette.resolvePalette(mm.breadcrumbs.palette.getValue(), mm.breadcrumbs.color.getValue(),
                ctx.globalTime, mm.breadcrumbs.colorSpeed.asFloat());
        float w = mm.breadcrumbs.width.asFloat();
        String style = mm.breadcrumbs.style.getValue();
        int idx = 0;
        int total = breadcrumbPoints.size();
        boolean prev = false;
        float px0 = 0f;
        float py0 = 0f;
        for (BreadcrumbPoint b : breadcrumbPoints) {
            float t = (float) idx / Math.max(1, total - 1);
            if (ctx.wts.project(b.x, b.y, b.z, ctx.ptScratch)) {
                int a = Math.round((0.35f + 0.65f * t) * 225f);
                switch (style) {
                    case "Неоновый шлейф" -> {
                        if (prev) {
                            Render2D.drawLine(vg, px0, py0, ctx.ptScratch[0], ctx.ptScratch[1],
                                    w * 2.4f, AetherPalette.withAlpha(col, Math.round(a * 0.28f)));
                            Render2D.drawLine(vg, px0, py0, ctx.ptScratch[0], ctx.ptScratch[1],
                                    w * 0.85f, AetherPalette.withAlpha(col, a));
                        }
                    }
                    case "Светящиеся искры" -> {
                        float r = w * (0.6f + 0.6f * t);
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                r * 2.0f, AetherPalette.withAlpha(col, Math.round(a * 0.25f)));
                        Render2D.drawLine(vg, ctx.ptScratch[0] - r, ctx.ptScratch[1],
                                ctx.ptScratch[0] + r, ctx.ptScratch[1], 1.1f, AetherPalette.withAlpha(0xFFFFFFFF, a));
                        Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1] - r,
                                ctx.ptScratch[0], ctx.ptScratch[1] + r, 1.1f, AetherPalette.withAlpha(0xFFFFFFFF, a));
                    }
                    case "Квантовый след" -> {
                        if (prev && idx % 2 == 0) {
                            Render2D.drawLine(vg, px0, py0, ctx.ptScratch[0], ctx.ptScratch[1],
                                    w * 0.9f, AetherPalette.withAlpha(col, a));
                        } else {
                            Render2D.drawRing(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                    w * 0.9f, 1.0f, AetherPalette.withAlpha(col, a));
                        }
                    }
                    case "Точки" -> {
                        float r = w * (0.65f + 0.65f * t);
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                r * 1.9f, AetherPalette.withAlpha(col, Math.round(a * 0.18f)));
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], r, AetherPalette.withAlpha(col, a));
                    }
                    default -> { // "Лента"
                        if (prev) {
                            float wHead = w * (0.4f + 0.6f * t);
                            float wTail = w * (0.4f + 0.6f * Math.max(0f, t - 1f / Math.max(1, total - 1)));
                            Render2D.drawTaperedLine(vg, px0, py0, ctx.ptScratch[0], ctx.ptScratch[1], wHead, wTail,
                                    AetherPalette.withAlpha(col, a), AetherPalette.withAlpha(col, Math.round(a * 0.22f)));
                        }
                    }
                }
                px0 = ctx.ptScratch[0];
                py0 = ctx.ptScratch[1];
                prev = true;
            } else {
                prev = false;
            }
            idx++;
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

        String palMode = mm.hitParticles.palette.getValue();
        int primaryCol = palette.resolvePalette(palMode, mm.hitParticles.color.getValue(),
                mm.hitParticles.secondaryColor.getValue(), ctx.globalTime, 1.0f);
        int secondaryCol = palette.resolveSecondaryPalette(palMode, mm.hitParticles.color.getValue(),
                mm.hitParticles.secondaryColor.getValue(), ctx.globalTime, 1.0f);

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

            if (bounce && s.y <= (ctx.activeTarget != null ? ctx.activeTarget.getY() : 0.0) && s.vy < 0) {
                s.vy = -s.vy * 0.55;
                s.vx *= 0.8;
                s.vz *= 0.8;
            }

            if (ctx.wts.project(s.x, s.y, s.z, ctx.ptScratch)) {
                float alpha = 1f - (s.age / s.maxAge);
                int col = AetherPalette.lerpArgb(primaryCol, secondaryCol, 1f - alpha);
                float currentSz = fadeScale ? sz * (0.4f + 0.6f * alpha) : sz;
                int colAlpha = AetherPalette.withAlpha(col, Math.round(alpha * 240f));
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];

                switch (shape) {
                    case "Звездочки" -> {
                        if (glow) {
                            Render2D.drawLine(vg, sx - currentSz * 1.5f, sy, sx + currentSz * 1.5f, sy,
                                    2.5f, AetherPalette.withAlpha(col, Math.round(alpha * 70f)));
                            Render2D.drawLine(vg, sx, sy - currentSz * 1.5f, sx, sy + currentSz * 1.5f,
                                    2.5f, AetherPalette.withAlpha(col, Math.round(alpha * 70f)));
                        }
                        Render2D.drawLine(vg, sx - currentSz, sy, sx + currentSz, sy, 1.6f, colAlpha);
                        Render2D.drawLine(vg, sx, sy - currentSz, sx, sy + currentSz, 1.6f, colAlpha);
                    }
                    case "Пузыри" -> {
                        Render2D.drawRing(vg, sx, sy, currentSz, 1.2f, colAlpha);
                        Render2D.drawCircle(vg, sx - currentSz * 0.35f, sy - currentSz * 0.35f, currentSz * 0.28f,
                                AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 220f)));
                    }
                    case "Капли" -> Render2D.drawLine(vg, sx, sy,
                            sx + (float) s.vx * 1.2f, sy + (float) s.vy * 1.2f + currentSz * 1.5f, 1.8f, colAlpha);
                    case "Огонь" -> {
                        int fireCol = AetherPalette.lerpArgb(col, 0xFFFFD54F, alpha);
                        Render2D.drawCircle(vg, sx, sy, currentSz * 1.8f,
                                AetherPalette.withAlpha(fireCol, Math.round(alpha * 60f)));
                        Render2D.drawCircle(vg, sx, sy, currentSz,
                                AetherPalette.withAlpha(fireCol, Math.round(alpha * 230f)));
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
                        Render2D.drawRoundedRect(vg, sx - currentSz * 0.5f, sy - currentSz * 0.5f,
                                currentSz, currentSz, 0f, bloodCol);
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
                            Render2D.drawCircle(vg, sx, sy, currentSz * 2.2f,
                                    AetherPalette.withAlpha(col, Math.round(alpha * 70f)));
                        }
                        Render2D.drawCircle(vg, sx, sy, currentSz, colAlpha);
                    }
                }
            }
        }
    }

    private void renderAmbientParticles(
            MinecraftClient mc, ModuleManager mm, long vg,
            float screenW, float screenH, float dt
    ) {
        if (mc.player == null || !ctx.wts.isValid()) return;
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
            p.x = mc.player.getX() + (ctx.rng.nextFloat() - 0.5f) * 26.0;
            p.y = mc.player.getY() + ctx.rng.nextFloat() * 8.0 - 1.0;
            p.z = mc.player.getZ() + (ctx.rng.nextFloat() - 0.5f) * 26.0;
            p.vx = (ctx.rng.nextFloat() - 0.5f) * 0.9f;
            p.vy = isRising ? (0.35f + ctx.rng.nextFloat() * 0.7f) : -(0.65f + ctx.rng.nextFloat() * 1.1f);
            p.vz = (ctx.rng.nextFloat() - 0.5f) * 0.9f;
            p.size = 0.65f + ctx.rng.nextFloat() * 0.75f;
            p.phase = ctx.rng.nextFloat() * 6.28f;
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
                p.x = mc.player.getX() + (ctx.rng.nextFloat() - 0.5f) * 26.0;
                p.y = mc.player.getY() + (isRising ? -1.0 : 8.5) + ctx.rng.nextFloat() * 2.0;
                p.z = mc.player.getZ() + (ctx.rng.nextFloat() - 0.5f) * 26.0;
            }

            boolean visible = !worldSp || ctx.wts.project(p.x, p.y, p.z, ctx.ptScratch);
            if (!visible) continue;

            float px = worldSp ? ctx.ptScratch[0] : (float) (((p.phase * 73.0 + p.x * 19.0) % screenW + screenW) % screenW);
            float py = worldSp ? ctx.ptScratch[1] : (float) (((p.phase * 41.0 + p.y * 23.0) % screenH + screenH) % screenH);
            float depth = worldSp ? Math.max(0.8f, ctx.ptScratch[2]) : 2.2f;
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
                Render2D.drawCircle(vg, px - screenSz * 0.3f, py - screenSz * 0.3f, screenSz * 0.22f,
                        AetherPalette.withAlpha(0xFFFFFFFF, Math.round(pulse * 190f)));
            } else if (isSakura) {
                float cos = (float) Math.cos(p.phase) * screenSz;
                float sin = (float) Math.sin(p.phase) * screenSz * 0.5f;
                Render2D.drawLine(vg, px - cos, py - sin, px + cos, py + sin,
                        Math.max(1.5f, screenSz * 0.65f), AetherPalette.withAlpha(baseCol, Math.round(pulse * 215f)));
            } else {
                if (glow) {
                    Render2D.drawCircle(vg, px, py, screenSz * 1.7f, AetherPalette.withAlpha(baseCol, Math.round(pulse * 42f)));
                }
                Render2D.drawCircle(vg, px, py, screenSz, AetherPalette.withAlpha(baseCol, Math.round(pulse * 205f)));
            }
        }
    }

    private void renderWorldParticles(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float dt) {
        if (mc.player == null || !ctx.wts.isValid()) return;
        int targetCount = (int) Math.round(mm.worldParticles.count.getValue());
        float radius = mm.worldParticles.radius.asFloat();
        float fallSpeed = mm.worldParticles.fallSpeed.asFloat();
        float wind = mm.worldParticles.windDrift.asFloat();
        float pSize = mm.worldParticles.size.asFloat();
        boolean glow = mm.worldParticles.glow.isEnabled();
        boolean spin = mm.worldParticles.spin.isEnabled();
        String style = mm.worldParticles.style.getValue();

        String palMode = mm.worldParticles.palette.getValue();
        int pCol = palette.resolvePalette(palMode, mm.worldParticles.color.getValue(),
                mm.worldParticles.secondaryColor.getValue(), ctx.globalTime, 1.0f);
        int sCol = palette.resolveSecondaryPalette(palMode, mm.worldParticles.color.getValue(),
                mm.worldParticles.secondaryColor.getValue(), ctx.globalTime, 1.0f);

        while (worldParticles.size() < targetCount) {
            WorldParticle p = worldParticlePool.acquire();
            double ang = ctx.rng.nextDouble() * Math.PI * 2.0;
            double r = ctx.rng.nextDouble() * radius;
            p.x = mc.player.getX() + Math.cos(ang) * r;
            p.y = mc.player.getY() + (ctx.rng.nextDouble() - 0.2) * 12.0;
            p.z = mc.player.getZ() + Math.sin(ang) * r;
            p.vx = (ctx.rng.nextDouble() - 0.5) * 0.4 + wind;
            p.vy = ("Угли".equals(style) || "Пузыри".equals(style))
                    ? (0.3 + ctx.rng.nextDouble() * 0.6) * fallSpeed
                    : -(0.3 + ctx.rng.nextDouble() * 0.7) * fallSpeed;
            p.vz = (ctx.rng.nextDouble() - 0.5) * 0.4;
            p.size = pSize * (0.7f + ctx.rng.nextFloat() * 0.6f);
            p.rot = ctx.rng.nextFloat() * 6.28f;
            p.spinSpeed = (ctx.rng.nextFloat() - 0.5f) * 3.5f;
            p.age = 0f;
            p.maxAge = 4.0f + ctx.rng.nextFloat() * 6.0f;
            p.wobblePhase = ctx.rng.nextFloat() * 6.28f;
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

            if (ctx.wts.project(p.x, p.y, p.z, ctx.ptScratch)) {
                float alpha = 1.0f;
                if (p.age < 0.6f) alpha = p.age / 0.6f;
                else if (p.age > p.maxAge - 0.8f) alpha = (p.maxAge - p.age) / 0.8f;

                float depth = Math.max(0.6f, ctx.ptScratch[2]);
                float sz = Math.max(1.0f, Math.min(20f, p.size * 8.5f / depth));
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];

                int col = AetherPalette.lerpArgb(pCol, sCol, 0.5f + 0.5f * (float) Math.sin(p.wobblePhase));
                int colAlpha = AetherPalette.withAlpha(col, Math.round(alpha * 220f));

                switch (style) {
                    case "Сакура" -> {
                        float cos = (float) Math.cos(p.rot) * sz;
                        float sin = (float) Math.sin(p.rot) * sz * 0.55f;
                        int sakuraCol = "Статика".equals(palMode)
                                ? colAlpha
                                : AetherPalette.withAlpha(AetherPalette.lerpArgb(0xFFFF85A1, col, 0.45f), Math.round(alpha * 230f));
                        Render2D.drawLine(vg, sx - cos, sy - sin, sx + cos, sy + sin, sz * 0.7f, sakuraCol);
                    }
                    case "Светлячки" -> {
                        float pulse = 0.5f + 0.5f * (float) Math.sin(p.wobblePhase * 2.2f);
                        int fireflyCol = AetherPalette.withAlpha(col, Math.round(alpha * pulse * 250f));
                        if (glow) {
                            Render2D.drawCircle(vg, sx, sy, sz * 2.5f,
                                    AetherPalette.withAlpha(col, Math.round(alpha * pulse * 60f)));
                        }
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
                    case "Снежинки" -> Render2D.drawCircle(vg, sx, sy, sz * 0.9f,
                            AetherPalette.withAlpha(0xFFF1F5F9, Math.round(alpha * 240f)));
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
                        Render2D.drawCircle(vg, sx - sz * 0.35f, sy - sz * 0.35f, sz * 0.25f,
                                AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 200f)));
                    }
                }
            }
        }
    }

    private void renderKillEffects(ModuleManager mm, long vg, float dt) {
        if (!ctx.wts.isValid()) return;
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

            boolean doAll = "Все сразу".equals(eff.type);
            boolean doLightning = "Молния".equals(eff.type) || doAll;
            boolean doWave = "Взрывная волна".equals(eff.type) || doAll;
            boolean doWings = "Ангельские крылья".equals(eff.type) || doAll;
            boolean doBlood = "Кровавый всплеск".equals(eff.type) || doAll;
            boolean doSoul = "Череп души".equals(eff.type) || doAll;

            if (doLightning && eff.boltX != null) {
                boolean prevVis = false;
                float px = 0f;
                float py = 0f;
                for (int i = 0; i < eff.boltX.length; i++) {
                    if (ctx.wts.project(eff.boltX[i], eff.boltY[i], eff.boltZ[i], ctx.ptScratch)) {
                        if (prevVis) {
                            if (glow) {
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        7.0f, AetherPalette.withAlpha(eff.color, Math.round(alpha * 80f)));
                            }
                            Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1], 3.0f, colAlpha);
                            Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                    1.2f, AetherPalette.withAlpha(0xFFFFFFFF, Math.round(alpha * 250f)));
                        }
                        px = ctx.ptScratch[0];
                        py = ctx.ptScratch[1];
                        prevVis = true;
                    } else {
                        prevVis = false;
                    }
                }
            }

            if (doWave) {
                float waveR = (prog * 3.8f + 0.3f) * eff.scale;
                if (glow) {
                    ctx.drawHolographicGroundDisc(vg, eff.x, eff.y + 0.08, eff.z, waveR,
                            5.5f, AetherPalette.withAlpha(eff.secColor, Math.round(alpha * 60f)), false, 0);
                }
                ctx.drawHolographicGroundDisc(vg, eff.x, eff.y + 0.08, eff.z, waveR,
                        2.4f, secColAlpha, true, Math.round(alpha * 28f));
            }

            if (doWings) {
                double wy = eff.y + prog * 2.6 * eff.scale;
                if (ctx.wts.project(eff.x, wy, eff.z, ctx.ptScratch)) {
                    float cx = ctx.ptScratch[0];
                    float cy = ctx.ptScratch[1];
                    float spread = (0.5f + prog * 0.8f) * 35.0f * eff.scale;
                    float wingH = (1.0f - prog * 0.3f) * 30.0f * eff.scale;
                    Render2D.drawLine(vg, cx, cy, cx - spread * 0.5f, cy - wingH, 2.5f, colAlpha);
                    Render2D.drawLine(vg, cx - spread * 0.5f, cy - wingH, cx - spread, cy - wingH * 0.3f, 2.0f, secColAlpha);
                    Render2D.drawLine(vg, cx, cy, cx + spread * 0.5f, cy - wingH, 2.5f, colAlpha);
                    Render2D.drawLine(vg, cx + spread * 0.5f, cy - wingH, cx + spread, cy - wingH * 0.3f, 2.0f, secColAlpha);
                    if (glow) {
                        Render2D.drawCircle(vg, cx, cy - wingH * 0.6f, spread * 0.6f,
                                AetherPalette.withAlpha(eff.color, Math.round(alpha * 45f)));
                    }
                }
            }

            if (doBlood) {
                int dropCount = 18;
                for (int i = 0; i < dropCount; i++) {
                    double a = i * Math.PI * 2.0 / dropCount;
                    double dDist = (prog * 2.5 + 0.2) * eff.scale;
                    double bx = eff.x + Math.cos(a) * dDist;
                    double bz = eff.z + Math.sin(a) * dDist;
                    double by = eff.y + 0.5 + Math.sin(prog * 3.14) * 1.2 - prog * 1.8;
                    if (ctx.wts.project(bx, by, bz, ctx.ptScratch)) {
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                2.8f * (1f - prog * 0.5f), AetherPalette.withAlpha(0xFFDC2626, Math.round(alpha * 240f)));
                    }
                }
            }

            if (doSoul) {
                double sy = eff.y + prog * 2.2 * eff.scale;
                if (ctx.wts.project(eff.x, sy, eff.z, ctx.ptScratch)) {
                    float sx = ctx.ptScratch[0];
                    float syScr = ctx.ptScratch[1];
                    float sR = 12.0f * eff.scale;
                    if (glow) {
                        Render2D.drawCircle(vg, sx, syScr, sR * 1.6f,
                                AetherPalette.withAlpha(0xFF67E8F9, Math.round(alpha * 45f)));
                    }
                    Render2D.drawCircle(vg, sx, syScr, sR, AetherPalette.withAlpha(0xFF67E8F9, Math.round(alpha * 160f)));
                    Render2D.drawCircle(vg, sx - sR * 0.35f, syScr - sR * 0.1f, sR * 0.22f,
                            AetherPalette.withAlpha(0xFF0F172A, Math.round(alpha * 220f)));
                    Render2D.drawCircle(vg, sx + sR * 0.35f, syScr - sR * 0.1f, sR * 0.22f,
                            AetherPalette.withAlpha(0xFF0F172A, Math.round(alpha * 220f)));
                }
            }
        }
    }

    void updateHpTracking(MinecraftClient mc, ModuleManager mm) {
        if (mc.world == null || mc.player == null) return;
        boolean firstPerson = mc.options.getPerspective().isFirstPerson();
        trackedAliveIds.clear();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity living) || !living.isAlive() || mm.freecam.isDummy(e)) continue;
            if (e == mc.player && firstPerson) continue;
            if (e.squaredDistanceTo(mc.player) > 1024.0) continue;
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

    private void spawnFloatingDamage(LivingEntity target, float amt, boolean isHeal, ModuleManager mm) {
        if (!mm.hpCounter.isEnabled()) return;
        FloatingDamage fd = floatingDamagePool.acquire();
        fd.target = target;
        fd.offsetX = (ctx.rng.nextDouble() - 0.5) * 0.35;
        fd.offsetZ = (ctx.rng.nextDouble() - 0.5) * 0.35;
        fd.baseOffsetY = target.getHeight() + 0.22 + ctx.rng.nextDouble() * 0.16;
        fd.riseY = 0.0;
        fd.lastX = target.getX() + fd.offsetX;
        fd.lastY = target.getY() + fd.baseOffsetY;
        fd.lastZ = target.getZ() + fd.offsetZ;
        fd.amount = amt;
        fd.isHeal = isHeal;
        fd.age = 0f;
        fd.maxAge = mm.hpCounter.duration.asFloat();
        fd.vy = 0.78f + ctx.rng.nextFloat() * 0.35f;
        floatingDamages.add(fd);
        while (floatingDamages.size() > 40) {
            floatingDamagePool.release(floatingDamages.remove(0));
        }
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

            double curX;
            double curY;
            double curZ;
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

            if (!throughWalls && !ctx.canSeePos(mc, curX, curY, curZ)) {
                continue;
            }

            if (ctx.wts.project(curX, curY, curZ, ctx.ptScratch)) {
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];
                float life = fd.age / fd.maxAge;
                float pop = Math.min(1f, fd.age * 8f);
                float alpha = (1f - (life * life)) * pop;
                int a255 = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
                if (a255 <= 4) continue;

                String text;
                int color;
                if (fd.isHeal) {
                    text = (signs ? "+" : "") + String.format(Locale.ROOT, "%.1f", fd.amount);
                    color = palette.resolvePalette(palName, customHealCol, ctx.globalTime, 1.0f);
                } else {
                    text = (signs ? "-" : "") + String.format(Locale.ROOT, "%.1f", fd.amount);
                    color = palette.resolvePalette(palName, customDmgCol, ctx.globalTime, 1.0f);
                }

                float fontSize = Math.max(7.5f, Math.round(10.5f * scaleMod * 2f) * 0.5f);
                float tw = Render2D.measureTextBold(vg, text, fontSize) + 8f;
                float th = fontSize + 4f;

                Render2D.drawShadow(vg, sx - tw * 0.5f, sy - th * 0.5f, tw, th, 4f, 6f,
                        AetherPalette.withAlpha(0x000000, Math.round(a255 * 0.45f)));
                Render2D.drawRoundedRect(vg, sx - tw * 0.5f, sy - th * 0.5f, tw, th, 4f,
                        AetherPalette.withAlpha(palette.surfaceContainerHigh, Math.round(a255 * 0.85f)));
                Render2D.drawRoundedOutline(vg, sx - tw * 0.5f, sy - th * 0.5f, tw, th, 4f, 1f,
                        AetherPalette.withAlpha(color, Math.round(a255 * 0.75f)));
                Render2D.drawTextBold(vg, text, sx, sy, fontSize, AetherPalette.withAlpha(color, a255),
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }
}
