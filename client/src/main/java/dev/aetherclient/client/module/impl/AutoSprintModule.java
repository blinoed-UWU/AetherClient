package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.ColorSetting;
import dev.aetherclient.client.module.setting.ModeSetting;
import net.minecraft.client.MinecraftClient;

public final class AutoSprintModule extends Module {
    public final ModeSetting mode = addSetting(
            new ModeSetting("mode", "Режим спринта", "Обычный (Вперед)",
                    "Обычный (Вперед)", "Легитный (Сытость)")
                    .withEnOptions("Standard (Forward)", "Legit (Hunger Safe)")
                    .<ModeSetting>withEn("Sprint Mode")
                    .<ModeSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting sprintInWater = addSetting(
            new BooleanSetting("sprint_water", "Спринт в воде / плавание", true)
                    .<BooleanSetting>withEn("Sprint In Water")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting keepSprintAfterGui = addSetting(
            new BooleanSetting("keep_after_gui", "Возобновлять после меню", true)
                    .<BooleanSetting>withEn("Resume After GUI")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting sprintParticles = addSetting(
            new BooleanSetting("particles", "Частицы ветра под ногами", false)
                    .<BooleanSetting>withEn("Wind Particles")
                    .<BooleanSetting>withGroup("Визуал", "Visuals")
    );
    public final ColorSetting particleColor = addSetting(
            new ColorSetting("color", "Цвет частиц ветра", 0xFFE0E7FF)
                    .<ColorSetting>withEn("Particle Color")
                    .<ColorSetting>withGroup("Визуал", "Visuals")
                    .visibleIf(sprintParticles::isEnabled)
    );

    public AutoSprintModule() {
        super("auto_sprint", "Авто-спринт", "Легитный автоматический бег вперёд без необходимости удерживать Ctrl", Category.UTILITY);
        setEn("Toggle Sprint", "Legitimate forward auto-sprint without holding Ctrl");
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null || mc.options == null) return;
        if (mc.currentScreen != null && !keepSprintAfterGui.isEnabled()) return;
        boolean movingForward = mc.options.forwardKey.isPressed() && !mc.options.backKey.isPressed();
        if ("Легитный (Сытость)".equals(mode.getValue()) && mc.player.getHungerManager().getFoodLevel() <= 6) {
            return;
        }
        boolean canSprint = !mc.player.horizontalCollision && !mc.player.isSneaking() && !mc.player.isUsingItem();
        if (mc.player.isTouchingWater() && !sprintInWater.isEnabled()) {
            canSprint = false;
        }
        if (movingForward && canSprint) {
            mc.player.setSprinting(true);
        }
    }
}
