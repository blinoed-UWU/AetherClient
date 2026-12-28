package dev.aetherclient.client.gui;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NanoVG;

/**
 * Client Dashboard &amp; Info tab featuring live telemetry, RAM bar,
 * dynamic GUI keybind display (never hardcoded "RShift"), and scissor-clipped shortcuts.
 */
final class InfoTab {
    private final GuiContext ctx;

    InfoTab(GuiContext ctx) {
        this.ctx = ctx;
    }

    void render(
            NanoVgEngine engine,
            AetherPalette palette,
            float x, float y, float w, float h
    ) {
        long vg = engine.handle();
        MinecraftClient mc = MinecraftClient.getInstance();
        ctx.maxScroll = 0f;

        float colGap = 12f;
        float leftW = (w - colGap) * 0.47f;
        float rightW = w - colGap - leftW;
        float rx = x + leftW + colGap;

        // Left Card: Profile & Live Telemetry
        Render2D.drawRoundedRect(vg, x, y, leftW, h, 10f, palette.darkMode ? 0x0EFFFFFF : 0x7AFFFFFF);
        Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, leftW - 0.8f, h - 0.8f, 9.6f, 0.8f, palette.outline);

        String playerName = mc != null && mc.getSession() != null ? mc.getSession().getUsername() : "Player";
        if (ctx.moduleManager.nameProtect.isEnabled()) {
            playerName = ctx.moduleManager.nameProtect.mask(playerName);
        }
        engine.textures().drawPlayerHead(engine, mc, mc != null ? mc.player : null,
                x + 14f, y + 14f, 42f, 10f, 0f, palette, playerName);

        Render2D.pushScissor(vg, x + 64f, y + 10f, Math.max(30f, leftW - 76f), 46f);
        Render2D.drawTextBold(vg, playerName, x + 66f, y + 26f, 12.0f,
                palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawText(vg, "Aether Client · Fabric 1.21.11", x + 66f, y + 44f, 8.7f,
                palette.primary, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        int fps = mc != null ? mc.getCurrentFps() : 0;
        int ping = 0;
        if (mc != null && mc.player != null && mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) {
                ping = entry.getLatency();
            }
        }
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
        float ramRatio = GuiContext.clamp(usedMb / (float) maxMb, 0f, 1f);

        int activeCount = 0;
        for (Module m : ctx.moduleManager.getModules()) {
            if (m.isEnabled()) {
                activeCount++;
            }
        }

        Render2D.pushScissor(vg, x + 2f, y + 2f, Math.max(20f, leftW - 4f), Math.max(20f, h - 4f));
        float rowGap = h < 252f ? 22f : 28f;
        float statY = h < 252f ? y + 60f : y + 72f;
        drawInfoStatRow(vg, palette, x + 14f, statY, leftW - 28f, "FPS", fps + " fps");
        drawInfoStatRow(vg, palette, x + 14f, statY + rowGap, leftW - 28f, I18n.tr("Пинг", "Ping"), ping + " ms");
        drawInfoStatRow(vg, palette, x + 14f, statY + rowGap * 2f, leftW - 28f,
                I18n.tr("Активные модули", "Active Modules"),
                activeCount + " / " + ctx.moduleManager.getModules().size());
        drawInfoStatRow(vg, palette, x + 14f, statY + rowGap * 3f, leftW - 28f,
                I18n.tr("Профиль", "Active Profile"),
                ctx.configManager.getActiveConfigName());
        drawInfoStatRow(vg, palette, x + 14f, statY + rowGap * 4f, leftW - 28f,
                I18n.tr("Поверхность", "Surface Material"),
                ctx.moduleManager.clickGui.glassMaterial.getDisplayValue());

        // RAM usage bar
        float ramY = Math.min(y + h - 28f, statY + rowGap * 5f + 8f);
        Render2D.drawText(vg, "JVM RAM", x + 14f, ramY, 8.8f, palette.onSurfaceVariant,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawTextBold(vg, usedMb + " / " + maxMb + " MB", x + leftW - 14f, ramY, 8.8f,
                palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.drawRoundedRect(vg, x + 14f, ramY + 11f, leftW - 28f, 5f, 2.5f,
                palette.darkMode ? 0x22FFFFFF : 0x1E000000);
        Render2D.drawRoundedRect(vg, x + 14f, ramY + 11f, Math.max(6f, (leftW - 28f) * ramRatio), 5f, 2.5f,
                ramRatio > 0.85f ? 0xFFF43F5E : palette.primary);
        Render2D.popScissor(vg);

        // Right Card: Dynamic Hotkeys & Dot-Commands Cheat Sheet
        Render2D.drawRoundedRect(vg, rx, y, rightW, h, 10f, palette.darkMode ? 0x0EFFFFFF : 0x7AFFFFFF);
        Render2D.drawRoundedOutline(vg, rx + 0.4f, y + 0.4f, rightW - 0.8f, h - 0.8f, 9.6f, 0.8f, palette.outline);

        Render2D.pushScissor(vg, rx + 10f, y + 8f, Math.max(40f, rightW - 20f), 26f);
        Render2D.drawTextBold(vg, I18n.tr("Горячие клавиши и команды", "Shortcuts & Commands"),
                rx + 14f, y + 21f, 10.4f, palette.onSurface, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        Integer rawGuiKey = ctx.moduleManager.clickGui.getKeybind().getValue();
        String guiKeyLabel = (rawGuiKey == null || rawGuiKey == GLFW.GLFW_KEY_UNKNOWN || rawGuiKey == 0)
                ? "RShift"
                : ctx.moduleManager.clickGui.getKeybind().getKeyLabel();

        String[][] tips = {
                {guiKeyLabel, I18n.tr("Открыть / закрыть меню", "Open / close ClickGUI")},
                {"Ctrl + K", I18n.tr("Командная палитра (Spotlight)", "Command Palette (Spotlight)")},
                {"Ctrl + F", I18n.tr("Быстрый поиск модулей", "Quick module search")},
                {I18n.tr("ПКМ", "RMB"), I18n.tr("Настройки модуля / Сброс опции", "Module settings / Reset setting")},
                {"Shift + " + I18n.tr("ПКМ", "RMB"), I18n.tr("Контекстное меню карточки", "Card context menu")},
                {I18n.tr("СКМ", "MMB"), I18n.tr("Быстрый бинд / Друг по игроку", "Quick bind / Middle-click friend")},
                {I18n.tr("Стрелки", "Arrows"), I18n.tr("Сдвиг HUD на 1px (Shift = 8px)", "HUD 1px nudge (Shift = 8px)")},
                {".help", I18n.tr("Чат-команды (.wp, .f, .cfg, .preset, .macro)", "Chat commands (.wp, .f, .cfg, .preset, .macro)")}
        };

        float ty = y + 44f;
        float rowStep = Math.min(26.5f, Math.max(21f, (h - 54f) / tips.length));
        Render2D.pushScissor(vg, rx + 8f, y + 34f, Math.max(40f, rightW - 16f), Math.max(40f, h - 42f));
        for (String[] tip : tips) {
            float kw = Math.max(56f, Render2D.measureTextBold(vg, tip[0], 8.0f) + 12f);
            Render2D.drawRoundedRect(vg, rx + 14f, ty - 8.5f, kw, 17f, 5f,
                    AetherPalette.withAlpha(palette.primary, palette.darkMode ? 40 : 28));
            Render2D.drawTextBold(vg, tip[0], rx + 14f + kw * 0.5f, ty, 8.0f,
                    palette.primary, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            float descX = rx + 22f + kw;
            float descMaxW = Math.max(24f, (rx + rightW - 12f) - descX);
            Render2D.pushScissor(vg, descX, ty - 10f, descMaxW, 20f);
            Render2D.drawText(vg, tip[1], descX, ty, 8.5f,
                    palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);
            ty += rowStep;
        }
        Render2D.popScissor(vg);
    }

    private static void drawInfoStatRow(long vg, AetherPalette palette, float x, float y, float w, String label, String val) {
        float valW = Render2D.measureTextBold(vg, val, 9.2f);
        Render2D.pushScissor(vg, x, y - 9f, Math.max(20f, w - valW - 8f), 18f);
        Render2D.drawText(vg, label, x, y, 9.0f, palette.onSurfaceVariant, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);

        Render2D.pushScissor(vg, x + w - Math.min(w * 0.58f, valW + 4f), y - 9f, Math.min(w * 0.58f, valW + 4f), 18f);
        Render2D.drawTextBold(vg, val, x + w, y, 9.2f, palette.onSurface, NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
        Render2D.popScissor(vg);
        Render2D.drawLine(vg, x, y + 12f, x + w, y + 12f, 0.7f, palette.outline);
    }
}
