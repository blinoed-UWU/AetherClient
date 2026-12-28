package dev.aetherclient.client.render;

import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.resource.InputSupplier;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourcePack;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.nanovg.NanoVGGL3;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Bridges real Minecraft 1.21.11 textures into NanoVG:
 * - Live player skin faces (+ hat overlay) wrapped directly from OpenGL GlTexture handles
 *   with bounded LRU caching and accurate 64x64 / legacy 64x32 / HD aspect handling
 * - Crisp 16x16 item icons with multi-layer potion/leather/wolf-armor tinting and shield support
 * - 18x18 status effect sprites and active Resource Pack icon/title helpers
 * All handles are cached lazily and cleanly released on F3+T reload or client unload.
 */
public final class McTextureBridge {
    private static final int MISSING_SENTINEL = -1;
    private static final int MAX_SKIN_CACHE = 96;
    private static final int DEFAULT_LEATHER_COLOR = 0xFFA06540;
    private static final int DEFAULT_POTION_COLOR = 0xFF385DC6;
    private static final long PACK_POLL_INTERVAL_MS = 1500L;

    private record SkinEntry(int nvgImage, int width, int height) {}

    private long lastVg = 0L;
    private final LinkedHashMap<Integer, SkinEntry> skinHandleCache = new LinkedHashMap<>(128, 0.75f, true);
    private final Map<Item, Integer> itemImageCache = new IdentityHashMap<>(64);
    private final Map<Item, Integer> itemOverlayCache = new IdentityHashMap<>(32);
    private final Map<Identifier, Integer> effectImageCache = new HashMap<>(32);
    private int shieldEntityImg = 0;

    private String cachedPackId = null;
    private String cachedPackName = "Default";
    private int cachedPackIconImg = 0;
    private long lastPackCheckMs = 0L;

    /**
     * Draws a player's real 2D Minecraft skin face + hat layer inside a rounded square.
     * Supports modern 64x64, legacy 64x32, and HD skins without vertical stretching.
     * Falls back to a clean tonal monogram if the skin texture is not yet loaded.
     */
    public boolean drawPlayerHead(
            NanoVgEngine engine,
            MinecraftClient mc,
            AbstractClientPlayerEntity player,
            float x, float y, float size, float radius,
            float hurtFlash,
            AetherPalette palette,
            String fallbackName
    ) {
        Identifier skinId = null;
        if (player != null && mc != null && mc.getNetworkHandler() != null) {
            try {
                PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(player.getUuid());
                if (entry != null) {
                    SkinTextures st = entry.getSkinTextures();
                    if (st != null && st.body() != null) {
                        skinId = st.body().texturePath();
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return drawSkinHeadById(engine, mc, skinId, x, y, size, radius, hurtFlash, palette, fallbackName);
    }

    public boolean drawPlayerHead(
            NanoVgEngine engine,
            MinecraftClient mc,
            PlayerListEntry entry,
            float x, float y, float size, float radius,
            AetherPalette palette,
            String fallbackName
    ) {
        Identifier skinId = null;
        if (entry != null) {
            try {
                SkinTextures st = entry.getSkinTextures();
                if (st != null && st.body() != null) {
                    skinId = st.body().texturePath();
                }
            } catch (Throwable ignored) {
            }
        }
        return drawSkinHeadById(engine, mc, skinId, x, y, size, radius, 0f, palette, fallbackName);
    }

    private boolean drawSkinHeadById(
            NanoVgEngine engine,
            MinecraftClient mc,
            Identifier skinId,
            float x, float y, float size, float radius,
            float hurtFlash,
            AetherPalette palette,
            String fallbackName
    ) {
        long vg = engine.handle();
        lastVg = vg;
        SkinEntry skin = resolveSkinEntry(vg, mc, skinId);
        float r = Math.min(radius, size * 0.5f);

        if (skin != null && skin.nvgImage > 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                // Standard skin width is 64 units; face is at (8, 8) size 8x8 -> sheetW = size * 8.
                // Legacy 64x32 skins have height/width = 0.5 -> sheetH = sheetW * (h / w) = size * 4,
                // keeping face v=[8/32..16/32] = [0.25..0.50] at exact 1:1 square proportions.
                float sheetW = size * 8f;
                float aspect = skin.width > 0 ? ((float) skin.height / (float) skin.width) : 1.0f;
                float sheetH = sheetW * aspect;

                NVGPaint facePaint = NVGPaint.malloc(stack);
                NanoVG.nvgImagePattern(vg, x - size, y - size, sheetW, sheetH, 0f, skin.nvgImage, 1.0f, facePaint);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRoundedRect(vg, x, y, size, size, r);
                NanoVG.nvgFillPaint(vg, facePaint);
                NanoVG.nvgFill(vg);

                // Hat overlay is at (40, 8) size 8x8 in both 64x64 and 64x32 skins -> offset X by -5 * size
                NVGPaint hatPaint = NVGPaint.malloc(stack);
                NanoVG.nvgImagePattern(vg, x - size * 5f, y - size, sheetW, sheetH, 0f, skin.nvgImage, 1.0f, hatPaint);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRoundedRect(vg, x, y, size, size, r);
                NanoVG.nvgFillPaint(vg, hatPaint);
                NanoVG.nvgFill(vg);
            }
            if (hurtFlash > 0.01f) {
                int alpha = Math.round(Math.min(1f, hurtFlash) * 125f);
                Render2D.drawRoundedRect(vg, x, y, size, size, r, AetherPalette.withAlpha(0xFFFF3B30, alpha));
            }
            Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, size - 0.8f, size - 0.8f,
                    Math.max(0f, r - 0.4f), 0.8f, palette.darkMode ? 0x26FFFFFF : 0x24000000);
            return true;
        }

        // Clean geometric fallback avatar
        Render2D.drawRoundedGradient(vg, x, y, size, size, r,
                AetherPalette.withAlpha(palette.primary, 175),
                AetherPalette.withAlpha(palette.tertiary, 155), true);
        String initial = (fallbackName != null && !fallbackName.isEmpty())
                ? fallbackName.substring(0, 1).toUpperCase(Locale.ROOT)
                : "?";
        Render2D.drawTextBold(vg, initial, x + size * 0.5f, y + size * 0.5f + 0.5f,
                Math.max(8f, size * 0.46f), palette.onPrimary,
                NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        if (hurtFlash > 0.01f) {
            int alpha = Math.round(Math.min(1f, hurtFlash) * 115f);
            Render2D.drawRoundedRect(vg, x, y, size, size, r, AetherPalette.withAlpha(0xFFFF3B30, alpha));
        }
        return false;
    }

    private SkinEntry resolveSkinEntry(long vg, MinecraftClient mc, Identifier skinId) {
        if (mc == null || skinId == null || mc.getTextureManager() == null) {
            return null;
        }
        try {
            AbstractTexture tex = mc.getTextureManager().getTexture(skinId);
            if (tex == null || !(tex.getGlTexture() instanceof GlTexture glTex) || glTex.isClosed()) {
                return null;
            }
            int glId = glTex.getGlId();
            if (glId <= 0) {
                return null;
            }
            int texW = glTex.getWidth(0);
            int texH = glTex.getHeight(0);
            if (texW <= 0 || texH <= 0) {
                texW = 64;
                texH = 64;
            }

            SkinEntry cached = skinHandleCache.get(glId);
            if (cached != null) {
                if (cached.width == texW && cached.height == texH) {
                    return cached;
                }
                if (cached.nvgImage > 0) {
                    NanoVG.nvgDeleteImage(vg, cached.nvgImage);
                }
                skinHandleCache.remove(glId);
            }

            int created = NanoVGGL3.nvglCreateImageFromHandle(
                    vg, glId, texW, texH, NanoVG.NVG_IMAGE_NEAREST | NanoVGGL3.NVG_IMAGE_NODELETE
            );
            if (created <= 0) {
                return null;
            }
            SkinEntry entry = new SkinEntry(created, texW, texH);
            skinHandleCache.put(glId, entry);
            evictStaleSkinsIfNeeded(vg);
            return entry;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void evictStaleSkinsIfNeeded(long vg) {
        if (skinHandleCache.size() <= MAX_SKIN_CACHE) {
            return;
        }
        Iterator<Map.Entry<Integer, SkinEntry>> it = skinHandleCache.entrySet().iterator();
        while (skinHandleCache.size() > MAX_SKIN_CACHE && it.hasNext()) {
            SkinEntry evicted = it.next().getValue();
            it.remove();
            if (vg != 0L && evicted != null && evicted.nvgImage > 0) {
                NanoVG.nvgDeleteImage(vg, evicted.nvgImage);
            }
        }
    }

    /**
     * Draws a crisp real Minecraft item icon loaded from the active Resource Pack,
     * applying accurate per-layer tinting for potions, tipped arrows, leather armor, wolf armor,
     * and rendering genuine/procedural shields rather than an iron ingot placeholder.
     */
    public boolean drawItemIcon(
            NanoVgEngine engine,
            MinecraftClient mc,
            ItemStack stack,
            float x, float y, float size,
            AetherPalette palette
    ) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        long vg = engine.handle();
        lastVg = vg;
        Item item = stack.getItem();
        Identifier id = Registries.ITEM.getId(item);
        String ns = id.getNamespace();
        String path = id.getPath();

        if ("shield".equals(path)) {
            return drawShieldIcon(vg, mc, stack, item, x, y, size, palette);
        }

        boolean drawn;
        if (isPotionItem(path)) {
            int liquidImg = resolveOverlayNvgImage(vg, mc, item, ns, "textures/item/potion_overlay.png");
            int bottleImg = resolveItemNvgImage(vg, mc, item);
            int tint = resolvePotionTint(stack);
            if (liquidImg > 0 || bottleImg > 0) {
                if (liquidImg > 0) {
                    drawTexturedQuad(vg, liquidImg, x, y, size, tint);
                }
                if (bottleImg > 0) {
                    drawTexturedQuad(vg, bottleImg, x, y, size, 0);
                }
                drawn = true;
            } else {
                drawn = false;
            }
        } else if ("tipped_arrow".equals(path)) {
            int headImg = resolveOverlayNvgImage(vg, mc, item, ns, "textures/item/tipped_arrow_head.png");
            int baseImg = resolveItemNvgImage(vg, mc, item);
            int tint = resolvePotionTint(stack);
            if (headImg > 0 || baseImg > 0) {
                if (headImg > 0) {
                    drawTexturedQuad(vg, headImg, x, y, size, tint);
                }
                if (baseImg > 0) {
                    drawTexturedQuad(vg, baseImg, x, y, size, 0);
                }
                drawn = true;
            } else {
                drawn = false;
            }
        } else if (isLeatherDyeableItem(path)) {
            int baseImg = resolveItemNvgImage(vg, mc, item);
            int overlayImg = resolveOverlayNvgImage(vg, mc, item, ns, "textures/item/" + path + "_overlay.png");
            int dyeTint = resolveDyedTint(stack, DEFAULT_LEATHER_COLOR);
            if (baseImg > 0) {
                drawTexturedQuad(vg, baseImg, x, y, size, dyeTint);
                if (overlayImg > 0) {
                    drawTexturedQuad(vg, overlayImg, x, y, size, 0);
                }
                drawn = true;
            } else {
                drawn = false;
            }
        } else if ("wolf_armor".equals(path)) {
            int baseImg = resolveItemNvgImage(vg, mc, item);
            if (baseImg > 0) {
                drawTexturedQuad(vg, baseImg, x, y, size, 0);
                int dyeTint = resolveDyedTint(stack, 0);
                if (dyeTint != 0) {
                    int overlayImg = resolveOverlayNvgImage(vg, mc, item, ns, "textures/item/wolf_armor_overlay.png");
                    if (overlayImg > 0) {
                        drawTexturedQuad(vg, overlayImg, x, y, size, dyeTint);
                    }
                }
                drawn = true;
            } else {
                drawn = false;
            }
        } else {
            int img = resolveItemNvgImage(vg, mc, item);
            if (img > 0) {
                int tint = resolveItemTint(stack);
                drawTexturedQuad(vg, img, x, y, size, tint);
                drawn = true;
            } else {
                drawn = false;
            }
        }

        if (drawn) {
            if (stack.hasGlint()) {
                Render2D.drawRoundedRect(vg, x, y, size, size, size * 0.22f, 0x26A855F7);
            }
            return true;
        }

        // Crisp minimalist geometric block/item fallback (never raw 2-letter acronyms)
        int color = resolveFallbackItemColor(stack, palette);
        float pad = size * 0.14f;
        Render2D.drawRoundedRect(vg, x + pad, y + pad, size - pad * 2f, size - pad * 2f,
                Math.max(2f, size * 0.22f), AetherPalette.withAlpha(color, 185));
        Render2D.drawRoundedOutline(vg, x + pad, y + pad, size - pad * 2f, size - pad * 2f,
                Math.max(2f, size * 0.22f), 0.8f, AetherPalette.withAlpha(0xFFFFFFFF, 110));
        return false;
    }

    private boolean drawShieldIcon(
            long vg,
            MinecraftClient mc,
            ItemStack stack,
            Item item,
            float x, float y, float size,
            AetherPalette palette
    ) {
        // 1. Prefer a custom 2D shield item sprite if provided by the user's Resource Pack
        int customItemImg = resolveItemNvgImage(vg, mc, item);
        if (customItemImg > 0) {
            drawTexturedQuad(vg, customItemImg, x, y, size, 0);
            if (stack.hasGlint()) {
                Render2D.drawRoundedRect(vg, x, y, size, size, size * 0.22f, 0x26A855F7);
            }
            return true;
        }

        // 2. Sample Minecraft's genuine 64x64 entity shield front plate (u=1..13, v=1..23)
        int entityImg = resolveShieldEntityImage(vg, mc);
        int bannerTint = resolveShieldBannerColor(stack);
        if (entityImg > 0) {
            float drawH = size * 0.92f;
            float drawW = drawH * (12f / 22f);
            float dx = x + (size - drawW) * 0.5f;
            float dy = y + (size - drawH) * 0.5f;
            float pxW = drawW / 12f;
            float pxH = drawH / 22f;
            try (MemoryStack mem = MemoryStack.stackPush()) {
                NVGPaint paint = NVGPaint.malloc(mem);
                NanoVG.nvgImagePattern(vg, dx - pxW, dy - pxH, 64f * pxW, 64f * pxH, 0f, entityImg, 1.0f, paint);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRect(vg, dx, dy, drawW, drawH);
                NanoVG.nvgFillPaint(vg, paint);
                NanoVG.nvgFill(vg);
            }
            if (bannerTint != 0) {
                Render2D.drawRoundedRect(vg, dx + pxW, dy + pxH, drawW - pxW * 2f, drawH - pxH * 2f,
                        Math.max(0.6f, pxW * 0.4f), AetherPalette.withAlpha(bannerTint, 180));
            }
            if (stack.hasGlint()) {
                Render2D.drawRoundedRect(vg, dx, dy, drawW, drawH, Math.max(1f, drawW * 0.14f), 0x2AA855F7);
            }
            return true;
        }

        // 3. Crisp procedural Minecraft shield fallback (oak plank center + iron rim + rivets)
        drawProceduralShieldIcon(vg, x, y, size, bannerTint, stack.hasGlint(), palette);
        return true;
    }

    private static void drawProceduralShieldIcon(
            long vg, float x, float y, float size,
            int bannerTint, boolean glint, AetherPalette palette
    ) {
        float drawH = size * 0.88f;
        float drawW = drawH * 0.62f;
        float dx = x + (size - drawW) * 0.5f;
        float dy = y + (size - drawH) * 0.5f;
        float rim = Math.max(1.2f, size * 0.085f);
        float rad = Math.max(1.4f, size * 0.11f);
        int woodCol = bannerTint != 0 ? bannerTint : 0xFF9E7445;
        int woodDark = bannerTint != 0 ? AetherPalette.lerpArgb(bannerTint, 0xFF1F1710, 0.28f) : 0xFF7B5630;
        int ironCol = palette.darkMode ? 0xFFC8CDD6 : 0xFF8C94A3;

        Render2D.drawRoundedGradient(vg, dx, dy, drawW, drawH, rad, woodCol, woodDark, true);
        Render2D.drawRoundedOutline(vg, dx + rim * 0.5f, dy + rim * 0.5f,
                drawW - rim, drawH - rim, Math.max(0.8f, rad - rim * 0.4f), rim, ironCol);
        float boss = Math.max(1.4f, size * 0.10f);
        Render2D.drawCircle(vg, dx + drawW * 0.5f, dy + drawH * 0.46f, boss, ironCol);
        if (glint) {
            Render2D.drawRoundedRect(vg, dx, dy, drawW, drawH, rad, 0x2AA855F7);
        }
    }

    private int resolveShieldEntityImage(long vg, MinecraftClient mc) {
        if (shieldEntityImg != 0) {
            return shieldEntityImg == MISSING_SENTINEL ? 0 : shieldEntityImg;
        }
        if (mc == null || mc.getResourceManager() == null) {
            return 0;
        }
        int img = loadPngFromResources(vg, mc, Identifier.of("minecraft", "textures/entity/shield_base_nopattern.png"));
        shieldEntityImg = img > 0 ? img : MISSING_SENTINEL;
        return img;
    }

    private static void drawTexturedQuad(long vg, int img, float x, float y, float size, int tintRgb) {
        try (MemoryStack mem = MemoryStack.stackPush()) {
            NVGPaint paint = NVGPaint.malloc(mem);
            NanoVG.nvgImagePattern(vg, x, y, size, size, 0f, img, 1.0f, paint);
            if (tintRgb != 0) {
                NVGColor c = NanoVgEngine.argbToNvg(0xFF000000 | (tintRgb & 0x00FFFFFF), NVGColor.malloc(mem));
                paint.innerColor(c);
            }
            NanoVG.nvgBeginPath(vg);
            NanoVG.nvgRect(vg, x, y, size, size);
            NanoVG.nvgFillPaint(vg, paint);
            NanoVG.nvgFill(vg);
        }
    }

    /**
     * Draws a real Minecraft status effect icon loaded from textures/mob_effect/<path>.png.
     */
    public boolean drawStatusEffectIcon(
            NanoVgEngine engine,
            MinecraftClient mc,
            RegistryEntry<StatusEffect> effectEntry,
            float x, float y, float size
    ) {
        if (effectEntry == null) {
            return false;
        }
        long vg = engine.handle();
        lastVg = vg;
        Identifier id = effectEntry.getKey().map(k -> k.getValue()).orElse(null);
        int img = resolveEffectNvgImage(vg, mc, id);
        if (img > 0) {
            drawTexturedQuad(vg, img, x, y, size, 0);
            return true;
        }
        int col = 0xFF000000 | (effectEntry.value().getColor() & 0xFFFFFF);
        Render2D.drawCircle(vg, x + size * 0.5f, y + size * 0.5f, size * 0.34f, col);
        return false;
    }

    /**
     * Returns the display name of the highest-priority enabled user resource pack
     * (or "Default" when only built-in packs are active). Cached and polled cleanly with zero per-frame I/O.
     */
    public String getActiveResourcePackName(MinecraftClient mc) {
        refreshActivePackMetadata(0L, mc, false);
        return cachedPackName != null ? cachedPackName : "Default";
    }

    /**
     * Draws the active top Resource Pack's {@code pack.png} icon inside a rounded square.
     * Falls back to a crisp tonal emblem if no pack icon is present.
     */
    public boolean drawActiveResourcePackIcon(
            NanoVgEngine engine,
            MinecraftClient mc,
            float x, float y, float size, float radius,
            AetherPalette palette
    ) {
        long vg = engine.handle();
        lastVg = vg;
        refreshActivePackMetadata(vg, mc, true);
        float r = Math.min(radius, size * 0.5f);

        if (cachedPackIconImg > 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                NVGPaint paint = NVGPaint.malloc(stack);
                NanoVG.nvgImagePattern(vg, x, y, size, size, 0f, cachedPackIconImg, 1.0f, paint);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRoundedRect(vg, x, y, size, size, r);
                NanoVG.nvgFillPaint(vg, paint);
                NanoVG.nvgFill(vg);
            }
            Render2D.drawRoundedOutline(vg, x + 0.4f, y + 0.4f, size - 0.8f, size - 0.8f,
                    Math.max(0f, r - 0.4f), 0.8f, palette.darkMode ? 0x28FFFFFF : 0x24000000);
            return true;
        }

        Render2D.drawRoundedGradient(vg, x, y, size, size, r,
                AetherPalette.withAlpha(palette.primary, 170),
                AetherPalette.withAlpha(palette.tertiary, 150), true);
        Render2D.drawIcon(vg, Render2D.IconType.FOLDER, x + size * 0.5f, y + size * 0.5f,
                size * 0.54f, palette.onPrimary);
        return false;
    }

    private void refreshActivePackMetadata(long vg, MinecraftClient mc, boolean loadIcon) {
        if (mc == null) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        boolean iconNeeded = loadIcon && cachedPackIconImg == 0 && vg != 0L;
        if (!iconNeeded && cachedPackId != null && (nowMs - lastPackCheckMs) < PACK_POLL_INTERVAL_MS) {
            return;
        }
        lastPackCheckMs = nowMs;

        ResourcePackManager packMgr = mc.getResourcePackManager();
        if (packMgr == null) {
            return;
        }
        Collection<ResourcePackProfile> enabled = packMgr.getEnabledProfiles();
        if (enabled == null || enabled.isEmpty()) {
            return;
        }

        List<ResourcePackProfile> list = new ArrayList<>(enabled);
        ResourcePackProfile selected = null;
        for (int i = list.size() - 1; i >= 0; i--) {
            ResourcePackProfile prof = list.get(i);
            if (prof == null) {
                continue;
            }
            String id = prof.getId();
            if (!isBuiltinPackId(id)) {
                selected = prof;
                break;
            }
        }
        if (selected == null) {
            selected = list.get(list.size() - 1);
        }
        if (selected == null) {
            return;
        }

        String nextId = selected.getId();
        boolean changed = !nextId.equals(cachedPackId);
        if (changed) {
            long delVg = vg != 0L ? vg : lastVg;
            if (delVg != 0L && cachedPackIconImg > 0) {
                NanoVG.nvgDeleteImage(delVg, cachedPackIconImg);
            }
            cachedPackIconImg = 0;
            cachedPackId = nextId;
            String title = selected.getDisplayName() != null ? selected.getDisplayName().getString() : nextId;
            cachedPackName = sanitizePackTitle(title, nextId);
        }

        if (loadIcon && vg != 0L && cachedPackIconImg == 0) {
            int img = loadPackIconImage(vg, mc, selected);
            cachedPackIconImg = img > 0 ? img : MISSING_SENTINEL;
        }
    }

    private static boolean isBuiltinPackId(String id) {
        if (id == null) {
            return true;
        }
        return "vanilla".equals(id)
                || "fabric".equals(id)
                || "programmer_art".equals(id)
                || "high_contrast".equals(id)
                || id.startsWith("fabric-");
    }

    private static String sanitizePackTitle(String title, String fallbackId) {
        String raw = (title != null && !title.isBlank()) ? title : fallbackId;
        if (raw == null) {
            return "Default";
        }
        String clean = raw.replaceAll("\u00A7.", "").trim();
        if (clean.startsWith("file/")) {
            clean = clean.substring(5);
        }
        if (clean.endsWith(".zip")) {
            clean = clean.substring(0, clean.length() - 4);
        }
        return clean.isEmpty() ? "Default" : clean;
    }

    private static int loadPackIconImage(long vg, MinecraftClient mc, ResourcePackProfile profile) {
        try (ResourcePack pack = profile.createResourcePack()) {
            if (pack != null) {
                InputSupplier<InputStream> supplier = pack.openRoot("pack.png");
                if (supplier != null) {
                    try (InputStream is = supplier.get()) {
                        int img = createImageFromStream(vg, is, 0);
                        if (img > 0) {
                            return img;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (mc.getResourceManager() != null) {
            return loadPngFromResources(vg, mc, Identifier.of("minecraft", "textures/misc/unknown_pack.png"));
        }
        return 0;
    }

    private int resolveItemNvgImage(long vg, MinecraftClient mc, Item item) {
        Integer cached = itemImageCache.get(item);
        if (cached != null) {
            return cached == MISSING_SENTINEL ? 0 : cached;
        }
        if (mc == null || mc.getResourceManager() == null) {
            return 0;
        }

        Identifier id = Registries.ITEM.getId(item);
        String ns = id.getNamespace();
        String path = mapSpecialItemTexturePath(id.getPath());

        String[] candidates = {
                "textures/item/" + path + ".png",
                "textures/block/" + path + ".png",
                "textures/block/" + path + "_front.png",
                "textures/block/" + path + "_side.png",
                "textures/block/" + path + "_top.png"
        };

        for (String rel : candidates) {
            int img = loadPngFromResources(vg, mc, Identifier.of(ns, rel));
            if (img > 0) {
                itemImageCache.put(item, img);
                return img;
            }
        }
        itemImageCache.put(item, MISSING_SENTINEL);
        return 0;
    }

    private int resolveOverlayNvgImage(long vg, MinecraftClient mc, Item item, String namespace, String relativePath) {
        Integer cached = itemOverlayCache.get(item);
        if (cached != null) {
            return cached == MISSING_SENTINEL ? 0 : cached;
        }
        if (mc == null || mc.getResourceManager() == null) {
            return 0;
        }
        int img = loadPngFromResources(vg, mc, Identifier.of(namespace, relativePath));
        itemOverlayCache.put(item, img > 0 ? img : MISSING_SENTINEL);
        return img;
    }

    private int resolveEffectNvgImage(long vg, MinecraftClient mc, Identifier effectId) {
        if (effectId == null) {
            return 0;
        }
        Integer cached = effectImageCache.get(effectId);
        if (cached != null) {
            return cached == MISSING_SENTINEL ? 0 : cached;
        }
        if (mc == null || mc.getResourceManager() == null) {
            return 0;
        }
        Identifier texId = Identifier.of(effectId.getNamespace(), "textures/mob_effect/" + effectId.getPath() + ".png");
        int img = loadPngFromResources(vg, mc, texId);
        effectImageCache.put(effectId, img > 0 ? img : MISSING_SENTINEL);
        return img;
    }

    private static int loadPngFromResources(long vg, MinecraftClient mc, Identifier resId) {
        try {
            Optional<Resource> opt = mc.getResourceManager().getResource(resId);
            if (opt.isEmpty()) {
                return 0;
            }
            try (InputStream is = opt.get().getInputStream()) {
                return createImageFromStream(vg, is, NanoVG.NVG_IMAGE_NEAREST);
            }
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int createImageFromStream(long vg, InputStream is, int flags) {
        if (is == null) {
            return 0;
        }
        try {
            byte[] bytes = is.readAllBytes();
            if (bytes.length < 16) {
                return 0;
            }
            ByteBuffer buf = MemoryUtil.memAlloc(bytes.length);
            try {
                buf.put(bytes);
                buf.flip();
                return NanoVG.nvgCreateImageMem(vg, flags, buf);
            } finally {
                MemoryUtil.memFree(buf);
            }
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static String mapSpecialItemTexturePath(String path) {
        return switch (path) {
            case "enchanted_golden_apple" -> "golden_apple";
            case "crossbow" -> "crossbow_standby";
            case "compass", "recovery_compass" -> "compass_16";
            case "clock" -> "clock_00";
            case "tipped_arrow" -> "tipped_arrow_base";
            default -> path;
        };
    }

    private static boolean isPotionItem(String path) {
        return "potion".equals(path)
                || "splash_potion".equals(path)
                || "lingering_potion".equals(path);
    }

    private static boolean isLeatherDyeableItem(String path) {
        return "leather_helmet".equals(path)
                || "leather_chestplate".equals(path)
                || "leather_leggings".equals(path)
                || "leather_boots".equals(path)
                || "leather_horse_armor".equals(path);
    }

    private static int resolvePotionTint(ItemStack stack) {
        try {
            PotionContentsComponent potion = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (potion != null) {
                return 0xFF000000 | (potion.getColor() & 0x00FFFFFF);
            }
        } catch (Throwable ignored) {
        }
        return DEFAULT_POTION_COLOR;
    }

    private static int resolveDyedTint(ItemStack stack, int defaultArgb) {
        try {
            DyedColorComponent dyed = stack.get(DataComponentTypes.DYED_COLOR);
            if (dyed != null) {
                return 0xFF000000 | (dyed.rgb() & 0x00FFFFFF);
            }
        } catch (Throwable ignored) {
        }
        return defaultArgb;
    }

    private static int resolveShieldBannerColor(ItemStack stack) {
        try {
            DyeColor base = stack.get(DataComponentTypes.BASE_COLOR);
            if (base != null) {
                return 0xFF000000 | (base.getEntityColor() & 0x00FFFFFF);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static int resolveItemTint(ItemStack stack) {
        try {
            PotionContentsComponent potion = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (potion != null) {
                return potion.getColor();
            }
            DyedColorComponent dyed = stack.get(DataComponentTypes.DYED_COLOR);
            if (dyed != null) {
                return dyed.rgb();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static int resolveFallbackItemColor(ItemStack stack, AetherPalette palette) {
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        if (id.contains("netherite")) {
            return 0xFF6B5B7B;
        }
        if (id.contains("diamond")) {
            return 0xFF38BDF8;
        }
        if (id.contains("gold")) {
            return 0xFFFBBF24;
        }
        if (id.contains("iron")) {
            return 0xFFD1D5DB;
        }
        if (id.contains("emerald")) {
            return 0xFF10B981;
        }
        if (id.contains("redstone")) {
            return 0xFFEF4444;
        }
        if (id.contains("obsidian") || id.contains("shulker")) {
            return 0xFF8B5CF6;
        }
        return palette.primary;
    }

    /**
     * Releases all cached NanoVG image handles using the last active NanoVG context.
     * Safe to invoke on F3+T resource reloads and client unload.
     */
    public void clear() {
        clear(lastVg);
        lastVg = 0L;
    }

    public void clear(long vg) {
        if (vg != 0L) {
            for (SkinEntry entry : skinHandleCache.values()) {
                if (entry != null && entry.nvgImage > 0) {
                    NanoVG.nvgDeleteImage(vg, entry.nvgImage);
                }
            }
            for (int img : itemImageCache.values()) {
                if (img > 0) {
                    NanoVG.nvgDeleteImage(vg, img);
                }
            }
            for (int img : itemOverlayCache.values()) {
                if (img > 0) {
                    NanoVG.nvgDeleteImage(vg, img);
                }
            }
            for (int img : effectImageCache.values()) {
                if (img > 0) {
                    NanoVG.nvgDeleteImage(vg, img);
                }
            }
            if (shieldEntityImg > 0) {
                NanoVG.nvgDeleteImage(vg, shieldEntityImg);
            }
            if (cachedPackIconImg > 0) {
                NanoVG.nvgDeleteImage(vg, cachedPackIconImg);
            }
        }
        skinHandleCache.clear();
        itemImageCache.clear();
        itemOverlayCache.clear();
        effectImageCache.clear();
        shieldEntityImg = 0;
        cachedPackIconImg = 0;
        cachedPackId = null;
        cachedPackName = "Default";
        lastPackCheckMs = 0L;
    }
}
