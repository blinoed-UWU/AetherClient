package dev.aetherclient.client.render;

import dev.aetherclient.client.friend.FriendsManager;
import dev.aetherclient.client.module.ModuleManager;
import dev.aetherclient.client.theme.AetherPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import java.util.Arrays;

/**
 * Renders 3D player cosmetics (wings, horns, halo, hat, crown, cat ears, mask, dragon tail,
 * cape, arms, legs, auras) and ChinaHat with lerped 1st-person positioning, full glow support
 * across all slots, secondary palette resolution, and friend distance/LOS checks.
 */
final class CosmeticsRenderer {
    private final VisualRenderer ctx;
    private final float[] hatBaseScrX = new float[65];
    private final float[] hatBaseScrY = new float[65];
    private final float[] hatBaseDepth = new float[65];
    private final boolean[] hatBaseVis = new boolean[65];
    private final int[] hatOrderScratch = new int[65];

    CosmeticsRenderer(VisualRenderer ctx) {
        this.ctx = ctx;
    }

    void reset() {
        Arrays.fill(hatBaseVis, false);
    }

    void renderCosmetics(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.player == null || mc.world == null) return;

        renderPlayerCosmetics(mc.player, mc, mm, vg, palette, tickDelta, true);

        if (mm.cosmetics.showOnFriends.isEnabled() && FriendsManager.get() != null) {
            double maxDist = mm.cosmetics.maxFriendDistance.getValue();
            double maxDistSq = maxDist * maxDist;
            for (PlayerEntity p : mc.world.getPlayers()) {
                if (p == mc.player || !p.isAlive() || mm.freecam.isDummy(p)) continue;
                if (!FriendsManager.get().isFriend(p.getName().getString())) continue;
                if (p.squaredDistanceTo(mc.player) > maxDistSq) continue;
                if (!ctx.canSeeEntity(mc, p)) continue;
                renderPlayerCosmetics(p, mc, mm, vg, palette, tickDelta, false);
            }
        }
    }

    private void renderPlayerCosmetics(
            PlayerEntity player,
            MinecraftClient mc,
            ModuleManager mm,
            long vg,
            AetherPalette palette,
            float tickDelta,
            boolean isLocal
    ) {
        boolean isFirstPerson = isLocal && mc.options.getPerspective().isFirstPerson();
        if (isFirstPerson && !mm.cosmetics.firstPerson.isEnabled()) return;

        // Always use lerped position (never raw getX()/getEyeY()/getZ()) to eliminate 20 TPS jitter
        Vec3d lp = player.getLerpedPos(tickDelta);
        double eyeH = player.getEyeHeight(player.getPose());

        float headYaw = MathHelper.lerp(tickDelta, player.lastHeadYaw, player.headYaw);
        float bodyYaw = MathHelper.lerp(tickDelta, player.lastBodyYaw, player.bodyYaw);
        float pitch = MathHelper.lerp(tickDelta, player.lastPitch, player.getPitch());

        double headX = lp.x;
        double headY = lp.y + eyeH + (isFirstPerson ? mm.cosmetics.firstPersonOffsetY.asFloat() : 0.0);
        double headZ = lp.z;
        double bodyX = lp.x;
        double bodyY = lp.y + player.getHeight() * 0.65;
        double bodyZ = lp.z;

        float size = mm.cosmetics.size.asFloat();
        float speed = mm.cosmetics.speed.asFloat();
        double spin = ctx.globalTime * speed * 2.5;
        String palMode = mm.cosmetics.palette.getValue();
        float colSpd = mm.cosmetics.colorSpeed.asFloat();
        int baseCol = palette.resolvePalette(palMode, mm.cosmetics.color.getValue(),
                mm.cosmetics.secondaryColor.getValue(), ctx.globalTime, colSpd);
        int baseSecCol = palette.resolveSecondaryPalette(palMode, mm.cosmetics.color.getValue(),
                mm.cosmetics.secondaryColor.getValue(), ctx.globalTime, colSpd);

        float opacity = mm.cosmetics.opacity.asFloat();
        if (mm.cosmetics.pulse.isEnabled()) {
            opacity *= 0.8f + 0.2f * (float) Math.sin(ctx.globalTime * 3.5);
        }
        int alpha = Math.max(0, Math.min(255, Math.round(opacity * 255f)));
        int col = AetherPalette.withAlpha(baseCol, alpha);
        int secCol = AetherPalette.withAlpha(baseSecCol, alpha);
        boolean glow = mm.cosmetics.glow.isEnabled();

        // 1. Head Slot (never draw face mask directly over 1st-person camera eyes)
        String head = mm.cosmetics.headSlot.getValue();
        switch (head) {
            case "Нимб" -> renderHalo(vg, headX, headY, headZ, headYaw, pitch, size, spin, col, secCol, alpha, glow);
            case "Рога демона" -> renderDemonHorns(vg, headX, headY, headZ, headYaw, pitch, size, col, secCol, alpha, glow);
            case "Шляпа" -> renderHat(vg, headX, headY, headZ, headYaw, pitch, size, col, secCol, alpha, glow);
            case "Корона" -> renderCrown(vg, headX, headY, headZ, headYaw, pitch, size, spin, col, secCol, alpha, glow);
            case "Кошачьи ушки" -> renderCatEars(vg, headX, headY, headZ, headYaw, pitch, size, col, alpha, glow);
            case "Маска / Бандана" -> {
                if (!isFirstPerson) {
                    renderMask(vg, headX, headY, headZ, headYaw, pitch, size, col, alpha, glow);
                }
            }
            default -> {
            }
        }

        // 2. Body / Back Slot (hide wings, cape & tail in 1st-person so they never block camera eyes)
        if (!isFirstPerson) {
            String body = mm.cosmetics.bodySlot.getValue();
            if (body.startsWith("Крылья")) {
                boolean demon = body.contains("Демонические");
                boolean dragon = body.contains("Дракон");
                boolean fairy = body.contains("Фея");
                renderWings(vg, bodyX, bodyY, bodyZ, bodyYaw, size, col, secCol, alpha,
                        mm.cosmetics.flapSpeed.asFloat(), demon, dragon, fairy, glow);
            } else if ("Хвост дракона".equals(body)) {
                renderDragonTail(vg, bodyX, bodyY - 0.45, bodyZ, bodyYaw, size, col, secCol, alpha, glow);
            } else if ("Плащ".equals(body)) {
                renderCape(vg, bodyX, bodyY, bodyZ, bodyYaw, size, col, secCol, alpha, glow);
            }
        }

        // 3. Arms Slot
        String arms = mm.cosmetics.armsSlot.getValue();
        if (!"Нет".equals(arms) && !isFirstPerson) {
            renderArmsCosmetic(vg, bodyX, bodyY, bodyZ, bodyYaw, size, col, secCol, alpha, glow, arms);
        }

        // 4. Legs Slot
        String legs = mm.cosmetics.legsSlot.getValue();
        if (!"Нет".equals(legs)) {
            renderLegsCosmetic(vg, bodyX, bodyY - 0.7, bodyZ, bodyYaw, size, col, secCol, alpha, glow, legs);
        }

        // 5. Aura Slot
        String aura = mm.cosmetics.auraSlot.getValue();
        if ("Орбитальные сферы".equals(aura)) {
            renderOrbitingSpheres(vg, bodyX, bodyY, bodyZ, size, spin, col, secCol, alpha, glow);
        } else if ("Аура пламени".equals(aura)) {
            renderFlameAura(vg, bodyX, bodyY, bodyZ, size, spin, col, alpha, glow);
        } else if ("Световой вихрь".equals(aura)) {
            renderVortexAura(vg, bodyX, bodyY, bodyZ, size, spin, col, secCol, alpha, glow);
        }
    }

    private boolean projectHead(
            double rx, double ry, double rz,
            double cx, double cy, double cz,
            float headYaw, float pitch,
            float[] out
    ) {
        double cosP = Math.cos(Math.toRadians(pitch));
        double sinP = Math.sin(Math.toRadians(pitch));
        double y1 = ry * cosP - rz * sinP;
        double z1 = ry * sinP + rz * cosP;

        double cosY = Math.cos(Math.toRadians(-headYaw));
        double sinY = Math.sin(Math.toRadians(-headYaw));
        double x2 = rx * cosY + z1 * sinY;
        double z2 = -rx * sinY + z1 * cosY;

        return ctx.wts.project(cx + x2, cy + y1, cz + z2, out);
    }

    private boolean projectBody(
            double rx, double ry, double rz,
            double cx, double cy, double cz,
            float bodyYaw,
            float[] out
    ) {
        double cosY = Math.cos(Math.toRadians(-bodyYaw));
        double sinY = Math.sin(Math.toRadians(-bodyYaw));
        double x2 = rx * cosY + rz * sinY;
        double z2 = -rx * sinY + rz * cosY;

        return ctx.wts.project(cx + x2, cy + ry, cz + z2, out);
    }

    private static void drawGlowQuad(
            long vg,
            float x1, float y1, float x2, float y2,
            float x3, float y3, float x4, float y4,
            int fillCol, int outCol, float stroke,
            boolean glow, int alpha
    ) {
        if (glow) {
            int haloCol = AetherPalette.withAlpha(outCol, Math.round(alpha * 0.28f));
            Render2D.drawFilledPoly4(vg, x1, y1, x2, y2, x3, y3, x4, y4, 0, haloCol, stroke + 2.8f);
        }
        Render2D.drawFilledPoly4(vg, x1, y1, x2, y2, x3, y3, x4, y4, fillCol, outCol, stroke);
    }

    private static void drawGlowTri(
            long vg,
            float x1, float y1, float x2, float y2, float x3, float y3,
            int fillCol, int outCol, float stroke,
            boolean glow, int alpha
    ) {
        if (glow) {
            int haloCol = AetherPalette.withAlpha(outCol, Math.round(alpha * 0.28f));
            Render2D.drawFilledPoly3(vg, x1, y1, x2, y2, x3, y3, 0, haloCol, stroke + 2.8f);
        }
        Render2D.drawFilledPoly3(vg, x1, y1, x2, y2, x3, y3, fillCol, outCol, stroke);
    }

    private void renderHalo(
            long vg, double cx, double cy, double cz,
            float headYaw, float pitch, float size, double spin,
            int col, int secCol, int alpha, boolean glow
    ) {
        double rIn = 0.28 * size;
        double rOut = 0.42 * size;
        double hTop = 0.34 * size;
        double hBot = 0.29 * size;
        int segs = 16;
        int fillCol = AetherPalette.withAlpha(col, Math.round(alpha * 0.45f));

        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs + spin * 0.4;
            double a1 = (i + 1) * Math.PI * 2.0 / segs + spin * 0.4;
            double cos0 = Math.cos(a0);
            double sin0 = Math.sin(a0);
            double cos1 = Math.cos(a1);
            double sin1 = Math.sin(a1);

            if (projectHead(rIn * cos0, hTop, rIn * sin0, cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                    && projectHead(rOut * cos0, hTop, rOut * sin0, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                    && projectHead(rOut * cos1, hTop, rOut * sin1, cx, cy, cz, headYaw, pitch, ctx.ptScratch3)
                    && projectHead(rIn * cos1, hTop, rIn * sin1, cx, cy, cz, headYaw, pitch, ctx.ptScratch4)) {
                drawGlowQuad(vg,
                        ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                        fillCol, col, 1.2f, glow, alpha);
            }

            if (projectHead(rOut * cos0, hTop, rOut * sin0, cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                    && projectHead(rOut * cos0, hBot, rOut * sin0, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                    && projectHead(rOut * cos1, hBot, rOut * sin1, cx, cy, cz, headYaw, pitch, ctx.ptScratch3)
                    && projectHead(rOut * cos1, hTop, rOut * sin1, cx, cy, cz, headYaw, pitch, ctx.ptScratch4)) {
                int rimCol = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.55f));
                drawGlowQuad(vg,
                        ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                        rimCol, col, 1.0f, glow, alpha);
            }
        }
    }

    private void renderDemonHorns(
            long vg, double cx, double cy, double cz,
            float headYaw, float pitch, float size,
            int col, int secCol, int alpha, boolean glow
    ) {
        int baseFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.75f));
        int midFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.85f));

        for (int side = -1; side <= 1; side += 2) {
            double bx = side * 0.20 * size;
            double by = 0.18 * size;
            double bz = 0.10 * size;
            double bw = 0.045 * size;

            double mx = side * 0.33 * size;
            double my = 0.38 * size;
            double mz = -0.06 * size;
            double mw = 0.030 * size;

            double tx = side * 0.40 * size;
            double ty = 0.54 * size;
            double tz = -0.22 * size;

            double[][] bPts = {
                    {bx - bw * side, by, bz - bw},
                    {bx + bw * side, by, bz - bw},
                    {bx + bw * side, by, bz + bw},
                    {bx - bw * side, by, bz + bw}
            };
            double[][] mPts = {
                    {mx - mw * side, my, mz - mw},
                    {mx + mw * side, my, mz - mw},
                    {mx + mw * side, my, mz + mw},
                    {mx - mw * side, my, mz + mw}
            };

            for (int k = 0; k < 4; k++) {
                int next = (k + 1) % 4;
                if (projectHead(bPts[k][0], bPts[k][1], bPts[k][2], cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                        && projectHead(bPts[next][0], bPts[next][1], bPts[next][2], cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                        && projectHead(mPts[next][0], mPts[next][1], mPts[next][2], cx, cy, cz, headYaw, pitch, ctx.ptScratch3)
                        && projectHead(mPts[k][0], mPts[k][1], mPts[k][2], cx, cy, cz, headYaw, pitch, ctx.ptScratch4)) {
                    drawGlowQuad(vg,
                            ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                            baseFill, col, 1.4f, glow, alpha);
                }
            }

            if (projectHead(tx, ty, tz, cx, cy, cz, headYaw, pitch, ctx.ptScratch)) {
                float tipX = ctx.ptScratch[0];
                float tipY = ctx.ptScratch[1];
                for (int k = 0; k < 4; k++) {
                    int next = (k + 1) % 4;
                    if (projectHead(mPts[k][0], mPts[k][1], mPts[k][2], cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                            && projectHead(mPts[next][0], mPts[next][1], mPts[next][2], cx, cy, cz, headYaw, pitch, ctx.ptScratch3)) {
                        drawGlowTri(vg,
                                ctx.ptScratch2[0], ctx.ptScratch2[1],
                                ctx.ptScratch3[0], ctx.ptScratch3[1],
                                tipX, tipY, midFill, secCol, 1.4f, glow, alpha);
                    }
                }
                if (glow) {
                    Render2D.drawCircle(vg, tipX, tipY, 5.2f * size, AetherPalette.withAlpha(secCol, Math.round(alpha * 0.35f)));
                }
                Render2D.drawCircle(vg, tipX, tipY, 2.5f * size, 0xFFFFFFFF);
            }
        }
    }

    private void renderHat(
            long vg, double cx, double cy, double cz,
            float headYaw, float pitch, float size,
            int col, int secCol, int alpha, boolean glow
    ) {
        double apexY = 0.65 * size;
        double baseR = 0.44 * size;
        double brimY = 0.18 * size;
        int segs = 12;
        int fillCol = AetherPalette.withAlpha(col, Math.round(alpha * 0.70f));

        if (projectHead(0, apexY, -0.10 * size, cx, cy, cz, headYaw, pitch, ctx.ptScratch)) {
            float ax = ctx.ptScratch[0];
            float ay = ctx.ptScratch[1];
            for (int i = 0; i < segs; i++) {
                double a0 = i * Math.PI * 2.0 / segs;
                double a1 = (i + 1) * Math.PI * 2.0 / segs;
                if (projectHead(Math.cos(a0) * baseR, brimY, Math.sin(a0) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                        && projectHead(Math.cos(a1) * baseR, brimY, Math.sin(a1) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch3)) {
                    int faceFill = i % 2 == 0 ? fillCol : AetherPalette.withAlpha(secCol, Math.round(alpha * 0.60f));
                    drawGlowTri(vg, ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1],
                            ax, ay, faceFill, col, 1.2f, glow, alpha);
                }
            }
        }
    }

    private void renderCrown(
            long vg, double cx, double cy, double cz,
            float headYaw, float pitch, float size, double spin,
            int col, int secCol, int alpha, boolean glow
    ) {
        double baseR = 0.33 * size;
        double botY = 0.16 * size;
        double topY = 0.25 * size;
        int segs = 10;
        int goldFill = AetherPalette.withAlpha(0xFFFFD700, Math.round(alpha * 0.85f));
        int goldOutline = 0xFFFFA000;

        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs + spin * 0.2;
            double a1 = (i + 1) * Math.PI * 2.0 / segs + spin * 0.2;
            if (projectHead(Math.cos(a0) * baseR, botY, Math.sin(a0) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                    && projectHead(Math.cos(a1) * baseR, botY, Math.sin(a1) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                    && projectHead(Math.cos(a1) * baseR, topY, Math.sin(a1) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch3)
                    && projectHead(Math.cos(a0) * baseR, topY, Math.sin(a0) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch4)) {
                drawGlowQuad(vg,
                        ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                        goldFill, goldOutline, 1.2f, glow, alpha);
            }
        }

        int peaks = 5;
        for (int i = 0; i < peaks; i++) {
            double aMid = i * Math.PI * 2.0 / peaks + spin * 0.2;
            double aLeft = aMid - 0.28;
            double aRight = aMid + 0.28;
            double peakH = topY + 0.15 * size;

            if (projectHead(Math.cos(aLeft) * baseR, topY, Math.sin(aLeft) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                    && projectHead(Math.cos(aRight) * baseR, topY, Math.sin(aRight) * baseR, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                    && projectHead(Math.cos(aMid) * (baseR * 1.08), peakH, Math.sin(aMid) * (baseR * 1.08), cx, cy, cz, headYaw, pitch, ctx.ptScratch3)) {
                drawGlowTri(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                        ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1],
                        goldFill, goldOutline, 1.4f, glow, alpha);
                float gemX = ctx.ptScratch3[0];
                float gemY = ctx.ptScratch3[1];
                int gemCol = i % 2 == 0 ? col : secCol;
                if (glow) {
                    Render2D.drawCircle(vg, gemX, gemY, 6.0f * size, AetherPalette.withAlpha(gemCol, Math.round(alpha * 0.35f)));
                }
                Render2D.drawCircle(vg, gemX, gemY, 3.2f * size, gemCol);
                Render2D.drawCircle(vg, gemX, gemY, 1.6f * size, 0xFFFFFFFF);
            }
        }
    }

    private void renderCatEars(
            long vg, double cx, double cy, double cz,
            float headYaw, float pitch, float size,
            int col, int alpha, boolean glow
    ) {
        double upY = 0.18 * size;
        int outerFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.85f));
        int innerFill = AetherPalette.withAlpha(0xFFFF80AB, Math.round(alpha * 0.90f));

        for (int side = -1; side <= 1; side += 2) {
            double inX = side * 0.08 * size;
            double inY = upY;
            double inZ = 0.02 * size;
            double tipX = side * 0.28 * size;
            double tipY = upY + 0.30 * size;
            double tipZ = -0.04 * size;
            double exX = side * 0.32 * size;
            double exY = upY;
            double exZ = 0.02 * size;

            if (projectHead(inX, inY, inZ, cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                    && projectHead(exX, exY, exZ, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                    && projectHead(tipX, tipY, tipZ, cx, cy, cz, headYaw, pitch, ctx.ptScratch3)) {
                drawGlowTri(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                        ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1],
                        outerFill, col, 1.6f, glow, alpha);

                double iInX = inX * 0.75 + tipX * 0.25;
                double iExX = exX * 0.75 + tipX * 0.25;
                double iTipX = tipX * 0.85 + (inX + exX) * 0.075;
                double iTipY = upY + 0.22 * size;

                if (projectHead(iInX, inY + 0.03 * size, inZ, cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                        && projectHead(iExX, exY + 0.03 * size, exZ, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                        && projectHead(iTipX, iTipY, tipZ, cx, cy, cz, headYaw, pitch, ctx.ptScratch4)) {
                    Render2D.drawFilledPoly3(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                            ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch4[0], ctx.ptScratch4[1],
                            innerFill, 0xFFFF80AB, 1.0f);
                }
            }
        }
    }

    private void renderMask(
            long vg, double cx, double cy, double cz,
            float headYaw, float pitch, float size,
            int col, int alpha, boolean glow
    ) {
        double mY = -0.08 * size;
        double frontZ = 0.24 * size;
        int maskFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.75f));

        if (projectHead(-0.20 * size, mY, frontZ * 0.8, cx, cy, cz, headYaw, pitch, ctx.ptScratch)
                && projectHead(0.20 * size, mY, frontZ * 0.8, cx, cy, cz, headYaw, pitch, ctx.ptScratch2)
                && projectHead(0.18 * size, mY - 0.16 * size, frontZ * 0.7, cx, cy, cz, headYaw, pitch, ctx.ptScratch3)
                && projectHead(-0.18 * size, mY - 0.16 * size, frontZ * 0.7, cx, cy, cz, headYaw, pitch, ctx.ptScratch4)) {
            drawGlowQuad(vg,
                    ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                    ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                    maskFill, col, 1.4f, glow, alpha);
        }
    }

    private void renderWings(
            long vg, double cx, double cy, double cz,
            float bodyYaw, float size, int col, int secCol,
            int alpha, float flapSpeed, boolean demon, boolean dragon, boolean fairy, boolean glow
    ) {
        float flap = (float) Math.sin(ctx.globalTime * flapSpeed * 4.5f);
        double flapZ = flap * 0.32 * size;
        int membraneFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.55f));
        int membraneMidFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.60f));
        int boneCol = glow ? 0xFFFFFFFF : secCol;

        if (fairy) {
            int upperFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.42f));
            int lowerFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.36f));
            for (int side = -1; side <= 1; side += 2) {
                double rX = side * 0.10 * size;
                double rY = 0.04 * size;
                double rZ = -0.18 * size;
                double u1X = side * 0.72 * size;
                double u1Y = 0.56 * size;
                double u1Z = -0.28 * size + flapZ * 1.1;
                double u2X = side * 1.15 * size;
                double u2Y = 0.28 * size;
                double u2Z = -0.34 * size + flapZ * 1.5;
                double midX = side * 0.55 * size;
                double midY = -0.02 * size;
                double midZ = -0.24 * size + flapZ * 0.8;
                double l1X = side * 0.88 * size;
                double l1Y = -0.34 * size;
                double l1Z = -0.30 * size + flapZ * 1.2;
                double l2X = side * 0.35 * size;
                double l2Y = -0.42 * size;
                double l2Z = -0.22 * size + flapZ * 0.6;
                if (projectBody(rX, rY, rZ, cx, cy, cz, bodyYaw, ctx.ptScratch)
                        && projectBody(u1X, u1Y, u1Z, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                        && projectBody(u2X, u2Y, u2Z, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                        && projectBody(midX, midY, midZ, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                    drawGlowQuad(vg,
                            ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                            upperFill, boneCol, glow ? 1.6f : 1.0f, glow, alpha);
                }
                if (projectBody(rX, rY - 0.06 * size, rZ, cx, cy, cz, bodyYaw, ctx.ptScratch)
                        && projectBody(midX, midY, midZ, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                        && projectBody(l1X, l1Y, l1Z, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                        && projectBody(l2X, l2Y, l2Z, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                    drawGlowQuad(vg,
                            ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                            lowerFill, col, glow ? 1.4f : 0.9f, glow, alpha);
                }
            }
            return;
        }

        for (int side = -1; side <= 1; side += 2) {
            double rX = side * 0.12 * size;
            double rY = 0.05 * size;
            double rZ = -0.18 * size;
            double eX = side * 0.60 * size;
            double eY = (demon ? 0.48 : (dragon ? 0.52 : 0.40)) * size;
            double eZ = -0.26 * size + flapZ * 0.7;
            double wX = side * 1.05 * size;
            double wY = (demon ? 0.68 : (dragon ? 0.75 : 0.55)) * size;
            double wZ = -0.34 * size + flapZ * 1.3;
            double tX = side * 1.45 * size;
            double tY = (demon ? 0.52 : (dragon ? 0.65 : 0.45)) * size;
            double tZ = -0.42 * size + flapZ * 1.8;

            double f1X = side * 1.20 * size;
            double f1Y = 0.10 * size;
            double f1Z = -0.36 * size + flapZ * 1.4;
            double f2X = side * 0.80 * size;
            double f2Y = -0.12 * size;
            double f2Z = -0.28 * size + flapZ * 0.9;
            double f3X = side * 0.42 * size;
            double f3Y = -0.22 * size;
            double f3Z = -0.22 * size + flapZ * 0.5;

            if (projectBody(rX, rY, rZ, cx, cy, cz, bodyYaw, ctx.ptScratch)
                    && projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                    && projectBody(f3X, f3Y, f3Z, cx, cy, cz, bodyYaw, ctx.ptScratch3)) {
                drawGlowTri(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                        ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1],
                        membraneFill, col, 1.4f, glow, alpha);
            }
            if (projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ctx.ptScratch)
                    && projectBody(wX, wY, wZ, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                    && projectBody(f2X, f2Y, f2Z, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                    && projectBody(f3X, f3Y, f3Z, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                drawGlowQuad(vg,
                        ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                        membraneMidFill, secCol, 1.4f, glow, alpha);
            }
            if (projectBody(wX, wY, wZ, cx, cy, cz, bodyYaw, ctx.ptScratch)
                    && projectBody(tX, tY, tZ, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                    && projectBody(f1X, f1Y, f1Z, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                    && projectBody(f2X, f2Y, f2Z, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                drawGlowQuad(vg,
                        ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                        membraneFill, col, 1.4f, glow, alpha);
            }

            drawSpar(vg, rX, rY, rZ, eX, eY, eZ, cx, cy, cz, bodyYaw, 3.2f, boneCol, col, glow, alpha);
            drawSpar(vg, eX, eY, eZ, wX, wY, wZ, cx, cy, cz, bodyYaw, 2.8f, boneCol, col, glow, alpha);
            drawSpar(vg, wX, wY, wZ, tX, tY, tZ, cx, cy, cz, bodyYaw, 2.4f, boneCol, col, glow, alpha);

            if ((demon || dragon)
                    && projectBody(eX, eY, eZ, cx, cy, cz, bodyYaw, ctx.ptScratch)
                    && projectBody(eX + side * 0.08 * size, eY + 0.10 * size, eZ, cx, cy, cz, bodyYaw, ctx.ptScratch2)) {
                Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                        ctx.ptScratch2[0], ctx.ptScratch2[1], 3.0f, 0xFFFFFFFF);
            }
        }
    }

    private void drawSpar(
            long vg,
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            double cx, double cy, double cz, float bodyYaw,
            float width, int boneCol, int glowCol, boolean glow, int alpha
    ) {
        if (projectBody(x0, y0, z0, cx, cy, cz, bodyYaw, ctx.ptScratch)
                && projectBody(x1, y1, z1, cx, cy, cz, bodyYaw, ctx.ptScratch2)) {
            if (glow) {
                Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                        ctx.ptScratch2[0], ctx.ptScratch2[1],
                        width + 3.0f, AetherPalette.withAlpha(glowCol, Math.round(alpha * 0.30f)));
            }
            Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                    ctx.ptScratch2[0], ctx.ptScratch2[1], width, boneCol);
        }
    }

    private void renderDragonTail(
            long vg, double cx, double cy, double cz,
            float bodyYaw, float size, int col, int secCol, int alpha, boolean glow
    ) {
        int segCount = 5;
        int tailFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.70f));
        int spikeFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.90f));

        for (int i = 0; i < segCount - 1; i++) {
            double sway0 = Math.sin(ctx.globalTime * 3.2 + i * 0.7) * (0.09 * (i + 1)) * size;
            double sway1 = Math.sin(ctx.globalTime * 3.2 + (i + 1) * 0.7) * (0.09 * (i + 2)) * size;

            double w0 = (0.14 - i * 0.02) * size;
            double w1 = (0.14 - (i + 1) * 0.02) * size;
            double y0 = -i * 0.16 * size;
            double y1 = -(i + 1) * 0.16 * size;
            double z0 = -0.18 * size - (i * 0.18 * size);
            double z1 = -0.18 * size - ((i + 1) * 0.18 * size);

            if (projectBody(sway0 - w0, y0, z0, cx, cy, cz, bodyYaw, ctx.ptScratch)
                    && projectBody(sway0 + w0, y0, z0, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                    && projectBody(sway1 + w1, y1, z1, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                    && projectBody(sway1 - w1, y1, z1, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                drawGlowQuad(vg,
                        ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                        tailFill, col, 1.2f, glow, alpha);
            }

            if (projectBody(sway0 - w0 * 0.5, y0, z0, cx, cy, cz, bodyYaw, ctx.ptScratch)
                    && projectBody(sway0 + w0 * 0.5, y0, z0, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                    && projectBody(sway0, y0 + 0.12 * size, z0, cx, cy, cz, bodyYaw, ctx.ptScratch3)) {
                drawGlowTri(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                        ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1],
                        spikeFill, 0xFFFFFFFF, 1.0f, glow, alpha);
            }
        }
    }

    private void renderCape(
            long vg, double cx, double cy, double cz,
            float bodyYaw, float size, int col, int secCol, int alpha, boolean glow
    ) {
        int rows = 4;
        int cols = 3;
        int capeFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.75f));
        int capeBorder = glow ? secCol : 0xFFFFD700;

        for (int r = 0; r < rows; r++) {
            double fracY0 = (double) r / rows;
            double fracY1 = (double) (r + 1) / rows;
            double y0 = 0.05 * size - fracY0 * 0.90 * size;
            double y1 = 0.05 * size - fracY1 * 0.90 * size;
            double wave0 = Math.sin(ctx.globalTime * 3.5 + fracY0 * 4.0) * 0.08 * size;
            double wave1 = Math.sin(ctx.globalTime * 3.5 + fracY1 * 4.0) * 0.08 * size;
            double z0 = -0.20 * size - fracY0 * 0.16 * size + wave0;
            double z1 = -0.20 * size - fracY1 * 0.16 * size + wave1;

            for (int c = 0; c < cols; c++) {
                double fracX0 = (double) c / cols * 2.0 - 1.0;
                double fracX1 = (double) (c + 1) / cols * 2.0 - 1.0;
                double x00 = fracX0 * (0.24 * size);
                double x10 = fracX1 * (0.24 * size);
                double x01 = fracX0 * (0.28 * size);
                double x11 = fracX1 * (0.28 * size);

                if (projectBody(x00, y0, z0, cx, cy, cz, bodyYaw, ctx.ptScratch)
                        && projectBody(x10, y0, z0, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                        && projectBody(x11, y1, z1, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                        && projectBody(x01, y1, z1, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                    boolean edge = r == rows - 1 || c == 0 || c == cols - 1;
                    int border = edge ? capeBorder : col;
                    drawGlowQuad(vg,
                            ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                            capeFill, border, 1.2f, glow && edge, alpha);
                }
            }
        }
    }

    private void renderArmsCosmetic(
            long vg, double cx, double cy, double cz,
            float bodyYaw, float size, int col, int secCol,
            int alpha, boolean glow, String mode
    ) {
        double armY = -0.15 * size;
        int bandFill = AetherPalette.withAlpha(col, Math.round(alpha * 0.80f));

        for (int side = -1; side <= 1; side += 2) {
            double ax = side * 0.38 * size;
            double bw = 0.09 * size;
            if ("Когти".equals(mode)) {
                double handY = armY - 0.24 * size;
                for (int c = -1; c <= 1; c++) {
                    double czOff = c * 0.04 * size;
                    if (projectBody(ax, handY, czOff, cx, cy, cz, bodyYaw, ctx.ptScratch)
                            && projectBody(ax + side * 0.05 * size, handY - 0.16 * size, czOff + 0.08 * size,
                            cx, cy, cz, bodyYaw, ctx.ptScratch2)) {
                        if (glow) {
                            Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                    ctx.ptScratch2[0], ctx.ptScratch2[1],
                                    4.6f, AetherPalette.withAlpha(secCol, Math.round(alpha * 0.30f)));
                        }
                        Render2D.drawLine(vg, ctx.ptScratch[0], ctx.ptScratch[1],
                                ctx.ptScratch2[0], ctx.ptScratch2[1],
                                glow ? 2.4f : 1.5f, AetherPalette.withAlpha(secCol, alpha));
                    }
                }
            } else if ("Браслеты".equals(mode)) {
                double wristY = armY - 0.16 * size;
                if (projectBody(ax - bw, wristY, 0, cx, cy, cz, bodyYaw, ctx.ptScratch)
                        && projectBody(ax + bw, wristY, 0, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                        && projectBody(ax + bw, wristY - 0.06 * size, 0, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                        && projectBody(ax - bw, wristY - 0.06 * size, 0, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                    drawGlowQuad(vg,
                            ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                            AetherPalette.withAlpha(secCol, Math.round(alpha * 0.85f)),
                            col, glow ? 1.8f : 1.1f, glow, alpha);
                }
            } else { // "Митенки / Рукава"
                if (projectBody(ax - bw, armY, 0, cx, cy, cz, bodyYaw, ctx.ptScratch)
                        && projectBody(ax + bw, armY, 0, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                        && projectBody(ax + bw, armY - 0.18 * size, 0, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                        && projectBody(ax - bw, armY - 0.18 * size, 0, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                    drawGlowQuad(vg,
                            ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                            ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                            bandFill, secCol, 1.4f, glow, alpha);
                }
            }
        }
    }

    private void renderLegsCosmetic(
            long vg, double cx, double cy, double cz,
            float bodyYaw, float size, int col, int secCol,
            int alpha, boolean glow, String mode
    ) {
        if ("Огненная поступь".equals(mode)) {
            int embers = 8;
            for (int i = 0; i < embers; i++) {
                double a = ctx.globalTime * 2.8 + i * (Math.PI * 2.0 / embers);
                double r = 0.28 * size;
                double fy = -0.58 * size + ((ctx.globalTime * 0.9 + i * 0.12) % 0.35) * size;
                if (projectBody(Math.cos(a) * r, fy, Math.sin(a) * r, cx, cy, cz, bodyYaw, ctx.ptScratch)) {
                    int fCol = AetherPalette.lerpArgb(col, 0xFFFFB703, (i % 3) * 0.35f);
                    if (glow) {
                        Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], 4.4f * size,
                                AetherPalette.withAlpha(fCol, Math.round(alpha * 0.30f)));
                    }
                    Render2D.drawCircle(vg, ctx.ptScratch[0], ctx.ptScratch[1], 2.1f * size,
                            AetherPalette.withAlpha(fCol, alpha));
                }
            }
            return;
        }
        double legTopY = -0.40 * size;
        int bandFill = AetherPalette.withAlpha(secCol, Math.round(alpha * 0.80f));

        for (int side = -1; side <= 1; side += 2) {
            double lx = side * 0.18 * size;
            double bw = 0.08 * size;
            if (projectBody(lx - bw, legTopY, 0, cx, cy, cz, bodyYaw, ctx.ptScratch)
                    && projectBody(lx + bw, legTopY, 0, cx, cy, cz, bodyYaw, ctx.ptScratch2)
                    && projectBody(lx + bw, legTopY - 0.16 * size, 0, cx, cy, cz, bodyYaw, ctx.ptScratch3)
                    && projectBody(lx - bw, legTopY - 0.16 * size, 0, cx, cy, cz, bodyYaw, ctx.ptScratch4)) {
                drawGlowQuad(vg,
                        ctx.ptScratch[0], ctx.ptScratch[1], ctx.ptScratch2[0], ctx.ptScratch2[1],
                        ctx.ptScratch3[0], ctx.ptScratch3[1], ctx.ptScratch4[0], ctx.ptScratch4[1],
                        bandFill, col, 1.4f, glow, alpha);
            }
        }
    }

    private void renderOrbitingSpheres(
            long vg, double cx, double cy, double cz,
            float size, double spin, int col, int secCol, int alpha, boolean glow
    ) {
        int count = 4;
        double orbR = 0.55 * size;
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2.0 / count + spin;
            double ox = Math.cos(a) * orbR;
            double oy = Math.sin(a * 2.0 + spin) * 0.12 * size;
            double oz = Math.sin(a) * orbR;
            if (ctx.wts.project(cx + ox, cy + oy, cz + oz, ctx.ptScratch)) {
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];
                float r = 4.5f * size;
                if (glow) {
                    Render2D.drawCircle(vg, sx, sy, r * 2.4f, AetherPalette.withAlpha(col, Math.round(alpha * 0.30f)));
                    Render2D.drawRing(vg, sx, sy, r * 1.6f, 1.2f, AetherPalette.withAlpha(secCol, Math.round(alpha * 0.70f)));
                }
                Render2D.drawCircle(vg, sx, sy, r, i % 2 == 0 ? col : secCol);
                Render2D.drawCircle(vg, sx - r * 0.25f, sy - r * 0.25f, r * 0.4f, 0xFFFFFFFF);
            }
        }
    }

    private void renderFlameAura(
            long vg, double cx, double cy, double cz,
            float size, double spin, int col, int alpha, boolean glow
    ) {
        int embers = 16;
        double auraR = 0.45 * size;
        for (int i = 0; i < embers; i++) {
            double t = (ctx.globalTime * 1.2 + (double) i / embers) % 1.0;
            double a = i * 2.4 + spin * 0.5;
            double ox = Math.cos(a) * (auraR * (0.8 + 0.3 * Math.sin(t * 6.28)));
            double oy = (-0.6 * size) + t * (1.2 * size);
            double oz = Math.sin(a) * (auraR * (0.8 + 0.3 * Math.sin(t * 6.28)));
            if (ctx.wts.project(cx + ox, cy + oy, cz + oz, ctx.ptScratch)) {
                float sx = ctx.ptScratch[0];
                float sy = ctx.ptScratch[1];
                float flameA = (1f - (float) t) * alpha;
                float r = (3.6f - (float) t * 2.2f) * size;
                int flameCol = AetherPalette.lerpArgb(col, 0xFFFFE57F, (float) t);
                if (glow) {
                    Render2D.drawCircle(vg, sx, sy, r * 2.2f, AetherPalette.withAlpha(flameCol, Math.round(flameA * 0.38f)));
                }
                Render2D.drawCircle(vg, sx, sy, r, AetherPalette.withAlpha(flameCol, Math.round(flameA)));
            }
        }
    }

    private void renderVortexAura(
            long vg, double cx, double cy, double cz,
            float size, double spin, int col, int secCol, int alpha, boolean glow
    ) {
        int trails = 3;
        double radius = 0.50 * size;
        for (int t = 0; t < trails; t++) {
            double phase = t * (Math.PI * 2.0 / trails);
            boolean prev = false;
            float px0 = 0f;
            float py0 = 0f;
            for (int i = 0; i <= 16; i++) {
                double frac = (double) i / 16.0;
                double a = frac * Math.PI * 3.0 + spin * 1.5 + phase;
                double r = radius * (1.0 - frac * 0.5);
                double vx = Math.cos(a) * r;
                double vy = (-0.5 + frac * 1.2) * size;
                double vz = Math.sin(a) * r;
                if (ctx.wts.project(cx + vx, cy + vy, cz + vz, ctx.ptScratch)) {
                    if (prev) {
                        int segCol = AetherPalette.lerpArgb(col, secCol, (float) frac);
                        int segA = Math.round(alpha * (1f - (float) frac * 0.5f));
                        if (glow) {
                            Render2D.drawLine(vg, px0, py0, ctx.ptScratch[0], ctx.ptScratch[1],
                                    5.2f, AetherPalette.withAlpha(segCol, Math.round(segA * 0.30f)));
                        }
                        Render2D.drawLine(vg, px0, py0, ctx.ptScratch[0], ctx.ptScratch[1],
                                2.2f, AetherPalette.withAlpha(segCol, segA));
                    }
                    px0 = ctx.ptScratch[0];
                    py0 = ctx.ptScratch[1];
                    prev = true;
                } else {
                    prev = false;
                }
            }
        }
    }

    void renderChinaHat(MinecraftClient mc, ModuleManager mm, long vg, AetherPalette palette, float tickDelta) {
        if (mc.player == null) return;
        boolean isFirstPerson = mc.options.getPerspective().isFirstPerson();
        if (isFirstPerson && !mm.chinaHat.firstPerson.isEnabled()) return;

        Vec3d lerped = mc.player.getLerpedPos(tickDelta);
        double px = lerped.x;
        double py = lerped.y;
        double pz = lerped.z;
        double eyeH = mc.player.getEyeHeight(mc.player.getPose());

        float radius = mm.chinaHat.radius.asFloat();
        float height = mm.chinaHat.height.asFloat();
        float offY = mm.chinaHat.offsetY.asFloat();
        float rSpeed = mm.chinaHat.rainbowSpeed.asFloat();
        int baseColor = mm.chinaHat.rainbow.isEnabled()
                ? AetherPalette.rainbow(ctx.globalTime * rSpeed)
                : mm.chinaHat.color.getValue();
        int tipColor = mm.chinaHat.colorTip.getValue();

        double bob = mm.chinaHat.bobbing.isEnabled()
                ? Math.sin(ctx.globalTime * 8.0) * mm.chinaHat.bobHeight.asFloat()
                : 0.0;
        double spinAngle = ctx.globalTime * mm.chinaHat.spinSpeed.asFloat() * 2.0;

        int segments = Math.max(12, Math.min(64, (int) mm.chinaHat.segments.asFloat()));
        String style = mm.chinaHat.style.getValue();
        int layersCount = mm.chinaHat.layers.isEnabled()
                ? Math.max(1, Math.min(4, mm.chinaHat.layerCount.getValue().intValue()))
                : 1;
        if ("Многоярусный".equals(style)) {
            layersCount = Math.max(3, layersCount);
        }

        for (int layer = 0; layer < layersCount; layer++) {
            float lRadius = layer > 0 ? radius * (1.0f - layer * 0.20f) : radius;
            float lHeight = layer > 0 ? height * (1.0f - layer * 0.14f) : height;
            double baseY = py + eyeH + 0.38 + offY + bob + (layer * 0.09);
            double tipY = baseY + lHeight;

            if ("Шляпа ведьмы".equals(style)) {
                lHeight *= 1.6f;
                tipY = baseY + lHeight;
            } else if ("Зонтик".equals(style)) {
                lRadius *= 1.22f;
                lHeight *= 0.65f;
                tipY = baseY + lHeight;
            }

            if ("Нимб / Ореол".equals(style)) {
                double haloY = baseY + 0.15;
                Arrays.fill(hatBaseVis, 0, segments + 1, false);
                for (int i = 0; i <= segments; i++) {
                    double angle = spinAngle + (2.0 * Math.PI * (i % segments)) / segments;
                    double bx = px + Math.cos(angle) * (radius * 0.65);
                    double bz = pz + Math.sin(angle) * (radius * 0.65);
                    if (ctx.wts.project(bx, haloY, bz, ctx.ptScratch)) {
                        hatBaseScrX[i] = ctx.ptScratch[0];
                        hatBaseScrY[i] = ctx.ptScratch[1];
                        hatBaseVis[i] = true;
                    }
                }
                for (int i = 0; i < segments; i++) {
                    if (hatBaseVis[i] && hatBaseVis[i + 1]) {
                        int c = AetherPalette.lerpArgb(baseColor, tipColor, (float) i / segments);
                        if (mm.chinaHat.glow.isEnabled()) {
                            Render2D.drawLine(vg, hatBaseScrX[i], hatBaseScrY[i],
                                    hatBaseScrX[i + 1], hatBaseScrY[i + 1], 5.0f, AetherPalette.withAlpha(c, 70));
                        }
                        Render2D.drawLine(vg, hatBaseScrX[i], hatBaseScrY[i],
                                hatBaseScrX[i + 1], hatBaseScrY[i + 1], 2.2f, AetherPalette.withAlpha(c, 240));
                    }
                }
                continue;
            }

            if (!ctx.wts.project(px, tipY, pz, ctx.ptScratch)) continue;
            float tipScrX = ctx.ptScratch[0];
            float tipScrY = ctx.ptScratch[1];

            Arrays.fill(hatBaseVis, 0, segments + 1, false);
            for (int i = 0; i <= segments; i++) {
                double angle = spinAngle + (2.0 * Math.PI * (i % segments)) / segments;
                double rSeg = "Зонтик".equals(style) ? lRadius * (i % 2 == 0 ? 1.0f : 0.90f) : lRadius;
                double bx = px + Math.cos(angle) * rSeg;
                double bz = pz + Math.sin(angle) * rSeg;
                if (ctx.wts.project(bx, baseY, bz, ctx.ptScratch2)) {
                    hatBaseScrX[i] = ctx.ptScratch2[0];
                    hatBaseScrY[i] = ctx.ptScratch2[1];
                    hatBaseDepth[i] = ctx.ptScratch2[2];
                    hatBaseVis[i] = true;
                }
            }

            // Painter's algorithm: depth-sort triangles back-to-front by view Z
            int drawCount = 0;
            for (int i = 0; i < segments; i++) {
                if (hatBaseVis[i] && hatBaseVis[i + 1]) {
                    hatOrderScratch[drawCount++] = i;
                }
            }
            for (int a = 1; a < drawCount; a++) {
                int key = hatOrderScratch[a];
                float keyZ = (hatBaseDepth[key] + hatBaseDepth[key + 1]) * 0.5f;
                int b = a - 1;
                while (b >= 0 && ((hatBaseDepth[hatOrderScratch[b]] + hatBaseDepth[hatOrderScratch[b] + 1]) * 0.5f) < keyZ) {
                    hatOrderScratch[b + 1] = hatOrderScratch[b];
                    b--;
                }
                hatOrderScratch[b + 1] = key;
            }

            int fillA = layer > 0 ? 0x62 : 0x52;
            for (int k = 0; k < drawCount; k++) {
                int i = hatOrderScratch[k];
                float frac = (float) i / segments;
                int segCol = AetherPalette.lerpArgb(baseColor, tipColor,
                        0.35f + 0.35f * (float) Math.sin(frac * Math.PI * 2.0));
                Render2D.drawFilledPoly3(vg, tipScrX, tipScrY, hatBaseScrX[i], hatBaseScrY[i],
                        hatBaseScrX[i + 1], hatBaseScrY[i + 1], AetherPalette.withAlpha(segCol, fillA), 0, 0f);
                if ("Зонтик".equals(style) && i % 4 == 0) {
                    Render2D.drawLine(vg, tipScrX, tipScrY, hatBaseScrX[i], hatBaseScrY[i],
                            1.1f, AetherPalette.withAlpha(tipColor, 185));
                }
            }

            int rimColor = AetherPalette.withAlpha(baseColor, 235);
            if (mm.chinaHat.glow.isEnabled()) {
                strokeHatRim(vg, segments, AetherPalette.withAlpha(tipColor, 80), 5.0f);
            }
            strokeHatRim(vg, segments, rimColor, layer > 0 ? 1.4f : 2.1f);
        }
    }

    private void strokeHatRim(long vg, int segments, int argb, float strokeWidth) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor col = NanoVgEngine.argbToNvg(argb, NVGColor.malloc(stack));
            NanoVG.nvgBeginPath(vg);
            boolean started = false;
            for (int i = 0; i <= segments; i++) {
                if (!hatBaseVis[i]) {
                    started = false;
                    continue;
                }
                if (!started) {
                    NanoVG.nvgMoveTo(vg, hatBaseScrX[i], hatBaseScrY[i]);
                    started = true;
                } else {
                    NanoVG.nvgLineTo(vg, hatBaseScrX[i], hatBaseScrY[i]);
                }
            }
            NanoVG.nvgStrokeWidth(vg, strokeWidth);
            NanoVG.nvgStrokeColor(vg, col);
            NanoVG.nvgStroke(vg);
        }
    }
}
