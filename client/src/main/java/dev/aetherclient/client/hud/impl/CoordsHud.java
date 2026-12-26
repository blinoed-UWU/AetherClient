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
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

/**
 * Coordinates HUD supporting Stacked and Horizontal layouts, optional Nether/Overworld linked
 * coordinates, Biome (dimension-keyed 4x4x4 cache, zero reflection), Chunk coordinates, and
 * Facing axis badge, with zero duplicate measurement between {@link #prepareSize} and {@link #render}.
 */
public final class CoordsHud extends HudElement {
    private static final String[] FACING_RU = {"Ю (+Z)", "З (-X)", "С (-Z)", "В (+X)"};
    private static final String[] FACING_EN = {"S (+Z)", "W (-X)", "N (-Z)", "E (+X)"};

    private final HudModule hudModule;

    // Dimension-safe biome lookup cache keyed by RegistryKey<World> + (bx>>2, by>>2, bz>>2)
    private RegistryKey<World> cachedBiomeDim;
    private int cachedQBX = Integer.MIN_VALUE;
    private int cachedQBY = Integer.MIN_VALUE;
    private int cachedQBZ = Integer.MIN_VALUE;
    private String cachedBiomeText = "";

    // Per-frame prepared layout cache (zero duplicate formatting/measurement)
    private long preparedFrameId = -1L;
    private boolean preparedHorizontal = false;
    private String prepMainCoords = "";
    private String prepBadgeText = "";
    private String prepSubLine1 = "";
    private String prepSubLine2 = "";
    private String prepHorizFull = "";
    private float prepBadgeW = 0f;

    public CoordsHud(HudModule hudModule) {
        super("coords", "Координаты", 0.012f, 0.088f);
        setTitleEn("Coordinates");
        this.hudModule = hudModule;
        this.width = 168f;
        this.height = 38f;
    }

    @Override
    public boolean isActive() {
        return hudModule.isEnabled() && hudModule.coords.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        hudModule.coords.setValue(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleCoords;
    }

    private String resolveBiomeCached(MinecraftClient mc, int bx, int by, int bz) {
        if (mc == null || mc.world == null) {
            return "";
        }
        RegistryKey<World> dim = mc.world.getRegistryKey();
        int qx = bx >> 2;
        int qy = by >> 2;
        int qz = bz >> 2;
        if (dim == cachedBiomeDim && qx == cachedQBX && qy == cachedQBY && qz == cachedQBZ) {
            return cachedBiomeText;
        }
        cachedBiomeDim = dim;
        cachedQBX = qx;
        cachedQBY = qy;
        cachedQBZ = qz;
        try {
            RegistryEntry<Biome> entry = mc.world.getBiome(new BlockPos(bx, by, bz));
            String path = entry != null ? entry.getKey().map(k -> k.getValue().getPath()).orElse("") : "";
            cachedBiomeText = prettifyBiomePath(path);
        } catch (Throwable ignored) {
            cachedBiomeText = "";
        }
        return cachedBiomeText;
    }

    static String prettifyBiomePath(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(path.length());
        boolean capNext = true;
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '_') {
                sb.append(' ');
                capNext = true;
            } else if (capNext) {
                sb.append(Character.toUpperCase(c));
                capNext = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String resolveFacingLabel(MinecraftClient mc) {
        float yaw = (mc != null && mc.player != null) ? mc.player.getYaw() : 180f;
        float norm = ((yaw % 360f) + 360f) % 360f;
        int quadrant = Math.round(norm / 90f) % 4;
        return I18n.tr(FACING_RU[quadrant], FACING_EN[quadrant]);
    }

    private void buildAndMeasure(MinecraftClient mc, long vg) {
        int px = (mc != null && mc.player != null) ? (int) Math.floor(mc.player.getX()) : 0;
        int py = (mc != null && mc.player != null) ? (int) Math.floor(mc.player.getY()) : 64;
        int pz = (mc != null && mc.player != null) ? (int) Math.floor(mc.player.getZ()) : 0;

        String dimPath = (mc != null && mc.world != null)
                ? mc.world.getRegistryKey().getValue().getPath()
                : "overworld";
        String dimLabel;
        String altCoords = "";
        if ("the_nether".equals(dimPath)) {
            dimLabel = I18n.tr("Незер", "Nether");
            altCoords = I18n.tr("Мир: ", "OW: ") + (px * 8) + ", " + (pz * 8);
        } else if ("the_end".equals(dimPath)) {
            dimLabel = I18n.tr("Энд", "End");
        } else {
            dimLabel = I18n.tr("Мир", "OW");
            altCoords = I18n.tr("Незер: ", "Nether: ") + Math.floorDiv(px, 8) + ", " + Math.floorDiv(pz, 8);
        }

        boolean showFacing = hudModule.coordsShowFacing.isEnabled();
        boolean showBiome = hudModule.coordsShowBiome.isEnabled();
        boolean showChunk = hudModule.coordsShowChunk.isEnabled();
        preparedHorizontal = "В строку".equals(hudModule.coordsLayout.getValue());

        String facing = showFacing ? resolveFacingLabel(mc) : "";
        String biome = showBiome ? resolveBiomeCached(mc, px, py, pz) : "";
        String chunk = showChunk ? ("C: " + (px >> 4) + ", " + (pz >> 4)) : "";

        prepMainCoords = String.format(Locale.ROOT, "XYZ  %d, %d, %d", px, py, pz);
        prepBadgeText = showFacing ? facing : dimLabel;
        prepBadgeW = Render2D.measureTextBold(vg, prepBadgeText, 8.6f) + 11f;

        if (preparedHorizontal) {
            StringBuilder sb = new StringBuilder(64);
            sb.append(prepMainCoords);
            if (!altCoords.isEmpty()) {
                sb.append("  ·  ").append(altCoords);
            }
            if (!chunk.isEmpty()) {
                sb.append("  ·  ").append(chunk);
            }
            if (!biome.isEmpty()) {
                sb.append("  ·  ").append(biome);
            }
            prepHorizFull = sb.toString();
            float textW = Render2D.measureTextBold(vg, prepHorizFull, 9.6f);
            this.width = textW + prepBadgeW + 24f;
            this.height = 26f;
        } else {
            // Stacked layout
            StringBuilder line1 = new StringBuilder(36);
            if (!altCoords.isEmpty()) {
                line1.append(altCoords);
            }
            if (!chunk.isEmpty()) {
                if (line1.length() > 0) line1.append("  ·  ");
                line1.append(chunk);
            }
            prepSubLine1 = line1.toString();
            prepSubLine2 = biome;
            if (prepSubLine1.isEmpty() && !prepSubLine2.isEmpty()) {
                prepSubLine1 = prepSubLine2;
                prepSubLine2 = "";
            }

            float mainW = Render2D.measureTextBold(vg, prepMainCoords, 10.4f) + prepBadgeW + 24f;
            float sub1W = prepSubLine1.isEmpty() ? 0f : (Render2D.measureText(vg, prepSubLine1, 8.9f) + 20f);
            float sub2W = prepSubLine2.isEmpty() ? 0f : (Render2D.measureText(vg, prepSubLine2, 8.7f) + 20f);
            this.width = Math.max(mainW, Math.max(sub1W, sub2W));
            int extraLines = (prepSubLine1.isEmpty() ? 0 : 1) + (prepSubLine2.isEmpty() ? 0 : 1);
            this.height = 25f + extraLines * 13f;
        }
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        this.elementScale = hudModule.scaleCoords.asFloat();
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

        Render2D.drawHudGlass(engine, x, y, width, height, 8.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());

        if (preparedHorizontal) {
            float midY = y + height * 0.5f;
            Render2D.drawTextBold(vg, prepHorizFull, x + 9.5f, midY + 0.3f, 9.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            float badgeX = x + width - prepBadgeW - 6f;
            Render2D.drawRoundedRect(vg, badgeX, midY - 7.5f, prepBadgeW, 15f, 5f,
                    AetherPalette.withAlpha(palette.primaryContainer, 215));
            Render2D.drawTextBold(vg, prepBadgeText, badgeX + prepBadgeW * 0.5f, midY + 0.3f, 8.6f,
                    palette.onPrimaryContainer, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            return;
        }

        Render2D.drawTextBold(vg, prepMainCoords, x + 9.5f, y + 13f, 10.4f, palette.onSurface,
                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

        float badgeX = x + width - prepBadgeW - 6.5f;
        Render2D.drawRoundedRect(vg, badgeX, y + 5.5f, prepBadgeW, 15f, 5f,
                AetherPalette.withAlpha(palette.primaryContainer, 215));
        Render2D.drawTextBold(vg, prepBadgeText, badgeX + prepBadgeW * 0.5f, y + 13.2f, 8.6f,
                palette.onPrimaryContainer, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

        float subY = y + 27.5f;
        if (!prepSubLine1.isEmpty()) {
            Render2D.drawText(vg, prepSubLine1, x + 9.5f, subY, 8.9f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            subY += 13f;
        }
        if (!prepSubLine2.isEmpty()) {
            Render2D.drawText(vg, prepSubLine2, x + 9.5f, subY, 8.7f, palette.primary,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        }
    }
}
