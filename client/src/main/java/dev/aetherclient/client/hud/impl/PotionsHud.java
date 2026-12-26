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
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

/**
 * Status effects HUD supporting vertical List and horizontal Compact Strip modes,
 * optional ambient/beacon hiding, tinted effect icon badges, blinking <10s expiry alerts,
 * zero duplicate per-frame measurement, and smooth cached snapshot fade-out.
 */
public final class PotionsHud extends HudElement {
    private static final int MAX_ROWS = 8;

    private static final class PotionRow {
        RegistryEntry<StatusEffect> effect;
        String name = "";
        String shortAmp = "";
        String time = "";
        int color = 0xFF38BDF8;
        boolean low = false;
        float measuredListW = 0f;
        float measuredChipW = 0f;
    }

    private final HudModule hudModule;
    private final PotionRow[] livePool = new PotionRow[MAX_ROWS];
    private final PotionRow[] snapshotPool = new PotionRow[MAX_ROWS];
    private final List<PotionRow> liveRows = new ArrayList<>(MAX_ROWS);
    private final List<PotionRow> snapshotRows = new ArrayList<>(MAX_ROWS);

    private float pulsePhase = 0f;
    private long preparedFrameId = -1L;

    public PotionsHud(HudModule hudModule) {
        super("potions", "Эффекты зелий", 0.988f, 0.520f);
        setTitleEn("Potions");
        this.hudModule = hudModule;
        this.width = 154f;
        this.height = 54f;
        for (int i = 0; i < MAX_ROWS; i++) {
            livePool[i] = new PotionRow();
            snapshotPool[i] = new PotionRow();
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.potions.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.potions.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scalePotions;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (mc == null || mc.player == null) return false;
        boolean hideAmbient = hudModule.potionsHideAmbient.isEnabled();
        for (StatusEffectInstance inst : mc.player.getStatusEffects()) {
            if (hideAmbient && inst.isAmbient()) continue;
            return true;
        }
        return false;
    }

    private void collectAndMeasure(MinecraftClient mc, long vg) {
        liveRows.clear();
        boolean hideAmbient = hudModule.potionsHideAmbient.isEnabled();
        if (mc != null && mc.player != null) {
            int idx = 0;
            for (StatusEffectInstance inst : mc.player.getStatusEffects()) {
                if (hideAmbient && inst.isAmbient()) continue;
                PotionRow r = livePool[idx++];
                r.effect = inst.getEffectType();
                String baseName = r.effect.value().getName().getString();
                int amp = inst.getAmplifier();
                r.name = amp > 0 ? (baseName + " " + (amp + 1)) : baseName;
                r.shortAmp = amp > 0 ? Integer.toString(amp + 1) : "";
                int dur = inst.getDuration();
                if (dur < 0 || dur >= 20 * 3600) {
                    r.time = "∞";
                    r.low = false;
                } else {
                    int sec = Math.max(0, dur / 20);
                    r.time = String.format("%d:%02d", sec / 60, sec % 60);
                    r.low = sec <= 10;
                }
                r.color = 0xFF000000 | (r.effect.value().getColor() & 0xFFFFFF);
                measureRow(vg, r);
                liveRows.add(r);
                if (idx >= MAX_ROWS) break;
            }
        }
        if (!liveRows.isEmpty()) {
            snapshotRows.clear();
            for (int i = 0; i < liveRows.size(); i++) {
                PotionRow src = liveRows.get(i);
                PotionRow dst = snapshotPool[i];
                dst.effect = src.effect;
                dst.name = src.name;
                dst.shortAmp = src.shortAmp;
                dst.time = src.time;
                dst.color = src.color;
                dst.low = src.low;
                dst.measuredListW = src.measuredListW;
                dst.measuredChipW = src.measuredChipW;
                snapshotRows.add(dst);
            }
        }
    }

    private List<PotionRow> buildSampleRows(long vg) {
        liveRows.clear();
        PotionRow r1 = livePool[0];
        r1.effect = null;
        r1.name = I18n.tr("Скорость 2", "Speed 2");
        r1.shortAmp = "2";
        r1.time = "1:24";
        r1.color = 0xFF38BDF8;
        r1.low = false;
        measureRow(vg, r1);
        liveRows.add(r1);

        PotionRow r2 = livePool[1];
        r2.effect = null;
        r2.name = I18n.tr("Сила", "Strength");
        r2.shortAmp = "";
        r2.time = "0:08";
        r2.color = 0xFFF43F5E;
        r2.low = true;
        measureRow(vg, r2);
        liveRows.add(r2);
        return liveRows;
    }

    private static void measureRow(long vg, PotionRow r) {
        r.measuredListW = 30f + Render2D.measureTextBold(vg, r.name, 9.5f)
                + Render2D.measureTextBold(vg, r.time, 9.2f) + 20f;
        float timeW = Render2D.measureTextBold(vg, r.time, 8.2f);
        r.measuredChipW = 24f + Math.max(20f, timeW) + 9f;
    }

    private void applyDimensions(List<PotionRow> rows) {
        boolean compactStrip = "Компактная полоса".equals(hudModule.potionsLayout.getValue());
        if (compactStrip) {
            float totalW = 10f;
            for (int i = 0; i < rows.size(); i++) {
                totalW += rows.get(i).measuredChipW + (i > 0 ? 4.5f : 0f);
            }
            this.width = Math.max(76f, totalW);
            this.height = 30f;
        } else {
            float maxW = 132f;
            for (PotionRow row : rows) {
                if (row.measuredListW > maxW) maxW = row.measuredListW;
            }
            this.width = Math.min(218f, maxW);
            this.height = Math.max(28f, 10f + rows.size() * 20f);
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scalePotions.asFloat();
        long vg = engine.handle();
        collectAndMeasure(mc, vg);
        List<PotionRow> sizingRows;
        if (!liveRows.isEmpty()) {
            sizingRows = liveRows;
        } else if (!snapshotRows.isEmpty() && enterAnim > 0.005f) {
            sizingRows = snapshotRows;
        } else {
            sizingRows = buildSampleRows(vg);
            liveRows.clear();
        }
        applyDimensions(sizingRows);
        preparedFrameId = AetherClientMain.getCurrentFrameId();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        pulsePhase += dt * 8.0f;
        long vg = engine.handle();
        long frameId = AetherClientMain.getCurrentFrameId();
        if (preparedFrameId != frameId) {
            collectAndMeasure(mc, vg);
        }

        List<PotionRow> drawRows = liveRows;
        if (drawRows.isEmpty()) {
            if (editMode) {
                drawRows = buildSampleRows(vg);
            } else if (!snapshotRows.isEmpty() && enterAnim > 0.002f) {
                drawRows = snapshotRows;
                if (enterAnim <= 0.01f) {
                    snapshotRows.clear();
                }
            } else {
                snapshotRows.clear();
                return;
            }
        }

        applyDimensions(drawRows);
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        float blink = 0.5f + 0.5f * (float) Math.sin(pulsePhase);
        boolean compactStrip = "Компактная полоса".equals(hudModule.potionsLayout.getValue());

        if (compactStrip) {
            float cx = x + 5f;
            float chipY = y + 4f;
            float chipH = height - 8f;
            for (PotionRow row : drawRows) {
                float cw = row.measuredChipW;
                int bg = row.low
                        ? AetherPalette.withAlpha(0xFFEF4444, Math.round(20f + 35f * blink))
                        : AetherPalette.withAlpha(row.color, 26);
                Render2D.drawRoundedRect(vg, cx, chipY, cw, chipH, 6.5f, bg);
                int rim = row.low
                        ? AetherPalette.withAlpha(0xFFEF4444, Math.round(90f + 115f * blink))
                        : AetherPalette.withAlpha(row.color, 100);
                Render2D.drawRoundedOutline(vg, cx + 0.4f, chipY + 0.4f, cw - 0.8f, chipH - 0.8f, 6.1f, 0.8f, rim);

                float iconAlpha = row.low ? (0.45f + 0.55f * blink) : 1.0f;
                NanoVG.nvgSave(vg);
                NanoVG.nvgGlobalAlpha(vg, iconAlpha);
                drawEffectBadge(engine, mc, vg, row, cx + 4.5f, chipY + (chipH - 14f) * 0.5f, 14f);
                NanoVG.nvgRestore(vg);

                if (!row.shortAmp.isEmpty()) {
                    Render2D.drawTextBold(vg, row.shortAmp, cx + 18.5f, chipY + 6.5f, 6.6f, palette.onSurface,
                            NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                }

                int timeCol = row.low
                        ? AetherPalette.lerpArgb(0xFFEF4444, 0xFFFFB4AB, blink)
                        : palette.onSurface;
                Render2D.drawTextBold(vg, row.time, cx + cw - 5f, chipY + chipH * 0.5f + 0.3f, 8.2f, timeCol,
                        NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                cx += cw + 4.5f;
            }
            return;
        }

        // Vertical "Список" layout
        float cy = y + 15f;
        for (PotionRow row : drawRows) {
            if (row.low) {
                Render2D.drawRoundedRect(vg, x + 4.5f, cy - 8.5f, width - 9f, 17f, 5f,
                        AetherPalette.withAlpha(0xFFEF4444, Math.round(14f + 24f * blink)));
            }
            // Tinted icon badge pill
            Render2D.drawRoundedRect(vg, x + 6.5f, cy - 7.5f, 15f, 15f, 4.5f, AetherPalette.withAlpha(row.color, 36));
            Render2D.drawRoundedOutline(vg, x + 6.5f, cy - 7.5f, 15f, 15f, 4.5f, 0.75f,
                    AetherPalette.withAlpha(row.color, 120));
            drawEffectBadge(engine, mc, vg, row, x + 7.5f, cy - 6.5f, 13f);

            float timeW = Render2D.measureTextBold(vg, row.time, 9.2f);
            Render2D.pushScissor(vg, x + 26f, cy - 9f, Math.max(20f, width - 38f - timeW), 18f);
            Render2D.drawTextBold(vg, row.name, x + 26f, cy + 0.3f, 9.5f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            int timeCol = row.low
                    ? AetherPalette.lerpArgb(0xFFEF4444, 0xFFFFB4AB, blink)
                    : row.color;
            Render2D.drawTextBold(vg, row.time, x + width - 9f, cy + 0.3f, 9.2f, timeCol,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            cy += 20f;
        }
    }

    private static void drawEffectBadge(
            NanoVgEngine engine, MinecraftClient mc, long vg,
            PotionRow row, float ix, float iy, float size
    ) {
        if (row.effect != null) {
            engine.textures().drawStatusEffectIcon(engine, mc, row.effect, ix, iy, size);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.POTION, ix + size * 0.5f, iy + size * 0.5f, size * 0.78f, row.color);
        }
    }
}
