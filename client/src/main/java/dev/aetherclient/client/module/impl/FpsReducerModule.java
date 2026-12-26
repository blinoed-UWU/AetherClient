package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.i18n.I18n;
import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticlesMode;

/**
 * Automatically throttles frame rate (and optionally particles) while Minecraft is unfocused
 * or minimized to reduce GPU load, heat, and power draw without touching options.txt.
 */
public final class FpsReducerModule extends Module {
    public final NumberSetting unfocusedFps = addSetting(
            new NumberSetting("unfocused_fps", "FPS в фоне", 30.0, 10.0, 60.0, 5.0)
                    .<NumberSetting>withEn("Unfocused FPS")
                    .<NumberSetting>withGroup("Ограничение", "Throttling")
                    .<NumberSetting>withDesc("Ограничение кадров, когда окно игры не в фокусе", "Frame rate cap while the Minecraft window is unfocused")
    );
    public final NumberSetting minimizedFps = addSetting(
            new NumberSetting("minimized_fps", "FPS при сворачивании", 15.0, 5.0, 30.0, 5.0)
                    .<NumberSetting>withEn("Minimized FPS")
                    .<NumberSetting>withGroup("Ограничение", "Throttling")
                    .<NumberSetting>withDesc("Ограничение кадров при свёрнутом окне", "Frame rate cap while the Minecraft window is minimized")
    );
    public final BooleanSetting pauseParticlesUnfocused = addSetting(
            new BooleanSetting("pause_particles_unfocused", "Минимум частиц в фоне", true)
                    .<BooleanSetting>withEn("Minimal Particles Unfocused")
                    .<BooleanSetting>withGroup("Энергосбережение", "Power Saving")
    );
    public final BooleanSetting showEcoBadge = addSetting(
            new BooleanSetting("show_eco_badge", "Показывать Eco-индикатор", true)
                    .<BooleanSetting>withEn("Show Eco Badge")
                    .<BooleanSetting>withGroup("Энергосбережение", "Power Saving")
    );

    private boolean ecoActive = false;
    private int currentEcoFps = -1;
    private ParticlesMode savedParticlesMode = null;

    public FpsReducerModule() {
        super("fps_reducer", "Экономия FPS (Eco)", "Снижает FPS и нагрузку на GPU, когда окно игры свёрнуто или не в фокусе", Category.CLIENT);
        setEn("FPS Reducer", "Automatically throttles FPS while unfocused or minimized to save GPU and battery");
    }

    public boolean isEcoActive() {
        return isEnabled() && ecoActive;
    }

    public int getCurrentEcoFps() {
        return currentEcoFps;
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.options == null || mc.getInactivityFpsLimiter() == null) return;
        boolean minimized = mc.getWindow() != null && mc.getWindow().isMinimized();
        boolean unfocused = !mc.isWindowFocused();

        if (minimized || unfocused) {
            int userCap = mc.options.getMaxFps().getValue();
            int desired = (int) Math.round(minimized ? minimizedFps.getValue() : unfocusedFps.getValue());
            int clamped = userCap > 0 ? Math.min(userCap, desired) : desired;
            if (!ecoActive || clamped != currentEcoFps) {
                mc.getInactivityFpsLimiter().setMaxFps(clamped);
                currentEcoFps = clamped;
                ecoActive = true;
            }
            if (pauseParticlesUnfocused.isEnabled()) {
                if (savedParticlesMode == null) {
                    savedParticlesMode = mc.options.getParticles().getValue();
                }
                if (mc.options.getParticles().getValue() != ParticlesMode.MINIMAL) {
                    mc.options.getParticles().setValue(ParticlesMode.MINIMAL);
                }
            }
        } else if (ecoActive) {
            restore(mc);
        }
    }

    private void restore(MinecraftClient mc) {
        if (mc != null && mc.options != null) {
            if (mc.getInactivityFpsLimiter() != null) {
                mc.getInactivityFpsLimiter().setMaxFps(mc.options.getMaxFps().getValue());
            }
            if (savedParticlesMode != null) {
                mc.options.getParticles().setValue(savedParticlesMode);
            }
        }
        savedParticlesMode = null;
        ecoActive = false;
        currentEcoFps = -1;
    }

    @Override
    protected void onDisable() {
        restore(MinecraftClient.getInstance());
    }

    @Override
    public String getDisplaySuffix() {
        return isEcoActive()
                ? I18n.tr("Eco " + currentEcoFps, "Eco " + currentEcoFps)
                : Math.round(unfocusedFps.getValue()) + " FPS";
    }
}
