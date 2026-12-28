package dev.aetherclient.client.gui;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.WaypointsModule;
import dev.aetherclient.client.notify.ToastManager;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.Render2D.IconType;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.nanovg.NanoVG;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Waypoints Manager tab featuring active {@code worldKey} server/world badge,
 * Current World vs All Worlds filter chips, safe filtered removal, and viewport-clamped hitboxes.
 */
final class WaypointsTab {
    private final GuiContext ctx;
    private boolean currentWorldOnly = true;
    private final List<WaypointsModule.Waypoint> filteredScratch = new ArrayList<>(32);

    WaypointsTab(GuiContext ctx) {
        this.ctx = ctx;
    }

    void render(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        WaypointsModule wpMod = ctx.moduleManager.waypoints;

        // 1. Top add bar
        float barH = 28f;
        float clearW = 82f;
        float addW = 126f;
        float inputW = w - addW - clearW - 14f;

        ctx.drawTextInput(vg, palette, x, y, inputW, barH, ctx.newWaypointName,
                I18n.tr("Название новой метки...", "New waypoint name..."),
                ctx.focusedInput == GuiContext.FOCUS_WAYPOINT);
        ctx.addClick(x, y, inputW, barH, () -> {
            ctx.focusedInput = GuiContext.FOCUS_WAYPOINT;
            ctx.playClick(mc);
        });

        float addX = x + inputW + 7f;
        ctx.drawActionButton(vg, palette, addX, y, addW, barH,
                "+ " + I18n.tr("Добавить здесь", "Add Here"), true, false);
        ctx.addClick(addX, y, addW, barH, () -> addCurrentLocationWaypoint(mc));

        float clearX = addX + addW + 7f;
        String activeWorldKey = WaypointsModule.resolveCurrentWorldKey(mc);
        boolean inRealWorld = mc != null && mc.world != null;
        boolean effectiveCurrentOnly = currentWorldOnly && inRealWorld;

        ctx.drawActionButton(vg, palette, clearX, y, clearW, barH, I18n.tr("Очистить", "Clear"), false, true);
        ctx.addClick(clearX, y, clearW, barH, () -> {
            if (effectiveCurrentOnly) {
                List<WaypointsModule.Waypoint> copy = new ArrayList<>(wpMod.getWaypoints());
                copy.removeIf(wp -> activeWorldKey.equals(wp.worldKey));
                wpMod.loadAll(copy);
                ctx.configManager.saveWaypoints(wpMod);
            } else {
                wpMod.clearWaypoints();
            }
            ctx.playClick(mc);
        });

        // 2. Active worldKey Badge & Server/World Filter Chips Row
        float filterY = y + barH + 6f;
        float filterH = 22f;
        List<WaypointsModule.Waypoint> allWaypoints = wpMod.getWaypoints();
        int currentWorldCount = 0;
        for (WaypointsModule.Waypoint wp : allWaypoints) {
            if (activeWorldKey.equals(wp.worldKey)) {
                currentWorldCount++;
            }
        }

        String curChipLabel = I18n.tr("Текущий мир", "Current World") + " (" + currentWorldCount + ")";
        String allChipLabel = I18n.tr("Все серверы", "All Worlds") + " (" + allWaypoints.size() + ")";
        float chip1W = Math.max(108f, Render2D.measureTextBold(vg, curChipLabel, 9.0f) + 26f);
        float chip2W = Math.max(104f, Render2D.measureTextBold(vg, allChipLabel, 9.0f) + 26f);

        boolean c1Hov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, x, filterY, chip1W, filterH);
        Render2D.drawGlassChip(vg, curChipLabel, IconType.WAYPOINT, x, filterY, chip1W, filterH, 6.5f,
                effectiveCurrentOnly, c1Hov ? 1f : 0f, palette);
        ctx.addClick(x, filterY, chip1W, filterH, () -> {
            currentWorldOnly = true;
            ctx.resetScroll();
            ctx.playClick(mc);
        });

        float chip2X = x + chip1W + 6f;
        boolean c2Hov = ctx.hitsEnabled && Render2D.isHovered(ctx.mouseX, ctx.mouseY, chip2X, filterY, chip2W, filterH);
        Render2D.drawGlassChip(vg, allChipLabel, IconType.WORLD, chip2X, filterY, chip2W, filterH, 6.5f,
                !effectiveCurrentOnly, c2Hov ? 1f : 0f, palette);
        ctx.addClick(chip2X, filterY, chip2W, filterH, () -> {
            currentWorldOnly = false;
            ctx.resetScroll();
            ctx.playClick(mc);
        });

        // Active worldKey status pill on the right
        String formattedWorld = formatWorldKeyLabel(activeWorldKey);
        String worldBadge = I18n.tr("Мир: ", "World: ") + formattedWorld;
        float badgeMaxW = Math.max(80f, (x + w - 6f) - (chip2X + chip2W + 10f));
        float badgeW = Math.min(badgeMaxW, Render2D.measureTextBold(vg, worldBadge, 8.2f) + 22f);
        float badgeX = x + w - 6f - badgeW;
        if (badgeW >= 64f) {
            Render2D.drawRoundedRect(vg, badgeX, filterY + 1f, badgeW, filterH - 2f, 6f,
                    AetherPalette.withAlpha(palette.primary, palette.darkMode ? 34 : 24));
            Render2D.drawCircle(vg, badgeX + 9f, filterY + filterH * 0.5f, 2.6f,
                    inRealWorld ? 0xFF10B981 : palette.onSurfaceVariant);
            Render2D.pushScissor(vg, badgeX + 15f, filterY, Math.max(10f, badgeW - 20f), filterH);
            Render2D.drawTextBold(vg, worldBadge, badgeX + 16f, filterY + filterH * 0.5f, 8.1f,
                    palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
        }

        // 3. Filtered Waypoints List
        float listY = filterY + filterH + 8f;
        float listH = Math.max(40f, (y + h) - listY);

        filteredScratch.clear();
        for (WaypointsModule.Waypoint wp : allWaypoints) {
            if (!effectiveCurrentOnly || activeWorldKey.equals(wp.worldKey)) {
                filteredScratch.add(wp);
            }
        }

        if (filteredScratch.isEmpty()) {
            String emptyMsg = effectiveCurrentOnly && !allWaypoints.isEmpty()
                    ? I18n.tr("В этом мире нет меток — переключите фильтр на «Все серверы» или создайте новую",
                    "No waypoints in this world — switch to 'All Worlds' or add one above")
                    : I18n.tr("Нет сохранённых меток — создайте первую кнопкой выше или через .wp add <имя>",
                    "No waypoints yet — add one above or use .wp add <name>");
            Render2D.drawText(vg, emptyMsg, x + w * 0.5f, listY + listH * 0.42f, 9.6f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            ctx.maxScroll = 0f;
            return;
        }

        float rowH = 40f;
        float gap = 6f;
        float totalH = filteredScratch.size() * (rowH + gap);
        ctx.maxScroll = Math.max(0f, totalH - listH);
        ctx.targetScroll = GuiContext.clamp(ctx.targetScroll, 0f, ctx.maxScroll);

        Render2D.pushScissor(vg, x - 2f, listY, w + 4f, listH);
        for (int i = 0; i < filteredScratch.size(); i++) {
            final WaypointsModule.Waypoint wp = filteredScratch.get(i);
            float ry = listY + i * (rowH + gap) - ctx.currentScroll;
            if (ry + rowH < listY - 4f || ry > listY + listH + 4f) {
                continue;
            }

            float rw = w - 6f;
            boolean isCurrentWorld = activeWorldKey.equals(wp.worldKey);
            Render2D.drawRoundedRect(vg, x, ry, rw, rowH, 8f, palette.darkMode ? 0x0FFFFFFF : 0x7EFFFFFF);
            Render2D.drawRoundedOutline(vg, x + 0.4f, ry + 0.4f, rw - 0.8f, rowH - 0.8f, 7.6f, 0.8f,
                    isCurrentWorld ? AetherPalette.withAlpha(palette.primary, 95) : palette.outline);

            Render2D.drawCircle(vg, x + 15f, ry + rowH * 0.5f, 4.5f, wp.visible ? wp.color : 0x668E95A8);

            float delX = x + rw - 30f;
            float visX = delX - 28f;
            float btnY = ry + (rowH - 22f) * 0.5f;

            // WorldKey tag pill on each row
            String rowWorldLbl = formatWorldKeyLabel(wp.worldKey);
            float wTagW = Math.min(130f, Render2D.measureTextBold(vg, rowWorldLbl, 7.5f) + 12f);
            float wTagX = visX - wTagW - 8f;
            Render2D.drawRoundedRect(vg, wTagX, ry + 12f, wTagW, 16f, 4.5f,
                    isCurrentWorld ? AetherPalette.withAlpha(palette.primary, 38)
                            : (palette.darkMode ? 0x14FFFFFF : 0x12000000));
            Render2D.pushScissor(vg, wTagX + 3f, ry + 12f, Math.max(10f, wTagW - 6f), 16f);
            Render2D.drawTextBold(vg, rowWorldLbl, wTagX + wTagW * 0.5f, ry + 20f, 7.5f,
                    isCurrentWorld ? palette.primary : palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            float textMaxW = Math.max(40f, wTagX - (x + 32f));
            Render2D.pushScissor(vg, x + 27f, ry + 2f, textMaxW, rowH - 4f);
            Render2D.drawTextBold(vg, wp.name, x + 28f, ry + 13.5f, 9.7f,
                    wp.visible ? palette.onSurface : palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            String dimShort = wp.dimension.replace("minecraft:", "");
            String coords = String.format(Locale.ROOT, "X:%d  Y:%d  Z:%d  ·  %s",
                    Math.round(wp.x), Math.round(wp.y), Math.round(wp.z), dimShort);
            if (mc != null && mc.player != null && isCurrentWorld) {
                double dist = Math.hypot(mc.player.getX() - wp.x, mc.player.getZ() - wp.z);
                coords += String.format(Locale.ROOT, "  (%.0fm)", dist);
            }
            Render2D.drawText(vg, coords, x + 28f, ry + 27.5f, 8.2f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            boolean visHov = ctx.isHoveredClipped(visX, btnY, 22f, 22f, listY, listY + listH);
            Render2D.drawRoundedRect(vg, visX, btnY, 22f, 22f, 6f,
                    visHov ? AetherPalette.withAlpha(palette.primary, 40) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
            Render2D.drawIcon(vg, IconType.EYE, visX + 11f, btnY + 11f, 10.5f,
                    wp.visible ? palette.primary : palette.onSurfaceVariant);

            boolean delHov = ctx.isHoveredClipped(delX, btnY, 22f, 22f, listY, listY + listH);
            Render2D.drawRoundedRect(vg, delX, btnY, 22f, 22f, 6f,
                    delHov ? AetherPalette.withAlpha(0xFFF43F5E, 48) : (palette.darkMode ? 0x12FFFFFF : 0x10000000));
            Render2D.drawIcon(vg, IconType.TRASH, delX + 11f, btnY + 11f, 10.5f,
                    delHov ? 0xFFF43F5E : palette.onSurfaceVariant);

            ctx.addClippedClick(visX, btnY, 22f, 22f, listY, listY + listH, () -> {
                wp.visible = !wp.visible;
                ctx.configManager.saveWaypoints(wpMod);
                ctx.playClick(mc);
            });
            ctx.addClippedClick(delX, btnY, 22f, 22f, listY, listY + listH, () -> {
                int realIdx = wpMod.getWaypoints().indexOf(wp);
                if (realIdx >= 0) {
                    wpMod.removeWaypointAt(realIdx);
                }
                ctx.playClick(mc);
            });
        }
        Render2D.popScissor(vg);
        ctx.drawScrollbar(vg, x + w - 3f, listY + 2f, listH - 4f, totalH, listH, palette);
    }

    private String formatWorldKeyLabel(String key) {
        if (key == null || key.isBlank() || "global".equals(key)) {
            return I18n.tr("Вне мира", "Menu / Global");
        }
        if (key.startsWith("srv:")) {
            String ip = key.substring(4);
            if (ctx.moduleManager.nameProtect.isEnabled() && ctx.moduleManager.nameProtect.maskServerIp.isEnabled()) {
                return ctx.moduleManager.nameProtect.maskIp(ip);
            }
            return ip;
        }
        if (key.startsWith("sp:")) {
            return I18n.tr("Одиночная: ", "SP: ") + key.substring(3);
        }
        return key;
    }

    void addCurrentLocationWaypoint(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) {
            ToastManager.get().push(I18n.tr("Метки", "Waypoints"),
                    I18n.tr("Войдите в мир для создания метки", "Join a world to add a waypoint"), 0xFFF59E0B, 2.2f);
            return;
        }
        String name = ctx.newWaypointName.trim().isEmpty()
                ? ("Point #" + (ctx.moduleManager.waypoints.getWaypoints().size() + 1))
                : ctx.newWaypointName.trim();
        String dim = mc.world.getRegistryKey().getValue().toString();
        String worldKey = WaypointsModule.resolveCurrentWorldKey(mc);
        ctx.moduleManager.waypoints.addWaypoint(
                name, mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ(),
                ctx.moduleManager.waypoints.color.getValue(), dim, worldKey
        );
        if (!ctx.moduleManager.waypoints.isEnabled()) {
            ctx.moduleManager.waypoints.setEnabled(true);
            ctx.saveConfig();
        }
        ctx.newWaypointName = "";
        ctx.focusedInput = GuiContext.FOCUS_NONE;
        ctx.playClick(mc);
        ToastManager.get().push(I18n.tr("Метка создана", "Waypoint Added"),
                name, ctx.moduleManager.waypoints.color.getValue(), 2.0f);
    }
}
