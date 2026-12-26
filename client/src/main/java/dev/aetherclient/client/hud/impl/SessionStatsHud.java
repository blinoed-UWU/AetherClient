package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.nanovg.NanoVG;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Liquid Glass session telemetry card tracking playtime, distance traveled, and optional
 * PvP/gameplay combat metrics (Kills, Deaths, K/D ratio, Totems Popped, Blocks Mined, Avg FPS).
 */
public final class SessionStatsHud extends HudElement {
    private static final long KILL_ATTRIBUTION_WINDOW_MS = 6000L;

    private static final class AttackedTarget {
        final LivingEntity entity;
        long lastHitMs;

        AttackedTarget(LivingEntity entity, long lastHitMs) {
            this.entity = entity;
            this.lastHitMs = lastHitMs;
        }
    }

    private final HudModule hudModule;
    private final long sessionStartMs = System.currentTimeMillis();
    private final Map<Integer, AttackedTarget> recentTargets = new HashMap<>();

    private Object lastWorld;
    private double totalDistance = 0.0;
    private double lastX = Double.NaN;
    private double lastZ = Double.NaN;
    private boolean tickedThisSession = false;

    private int kills = 0;
    private int deaths = 0;
    private int totemsPopped = 0;
    private int blocksMined = 0;
    private boolean wasDead = false;
    private long lastTotemPopMs = 0L;

    // Real-time block break watcher
    private BlockPos watchedBreakPos = null;
    private boolean watchedWasSolid = false;

    // Cumulative average FPS
    private long fpsAccum = 0L;
    private long fpsSamples = 0L;

    public SessionStatsHud(HudModule hudModule) {
        super("session_stats", "Статистика сессии", 0.012f, 0.225f);
        setTitleEn("Session Stats");
        this.hudModule = hudModule;
        this.width = 160f;
        this.height = 46f;
    }

    public void onAttackEntity(Entity e) {
        if (e instanceof LivingEntity living && living.isAlive()) {
            long now = System.currentTimeMillis();
            AttackedTarget existing = recentTargets.get(living.getId());
            if (existing != null) {
                existing.lastHitMs = now;
            } else {
                recentTargets.put(living.getId(), new AttackedTarget(living, now));
            }
        }
    }

    public void onTotemPop() {
        long now = System.currentTimeMillis();
        if (now - lastTotemPopMs >= 250L) {
            lastTotemPopMs = now;
            totemsPopped++;
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        tickedThisSession = true;
        if (mc == null) {
            return;
        }
        int curFps = mc.getCurrentFps();
        if (curFps > 0) {
            fpsAccum += curFps;
            fpsSamples++;
        }

        if (mc.world == null || mc.player == null) {
            lastWorld = null;
            lastX = Double.NaN;
            lastZ = Double.NaN;
            watchedBreakPos = null;
            watchedWasSolid = false;
            recentTargets.clear();
            return;
        }

        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            lastX = mc.player.getX();
            lastZ = mc.player.getZ();
            wasDead = mc.player.isDead() || mc.player.getHealth() <= 0f;
            watchedBreakPos = null;
            watchedWasSolid = false;
            recentTargets.clear();
            return;
        }

        // Distance tracking
        double px = mc.player.getX();
        double pz = mc.player.getZ();
        if (!Double.isNaN(lastX)) {
            double d = Math.hypot(px - lastX, pz - lastZ);
            if (Double.isFinite(d) && d < 12.0) {
                totalDistance += d;
            }
        }
        lastX = px;
        lastZ = pz;

        // Local player death edge detection
        boolean deadNow = mc.player.isDead() || mc.player.getHealth() <= 0f;
        if (deadNow && !wasDead) {
            deaths++;
        }
        wasDead = deadNow;

        // Attacked entity kill confirmation
        if (!recentTargets.isEmpty()) {
            long now = System.currentTimeMillis();
            Iterator<Map.Entry<Integer, AttackedTarget>> it = recentTargets.entrySet().iterator();
            while (it.hasNext()) {
                AttackedTarget target = it.next().getValue();
                if (!target.entity.isAlive() || target.entity.getHealth() <= 0f) {
                    kills++;
                    it.remove();
                } else if (now - target.lastHitMs > KILL_ATTRIBUTION_WINDOW_MS) {
                    it.remove();
                }
            }
        }

        // Real-time mined block detection
        if (watchedBreakPos != null && watchedWasSolid) {
            BlockState after = mc.world.getBlockState(watchedBreakPos);
            if (after != null && after.isAir()) {
                blocksMined++;
                watchedBreakPos = null;
                watchedWasSolid = false;
            }
        }
        boolean mining = (mc.interactionManager != null && mc.interactionManager.isBreakingBlock())
                || (mc.options != null && mc.options.attackKey.isPressed());
        if (mining && mc.crosshairTarget instanceof BlockHitResult bhr) {
            BlockPos pos = bhr.getBlockPos();
            BlockState st = mc.world.getBlockState(pos);
            if (st != null && !st.isAir()) {
                watchedBreakPos = pos.toImmutable();
                watchedWasSolid = true;
            }
        } else if (!mining) {
            watchedBreakPos = null;
            watchedWasSolid = false;
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.sessionStats.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.sessionStats.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleSessionStats;
    }

    private float computeHeight() {
        return hudModule.sessionShowCombat.isEnabled() ? 98f : 46f;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleSessionStats.asFloat();
        if (!tickedThisSession && mc != null && mc.player != null) {
            double px = mc.player.getX();
            double pz = mc.player.getZ();
            if (!Double.isNaN(lastX)) {
                double d = Math.hypot(px - lastX, pz - lastZ);
                if (d < 12.0) totalDistance += d;
            }
            lastX = px;
            lastZ = pz;
        }
        this.width = hudModule.sessionShowCombat.isEnabled() ? 168f : 148f;
        this.height = computeHeight();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        boolean showCombat = hudModule.sessionShowCombat.isEnabled();
        this.width = showCombat ? 168f : 148f;
        this.height = computeHeight();

        long vg = engine.handle();
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        long sec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        String timeStr = h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
        String distStr = totalDistance >= 1000.0
                ? String.format(Locale.ROOT, "%.2f km", totalDistance / 1000.0)
                : String.format(Locale.ROOT, "%.0f m", totalDistance);

        // Header row: Session Time
        Render2D.drawTextBold(vg, I18n.tr("Сессия", "Session"), x + 10f, y + 13.5f, 9.4f, palette.primary,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, timeStr, x + width - 10f, y + 13.5f, 9.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        // Row 2: Distance
        drawStatRow(vg, palette, x, y + 30.5f, width, I18n.tr("Пройдено", "Distance"), distStr, palette.onSurface);

        if (!showCombat) {
            return;
        }

        Render2D.drawLine(vg, x + 9f, y + 40.5f, x + width - 9f, y + 40.5f, 0.7f,
                AetherPalette.withAlpha(palette.outline, 80));

        double kdRatio = deaths == 0 ? kills : ((double) kills / deaths);
        String kdStr = String.format(Locale.ROOT, "%d / %d (%.2f)", kills, deaths, kdRatio);
        drawStatRow(vg, palette, x, y + 50f, width, "K / D", kdStr, kills > deaths ? palette.success : palette.onSurface);

        drawStatRow(vg, palette, x, y + 64f, width,
                I18n.tr("Тотемы", "Totems"), Integer.toString(totemsPopped),
                totemsPopped > 0 ? 0xFFFBBF24 : palette.onSurface);

        drawStatRow(vg, palette, x, y + 78f, width,
                I18n.tr("Блоки", "Mined"), Integer.toString(blocksMined), palette.onSurface);

        int avgFps = fpsSamples > 0L
                ? (int) Math.round(fpsAccum / (double) fpsSamples)
                : (mc != null ? mc.getCurrentFps() : 0);
        drawStatRow(vg, palette, x, y + 91f, width,
                I18n.tr("Сред. FPS", "Avg FPS"), avgFps + " FPS", palette.tertiary);
    }

    private static void drawStatRow(
            long vg, AetherPalette palette,
            float x, float cy, float width,
            String label, String value, int valueCol
    ) {
        Render2D.drawText(vg, label, x + 10f, cy, 8.6f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, value, x + width - 10f, cy, 8.8f, valueCol,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }
}
