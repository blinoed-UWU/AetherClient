package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tracks 1.21 PvP item cooldowns (Wind Charge, Mace, Chorus Fruit, Shield, Goat Horn,
 * Ender Pearl, Golden Apple, Enchanted Golden Apple, Totem of Undying + any active inventory
 * item on cooldown) with real {@code McTextureBridge} icons, radial progress rings or linear bars,
 * dynamic remaining-second estimation ({@code 1.4s}), and smooth cached snapshot fade-out.
 */
public final class CooldownsHud extends HudElement {
    private static final int MAX_DISPLAY = 8;

    private record TrackedCooldown(Item item, String nameRu, String nameEn, int color, float defaultDurationSec) {}

    private static final class CooldownRateTracker {
        float anchorProgress;
        long anchorTimeMs;
        float estimatedDurationSec;
    }

    private static final class ActiveCd {
        ItemStack stack;
        String label = "";
        String timeStr = "0.0s";
        float progress = 0f;
        int color = 0xFF38BDF8;
        float measuredWidth = 64f;
    }

    private static List<TrackedCooldown> tracked;

    private static List<TrackedCooldown> getTracked() {
        if (tracked == null) {
            tracked = List.of(
                    new TrackedCooldown(Items.ENDER_PEARL, "Жемчуг", "Pearl", 0xFF38BDF8, 1.0f),
                    new TrackedCooldown(Items.WIND_CHARGE, "Ветер", "Wind", 0xFFCBD5E1, 0.5f),
                    new TrackedCooldown(Items.MACE, "Булава", "Mace", 0xFFF97316, 1.5f),
                    new TrackedCooldown(Items.SHIELD, "Щит", "Shield", 0xFF94A3B8, 5.0f),
                    new TrackedCooldown(Items.CHORUS_FRUIT, "Хорус", "Chorus", 0xFFC084FC, 1.0f),
                    new TrackedCooldown(Items.GOLDEN_APPLE, "Яблоко", "GApple", 0xFFFBBF24, 1.0f),
                    new TrackedCooldown(Items.ENCHANTED_GOLDEN_APPLE, "Чарка", "EGApple", 0xFFD946EF, 1.0f),
                    new TrackedCooldown(Items.TOTEM_OF_UNDYING, "Тотем", "Totem", 0xFF34D399, 1.5f),
                    new TrackedCooldown(Items.GOAT_HORN, "Рог", "Horn", 0xFFF59E0B, 7.0f)
            );
        }
        return tracked;
    }

    private final HudModule hudModule;
    private final ActiveCd[] livePool = new ActiveCd[MAX_DISPLAY];
    private final ActiveCd[] snapshotPool = new ActiveCd[MAX_DISPLAY];
    private final List<ActiveCd> activeList = new ArrayList<>(MAX_DISPLAY);
    private final List<ActiveCd> snapshotList = new ArrayList<>(MAX_DISPLAY);
    private final Map<Identifier, CooldownRateTracker> rateTrackers = new HashMap<>();
    private final Set<Identifier> seenGroups = new HashSet<>();

    private long preparedFrameId = -1L;

    public CooldownsHud(HudModule hudModule) {
        super("cooldowns", "Кулдауны предметов", 0.500f, 0.800f);
        setTitleEn("Item Cooldowns");
        this.hudModule = hudModule;
        this.width = 156f;
        this.height = 38f;
        for (int i = 0; i < MAX_DISPLAY; i++) {
            livePool[i] = new ActiveCd();
            snapshotPool[i] = new ActiveCd();
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.cooldowns.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.cooldowns.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleCooldowns;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (mc == null || mc.player == null) return false;
        ItemCooldownManager mgr = mc.player.getItemCooldownManager();
        float tickDelta = mc.getRenderTickCounter() != null ? mc.getRenderTickCounter().getTickProgress(true) : 0f;
        for (TrackedCooldown t : getTracked()) {
            if (mgr.getCooldownProgress(t.item().getDefaultStack(), tickDelta) > 0.001f) {
                return true;
            }
        }
        PlayerInventory inv = mc.player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack st = inv.getStack(i);
            if (!st.isEmpty() && mgr.isCoolingDown(st)) {
                return true;
            }
        }
        ItemStack off = mc.player.getOffHandStack();
        return !off.isEmpty() && mgr.isCoolingDown(off);
    }

    private float estimateRemainingSeconds(Identifier group, float progress, float fallbackDurationSec, long nowMs) {
        if (group == null) {
            return Math.max(0.05f, progress * fallbackDurationSec);
        }
        CooldownRateTracker tr = rateTrackers.get(group);
        if (tr == null) {
            tr = new CooldownRateTracker();
            tr.anchorProgress = progress;
            tr.anchorTimeMs = nowMs;
            tr.estimatedDurationSec = fallbackDurationSec;
            rateTrackers.put(group, tr);
            return Math.max(0.05f, progress * fallbackDurationSec);
        }
        // Cooldown refreshed or jumped upward
        if (progress > tr.anchorProgress + 0.01f || (nowMs - tr.anchorTimeMs) > 60_000L) {
            tr.anchorProgress = progress;
            tr.anchorTimeMs = nowMs;
            tr.estimatedDurationSec = fallbackDurationSec;
            return Math.max(0.05f, progress * tr.estimatedDurationSec);
        }
        long dtMs = nowMs - tr.anchorTimeMs;
        float dp = tr.anchorProgress - progress;
        if (dtMs >= 60L && dp >= 0.008f) {
            float measuredDur = (dtMs / 1000f) / dp;
            if (Float.isFinite(measuredDur) && measuredDur >= 0.2f && measuredDur <= 300f) {
                tr.estimatedDurationSec = measuredDur;
            }
        }
        return Math.max(0.05f, progress * tr.estimatedDurationSec);
    }

    private void collectAndMeasure(MinecraftClient mc, long vg) {
        activeList.clear();
        seenGroups.clear();
        boolean radial = hudModule.cooldownsRadialRing.isEnabled();
        long nowMs = System.currentTimeMillis();

        if (mc != null && mc.player != null) {
            ItemCooldownManager mgr = mc.player.getItemCooldownManager();
            float tickDelta = mc.getRenderTickCounter() != null ? mc.getRenderTickCounter().getTickProgress(true) : 0f;
            int idx = 0;

            for (TrackedCooldown t : getTracked()) {
                ItemStack def = t.item().getDefaultStack();
                float cd = mgr.getCooldownProgress(def, tickDelta);
                if (cd > 0.001f) {
                    Identifier group = mgr.getGroup(def);
                    if (group != null) seenGroups.add(group);
                    float remSec = estimateRemainingSeconds(group, cd, t.defaultDurationSec(), nowMs);
                    populateEntry(vg, livePool[idx++], def, I18n.tr(t.nameRu(), t.nameEn()), cd, remSec, t.color(), radial);
                    activeList.add(livePool[idx - 1]);
                    if (idx >= MAX_DISPLAY) break;
                }
            }

            // Catch any other active cooldown item in main inventory or offhand
            if (idx < MAX_DISPLAY) {
                PlayerInventory inv = mc.player.getInventory();
                for (int slot = 0; slot <= 36 && idx < MAX_DISPLAY; slot++) {
                    ItemStack st = slot < 36 ? inv.getStack(slot) : mc.player.getOffHandStack();
                    if (st == null || st.isEmpty()) continue;
                    float cd = mgr.getCooldownProgress(st, tickDelta);
                    if (cd <= 0.001f) continue;
                    Identifier group = mgr.getGroup(st);
                    if (group != null && !seenGroups.add(group)) continue;
                    String rawName = st.getItem().getName().getString();
                    String shortName = rawName.length() > 11 ? rawName.substring(0, 10) + "…" : rawName;
                    float remSec = estimateRemainingSeconds(group, cd, 2.0f, nowMs);
                    populateEntry(vg, livePool[idx++], st, shortName, cd, remSec, 0xFF60A5FA, radial);
                    activeList.add(livePool[idx - 1]);
                }
            }

            if (activeList.isEmpty() && !rateTrackers.isEmpty()) {
                rateTrackers.clear();
            }
        }

        if (!activeList.isEmpty()) {
            snapshotList.clear();
            for (int i = 0; i < activeList.size(); i++) {
                ActiveCd src = activeList.get(i);
                ActiveCd dst = snapshotPool[i];
                dst.stack = src.stack;
                dst.label = src.label;
                dst.timeStr = src.timeStr;
                dst.progress = src.progress;
                dst.color = src.color;
                dst.measuredWidth = src.measuredWidth;
                snapshotList.add(dst);
            }
        }
    }

    private List<ActiveCd> buildSampleEntries(MinecraftClient mc, long vg) {
        activeList.clear();
        boolean radial = hudModule.cooldownsRadialRing.isEnabled();
        ItemStack pearl = mc != null ? Items.ENDER_PEARL.getDefaultStack() : null;
        ItemStack wind = mc != null ? Items.WIND_CHARGE.getDefaultStack() : null;
        populateEntry(vg, livePool[0], pearl,
                I18n.tr("Жемчуг", "Pearl"), 0.68f, 1.4f, 0xFF38BDF8, radial);
        activeList.add(livePool[0]);
        populateEntry(vg, livePool[1], wind,
                I18n.tr("Ветер", "Wind"), 0.42f, 0.3f, 0xFFCBD5E1, radial);
        activeList.add(livePool[1]);
        return activeList;
    }

    private static void populateEntry(
            long vg, ActiveCd dst, ItemStack stack, String label,
            float progress, float remSec, int color, boolean radial
    ) {
        dst.stack = stack;
        dst.label = label;
        dst.progress = Math.max(0f, Math.min(1f, progress));
        dst.timeStr = String.format(Locale.ROOT, "%.1f%s", remSec, I18n.tr("с", "s"));
        dst.color = color;
        float labelW = Render2D.measureTextBold(vg, dst.label, 8.8f);
        float timeW = Render2D.measureTextBold(vg, dst.timeStr, 8.0f);
        if (radial) {
            dst.measuredWidth = 27f + Math.max(Math.max(labelW, timeW), 26f) + 12f;
        } else {
            dst.measuredWidth = 22f + Math.max(labelW + timeW + 10f, 52f) + 10f;
        }
    }

    private void applyDimensions(List<ActiveCd> list) {
        float totalW = 10f;
        for (int i = 0; i < list.size(); i++) {
            totalW += list.get(i).measuredWidth + (i > 0 ? 4f : 0f);
        }
        this.width = Math.max(96f, totalW);
        this.height = 38f;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleCooldowns.asFloat();
        long vg = engine.handle();
        collectAndMeasure(mc, vg);
        List<ActiveCd> sizing;
        if (!activeList.isEmpty()) {
            sizing = activeList;
        } else if (!snapshotList.isEmpty() && enterAnim > 0.005f) {
            sizing = snapshotList;
        } else {
            sizing = buildSampleEntries(mc, vg);
            activeList.clear();
        }
        applyDimensions(sizing);
        preparedFrameId = AetherClientMain.getCurrentFrameId();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        long vg = engine.handle();
        long frameId = AetherClientMain.getCurrentFrameId();
        if (preparedFrameId != frameId) {
            collectAndMeasure(mc, vg);
        }

        List<ActiveCd> drawList = activeList;
        if (drawList.isEmpty()) {
            if (editMode) {
                drawList = buildSampleEntries(mc, vg);
            } else if (!snapshotList.isEmpty() && enterAnim > 0.002f) {
                drawList = snapshotList;
                if (enterAnim <= 0.01f) {
                    snapshotList.clear();
                }
            } else {
                snapshotList.clear();
                return;
            }
        }

        applyDimensions(drawList);
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        boolean radial = hudModule.cooldownsRadialRing.isEnabled();
        float curX = x + 6f;
        float centerY = y + height * 0.5f;

        for (ActiveCd cd : drawList) {
            if (radial) {
                float rad = 11.8f;
                float cx = curX + rad + 2f;
                Render2D.drawRadialProgressRing(vg, cx, centerY, rad, 2.3f, cd.progress,
                        AetherPalette.withAlpha(palette.onSurface, 28), cd.color, true);
                if (cd.stack != null) {
                    engine.textures().drawItemIcon(engine, mc, cd.stack, cx - 7f, centerY - 7f, 14f, palette);
                } else {
                    Render2D.drawIcon(vg, Render2D.IconType.SPARKLES, cx, centerY, 11f, cd.color);
                }

                float textX = cx + rad + 5.5f;
                Render2D.drawTextBold(vg, cd.label, textX, centerY - 4.8f, 8.8f, palette.onSurface,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawTextBold(vg, cd.timeStr, textX, centerY + 5.4f, 8.0f, cd.color,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            } else {
                float cardW = cd.measuredWidth - 2f;
                Render2D.drawRoundedRect(vg, curX, y + 4.5f, cardW, height - 9f, 6f,
                        AetherPalette.withAlpha(palette.onSurface, 14));
                if (cd.stack != null) {
                    engine.textures().drawItemIcon(engine, mc, cd.stack, curX + 4.5f, centerY - 7.5f, 15f, palette);
                } else {
                    Render2D.drawIcon(vg, Render2D.IconType.SPARKLES, curX + 12f, centerY, 11f, cd.color);
                }

                float tx = curX + 23f;
                float barW = Math.max(24f, cardW - 28f);
                Render2D.drawTextBold(vg, cd.label, tx, centerY - 4.8f, 8.6f, palette.onSurface,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.drawTextBold(vg, cd.timeStr, curX + cardW - 5f, centerY - 4.8f, 8.0f, cd.color,
                        NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

                float barY = centerY + 5.2f;
                Render2D.drawRoundedRect(vg, tx, barY, barW, 2.6f, 1.3f, AetherPalette.withAlpha(palette.onSurface, 28));
                Render2D.drawRoundedRect(vg, tx, barY, Math.max(2.6f, barW * cd.progress), 2.6f, 1.3f, cd.color);
            }
            curX += cd.measuredWidth + 4f;
        }
    }
}
