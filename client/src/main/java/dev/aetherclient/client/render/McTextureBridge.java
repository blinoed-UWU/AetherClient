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
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.nanovg.NanoVGGL3;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Bridges real Minecraft 1.21.11 textures into NanoVG:
 * - Live player skin faces (+ hat overlay) wrapped directly from OpenGL GlTexture handles
 * - Crisp 16x16 item icons and 18x18 status effect sprites loaded from active Resource Packs
 * All handles are cached lazily and cleanly released on unload.
 */
public final class McTextureBridge {
    private static final int MISSING_SENTINEL = -1;

    private final Map<Integer, Integer> skinHandleCache = new HashMap<>(32);
    private final Map<Item, Integer> itemImageCache = new IdentityHashMap<>(64);
    private final Map<Identifier, Integer> effectImageCache = new HashMap<>(32);

    /**
     * Draws a player's real 2D Minecraft skin face + hat layer inside a rounded square.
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
            } catch (Throwable ignored) {}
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
            } catch (Throwable ignored) {}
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
        int nvgImg = resolveSkinNvgImage(vg, mc, skinId);
        float r = Math.min(radius, size * 0.5f);

        if (nvgImg > 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                NVGPaint facePaint = NVGPaint.malloc(stack);
                // 64x64 skin texture: face is at (8, 8) size 8x8 -> scale full sheet to size * 8
                float sheet = size * 8f;
                NanoVG.nvgImagePattern(vg, x - size, y - size, sheet, sheet, 0f, nvgImg, 1.0f, facePaint);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRoundedRect(vg, x, y, size, size, r);
                NanoVG.nvgFillPaint(vg, facePaint);
                NanoVG.nvgFill(vg);

                // Hat overlay is at (40, 8) size 8x8 -> offset X by -5 * size
                NVGPaint hatPaint = NVGPaint.malloc(stack);
                NanoVG.nvgImagePattern(vg, x - size * 5f, y - size, sheet, sheet, 0f, nvgImg, 1.0f, hatPaint);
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
                ? fallbackName.substring(0, 1).toUpperCase(java.util.Locale.ROOT)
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

    private int resolveSkinNvgImage(long vg, MinecraftClient mc, Identifier skinId) {
        if (mc == null || skinId == null || mc.getTextureManager() == null) return 0;
        try {
            AbstractTexture tex = mc.getTextureManager().getTexture(skinId);
            if (tex == null || !(tex.getGlTexture() instanceof GlTexture glTex)) return 0;
            int glId = glTex.getGlId();
            if (glId <= 0) return 0;
            Integer cached = skinHandleCache.get(glId);
            if (cached != null) return cached;
            int created = NanoVGGL3.nvglCreateImageFromHandle(
                    vg, glId, 64, 64, NanoVG.NVG_IMAGE_NEAREST | NanoVGGL3.NVG_IMAGE_NODELETE
            );
            if (created > 0) {
                skinHandleCache.put(glId, created);
            }
            return created;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /**
     * Draws a crisp real Minecraft item icon loaded from the active Resource Pack.
     */
    public boolean drawItemIcon(
            NanoVgEngine engine,
            MinecraftClient mc,
            ItemStack stack,
            float x, float y, float size,
            AetherPalette palette
    ) {
        if (stack == null || stack.isEmpty()) return false;
        long vg = engine.handle();
        int img = resolveItemNvgImage(vg, mc, stack.getItem());
        if (img > 0) {
            int tint = resolveItemTint(stack);
            try (MemoryStack mem = MemoryStack.stackPush()) {
                NVGPaint paint = NVGPaint.malloc(mem);
                NanoVG.nvgImagePattern(vg, x, y, size, size, 0f, img, 1.0f, paint);
                if (tint != 0) {
                    NVGColor c = NanoVgEngine.argbToNvg(0xFF000000 | (tint & 0xFFFFFF), NVGColor.malloc(mem));
                    paint.innerColor(c);
                }
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRect(vg, x, y, size, size);
                NanoVG.nvgFillPaint(vg, paint);
                NanoVG.nvgFill(vg);
            }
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

    /**
     * Draws a real Minecraft status effect icon loaded from textures/mob_effect/<path>.png.
     */
    public boolean drawStatusEffectIcon(
            NanoVgEngine engine,
            MinecraftClient mc,
            RegistryEntry<StatusEffect> effectEntry,
            float x, float y, float size
    ) {
        if (effectEntry == null) return false;
        long vg = engine.handle();
        Identifier id = effectEntry.getKey().map(k -> k.getValue()).orElse(null);
        int img = resolveEffectNvgImage(vg, mc, id);
        if (img > 0) {
            try (MemoryStack mem = MemoryStack.stackPush()) {
                NVGPaint paint = NVGPaint.malloc(mem);
                NanoVG.nvgImagePattern(vg, x, y, size, size, 0f, img, 1.0f, paint);
                NanoVG.nvgBeginPath(vg);
                NanoVG.nvgRect(vg, x, y, size, size);
                NanoVG.nvgFillPaint(vg, paint);
                NanoVG.nvgFill(vg);
            }
            return true;
        }
        int col = 0xFF000000 | (effectEntry.value().getColor() & 0xFFFFFF);
        Render2D.drawCircle(vg, x + size * 0.5f, y + size * 0.5f, size * 0.34f, col);
        return false;
    }

    private int resolveItemNvgImage(long vg, MinecraftClient mc, Item item) {
        Integer cached = itemImageCache.get(item);
        if (cached != null) {
            return cached == MISSING_SENTINEL ? 0 : cached;
        }
        if (mc == null || mc.getResourceManager() == null) return 0;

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

    private int resolveEffectNvgImage(long vg, MinecraftClient mc, Identifier effectId) {
        if (effectId == null) return 0;
        Integer cached = effectImageCache.get(effectId);
        if (cached != null) {
            return cached == MISSING_SENTINEL ? 0 : cached;
        }
        if (mc == null || mc.getResourceManager() == null) return 0;
        Identifier texId = Identifier.of(effectId.getNamespace(), "textures/mob_effect/" + effectId.getPath() + ".png");
        int img = loadPngFromResources(vg, mc, texId);
        effectImageCache.put(effectId, img > 0 ? img : MISSING_SENTINEL);
        return img;
    }

    private static int loadPngFromResources(long vg, MinecraftClient mc, Identifier resId) {
        try {
            Optional<Resource> opt = mc.getResourceManager().getResource(resId);
            if (opt.isEmpty()) return 0;
            byte[] bytes;
            try (InputStream is = opt.get().getInputStream()) {
                bytes = is.readAllBytes();
            }
            if (bytes.length < 16) return 0;
            ByteBuffer buf = MemoryUtil.memAlloc(bytes.length);
            try {
                buf.put(bytes);
                buf.flip();
                return NanoVG.nvgCreateImageMem(vg, NanoVG.NVG_IMAGE_NEAREST, buf);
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
            case "shield" -> "iron_ingot";
            default -> path;
        };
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
        } catch (Throwable ignored) {}
        return 0;
    }

    private static int resolveFallbackItemColor(ItemStack stack, AetherPalette palette) {
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        if (id.contains("netherite")) return 0xFF6B5B7B;
        if (id.contains("diamond")) return 0xFF38BDF8;
        if (id.contains("gold")) return 0xFFFBBF24;
        if (id.contains("iron")) return 0xFFD1D5DB;
        if (id.contains("emerald")) return 0xFF10B981;
        if (id.contains("redstone")) return 0xFFEF4444;
        if (id.contains("obsidian") || id.contains("shulker")) return 0xFF8B5CF6;
        return palette.primary;
    }

    public void clear(long vg) {
        if (vg != 0L) {
            for (int img : skinHandleCache.values()) {
                if (img > 0) NanoVG.nvgDeleteImage(vg, img);
            }
            for (int img : itemImageCache.values()) {
                if (img > 0) NanoVG.nvgDeleteImage(vg, img);
            }
            for (int img : effectImageCache.values()) {
                if (img > 0) NanoVG.nvgDeleteImage(vg, img);
            }
        }
        skinHandleCache.clear();
        itemImageCache.clear();
        effectImageCache.clear();
    }
}
