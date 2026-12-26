package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.gui.Spring;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.module.impl.DurabilityAlertModule;
import dev.aetherclient.client.module.impl.FpsReducerModule;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.impl.NameProtectModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.nanovg.NanoVG;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Multi-state spring-morphing Dynamic Island pill transitioning fluidly across:
 * 1) Alerts (DurabilityAlert active banner, Totem Pop alert, FpsReducer Eco badge)
 * 2) Combat (real target player head via McTextureBridge + smooth HP bar + active Combo badge)
 * 3) Media Playing (live system track + animated equalizer bars + progress underline)
 * 4) Idle (Brand · FPS · Ping · Clock)
 */
public final class DynamicIslandHud extends HudElement {
    private enum IslandState {
        IDLE,
        MEDIA,
        COMBAT,
        ALERT,
        ECO
    }

    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final HudModule hudModule;
    private final Spring widthSpring = new Spring(175f, 22f);
    private final Spring heightSpring = new Spring(190f, 24f);

    private ModuleManager moduleManager;
    private MediaPlayerHud mediaPlayer;
    private ComboCounterHud comboCounter;
    private TargetHudElement targetHud;

    private float smoothCombatHp = 1f;
    private float eqPhaseSec = 0f;
    private float alertPulseSec = 0f;
    private long totemPopAlertUntilMs = 0L;
    private boolean hadOffhandTotem = false;

    private String cachedClock = "00:00";
    private long lastClockUpdateMs = 0L;

    public DynamicIslandHud(HudModule hudModule) {
        super("dynamic_island", "Dynamic Island", 0.500f, 0.018f);
        setTitleEn("Dynamic Island");
        this.hudModule = hudModule;
        this.width = 196f;
        this.height = 26f;
        this.widthSpring.snap(196f);
        this.heightSpring.snap(26f);
    }

    public void setModuleManager(ModuleManager mm) {
        this.moduleManager = mm;
    }

    public void setMediaPlayer(MediaPlayerHud media) {
        this.mediaPlayer = media;
    }

    public void setComboCounter(ComboCounterHud combo) {
        this.comboCounter = combo;
    }

    public void setTargetHud(TargetHudElement target) {
        this.targetHud = target;
    }

    public void onTotemPop() {
        this.totemPopAlertUntilMs = System.currentTimeMillis() + 3200L;
    }

    private ModuleManager resolveModules() {
        if (this.moduleManager != null) return this.moduleManager;
        return AetherClientMain.getInstance() != null ? AetherClientMain.getInstance().getModuleManager() : null;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc != null && mc.player != null) {
            boolean hasTotem = mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
            if (hadOffhandTotem && !hasTotem && mc.player.hurtTime > 0) {
                totemPopAlertUntilMs = System.currentTimeMillis() + 3200L;
            }
            hadOffhandTotem = hasTotem;
        } else {
            hadOffhandTotem = false;
        }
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

    private LivingEntity resolveCombatTarget(MinecraftClient mc) {
        if (targetHud != null) {
            LivingEntity fromHud = targetHud.getDisplayTarget();
            if (fromHud != null && fromHud.isAlive()) {
                return fromHud;
            }
        }
        if (mc != null && mc.crosshairTarget instanceof EntityHitResult ehr
                && ehr.getEntity() instanceof LivingEntity living && living.isAlive()) {
            return living;
        }
        return null;
    }

    private IslandState determineState(MinecraftClient mc, long now) {
        ModuleManager mm = resolveModules();
        if (hudModule.islandShowAlerts.isEnabled()) {
            if (now < totemPopAlertUntilMs) {
                return IslandState.ALERT;
            }
            if (mm != null && mm.durabilityAlert != null && mm.durabilityAlert.hasActiveAlert()) {
                return IslandState.ALERT;
            }
        }
        if (resolveCombatTarget(mc) != null) {
            return IslandState.COMBAT;
        }
        if (hudModule.islandShowAlerts.isEnabled() && mm != null && mm.fpsReducer != null
                && mm.fpsReducer.isEcoActive() && mm.fpsReducer.showEcoBadge.isEnabled()) {
            return IslandState.ECO;
        }
        if (hudModule.islandShowMedia.isEnabled() && mediaPlayer != null && mediaPlayer.isPlaying()) {
            return IslandState.MEDIA;
        }
        return IslandState.IDLE;
    }

    private void updateClockIfNeeded(long now) {
        if (now - lastClockUpdateMs >= 1000L) {
            lastClockUpdateMs = now;
            cachedClock = LocalTime.now().format(CLOCK_FMT);
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleDynamicIsland.asFloat();
        long now = System.currentTimeMillis();
        updateClockIfNeeded(now);
        IslandState state = determineState(mc, now);
        float targetW = switch (state) {
            case ALERT -> 244f;
            case COMBAT -> 242f;
            case MEDIA -> 228f;
            case ECO -> 182f;
            default -> 206f;
        };
        float targetH = switch (state) {
            case COMBAT -> 32f;
            case ALERT, MEDIA -> 29f;
            default -> 26f;
        };
        widthSpring.setTarget(targetW);
        heightSpring.setTarget(targetH);
        this.width = Math.max(120f, widthSpring.getPos());
        this.height = Math.max(22f, heightSpring.getPos());
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        long now = System.currentTimeMillis();
        updateClockIfNeeded(now);
        eqPhaseSec += dt;
        alertPulseSec += dt * 7f;

        IslandState state = determineState(mc, now);
        widthSpring.update(dt);
        heightSpring.update(dt);
        this.width = Math.max(120f, widthSpring.getPos());
        this.height = Math.max(22f, heightSpring.getPos());

        long vg = engine.handle();
        float r = height * 0.5f;

        Render2D.drawHudGlass(engine, x, y, width, height, r, screenW, screenH, palette,
                Math.min(0.94f, hudModule.glassOpacity.asFloat() + 0.12f));

        ModuleManager mm = resolveModules();

        // Subtle state accent outline for Alert / Eco
        if (state == IslandState.ALERT) {
            int warnCol = resolveAlertColor(mm, now, palette);
            float pulse = 0.55f + 0.45f * (float) Math.sin(alertPulseSec);
            Render2D.drawRoundedOutline(vg, x + 0.5f, y + 0.5f, width - 1f, height - 1f, r - 0.5f, 1.1f,
                    AetherPalette.withAlpha(warnCol, Math.round(110f + 95f * pulse)));
        } else if (state == IslandState.ECO) {
            Render2D.drawRoundedOutline(vg, x + 0.5f, y + 0.5f, width - 1f, height - 1f, r - 0.5f, 0.9f,
                    AetherPalette.withAlpha(palette.success, 145));
        }

        Render2D.pushScissor(vg, x + 4f, y, Math.max(0f, width - 8f), height);
        float midY = y + height * 0.5f;

        switch (state) {
            case ALERT -> renderAlertState(vg, mm, palette, x, midY, width, now);
            case COMBAT -> renderCombatState(engine, mc, mm, palette, x, y, width, height, dt);
            case MEDIA -> renderMediaState(vg, palette, x, y, width, height);
            case ECO -> renderEcoState(vg, mm, palette, x, midY, width);
            default -> renderIdleState(mc, vg, palette, x, midY, width);
        }

        Render2D.popScissor(vg);
    }

    private int resolveAlertColor(ModuleManager mm, long now, AetherPalette palette) {
        if (now < totemPopAlertUntilMs) {
            return 0xFFFBBF24;
        }
        if (mm != null && mm.durabilityAlert != null && mm.durabilityAlert.hasActiveAlert()) {
            return mm.durabilityAlert.getActiveAlertColor();
        }
        return palette.danger;
    }

    private void renderAlertState(long vg, ModuleManager mm, AetherPalette palette, float x, float midY, float w, long now) {
        int col = resolveAlertColor(mm, now, palette);
        String msg;
        if (now < totemPopAlertUntilMs) {
            msg = I18n.tr("Тотем сработал! Проверьте левую руку", "Totem Popped! Check offhand");
        } else {
            DurabilityAlertModule da = mm != null ? mm.durabilityAlert : null;
            msg = da != null ? da.getActiveBannerText() : I18n.tr("Внимание!", "Alert!");
        }
        Render2D.drawCircle(vg, x + 14f, midY, 8f, AetherPalette.withAlpha(col, 42));
        Render2D.drawIcon(vg, Render2D.IconType.BELL, x + 14f, midY, 10.5f, col);

        Render2D.pushScissor(vg, x + 26f, midY - 12f, Math.max(10f, w - 36f), 24f);
        Render2D.drawTextBold(vg, msg, x + 26f, midY + 0.3f, 9.0f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
    }

    private void renderEcoState(long vg, ModuleManager mm, AetherPalette palette, float x, float midY, float w) {
        FpsReducerModule eco = mm != null ? mm.fpsReducer : null;
        int cap = eco != null && eco.getCurrentEcoFps() > 0 ? eco.getCurrentEcoFps() : 30;
        Render2D.drawCircle(vg, x + 13f, midY, 3.2f, palette.success);
        String left = I18n.tr("ЭКО РЕЖИМ", "ECO MODE");
        Render2D.drawTextBold(vg, left, x + 21f, midY + 0.3f, 9.0f, palette.success,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, cap + " FPS", x + w - 12f, midY + 0.3f, 9.0f, palette.onSurface,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }

    private void renderMediaState(long vg, AetherPalette palette, float x, float y, float w, float h) {
        float midY = y + h * 0.5f - 1.0f;
        Render2D.drawEqualizerBars(vg, x + 11f, midY - 5.5f, 13f, 11f, 4, eqPhaseSec,
                true, palette.primary, palette.tertiary);

        String title = mediaPlayer != null ? mediaPlayer.getTrackTitle() : "";
        String artist = mediaPlayer != null ? mediaPlayer.getTrackArtist() : "";
        String full = artist.isEmpty() ? title : (title + " — " + artist);

        Render2D.pushScissor(vg, x + 29f, y + 2f, Math.max(10f, w - 41f), h - 6f);
        Render2D.drawTextBold(vg, full, x + 29f, midY + 0.4f, 9.1f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        float prog = mediaPlayer != null ? mediaPlayer.getProgress01() : 0f;
        if (prog > 0.005f) {
            float barX = x + 16f;
            float barW = Math.max(10f, w - 32f);
            float barY = y + h - 3.6f;
            Render2D.drawRoundedRect(vg, barX, barY, barW, 1.8f, 0.9f, AetherPalette.withAlpha(palette.onSurface, 22));
            Render2D.drawRoundedGradient(vg, barX, barY, barW * prog, 1.8f, 0.9f, palette.primary, palette.tertiary, false);
        }
    }

    private void renderCombatState(
            NanoVgEngine engine, MinecraftClient mc, ModuleManager mm, AetherPalette palette,
            float x, float y, float w, float h, float dt
    ) {
        LivingEntity target = resolveCombatTarget(mc);
        if (target == null) return;
        long vg = engine.handle();

        float maxHp = Math.max(1f, target.getMaxHealth());
        float hpRatio = Math.max(0f, Math.min(1f, target.getHealth() / maxHp));
        smoothCombatHp += (hpRatio - smoothCombatHp) * Math.min(1f, dt * 14f);
        float hurtFlash = Math.min(1f, target.hurtTime / 10f);

        String name = target.getName().getString();
        boolean hideSkin = false;
        NameProtectModule np = mm != null ? mm.nameProtect : null;
        if (target instanceof PlayerEntity && np != null && np.isEnabled() && np.maskInTargetHud.isEnabled()) {
            if (target == mc.player || np.maskOthers.isEnabled()) {
                name = np.mask(name);
                hideSkin = np.maskSkin.isEnabled();
            }
        }

        float avSz = 20f;
        float avX = x + 7f;
        float avY = y + (h - avSz) * 0.5f;
        AbstractClientPlayerEntity playerRef = (!hideSkin && target instanceof AbstractClientPlayerEntity acp) ? acp : null;
        engine.textures().drawPlayerHead(engine, mc, playerRef, avX, avY, avSz, 6f, hurtFlash, palette, name);

        int combo = comboCounter != null ? comboCounter.getComboCount() : 0;
        String rightBadge = combo > 1
                ? (combo + "x · " + Math.round(smoothCombatHp * 100f) + "%")
                : String.format(Locale.ROOT, "%.1f HP", target.getHealth());
        float rightW = Render2D.measureTextBold(vg, rightBadge, 8.6f);

        float textX = avX + avSz + 7f;
        float barW = Math.max(36f, w - (textX - x) - 11f);
        Render2D.pushScissor(vg, textX, y + 3f, Math.max(16f, barW - rightW - 6f), 15f);
        Render2D.drawTextBold(vg, name, textX, y + 10.5f, 9.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        int hpCol = smoothCombatHp > 0.55f ? 0xFF34D399 : (smoothCombatHp > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
        Render2D.drawTextBold(vg, rightBadge, x + w - 11f, y + 10.5f, 8.6f, combo > 1 ? palette.primary : hpCol,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        float barY = y + h - 8.5f;
        Render2D.drawRoundedRect(vg, textX, barY, barW, 3.4f, 1.7f, AetherPalette.withAlpha(palette.onSurface, 28));
        if (smoothCombatHp > 0.005f) {
            Render2D.drawRoundedGradient(vg, textX, barY, Math.max(3.4f, barW * smoothCombatHp), 3.4f, 1.7f,
                    palette.primary, hpCol, false);
        }
    }

    private void renderIdleState(MinecraftClient mc, long vg, AetherPalette palette, float x, float midY, float w) {
        Render2D.drawCircle(vg, x + 12.5f, midY, 3.0f, palette.primary);

        int fps = mc != null ? mc.getCurrentFps() : 0;
        int ping = -1;
        if (mc != null && mc.player != null && mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }

        String left = "Aether · " + fps + " FPS";
        Render2D.drawTextBold(vg, left, x + 20.5f, midY + 0.3f, 9.2f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        String right = ping >= 0 ? (ping + "ms · " + cachedClock) : cachedClock;
        Render2D.drawText(vg, right, x + w - 11.5f, midY + 0.3f, 8.8f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
    }
}
