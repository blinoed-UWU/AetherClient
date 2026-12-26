package dev.aetherclient.client.hud.impl;

import dev.aetherclient.client.AetherClientMain;
import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.hud.HudElement;
import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.impl.HudModule;
import dev.aetherclient.client.module.impl.TargetHudModule;
import dev.aetherclient.client.module.setting.NumberSetting;
import dev.aetherclient.client.render.NanoVgEngine;
import dev.aetherclient.client.render.Render2D;
import dev.aetherclient.client.render.WorldToScreen;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.nanovg.NanoVG;

import java.util.Locale;

public final class TargetHudElement extends HudElement {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    private final TargetHudModule module;
    private final HudModule hudModule;
    private final ItemStack[] armorStacks = new ItemStack[4];
    private WorldToScreen wts;

    private LivingEntity currentTarget;
    private Object lastWorld;
    private long lastSeenMs;
    private float smoothHp = 1f;
    private float trailHp = 1f;
    private float smoothAbsorb = 0f;
    private float showAnim = 0f;
    private float anchorVisAnim = 1f;
    private float hitPunch = 0f;
    private float prevHurtTime = 0f;
    private float wavePhase = 0f;
    private String cachedName = "";
    private String cachedSub = "";
    private boolean hasCached = false;
    private AbstractClientPlayerEntity cachedPlayerRef = null;
    private boolean maskCachedSkin = false;

    private float smoothFollowX = Float.NaN;
    private float smoothFollowY = Float.NaN;
    private final float[] ptScratch = new float[3];
    private final float[] anchorCheckScratch = new float[3];
    private boolean customWorldAnchorActive = false;

    public TargetHudElement(TargetHudModule module, HudModule hudModule) {
        super("targethud", "Карточка цели", 0.580f, 0.580f);
        setTitleEn("Target HUD");
        this.module = module;
        this.hudModule = hudModule;
        this.width = 180f;
        this.height = 58f;
    }

    public void setWorldToScreen(WorldToScreen wts) {
        this.wts = wts;
    }

    public void onAttackEntity(Entity target) {
        if (target instanceof LivingEntity living && isAllowed(living)) {
            currentTarget = living;
            lastSeenMs = System.currentTimeMillis();
            hitPunch = 1f;
        }
    }

    /**
     * Returns the currently tracked combat target (if alive and within hold window),
     * or {@code null} when idle. Used by {@link DynamicIslandHud}.
     */
    public LivingEntity getDisplayTarget() {
        long now = System.currentTimeMillis();
        if (currentTarget != null && currentTarget.isAlive()
                && (now - lastSeenMs) <= Math.round(module.holdSeconds.asFloat() * 1000f)) {
            return currentTarget;
        }
        return null;
    }

    private boolean isAllowed(LivingEntity entity) {
        if (!entity.isAlive()) return false;
        return !module.onlyPlayers.isEnabled() || entity instanceof PlayerEntity;
    }

    @Override
    public boolean isActive() {
        return module.isEnabled();
    }

    @Override
    public void setActive(boolean enabled) {
        module.setEnabled(enabled);
    }

    @Override
    public NumberSetting getScaleSetting() {
        return hudModule.scaleTarget;
    }

    @Override
    public boolean hasRenderableContent(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        if (mc != null && mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living && isAllowed(living)) {
            return true;
        }
        return (currentTarget != null && currentTarget.isAlive()
                && (now - lastSeenMs) <= Math.round(module.holdSeconds.asFloat() * 1000f))
                || showAnim > 0.02f;
    }

    @Override
    public boolean usesCustomWorldAnchor(MinecraftClient mc, boolean editMode) {
        customWorldAnchorActive = false;
        if (editMode || mc == null || wts == null || !wts.isValid()) {
            return false;
        }
        String posMode = module.positionMode.getValue();
        if ("Экран (HUD)".equals(posMode)) {
            return false;
        }
        LivingEntity display = peekLiveTarget(mc);
        if (display != null) {
            if (projectTargetAnchor(mc, display, posMode, anchorCheckScratch)) {
                customWorldAnchorActive = true;
                return true;
            }
            if (!Float.isNaN(smoothFollowX) && anchorVisAnim > 0.02f) {
                customWorldAnchorActive = true;
                return true;
            }
            return false;
        }
        if (!Float.isNaN(smoothFollowX) && showAnim > 0.02f && anchorVisAnim > 0.02f) {
            customWorldAnchorActive = true;
            return true;
        }
        return false;
    }

    private LivingEntity peekLiveTarget(MinecraftClient mc) {
        if (mc != null && mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living && isAllowed(living)) {
            return living;
        }
        return getDisplayTarget();
    }

    private boolean projectTargetAnchor(MinecraftClient mc, LivingEntity display, String posMode, float[] out3) {
        if (wts == null || !wts.isValid() || display == null || mc == null) {
            return false;
        }
        float tickDelta = mc.getRenderTickCounter() != null ? mc.getRenderTickCounter().getTickProgress(true) : 1f;
        Vec3d lp = display.getLerpedPos(tickDelta);
        double anchorX = lp.x;
        double anchorY;
        double anchorZ = lp.z;

        if ("Под ногами".equals(posMode)) {
            anchorY = lp.y - 0.05;
        } else if ("Над головой".equals(posMode)) {
            anchorY = lp.y + display.getHeight() + 0.35;
        } else {
            float camYawRad = mc.gameRenderer != null && mc.gameRenderer.getCamera() != null
                    ? (float) Math.toRadians(mc.gameRenderer.getCamera().getYaw())
                    : 0f;
            anchorX += Math.cos(camYawRad) * 0.55;
            anchorZ += Math.sin(camYawRad) * 0.55;
            anchorY = lp.y + display.getHeight() * 0.55;
        }
        return wts.project(anchorX, anchorY, anchorZ, out3);
    }

    @Override
    public void prepareSize(MinecraftClient mc, NanoVgEngine engine) {
        applyCardDimensions();
        this.elementScale = hudModule.scaleTarget.asFloat();
    }

    private void applyCardDimensions() {
        String style = module.cardStyle.getValue();
        boolean hasArmor = module.showArmor.isEnabled();
        if ("Компакт".equals(style)) {
            this.width = 156f;
            this.height = 38f;
        } else if ("Киберспорт".equals(style)) {
            this.width = 190f;
            this.height = hasArmor ? 64f : 52f;
        } else if ("Целестиал".equals(style)) {
            this.width = 186f;
            this.height = hasArmor ? 64f : 52f;
        } else if ("Круг".equals(style)) {
            this.width = 202f;
            this.height = hasArmor ? 62f : 54f;
        } else {
            this.width = 182f;
            this.height = hasArmor ? 62f : 50f;
        }
    }

    @Override
    public void render(
            MinecraftClient mc, NanoVgEngine engine, AetherPalette palette,
            float x, float y, float screenW, float screenH, boolean editMode, float dt
    ) {
        boolean ownAnchorTransform = this.customWorldAnchorActive;
        this.customWorldAnchorActive = false;

        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            currentTarget = null;
            cachedPlayerRef = null;
            maskCachedSkin = false;
            showAnim = 0f;
            hasCached = false;
            smoothFollowX = Float.NaN;
            smoothFollowY = Float.NaN;
        }

        wavePhase += dt * 4.2f;
        hitPunch = Math.max(0f, hitPunch - dt * 5.5f);

        long now = System.currentTimeMillis();
        if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && isAllowed(living)) {
            currentTarget = living;
            lastSeenMs = now;
        } else if (mc.world != null && FriendsManager.get() != null) {
            for (PlayerEntity friend : mc.world.getPlayers()) {
                if (friend == mc.player) continue;
                if (!FriendsManager.get().isFriend(friend.getName().getString())) continue;
                for (Entity e : mc.world.getEntities()) {
                    if (!(e instanceof LivingEntity living) || e == friend || e == mc.player) continue;
                    if (FriendsManager.get().isFriend(e.getName().getString())) continue;
                    if (!isAllowed(living)) continue;
                    if (living.hurtTime > 0 && friend.distanceTo(living) < 5.5f) {
                        currentTarget = living;
                        lastSeenMs = now;
                        break;
                    }
                }
            }
        }

        LivingEntity display = null;
        if (currentTarget != null && currentTarget.isAlive()
                && (now - lastSeenMs) <= Math.round(module.holdSeconds.asFloat() * 1000f)) {
            display = currentTarget;
        } else if (editMode && mc.player != null) {
            display = mc.player;
        }

        boolean showSample = editMode && display == null;
        float targetAlpha = (display != null || showSample) ? 1f : 0f;
        showAnim += (targetAlpha - showAnim) * Math.min(1f, dt * 14f);

        float hpRatio;
        float absorbAmount = 0f;
        float hurtFlash = 0f;
        boolean hasArmorEquipped = false;
        ItemStack heldStack = null;

        if (display != null) {
            float maxHp = Math.max(1f, display.getMaxHealth());
            hpRatio = Math.max(0f, Math.min(1f, display.getHealth() / maxHp));
            absorbAmount = display.getAbsorptionAmount();
            hurtFlash = Math.min(1f, display.hurtTime / 10f);
            if (display.hurtTime > prevHurtTime + 1f) {
                hitPunch = 1f;
            }
            prevHurtTime = display.hurtTime;

            String name = display.getName().getString();
            boolean hideSkin = false;
            if (display instanceof PlayerEntity && AetherClientMain.getInstance() != null) {
                var np = AetherClientMain.getInstance().getModuleManager().nameProtect;
                if (np.isEnabled() && np.maskInTargetHud.isEnabled()) {
                    if (display == mc.player || np.maskOthers.isEnabled()) {
                        name = np.mask(name);
                        hideSkin = np.maskSkin.isEnabled();
                    }
                }
            }
            float dist = mc.player != null ? mc.player.distanceTo(display) : 0f;
            cachedName = name;
            cachedPlayerRef = (display instanceof AbstractClientPlayerEntity acp) ? acp : null;
            maskCachedSkin = hideSkin;

            if (module.showDistance.isEnabled()) {
                cachedSub = String.format(Locale.ROOT, "%.1f HP  ·  %.1f%s",
                        display.getHealth(), dist, I18n.tr("м", "m"));
            } else {
                cachedSub = String.format(Locale.ROOT, "%.1f / %.1f HP",
                        display.getHealth(), maxHp);
            }
            if (absorbAmount > 0.05f && module.showAbsorption.isEnabled()) {
                cachedSub += String.format(Locale.ROOT, " +%.0f", absorbAmount);
            }

            if (module.showArmor.isEnabled()) {
                for (int i = 0; i < 4; i++) {
                    armorStacks[i] = display.getEquippedStack(ARMOR_SLOTS[i]);
                    if (!armorStacks[i].isEmpty()) hasArmorEquipped = true;
                }
                heldStack = display.getMainHandStack();
                if (!heldStack.isEmpty()) hasArmorEquipped = true;
            }
            hasCached = true;
        } else if (showSample) {
            hpRatio = 0.82f;
            absorbAmount = 4.0f;
            cachedName = "Aether Target";
            cachedSub = I18n.tr("16.4 HP  ·  3.2м +4", "16.4 HP  ·  3.2m +4");
            cachedPlayerRef = mc.player;
            maskCachedSkin = false;
            for (int i = 0; i < 4; i++) armorStacks[i] = null;
            hasCached = true;
        } else {
            if (showAnim < 0.02f || !hasCached) return;
            hpRatio = smoothHp;
        }

        if (showAnim < 0.02f) return;
        smoothHp += (hpRatio - smoothHp) * Math.min(1f, dt * 13f);
        if (trailHp < smoothHp) {
            trailHp = smoothHp;
        } else {
            trailHp += (smoothHp - trailHp) * Math.min(1f, dt * 3.8f);
        }
        smoothAbsorb += (absorbAmount - smoothAbsorb) * Math.min(1f, dt * 10f);

        applyCardDimensions();

        float renderX = x;
        float renderY = y;
        float distScale = 1.0f;
        float appliedScale = 1.0f;
        String posMode = module.positionMode.getValue();
        boolean worldMode = !editMode && !"Экран (HUD)".equals(posMode) && wts != null && wts.isValid();
        if (worldMode) {
            float userScale = ownAnchorTransform ? elementScale : 1.0f;
            if (display != null && module.scaleByDistance.isEnabled() && mc.player != null) {
                float dist = mc.player.distanceTo(display);
                distScale = Math.max(0.72f, Math.min(1.12f, 6.6f / (float) Math.sqrt(Math.max(1f, dist))));
            }
            appliedScale = userScale * distScale;

            if (display != null && projectTargetAnchor(mc, display, posMode, ptScratch)) {
                anchorVisAnim += (1f - anchorVisAnim) * Math.min(1f, dt * 14f);
                float scaledW = width * appliedScale;
                float scaledH = height * appliedScale;
                float targetCenterX;
                float targetCenterY;
                if ("Под ногами".equals(posMode)) {
                    targetCenterX = ptScratch[0];
                    targetCenterY = ptScratch[1] + 6f + scaledH * 0.5f;
                } else if ("Над головой".equals(posMode)) {
                    targetCenterX = ptScratch[0];
                    targetCenterY = ptScratch[1] - 8f - scaledH * 0.5f;
                } else {
                    targetCenterX = ptScratch[0] + 10f + scaledW * 0.5f;
                    targetCenterY = ptScratch[1];
                }
                float minCx = 8f + scaledW * 0.5f;
                float maxCx = Math.max(minCx, screenW - 8f - scaledW * 0.5f);
                float minCy = 8f + scaledH * 0.5f;
                float maxCy = Math.max(minCy, screenH - 8f - scaledH * 0.5f);
                targetCenterX = Math.max(minCx, Math.min(maxCx, targetCenterX));
                targetCenterY = Math.max(minCy, Math.min(maxCy, targetCenterY));

                if (module.smoothFollow.isEnabled()) {
                    if (Float.isNaN(smoothFollowX)) {
                        smoothFollowX = targetCenterX;
                        smoothFollowY = targetCenterY;
                    } else {
                        float speed = module.followSpeed.asFloat();
                        smoothFollowX += (targetCenterX - smoothFollowX) * Math.min(1.0f, dt * speed);
                        smoothFollowY += (targetCenterY - smoothFollowY) * Math.min(1.0f, dt * speed);
                    }
                    renderX = smoothFollowX - width * 0.5f;
                    renderY = smoothFollowY - height * 0.5f;
                } else {
                    smoothFollowX = targetCenterX;
                    smoothFollowY = targetCenterY;
                    renderX = targetCenterX - width * 0.5f;
                    renderY = targetCenterY - height * 0.5f;
                }
            } else {
                anchorVisAnim = Math.max(0f, anchorVisAnim - dt * 12f);
                if (anchorVisAnim < 0.02f) return;
                if (!Float.isNaN(smoothFollowX)) {
                    renderX = smoothFollowX - width * 0.5f;
                    renderY = smoothFollowY - height * 0.5f;
                }
            }
        } else {
            anchorVisAnim = 1f;
            smoothFollowX = Float.NaN;
            smoothFollowY = Float.NaN;
        }

        float finalAlpha = showAnim * anchorVisAnim;
        if (finalAlpha < 0.02f) return;

        long vg = engine.handle();
        NanoVG.nvgSave(vg);
        NanoVG.nvgGlobalAlpha(vg, finalAlpha);

        if (Math.abs(appliedScale - 1.0f) > 0.002f) {
            float cx = renderX + width * 0.5f;
            float cy = renderY + height * 0.5f;
            NanoVG.nvgTranslate(vg, cx, cy);
            NanoVG.nvgScale(vg, appliedScale, appliedScale);
            NanoVG.nvgTranslate(vg, -cx, -cy);
        }

        String cardStyle = module.cardStyle.getValue();
        String barStyle = module.barStyle.getValue();
        boolean showArmor = module.showArmor.isEnabled();
        int percent = Math.max(0, Math.min(100, Math.round(smoothHp * 100f)));
        int hpBadgeCol = percent > 55 ? 0xFF34D399 : (percent > 25 ? 0xFFF59E0B : 0xFFEF4444);

        if ("Компакт".equals(cardStyle)) {
            Render2D.drawHudGlass(engine, renderX, renderY, width, height, 8.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());
            drawAvatar(engine, mc, palette, renderX + 6f, renderY + 7f, 24f, 6f, hurtFlash);

            float textX = renderX + 36f;
            Render2D.pushScissor(vg, textX, renderY + 4f, width - 72f, 18f);
            Render2D.drawTextBold(vg, cachedName, textX, renderY + 13.5f, 9.8f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            Render2D.drawTextBold(vg, percent + "%", renderX + width - 8f, renderY + 13.5f, 9.2f, hpBadgeCol,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            drawHealthBar(vg, palette, barStyle, textX, renderY + 24f, width - 44f, 4.2f,
                    palette.primary, palette.tertiary, hpBadgeCol);
        } else if ("Целестиал".equals(cardStyle)) {
            Render2D.drawHudGlass(engine, renderX, renderY, width, height, 10.5f, screenW, screenH, palette,
                    Math.min(0.92f, hudModule.glassOpacity.asFloat() + 0.12f));
            Render2D.drawRoundedGradient(vg, renderX + 12f, renderY, width - 24f, 2.0f, 1f, 0xFF818CF8, 0xFF38BDF8, false);

            float avSize = 32f;
            drawAvatar(engine, mc, palette, renderX + 9f, renderY + 9f, avSize, 8f, hurtFlash);

            float textX = renderX + 48f;
            Render2D.pushScissor(vg, textX, renderY + 6f, width - 88f, 18f);
            Render2D.drawTextBold(vg, cachedName, textX, renderY + 15f, 10.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            Render2D.drawTextBold(vg, percent + "%", renderX + width - 9f, renderY + 15f, 9.2f, 0xFF38BDF8,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.drawText(vg, cachedSub, textX, renderY + 27f, 8.8f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            drawHealthBar(vg, palette, barStyle, textX, renderY + 36f, width - 57f, 4.6f,
                    0xFF818CF8, 0xFF38BDF8, hpBadgeCol);
            if (showArmor) {
                drawArmorSubRow(engine, mc, palette, textX, renderY + 45f, hasArmorEquipped, heldStack);
            }
        } else if ("Киберспорт".equals(cardStyle)) {
            Render2D.drawShadow(vg, renderX, renderY, width, height, 6f, 12f, 0x55000000);
            Render2D.drawRoundedRect(vg, renderX, renderY, width, height, 5f, 0xEC0D1016);
            Render2D.drawCornerRect(vg, renderX, renderY, width, height, 10f, 1.4f, palette.primary);

            float avSize = 32f;
            drawAvatar(engine, mc, palette, renderX + 9f, renderY + 9f, avSize, 4f, hurtFlash);

            float textX = renderX + 48f;
            String badgeStr = percent + "%";
            float bw = Render2D.measureTextBold(vg, badgeStr, 8.6f) + 10f;
            Render2D.pushScissor(vg, textX, renderY + 6f, Math.max(20f, width - 58f - bw), 18f);
            Render2D.drawTextBold(vg, cachedName, textX, renderY + 15f, 10.6f, 0xFFFFFFFF,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            Render2D.drawRoundedRect(vg, renderX + width - bw - 8f, renderY + 8.5f, bw, 13f, 3f, AetherPalette.withAlpha(hpBadgeCol, 36));
            Render2D.drawRoundedOutline(vg, renderX + width - bw - 8f, renderY + 8.5f, bw, 13f, 3f, 0.85f, AetherPalette.withAlpha(hpBadgeCol, 195));
            Render2D.drawTextBold(vg, badgeStr, renderX + width - bw * 0.5f - 8f, renderY + 15f, 8.6f, hpBadgeCol,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);

            Render2D.drawText(vg, cachedSub, textX, renderY + 27f, 8.8f, 0xFF9CA3AF,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            drawHealthBar(vg, palette, barStyle, textX, renderY + 36f, width - 57f, 4.8f,
                    hpBadgeCol, palette.primary, hpBadgeCol);
            if (showArmor) {
                drawArmorSubRow(engine, mc, palette, textX, renderY + 45f, hasArmorEquipped, heldStack);
            }
        } else if ("Круг".equals(cardStyle)) {
            Render2D.drawHudGlass(engine, renderX, renderY, width, height, 11f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());
            drawAvatar(engine, mc, palette, renderX + 9f, renderY + (height - 32f) * 0.5f, 32f, 8.5f, hurtFlash);

            float textX = renderX + 47f;
            float ringX = renderX + width - 26f;
            float ringY = renderY + height * 0.5f;
            float ringR = 15.5f;

            Render2D.pushScissor(vg, textX, renderY + 7f, ringX - ringR - textX - 8f, 20f);
            Render2D.drawTextBold(vg, cachedName, textX, renderY + 17f, 10.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            Render2D.drawText(vg, cachedSub, textX, renderY + 30f, 8.8f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            if (showArmor) {
                drawArmorSubRow(engine, mc, palette, textX, renderY + 41f, hasArmorEquipped, heldStack);
            }

            // Circular HP gauge + golden absorption outer ring
            int ringCol = "Акцент".equals(barStyle) ? palette.primary : hpBadgeCol;
            Render2D.drawCircleOutline(vg, ringX, ringY, ringR, 3.0f, AetherPalette.withAlpha(palette.onSurface, 28));
            if (trailHp > smoothHp + 0.005f) {
                Render2D.drawArc(vg, ringX, ringY, ringR, 3.0f, (float) (-Math.PI * 0.5),
                        (float) (trailHp * Math.PI * 2.0), AetherPalette.withAlpha(0xFFFF6B6B, 145));
            }
            Render2D.drawRadialProgressRing(vg, ringX, ringY, ringR, 3.0f, smoothHp, 0, ringCol, true);
            if (smoothAbsorb > 0.1f && module.showAbsorption.isEnabled()) {
                float absRatio = Math.min(1f, smoothAbsorb / 20f);
                Render2D.drawArc(vg, ringX, ringY, ringR + 3.0f, 1.5f, (float) (-Math.PI * 0.5),
                        (float) (absRatio * Math.PI * 2.0), 0xFFFBBF24);
            }
            Render2D.drawTextBold(vg, percent + "%", ringX, ringY + 0.5f, 8.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        } else { // "Стекло"
            Render2D.drawHudGlass(engine, renderX, renderY, width, height, 10.5f, screenW, screenH, palette, hudModule.glassOpacity.asFloat());
            drawAvatar(engine, mc, palette, renderX + 9f, renderY + 9f, 32f, 8f, hurtFlash);

            float textX = renderX + 47f;
            Render2D.pushScissor(vg, textX, renderY + 6f, width - 86f, 18f);
            Render2D.drawTextBold(vg, cachedName, textX, renderY + 15f, 10.6f, palette.onSurface,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
            Render2D.popScissor(vg);

            Render2D.drawTextBold(vg, percent + "%", renderX + width - 9f, renderY + 15f, 9.2f, hpBadgeCol,
                    NanoVG.NVG_ALIGN_RIGHT | NanoVG.NVG_ALIGN_MIDDLE);

            Render2D.drawText(vg, cachedSub, textX, renderY + 26.5f, 8.8f, palette.onSurfaceVariant,
                    NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);

            drawHealthBar(vg, palette, barStyle, textX, renderY + 35.5f, width - 56f, 4.6f,
                    palette.primary, palette.tertiary, hpBadgeCol);
            if (showArmor) {
                drawArmorSubRow(engine, mc, palette, textX, renderY + 44f, hasArmorEquipped, heldStack);
            }
        }

        NanoVG.nvgRestore(vg);
    }

    private void drawAvatar(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette,
            float x, float y, float size, float radius, float hurtFlash
    ) {
        long vg = engine.handle();
        float punch = 1f - hitPunch * 0.08f;
        NanoVG.nvgSave(vg);
        if (punch < 0.999f) {
            float cx = x + size * 0.5f;
            float cy = y + size * 0.5f;
            NanoVG.nvgTranslate(vg, cx, cy);
            NanoVG.nvgScale(vg, punch, punch);
            NanoVG.nvgTranslate(vg, -cx, -cy);
        }
        AbstractClientPlayerEntity ref = maskCachedSkin ? null : cachedPlayerRef;
        engine.textures().drawPlayerHead(engine, mc, ref, x, y, size, radius, hurtFlash, palette, cachedName);
        NanoVG.nvgRestore(vg);
    }

    private void drawHealthBar(
            long vg, AetherPalette palette, String barStyle,
            float bx, float by, float bw, float bh,
            int startCol, int endCol, int hpStatusCol
    ) {
        float r = bh * 0.5f;
        Render2D.drawRoundedRect(vg, bx, by, bw, bh, r, AetherPalette.withAlpha(palette.onSurface, 28));

        // Trailing damage bar
        if (trailHp > smoothHp + 0.004f) {
            float trailW = Math.min(bw, Math.max(bh, bw * trailHp));
            Render2D.drawRoundedRect(vg, bx, by, trailW, bh, r, AetherPalette.withAlpha(0xFFFF6B6B, 145));
        }

        if (smoothHp > 0.002f) {
            float fillW = Math.min(bw, Math.max(bh, bw * smoothHp));
            switch (barStyle != null ? barStyle : "Градиент") {
                case "Акцент" -> {
                    Render2D.drawRoundedRect(vg, bx, by, fillW, bh, r, palette.primary);
                    Render2D.drawRoundedRect(vg, bx + 1f, by + 0.4f, Math.max(0f, fillW - 2f), bh * 0.42f, r * 0.5f, 0x3CFFFFFF);
                    if (fillW > bh + 2f) {
                        Render2D.drawCircle(vg, bx + fillW - r, by + r, r * 1.15f, AetherPalette.withAlpha(0xFFFFFFFF, 165));
                    }
                }
                case "Сегменты" -> {
                    int segs = 10;
                    float gap = 2f;
                    float segW = (bw - gap * (segs - 1)) / segs;
                    float exactSegs = smoothHp * segs;
                    int fullSegs = (int) Math.floor(exactSegs);
                    float partial = exactSegs - fullSegs;
                    for (int i = 0; i < segs; i++) {
                        if (i > fullSegs) break;
                        float frac = i < fullSegs ? 1f : partial;
                        if (frac <= 0.04f) break;
                        int segCol = AetherPalette.lerpArgb(startCol, endCol, (float) i / Math.max(1, segs - 1));
                        Render2D.drawRoundedRect(vg, bx + i * (segW + gap), by, segW * frac, bh, 1.2f, segCol);
                    }
                }
                case "Сплошной" -> Render2D.drawRoundedRect(vg, bx, by, fillW, bh, r, hpStatusCol);
                case "Волна" -> {
                    float s1 = 0.5f + 0.5f * (float) Math.sin(wavePhase);
                    float s2 = 0.5f + 0.5f * (float) Math.sin(wavePhase + 1.85f);
                    int c0 = AetherPalette.lerpArgb(startCol, endCol, s1);
                    int c1 = AetherPalette.lerpArgb(endCol, startCol, s2);
                    Render2D.drawRoundedGradient(vg, bx, by, fillW, bh, r, c0, c1, false);
                    float shimmerPos = ((wavePhase * 0.35f) % 1.0f) * fillW;
                    Render2D.drawRadialGlowInRoundedRect(vg, bx, by, fillW, bh, r,
                            bx + shimmerPos, by + r, 1f, Math.max(12f, bw * 0.22f), 0x58FFFFFF);
                }
                default -> Render2D.drawRoundedGradient(vg, bx, by, fillW, bh, r, startCol, endCol, false);
            }
        }

        if (smoothAbsorb > 0.1f && module.showAbsorption.isEnabled()) {
            float absRatio = Math.min(1f, smoothAbsorb / 20f);
            float absW = Math.min(bw, bw * absRatio);
            Render2D.drawRoundedRect(vg, bx, by - 1.5f, absW, 1.8f, 0.9f, 0xFFFBBF24);
        }
    }

    private void drawArmorSubRow(
            NanoVgEngine engine, MinecraftClient mc, AetherPalette palette,
            float startX, float startY, boolean hasAny, ItemStack heldStack
    ) {
        if (!hasAny) return;
        long vg = engine.handle();
        float curX = startX;
        float iconSz = 12f;
        for (int i = 0; i < 4; i++) {
            ItemStack st = armorStacks[i];
            if (st == null || st.isEmpty()) continue;
            engine.textures().drawItemIcon(engine, mc, st, curX, startY, iconSz, palette);
            if (st.isDamageable() && st.getMaxDamage() > 0 && st.getDamage() > 0) {
                float dur = Math.max(0f, Math.min(1f, 1f - (float) st.getDamage() / st.getMaxDamage()));
                int dCol = dur > 0.5f ? 0xFF34D399 : (dur > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
                Render2D.drawRoundedRect(vg, curX, startY + iconSz + 0.5f, iconSz * dur, 1.4f, 0.7f, dCol);
            }
            curX += iconSz + 4f;
        }
        if (heldStack != null && !heldStack.isEmpty()) {
            Render2D.drawRoundedRect(vg, curX, startY + 2f, 1f, iconSz - 4f, 0.5f, AetherPalette.withAlpha(palette.outline, 150));
            curX += 4f;
            engine.textures().drawItemIcon(engine, mc, heldStack, curX, startY, iconSz, palette);
        }
    }
}
