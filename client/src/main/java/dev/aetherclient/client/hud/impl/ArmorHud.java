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
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;

/**
 * Unified Armor & Hands HUD supporting Compact, Horizontal, and Detailed Pro modes,
 * compact enchantment tags (e.g. {@code P4 U3 M}), low-durability (<20%) pulse,
 * and smooth cached snapshot fade-out.
 */
public final class ArmorHud extends HudElement {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND,
            EquipmentSlot.OFFHAND
    };
    private static final String[] SLOT_NAMES_RU = {"Шлем", "Грудь", "Поножи", "Ботинки", "Рука", "Левая"};
    private static final String[] SLOT_NAMES_EN = {"Helmet", "Chest", "Legs", "Boots", "Main", "Offhand"};
    private static final String[] SAMPLE_ENCHANTS = {"P4 U3 M", "P4 U3 M", "P4 Sw3", "P4 FF4", "", ""};

    private static final class ArmorEntry {
        int slotIdx;
        ItemStack stack;
        float ratio = 1f;
        String shortLabel = "";
        String detailStat = "";
        String enchants = "";
        boolean lowDurability = false;
    }

    private final HudModule hudModule;
    private final ArmorEntry[] livePool = new ArmorEntry[SLOTS.length];
    private final ArmorEntry[] snapshotPool = new ArmorEntry[SLOTS.length];
    private final List<ArmorEntry> liveEntries = new ArrayList<>(SLOTS.length);
    private final List<ArmorEntry> snapshotEntries = new ArrayList<>(SLOTS.length);

    private float lowPulsePhase = 0f;
    private long preparedFrameId = -1L;

    public ArmorHud(HudModule hudModule) {
        super("armor", "Броня и руки", 0.660f, 0.905f);
        setTitleEn("Armor & Hands");
        this.hudModule = hudModule;
        this.width = 144f;
        this.height = 36f;
        for (int i = 0; i < SLOTS.length; i++) {
            livePool[i] = new ArmorEntry();
            snapshotPool[i] = new ArmorEntry();
        }
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.armor.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.armor.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleArmor;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        if (mc != null && mc.player != null) {
            for (EquipmentSlot slot : SLOTS) {
                if (!mc.player.getEquippedStack(slot).isEmpty()) return true;
            }
        }
        return false;
    }

    private void collectEntries(MinecraftClient mc) {
        liveEntries.clear();
        if (mc != null && mc.player != null) {
            int idx = 0;
            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack st = mc.player.getEquippedStack(SLOTS[i]);
                if (st.isEmpty()) continue;
                ArmorEntry e = livePool[idx++];
                e.slotIdx = i;
                e.stack = st;
                e.enchants = formatCompactEnchantments(st);
                if (st.isDamageable() && st.getMaxDamage() > 0) {
                    int rem = Math.max(0, st.getMaxDamage() - st.getDamage());
                    e.ratio = Math.max(0f, Math.min(1f, rem / (float) st.getMaxDamage()));
                    int pct = Math.round(e.ratio * 100f);
                    e.shortLabel = pct + "%";
                    e.detailStat = pct + "% · " + rem;
                    e.lowDurability = e.ratio < 0.20f;
                } else {
                    e.ratio = 1f;
                    e.shortLabel = st.getCount() > 1 ? Integer.toString(st.getCount()) : "";
                    e.detailStat = st.getCount() + I18n.tr(" шт", "x");
                    e.lowDurability = false;
                }
                liveEntries.add(e);
            }
        }
        if (!liveEntries.isEmpty()) {
            snapshotEntries.clear();
            for (int i = 0; i < liveEntries.size(); i++) {
                ArmorEntry src = liveEntries.get(i);
                ArmorEntry dst = snapshotPool[i];
                dst.slotIdx = src.slotIdx;
                dst.stack = src.stack;
                dst.ratio = src.ratio;
                dst.shortLabel = src.shortLabel;
                dst.detailStat = src.detailStat;
                dst.enchants = src.enchants;
                dst.lowDurability = src.lowDurability;
                snapshotEntries.add(dst);
            }
        }
    }

    static String formatCompactEnchantments(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasEnchantments()) {
            return "";
        }
        try {
            ItemEnchantmentsComponent comp = stack.getEnchantments();
            if (comp == null || comp.isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder(14);
            int added = 0;
            for (RegistryEntry<Enchantment> entry : comp.getEnchantments()) {
                int lvl = comp.getLevel(entry);
                if (lvl <= 0) continue;
                String path = entry.getKey().map(k -> k.getValue().getPath()).orElse("");
                if (path.isEmpty()) continue;
                String abbr = abbreviateEnchantment(path, lvl);
                if (abbr.isEmpty()) continue;
                if (added > 0) sb.append(' ');
                sb.append(abbr);
                added++;
                if (added >= 3) break;
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String abbreviateEnchantment(String path, int lvl) {
        return switch (path) {
            case "protection" -> "P" + lvl;
            case "fire_protection" -> "FP" + lvl;
            case "blast_protection" -> "BP" + lvl;
            case "projectile_protection" -> "PP" + lvl;
            case "feather_falling" -> "FF" + lvl;
            case "thorns" -> "Th" + lvl;
            case "respiration" -> "R" + lvl;
            case "aqua_affinity" -> "AA";
            case "depth_strider" -> "DS" + lvl;
            case "frost_walker" -> "FW" + lvl;
            case "soul_speed" -> "SS" + lvl;
            case "swift_sneak" -> "Sw" + lvl;
            case "unbreaking" -> "U" + lvl;
            case "mending" -> "M";
            case "sharpness" -> "S" + lvl;
            case "smite" -> "Sm" + lvl;
            case "bane_of_arthropods" -> "BoA" + lvl;
            case "fire_aspect" -> "F" + lvl;
            case "knockback" -> "KB" + lvl;
            case "looting" -> "L" + lvl;
            case "sweeping_edge" -> "SE" + lvl;
            case "efficiency" -> "E" + lvl;
            case "silk_touch" -> "ST";
            case "fortune" -> "Fo" + lvl;
            case "power" -> "Pw" + lvl;
            case "punch" -> "Pu" + lvl;
            case "flame" -> "Fl";
            case "infinity" -> "Inf";
            case "density" -> "Dn" + lvl;
            case "breach" -> "Br" + lvl;
            case "wind_burst" -> "WB" + lvl;
            case "loyalty" -> "Lo" + lvl;
            case "riptide" -> "Rp" + lvl;
            case "channeling" -> "Ch";
            case "impaling" -> "Im" + lvl;
            case "quick_charge" -> "QC" + lvl;
            case "multishot" -> "MS";
            case "piercing" -> "Pr" + lvl;
            default -> "";
        };
    }

    private void applyDimensions(int visibleCount) {
        int visible = Math.max(1, visibleCount);
        String style = hudModule.armorStyle.getValue();
        if ("Горизонтальный".equals(style) || "Компактный".equals(style)) {
            boolean compact = "Компактный".equals(style);
            float tileW = compact ? 30f : 38f;
            this.width = 12f + visible * tileW + Math.max(0, visible - 1) * 4f;
            this.height = compact ? 36f : 46f;
        } else {
            this.width = 172f;
            this.height = 12f + visible * 21f;
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleArmor.asFloat();
        collectEntries(mc);
        int visible;
        if (!liveEntries.isEmpty()) {
            visible = liveEntries.size();
        } else if (!snapshotEntries.isEmpty() && enterAnim > 0.005f) {
            visible = snapshotEntries.size();
        } else {
            visible = 4;
        }
        applyDimensions(visible);
        preparedFrameId = AetherClientMain.getCurrentFrameId();
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        lowPulsePhase += dt * 6.5f;
        long frameId = AetherClientMain.getCurrentFrameId();
        if (preparedFrameId != frameId) {
            collectEntries(mc);
        }

        List<ArmorEntry> entries = liveEntries;
        boolean sample = false;
        if (entries.isEmpty()) {
            if (editMode) {
                sample = true;
            } else if (!snapshotEntries.isEmpty() && enterAnim > 0.002f) {
                entries = snapshotEntries;
                if (enterAnim <= 0.01f) {
                    snapshotEntries.clear();
                }
            } else {
                snapshotEntries.clear();
                return;
            }
        }

        int visible = sample ? 4 : entries.size();
        applyDimensions(visible);
        float pulse = 0.5f + 0.5f * (float) Math.sin(lowPulsePhase);
        String style = hudModule.armorStyle.getValue();

        if ("Горизонтальный".equals(style) || "Компактный".equals(style)) {
            boolean compact = "Компактный".equals(style);
            float tileW = compact ? 30f : 38f;
            Render2D.drawHudGlass(engine, x, y, width, height, 9f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

            float curX = x + 6f;
            if (sample) {
                for (int i = 0; i < 4; i++) {
                    float r = 0.85f - i * 0.23f;
                    drawTile(engine, mc, palette, null, curX, y + 4.5f, tileW, height - 9f,
                            r, Math.round(r * 100f) + "%", compact ? "P4" : SAMPLE_ENCHANTS[i],
                            r < 0.20f, pulse, compact);
                    curX += tileW + 4f;
                }
                return;
            }
            for (ArmorEntry entry : entries) {
                drawTile(engine, mc, palette, entry.stack, curX, y + 4.5f, tileW, height - 9f,
                        entry.ratio, entry.shortLabel, entry.enchants, entry.lowDurability, pulse, compact);
                curX += tileW + 4f;
            }
            return;
        }

        // "Подробный Pro"
        float rowH = 21f;
        Render2D.drawHudGlass(engine, x, y, width, height, 9.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        float cy = y + 6f;
        if (sample) {
            for (int i = 0; i < 4; i++) {
                float r = 0.85f - i * 0.23f;
                drawDetailedRow(engine, mc, palette, null, x + 8f, cy, width - 16f,
                        I18n.tr(SLOT_NAMES_RU[i], SLOT_NAMES_EN[i]), SAMPLE_ENCHANTS[i],
                        r, Math.round(r * 100f) + "%", r < 0.20f, pulse);
                cy += rowH;
            }
            return;
        }

        for (ArmorEntry entry : entries) {
            drawDetailedRow(engine, mc, palette, entry.stack, x + 8f, cy, width - 16f,
                    I18n.tr(SLOT_NAMES_RU[entry.slotIdx], SLOT_NAMES_EN[entry.slotIdx]),
                    entry.enchants, entry.ratio, entry.detailStat, entry.lowDurability, pulse);
            cy += rowH;
        }
    }

    private void drawTile(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette, ItemStack st,
            float tx, float ty, float tw, float th, float ratio, String label, String enchants,
            boolean lowDur, float pulse, boolean compact
    ) {
        long vg = engine.handle();
        int bg = lowDur
                ? AetherPalette.withAlpha(0xFFEF4444, Math.round(18f + 26f * pulse))
                : AetherPalette.withAlpha(palette.onSurface, 14);
        Render2D.drawRoundedRect(vg, tx, ty, tw, th, 6f, bg);
        if (lowDur) {
            Render2D.drawRoundedOutline(vg, tx + 0.4f, ty + 0.4f, tw - 0.8f, th - 0.8f, 5.6f, 0.85f,
                    AetherPalette.withAlpha(0xFFEF4444, Math.round(90f + 110f * pulse)));
        }

        float iconSz = 15f;
        float ix = tx + (tw - iconSz) * 0.5f;
        float iy = ty + (compact ? 2.5f : 2.5f);
        if (st != null && !st.isEmpty()) {
            engine.textures().drawItemIcon(engine, mc, st, ix, iy, iconSz, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SHIELD, tx + tw * 0.5f, iy + 7.5f, 12f, palette.primary);
        }

        if (!enchants.isEmpty()) {
            Render2D.pushScissor(vg, tx + 1.5f, ty, tw - 3f, th);
            if (compact) {
                int sp = enchants.indexOf(' ');
                String firstTag = sp > 0 ? enchants.substring(0, sp) : enchants;
                Render2D.drawTextBold(vg, firstTag, tx + tw - 2.2f, ty + 5.2f, 6.2f, palette.tertiary,
                        NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            } else {
                Render2D.drawText(vg, enchants, tx + tw * 0.5f, ty + 21.5f, 6.4f, palette.tertiary,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
            Render2D.popScissor(vg);
        }

        int barCol = lowDur
                ? AetherPalette.lerpArgb(0xFFEF4444, 0xFFFCA5A5, pulse)
                : (ratio < 0.25f ? 0xFFEF4444 : (ratio < 0.55f ? 0xFFF59E0B : palette.primary));
        if (!compact && !label.isEmpty()) {
            int lblCol = lowDur ? barCol : palette.onSurface;
            Render2D.drawTextBold(vg, label, tx + tw * 0.5f, ty + th - 8.5f, 7.4f, lblCol,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        }
        float bw = tw - 6f;
        Render2D.drawRoundedRect(vg, tx + 3f, ty + th - 3.5f, bw, 2.2f, 1.1f, AetherPalette.withAlpha(palette.onSurface, 28));
        Render2D.drawRoundedRect(vg, tx + 3f, ty + th - 3.5f, Math.max(2f, bw * ratio), 2.2f, 1.1f, barCol);
    }

    private void drawDetailedRow(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette, ItemStack st,
            float rx, float ry, float rw, String label, String enchants,
            float ratio, String stat, boolean lowDur, float pulse
    ) {
        long vg = engine.handle();
        if (lowDur) {
            Render2D.drawRoundedRect(vg, rx - 3f, ry, rw + 6f, 19.5f, 5f,
                    AetherPalette.withAlpha(0xFFEF4444, Math.round(14f + 22f * pulse)));
        }
        if (st != null && !st.isEmpty()) {
            engine.textures().drawItemIcon(engine, mc, st, rx, ry + 2f, 15f, palette);
        } else {
            Render2D.drawIcon(vg, Render2D.IconType.SHIELD, rx + 7.5f, ry + 9.5f, 12f, palette.primary);
        }
        float tx = rx + 20f;
        float tw = rw - 20f;
        Render2D.drawText(vg, label, tx, ry + 6.5f, 9.0f, palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        if (!enchants.isEmpty()) {
            float lblW = Render2D.measureText(vg, label, 9.0f);
            float statW = Render2D.measureText(vg, stat, 8.6f);
            float avail = Math.max(0f, tw - lblW - statW - 10f);
            if (avail > 14f) {
                Render2D.pushScissor(vg, tx + lblW + 5f, ry, avail, 13f);
                Render2D.drawTextBold(vg, enchants, tx + lblW + 5f, ry + 6.5f, 7.6f, palette.tertiary,
                        NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                Render2D.popScissor(vg);
            }
        }
        int barCol = lowDur
                ? AetherPalette.lerpArgb(0xFFEF4444, 0xFFFCA5A5, pulse)
                : (ratio < 0.25f ? 0xFFEF4444 : (ratio < 0.55f ? 0xFFF59E0B : palette.primary));
        int statCol = lowDur ? barCol : palette.onSurfaceVariant;
        Render2D.drawText(vg, stat, rx + rw, ry + 6.5f, 8.6f, statCol, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

        float barY = ry + 14.2f;
        Render2D.drawRoundedRect(vg, tx, barY, tw, 2.6f, 1.3f, AetherPalette.withAlpha(palette.onSurface, 28));
        Render2D.drawRoundedRect(vg, tx, barY, Math.max(2.6f, tw * ratio), 2.6f, 1.3f, barCol);
    }
}
