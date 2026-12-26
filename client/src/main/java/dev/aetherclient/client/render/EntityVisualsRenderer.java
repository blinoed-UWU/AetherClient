package dev.aetherclient.client.render;

import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.nanovg.NanoVG;

import java.util.Arrays;
import java.util.Set;

/**
 * Renders entity-anchored 2D/3D overlays: 2D ESP, Tracers with behind-camera edge arrows,
 * off-screen Arrows, TargetESP, layered 3D Chams, Hitboxes, ItemESP with clustering/icons/rarity,
 * and ItemPhysics rare loot glow.
 */
final class EntityVisualsRenderer {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };
    private static final Set<Item> TRASH_ITEMS = Set.of(
            Items.COBBLESTONE,
            Items.COBBLED_DEEPSLATE,
            Items.DIRT,
            Items.COARSE_DIRT,
            Items.GRAVEL,
            Items.NETHERRACK,
            Items.SAND,
            Items.RED_SAND,
            Items.GRANITE,
            Items.DIORITE,
            Items.ANDESITE,
            Items.TUFF,
            Items.ROTTEN_FLESH,
            Items.WHEAT_SEEDS,
            Items.STICK,
            Items.POISONOUS_POTATO,
            Items.DEAD_BUSH
    );
    private static final int MAX_ITEM_CLUSTERS = 96;

    private final VisualRenderer ctx;
    private final float[] arrowAnglesScratch = new float[64];
    private final float[][] targetMidPts = new float[6][2];
    private final boolean[] targetMidVis = new boolean[6];

    // Reusable item cluster buffers (zero per-frame heap allocation)
    private final Item[] clusterItem = new Item[MAX_ITEM_CLUSTERS];
    private final ItemStack[] clusterRepStack = new ItemStack[MAX_ITEM_CLUSTERS];
    private final double[] clusterX = new double[MAX_ITEM_CLUSTERS];
    private final double[] clusterY = new double[MAX_ITEM_CLUSTERS];
    private final double[] clusterZ = new double[MAX_ITEM_CLUSTERS];
    private final int[] clusterCount = new int[MAX_ITEM_CLUSTERS];
    private final int[] clusterStacks = new int[MAX_ITEM_CLUSTERS];
    private final double[] clusterDistSq = new double[MAX_ITEM_CLUSTERS];

    private float targetSpinAngle = 0f;

    EntityVisualsRenderer(VisualRenderer ctx) {
        this.ctx = ctx;
    }

    void reset() {
        targetSpinAngle = 0f;
        Arrays.fill(clusterItem, null);
        Arrays.fill(clusterRepStack, null);
    }

    void renderEntities(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float screenW,
            float screenH,
            float tickDelta
    ) {
        long vg = engine.handle();
        boolean espOn = mm.esp.isEnabled();
        boolean tracersOn = mm.tracers.isEnabled();
        boolean arrowsOn = mm.arrows.isEnabled();
        boolean hideArmorStands = mm.noRender.isEnabled() && mm.noRender.hideArmorStands.isEnabled();

        float espMaxDistSq = (float) (mm.esp.maxDistance.getValue() * mm.esp.maxDistance.getValue());
        float trMaxDistSq = (float) (mm.tracers.maxDistance.getValue() * mm.tracers.maxDistance.getValue());
        float arrMaxDistSq = (float) (mm.arrows.maxDistance.getValue() * mm.arrows.maxDistance.getValue());

        String trOrigin = mm.tracers.origin.getValue();
        float centerX = screenW * 0.5f;
        float centerY = screenH * 0.5f;
        float baseStartX = centerX;
        float baseStartY = switch (trOrigin) {
            case "Низ" -> screenH - 4f;
            case "Сверху" -> 4f;
            case "Голова" -> screenH * 0.22f;
            default -> centerY;
        };
        boolean isCrosshairOrigin = "Прицел".equals(trOrigin);
        boolean isScreenEdgeOrigin = "Край экрана".equals(trOrigin);

        Vec3d camPos = ctx.wts.getCamPos();
        int arrowCount = 0;

        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !e.isAlive() || mm.freecam.isDummy(e)) continue;
            if (hideArmorStands && e instanceof ArmorStandEntity) continue;
            boolean isPlayer = e instanceof PlayerEntity;
            boolean isHostile = e instanceof HostileEntity;
            boolean isPassive = e instanceof PassiveEntity;
            boolean isItem = e instanceof ItemEntity;
            if (!isPlayer && !isHostile && !isPassive && !isItem) continue;

            double dx = e.getX() - camPos.x;
            double dy = e.getY() - camPos.y;
            double dz = e.getZ() - camPos.z;
            double distSq = dx * dx + dy * dy + dz * dz;

            boolean isFriend = isPlayer && FriendsManager.get() != null
                    && FriendsManager.get().isFriend(e.getName().getString());
            boolean isFriendHurt = isFriend && e instanceof LivingEntity le && le.hurtTime > 0;

            int entityCol = isFriendHurt ? ((ctx.globalTime * 8 % 2 < 1) ? 0xFFFF1744 : 0xFFFF5252)
                    : (isFriend ? 0xFF34D399
                    : (isPlayer ? palette.primary
                    : (isHostile ? 0xFFFF6B7A : (isPassive ? 0xFF6CE5A8 : palette.tertiary))));

            Vec3d lerped = e.getLerpedPos(tickDelta);
            double ox = lerped.x - e.getX();
            double oy = lerped.y - e.getY();
            double oz = lerped.z - e.getZ();

            boolean canSee = ctx.canSeeEntity(mc, e);

            // 1. Tracers (distinct origins + distance fade/width + behind-camera edge arrows)
            if (tracersOn && distSq <= trMaxDistSq && (mm.tracers.throughWalls.isEnabled() || canSee)
                    && ((isPlayer && mm.tracers.players.isEnabled())
                    || (isHostile && mm.tracers.hostiles.isEnabled())
                    || (isPassive && mm.tracers.passives.isEnabled())
                    || (isItem && mm.tracers.items.isEnabled()))) {
                double targetY = mm.tracers.stemHead.isEnabled()
                        ? lerped.y + e.getEyeHeight(e.getPose())
                        : lerped.y + e.getHeight() * 0.5;
                float dist = (float) Math.sqrt(distSq);
                float maxD = Math.max(1f, mm.tracers.maxDistance.asFloat());
                float distT = Math.min(1f, dist / maxD);
                int trCol = resolveTracerColor(mm, e, isFriend, distT, entityCol);
                float alpha = mm.tracers.distanceFade.isEnabled()
                        ? Math.max(0.18f, Math.min(0.90f, 1.0f - distT * 0.78f))
                        : 0.85f;
                float baseWidth = mm.tracers.width.asFloat();
                float width = mm.tracers.distanceScale.isEnabled()
                        ? Math.max(0.6f, baseWidth * (1.25f - distT * 0.65f))
                        : baseWidth;

                if (ctx.wts.projectClampedToEdge(lerped.x, targetY, lerped.z, 22f, ctx.edgeScratch)) {
                    float tx = ctx.edgeScratch[0];
                    float ty = ctx.edgeScratch[1];
                    float edgeAngle = ctx.edgeScratch[2];
                    boolean onScreen = ctx.edgeScratch[3] > 0.5f;

                    if (onScreen) {
                        float sx = baseStartX;
                        float sy = baseStartY;
                        if (isCrosshairOrigin) {
                            float vx = tx - centerX;
                            float vy = ty - centerY;
                            float len = (float) Math.hypot(vx, vy);
                            if (len > 14f) {
                                sx = centerX + (vx / len) * 11f;
                                sy = centerY + (vy / len) * 11f;
                            }
                        } else if (isScreenEdgeOrigin) {
                            // Short crisp ray anchored from the closest point on the screen perimeter
                            float dLeft = tx;
                            float dRight = screenW - tx;
                            float dTop = ty;
                            float dBot = screenH - ty;
                            float minEdge = Math.min(Math.min(dLeft, dRight), Math.min(dTop, dBot));
                            if (minEdge == dLeft) {
                                sx = 4f;
                                sy = ty;
                            } else if (minEdge == dRight) {
                                sx = screenW - 4f;
                                sy = ty;
                            } else if (minEdge == dTop) {
                                sx = tx;
                                sy = 4f;
                            } else {
                                sx = tx;
                                sy = screenH - 4f;
                            }
                        }
                        Render2D.drawTaperedLine(vg, sx, sy, tx, ty,
                                width, width * 0.30f,
                                AetherPalette.withAlpha(trCol, Math.round(alpha * 255f)),
                                AetherPalette.withAlpha(trCol, Math.round(alpha * 44f)));
                        if (mm.tracers.distanceText.isEnabled()) {
                            Render2D.drawTextBold(vg, Math.round(dist) + "m", tx, ty - 8f, 8.0f,
                                    AetherPalette.withAlpha(trCol, Math.round(alpha * 240f)),
                                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_BOTTOM);
                        }
                    } else if (mm.tracers.offscreenArrows.isEnabled()) {
                        float arrowSz = Math.max(5.5f, 4.5f + width * 1.4f);
                        Render2D.drawCircle(vg, tx, ty, arrowSz * 1.35f,
                                AetherPalette.withAlpha(trCol, Math.round(alpha * 50f)));
                        NanoVG.nvgSave(vg);
                        NanoVG.nvgTranslate(vg, tx, ty);
                        NanoVG.nvgRotate(vg, edgeAngle + (float) (Math.PI * 0.5));
                        VisualRenderer.drawFilledArrow(vg, arrowSz,
                                AetherPalette.withAlpha(trCol, Math.round(alpha * 235f)));
                        NanoVG.nvgRestore(vg);
                        if (mm.tracers.distanceText.isEnabled()) {
                            float insetX = tx - (float) Math.cos(edgeAngle) * 14f;
                            float insetY = ty - (float) Math.sin(edgeAngle) * 14f;
                            Render2D.drawTextBold(vg, Math.round(dist) + "m", insetX, insetY, 7.6f,
                                    AetherPalette.withAlpha(trCol, Math.round(alpha * 230f)),
                                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                        }
                    }
                }
            }

            Box bb = e.getBoundingBox().offset(ox, oy, oz).expand(0.06, 0.08, 0.06);
            boolean boxProjected = ctx.wts.projectBox(bb, ctx.boxRect, ctx.ptScratch);

            // 2. Arrows (true horizontal azimuth off-screen indicators with angular de-clustering)
            if (arrowsOn && distSq <= arrMaxDistSq && (mm.arrows.throughWalls.isEnabled() || canSee)
                    && ((isPlayer && mm.arrows.players.isEnabled())
                    || (isHostile && mm.arrows.hostiles.isEnabled())
                    || (isPassive && mm.arrows.passives.isEnabled()))) {
                boolean onScreen = boxProjected
                        && ctx.boxRect[2] >= 12f && ctx.boxRect[0] <= screenW - 12f
                        && ctx.boxRect[3] >= 12f && ctx.boxRect[1] <= screenH - 12f;
                if (!onScreen) {
                    ctx.wts.projectDirection(lerped.x, lerped.y + e.getHeight() * 0.5, lerped.z, ctx.dirVec);
                    float angle = WorldToScreen.computeHorizontalBearing(ctx.dirVec);
                    float minSep = 0.157f;
                    for (int pass = 0; pass < 3; pass++) {
                        for (int k = 0; k < arrowCount; k++) {
                            float diff = VisualRenderer.wrapRad(angle - arrowAnglesScratch[k]);
                            if (Math.abs(diff) < minSep) {
                                angle += (diff >= 0f ? 1f : -1f) * (minSep - Math.abs(diff));
                            }
                        }
                    }
                    if (arrowCount < arrowAnglesScratch.length) {
                        arrowAnglesScratch[arrowCount++] = angle;
                    }

                    float dist = (float) Math.sqrt(distSq);
                    float distT = Math.min(1f, dist / Math.max(1f, mm.arrows.maxDistance.asFloat()));
                    float r = mm.arrows.radius.asFloat();
                    float pulseScale = (mm.arrows.pulse.isEnabled() && dist < 16f)
                            ? (1f + 0.14f * (1f - dist / 16f) * (float) Math.sin(ctx.globalTime * 7.5))
                            : 1f;
                    float sz = mm.arrows.size.asFloat() * pulseScale;
                    float cosA = (float) Math.cos(angle);
                    float sinA = (float) Math.sin(angle);
                    float ax = centerX + cosA * r;
                    float ay = centerY + sinA * r;

                    int arrCol = switch (mm.arrows.colorMode.getValue()) {
                        case "Радуга" -> AetherPalette.rainbow(ctx.globalTime * 0.6f + distT * 0.3f);
                        case "По дистанции", "Дистанция" -> isFriend
                                ? mm.arrows.friendColor.getValue()
                                : AetherPalette.lerpArgb(0xFFEF4444, 0xFF38BDF8, distT);
                        case "Статика", "Команда / Друзья" -> isFriend
                                ? mm.arrows.friendColor.getValue()
                                : mm.arrows.color.getValue();
                        case "Тема" -> palette.primary;
                        default -> entityCol;
                    };

                    String aStyle = mm.arrows.arrowStyle.getValue();
                    if ("Свечение".equals(aStyle) || "Светящийся".equals(aStyle)) {
                        Render2D.drawCircle(vg, ax, ay, sz * 1.45f, AetherPalette.withAlpha(arrCol, 48));
                    }
                    NanoVG.nvgSave(vg);
                    NanoVG.nvgTranslate(vg, ax, ay);
                    NanoVG.nvgRotate(vg, angle + (float) (Math.PI * 0.5));
                    if ("Шеврон".equals(aStyle)) {
                        Render2D.drawLine(vg, -sz * 0.65f, sz * 0.45f, 0f, -sz * 0.55f, 2.0f, AetherPalette.withAlpha(arrCol, 235));
                        Render2D.drawLine(vg, 0f, -sz * 0.55f, sz * 0.65f, sz * 0.45f, 2.0f, AetherPalette.withAlpha(arrCol, 235));
                    } else if ("Точка с кольцом".equals(aStyle) || "Точка в кольце".equals(aStyle)) {
                        Render2D.drawRing(vg, 0f, 0f, sz * 0.58f, 1.4f, AetherPalette.withAlpha(arrCol, 215));
                        Render2D.drawCircle(vg, 0f, -sz * 0.30f, sz * 0.24f, AetherPalette.withAlpha(arrCol, 245));
                    } else {
                        VisualRenderer.drawFilledArrow(vg, sz, AetherPalette.withAlpha(arrCol, 228));
                    }
                    NanoVG.nvgRestore(vg);

                    float radialDist = r + sz + 9f;
                    float lx = centerX + cosA * radialDist;
                    float ly = centerY + sinA * radialDist;
                    if (mm.arrows.showDistanceText.isEnabled()) {
                        Render2D.drawTextBold(vg, Math.round(dist) + "m", lx, ly, 8.2f,
                                AetherPalette.withAlpha(palette.onSurface, 215),
                                NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
                        ly += 8f;
                    }
                    if (mm.arrows.showHealthBar.isEnabled() && e instanceof LivingEntity le) {
                        float hpRatio = Math.max(0f, Math.min(1f, le.getHealth() / Math.max(1f, le.getMaxHealth())));
                        float bw = 18f;
                        Render2D.drawRoundedRect(vg, lx - bw * 0.5f, ly, bw, 2.4f, 1.2f, 0x88000000);
                        Render2D.drawRoundedRect(vg, lx - bw * 0.5f, ly, bw * hpRatio, 2.4f, 1.2f,
                                AetherPalette.lerpArgb(0xFFEF4444, 0xFF22C55E, hpRatio));
                    }
                }
            }

            // 3. 2D ESP
            if (!espOn || distSq > espMaxDistSq) continue;
            boolean allowItemEsp = isItem && mm.esp.items.isEnabled() && !mm.itemEsp.isEnabled();
            boolean allowEsp = (isPlayer && mm.esp.players.isEnabled())
                    || (isHostile && mm.esp.hostiles.isEnabled())
                    || (isPassive && mm.esp.passives.isEnabled())
                    || allowItemEsp;
            if (!allowEsp) continue;

            if (!mm.esp.throughWalls.isEnabled() && !canSee) continue;

            int drawCol = isFriend ? mm.esp.friendColor.getValue()
                    : (isPlayer || isHostile ? mm.esp.enemyColor.getValue() : entityCol);
            if (mm.esp.colorByVisibility.isEnabled() && !canSee) {
                drawCol = isFriend ? 0xFF229E74 : (isPlayer ? 0xFF9E86E8 : (isHostile ? 0xFFC95361 : 0xFF589E7E));
            }

            if (!boxProjected) continue;

            float bx = ctx.boxRect[0];
            float by = ctx.boxRect[1];
            float bw = Math.max(8f, ctx.boxRect[2] - bx);
            float bh = Math.max(12f, ctx.boxRect[3] - by);

            if (mm.esp.filled.isEnabled()) {
                int fillA = (int) (mm.esp.fillAlpha.asFloat() * 255);
                Render2D.drawRoundedRect(vg, bx, by, bw, bh, 3f, AetherPalette.withAlpha(drawCol, fillA));
            }

            String style = mm.esp.boxStyle.getValue();
            if ("Стекло".equals(style)) {
                Render2D.drawRoundedRect(vg, bx, by, bw, bh, 4f, AetherPalette.withAlpha(drawCol, 22));
                Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 4f, 1.15f, AetherPalette.withAlpha(drawCol, 220));
                Render2D.drawRoundedRect(vg, bx + 1.5f, by + 1.5f, bw - 3f, Math.min(5f, bh * 0.14f), 2.5f,
                        AetherPalette.withAlpha(0xFFFFFFFF, 20));
            } else if ("Рамка".equals(style)) {
                Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 2.5f, 1.25f, AetherPalette.withAlpha(drawCol, 230));
            } else if ("Точки".equals(style)) {
                float dotR = 2.2f;
                Render2D.drawCircle(vg, bx, by, dotR, drawCol);
                Render2D.drawCircle(vg, bx + bw, by, dotR, drawCol);
                Render2D.drawCircle(vg, bx, by + bh, dotR, drawCol);
                Render2D.drawCircle(vg, bx + bw, by + bh, dotR, drawCol);
            } else if ("Скобка".equals(style)) {
                float bracketLen = Math.max(4f, Math.min(12f, Math.min(bw, bh) * 0.28f));
                Render2D.drawBracketRect(vg, bx, by, bw, bh, bracketLen, 1.5f, AetherPalette.withAlpha(drawCol, 235));
            } else {
                float cornerLen = Math.max(4f, Math.min(12f, Math.min(bw, bh) * 0.28f));
                Render2D.drawCornerRect(vg, bx, by, bw, bh, cornerLen, 1.5f, AetherPalette.withAlpha(drawCol, 235));
            }

            if (mm.esp.healthBar.isEnabled() && e instanceof LivingEntity living) {
                float maxHp = Math.max(1f, living.getMaxHealth());
                float currentHp = living.getHealth();
                float ratio = Math.max(0f, Math.min(1f, currentHp / maxHp));
                float barX = bx - 4.5f;
                float fillH = Math.max(2f, bh * ratio);
                Render2D.drawRoundedRect(vg, barX, by, 2.2f, bh, 1.1f, 0x88000000);
                int hpCol = ratio > 0.55f ? 0xFF5CE092 : (ratio > 0.25f ? 0xFFFFC857 : 0xFFFF5F6D);
                Render2D.drawRoundedRect(vg, barX, by + (bh - fillH), 2.2f, fillH, 1.1f, hpCol);

                if (mm.esp.showHpText.isEnabled()) {
                    String hpStr = String.valueOf((int) Math.ceil(currentHp));
                    float hpY = by + (bh - fillH);
                    Render2D.drawTextBold(vg, hpStr, barX - 3f, hpY, 7.5f, hpCol,
                            NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
                }
            }

            if (isPlayer && e instanceof PlayerEntity pe) {
                float itemY = by + bh + 4f;
                if (mm.esp.showHeldItem.isEnabled()) {
                    ItemStack mainStack = pe.getMainHandStack();
                    if (!mainStack.isEmpty()) {
                        String itemName = mainStack.getName().getString();
                        int count = mainStack.getCount();
                        String itemText = count > 1 ? itemName + " x" + count : itemName;
                        float iconSz = 11f;
                        float textW = Render2D.measureTextBold(vg, itemText, 7.8f);
                        float totalW = iconSz + 3f + textW;
                        float startX = bx + bw * 0.5f - totalW * 0.5f;
                        engine.textures().drawItemIcon(engine, mc, mainStack, startX, itemY - 1f, iconSz, palette);
                        Render2D.drawTextBold(vg, itemText, startX + iconSz + 3f, itemY + 4.5f, 7.8f, 0xFFE2E8F0,
                                NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
                    }
                }
                if (mm.esp.showArmor.isEnabled()) {
                    float armX = bx + bw + 4f;
                    float armY = by;
                    for (EquipmentSlot eq : ARMOR_SLOTS) {
                        ItemStack armStack = pe.getEquippedStack(eq);
                        if (!armStack.isEmpty()) {
                            engine.textures().drawItemIcon(engine, mc, armStack, armX, armY, 12f, palette);
                            if (armStack.isDamageable() && armStack.getMaxDamage() > 0) {
                                float dur = Math.max(0f, Math.min(1f, 1f - (float) armStack.getDamage() / armStack.getMaxDamage()));
                                int dCol = dur > 0.5f ? 0xFF34D399 : (dur > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
                                Render2D.drawRoundedRect(vg, armX, armY + 12f, 12f, 1.5f, 0.7f, 0x88000000);
                                Render2D.drawRoundedRect(vg, armX, armY + 12f, 12f * dur, 1.5f, 0.7f, dCol);
                            }
                            armY += 15f;
                        }
                    }
                }
            }

            if (mm.esp.nametags.isEnabled()) {
                String label = e.getName().getString();
                if (isPlayer && mm.nameProtect.isEnabled()) {
                    if (e == mc.player && mm.nameProtect.maskInNametag.isEnabled()) {
                        label = mm.nameProtect.mask(label);
                    } else if (e != mc.player && mm.nameProtect.maskOthers.isEnabled()) {
                        label = mm.nameProtect.mask(label);
                    }
                }
                if (isFriend) label = "[F] " + label;
                float dist = (float) Math.sqrt(distSq);
                String tag = label + " " + Math.round(dist) + "m";
                float tw = Render2D.measureTextBold(vg, tag, 9.0f) + 10f;
                float tx = bx + bw * 0.5f - tw * 0.5f;
                float ty = by - 16f;
                int bgCol = isFriend ? 0xD0064E3B : AetherPalette.withAlpha(palette.surface, 185);
                Render2D.drawRoundedRect(vg, tx, ty, tw, 13f, 4.5f, bgCol);
                Render2D.drawRoundedOutline(vg, tx, ty, tw, 13f, 4.5f, 0.75f,
                        isFriend ? 0x5534D399 : AetherPalette.withAlpha(palette.outline, 100));
                Render2D.drawTextBold(vg, tag, bx + bw * 0.5f, ty + 6.5f, 9.0f,
                        isFriend ? (isFriendHurt ? 0xFFFF5252 : 0xFF34D399) : palette.onSurface,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }

            if (isFriendHurt) {
                Render2D.drawRoundedOutline(vg, bx - 1.5f, by - 1.5f, bw + 3f, bh + 3f, 3.5f, 1.6f, 0xFFFF3B5C);
                String alert = I18n.tr("ТИМЕЙТ В БОЮ", "ALLY IN COMBAT");
                float aw = Render2D.measureTextBold(vg, alert, 8.2f) + 12f;
                float ax = bx + bw * 0.5f - aw * 0.5f;
                float ay = by - (mm.esp.nametags.isEnabled() ? 32f : 16f);
                Render2D.drawRoundedRect(vg, ax, ay, aw, 13f, 4f, 0xE6B91C1C);
                Render2D.drawTextBold(vg, alert, bx + bw * 0.5f, ay + 6.5f, 8.2f, 0xFFFFFFFF,
                        NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
            }
        }
    }

    private int resolveTracerColor(ModuleManager mm, Entity e, boolean isFriend, float distT, int entityCol) {
        if (isFriend) {
            return mm.tracers.friendColor.getValue();
        }
        return switch (mm.tracers.colorMode.getValue()) {
            case "По дистанции", "Дистанция" -> AetherPalette.lerpArgb(
                    mm.tracers.closeColor.getValue(), mm.tracers.farColor.getValue(), distT);
            case "Статика" -> mm.tracers.color.getValue();
            case "Радуга" -> AetherPalette.rainbow(ctx.globalTime * 0.6f + distT * 0.3f);
            case "По здоровью", "Здоровье" -> (e instanceof LivingEntity le)
                    ? AetherPalette.lerpArgb(0xFFEF4444, 0xFF22C55E,
                    Math.max(0f, Math.min(1f, le.getHealth() / Math.max(1f, le.getMaxHealth()))))
                    : entityCol;
            case "Команда / Друзья" -> entityCol;
            default -> entityCol;
        };
    }

    void renderTargetEsp(
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float tickDelta,
            float dt
    ) {
        long now = System.currentTimeMillis();
        if (mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living && living.isAlive()) {
            ctx.activeTarget = living;
            ctx.activeTargetMs = now;
        }
        LivingEntity target = ctx.activeTarget;
        if (target == null || !target.isAlive() || now - ctx.activeTargetMs > 3000L) return;

        boolean isFriend = target instanceof PlayerEntity && FriendsManager.get() != null
                && FriendsManager.get().isFriend(target.getName().getString());
        if (isFriend && mm.targetEsp.ignoreFriends.isEnabled()) return;
        if (!mm.targetEsp.throughWalls.isEnabled() && !ctx.canSeeEntity(mc, target)) return;

        targetSpinAngle += dt * mm.targetEsp.speed.asFloat() * 2.2f;
        Vec3d pos = target.getLerpedPos(tickDelta);
        double dist = pos.distanceTo(ctx.wts.getCamPos());
        float distAlpha = mm.targetEsp.fadeByDistance.isEnabled()
                ? Math.max(0.28f, Math.min(1f, 1.15f - (float) (dist / 64.0) * 0.85f))
                : 1f;

        double pulse = mm.targetEsp.pulsing.isEnabled()
                ? (1.0 + 0.12 * Math.sin(targetSpinAngle * mm.targetEsp.pulseSpeed.asFloat()))
                : 1.0;
        double rad = mm.targetEsp.radius.getValue() * pulse;
        double h = mm.targetEsp.height.getValue();
        float thick = mm.targetEsp.thickness.asFloat();
        int segs = Math.max(16, Math.min(64, mm.targetEsp.points.getValue().intValue()));
        boolean glow = mm.targetEsp.glow.isEnabled();

        String palMode = mm.targetEsp.palette.getValue();
        int pCol = isFriend
                ? mm.targetEsp.friendColor.getValue()
                : palette.resolvePalette(palMode, mm.targetEsp.primaryColor.getValue(),
                mm.targetEsp.secondaryColor.getValue(), ctx.globalTime, 1.0f);
        int sCol = isFriend
                ? AetherPalette.lerpArgb(mm.targetEsp.friendColor.getValue(), 0xFFFFFFFF, 0.35f)
                : palette.resolveSecondaryPalette(palMode, mm.targetEsp.primaryColor.getValue(),
                mm.targetEsp.secondaryColor.getValue(), ctx.globalTime, 1.0f);

        String style = mm.targetEsp.style.getValue();
        switch (style) {
            case "Цилиндр Jello" -> {
                int rings = Math.max(1, mm.targetEsp.ringCount.getValue().intValue());
                for (int r = 0; r < rings; r++) {
                    double yFrac = rings == 1 ? 0.5 : (double) r / (rings - 1);
                    double yLevel = pos.y + yFrac * h + Math.sin(targetSpinAngle * 2.0 + r * 1.5) * 0.08;
                    int ringCol = AetherPalette.lerpArgb(pCol, sCol, (float) yFrac);
                    boolean hasPrev = false;
                    float px = 0f;
                    float py = 0f;
                    for (int i = 0; i <= segs; i++) {
                        double a = targetSpinAngle + (i * Math.PI * 2.0 / segs);
                        double wx = pos.x + Math.cos(a) * rad;
                        double wz = pos.z + Math.sin(a) * rad;
                        if (ctx.wts.project(wx, yLevel, wz, ctx.ptScratch)) {
                            if (hasPrev) {
                                if (glow) {
                                    Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                            thick + 3.0f, AetherPalette.withAlpha(ringCol, Math.round(50f * distAlpha)));
                                }
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        thick, AetherPalette.withAlpha(ringCol, Math.round(220f * distAlpha)));
                            }
                            px = ctx.ptScratch[0];
                            py = ctx.ptScratch[1];
                            hasPrev = true;
                        } else {
                            hasPrev = false;
                        }
                    }
                }
                int ribCount = 6;
                for (int i = 0; i < ribCount; i++) {
                    double a = targetSpinAngle + (i * Math.PI * 2.0 / ribCount);
                    double wx = pos.x + Math.cos(a) * rad;
                    double wz = pos.z + Math.sin(a) * rad;
                    if (ctx.wts.project(wx, pos.y, wz, ctx.ptScratch)
                            && ctx.wts.project(wx, pos.y + h, wz, ctx.ptScratch2)) {
                        if (glow) {
                            Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                    ctx.ptScratch2[0], ctx.ptScratch2[1],
                                    thick + 2.0f, AetherPalette.withAlpha(pCol, Math.round(40f * distAlpha)));
                        }
                        Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                ctx.ptScratch2[0], ctx.ptScratch2[1],
                                thick * 0.85f, AetherPalette.withAlpha(sCol, Math.round(180f * distAlpha)));
                    }
                }
            }
            case "Кольцо" -> {
                int rings = Math.max(1, mm.targetEsp.ringCount.getValue().intValue());
                for (int r = 0; r < rings; r++) {
                    double tilt = (r * 0.45) - 0.2;
                    double rRad = rad * (1.0 + r * 0.2);
                    double cy = pos.y + target.getHeight() * (0.35 + r * 0.3)
                            + Math.sin(targetSpinAngle * 1.5 + r) * 0.1;
                    int col = AetherPalette.lerpArgb(pCol, sCol, (float) r / Math.max(1, rings - 1));
                    boolean hasPrev = false;
                    float px = 0f;
                    float py = 0f;
                    for (int i = 0; i <= segs; i++) {
                        double a = targetSpinAngle * (r % 2 == 0 ? 1.0 : -1.0) + (i * Math.PI * 2.0 / segs);
                        double wx = pos.x + Math.cos(a) * rRad;
                        double wz = pos.z + Math.sin(a) * rRad;
                        double wy = cy + Math.sin(a) * Math.sin(tilt) * rRad * 0.5;
                        if (ctx.wts.project(wx, wy, wz, ctx.ptScratch)) {
                            if (hasPrev) {
                                if (glow) {
                                    Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                            thick + 3.0f, AetherPalette.withAlpha(col, Math.round(60f * distAlpha)));
                                }
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        thick, AetherPalette.withAlpha(col, Math.round(235f * distAlpha)));
                            }
                            px = ctx.ptScratch[0];
                            py = ctx.ptScratch[1];
                            hasPrev = true;
                        } else {
                            hasPrev = false;
                        }
                    }
                }
            }
            case "Призма" -> {
                double apexTopY = pos.y + h + 0.25;
                double apexBotY = pos.y - 0.1;
                double midY = pos.y + h * 0.5;
                int vCount = 6;
                Arrays.fill(targetMidVis, false);
                boolean topVis = ctx.wts.project(pos.x, apexTopY, pos.z, ctx.ptScratch);
                float topX = ctx.ptScratch[0];
                float topY = ctx.ptScratch[1];
                boolean botVis = ctx.wts.project(pos.x, apexBotY, pos.z, ctx.ptScratch2);
                float botX = ctx.ptScratch2[0];
                float botY = ctx.ptScratch2[1];

                for (int i = 0; i < vCount; i++) {
                    double a = targetSpinAngle + (i * Math.PI * 2.0 / vCount);
                    double vx = pos.x + Math.cos(a) * rad;
                    double vz = pos.z + Math.sin(a) * rad;
                    if (ctx.wts.project(vx, midY, vz, ctx.ptScratch3)) {
                        targetMidPts[i][0] = ctx.ptScratch3[0];
                        targetMidPts[i][1] = ctx.ptScratch3[1];
                        targetMidVis[i] = true;
                    }
                }
                for (int i = 0; i < vCount; i++) {
                    int next = (i + 1) % vCount;
                    if (targetMidVis[i] && targetMidVis[next]) {
                        Render2D.drawLine(vg, targetMidPts[i][0], targetMidPts[i][1],
                                targetMidPts[next][0], targetMidPts[next][1],
                                thick, AetherPalette.withAlpha(sCol, Math.round(220f * distAlpha)));
                    }
                    if (topVis && targetMidVis[i]) {
                        if (glow) {
                            Render2D.drawLine(vg, topX, topY, targetMidPts[i][0], targetMidPts[i][1],
                                    thick + 2.5f, AetherPalette.withAlpha(pCol, Math.round(50f * distAlpha)));
                        }
                        Render2D.drawLine(vg, topX, topY, targetMidPts[i][0], targetMidPts[i][1],
                                thick * 0.9f, AetherPalette.withAlpha(pCol, Math.round(220f * distAlpha)));
                    }
                    if (botVis && targetMidVis[i]) {
                        Render2D.drawLine(vg, botX, botY, targetMidPts[i][0], targetMidPts[i][1],
                                thick * 0.9f, AetherPalette.withAlpha(sCol, Math.round(190f * distAlpha)));
                    }
                }
            }
            case "Кристалл Sims" -> {
                double cY = pos.y + target.getHeight() + 0.5 + Math.sin(targetSpinAngle * 2.0) * 0.12;
                double cRad = 0.28 * rad;
                double topY = cY + 0.48;
                double botY = cY - 0.48;
                int sides = 6;
                Arrays.fill(targetMidVis, false);
                boolean topVis = ctx.wts.project(pos.x, topY, pos.z, ctx.ptScratch);
                float topX = ctx.ptScratch[0];
                float topYScr = ctx.ptScratch[1];
                boolean botVis = ctx.wts.project(pos.x, botY, pos.z, ctx.ptScratch2);
                float botX = ctx.ptScratch2[0];
                float botYScr = ctx.ptScratch2[1];

                for (int i = 0; i < sides; i++) {
                    double a = targetSpinAngle * 1.5 + (i * Math.PI * 2.0 / sides);
                    double cx = pos.x + Math.cos(a) * cRad;
                    double cz = pos.z + Math.sin(a) * cRad;
                    if (ctx.wts.project(cx, cY, cz, ctx.ptScratch3)) {
                        targetMidPts[i][0] = ctx.ptScratch3[0];
                        targetMidPts[i][1] = ctx.ptScratch3[1];
                        targetMidVis[i] = true;
                    }
                }
                for (int i = 0; i < sides; i++) {
                    int next = (i + 1) % sides;
                    if (targetMidVis[i] && targetMidVis[next]) {
                        Render2D.drawLine(vg, targetMidPts[i][0], targetMidPts[i][1],
                                targetMidPts[next][0], targetMidPts[next][1],
                                thick, AetherPalette.withAlpha(pCol, Math.round(240f * distAlpha)));
                    }
                    if (topVis && targetMidVis[i]) {
                        if (glow) {
                            Render2D.drawLine(vg, topX, topYScr, targetMidPts[i][0], targetMidPts[i][1],
                                    thick + 2f, AetherPalette.withAlpha(pCol, Math.round(70f * distAlpha)));
                        }
                        Render2D.drawLine(vg, topX, topYScr, targetMidPts[i][0], targetMidPts[i][1],
                                thick * 0.9f, AetherPalette.withAlpha(pCol, Math.round(240f * distAlpha)));
                    }
                    if (botVis && targetMidVis[i]) {
                        Render2D.drawLine(vg, botX, botYScr, targetMidPts[i][0], targetMidPts[i][1],
                                thick * 0.9f, AetherPalette.withAlpha(sCol, Math.round(220f * distAlpha)));
                    }
                }
            }
            case "Спираль ДНК" -> {
                int helixSteps = 32;
                boolean prev1 = false;
                boolean prev2 = false;
                float p1x = 0f;
                float p1y = 0f;
                float p2x = 0f;
                float p2y = 0f;
                for (int step = 0; step <= helixSteps; step++) {
                    double frac = (double) step / helixSteps;
                    double y = pos.y + frac * h;
                    double a = targetSpinAngle + frac * Math.PI * 4.0;
                    double x1 = pos.x + Math.cos(a) * rad;
                    double z1 = pos.z + Math.sin(a) * rad;
                    double x2 = pos.x + Math.cos(a + Math.PI) * rad;
                    double z2 = pos.z + Math.sin(a + Math.PI) * rad;

                    boolean vis1 = ctx.wts.project(x1, y, z1, ctx.ptScratch);
                    float cur1x = ctx.ptScratch[0];
                    float cur1y = ctx.ptScratch[1];
                    boolean vis2 = ctx.wts.project(x2, y, z2, ctx.ptScratch2);
                    float cur2x = ctx.ptScratch2[0];
                    float cur2y = ctx.ptScratch2[1];

                    int col1 = AetherPalette.lerpArgb(pCol, sCol, (float) frac);
                    int col2 = AetherPalette.lerpArgb(sCol, pCol, (float) frac);

                    if (prev1 && vis1) {
                        if (glow) {
                            Render2D.drawLine(vg, p1x, p1y, cur1x, cur1y,
                                    thick + 2.5f, AetherPalette.withAlpha(col1, Math.round(50f * distAlpha)));
                        }
                        Render2D.drawLine(vg, p1x, p1y, cur1x, cur1y,
                                thick, AetherPalette.withAlpha(col1, Math.round(230f * distAlpha)));
                    }
                    if (prev2 && vis2) {
                        if (glow) {
                            Render2D.drawLine(vg, p2x, p2y, cur2x, cur2y,
                                    thick + 2.5f, AetherPalette.withAlpha(col2, Math.round(50f * distAlpha)));
                        }
                        Render2D.drawLine(vg, p2x, p2y, cur2x, cur2y,
                                thick, AetherPalette.withAlpha(col2, Math.round(230f * distAlpha)));
                    }
                    if (step % 3 == 0 && vis1 && vis2) {
                        Render2D.drawLine(vg, cur1x, cur1y, cur2x, cur2y,
                                thick * 0.8f, AetherPalette.withAlpha(0xFFE2E8F0, Math.round(160f * distAlpha)));
                    }
                    if (vis1) {
                        p1x = cur1x;
                        p1y = cur1y;
                        prev1 = true;
                    } else {
                        prev1 = false;
                    }
                    if (vis2) {
                        p2x = cur2x;
                        p2y = cur2y;
                        prev2 = true;
                    } else {
                        prev2 = false;
                    }
                }
            }
            case "Маячок" -> {
                double beamTopY = pos.y + 10.0;
                double bRad = rad * 0.45;
                int beamRays = 4;
                for (int i = 0; i < beamRays; i++) {
                    double a = i * Math.PI * 2.0 / beamRays;
                    double rx = pos.x + Math.cos(a) * bRad;
                    double rz = pos.z + Math.sin(a) * bRad;
                    if (ctx.wts.project(rx, pos.y, rz, ctx.ptScratch)
                            && ctx.wts.project(rx, beamTopY, rz, ctx.ptScratch2)) {
                        if (glow) {
                            Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                    ctx.ptScratch2[0], ctx.ptScratch2[1],
                                    thick + 3f, AetherPalette.withAlpha(pCol, Math.round(40f * distAlpha)));
                        }
                        Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                ctx.ptScratch2[0], ctx.ptScratch2[1],
                                thick, AetherPalette.withAlpha(pCol, Math.round(190f * distAlpha)));
                    }
                }
                for (int p = 0; p < 3; p++) {
                    double ringY = pos.y + ((ctx.globalTime * 3.5 + p * 3.3) % 10.0);
                    boolean hasPrev = false;
                    float px = 0f;
                    float py = 0f;
                    for (int i = 0; i <= segs; i++) {
                        double a = targetSpinAngle * 2.0 + (i * Math.PI * 2.0 / segs);
                        double wx = pos.x + Math.cos(a) * rad;
                        double wz = pos.z + Math.sin(a) * rad;
                        if (ctx.wts.project(wx, ringY, wz, ctx.ptScratch)) {
                            if (hasPrev) {
                                Render2D.drawLine(vg, px, py, ctx.ptScratch[0], ctx.ptScratch[1],
                                        thick * 0.85f, AetherPalette.withAlpha(sCol, Math.round(175f * distAlpha)));
                            }
                            px = ctx.ptScratch[0];
                            py = ctx.ptScratch[1];
                            hasPrev = true;
                        } else {
                            hasPrev = false;
                        }
                    }
                }
            }
            default -> { // "Призрак"
                int orbs = 10;
                for (int i = 0; i < orbs; i++) {
                    double a = targetSpinAngle + (i * Math.PI * 2.0 / orbs);
                    double ox = pos.x + Math.cos(a) * rad;
                    double oz = pos.z + Math.sin(a) * rad;
                    double oy = pos.y + target.getHeight() * 0.5 + Math.sin(a * 2.0 + targetSpinAngle) * 0.25;
                    if (ctx.wts.project(ox, oy, oz, ctx.ptScratch)) {
                        float r = 4.2f - (i % 3) * 0.7f;
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], r + 2.5f,
                                AetherPalette.withAlpha(pCol, Math.round(65f * distAlpha)));
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], r,
                                AetherPalette.withAlpha(i % 2 == 0 ? pCol : sCol, Math.round(240f * distAlpha)));
                    }
                }
            }
        }

        if (mm.targetEsp.orbitParticles.isEnabled()) {
            int sparkCount = 6;
            for (int i = 0; i < sparkCount; i++) {
                double sa = targetSpinAngle * (1.1 + i * 0.25) + i * 1.05;
                double sRad = rad * (0.8 + 0.35 * Math.sin(sa * 0.7));
                double sx = pos.x + Math.cos(sa) * sRad;
                double sz = pos.z + Math.sin(sa) * sRad;
                double sy = pos.y + target.getHeight() * 0.5 + Math.sin(sa * 1.8) * 0.45;
                if (ctx.wts.project(sx, sy, sz, ctx.ptScratch)) {
                    int sc = i % 2 == 0 ? pCol : sCol;
                    Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], 3.8f,
                            AetherPalette.withAlpha(sc, Math.round(80f * distAlpha)));
                    Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], 1.8f,
                            AetherPalette.withAlpha(0xFFFFFFFF, Math.round(230f * distAlpha)));
                }
            }
        }
    }

    void renderChams(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        Vec3d cam = ctx.wts.getCamPos();
        float maxDist = Math.max(1f, mm.chams.maxDistance.asFloat());
        float maxDistSq = maxDist * maxDist;
        String palMode = mm.chams.palette.getValue();
        int palCol = palette.resolvePalette(palMode, mm.chams.color.getValue(),
                ctx.globalTime, mm.chams.colorSpeed.asFloat());
        String shape = mm.chams.shape.getValue();
        float thickness = mm.chams.thickness.asFloat();
        float pulseMul = mm.chams.pulse.isEnabled()
                ? (0.76f + 0.24f * (float) Math.sin(ctx.globalTime * 4.2))
                : 1.0f;
        int fillAlpha = Math.round(mm.chams.opacity.asFloat() * 255f * pulseMul);
        boolean wireframe = mm.chams.wireframe.isEnabled();
        boolean distFade = mm.chams.distanceFade.isEnabled();
        boolean espActive = mm.esp.isEnabled();
        boolean hideArmorStands = mm.noRender.isEnabled() && mm.noRender.hideArmorStands.isEnabled();

        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !e.isAlive() || mm.freecam.isDummy(e)) continue;
            if (hideArmorStands && e instanceof ArmorStandEntity) continue;
            boolean isPlayer = e instanceof PlayerEntity;
            boolean isHostile = e instanceof HostileEntity;
            boolean isPassive = e instanceof PassiveEntity;
            boolean allow = (isPlayer && mm.chams.players.isEnabled())
                    || (isHostile && mm.chams.hostiles.isEnabled())
                    || (isPassive && mm.chams.passives.isEnabled());
            if (!allow) continue;

            double dx = e.getX() - cam.x;
            double dy = e.getY() - cam.y;
            double dz = e.getZ() - cam.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > maxDistSq) continue;

            boolean canSee = ctx.canSeeEntity(mc, e);
            if (!mm.chams.throughWalls.isEnabled() && !canSee) continue;

            boolean isFriend = isPlayer && FriendsManager.get() != null
                    && FriendsManager.get().isFriend(e.getName().getString());
            int drawCol;
            if (isFriend) {
                drawCol = mm.chams.friendColor.getValue();
            } else if ("Статика".equals(palMode) && (isPlayer || isHostile)) {
                drawCol = mm.chams.enemyColor.getValue();
            } else {
                drawCol = palCol;
            }
            if (mm.chams.colorByVis.isEnabled() && !canSee) {
                drawCol = AetherPalette.lerpArgb(drawCol, isFriend ? 0xFF0E7490 : 0xFF6366F1, 0.48f);
            }

            Vec3d lerped = e.getLerpedPos(tickDelta);
            double ox = lerped.x - e.getX();
            double oy = lerped.y - e.getY();
            double oz = lerped.z - e.getZ();
            Box bb = e.getBoundingBox().offset(ox, oy, oz).expand(0.04, 0.05, 0.04);

            float dist = (float) Math.sqrt(distSq);
            float depthT = Math.min(1f, dist / maxDist);
            float fadeMul = distFade ? (1f - 0.52f * depthT) : 1f;
            float occludeMul = canSee ? 1.0f : 0.72f;
            float fillA = fillAlpha * fadeMul * occludeMul;
            float rimA = (185f + 55f * (1f - depthT)) * fadeMul * occludeMul;

            // True 3D silhouette/wireframe volume rendering (plus layered 3D head/torso volume)
            if (wireframe) {
                ctx.render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                        AetherPalette.withAlpha(drawCol, Math.round(rimA)),
                        Math.max(1.0f, thickness * 0.85f),
                        AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.45f)),
                        false, 0f);
            }

            if (!ctx.wts.projectBox(bb, ctx.boxRect, ctx.ptScratch)) continue;
            float bx = ctx.boxRect[0];
            float by = ctx.boxRect[1];
            float bw = Math.max(8f, ctx.boxRect[2] - bx);
            float bh = Math.max(12f, ctx.boxRect[3] - by);

            switch (shape) {
                case "Силуэт" -> {
                    // Layered 3D silhouette: soft outer halo + projected 3D inner volume core
                    double insetX = (bb.maxX - bb.minX) * 0.14;
                    double insetZ = (bb.maxZ - bb.minZ) * 0.14;
                    ctx.render3DBox(vg,
                            bb.minX + insetX, bb.minY + 0.05, bb.minZ + insetZ,
                            bb.maxX - insetX, bb.maxY - 0.05, bb.maxZ - insetZ,
                            0, 0f,
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.82f)),
                            false, 0f);
                    float rad = Math.min(bw * 0.38f, 11f);
                    Render2D.drawRoundedGradient(vg, bx, by, bw, bh, rad,
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.70f)),
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.28f)), true);
                    if (!espActive) {
                        Render2D.drawRoundedOutline(vg, bx, by, bw, bh, rad, Math.max(1f, thickness * 0.85f),
                                AetherPalette.withAlpha(drawCol, Math.round(rimA * 0.90f)));
                    }
                }
                case "Свечение" -> {
                    ctx.render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                            AetherPalette.withAlpha(drawCol, Math.round(rimA * 0.32f)),
                            thickness * 2.2f,
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.55f)),
                            false, 0f);
                    Render2D.drawGlowBox(vg, bx, by, bw, bh, 4f, thickness * 1.2f,
                            AetherPalette.withAlpha(drawCol, Math.round(rimA)));
                }
                case "Стекло" -> {
                    ctx.render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                            AetherPalette.withAlpha(drawCol, Math.round(rimA * 0.72f)),
                            Math.max(1.0f, thickness * 0.75f),
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.50f)),
                            false, 0f);
                    Render2D.drawRoundedRect(vg, bx + 1.5f, by + 1.5f, bw - 3f, Math.min(5f, bh * 0.14f), 2.5f,
                            AetherPalette.withAlpha(0xFFFFFFFF, Math.round(28f * fadeMul)));
                    if (!espActive) {
                        Render2D.drawRoundedOutline(vg, bx, by, bw, bh, 4f, thickness,
                                AetherPalette.withAlpha(drawCol, Math.round(rimA)));
                    }
                }
                default -> { // "Коробка", "Углы", "Скобка"
                    boolean corners = "Углы".equals(shape) || "Скобка".equals(shape);
                    ctx.render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                            espActive ? 0 : AetherPalette.withAlpha(drawCol, Math.round(rimA)),
                            thickness,
                            AetherPalette.withAlpha(drawCol, Math.round(fillA * 0.65f)),
                            corners, "Скобка".equals(shape) ? 0.22f : 0.32f);
                }
            }
        }
    }

    void renderItemEspAndRareGlow(
            MinecraftClient mc,
            ModuleManager mm,
            NanoVgEngine engine,
            AetherPalette palette,
            float tickDelta
    ) {
        long vg = engine.handle();
        Vec3d cam = ctx.wts.getCamPos();
        boolean espOn = mm.itemEsp.isEnabled();
        boolean rarePhysicsGlow = mm.itemPhysics.isEnabled() && mm.itemPhysics.glowRare.isEnabled();
        int rarePhysCol = mm.itemPhysics.rareColor.getValue();

        float maxDist = Math.max(1f, mm.itemEsp.maxDistance.asFloat());
        float maxDistSq = maxDist * maxDist;
        int palCol = palette.resolvePalette(mm.itemEsp.palette.getValue(), mm.itemEsp.color.getValue(),
                ctx.globalTime, mm.itemEsp.colorSpeed.asFloat());
        String shape = mm.itemEsp.shape.getValue();
        float thickness = mm.itemEsp.thickness.asFloat();
        boolean cluster = espOn && mm.itemEsp.clusterStacks.isEnabled();
        boolean filterTrash = espOn && mm.itemEsp.valuablesOnly.isEnabled();
        boolean useRarity = espOn && mm.itemEsp.rarityColors.isEnabled();
        boolean distFade = espOn && mm.itemEsp.distanceFade.isEnabled();
        boolean showIcon = espOn && mm.itemEsp.showItemIcon.isEnabled();
        boolean showName = espOn && mm.itemEsp.showName.isEnabled();
        boolean showCount = espOn && mm.itemEsp.showCount.isEnabled();
        boolean drawBeam = espOn && mm.itemEsp.beam.isEnabled();
        boolean drawGlow = espOn && mm.itemEsp.glow.isEnabled();

        int clusterUsed = 0;

        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item) || !item.isAlive()) continue;
            ItemStack stack = item.getStack();
            if (stack.isEmpty()) continue;

            double dx = item.getX() - cam.x;
            double dy = item.getY() - cam.y;
            double dz = item.getZ() - cam.z;
            double distSq = dx * dx + dy * dy + dz * dz;

            Vec3d lerped = item.getLerpedPos(tickDelta);
            boolean isRareLoot = isRareItemStack(stack);

            // ItemPhysics rare loot glow (works standalone even if ItemEsp is off)
            if (rarePhysicsGlow && isRareLoot && distSq <= 1024.0 && ctx.canSeeEntity(mc, item)) {
                float pulse = 0.72f + 0.28f * (float) Math.sin(ctx.globalTime * 4.5 + item.getId());
                ctx.drawHolographicGroundDisc(vg, lerped.x, lerped.y + 0.03, lerped.z,
                        0.42f + 0.08f * pulse, 1.4f,
                        AetherPalette.withAlpha(rarePhysCol, Math.round(180f * pulse)),
                        true, Math.round(42f * pulse));
                if (ctx.wts.projectClippedSegment(lerped.x, lerped.y + 0.05, lerped.z,
                        lerped.x, lerped.y + 1.35, lerped.z, ctx.segScratch)) {
                    Render2D.drawTaperedLine(vg, ctx.segScratch[0], ctx.segScratch[1],
                            ctx.segScratch[2], ctx.segScratch[3],
                            3.0f, 0.5f,
                            AetherPalette.withAlpha(rarePhysCol, Math.round(115f * pulse)),
                            AetherPalette.withAlpha(rarePhysCol, 0));
                }
            }

            if (!espOn) continue;
            if (distSq > maxDistSq) continue;
            if (filterTrash && TRASH_ITEMS.contains(stack.getItem())) continue;
            if (!mm.itemEsp.throughWalls.isEnabled() && !ctx.canSeeEntity(mc, item)) continue;

            float dist = (float) Math.sqrt(distSq);
            float alphaMul = distFade ? Math.max(0.28f, Math.min(1f, 1.08f - (dist / maxDist) * 0.78f)) : 1f;
            int itemCol = useRarity ? resolveRarityColor(stack, palCol) : palCol;

            if (drawBeam && isRareLoot
                    && ctx.wts.projectClippedSegment(lerped.x, lerped.y + 0.06, lerped.z,
                    lerped.x, lerped.y + 4.2, lerped.z, ctx.segScratch)) {
                Render2D.drawTaperedLine(vg, ctx.segScratch[0], ctx.segScratch[1],
                        ctx.segScratch[2], ctx.segScratch[3],
                        2.8f, 0.6f,
                        AetherPalette.withAlpha(itemCol, Math.round(150f * alphaMul)),
                        AetherPalette.withAlpha(itemCol, 0));
            }

            Box bb = new Box(lerped.x - 0.24, lerped.y, lerped.z - 0.24,
                    lerped.x + 0.24, lerped.y + 0.48, lerped.z + 0.24);
            if (ctx.wts.projectBox(bb, ctx.boxRect, ctx.ptScratch)) {
                float bx = ctx.boxRect[0];
                float by = ctx.boxRect[1];
                float bw = Math.max(6f, ctx.boxRect[2] - bx);
                float bh = Math.max(6f, ctx.boxRect[3] - by);
                if (drawGlow) {
                    Render2D.drawGlowBox(vg, bx, by, bw, bh, 3f, thickness * 1.5f,
                            AetherPalette.withAlpha(itemCol, Math.round(55f * alphaMul)));
                    Render2D.drawRoundedRect(vg, bx, by, bw, bh, 3f,
                            AetherPalette.withAlpha(itemCol, Math.round(22f * alphaMul)));
                    Render2D.drawRoundedRect(vg, bx + 1f, by + 1f, bw - 2f, Math.min(4f, bh * 0.18f), 2f,
                            AetherPalette.withAlpha(0xFFFFFFFF, Math.round(22f * alphaMul)));
                }
                VisualRenderer.drawShapeOutline(vg, shape, bx, by, bw, bh, thickness,
                        AetherPalette.withAlpha(itemCol, Math.round(225f * alphaMul)));

                if (!cluster && (showIcon || showName || showCount)) {
                    drawItemTag(engine, mc, palette, stack, stack.getCount(),
                            bx + bw * 0.5f, by - 14f, itemCol, alphaMul, showIcon, showName, showCount);
                }
            }

            if (cluster && (showIcon || showName || showCount)) {
                int merged = -1;
                Item it = stack.getItem();
                for (int c = 0; c < clusterUsed; c++) {
                    if (clusterItem[c] != it) continue;
                    double cdx = clusterX[c] - lerped.x;
                    double cdy = clusterY[c] - lerped.y;
                    double cdz = clusterZ[c] - lerped.z;
                    if (cdx * cdx + cdy * cdy + cdz * cdz <= 4.84) { // 2.2m radius
                        merged = c;
                        break;
                    }
                }
                if (merged >= 0) {
                    int n = clusterStacks[merged] + 1;
                    clusterX[merged] += (lerped.x - clusterX[merged]) / n;
                    clusterY[merged] += (lerped.y - clusterY[merged]) / n;
                    clusterZ[merged] += (lerped.z - clusterZ[merged]) / n;
                    clusterStacks[merged] = n;
                    clusterCount[merged] += stack.getCount();
                    if (distSq < clusterDistSq[merged]) {
                        clusterDistSq[merged] = distSq;
                    }
                } else if (clusterUsed < MAX_ITEM_CLUSTERS) {
                    clusterItem[clusterUsed] = it;
                    clusterRepStack[clusterUsed] = stack;
                    clusterX[clusterUsed] = lerped.x;
                    clusterY[clusterUsed] = lerped.y;
                    clusterZ[clusterUsed] = lerped.z;
                    clusterCount[clusterUsed] = stack.getCount();
                    clusterStacks[clusterUsed] = 1;
                    clusterDistSq[clusterUsed] = distSq;
                    clusterUsed++;
                }
            }
        }

        if (cluster && clusterUsed > 0) {
            for (int c = 0; c < clusterUsed; c++) {
                ItemStack rep = clusterRepStack[c];
                if (rep == null) continue;
                if (!ctx.wts.project(clusterX[c], clusterY[c] + 0.62, clusterZ[c], ctx.ptScratch)) continue;
                float dist = (float) Math.sqrt(clusterDistSq[c]);
                float alphaMul = distFade ? Math.max(0.28f, Math.min(1f, 1.08f - (dist / maxDist) * 0.78f)) : 1f;
                int itemCol = useRarity ? resolveRarityColor(rep, palCol) : palCol;
                drawItemTag(engine, mc, palette, rep, clusterCount[c],
                        ctx.ptScratch[0], ctx.ptScratch[1] - 8f, itemCol, alphaMul, showIcon, showName, showCount);
            }
            Arrays.fill(clusterItem, 0, clusterUsed, null);
            Arrays.fill(clusterRepStack, 0, clusterUsed, null);
        }
    }

    private void drawItemTag(
            NanoVgEngine engine,
            MinecraftClient mc,
            AetherPalette palette,
            ItemStack stack,
            int totalCount,
            float centerX,
            float topY,
            int accentCol,
            float alphaMul,
            boolean showIcon,
            boolean showName,
            boolean showCount
    ) {
        long vg = engine.handle();
        String label = "";
        if (showName) {
            label = stack.getName().getString();
        }
        if (showCount && (totalCount > 1 || !showName)) {
            label = label.isEmpty() ? ("×" + totalCount) : (label + " ×" + totalCount);
        }
        float iconSz = showIcon ? 11f : 0f;
        float textW = label.isEmpty() ? 0f : Render2D.measureTextBold(vg, label, 8.4f);
        float gap = (showIcon && !label.isEmpty()) ? 4f : 0f;
        float padX = 5f;
        float tw = Math.max(16f, padX * 2f + iconSz + gap + textW);
        float th = 14f;
        float tx = centerX - tw * 0.5f;

        int aBg = Math.round(195f * alphaMul);
        int aRim = Math.round(160f * alphaMul);
        int aTxt = Math.round(245f * alphaMul);
        Render2D.drawRoundedRect(vg, tx, topY, tw, th, 4.5f, AetherPalette.withAlpha(palette.surface, aBg));
        Render2D.drawRoundedOutline(vg, tx, topY, tw, th, 4.5f, 0.85f, AetherPalette.withAlpha(accentCol, aRim));

        float curX = tx + padX;
        if (showIcon) {
            engine.textures().drawItemIcon(engine, mc, stack, curX, topY + (th - iconSz) * 0.5f, iconSz, palette);
            curX += iconSz + gap;
        }
        if (!label.isEmpty()) {
            Render2D.drawTextBold(vg, label, curX, topY + th * 0.5f, 8.4f,
                    AetherPalette.withAlpha(accentCol, aTxt),
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        }
    }

    private static boolean isRareItemStack(ItemStack stack) {
        if (stack.hasGlint()) return true;
        Rarity r = stack.getRarity();
        if (r != null && r != Rarity.COMMON) return true;
        Item it = stack.getItem();
        return it == Items.DIAMOND || it == Items.NETHERITE_INGOT || it == Items.NETHERITE_SCRAP
                || it == Items.ANCIENT_DEBRIS || it == Items.EMERALD || it == Items.TOTEM_OF_UNDYING
                || it == Items.ENDER_PEARL || it == Items.GOLDEN_APPLE || it == Items.ENCHANTED_GOLDEN_APPLE
                || it == Items.ELYTRA || it == Items.MACE || it == Items.HEAVY_CORE || it == Items.TRIDENT;
    }

    private static int resolveRarityColor(ItemStack stack, int fallbackCol) {
        Rarity r = stack.getRarity();
        if (r == null) return fallbackCol;
        return switch (r) {
            case EPIC -> 0xFFD946EF;
            case RARE -> 0xFF38BDF8;
            case UNCOMMON -> 0xFFFACC15;
            default -> stack.hasGlint() ? 0xFFA78BFA : fallbackCol;
        };
    }

    void renderHitboxes(MinecraftClient mc, ModuleManager mm, long vg, float tickDelta) {
        if (mc.world == null || mc.player == null) return;
        int lineCol = mm.hitboxes.color.getValue();
        float thick = mm.hitboxes.lineWidth.asFloat();
        int fillAlpha = mm.hitboxes.fill.isEnabled() ? Math.round(mm.hitboxes.fillAlpha.asFloat() * 255f) : 0;
        boolean showEye = mm.hitboxes.eyeVector.isEnabled();
        int eyeCol = mm.hitboxes.eyeColor.getValue();
        boolean invisibleOk = mm.hitboxes.invisible.isEnabled();
        boolean playersOnly = mm.hitboxes.playersOnly.isEnabled();
        boolean throughWalls = mm.hitboxes.throughWalls.isEnabled();
        double expand = mm.hitboxes.expand.getValue();
        String shape = mm.hitboxes.shape.getValue();
        boolean hideArmorStands = mm.noRender.isEnabled() && mm.noRender.hideArmorStands.isEnabled();

        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
            if (!(e instanceof LivingEntity) || mm.freecam.isDummy(e)) continue;
            if (hideArmorStands && e instanceof ArmorStandEntity) continue;
            if (playersOnly && !(e instanceof PlayerEntity)) continue;
            if (e.isInvisible() && !invisibleOk) continue;
            if (!throughWalls && !ctx.canSeeEntity(mc, e)) continue;

            Vec3d lerped = e.getLerpedPos(tickDelta);
            double ox = lerped.x - e.getX();
            double oy = lerped.y - e.getY();
            double oz = lerped.z - e.getZ();
            Box bb = e.getBoundingBox().offset(ox, oy, oz);
            if (expand > 0.001) {
                bb = bb.expand(expand);
            }

            int boxCol = lineCol;
            if (mm.hitboxes.healthColor.isEnabled() && e instanceof LivingEntity le) {
                float hpRatio = Math.max(0f, Math.min(1f, le.getHealth() / Math.max(1f, le.getMaxHealth())));
                boxCol = AetherPalette.lerpArgb(0xFFEF4444, 0xFF22C55E, hpRatio);
            }
            int boxFill = AetherPalette.withAlpha(boxCol, fillAlpha);

            if ("Цилиндр".equals(shape)) {
                double cx = (bb.minX + bb.maxX) * 0.5;
                double cz = (bb.minZ + bb.maxZ) * 0.5;
                float r = (float) ((bb.maxX - bb.minX) * 0.5);
                ctx.drawHolographicGroundDisc(vg, cx, bb.minY, cz, r, thick, boxCol, false, 0);
                ctx.drawHolographicGroundDisc(vg, cx, bb.maxY, cz, r, thick, boxCol, false, 0);
                for (int k = 0; k < 4; k++) {
                    double a = k * Math.PI * 0.5;
                    double rx = cx + Math.cos(a) * r;
                    double rz = cz + Math.sin(a) * r;
                    if (ctx.wts.projectClippedSegment(rx, bb.minY, rz, rx, bb.maxY, rz, ctx.segScratch)) {
                        Render2D.drawLine(vg, ctx.segScratch[0], ctx.segScratch[1],
                                ctx.segScratch[2], ctx.segScratch[3], thick, boxCol);
                    }
                }
            } else {
                boolean isCorners = "Углы".equals(shape);
                if ("Свечение".equals(shape)) {
                    ctx.render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                            AetherPalette.withAlpha(boxCol, 65), thick * 2.4f, 0, false, 0f);
                }
                ctx.render3DBox(vg, bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ,
                        boxCol, thick, boxFill, isCorners, 0.28f);
            }

            if (showEye) {
                Vec3d rot = e.getRotationVector();
                double eyeLen = mm.hitboxes.eyeVectorLength.asFloat();
                double eyeX = lerped.x;
                double eyeY = e.getEyeY() + oy;
                double eyeZ = lerped.z;
                double targetX = eyeX + rot.x * eyeLen;
                double targetY = eyeY + rot.y * eyeLen;
                double targetZ = eyeZ + rot.z * eyeLen;

                if (ctx.wts.projectClippedSegment(eyeX, eyeY, eyeZ, targetX, targetY, targetZ, ctx.segScratch)) {
                    Render2D.drawLine(vg, ctx.segScratch[0], ctx.segScratch[1],
                            ctx.segScratch[2], ctx.segScratch[3], 1.7f, eyeCol);
                    if (ctx.wts.project(targetX, targetY, targetZ, ctx.ptScratch2)) {
                        Render2D.drawCircle(vg, ctx.ptScratch2[0], ctx.ptScratch2[1], 2.6f, eyeCol);
                        Render2D.drawCircle(vg, ctx.ptScratch2[0], ctx.ptScratch2[1], 1.3f, 0xFFFFFFFF);
                    }
                }
            }
            if (mm.hitboxes.facingAngle.isEnabled()) {
                double yawRad = Math.toRadians(e.getYaw() + 90f);
                double spread = 0.45;
                double r = 0.85;
                if (ctx.wts.project(lerped.x, lerped.y + 0.05, lerped.z, ctx.ptScratch)
                        && ctx.wts.project(lerped.x + Math.cos(yawRad - spread) * r, lerped.y + 0.05,
                        lerped.z + Math.sin(yawRad - spread) * r, ctx.ptScratch2)
                        && ctx.wts.project(lerped.x + Math.cos(yawRad + spread) * r, lerped.y + 0.05,
                        lerped.z + Math.sin(yawRad + spread) * r, ctx.ptScratch3)) {
                    Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                            ctx.ptScratch2[0], ctx.ptScratch2[1], 1.4f, AetherPalette.withAlpha(eyeCol, 190));
                    Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1], 1.4f, AetherPalette.withAlpha(eyeCol, 190));
                }
            }
        }
    }
}
