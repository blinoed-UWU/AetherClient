package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.Camera;

import java.lang.reflect.Method;

/**
 * Legitimate camera ergonomics: 2-state F5 toggle (skipping front view),
 * smooth non-clipping F5 distance easing, subtle strafe roll-banking, and view-bobbing control.
 */
public final class CameraTweaksModule extends Module {
    public final BooleanSetting skipFrontF5 = addSetting(
            new BooleanSetting("skip_front_f5", "Пропускать вид спереди (F5)", true)
                    .<BooleanSetting>withEn("Skip Front F5")
                    .<BooleanSetting>withGroup("Вид от 3-го лица", "Third-Person Camera")
                    .<BooleanSetting>withDesc("Переключает F5 сразу между 1-м и 3-м лицом со спины", "Cycles F5 directly between 1st-person and 3rd-person back")
    );
    public final BooleanSetting smoothF5 = addSetting(
            new BooleanSetting("smooth_f5", "Плавная дистанция F5", true)
                    .<BooleanSetting>withEn("Smooth F5 Distance")
                    .<BooleanSetting>withGroup("Вид от 3-го лица", "Third-Person Camera")
                    .<BooleanSetting>withDesc("Плавно отдаляет камеру при переключении в 3-е лицо без прохождения сквозь стены", "Smoothly eases third-person camera distance without wall-clipping")
    );
    public final NumberSetting f5Speed = addSetting(
            new NumberSetting("f5_speed", "Скорость плавного F5", 10.0, 3.0, 24.0, 0.5)
                    .<NumberSetting>withEn("F5 Ease Speed")
                    .<NumberSetting>withGroup("Вид от 3-го лица", "Third-Person Camera")
                    .visibleIf(smoothF5::isEnabled)
    );
    public final BooleanSetting strafeTilt = addSetting(
            new BooleanSetting("strafe_tilt", "Наклон камеры при стрейфе", true)
                    .<BooleanSetting>withEn("Strafe Roll Banking")
                    .<BooleanSetting>withGroup("Кинематография", "Cinematic Motion")
                    .<BooleanSetting>withDesc("Мягкий крен камеры при движении влево и вправо", "Subtle cinematic roll banking when strafing left or right")
    );
    public final NumberSetting tiltAngle = addSetting(
            new NumberSetting("tilt_angle", "Угол наклона (°)", 2.2, 0.5, 6.0, 0.1)
                    .<NumberSetting>withEn("Tilt Angle (°)")
                    .<NumberSetting>withGroup("Кинематография", "Cinematic Motion")
                    .visibleIf(strafeTilt::isEnabled)
    );
    public final NumberSetting tiltSmooth = addSetting(
            new NumberSetting("tilt_smooth", "Плавность наклона", 12.0, 3.0, 25.0, 0.5)
                    .<NumberSetting>withEn("Tilt Smoothness")
                    .<NumberSetting>withGroup("Кинематография", "Cinematic Motion")
                    .visibleIf(strafeTilt::isEnabled)
    );
    public final NumberSetting bobScale = addSetting(
            new NumberSetting("bob_scale", "Покачивание камеры (%)", 100.0, 0.0, 150.0, 5.0)
                    .<NumberSetting>withEn("View Bobbing (%)")
                    .<NumberSetting>withGroup("Кинематография", "Cinematic Motion")
                    .<NumberSetting>withDesc("0% отключает покачивание при ходьбе без изменения файла options.txt", "0% disables view bobbing temporarily without mutating options.txt")
    );

    private Perspective lastPerspective = Perspective.FIRST_PERSON;
    private float f5DistanceBlend = 0f;
    private float currentStrafeRoll = 0f;
    private Boolean savedBobView = null;

    private static Method moveByMethod;
    private static Method clipToSpaceMethod;

    static {
        try {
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

    public CameraTweaksModule() {
        super("camera_tweaks", "Улучшение камеры", "2-ступенчатый F5 без вида спереди, плавное отдаление и мягкий крен при стрейфе", Category.WORLD);
        setEn("Camera Tweaks", "2-state F5 toggle, smooth third-person distance easing, and subtle strafe roll-banking");
    }

    public void updateFrame(MinecraftClient mc, float dt) {
        if (!isEnabled() || mc == null || mc.options == null) {
            currentStrafeRoll = 0f;
            f5DistanceBlend = 1f;
            return;
        }
        float clampedDt = Math.max(0.001f, Math.min(0.1f, dt));

        // Smooth third-person distance blend
        boolean thirdPerson = !mc.options.getPerspective().isFirstPerson();
        if (thirdPerson && smoothF5.isEnabled()) {
            float factor = 1f - (float) Math.exp(-clampedDt * Math.max(3f, f5Speed.asFloat()));
            f5DistanceBlend += (1f - f5DistanceBlend) * factor;
            if (f5DistanceBlend > 0.998f) f5DistanceBlend = 1f;
        } else if (!thirdPerson) {
            f5DistanceBlend = 0f;
        } else {
            f5DistanceBlend = 1f;
        }

        // Smooth strafe banking roll
        float targetRoll = 0f;
        if (strafeTilt.isEnabled() && mc.player != null && mc.currentScreen == null) {
            boolean left = mc.options.leftKey.isPressed();
            boolean right = mc.options.rightKey.isPressed();
            if (left && !right) {
                targetRoll = -tiltAngle.asFloat();
            } else if (right && !left) {
                targetRoll = tiltAngle.asFloat();
            }
        }
        float rollFactor = 1f - (float) Math.exp(-clampedDt * Math.max(3f, tiltSmooth.asFloat()));
        currentStrafeRoll += (targetRoll - currentStrafeRoll) * rollFactor;
        if (Math.abs(currentStrafeRoll) < 0.005f && targetRoll == 0f) {
            currentStrafeRoll = 0f;
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.options == null) return;

        Perspective cur = mc.options.getPerspective();
        if (skipFrontF5.isEnabled() && cur == Perspective.THIRD_PERSON_FRONT) {
            Perspective next = lastPerspective == Perspective.THIRD_PERSON_BACK
                    ? Perspective.FIRST_PERSON
                    : Perspective.THIRD_PERSON_BACK;
            mc.options.setPerspective(next);
            cur = next;
        }
        lastPerspective = cur;

        boolean wantDisableBob = bobScale.asFloat() <= 1.0f;
        if (wantDisableBob) {
            if (savedBobView == null) {
                savedBobView = mc.options.getBobView().getValue();
            }
            if (Boolean.TRUE.equals(mc.options.getBobView().getValue())) {
                mc.options.getBobView().setValue(false);
            }
        } else if (savedBobView != null) {
            mc.options.getBobView().setValue(savedBobView);
            savedBobView = null;
        }
    }

    public void applyToCamera(Camera camera, boolean thirdPersonActive) {
        if (!isEnabled() || !smoothF5.isEnabled() || !thirdPersonActive || camera == null) return;
        if (f5DistanceBlend >= 0.995f || moveByMethod == null || clipToSpaceMethod == null) return;
        try {
            float vanillaDist = ((Number) clipToSpaceMethod.invoke(camera, 4.0f)).floatValue();
            float pullForward = vanillaDist * (1f - Math.max(0.05f, f5DistanceBlend));
            if (pullForward > 0.01f) {
                moveByMethod.invoke(camera, pullForward, 0.0f, 0.0f);
            }
        } catch (Throwable ignored) {
        }
    }

    public float getStrafeRollDegrees() {
        return (isEnabled() && strafeTilt.isEnabled()) ? currentStrafeRoll : 0f;
    }

    @Override
    protected void onDisable() {
        currentStrafeRoll = 0f;
        f5DistanceBlend = 1f;
        if (savedBobView != null) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.options != null) {
                mc.options.getBobView().setValue(savedBobView);
            }
            savedBobView = null;
        }
    }
}
