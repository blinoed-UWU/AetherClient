package dev.aetherclient.client.render;

import dev.aetherclient.bridge.AetherBridge;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * High-precision 3D-to-2D projection helper using Minecraft's live Camera, effective FOV,
 * view-bobbing alignment, and exact view-space near-plane clipping (z = -0.05f) so close-range
 * ESP boxes, waypoint beams, target rings, and 3D lines never warp, invert, or disappear.
 */
public final class WorldToScreen {
    private static final float NEAR_Z = -0.05f;
    private static final int[][] BOX_EDGES = {
            {0, 1}, {2, 3}, {4, 5}, {6, 7},
            {0, 2}, {1, 3}, {4, 6}, {5, 7},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private final Matrix4f projMat = new Matrix4f();
    private final Matrix4f viewProj = new Matrix4f();
    private final Matrix4f view = new Matrix4f();
    private final Quaternionf invRot = new Quaternionf();
    private final Vector4f clip = new Vector4f();
    private final Vector3f tmpV1 = new Vector3f();
    private final Vector3f tmpV2 = new Vector3f();
    private final float[] cornerX = new float[8];
    private final float[] cornerY = new float[8];
    private final float[] cornerZ = new float[8];
    private final float[] boxSegScratch = new float[4];
    private final MatrixStack bobStack = new MatrixStack();
    private Vec3d camPos = Vec3d.ZERO;
    private float screenW;
    private float screenH;
    private boolean valid;

    private static java.lang.invoke.MethodHandle getFovMh;
    static {
        try {
            for (java.lang.reflect.Method m : net.minecraft.client.render.GameRenderer.class.getDeclaredMethods()) {
                if (m.getReturnType() == float.class) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 3 && p[0] == Camera.class && p[1] == float.class && p[2] == boolean.class) {
                        m.setAccessible(true);
                        getFovMh = java.lang.invoke.MethodHandles.lookup().unreflect(m);
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    public void prepare(MinecraftClient mc, float screenW, float screenH, float fovOverride) {
        prepare(mc, screenW, screenH, fovOverride, 1f);
    }

    public void prepare(MinecraftClient mc, float screenW, float screenH, float fovOverride, float tickDelta) {
        this.screenW = screenW;
        this.screenH = screenH;
        this.valid = false;
        if (mc == null || mc.gameRenderer == null || mc.world == null || screenW <= 0f || screenH <= 0f) return;
        Camera cam = mc.gameRenderer.getCamera();
        if (cam == null) return;

        this.camPos = cam.getCameraPos();
        Quaternionf rot = cam.getRotation();
        if (rot == null) return;

        float fov;
        if (fovOverride > 1f) {
            fov = fovOverride;
        } else {
            float hookedFov = AetherBridge.getLastEffectiveFov();
            if (hookedFov > 1f) {
                fov = hookedFov;
            } else {
                float resolved = -1f;
                if (getFovMh != null) {
                    try {
                        resolved = (float) getFovMh.invokeExact(mc.gameRenderer, cam, tickDelta, true);
                    } catch (Throwable ignored) {}
                }
                if (resolved > 1f) {
                    fov = resolved;
                } else {
                    float base = mc.options != null ? mc.options.getFov().getValue().floatValue() : 70f;
                    if (mc.player instanceof net.minecraft.client.network.AbstractClientPlayerEntity p && mc.options != null) {
                        boolean fp = mc.options.getPerspective().isFirstPerson();
                        float scale = mc.options.getFovEffectScale().getValue().floatValue();
                        base *= p.getFovMultiplier(fp, scale);
                    }
                    fov = base;
                }
            }
        }

        projMat.set(mc.gameRenderer.getBasicProjectionMatrix(fov));
        applyViewBobbingToProj(mc, tickDelta);
        invRot.set(rot).conjugate();
        view.identity().rotate(invRot);
        viewProj.set(projMat).mul(view);
        this.valid = true;
    }

    /**
     * Replicates Minecraft's GameRenderer.bobView transform onto projMat so 2D/3D ESP
     * stays locked to entities when View Bobbing is enabled.
     */
    private void applyViewBobbingToProj(MinecraftClient mc, float tickDelta) {
        if (mc.options == null || !mc.options.getBobView().getValue()) return;
        if (!(mc.getCameraEntity() instanceof AbstractClientPlayerEntity player)) return;
        try {
            var state = player.getState();
            if (state == null) return;
            float moved = state.getReverseLerpedDistanceMoved(tickDelta);
            float stride = state.lerpMovement(tickDelta);
            if (Math.abs(stride) < 1e-5f) return;

            bobStack.push();
            bobStack.loadIdentity();
            bobStack.translate(MathHelper.sin(moved * (float) Math.PI) * stride * 0.5f,
                    -Math.abs(MathHelper.cos(moved * (float) Math.PI) * stride), 0.0f);
            bobStack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.sin(moved * (float) Math.PI) * stride * 3.0f));
            bobStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(
                    Math.abs(MathHelper.cos(moved * (float) Math.PI - 0.2f) * stride) * 5.0f));
            projMat.mul(bobStack.peek().getPositionMatrix());
            bobStack.pop();
        } catch (Throwable ignored) {}
    }

    /**
     * Package-private test helper for setting an explicit camera/projection matrix without MinecraftClient.
     */
    public void prepareDirectForTest(Vec3d camPos, Quaternionf camRot, Matrix4f proj, float screenW, float screenH) {
        this.camPos = camPos;
        this.screenW = screenW;
        this.screenH = screenH;
        this.projMat.set(proj);
        this.invRot.set(camRot).conjugate();
        this.view.identity().rotate(invRot);
        this.viewProj.set(projMat).mul(view);
        this.valid = true;
    }

    public boolean isValid() {
        return valid;
    }

    public Vec3d getCamPos() {
        return camPos;
    }

    public float getScreenWidth() {
        return screenW;
    }

    public float getScreenHeight() {
        return screenH;
    }

    /**
     * Projects a 3D world point to 2D NanoVG coordinates.
     *
     * @param out float[3] = {screenX, screenY, clipW}
     * @return true if in front of the camera
     */
    public boolean project(double wx, double wy, double wz, float[] out) {
        if (!valid) return false;
        clip.set((float) (wx - camPos.x), (float) (wy - camPos.y), (float) (wz - camPos.z), 1.0f);
        clip.mul(viewProj);
        if (clip.w <= 0.001f) return false;
        float invW = 1.0f / clip.w;
        float ndcX = clip.x * invW;
        float ndcY = clip.y * invW;
        out[0] = (ndcX * 0.5f + 0.5f) * screenW;
        out[1] = (0.5f - ndcY * 0.5f) * screenH;
        out[2] = clip.w;
        return Float.isFinite(out[0]) && Float.isFinite(out[1]);
    }

    /**
     * Projects a view-space point directly using projMat.
     */
    private boolean projectViewSpace(float vx, float vy, float vz, float[] out, int offset) {
        clip.set(vx, vy, vz, 1.0f);
        clip.mul(projMat);
        if (clip.w <= 0.0005f) return false;
        float invW = 1.0f / clip.w;
        float sx = (clip.x * invW * 0.5f + 0.5f) * screenW;
        float sy = (0.5f - clip.y * invW * 0.5f) * screenH;
        if (!Float.isFinite(sx) || !Float.isFinite(sy)) return false;
        out[offset] = sx;
        out[offset + 1] = sy;
        return true;
    }

    /**
     * Clips a 3D world segment against the camera near plane (z_view = -0.05) and projects both endpoints.
     *
     * @param out4 float[4] = {x1, y1, x2, y2}
     * @return true if at least part of the segment lies in front of the camera
     */
    public boolean projectClippedSegment(
            double x1, double y1, double z1,
            double x2, double y2, double z2,
            float[] out4
    ) {
        if (!valid) return false;
        tmpV1.set((float) (x1 - camPos.x), (float) (y1 - camPos.y), (float) (z1 - camPos.z)).rotate(invRot);
        tmpV2.set((float) (x2 - camPos.x), (float) (y2 - camPos.y), (float) (z2 - camPos.z)).rotate(invRot);
        return projectClippedViewSegment(tmpV1.x, tmpV1.y, tmpV1.z, tmpV2.x, tmpV2.y, tmpV2.z, out4);
    }

    private boolean projectClippedViewSegment(
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float[] out4
    ) {
        boolean in1 = z1 <= NEAR_Z;
        boolean in2 = z2 <= NEAR_Z;
        if (!in1 && !in2) return false;

        if (!in1) {
            float denom = z2 - z1;
            if (Math.abs(denom) < 1e-6f) return false;
            float t = (NEAR_Z - z1) / denom;
            x1 = x1 + (x2 - x1) * t;
            y1 = y1 + (y2 - y1) * t;
            z1 = NEAR_Z;
        } else if (!in2) {
            float denom = z1 - z2;
            if (Math.abs(denom) < 1e-6f) return false;
            float t = (NEAR_Z - z2) / denom;
            x2 = x2 + (x1 - x2) * t;
            y2 = y2 + (y1 - y2) * t;
            z2 = NEAR_Z;
        }

        return projectViewSpace(x1, y1, z1, out4, 0) && projectViewSpace(x2, y2, z2, out4, 2);
    }

    /**
     * Projects an entity's 3D bounding box into a 2D screen-space rectangle {minX, minY, maxX, maxY}
     * using near-plane clipping across all 12 AABB edges so close-range entities never warp or drop.
     */
    public boolean projectBox(Box box, float[] outRect, float[] scratch) {
        if (!valid || box == null) return false;
        int anyInFront = 0;
        for (int i = 0; i < 8; i++) {
            double cx = (i & 1) == 0 ? box.minX : box.maxX;
            double cy = (i & 2) == 0 ? box.minY : box.maxY;
            double cz = (i & 4) == 0 ? box.minZ : box.maxZ;
            tmpV1.set((float) (cx - camPos.x), (float) (cy - camPos.y), (float) (cz - camPos.z)).rotate(invRot);
            cornerX[i] = tmpV1.x;
            cornerY[i] = tmpV1.y;
            cornerZ[i] = tmpV1.z;
            if (tmpV1.z <= NEAR_Z) {
                anyInFront++;
            }
        }
        if (anyInFront == 0) return false;

        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        boolean projectedAny = false;

        if (anyInFront == 8) {
            for (int i = 0; i < 8; i++) {
                if (projectViewSpace(cornerX[i], cornerY[i], cornerZ[i], scratch, 0)) {
                    projectedAny = true;
                    float sx = scratch[0];
                    float sy = scratch[1];
                    if (sx < minX) minX = sx;
                    if (sy < minY) minY = sy;
                    if (sx > maxX) maxX = sx;
                    if (sy > maxY) maxY = sy;
                }
            }
        } else {
            float[] seg = (scratch != null && scratch.length >= 4) ? scratch : boxSegScratch;
            for (int[] edge : BOX_EDGES) {
                int a = edge[0];
                int b = edge[1];
                if (projectClippedViewSegment(
                        cornerX[a], cornerY[a], cornerZ[a],
                        cornerX[b], cornerY[b], cornerZ[b],
                        seg
                )) {
                    projectedAny = true;
                    if (seg[0] < minX) minX = seg[0];
                    if (seg[1] < minY) minY = seg[1];
                    if (seg[0] > maxX) maxX = seg[0];
                    if (seg[1] > maxY) maxY = seg[1];
                    if (seg[2] < minX) minX = seg[2];
                    if (seg[3] < minY) minY = seg[3];
                    if (seg[2] > maxX) maxX = seg[2];
                    if (seg[3] > maxY) maxY = seg[3];
                }
            }
        }
        if (!projectedAny) return false;

        float marginX = screenW * 0.10f;
        float marginY = screenH * 0.10f;
        if (maxX < -marginX || minX > screenW + marginX || maxY < -marginY || minY > screenH + marginY) return false;

        // Clamp extreme near-plane clipped bounds smoothly instead of discarding close targets
        minX = Math.max(-screenW * 0.5f, minX);
        minY = Math.max(-screenH * 0.5f, minY);
        maxX = Math.min(screenW * 1.5f, maxX);
        maxY = Math.min(screenH * 1.5f, maxY);

        float bw = maxX - minX;
        float bh = maxY - minY;
        if (bw < 3f) {
            float midX = (minX + maxX) * 0.5f;
            minX = midX - 2f;
            maxX = midX + 2f;
        }
        if (bh < 6f) {
            float midY = (minY + maxY) * 0.5f;
            minY = midY - 4f;
            maxY = midY + 4f;
        }

        outRect[0] = minX;
        outRect[1] = minY;
        outRect[2] = maxX;
        outRect[3] = maxY;
        return true;
    }

    /**
     * Transforms a 3D world point into camera view space (+X right, +Y up, -Z forward, +Z behind).
     */
    public void projectDirection(double wx, double wy, double wz, Vector3f outView) {
        outView.set((float) (wx - camPos.x), (float) (wy - camPos.y), (float) (wz - camPos.z));
        outView.rotate(invRot);
    }

    /**
     * Projects a 3D world point to 2D screen coordinates, cleanly clamping off-screen and behind-camera
     * targets onto the inner screen rectangle {@code [margin, screenW - margin] x [margin, screenH - margin]}
     * with zero heap allocations and zero discontinuity across the camera plane.
     *
     * @param out4 float[4] = {screenX, screenY, angleRad, onScreenFlag (1.0f if on-screen, 0.0f if edge-clamped)}
     * @return true if camera/viewport state is valid and {@code out4} was populated
     */
    public boolean projectClampedToEdge(double wx, double wy, double wz, float margin, float[] out4) {
        return projectClampedToEdge(wx, wy, wz, margin, margin, out4);
    }

    /**
     * Projects a 3D world point to 2D screen coordinates with independent horizontal/vertical edge margins.
     *
     * @param out4 float[4] = {screenX, screenY, angleRad, onScreenFlag (1.0f if on-screen, 0.0f if edge-clamped)}
     * @return true if camera/viewport state is valid and {@code out4} was populated
     */
    public boolean projectClampedToEdge(
            double wx, double wy, double wz,
            float marginX, float marginY,
            float[] out4
    ) {
        if (!valid || out4 == null || out4.length < 4 || screenW <= 2f || screenH <= 2f) {
            return false;
        }
        float cx = screenW * 0.5f;
        float cy = screenH * 0.5f;
        float mX = Math.max(0f, Math.min(cx - 1f, marginX));
        float mY = Math.max(0f, Math.min(cy - 1f, marginY));
        float halfW = Math.max(1f, cx - mX);
        float halfH = Math.max(1f, cy - mY);

        tmpV1.set((float) (wx - camPos.x), (float) (wy - camPos.y), (float) (wz - camPos.z)).rotate(invRot);
        float vx = tmpV1.x;
        float vy = tmpV1.y;
        float vz = tmpV1.z;

        float dx;
        float dy;
        if (vz < -0.001f) {
            clip.set(vx, vy, vz, 1.0f);
            clip.mul(projMat);
            if (clip.w > 0.0005f) {
                float invW = 1.0f / clip.w;
                float sx = (clip.x * invW * 0.5f + 0.5f) * screenW;
                float sy = (0.5f - clip.y * invW * 0.5f) * screenH;
                if (Float.isFinite(sx) && Float.isFinite(sy)) {
                    if (sx >= mX && sx <= screenW - mX && sy >= mY && sy <= screenH - mY) {
                        out4[0] = sx;
                        out4[1] = sy;
                        float dcx = sx - cx;
                        float dcy = sy - cy;
                        out4[2] = (dcx * dcx + dcy * dcy) > 1e-6f ? (float) Math.atan2(dcy, dcx) : 0f;
                        out4[3] = 1.0f;
                        return true;
                    }
                    dx = sx - cx;
                    dy = sy - cy;
                } else {
                    dx = vx * projMat.m00() * cx;
                    dy = -vy * projMat.m11() * cy;
                }
            } else {
                dx = vx * projMat.m00() * cx;
                dy = -vy * projMat.m11() * cy;
            }
        } else {
            // Target is on or behind the camera plane: project ray using matching FOV/aspect scale
            // so edge indicators glide smoothly with zero jump as targets cross z_view = 0.
            dx = vx * projMat.m00() * cx;
            dy = -vy * projMat.m11() * cy;
        }

        if (!Float.isFinite(dx) || !Float.isFinite(dy) || (dx * dx + dy * dy) < 1e-6f) {
            // Directly behind camera: anchor cleanly to bottom center pointing down
            dx = 0f;
            dy = 1f;
        }

        float scaleX = Math.abs(dx) > 1e-6f ? halfW / Math.abs(dx) : Float.MAX_VALUE;
        float scaleY = Math.abs(dy) > 1e-6f ? halfH / Math.abs(dy) : Float.MAX_VALUE;
        float t = Math.min(scaleX, scaleY);
        float ex = Math.max(mX, Math.min(screenW - mX, cx + dx * t));
        float ey = Math.max(mY, Math.min(screenH - mY, cy + dy * t));

        out4[0] = ex;
        out4[1] = ey;
        out4[2] = (float) Math.atan2(ey - cy, ex - cx);
        out4[3] = 0.0f;
        return true;
    }

    /**
     * Computes the horizontal 360-degree screen bearing angle in radians for off-screen arrows:
     * forward (-Z) -> -PI/2 (top), right (+X) -> 0, behind (+Z) -> +PI/2 (bottom), left (-X) -> +-PI.
     */
    public static float computeHorizontalBearing(Vector3f viewDir) {
        return (float) Math.atan2(viewDir.z, viewDir.x);
    }
}
