package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.Camera;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;

/**
 * True 360-degree detached camera orbit powered by Entity.changeLookDirection and Camera.update hooks.
 * Never alters actual player aim or server movement vector.
 */
public final class FreeLookModule extends Module {
    public final ModeSetting mode = addSetting(
            new ModeSetting("mode", "Режим", "Удержание", "Удержание", "Переключатель")
                    .withEnOptions("Hold", "Toggle")
                    .<ModeSetting>withEn("Mode")
                    .<ModeSetting>withGroup("Управление", "Controls")
    );
    public final BooleanSetting thirdPerson = addSetting(
            new BooleanSetting("third_person", "Вид от третьего лица", true)
                    .<BooleanSetting>withEn("Switch to 3rd Person")
                    .<BooleanSetting>withGroup("Камера", "Camera")
    );
    public final BooleanSetting smoothInertia = addSetting(
            new BooleanSetting("inertia", "Кинематографичная плавность", true)
                    .<BooleanSetting>withEn("Cinematic Smoothness")
                    .<BooleanSetting>withGroup("Камера", "Camera")
    );
    public final NumberSetting sensitivity = addSetting(
            new NumberSetting("sensitivity", "Чувствительность", 1.0, 0.2, 3.0, 0.1)
                    .<NumberSetting>withEn("Sensitivity")
                    .<NumberSetting>withGroup("Управление", "Controls")
    );
    public final BooleanSetting reverseView = addSetting(
            new BooleanSetting("reverse", "Разворот на 180°", false)
                    .<BooleanSetting>withEn("Look Backwards")
                    .<BooleanSetting>withGroup("Камера", "Camera")
    );

    private float targetYaw = 0f;
    private float targetPitch = 0f;
    private float cameraYaw = 0f;
    private float cameraPitch = 0f;
    private int originalPerspective = 0;
    private boolean active = false;

    private static Method setRotationMethod;
    private static Method moveByMethod;
    private static Method clipToSpaceMethod;

    static {
        try {
            setRotationMethod = findCameraMethod("method_19325", "setRotation", float.class, float.class);
            moveByMethod = findCameraMethod("method_19324", "moveBy", float.class, float.class, float.class);
            clipToSpaceMethod = findCameraMethod("method_19318", "clipToSpace", float.class);
        } catch (Throwable ignored) {
        }
    }

    private static Method findCameraMethod(String inter, String named, Class<?>... params) {
        for (String n : new String[]{inter, named}) {
            try {
                Method m = Camera.class.getDeclaredMethod(n, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    public FreeLookModule() {
        super("free_look", "Свободный обзор", "360° обзор камерой без изменения траектории движения и прицела", Category.WORLD, GLFW.GLFW_KEY_LEFT_ALT);
        setEn("Free Look", "360 degree camera orbit without altering movement direction or server aim");
    }

    public boolean isFreeLooking() {
        return isEnabled() && active;
    }

    public float getCameraYaw() {
        return cameraYaw;
    }

    public float getCameraPitch() {
        return cameraPitch;
    }

    public void updateCameraRotation(double deltaX, double deltaY) {
        float sens = sensitivity.asFloat();
        this.targetYaw += (float) (deltaX * sens * 0.15);
        this.targetPitch = Math.max(-89.5f, Math.min(89.5f, this.targetPitch + (float) (deltaY * sens * 0.15)));
        if (!smoothInertia.isEnabled()) {
            this.cameraYaw = this.targetYaw;
            this.cameraPitch = this.targetPitch;
        }
    }

    public void updateFrame(float dt) {
        if (!isFreeLooking()) return;
        if (smoothInertia.isEnabled()) {
            float f = 1f - (float) Math.exp(-Math.max(0.001f, dt) * 22f);
            cameraYaw += (targetYaw - cameraYaw) * f;
            cameraPitch += (targetPitch - cameraPitch) * f;
        } else {
            cameraYaw = targetYaw;
            cameraPitch = targetPitch;
        }
    }

    public void applyToCamera(Camera camera, boolean thirdPersonActive) {
        if (!isFreeLooking() || camera == null || setRotationMethod == null) return;
        try {
            if (thirdPersonActive && moveByMethod != null && clipToSpaceMethod != null) {
                float dist = ((Number) clipToSpaceMethod.invoke(camera, 4.0f)).floatValue();
                moveByMethod.invoke(camera, dist, 0.0f, 0.0f);
                setRotationMethod.invoke(camera, cameraYaw, cameraPitch);
                float newDist = ((Number) clipToSpaceMethod.invoke(camera, 4.0f)).floatValue();
                moveByMethod.invoke(camera, -newDist, 0.0f, 0.0f);
            } else {
                setRotationMethod.invoke(camera, cameraYaw, cameraPitch);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void applyCameraShake(Camera camera, float shakeYaw, float shakePitch) {
        if (camera == null || setRotationMethod == null) return;
        if (Math.abs(shakeYaw) < 1e-4f && Math.abs(shakePitch) < 1e-4f) return;
        try {
            float yaw = camera.getYaw() + shakeYaw;
            float pitch = Math.max(-89.5f, Math.min(89.5f, camera.getPitch() + shakePitch));
            setRotationMethod.invoke(camera, yaw, pitch);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.player != null) {
            targetYaw = mc.player.getYaw() + (reverseView.isEnabled() ? 180f : 0f);
            targetPitch = mc.player.getPitch();
            cameraYaw = targetYaw;
            cameraPitch = targetPitch;
            if (mc.options != null && thirdPerson.isEnabled()) {
                originalPerspective = mc.options.getPerspective().ordinal();
                mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            }
        }
        active = true;
    }

    @Override
    protected void onDisable() {
        active = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.options != null && thirdPerson.isEnabled()) {
            Perspective[] values = Perspective.values();
            if (originalPerspective >= 0 && originalPerspective < values.length) {
                mc.options.setPerspective(values[originalPerspective]);
            }
        }
    }
}
