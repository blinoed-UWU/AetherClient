package dev.aetherclient.client.render;

import com.mojang.authlib.GameProfile;
import dev.aetherclient.client.audio.SoundEngine;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.CustomScoreboardModule;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.gui.hud.ClientBossBar;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Renders screen-space and HUD-layer visual modules: CustomBossbar, DurabilityAlert, FpsReducer Eco badge,
 * CustomSky (stars, aurora, shooting stars, custom sun/moon), Weather snow, CustomScoreboard, CustomTabList,
 * CustomHotbar, Crosshair, Ambience, Zoom/Damage vignettes, ColorFilter, MotionBlur, SaturationOverlay,
 * HpFocus, and AspectRatio cinema bars.
 */
final class OverlayHudRenderer {
    private static final int MAX_SKY_STARS = 250;
    private static final float[][] STAR_DIRS = new float[MAX_SKY_STARS][3];
    private static final float[] STAR_PHASE = new float[MAX_SKY_STARS];
    private static final float[] STAR_SIZE = new float[MAX_SKY_STARS];

    static {
        // Deterministic Fibonacci upper-hemisphere star directions
        double golden = Math.PI * (3.0 - Math.sqrt(5.0));
        for (int i = 0; i < MAX_SKY_STARS; i++) {
            double y = 0.08 + 0.92 * ((i + 0.5) / MAX_SKY_STARS);
            double r = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            double theta = golden * i * 7.0;
            STAR_DIRS[i][0] = (float) (Math.cos(theta) * r);
            STAR_DIRS[i][1] = (float) y;
            STAR_DIRS[i][2] = (float) (Math.sin(theta) * r);
            STAR_PHASE[i] = (float) ((i * 1.6180339) % (Math.PI * 2.0));
            STAR_SIZE[i] = 0.85f + (i % 5) * 0.34f;
        }
    }

    private static Field cachedTabHeaderField = null;
    private static Field cachedTabFooterField = null;
    private static boolean tabHeaderFooterResolved = false;

    private static Field cachedBossBarsField = null;
    private static boolean bossBarsFieldResolved = false;

    private final VisualRenderer ctx;

    private final ParticleVisualsRenderer.Pool<ParticleVisualsRenderer.AmbientParticle> snowPool =
            new ParticleVisualsRenderer.Pool<>(ParticleVisualsRenderer.AmbientParticle::new, p -> {
                p.x = p.y = p.z = 0;
                p.vx = p.vy = p.vz = p.size = p.phase = 0f;
            });
    private final List<ParticleVisualsRenderer.AmbientParticle> snowParticles = new ArrayList<>();
    private final Map<UUID, Float> smoothBossHp = new HashMap<>();
    private final Set<UUID> liveBossIds = new HashSet<>();
    private final List<PlayerListEntry> sortedTabEntries = new ArrayList<>(128);
    private final List<String> headerLines = new ArrayList<>(6);
    private final List<String> footerLines = new ArrayList<>(4);

    private float prevPlayerHealth = -1f;
    private float damageFlash = 0f;
    private long heartbeatTimerMs = 0L;
    private float prevYaw = Float.NaN;
    private float prevPitch = Float.NaN;
    private double prevCamX = 0.0;
    private double prevCamY = 0.0;
    private double prevCamZ = 0.0;
    private float mbSmoothOffX = Float.NaN;
    private float mbSmoothOffY = 0f;
    private float mbSmoothStrength = 0f;
    private float smoothAspect = Float.NaN;
    private float smoothScoreboardH = Float.NaN;
    private float hotbarSlideSlot = 0f;
    private int lastHotbarSlot = -1;
    private String lastHeldTitleText = "";
    private float heldTitleTimer = 0f;
    private float tabOpenAnim = 0f;

    OverlayHudRenderer(VisualRenderer ctx) {
        this.ctx = ctx;
    }

    void reset() {
        clearSnowParticles();
        smoothBossHp.clear();
        liveBossIds.clear();
        sortedTabEntries.clear();
        prevPlayerHealth = -1f;
        damageFlash = 0f;
        prevYaw = Float.NaN;
        prevPitch = Float.NaN;
        mbSmoothOffX = Float.NaN;
        mbSmoothStrength = 0f;
        smoothAspect = Float.NaN;
        smoothScoreboardH = Float.NaN;
        lastHotbarSlot = -1;
        lastHeldTitleText = "";
        heldTitleTimer = 0f;
        tabOpenAnim = 0f;
    }

    void syncInitialPlayerHealth(float hp) {
        this.prevPlayerHealth = hp;
    }

    void clearSnowParticles() {
        if (!snowParticles.isEmpty()) {
            for (ParticleVisualsRenderer.AmbientParticle sp : snowParticles) {
                snowPool.release(sp);
            }
            snowParticles.clear();
        }
    }

    void resetTabAnim() {
        tabOpenAnim = 0f;
    }

    // -------------------------------------------------------------------------
    // 1. CustomSkyModule (nebula, stars + twinkle, aurora waves, shooting stars, sun & moon)
    // -------------------------------------------------------------------------

    void renderCustomSky(
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
        float skyOpacity = mm.customSky.opacity.asFloat();
        int topCol = mm.customSky.getTopColor(ctx.globalTime);
        int botCol = mm.customSky.getBottomColor(ctx.globalTime);

        // Subtle atmospheric horizon / nebula wash
        float neb = mm.customSky.nebulaIntensity.asFloat();
        if (neb > 0.02f) {
            int topWash = AetherPalette.withAlpha(topCol, Math.round(skyOpacity * neb * 42f));
            int botWash = mm.customSky.horizonGlow.isEnabled()
                    ? AetherPalette.withAlpha(botCol, Math.round(skyOpacity * neb * 26f))
                    : 0x00000000;
            Render2D.drawRoundedGradient(vg, 0f, 0f, screenW, screenH * 0.55f, 0f, topWash, botWash, true);
        }

        if (!ctx.wts.isValid()) return;
        Vec3d cam = ctx.wts.getCamPos();

        // Twinkling celestial starfield projected onto upper sky dome
        int starCount = Math.max(0, Math.min(MAX_SKY_STARS, (int) Math.round(mm.customSky.stars.getValue())));
        float twinkleSpd = mm.customSky.starTwinkleSpeed.asFloat();
        for (int i = 0; i < starCount; i++) {
            float[] d = STAR_DIRS[i];
            double wx = cam.x + d[0] * 180.0;
            double wy = cam.y + d[1] * 180.0;
            double wz = cam.z + d[2] * 180.0;
            if (ctx.wts.project(wx, wy, wz, ctx.ptScratch)) {
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];
                if (sx < -4f || sx > screenW + 4f || sy < -4f || sy > screenH * 0.78f) continue;
                float twinkle = 0.45f + 0.55f * (float) Math.sin(ctx.globalTime * twinkleSpd * 2.1f + STAR_PHASE[i]);
                int starAlpha = Math.round(skyOpacity * twinkle * 195f);
                if (starAlpha <= 6) continue;
                int tint = (i % 4 == 0) ? AetherPalette.lerpArgb(0xFFFFFFFF, botCol, 0.35f) : 0xFFF8FAFC;
                float r = STAR_SIZE[i] * (0.8f + 0.35f * twinkle);
                Render2D.drawCircle(vg, sx, sy, r, AetherPalette.withAlpha(tint, starAlpha));
            }
        }

        // Flowing Aurora Borealis ribbons across the upper sky dome
        if (mm.customSky.auroraWave.isEnabled()) {
            float aurSpd = mm.customSky.auroraSpeed.asFloat();
            int aurColA = AetherPalette.lerpArgb(botCol, 0xFF34D399, 0.45f);
            int aurColB = AetherPalette.lerpArgb(topCol, 0xFF38BDF8, 0.65f);
            for (int band = 0; band < 2; band++) {
                boolean hasPrev = false;
                float px = 0f;
                float py = 0f;
                int segs = 28;
                double elev = 0.42 + band * 0.14;
                for (int s = 0; s <= segs; s++) {
                    double frac = (double) s / segs;
                    double az = -1.35 + frac * 2.70;
                    double wave = Math.sin(frac * 7.0 + ctx.globalTime * aurSpd * 1.4 + band * 1.7) * 0.07;
                    double yDir = elev + wave;
                    double hR = Math.sqrt(Math.max(0.05, 1.0 - yDir * yDir));
                    double wx = cam.x + Math.cos(az) * hR * 170.0;
                    double wy = cam.y + yDir * 170.0;
                    double wz = cam.z + Math.sin(az) * hR * 170.0;
                    if (ctx.wts.project(wx, wy, wz, ctx.ptScratch)) {
                        float nx = ctx.ptScratch[0];
                        float ny = ctx.ptScratch[1];
                        if (hasPrev) {
                            float env = (float) Math.sin(frac * Math.PI);
                            int c = AetherPalette.lerpArgb(aurColA, aurColB, (float) frac);
                            int a = Math.round(skyOpacity * env * (band == 0 ? 64f : 44f));
                            Render2D.drawLine(vg, px, py, nx, ny, 14f - band * 4f, AetherPalette.withAlpha(c, a));
                            Render2D.drawLine(vg, px, py, nx, ny, 4.5f, AetherPalette.withAlpha(0xFFFFFFFF, a / 2));
                        }
                        px = nx;
                        py = ny;
                        hasPrev = true;
                    } else {
                        hasPrev = false;
                    }
                }
            }
        }

        // Periodic Shooting Stars / Comets
        if (mm.customSky.shootingStars.isEnabled()) {
            for (int c = 0; c < 2; c++) {
                double cycle = (ctx.globalTime * 0.28 + c * 0.53) % 1.0;
                if (cycle > 0.28) continue;
                float prog = (float) (cycle / 0.28);
                double baseAz = c * 2.2 + Math.floor(ctx.globalTime * 0.28 + c * 0.53) * 1.37;
                double az0 = baseAz + prog * 0.42;
                double az1 = az0 - 0.11;
                double y0 = 0.68 - prog * 0.24;
                double y1 = y0 + 0.06;
                if (ctx.wts.project(cam.x + Math.cos(az0) * 165.0, cam.y + y0 * 165.0, cam.z + Math.sin(az0) * 165.0, ctx.ptScratch)
                        && ctx.wts.project(cam.x + Math.cos(az1) * 165.0, cam.y + y1 * 165.0, cam.z + Math.sin(az1) * 165.0, ctx.ptScratch2)) {
                    float fade = (float) Math.sin(prog * Math.PI);
                    int headA = Math.round(235f * fade * skyOpacity);
                    Render2D.drawTaperedLine(vg,
                            ctx.ptScratch[0], ctx.ptScratch[1],
                            ctx.ptScratch2[0], ctx.ptScratch2[1],
                            2.4f, 0.3f,
                            AetherPalette.withAlpha(0xFFFFFFFF, headA),
                            AetherPalette.withAlpha(botCol, 0));
                    Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], 2.2f,
                            AetherPalette.withAlpha(0xFFFFFFFF, headA));
                }
            }
        }

        // Stylized Celestial Sun & Moon
        if (mm.customSky.customSunMoon.isEnabled() && mc.world != null) {
            float smScale = mm.customSky.sunMoonScale.asFloat();
            long tod = mc.world.getTimeOfDay() % 24000L;
            double angle = ((tod / 24000.0) - 0.25) * Math.PI * 2.0;
            // Sun vector (rises East +X, sets West -X)
            double sunX = -Math.cos(angle);
            double sunY = Math.sin(angle);
            if (sunY > 0.04 && ctx.wts.project(cam.x + sunX * 190.0, cam.y + sunY * 190.0, cam.z, ctx.ptScratch)) {
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];
                float r = 14f * smScale;
                int corona = AetherPalette.lerpArgb(botCol, 0xFFFFD166, 0.55f);
                Render2D.drawCircle(vg, sx, sy, r * 2.4f, AetherPalette.withAlpha(corona, Math.round(38f * skyOpacity)));
                Render2D.drawCircle(vg, sx, sy, r * 1.45f, AetherPalette.withAlpha(corona, Math.round(88f * skyOpacity)));
                Render2D.drawCircle(vg, sx, sy, r, AetherPalette.withAlpha(0xFFFFFBEB, Math.round(220f * skyOpacity)));
            }
            // Moon vector (opposite sun)
            double moonX = -sunX;
            double moonY = -sunY;
            if (moonY > 0.04 && ctx.wts.project(cam.x + moonX * 190.0, cam.y + moonY * 190.0, cam.z, ctx.ptScratch)) {
                float mx = ctx.ptScratch[0];
                float my = ctx.ptScratch[1];
                float r = 12f * smScale;
                int halo = AetherPalette.lerpArgb(palette.primary, 0xFFBAE6FD, 0.6f);
                Render2D.drawCircle(vg, mx, my, r * 2.1f, AetherPalette.withAlpha(halo, Math.round(42f * skyOpacity)));
                Render2D.drawCircle(vg, mx, my, r, AetherPalette.withAlpha(0xFFE2E8F0, Math.round(215f * skyOpacity)));
                Render2D.drawCircle(vg, mx + r * 0.34f, my - r * 0.18f, r * 0.78f,
                        AetherPalette.withAlpha(topCol, Math.round(210f * skyOpacity)));
            }
        }
    }

    void renderSkyTint(ModuleManager mm, long vg, float screenW, float screenH) {
        float a = mm.timeChanger.tintOpacity.asFloat();
        int top = AetherPalette.withAlpha(mm.timeChanger.topColor.getValue(), Math.round(a * 255f));
        int bot = AetherPalette.withAlpha(mm.timeChanger.bottomColor.getValue(), Math.round(a * 255f));
        Render2D.drawRoundedGradient(vg, 0f, 0f, screenW, screenH, 0f, top, bot, true);
    }

    // -------------------------------------------------------------------------
    // 2. WeatherModule Snow Overlay (honors wantsSnowOverlay(), snowSpeed, snowColor)
    // -------------------------------------------------------------------------

    void renderWeatherSnow(MinecraftClient mc, ModuleManager mm, long vg, float dt) {
        if (mc.player == null || !ctx.wts.isValid()) return;
        int targetCount = Math.max(20, Math.round(150f * mm.weather.snowDensity.asFloat()));
        float fallSpeed = mm.weather.snowSpeed.asFloat();
        int snowTint = mm.weather.snowColor.getValue();
        int flakeCol = AetherPalette.withAlpha(snowTint, 210);

        while (snowParticles.size() < targetCount) {
            ParticleVisualsRenderer.AmbientParticle p = snowPool.acquire();
            p.x = mc.player.getX() + (ctx.rng.nextFloat() - 0.5f) * 28.0;
            p.y = mc.player.getY() + ctx.rng.nextFloat() * 10.0 - 1.0;
            p.z = mc.player.getZ() + (ctx.rng.nextFloat() - 0.5f) * 28.0;
            p.vx = (ctx.rng.nextFloat() - 0.5f) * 0.6f;
            p.vy = -(0.9f + ctx.rng.nextFloat() * 1.2f);
            p.vz = (ctx.rng.nextFloat() - 0.5f) * 0.6f;
            p.size = 1.6f + ctx.rng.nextFloat() * 2.2f;
            p.phase = ctx.rng.nextFloat() * 6.28f;
            snowParticles.add(p);
        }
        while (snowParticles.size() > targetCount) {
            snowPool.release(snowParticles.remove(snowParticles.size() - 1));
        }

        for (ParticleVisualsRenderer.AmbientParticle p : snowParticles) {
            p.phase += dt * 1.5f;
            p.x += (p.vx + Math.sin(p.phase) * 0.25) * dt;
            p.y += p.vy * fallSpeed * dt;
            p.z += (p.vz + Math.cos(p.phase) * 0.25) * dt;
            double dx = p.x - mc.player.getX();
            double dy = p.y - mc.player.getY();
            double dz = p.z - mc.player.getZ();
            if (Math.abs(dx) > 16.0 || Math.abs(dz) > 16.0 || dy < -3.0 || dy > 11.0) {
                p.x = mc.player.getX() + (ctx.rng.nextFloat() - 0.5f) * 28.0;
                p.y = mc.player.getY() + 9.0 + ctx.rng.nextFloat() * 2.0;
                p.z = mc.player.getZ() + (ctx.rng.nextFloat() - 0.5f) * 28.0;
            }
            if (ctx.wts.project(p.x, p.y, p.z, ctx.ptScratch)) {
                float depth = Math.max(0.8f, ctx.ptScratch[2]);
                float sz = Math.max(1.1f, Math.min(8f, p.size * 7.5f / depth));
                Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], sz, flakeCol);
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. CustomBossbarModule (Liquid Glass / Minimal / Compact Pill, smooth HP, maxBars)
    // -------------------------------------------------------------------------

    void renderCustomBossbar(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
        Map<UUID, ClientBossBar> bars = readActiveBossBars(mc);
        if (bars == null || bars.isEmpty()) {
            if (!smoothBossHp.isEmpty()) smoothBossHp.clear();
            return;
        }

        long vg = engine.handle();
        float sc = Math.max(0.6f, Math.min(1.6f, mm.customBossbar.scale.asFloat()));
        float curY = mm.customBossbar.offsetY.asFloat();
        int maxBars = Math.max(1, Math.min(5, (int) Math.round(mm.customBossbar.maxBars.getValue())));
        String style = mm.customBossbar.style.getValue();
        String palMode = mm.customBossbar.palette.getValue();
        boolean allowBlur = mm.customBossbar.blur.isEnabled();
        float opacity = mm.customBossbar.opacity.asFloat();
        boolean smooth = mm.customBossbar.smoothHp.isEnabled();
        boolean showPct = mm.customBossbar.showPercent.isEnabled();

        liveBossIds.clear();
        int drawn = 0;

        for (Map.Entry<UUID, ClientBossBar> entry : bars.entrySet()) {
            if (drawn >= maxBars) break;
            UUID id = entry.getKey();
            ClientBossBar bar = entry.getValue();
            if (bar == null) continue;
            liveBossIds.add(id);

            float rawPct = Math.max(0f, Math.min(1f, bar.getPercent()));
            float dispPct;
            if (smooth) {
                Float prev = smoothBossHp.get(id);
                dispPct = prev == null ? rawPct : prev + (rawPct - prev) * Math.min(1f, dt * 10.5f);
                smoothBossHp.put(id, dispPct);
            } else {
                dispPct = rawPct;
                smoothBossHp.put(id, rawPct);
            }

            int bossColor = resolveBossBarColor(bar.getColor(), palMode, mm.customBossbar.accentColor.getValue(), palette);
            int bossSec = AetherPalette.lerpArgb(bossColor, palette.tertiary, 0.38f);
            String title = bar.getName() != null ? bar.getName().getString() : "Boss";
            if (mm.nameProtect.isEnabled() && mc.player != null) {
                title = mm.nameProtect.filterText(title, mc.player.getName().getString());
            }
            String pctText = Math.round(dispPct * 100f) + "%";

            NanoVG.nvgSave(vg);
            if ("Компактная капсула".equals(style)) {
                float w = 210f;
                float h = 22f;
                float x = (screenW - w * sc) * 0.5f;
                NanoVG.nvgTranslate(vg, x, curY);
                NanoVG.nvgScale(vg, sc, sc);
                Render2D.drawLiquidGlassPanel(engine, 0f, 0f, w, h, h * 0.5f, screenW, screenH,
                        palette, opacity, -999f, -999f, 0f, allowBlur);
                float pctW = showPct ? 30f : 6f;
                float titleZone = 92f;
                Render2D.pushScissor(vg, 10f, 0f, titleZone - 12f, h);
                Render2D.drawTextBold(vg, title, 10f, h * 0.5f, 8.8f, palette.onSurface,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);

                float barX = titleZone + 4f;
                float barW = w - barX - pctW - 8f;
                Render2D.drawRoundedRect(vg, barX, h * 0.5f - 3f, barW, 6f, 3f, 0x55000000);
                if (dispPct > 0.005f) {
                    Render2D.drawRoundedGradient(vg, barX, h * 0.5f - 3f, Math.max(4f, barW * dispPct), 6f, 3f,
                            bossColor, bossSec, false);
                }
                if (showPct) {
                    Render2D.drawTextBold(vg, pctText, w - 9f, h * 0.5f, 8.4f, bossColor,
                            NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                }
                curY += (h + 6f) * sc;
            } else if ("Минимал".equals(style)) {
                float w = 200f;
                float h = 20f;
                float x = (screenW - w * sc) * 0.5f;
                NanoVG.nvgTranslate(vg, x, curY);
                NanoVG.nvgScale(vg, sc, sc);
                String label = showPct ? (title + "  " + pctText) : title;
                Render2D.drawTextBold(vg, label, w * 0.5f, 6f, 9.0f, palette.onSurface,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawRoundedRect(vg, 0f, 13f, w, 5.5f, 2.75f,
                        AetherPalette.withAlpha(palette.surfaceContainerHigh, Math.round(opacity * 225f)));
                if (dispPct > 0.005f) {
                    Render2D.drawRoundedGradient(vg, 0f, 13f, Math.max(4f, w * dispPct), 5.5f, 2.75f,
                            bossColor, bossSec, false);
                }
                Render2D.drawRoundedOutline(vg, 0f, 13f, w, 5.5f, 2.75f, 0.75f, palette.outline);
                curY += (h + 6f) * sc;
            } else { // "Liquid Glass"
                float w = 228f;
                float h = 32f;
                float x = (screenW - w * sc) * 0.5f;
                NanoVG.nvgTranslate(vg, x, curY);
                NanoVG.nvgScale(vg, sc, sc);
                Render2D.drawLiquidGlassPanel(engine, 0f, 0f, w, h, 9f, screenW, screenH,
                        palette, opacity, -999f, -999f, 0f, allowBlur);
                float rightPad = showPct ? 38f : 10f;
                Render2D.pushScissor(vg, 10f, 2f, w - rightPad - 12f, 15f);
                Render2D.drawTextBold(vg, title, 10f, 10.5f, 9.2f, palette.onSurface,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);
                if (showPct) {
                    Render2D.drawTextBold(vg, pctText, w - 10f, 10.5f, 8.6f, bossColor,
                            NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                }
                float barW = w - 20f;
                Render2D.drawRoundedRect(vg, 10f, 20f, barW, 6.5f, 3.25f, 0x52000000);
                if (dispPct > 0.005f) {
                    Render2D.drawRoundedGradient(vg, 10f, 20f, Math.max(5f, barW * dispPct), 6.5f, 3.25f,
                            bossColor, bossSec, false);
                }
                curY += (h + 7f) * sc;
            }
            NanoVG.nvgRestore(vg);
            drawn++;
        }
        smoothBossHp.keySet().retainAll(liveBossIds);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ClientBossBar> readActiveBossBars(MinecraftClient mc) {
        if (mc == null || mc.inGameHud == null) return null;
        BossBarHud hud = mc.inGameHud.getBossBarHud();
        if (hud == null) return null;
        try {
            if (!bossBarsFieldResolved) {
                bossBarsFieldResolved = true;
                for (Field f : BossBarHud.class.getDeclaredFields()) {
                    if (Map.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        cachedBossBarsField = f;
                        break;
                    }
                }
            }
            if (cachedBossBarsField != null) {
                Object val = cachedBossBarsField.get(hud);
                if (val instanceof Map<?, ?> map) {
                    return (Map<UUID, ClientBossBar>) map;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private int resolveBossBarColor(BossBar.Color mcCol, String palMode, int customCol, AetherPalette palette) {
        if ("Стекло".equals(palMode) && mcCol != null) {
            return switch (mcCol) {
                case PINK -> 0xFFF472B6;
                case BLUE -> 0xFF38BDF8;
                case RED -> 0xFFEF4444;
                case GREEN -> 0xFF10B981;
                case YELLOW -> 0xFFFACC15;
                case PURPLE -> 0xFFA855F7;
                case WHITE -> 0xFFE2E8F0;
            };
        }
        return palette.resolvePalette(palMode, customCol, ctx.globalTime, 1.0f);
    }

    // -------------------------------------------------------------------------
    // 4. DurabilityAlertModule & FpsReducerModule Eco Badge
    // -------------------------------------------------------------------------

    void renderDurabilityAlert(
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH
    ) {
        long vg = engine.handle();
        float alpha = mm.durabilityAlert.getActiveAlertAlpha();
        if (alpha <= 0.01f) return;
        int warnCol = mm.durabilityAlert.getActiveAlertColor();
        float pulse = 0.68f + 0.32f * (float) Math.sin(ctx.globalTime * 7.5);

        if (mm.durabilityAlert.hasActiveVignette()) {
            int vigA = Math.min(210, Math.round(alpha * pulse * 175f));
            VisualRenderer.drawEdgeVignette(vg, screenW, screenH, AetherPalette.withAlpha(warnCol, vigA));
        }

        if (mm.durabilityAlert.hasActiveBanner()) {
            String text = mm.durabilityAlert.getActiveBannerText();
            if (text == null || text.isEmpty()) return;
            float textW = Render2D.measureTextBold(vg, text, 9.6f);
            float bw = Math.min(screenW - 32f, Math.max(160f, textW + 42f));
            float bh = 28f;
            float bx = (screenW - bw) * 0.5f;
            float by = mm.customBossbar.isEnabled() ? 58f : 22f;

            NanoVG.nvgSave(vg);
            NanoVG.nvgGlobalAlpha(vg, alpha);
            Render2D.drawLiquidGlassPanel(engine, bx, by, bw, bh, 9f, screenW, screenH,
                    palette, 0.84f, -999f, -999f, 0f, true);
            Render2D.drawRoundedRect(vg, bx + 4.5f, by + 5f, 2.6f, bh - 10f, 1.3f, warnCol);
            Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 9f, 1.15f,
                    AetherPalette.withAlpha(warnCol, Math.round(145f + 95f * pulse)));
            Render2D.drawIcon(vg, Render2D.IconType.SHIELD, bx + 16f, by + bh * 0.5f, 11f, warnCol);
            Render2D.pushScissor(vg, bx + 26f, by, bw - 34f, bh);
            Render2D.drawTextBold(vg, text, bx + 28f, by + bh * 0.5f, 9.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            NanoVG.nvgRestore(vg);
        }
    }

    void renderEcoBadge(
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH
    ) {
        int fps = mm.fpsReducer.getCurrentEcoFps();
        if (fps <= 0) return;
        long vg = engine.handle();
        String label = I18n.tr("Эко · " + fps + " FPS", "Eco · " + fps + " FPS");
        float tw = Render2D.measureTextBold(vg, label, 8.4f) + 20f;
        float th = 18f;
        float bx = screenW - tw - 8f;
        float by = screenH - th - 8f;
        Render2D.drawHudGlass(engine, bx, by, tw, th, 9f, screenW, screenH, palette, 0.72f);
        Render2D.drawCircle(vg, bx + 8f, by + th * 0.5f, 2.6f, 0xFF10B981);
        Render2D.drawTextBold(vg, label, bx + 14f, by + th * 0.5f, 8.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
    }

    // -------------------------------------------------------------------------
    // 5. CustomScoreboardModule (aligned Kawase blur, scissor, hideNumbers, accentBar, smoothHeight)
    // -------------------------------------------------------------------------

    void renderCustomScoreboard(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
        List<String[]> rows = mm.scoreboard.readRows(mc);
        String title = mm.scoreboard.readTitle(mc);
        if (rows.isEmpty() && (title == null || title.isEmpty())) {
            smoothScoreboardH = Float.NaN;
            return;
        }

        String myName = mc.player != null ? mc.player.getName().getString() : null;
        boolean npOn = mm.nameProtect.isEnabled();
        boolean maskIp = mm.scoreboard.hideServerIp.isEnabled() || (npOn && mm.nameProtect.maskServerIp.isEnabled());
        if (title != null) {
            if (maskIp) title = CustomScoreboardModule.maskServerDomains(title);
            if (npOn && mm.nameProtect.maskInScoreboard.isEnabled() && myName != null) {
                title = mm.nameProtect.filterText(title, myName);
            }
        }
        for (String[] r : rows) {
            if (r[0] != null) {
                if (maskIp) r[0] = CustomScoreboardModule.maskServerDomains(r[0]);
                if (npOn && mm.nameProtect.maskInScoreboard.isEnabled() && myName != null) {
                    r[0] = mm.nameProtect.filterText(r[0], myName);
                }
            }
            if (r[1] != null && npOn && mm.nameProtect.maskInScoreboard.isEnabled() && myName != null) {
                r[1] = mm.nameProtect.filterText(r[1], myName);
            }
        }

        long vg = engine.handle();
        boolean showScores = mm.scoreboard.redScores.isEnabled() && !mm.scoreboard.hideNumbers.isEnabled();
        String pos = mm.scoreboard.position.getValue();
        int accent = palette.resolvePalette(mm.scoreboard.palette.getValue(), mm.scoreboard.color.getValue(),
                ctx.globalTime, mm.scoreboard.colorSpeed.asFloat());
        float sc = Math.max(0.6f, Math.min(1.6f, mm.scoreboard.scale.asFloat()));
        float rowH = 16f;
        float titleH = (mm.scoreboard.showTitle.isEnabled() && title != null && !title.isEmpty()) ? 22f : 0f;
        float maxW = 78f;
        for (String[] r : rows) {
            float rw = Render2D.measureTextBold(vg, r[0], 9.4f) + 20f;
            if (showScores && r[1] != null && !r[1].isEmpty()) {
                rw += Render2D.measureTextBold(vg, r[1], 9.2f) + 14f;
            }
            maxW = Math.max(maxW, rw);
        }
        if (titleH > 0f) {
            maxW = Math.max(maxW, Render2D.measureTextBold(vg, title, 10.0f) + 24f);
        }
        float w = Math.min(244f, maxW + 6f);
        float targetH = titleH + rows.size() * rowH + 10f;
        if (Float.isNaN(smoothScoreboardH) || !mm.scoreboard.smoothHeight.isEnabled()) {
            smoothScoreboardH = targetH;
        } else {
            smoothScoreboardH += (targetH - smoothScoreboardH) * Math.min(1f, dt * 15f);
        }
        float h = Math.max(20f, smoothScoreboardH);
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
        // Render2D.drawLiquidGlassPanel uses inverse-transform screen-space blur UVs (#11)
        Render2D.drawLiquidGlassPanel(engine, 0f, 0f, w, h, rad, screenW, screenH, palette,
                mm.scoreboard.opacity.asFloat(), -999f, -999f, 0f, mm.scoreboard.blur.isEnabled());
        if (mm.scoreboard.accentBar.isEnabled()) {
            Render2D.drawRoundedRect(vg, 8f, 0f, w - 16f, 2f, 1f, accent);
        }

        Render2D.pushScissor(vg, 2f, 2f, w - 4f, h - 4f);
        float cy = 8f;
        if (titleH > 0f) {
            Render2D.pushScissor(vg, 8f, cy - 4f, w - 16f, titleH);
            Render2D.drawTextBold(vg, title, w * 0.5f, cy + 5f, 10.0f, accent,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            cy += titleH;
        }
        int rowTextCol = mm.scoreboard.textColor.getValue();
        for (String[] r : rows) {
            boolean hasScore = showScores && r[1] != null && !r[1].isEmpty();
            float scoreW = hasScore ? (Render2D.measureTextBold(vg, r[1], 9.2f) + 10f) : 0f;
            float availLabelW = Math.max(16f, w - 20f - scoreW);
            Render2D.pushScissor(vg, 9f, cy, availLabelW, rowH);
            Render2D.drawTextBold(vg, r[0], 10f, cy + rowH * 0.5f, 9.4f, rowTextCol,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            if (hasScore) {
                Render2D.drawTextBold(vg, r[1], w - 10f, cy + rowH * 0.5f, 9.2f, 0xFFFF5F6D,
                        NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            }
            cy += rowH;
        }
        Render2D.popScissor(vg);
        NanoVG.nvgRestore(vg);
    }

    // -------------------------------------------------------------------------
    // 6. CustomTabListModule (sorting, multiline header/footer, zero reflection, badges, maskOthers)
    // -------------------------------------------------------------------------

    void renderCustomTabList(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
        boolean held = mc.options != null && mc.options.playerListKey != null
                && mc.options.playerListKey.isPressed()
                && mc.currentScreen == null;
        float targetAnim = held ? 1f : 0f;
        tabOpenAnim += (targetAnim - tabOpenAnim) * Math.min(1f, dt * 16f);
        if (tabOpenAnim < 0.02f) {
            tabOpenAnim = 0f;
            return;
        }
        if (mc.getNetworkHandler() == null) return;
        Collection<PlayerListEntry> rawPlayers = mc.getNetworkHandler().getPlayerList();
        if (rawPlayers.isEmpty()) return;

        sortedTabEntries.clear();
        sortedTabEntries.addAll(rawPlayers);
        sortTabPlayers(sortedTabEntries, mm.tabList.sortMode.getValue());

        long vg = engine.handle();
        float sc = Math.max(0.65f, Math.min(1.5f, mm.tabList.scale.asFloat()));
        float invScW = screenW / sc;
        int accent = palette.resolvePalette(mm.tabList.palette.getValue(), mm.tabList.color.getValue(),
                ctx.globalTime, mm.tabList.colorSpeed.asFloat());
        int friendCol = mm.tabList.friendColor.getValue();
        int cols = Math.max(1, Math.min(6, (int) Math.round(mm.tabList.columns.getValue())));
        int maxShown = Math.min(sortedTabEntries.size(), cols * 20);
        int rows = (maxShown + cols - 1) / cols;
        float cellW = 156f;
        float cellH = 22f;

        boolean npOn = mm.nameProtect.isEnabled();
        boolean maskIp = mm.tabList.hideServerIp.isEnabled() || (npOn && mm.nameProtect.maskServerIp.isEnabled());
        String myName = mc.player != null ? mc.player.getName().getString() : null;

        headerLines.clear();
        footerLines.clear();
        if (mm.tabList.showHeader.isEnabled()) {
            collectHeaderFooterLines(mc, true, maskIp, npOn, myName, mm, 4, headerLines);
            collectHeaderFooterLines(mc, false, maskIp, npOn, myName, mm, 3, footerLines);
        }
        float headerH = mm.tabList.showHeader.isEnabled() ? (22f + headerLines.size() * 12f) : 0f;
        float footerH = footerLines.isEmpty() ? 0f : (6f + footerLines.size() * 11.5f);

        float w = Math.min(invScW - 24f, cols * cellW + 16f);
        float actualCellW = (w - 16f) / cols;
        float h = headerH + rows * cellH + footerH + 16f;
        float x = (screenW - w * sc) * 0.5f;
        float y = 16f - (1f - tabOpenAnim) * 14f;
        float rad = mm.tabList.cornerRadius.asFloat();

        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, tabOpenAnim);
        NanoVG.nvgTranslate(vg, x, y);
        NanoVG.nvgScale(vg, sc, sc);

        Render2D.drawLiquidGlassPanel(engine, 0f, 0f, w, h, rad, screenW, screenH, palette,
                mm.tabList.opacity.asFloat(), -999f, -999f, 0f, mm.tabList.blur.isEnabled());
        Render2D.drawRoundedRect(vg, 16f, 0f, w - 32f, 2f, 1f, accent);

        if (headerH > 0f) {
            String srv = mc.getCurrentServerEntry() != null
                    ? mc.getCurrentServerEntry().address
                    : I18n.tr("Одиночная игра", "Singleplayer");
            if (maskIp && mc.getCurrentServerEntry() != null) {
                srv = "AetherClient.dev";
            }
            Render2D.drawTextBold(vg, srv + "  ·  " + sortedTabEntries.size(),
                    w * 0.5f, 12.5f, 9.2f, accent, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            for (int hl = 0; hl < headerLines.size(); hl++) {
                float ly = 25f + hl * 12f;
                Render2D.pushScissor(vg, 10f, ly - 6f, w - 20f, 12f);
                Render2D.drawText(vg, headerLines.get(hl), w * 0.5f, ly, 8.2f, palette.onSurfaceVariant,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);
            }
        }

        boolean showHeads = mm.tabList.showHeads.isEnabled();
        boolean hiFriends = mm.tabList.highlightFriends.isEnabled();
        boolean pingNum = mm.tabList.pingAsNumber.isEnabled();
        boolean pingColors = mm.tabList.pingColorThresholds.isEnabled();
        boolean gmBadges = mm.tabList.showGamemodeBadge.isEnabled();
        boolean maskSkin = npOn && mm.nameProtect.maskSkin.isEnabled();

        for (int i = 0; i < maxShown; i++) {
            PlayerListEntry e = sortedTabEntries.get(i);
            int col = i % cols;
            int row = i / cols;
            float cx = 8f + col * actualCellW;
            float cy = 8f + headerH + row * cellH;
            String rawName = profileName(e);
            boolean isSelf = myName != null && rawName.equalsIgnoreCase(myName);

            String displayName = e.getDisplayName() != null ? e.getDisplayName().getString() : rawName;
            if (displayName.isEmpty()) displayName = rawName;
            if (npOn && mm.nameProtect.maskInTab.isEnabled()) {
                if (isSelf) {
                    displayName = mm.nameProtect.mask(rawName);
                } else if (mm.nameProtect.maskOthers.isEnabled()) {
                    displayName = I18n.tr("Игрок #", "Player #") + (i + 1);
                }
            }

            boolean isFriend = hiFriends && FriendsManager.get() != null
                    && FriendsManager.get().isFriend(rawName);
            if (isFriend) {
                Render2D.drawRoundedRect(vg, cx + 2f, cy + 1f, actualCellW - 4f, cellH - 2f, 5f,
                        AetherPalette.withAlpha(friendCol, 42));
            }

            float textOffset = 8f;
            if (showHeads) {
                boolean hideThisSkin = maskSkin && (isSelf || mm.nameProtect.maskOthers.isEnabled());
                PlayerListEntry skinEntry = hideThisSkin ? null : e;
                engine.textures().drawPlayerHead(engine, mc, skinEntry, cx + 5f, cy + 4f, 14f, 3.5f,
                        palette, displayName);
                textOffset = 23f;
            }

            String gmBadge = null;
            int gmColor = 0;
            if (gmBadges && e.getGameMode() != null) {
                switch (e.getGameMode()) {
                    case SPECTATOR -> {
                        gmBadge = "SPEC";
                        gmColor = 0xFF94A3B8;
                    }
                    case CREATIVE -> {
                        gmBadge = "CREA";
                        gmColor = 0xFFF59E0B;
                    }
                    case ADVENTURE -> {
                        gmBadge = "ADV";
                        gmColor = 0xFFA78BFA;
                    }
                    default -> {
                    }
                }
            }

            float pingReserved = mm.tabList.showPing.isEnabled() ? (pingNum ? 36f : 24f) : 6f;
            float gmReserved = gmBadge != null ? 27f : 0f;
            boolean isSpec = e.getGameMode() == GameMode.SPECTATOR;
            int nameColor = isFriend ? friendCol : (isSpec ? palette.onSurfaceVariant : palette.onSurface);

            Render2D.pushScissor(vg, cx + textOffset - 1f, cy,
                    Math.max(12f, actualCellW - textOffset - pingReserved - gmReserved), cellH);
            Render2D.drawTextBold(vg, displayName, cx + textOffset, cy + cellH * 0.5f, 9.2f,
                    nameColor, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            if (gmBadge != null) {
                float bx = cx + actualCellW - pingReserved - 24f;
                float by = cy + cellH * 0.5f - 5.5f;
                Render2D.drawRoundedRect(vg, bx, by, 22f, 11f, 3f, AetherPalette.withAlpha(gmColor, 38));
                Render2D.drawTextBold(vg, gmBadge, bx + 11f, cy + cellH * 0.5f, 6.8f, gmColor,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }

            if (mm.tabList.showPing.isEnabled()) {
                int ping = Math.max(0, e.getLatency());
                int pingCol = pingColors
                        ? (ping <= 0 ? palette.onSurfaceVariant
                        : (ping < 70 ? 0xFF10B981 : (ping < 150 ? 0xFFFACC15 : (ping < 250 ? 0xFFF97316 : 0xFFEF4444))))
                        : palette.primary;
                if (pingNum) {
                    Render2D.drawTextBold(vg, ping + "ms", cx + actualCellW - 6f, cy + cellH * 0.5f, 8.4f, pingCol,
                            NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                } else {
                    int bars = ping <= 0 ? 4 : (ping < 70 ? 4 : (ping < 150 ? 3 : (ping < 250 ? 2 : 1)));
                    for (int b = 0; b < 4; b++) {
                        float bh = 3.5f + b * 2.0f;
                        int bCol = b < bars ? pingCol : AetherPalette.withAlpha(palette.onSurfaceVariant, 70);
                        Render2D.drawRoundedRect(vg, cx + actualCellW - 20f + b * 3.5f, cy + 15f - bh, 2.2f, bh, 0.8f, bCol);
                    }
                }
            }
        }

        if (!footerLines.isEmpty()) {
            float baseFy = h - footerH + 7f;
            for (int fl = 0; fl < footerLines.size(); fl++) {
                float ly = baseFy + fl * 11.5f;
                Render2D.pushScissor(vg, 10f, ly - 5.5f, w - 20f, 11.5f);
                Render2D.drawText(vg, footerLines.get(fl), w * 0.5f, ly, 8.1f,
                        palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);
            }
        }
        NanoVG.nvgRestore(vg);
    }

    private static void sortTabPlayers(List<PlayerListEntry> list, String sortMode) {
        if ("Пинг".equals(sortMode)) {
            list.sort(Comparator
                    .comparingInt((PlayerListEntry e) -> e.getLatency() <= 0 ? 9999 : e.getLatency())
                    .thenComparing(OverlayHudRenderer::profileName, String.CASE_INSENSITIVE_ORDER));
        } else if ("Алфавит".equals(sortMode)) {
            list.sort(Comparator.comparing(OverlayHudRenderer::profileName, String.CASE_INSENSITIVE_ORDER));
        } else { // "Ваниль (Команда)" — spectators last, listOrder desc, team name, username
            list.sort((a, b) -> {
                boolean specA = a.getGameMode() == GameMode.SPECTATOR;
                boolean specB = b.getGameMode() == GameMode.SPECTATOR;
                if (specA != specB) return specA ? 1 : -1;
                int orderCmp = Integer.compare(b.getListOrder(), a.getListOrder());
                if (orderCmp != 0) return orderCmp;
                Team tA = a.getScoreboardTeam();
                Team tB = b.getScoreboardTeam();
                String tnA = tA != null ? tA.getName() : "";
                String tnB = tB != null ? tB.getName() : "";
                int teamCmp = tnA.compareToIgnoreCase(tnB);
                if (teamCmp != 0) return teamCmp;
                return profileName(a).compareToIgnoreCase(profileName(b));
            });
        }
    }

    private static void collectHeaderFooterLines(
            MinecraftClient mc,
            boolean header,
            boolean maskIp,
            boolean npOn,
            String myName,
            ModuleManager mm,
            int maxLines,
            List<String> out
    ) {
        String raw = readRawTabHeaderFooter(mc, header);
        if (raw == null || raw.isEmpty()) return;
        String[] split = raw.split("\\r?\\n");
        for (String line : split) {
            if (out.size() >= maxLines) break;
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (maskIp) {
                trimmed = CustomScoreboardModule.maskServerDomains(trimmed);
            }
            if (npOn && mm.nameProtect.maskInTab.isEnabled() && myName != null) {
                trimmed = mm.nameProtect.filterText(trimmed, myName);
            }
            out.add(trimmed);
        }
    }

    private static String readRawTabHeaderFooter(MinecraftClient mc, boolean header) {
        try {
            if (mc.inGameHud == null || mc.inGameHud.getPlayerListHud() == null) return null;
            Object tabHud = mc.inGameHud.getPlayerListHud();
            if (!tabHeaderFooterResolved) {
                tabHeaderFooterResolved = true;
                for (Field f : tabHud.getClass().getDeclaredFields()) {
                    if (!Text.class.isAssignableFrom(f.getType())) continue;
                    String fn = f.getName();
                    f.setAccessible(true);
                    if ("field_2153".equals(fn) || "header".equals(fn)) {
                        cachedTabHeaderField = f;
                    } else if ("field_2154".equals(fn) || "footer".equals(fn)) {
                        cachedTabFooterField = f;
                    }
                }
            }
            Field target = header ? cachedTabHeaderField : cachedTabFooterField;
            if (target == null) return null;
            Object val = target.get(tabHud);
            if (val instanceof Text t) {
                String raw = t.getString().trim();
                return raw.isEmpty() ? null : raw;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String profileName(PlayerListEntry entry) {
        if (entry == null) return "?";
        GameProfile profile = entry.getProfile();
        if (profile == null) return "?";
        String name = profile.name();
        return (name != null && !name.isEmpty()) ? name : "?";
    }

    // -------------------------------------------------------------------------
    // 7. CustomHotbarModule (scale, yOffset, palette, cooldowns, attack meter, held title, offhand)
    // -------------------------------------------------------------------------

    void renderCustomHotbar(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float tickDelta,
            float dt
    ) {
        if (mc.player == null) return;
        long vg = engine.handle();
        int sel = mc.player.getInventory().getSelectedSlot();
        if (mm.customHotbar.smoothSlide.isEnabled()) {
            hotbarSlideSlot += (sel - hotbarSlideSlot) * Math.min(1f, dt * mm.customHotbar.slideSpeed.asFloat());
        } else {
            hotbarSlideSlot = sel;
        }

        // Held-item title fade tracking
        ItemStack heldStack = mc.player.getInventory().getStack(sel);
        String curHeldName = heldStack.isEmpty() ? "" : heldStack.getName().getString();
        if (sel != lastHotbarSlot || !curHeldName.equals(lastHeldTitleText)) {
            lastHotbarSlot = sel;
            lastHeldTitleText = curHeldName;
            if (!curHeldName.isEmpty()) {
                heldTitleTimer = 2.2f;
            }
        }
        if (heldTitleTimer > 0f) {
            heldTitleTimer = Math.max(0f, heldTitleTimer - dt);
        }

        // Compact dimensions (36px total height at 1.0x) sit cleanly inside the bottom 22-unit vanilla hotbar band
        // without overlapping vanilla hearts, armor, hunger, or XP bar above it.
        float sc = Math.max(0.7f, Math.min(1.5f, mm.customHotbar.scale.asFloat()));
        float slotW = 29f;
        float slotH = 29f;
        float pad = 3.5f;
        ItemStack off = mc.player.getOffHandStack();
        boolean separateOffhand = mm.customHotbar.leftHandOffhand.isEnabled();
        boolean inlineOffhand = !separateOffhand && !off.isEmpty();

        float inlineExtra = inlineOffhand ? (slotW + 6f) : 0f;
        float w = 9 * slotW + pad * 2f + inlineExtra;
        float h = slotH + pad * 2f;
        float x = (screenW - w * sc) * 0.5f;
        float y = screenH - h * sc - 2.5f + mm.customHotbar.yOffset.asFloat();
        float r = mm.customHotbar.cornerRadius.asFloat();
        int accent = palette.resolvePalette(mm.customHotbar.palette.getValue(),
                mm.customHotbar.accentColor.getValue(), ctx.globalTime, 1.0f);
        String style = mm.customHotbar.style.getValue();
        String hiStyle = mm.customHotbar.highlightStyle.getValue();
        float opacity = mm.customHotbar.opacity.asFloat();
        ItemCooldownManager cdMgr = mc.player.getItemCooldownManager();
        boolean showCd = mm.customHotbar.showCooldowns.isEnabled();

        NanoVG.nvgSave(vg);
        NanoVG.nvgTranslate(vg, x, y);
        NanoVG.nvgScale(vg, sc, sc);

        drawHotbarPanel(engine, vg, 0f, 0f, w, h, r, screenW, screenH, palette, style, opacity, accent);

        float slotsStartX = pad + inlineExtra;
        if (inlineOffhand) {
            drawHotbarSlotContent(engine, mc, palette, off, pad, pad, slotW, slotH,
                    false, "F", accent, cdMgr, showCd, tickDelta);
            Render2D.drawLine(vg, pad + slotW + 3f, pad + 3f, pad + slotW + 3f, h - pad - 3f,
                    1.0f, AetherPalette.withAlpha(palette.outline, 110));
        }

        // Selected slot highlight
        float selX = slotsStartX + hotbarSlideSlot * slotW;
        float selY = pad;
        float innerR = Math.max(3f, r - 3f);
        switch (hiStyle) {
            case "Подчёркивание" -> {
                Render2D.drawRoundedRect(vg, selX + 2f, selY + 2f, slotW - 4f, slotH - 4f, innerR,
                        AetherPalette.withAlpha(accent, 28));
                Render2D.drawRoundedRect(vg, selX + 4f, selY + slotH - 3.2f, slotW - 8f, 2.4f, 1.2f, accent);
            }
            case "Рамка" -> Render2D.drawRoundedOutline(vg, selX + 1.5f, selY + 1.5f, slotW - 3f, slotH - 3f,
                    innerR, 1.5f, AetherPalette.withAlpha(accent, 240));
            case "Свечение" -> {
                Render2D.drawGlowBox(vg, selX + 1.5f, selY + 1.5f, slotW - 3f, slotH - 3f,
                        innerR, 1.8f, AetherPalette.withAlpha(accent, 210));
                Render2D.drawRoundedRect(vg, selX + 1.5f, selY + 1.5f, slotW - 3f, slotH - 3f,
                        innerR, AetherPalette.withAlpha(accent, 44));
            }
            default -> { // "Капсула"
                Render2D.drawRoundedRect(vg, selX + 1.5f, selY + 1.5f, slotW - 3f, slotH - 3f, innerR,
                        AetherPalette.withAlpha(accent, "Минимал".equals(style) ? 48 : 74));
                Render2D.drawRoundedOutline(vg, selX + 1.5f, selY + 1.5f, slotW - 3f, slotH - 3f, innerR,
                        1.25f, AetherPalette.withAlpha(accent, 225));
            }
        }

        for (int i = 0; i < 9; i++) {
            float sx = slotsStartX + i * slotW;
            ItemStack st = mc.player.getInventory().getStack(i);
            drawHotbarSlotContent(engine, mc, palette, st, sx, selY, slotW, slotH, i == sel,
                    mm.customHotbar.showSlotNumbers.isEnabled() ? String.valueOf(i + 1) : null,
                    accent, cdMgr, showCd, tickDelta);
        }

        // Separate offhand glass capsule on the left
        if (separateOffhand && !off.isEmpty()) {
            float offX = -h - 6f;
            drawHotbarPanel(engine, vg, offX, 0f, h, h, r, screenW, screenH, palette, style, opacity, accent);
            drawHotbarSlotContent(engine, mc, palette, off, offX + pad, selY, slotW, slotH,
                    false, "F", accent, cdMgr, showCd, tickDelta);
        }

        // Attack cooldown indicator on the right
        if (mm.customHotbar.showAttackIndicator.isEnabled()) {
            float atkProg = mc.player.getAttackCooldownProgress(tickDelta);
            if (atkProg < 0.99f) {
                float indX = w + 6f;
                float indH = h - 6f;
                float indY = 3f;
                Render2D.drawRoundedRect(vg, indX, indY, 4.5f, indH, 2.25f, 0x66000000);
                float fillH = Math.max(2f, indH * atkProg);
                Render2D.drawRoundedRect(vg, indX, indY + (indH - fillH), 4.5f, fillH, 2.25f, accent);
            }
        }

        // Held item title badge (positioned high enough above XP/status bars or smoothly faded)
        if (mm.customHotbar.showHeldItemTitle.isEnabled() && heldTitleTimer > 0.01f && !lastHeldTitleText.isEmpty()) {
            float titleAlpha = Math.min(1f, heldTitleTimer * 1.8f);
            float tw = Render2D.measureTextBold(vg, lastHeldTitleText, 8.8f) + 14f;
            float th = 16f;
            float tx = (w - tw) * 0.5f;
            float ty = (mc.player.isCreative() || mc.player.isSpectator()) ? -22f : -46f;
            Render2D.drawRoundedRect(vg, tx, ty, tw, th, 5f,
                    AetherPalette.withAlpha(palette.surfaceContainerHigh, Math.round(185f * titleAlpha)));
            Render2D.drawTextBold(vg, lastHeldTitleText, w * 0.5f, ty + th * 0.5f, 8.8f,
                    AetherPalette.withAlpha(palette.onSurface, Math.round(245f * titleAlpha)),
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        }

        NanoVG.nvgRestore(vg);
    }

    private static void drawHotbarPanel(
            NanoVgEngine engine,
            long vg,
            float x, float y, float w, float h, float r,
            float screenW, float screenH,
            AetherPalette palette,
            String style,
            float opacity,
            int accent
    ) {
        if ("Минимал".equals(style)) {
            Render2D.drawRoundedRect(vg, x, y, w, h, r,
                    AetherPalette.withAlpha(palette.surfaceContainer, Math.round(opacity * 235f)));
            Render2D.drawRoundedOutline(vg, x + 0.5f, y + 0.5f, w - 1f, h - 1f,
                    Math.max(0f, r - 0.5f), 0.85f, palette.outline);
        } else {
            Render2D.drawHudGlass(engine, x, y, w, h, r, screenW, screenH, palette, opacity);
            if ("Неон".equals(style)) {
                Render2D.drawGlowBox(vg, x, y, w, h, r, 1.3f, AetherPalette.withAlpha(accent, 195));
            }
        }
    }

    private static void drawHotbarSlotContent(
            NanoVgEngine engine,
            MinecraftClient mc,
            AetherPalette palette,
            ItemStack st,
            float sx, float sy, float slotW, float slotH,
            boolean selected, String badge, int accent,
            ItemCooldownManager cdMgr, boolean showCd, float tickDelta
    ) {
        long vg = engine.handle();
        if (!st.isEmpty()) {
            float iconSz = 16.5f;
            float ix = sx + (slotW - iconSz) * 0.5f;
            float iy = sy + (slotH - iconSz) * 0.5f - (st.isDamageable() && st.getDamage() > 0 ? 1.2f : 0f);
            engine.textures().drawItemIcon(engine, mc, st, ix, iy, iconSz, palette);

            if (showCd && cdMgr != null) {
                float cd = cdMgr.getCooldownProgress(st, tickDelta);
                if (cd > 0.01f) {
                    float cdH = (slotH - 4f) * Math.min(1f, cd);
                    Render2D.drawRoundedRect(vg, sx + 2f, sy + slotH - 2f - cdH, slotW - 4f, cdH, 3f,
                            AetherPalette.withAlpha(0xFF0F172A, 150));
                    Render2D.drawRadialProgressRing(vg, sx + slotW * 0.5f, sy + slotH * 0.5f,
                            6.2f, 1.4f, cd, 0x33FFFFFF, accent);
                }
            }

            if (st.getCount() > 1) {
                Render2D.drawTextBold(vg, String.valueOf(st.getCount()), sx + slotW - 3.5f, sy + slotH - 3.2f, 7.4f,
                        palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_BOTTOM);
            }
            if (st.isDamageable() && st.getMaxDamage() > 0 && st.getDamage() > 0) {
                float dur = Math.max(0f, Math.min(1f, 1f - (float) st.getDamage() / st.getMaxDamage()));
                int dCol = dur > 0.5f ? 0xFF34D399 : (dur > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
                float bw = slotW - 9f;
                Render2D.drawRoundedRect(vg, sx + 4.5f, sy + slotH - 3.8f, bw, 1.8f, 0.9f, 0x88000000);
                Render2D.drawRoundedRect(vg, sx + 4.5f, sy + slotH - 3.8f, bw * dur, 1.8f, 0.9f, dCol);
            }
        }
        if (badge != null) {
            Render2D.drawText(vg, badge, sx + 3.8f, sy + 3.2f, 6.6f,
                    selected ? accent : AetherPalette.withAlpha(palette.onSurfaceVariant, 145),
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_TOP);
        }
    }

    // -------------------------------------------------------------------------
    // 8. Crosshair, Ambience, Vignettes, ColorFilter, MotionBlur, Saturation, HpFocus, AspectRatio
    // -------------------------------------------------------------------------

    void renderCustomCrosshair(
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float screenW,
            float screenH
    ) {
        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f;
        boolean onTarget = mm.crosshair.targetHighlight.isEnabled()
                && mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity;
        int themeCol = palette.resolvePalette(mm.crosshair.palette.getValue(), mm.crosshair.color.getValue(),
                ctx.globalTime, mm.crosshair.rainbowSpeed.asFloat());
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
        if ((isDynamicStyle || mm.crosshair.dynamicSpread.isEnabled()) && mc.player != null) {
            double spd = Math.hypot(mc.player.getX() - mc.player.lastRenderX, mc.player.getZ() - mc.player.lastRenderZ);
            g += (float) Math.min(10.0, spd * (isDynamicStyle ? 26.0 : 20.0));
        }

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
                drawCenterDot(vg, mm, cx, cy, outline, outW, outCol, accent);
            }
            case "Шеврон" -> {
                if (outline) {
                    Render2D.drawLine(vg, cx - sz, cy + sz * 0.6f, cx, cy, thick + outW * 2f, outCol);
                    Render2D.drawLine(vg, cx, cy, cx + sz, cy + sz * 0.6f, thick + outW * 2f, outCol);
                }
                Render2D.drawLine(vg, cx - sz, cy + sz * 0.6f, cx, cy, thick, col);
                Render2D.drawLine(vg, cx, cy, cx + sz, cy + sz * 0.6f, thick, col);
                drawCenterDot(vg, mm, cx, cy, outline, outW, outCol, accent);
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
                drawCenterDot(vg, mm, cx, cy, outline, outW, outCol, accent);
            }
            case "Окружность с перекрестием" -> {
                if (outline) {
                    Render2D.drawRing(vg, cx, cy, sz + g * 0.5f, thick + outW * 2f, outCol);
                    drawCrossArms(vg, cx, cy, g, sz, thick + outW * 2f, outCol);
                }
                Render2D.drawRing(vg, cx, cy, sz + g * 0.5f, thick, AetherPalette.withAlpha(col, 180));
                drawCrossArms(vg, cx, cy, g, sz, thick, col);
                drawCenterDot(vg, mm, cx, cy, outline, outW, outCol, accent);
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
                drawCenterDot(vg, mm, cx, cy, outline, outW, outCol, accent);
            }
            default -> { // "Крест" и "Динамик"
                if (outline) {
                    drawCrossArms(vg, cx, cy, g, sz, thick + outW * 2f, outCol);
                }
                drawCrossArms(vg, cx, cy, g, sz, thick, col);
                drawCenterDot(vg, mm, cx, cy, outline, outW, outCol, accent);
            }
        }

        if (mm.crosshair.cooldownArc.isEnabled() && mc.player != null) {
            float prog = mc.player.getAttackCooldownProgress(0.5f);
            if (prog < 0.99f) {
                float r = sz + g + 3.5f;
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    NVGColor c = NanoVgEngine.argbToNvg(accent, NVGColor.malloc(stack));
                    NanoVG.nvgBeginPath(vg);
                    NanoVG.nvgArc(vg, cx, cy, r, (float) (-Math.PI * 0.5),
                            (float) (-Math.PI * 0.5 + prog * Math.PI * 2.0), NanoVG.NVG_CW);
                    NanoVG.nvgStrokeWidth(vg, 1.6f);
                    NanoVG.nvgStrokeColor(vg, c);
                    NanoVG.nvgStroke(vg);
                }
            }
        }

        if (mm.crosshair.hitmarker.isEnabled()) {
            long elapsed = System.currentTimeMillis() - ctx.hitmarkerTimeMs;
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

    private static void drawCrossArms(long vg, float cx, float cy, float g, float sz, float thick, int col) {
        Render2D.drawLine(vg, cx - g - sz, cy, cx - g, cy, thick, col);
        Render2D.drawLine(vg, cx + g, cy, cx + g + sz, cy, thick, col);
        Render2D.drawLine(vg, cx, cy - g - sz, cx, cy - g, thick, col);
        Render2D.drawLine(vg, cx, cy + g, cx, cy + g + sz, thick, col);
    }

    private static void drawCenterDot(
            long vg, ModuleManager mm, float cx, float cy,
            boolean outline, float outW, int outCol, int accent
    ) {
        if (mm.crosshair.centerDot.isEnabled()) {
            float dotR = mm.crosshair.dotRadius.asFloat();
            if (outline) Render2D.drawCircle(vg, cx, cy, dotR + outW, outCol);
            Render2D.drawCircle(vg, cx, cy, dotR, accent);
        }
    }

    void renderAmbienceOverlays(ModuleManager mm, long vg, float screenW, float screenH) {
        if (mm.ambience.customLightmap.isEnabled()) {
            int toneCol = switch (mm.ambience.lightmapTone.getValue()) {
                case "Теплый / Закатный" -> 0x16FF9E57;
                case "Киберпанк" -> 0x188B5CF6;
                case "Сепия" -> 0x1CC89B62;
                case "Черно-белый" -> 0x1E1A1D24;
                default -> 0x144F8CFF;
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
            VisualRenderer.drawEdgeVignette(vg, screenW, screenH,
                    AetherPalette.withAlpha(mm.ambience.vignetteColor.getValue(),
                            Math.round(mm.ambience.vignetteAlpha.asFloat() * 220f)));
        }
    }

    void renderZoomVignette(ModuleManager mm, long vg, float screenW, float screenH) {
        float prog = mm.zoom.getZoomBlend();
        if (prog <= 0.005f) return;
        float smooth = prog * prog * (3f - 2f * prog);
        int alpha = Math.min(185, Math.round(smooth * 155f));
        VisualRenderer.drawEdgeVignette(vg, screenW, screenH, AetherPalette.withAlpha(0xFF040508, alpha));
    }

    void renderDamageVignette(
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            float dt,
            float screenW,
            float screenH
    ) {
        float hp = mc.player.getHealth();
        if (prevPlayerHealth >= 0f && hp < prevPlayerHealth - 0.1f && mm.damageVignette.onHit.isEnabled()) {
            damageFlash = 1.0f;
        }
        prevPlayerHealth = hp;
        damageFlash = Math.max(0f, damageFlash - dt * 2.4f);

        float lowRatio = 0f;
        float threshold = mm.damageVignette.lowHpThreshold.asFloat();
        if (mm.damageVignette.lowHp.isEnabled() && hp < threshold) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(ctx.globalTime * mm.damageVignette.pulseSpeed.asFloat() * 2.2);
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
            VisualRenderer.drawEdgeVignette(vg, screenW, screenH,
                    AetherPalette.withAlpha(baseCol, Math.min(245, Math.round(strength * modeMul))));
        }
    }

    void renderColorFilter(ModuleManager mm, long vg, float screenW, float screenH) {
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
            VisualRenderer.drawEdgeVignette(vg, screenW, screenH,
                    AetherPalette.withAlpha(0xFF06070B, Math.min(200, Math.round(vig * 210f))));
        }
    }

    void renderMotionBlur(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            float screenW,
            float screenH,
            float dt
    ) {
        if (mc.player == null) return;
        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();
        Vec3d cam = ctx.wts.getCamPos();
        if (Float.isNaN(prevYaw)) {
            prevYaw = yaw;
            prevPitch = pitch;
            prevCamX = cam.x;
            prevCamY = cam.y;
            prevCamZ = cam.z;
            return;
        }
        float dYaw = VisualRenderer.wrapDeg(yaw - prevYaw);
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
                Render2D.drawScreenEdgeGradient(vg, screenW, screenH,
                        AetherPalette.withAlpha(0xFFFF3366, fringeA), true, true);
                Render2D.drawScreenEdgeGradient(vg, screenW, screenH,
                        AetherPalette.withAlpha(0xFF38BDF8, fringeA), true, false);
            }
        }
    }

    void renderSaturationOverlay(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH
    ) {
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
        float baseY = mm.customHotbar.isEnabled()
                ? (screenH - 58f + mm.customHotbar.yOffset.asFloat())
                : (screenH - 52f);
        float baseX = screenW * 0.5f + 8f;
        int satCol = mm.saturationOverlay.color.getValue();

        float satRatio = Math.max(0f, Math.min(1f, sat / 20f));
        float foodRatio = Math.max(0f, Math.min(1f, food / 20f));

        if (showBar || showPreview) {
            Render2D.drawRoundedRect(vg, baseX, baseY, barW, barH, 2.75f,
                    AetherPalette.withAlpha(palette.surfaceContainer, 195));
            Render2D.drawRoundedOutline(vg, baseX, baseY, barW, barH, 2.75f, 0.7f, palette.outline);

            if (foodRatio > 0.01f) {
                Render2D.drawRoundedRect(vg, baseX + 0.5f, baseY + 0.5f, (barW - 1f) * foodRatio, barH - 1f, 2.2f,
                        AetherPalette.withAlpha(0xFF94A3B8, 70));
            }
            if (showBar && satRatio > 0.01f) {
                Render2D.drawRoundedRect(vg, baseX + 0.5f, baseY + 0.5f, (barW - 1f) * satRatio, barH - 1f, 2.2f,
                        AetherPalette.withAlpha(satCol, 225));
            }
            if (showPreview && foodComp != null) {
                float pulse = 0.45f + 0.55f * (float) Math.sin(ctx.globalTime * mm.saturationOverlay.pulseSpeed.asFloat() * 3.0);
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

    void renderHpFocus(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH
    ) {
        if (mc.player == null) return;
        LivingEntity display = null;
        if (mm.hpFocus.showOnTarget.isEnabled()
                && mc.crosshairTarget instanceof EntityHitResult ehr
                && ehr.getEntity() instanceof LivingEntity le && le.isAlive()) {
            display = le;
        } else if (mm.hpFocus.showOwnLowHp.isEnabled()
                && mc.player.getHealth() <= mm.hpFocus.lowHpThreshold.asFloat()) {
            display = mc.player;
        }
        if (display == null) return;

        long vg = engine.handle();
        float miningBump = (mm.blockOverlay.isEnabled()
                && mm.blockOverlay.showBreak.isEnabled()
                && VisualRenderer.readBreakProgress(mc) > 0.01f) ? 18f : 0f;
        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f + mm.hpFocus.offsetY.asFloat() + miningBump;
        float maxHp = Math.max(1f, display.getMaxHealth());
        float hp = Math.max(0f, display.getHealth());
        float ratio = Math.min(1f, hp / maxHp);
        int hpCol = ratio > 0.55f ? 0xFF22C55E : (ratio > 0.25f ? 0xFFF59E0B : 0xFFEF4444);

        if ("Дуга".equals(mm.hpFocus.style.getValue())) {
            float rad = mm.hpFocus.offsetY.asFloat() + miningBump;
            Render2D.drawArc(vg, cx, screenH * 0.5f, rad, 2.5f,
                    (float) (Math.PI * 0.2), (float) (Math.PI * 0.6 * ratio), hpCol);
            Render2D.drawTextBold(vg, String.format(Locale.ROOT, "%.1f", hp), cx, cy + 8f, 8.5f,
                    hpCol, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        } else {
            float pw = 88f;
            float ph = 18f;
            float px = cx - pw * 0.5f;
            Render2D.drawHudGlass(engine, px, cy, pw, ph, ph * 0.5f, screenW, screenH,
                    palette, mm.hpFocus.opacity.asFloat());
            float barW = pw - 34f;
            Render2D.drawRoundedRect(vg, px + 7f, cy + ph * 0.5f - 2.5f, barW, 5f, 2.5f, 0x66000000);
            Render2D.drawRoundedRect(vg, px + 7f, cy + ph * 0.5f - 2.5f, barW * ratio, 5f, 2.5f, hpCol);
            Render2D.drawTextBold(vg, String.format(Locale.ROOT, "%.0f", hp), px + pw - 8f, cy + ph * 0.5f, 8.5f,
                    palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        }
    }

    void renderAspectRatio(
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float screenW,
            float screenH,
            float dt
    ) {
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
                    Render2D.drawGlowBox(vg, 0, barH - 2f, screenW, 4f, 1f, 3f,
                            AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
                Render2D.drawRoundedRect(vg, 0f, screenH - barH, screenW, barH, 0f, barCol);
                if (mm.aspectRatio.frostedBorders.isEnabled()) {
                    Render2D.drawLine(vg, 0, screenH - barH, screenW, screenH - barH, 1.5f, rimCol);
                    Render2D.drawGlowBox(vg, 0, screenH - barH - 2f, screenW, 4f, 1f, 3f,
                            AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
            }
        } else {
            float visibleW = screenH * smoothAspect;
            float barW = (screenW - visibleW) * 0.5f;
            if (barW > 0.5f) {
                Render2D.drawRoundedRect(vg, 0f, 0f, barW, screenH, 0f, barCol);
                if (mm.aspectRatio.frostedBorders.isEnabled()) {
                    Render2D.drawLine(vg, barW, 0, barW, screenH, 1.5f, rimCol);
                    Render2D.drawGlowBox(vg, barW - 2f, 0, 4f, screenH, 1f, 3f,
                            AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
                Render2D.drawRoundedRect(vg, screenW - barW, 0f, barW, screenH, 0f, barCol);
                if (mm.aspectRatio.frostedBorders.isEnabled()) {
                    Render2D.drawLine(vg, screenW - barW, 0, screenW - barW, screenH, 1.5f, rimCol);
                    Render2D.drawGlowBox(vg, screenW - barW - 2f, 0, 4f, screenH, 1f, 3f,
                            AetherPalette.withAlpha(palette.primary, Math.round(40f * barAlpha)));
                }
            }
        }
    }
}
