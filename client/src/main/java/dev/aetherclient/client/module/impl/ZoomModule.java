package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

/**
 * Smooth float-precision cinematic zoom powered by GameRenderer.getFov hook.
 * Never mutates mc.options.getFov() or options.txt, supports FOV down to 5 degrees,
 * scroll-wheel zoom adjustment, middle-click reset, and soft mouse damping.
 */
public final class ZoomModule extends Module {
    public final NumberSetting targetFov = addSetting(new NumberSetting("target_fov", "FOV приближения", 24.0, 5.0, 65.0, 1.0).withEn("Zoom FOV"));
    public final NumberSetting smoothness = addSetting(new NumberSetting("smoothness", "Плавность перехода", 14.0, 4.0, 30.0, 1.0).withEn("Smoothness"));
    public final ModeSetting zoomMode = addSetting(new ModeSetting("mode", "Режим активации", "Удержание", "Удержание", "Переключатель").withEn("Activation Mode"));
    public final BooleanSetting smoothScrollZoom = addSetting(new BooleanSetting("scroll_zoom", "Регулировка колесиком", true).withEn("Mouse Wheel Zoom"));
    public final NumberSetting scrollSpeed = addSetting(new NumberSetting("scroll_spd", "Скорость колесика", 4.0, 1.0, 10.0, 0.5).withEn("Scroll Speed"));
    public final BooleanSetting mouseSensitivityReduction = addSetting(new BooleanSetting("sens_reduct", "Снижение чувств. мыши", true).withEn("Reduce Mouse Sensitivity"));
    public final NumberSetting sensitivityRatio = addSetting(
            new NumberSetting("sens_ratio", "Множитель чувств.", 0.45, 0.1, 1.0, 0.05)
                    .<NumberSetting>withEn("Sensitivity Multiplier").visibleIf(mouseSensitivityReduction::isEnabled)
    );
    public final BooleanSetting vignette = addSetting(new BooleanSetting("vignette", "Кино-виньетка при зуме", true).withEn("Cinematic Vignette"));

    private float zoomBlend = 0f;
    private double dynamicTargetFov = -1.0;

    public ZoomModule() {
        super("zoom", "Приближение", "Плавный кинематографический зум камеры с регулировкой колесиком и кино-виньеткой", Category.WORLD, GLFW.GLFW_KEY_C);
        setEn("Zoom", "Smooth cinematic camera zoom with mouse wheel adjustments and vignette");
    }

    public float getZoomBlend() {
        return zoomBlend;
    }

    public void updateFrame(float dt) {
        float target = isEnabled() ? 1f : 0f;
        float speed = Math.max(4f, smoothness.asFloat());
        float factor = 1f - (float) Math.exp(-Math.max(0.001f, dt) * speed);
        zoomBlend += (target - zoomBlend) * factor;
        if (!isEnabled() && zoomBlend < 0.002f) {
            zoomBlend = 0f;
        }
    }

    public float modifyFov(float originalFov) {
        if (zoomBlend <= 0.001f) {
            return originalFov;
        }
        float goal = (float) (dynamicTargetFov > 1.0 ? dynamicTargetFov : targetFov.getValue());
        float clampedGoal = Math.max(5.0f, Math.min(originalFov, goal));
        return originalFov + (clampedGoal - originalFov) * zoomBlend;
    }

    public float getEffectiveFov(MinecraftClient mc) {
        float base = (mc != null && mc.options != null) ? mc.options.getFov().getValue().floatValue() : 70f;
        return modifyFov(base);
    }

    public double getLookSensitivityMultiplier() {
        if (zoomBlend <= 0.01f || !mouseSensitivityReduction.isEnabled()) {
            return 1.0;
        }
        double targetMult = Math.max(0.08, Math.min(1.0, sensitivityRatio.getValue()));
        return 1.0 + (targetMult - 1.0) * zoomBlend;
    }

    public boolean onMouseScroll(double vertical) {
        if (!isEnabled() || !smoothScrollZoom.isEnabled()) return false;
        double current = dynamicTargetFov > 1.0 ? dynamicTargetFov : targetFov.getValue();
        double updated = Math.max(5.0, Math.min(75.0, current - vertical * scrollSpeed.getValue()));
        dynamicTargetFov = updated;
        return true;
    }

    public void resetScrollZoom() {
        dynamicTargetFov = targetFov.getValue();
    }

    @Override
    protected void onEnable() {
        dynamicTargetFov = targetFov.getValue();
    }

    @Override
    protected void onDisable() {
        dynamicTargetFov = -1.0;
    }
}
