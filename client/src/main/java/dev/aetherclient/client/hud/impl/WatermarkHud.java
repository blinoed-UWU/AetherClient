package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.impl.NameProtectModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import org.lwjgl.nanovg.NanoVG;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Brand watermark HUD supporting 3 visual styles ({@code Liquid Pill}, {@code Minimal Glass},
 * {@code Esports Bar}), configurable telemetry segments (FPS, Ping, Server, Clock),
 * {@link NameProtectModule} IP/name masking, and zero duplicate measurement per frame.
 */
public final class WatermarkHud extends HudElement {
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final int MAX_SEGMENTS = 4;

    private final HudModule hudModule;
    private NameProtectModule nameProtect;

    // Per-frame prepared segment cache (eliminates duplicate text measurement between prepareSize & render)
    private final String[] segTexts = new String[MAX_SEGMENTS];
    private final float[] segWidths = new float[MAX_SEGMENTS];
    private final boolean[] segWarning = new boolean[MAX_SEGMENTS];
    private final boolean[] segAccent = new boolean[MAX_SEGMENTS];
    private int segCount = 0;
    private float brandW = 36f;
    private String brandText = "Aether";
    private String activeStyle = "Liquid Pill";
    private long preparedFrameId = -1L;

    private String cachedClock = "00:00";
    private long lastClockMs = 0L;

    public WatermarkHud(HudModule hudModule) {
        super("watermark", "Водяной знак", 0.012f, 0.018f);
        setTitleEn("Watermark");
        this.hudModule = hudModule;
        this.width = 166f;
        this.height = 27f;
    }

    public void setNameProtect(NameProtectModule np) {
        this.nameProtect = np;
    }

    private NameProtectModule resolveNameProtect() {
        if (this.nameProtect != null) {
            return this.nameProtect;
        }
        return AetherClientMain.getInstance() != null
                ? AetherClientMain.getInstance().getModuleManager().nameProtect
                : null;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.watermark.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.watermark.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleWatermark;
    }

    private String resolveServerSegment(MinecraftClient mc) {
        NameProtectModule np = resolveNameProtect();
        if (mc != null && mc.getCurrentServerEntry() != null) {
            ServerInfo info = mc.getCurrentServerEntry();
            String addr = (info.address != null && !info.address.isBlank()) ? info.address.trim() : "Server";
            if (np != null && np.isEnabled()) {
                addr = np.maskIp(addr);
                if (mc.player != null) {
                    addr = np.filterText(addr, mc.player.getName().getString());
                }
            }
            if (addr.length() > 22) {
                addr = addr.substring(0, 21) + "…";
            }
            return addr;
        }
        return I18n.tr("Одиночная", "Singleplayer");
    }

    private void buildAndMeasure(MinecraftClient mc, long vg) {
        activeStyle = hudModule.watermarkStyle.getValue();
        boolean esports = "Esports Bar".equals(activeStyle);
        boolean minimal = "Minimal Glass".equals(activeStyle);

        brandText = esports ? "AETHER" : "Aether";
        float brandFont = minimal ? 10.2f : (esports ? 10.4f : 11.0f);
        float segFont = minimal ? 9.2f : 9.6f;
        brandW = Render2D.measureTextBold(vg, brandText, brandFont);

        segCount = 0;

        if (hudModule.watermarkShowFps.isEnabled()) {
            int fps = mc != null ? mc.getCurrentFps() : 0;
            addSegment(vg, fps + " FPS", segFont, false, false);
        }

        if (hudModule.watermarkShowPing.isEnabled()) {
            int ping = -1;
            if (mc != null && mc.player != null && mc.getNetworkHandler() != null) {
                PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                if (entry != null) ping = entry.getLatency();
            }
            String pingStr = ping >= 0 ? (ping + " ms") : I18n.tr("Локально", "Local");
            addSegment(vg, pingStr, segFont, ping > 140, ping >= 0 && ping <= 140);
        }

        if (hudModule.watermarkShowServer.isEnabled()) {
            addSegment(vg, resolveServerSegment(mc), segFont, false, false);
        }

        if (hudModule.watermarkShowClock.isEnabled()) {
            long now = System.currentTimeMillis();
            if (now - lastClockMs >= 1000L) {
                lastClockMs = now;
                cachedClock = LocalTime.now().format(CLOCK_FMT);
            }
            addSegment(vg, cachedClock, segFont, false, false);
        }

        float leadW = minimal ? (11f + brandW) : (27.5f + brandW);
        float totalW = leadW;
        for (int i = 0; i < segCount; i++) {
            totalW += 12.5f + segWidths[i];
        }
        totalW += minimal ? 10f : 10.5f;

        this.width = totalW;
        this.height = minimal ? 24f : 27f;
    }

    private void addSegment(long vg, String text, float fontSize, boolean warn, boolean accent) {
        if (segCount >= MAX_SEGMENTS) return;
        segTexts[segCount] = text;
        segWidths[segCount] = Render2D.measureText(vg, text, fontSize);
        segWarning[segCount] = warn;
        segAccent[segCount] = accent;
        segCount++;
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleWatermark.asFloat();
        buildAndMeasure(mc, engine.handle());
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
            buildAndMeasure(mc, vg);
        }

        boolean esports = "Esports Bar".equals(activeStyle);
        boolean minimal = "Minimal Glass".equals(activeStyle);

        if (esports) {
            Render2D.drawShadow(vg, x, y, width, height, 5.5f, 11f, 0x52000000);
            Render2D.drawRoundedRect(vg, x, y, width, height, 5.5f, palette.darkMode ? 0xEB0D1017 : 0xF0F4F6FA);
            Render2D.drawRoundedGradient(vg, x + 1f, y, width - 2f, 2.0f, 1.0f, palette.primary, palette.tertiary, false);
            Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, width - 0.8f, height - 0.8f, 5.1f, 0.8f,
                    palette.darkMode ? 0x26FFFFFF : 0x22000000);
        } else if (minimal) {
            Render2D.drawHudGlass(engine, x, y, width, height, 7.0f, screenW, screenH, palette,
                    Math.max(0.25f, hudModule.glassOpacity.asFloat() - 0.08f));
            Render2D.drawRoundedRect(vg, x + 4f, y + 5.5f, 2.2f, height - 11f, 1.1f, palette.primary);
        } else { // "Liquid Pill"
            Render2D.drawHudGlass(engine, x, y, width, height, height * 0.5f, screenW, screenH, palette,
                    hudModule.glassOpacity.asFloat());
        }

        float cy = y + height * 0.5f + (esports ? 0.8f : 0.4f);
        float cx;
        float brandFont = minimal ? 10.2f : (esports ? 10.4f : 11.0f);
        float segFont = minimal ? 9.2f : 9.6f;

        if (minimal) {
            cx = x + 11f;
        } else {
            Render2D.drawLogo(engine, x + 5.5f, y + (height - 16f) * 0.5f + (esports ? 0.5f : 0f), 16f, 4.5f);
            cx = x + 27.5f;
        }

        Render2D.drawTextBold(vg, brandText, cx, cy, brandFont,
                esports ? palette.primary : palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        cx += brandW;

        for (int i = 0; i < segCount; i++) {
            cx += 6.2f;
            if (esports) {
                Render2D.drawRoundedRect(vg, cx - 0.4f, cy - 5.2f, 0.9f, 10.4f, 0.45f,
                        AetherPalette.withAlpha(palette.outline, 150));
            } else {
                int dotCol = i == 0
                        ? AetherPalette.withAlpha(palette.primary, 200)
                        : AetherPalette.withAlpha(palette.outline, 165);
                Render2D.drawCircle(vg, cx, cy, i == 0 ? 1.55f : 1.3f, dotCol);
            }
            cx += 6.3f;

            int segCol;
            if (segWarning[i]) {
                segCol = palette.danger;
            } else if (segAccent[i]) {
                segCol = palette.primary;
            } else {
                segCol = palette.onSurfaceVariant;
            }
            Render2D.drawText(vg, segTexts[i], cx, cy, segFont, segCol,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            cx += segWidths[i];
        }
    }
}
