package dev.aetherclient.client.render;

import dev.aetherclient.client.module.impl.HitColorModule;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Directly updates Minecraft's 16x16 OverlayTexture NativeImage for genuine 3D model hurt tints.
 * Recolors rows 0..7 of the overlay texture using Minecraft's exact {@code mix(overlay.rgb, entity.rgb, overlay.a)}
 * blend formula, tracks recently attacked/damaged living entities cleanly across crosshair movement,
 * supports Solid / Pulse / Fade styles with configurable duration, and avoids redundant GPU uploads when idle.
 */
public final class HitColorApplier {
    private static final int VANILLA_HURT_COLOR = -1291911168; // 0xB2FF0000 (30% red overlay in entity.fsh)
    private static final long START_NANOS = System.nanoTime();

    private static final class HurtRecord {
        float startTime;
        int lastHurtTime;
        int scanGen;

        HurtRecord(float startTime, int lastHurtTime, int scanGen) {
            this.startTime = startTime;
            this.lastHurtTime = lastHurtTime;
            this.scanGen = scanGen;
        }
    }

    private static Field textureField;
    private static int lastAppliedColor = 0;
    private static boolean failed = false;

    private static int trackedTargetId = -1;
    private static float trackedTargetTime = -1000f;
    private static int lastWorldIdentity = 0;
    private static int scanGeneration = 0;
    private static final Map<Integer, HurtRecord> ACTIVE_HURTS = new HashMap<>(16);

    private HitColorApplier() {}

    /**
     * Records an explicitly attacked entity so "Target Only" / "Только цель" stays locked
     * onto the struck entity for the entire hurt flash even if the crosshair moves away.
     */
    public static void notifyAttack(Entity target) {
        notifyAttack(target, (float) ((System.nanoTime() - START_NANOS) * 1.0e-9));
    }

    public static void notifyAttack(Entity target, float globalTime) {
        if (target instanceof LivingEntity) {
            trackedTargetId = target.getId();
            trackedTargetTime = globalTime;
        }
    }

    /**
     * Computes the exact OverlayTexture ARGB pixel for Minecraft's {@code entity.fsh} formula
     * {@code color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a)}, where alpha=255 is 0% tint
     * and lower alpha yields stronger hit color intensity.
     */
    public static int computeOverlayArgb(int colorArgb, float intensity, String style, float progress01) {
        float clampedInt = Math.max(0.05f, Math.min(1.0f, intensity));
        float baseStrength = clampedInt * 0.78f;
        float p = Math.max(0f, progress01);

        float envelope;
        String mode = style != null ? style : "Solid";
        switch (mode) {
            case "Fade", "Затухание" -> {
                envelope = p >= 1.0f ? 0.0f : (1.0f - p) * (1.0f - p * 0.35f);
            }
            case "Pulse", "Пульс", "Пульсация" -> {
                if (p >= 1.0f) {
                    envelope = 0.0f;
                } else {
                    float wave = 0.55f + 0.45f * (float) Math.sin(p * Math.PI * 3.0);
                    float taper = Math.min(1.0f, (1.0f - p) * 2.5f);
                    envelope = wave * taper;
                }
            }
            case "Solid", "Сплошной", "3D Модель" -> {
                envelope = p >= 1.0f ? 0.0f : 1.0f;
            }
            default -> {
                envelope = p >= 1.0f ? 0.0f : 1.0f;
            }
        }

        float strength = Math.max(0.0f, Math.min(0.85f, baseStrength * envelope));
        int overlayAlpha = strength <= 0.002f
                ? 255
                : Math.max(24, Math.min(255, Math.round((1.0f - strength) * 255.0f)));
        return AetherPalette.withAlpha(colorArgb, overlayAlpha);
    }

    public static int resolveHitColor(AetherPalette palette, HitColorModule module, float globalTime) {
        String pal = module.palette.getValue();
        if ("Градиент".equals(pal) || "Gradient".equals(pal)) {
            float speed = Math.max(0.1f, module.colorSpeed.asFloat());
            float t = 0.5f + 0.5f * (float) Math.sin(globalTime * speed * 2.2f);
            return AetherPalette.lerpArgb(module.color.getValue(), module.secondaryColor.getValue(), t);
        }
        return palette.resolvePalette(pal, module.color.getValue(), globalTime, module.colorSpeed.asFloat());
    }

    public static void update(MinecraftClient mc, HitColorModule module, AetherPalette palette, float globalTime) {
        if (mc == null || mc.gameRenderer == null || failed) {
            return;
        }
        OverlayTexture overlay = mc.gameRenderer.getOverlayTexture();
        if (overlay == null) {
            return;
        }

        try {
            if (textureField == null) {
                for (Field f : OverlayTexture.class.getDeclaredFields()) {
                    if (NativeImageBackedTexture.class.isAssignableFrom(f.getType())
                            || f.getType().getName().endsWith("class_1043")) {
                        f.setAccessible(true);
                        textureField = f;
                        break;
                    }
                }
            }
            if (textureField == null) {
                failed = true;
                System.err.println("[AetherClient] Could not find NativeImageBackedTexture field in OverlayTexture");
                return;
            }

            Object texObj = textureField.get(overlay);
            if (!(texObj instanceof NativeImageBackedTexture tex)) {
                return;
            }
            NativeImage img = tex.getImage();
            if (img == null) {
                return;
            }

            int worldId = mc.world != null ? System.identityHashCode(mc.world) : 0;
            if (worldId != lastWorldIdentity) {
                lastWorldIdentity = worldId;
                ACTIVE_HURTS.clear();
                trackedTargetId = -1;
            }

            int targetColor;
            if (!module.isEnabled()) {
                targetColor = VANILLA_HURT_COLOR;
            } else {
                float durationSec = Math.max(0.1f, module.duration.asFloat());
                refreshTrackedTarget(mc, globalTime);

                String tt = module.targetType.getValue();
                String styleVal = module.style.getValue();
                boolean hasMatchingHurt = false;
                boolean hasNonMatchingHurt = false;
                boolean trackedCurrentlyHurting = false;
                float bestStartTime = -1f;
                boolean pickedTracked = false;

                if (mc.world != null) {
                    int gen = ++scanGeneration;
                    for (Entity e : mc.world.getEntities()) {
                        if (!(e instanceof LivingEntity le) || le.hurtTime <= 0) {
                            continue;
                        }
                        int eid = le.getId();
                        HurtRecord rec = ACTIVE_HURTS.get(eid);
                        if (rec == null) {
                            rec = new HurtRecord(globalTime, le.hurtTime, gen);
                            ACTIVE_HURTS.put(eid, rec);
                        } else {
                            if (le.hurtTime > rec.lastHurtTime) {
                                rec.startTime = globalTime;
                            }
                            rec.lastHurtTime = le.hurtTime;
                            rec.scanGen = gen;
                        }

                        if (eid == trackedTargetId) {
                            trackedCurrentlyHurting = true;
                            trackedTargetTime = globalTime;
                        }

                        if (matchesTargetType(le, tt)) {
                            hasMatchingHurt = true;
                            if (eid == trackedTargetId) {
                                bestStartTime = rec.startTime;
                                pickedTracked = true;
                            } else if (!pickedTracked && rec.startTime > bestStartTime) {
                                bestStartTime = rec.startTime;
                            }
                        } else {
                            hasNonMatchingHurt = true;
                        }
                    }

                    if (!ACTIVE_HURTS.isEmpty()) {
                        Iterator<Map.Entry<Integer, HurtRecord>> it = ACTIVE_HURTS.entrySet().iterator();
                        while (it.hasNext()) {
                            if (it.next().getValue().scanGen != gen) {
                                it.remove();
                            }
                        }
                    }
                }

                if (trackedTargetId != -1 && !trackedCurrentlyHurting
                        && (globalTime - trackedTargetTime) > Math.max(2.5f, durationSec + 1.5f)) {
                    trackedTargetId = -1;
                }

                boolean isDynamicPalette = !"Статика".equals(module.palette.getValue())
                        && !"Static".equals(module.palette.getValue());

                if (hasMatchingHurt) {
                    int col = resolveHitColor(palette, module, globalTime);
                    float progress = bestStartTime >= 0f
                            ? Math.max(0f, globalTime - bestStartTime) / durationSec
                            : 0f;
                    targetColor = computeOverlayArgb(col, module.intensity.asFloat(), styleVal, progress);
                } else if (hasNonMatchingHurt) {
                    targetColor = VANILLA_HURT_COLOR;
                } else {
                    // Skip redundant dynamic GPU texture uploads when nobody is currently taking damage
                    if (isDynamicPalette && lastAppliedColor != 0 && lastAppliedColor != VANILLA_HURT_COLOR) {
                        return;
                    }
                    if (shouldPrimeWhenIdle(mc, tt)) {
                        int col = resolveHitColor(palette, module, globalTime);
                        targetColor = computeOverlayArgb(col, module.intensity.asFloat(), "Solid", 0f);
                    } else {
                        targetColor = VANILLA_HURT_COLOR;
                    }
                }
            }

            if (targetColor == lastAppliedColor) {
                return;
            }
            lastAppliedColor = targetColor;

            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 16; x++) {
                    img.setColorArgb(x, y, targetColor);
                }
            }
            tex.upload();
        } catch (Throwable t) {
            System.err.println("[AetherClient] HitColorApplier update error: " + t.getMessage());
        }
    }

    private static void refreshTrackedTarget(MinecraftClient mc, float globalTime) {
        if (mc.crosshairTarget instanceof EntityHitResult ehr
                && ehr.getEntity() instanceof LivingEntity le
                && le != mc.player) {
            trackedTargetId = le.getId();
            trackedTargetTime = globalTime;
        }
        if (mc.player != null) {
            LivingEntity attacking = mc.player.getAttacking();
            if (attacking != null && attacking != mc.player && attacking.isAlive() && attacking.hurtTime > 0) {
                trackedTargetId = attacking.getId();
                trackedTargetTime = globalTime;
            }
        }
    }

    private static boolean matchesTargetType(LivingEntity entity, String targetType) {
        if (targetType == null) {
            return true;
        }
        return switch (targetType) {
            case "Только цель", "Target Only", "Target" -> entity.getId() == trackedTargetId;
            case "Только игроки", "Players Only", "Players" -> entity instanceof PlayerEntity;
            case "Только мобы", "Mobs Only", "Mobs" -> !(entity instanceof PlayerEntity);
            default -> true;
        };
    }

    private static boolean shouldPrimeWhenIdle(MinecraftClient mc, String targetType) {
        if (targetType == null || "Все".equals(targetType) || "All".equals(targetType)) {
            return true;
        }
        if (mc.crosshairTarget instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) {
            return matchesTargetType(le, targetType);
        }
        return false;
    }

    public static void restore(MinecraftClient mc) {
        ACTIVE_HURTS.clear();
        trackedTargetId = -1;
        if (mc == null || mc.gameRenderer == null || failed) {
            return;
        }
        OverlayTexture overlay = mc.gameRenderer.getOverlayTexture();
        if (overlay == null) {
            return;
        }

        try {
            if (textureField != null) {
                Object texObj = textureField.get(overlay);
                if (texObj instanceof NativeImageBackedTexture tex) {
                    NativeImage img = tex.getImage();
                    if (img != null) {
                        for (int y = 0; y < 8; y++) {
                            for (int x = 0; x < 16; x++) {
                                img.setColorArgb(x, y, VANILLA_HURT_COLOR);
                            }
                        }
                        tex.upload();
                        lastAppliedColor = VANILLA_HURT_COLOR;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
