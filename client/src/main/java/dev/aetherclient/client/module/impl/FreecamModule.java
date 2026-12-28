package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class FreecamModule extends Module {
    public final NumberSetting flySpeed = addSetting(
            new NumberSetting("fly_speed", "Скорость полёта", 1.2, 0.2, 5.0, 0.1)
                    .<NumberSetting>withEn("Fly Speed")
                    .<NumberSetting>withGroup("Движение", "Movement")
    );
    public final NumberSetting speedBoost = addSetting(
            new NumberSetting("speed_boost", "Ускорение (Спринт)", 2.0, 1.0, 4.0, 0.25)
                    .<NumberSetting>withEn("Sprint Speed Boost")
                    .<NumberSetting>withGroup("Движение", "Movement")
                    .<NumberSetting>withDesc("Множитель скорости при удержании клавиши спринта", "Speed multiplier while holding the sprint key")
    );
    public final NumberSetting verticalSpeed = addSetting(
            new NumberSetting("vertical_speed", "Вертикальная скорость", 1.0, 0.3, 3.0, 0.1)
                    .<NumberSetting>withEn("Vertical Speed")
                    .<NumberSetting>withGroup("Движение", "Movement")
    );
    public final BooleanSetting noClip = addSetting(
            new BooleanSetting("noclip", "Проходить сквозь блоки", true)
                    .<BooleanSetting>withEn("No-clip")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
                    .<BooleanSetting>withDesc("При выключении камера останавливается перед твёрдыми блоками", "When off, the camera collides smoothly with solid blocks")
    );
    public final BooleanSetting freezePlayer = addSetting(
            new BooleanSetting("freeze_player", "Заморозить игрока", true)
                    .<BooleanSetting>withEn("Freeze Player")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
                    .<BooleanSetting>withDesc("Блокирует передачу клавиш движения реальному персонажу", "Prevents movement keys from moving your actual player")
    );
    public final BooleanSetting showOriginalPlayer = addSetting(
            new BooleanSetting("show_original", "Показывать тело игрока", true)
                    .<BooleanSetting>withEn("Show Original Player")
                    .<BooleanSetting>withGroup("Поведение", "Behavior")
    );
    public final BooleanSetting resetOnDamage = addSetting(
            new BooleanSetting("reset_on_damage", "Выключать при уроне", true)
                    .<BooleanSetting>withEn("Disable on Damage")
                    .<BooleanSetting>withGroup("Безопасность", "Safety")
                    .<BooleanSetting>withDesc("Автоматически возвращает камеру к игроку при получении урона", "Automatically returns camera to player if damaged")
    );

    private OtherClientPlayerEntity dummy;
    private ClientWorld startWorld;
    private float camYaw;
    private float camPitch;

    public FreecamModule() {
        super("freecam", "Свободная камера", "Плавный полёт камеры без изменения поворота и позиции персонажа на сервере", Category.WORLD);
        setEn("Freecam", "Smooth detached camera flight without altering player position or server aim");
    }

    public Entity getDummyEntity() {
        return dummy;
    }

    public boolean isDummy(Entity e) {
        return dummy != null && e == dummy;
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return;

        startWorld = mc.world;
        camYaw = mc.player.getYaw();
        camPitch = mc.player.getPitch();

        dummy = new OtherClientPlayerEntity(mc.world, mc.player.getGameProfile());
        dummy.copyPositionAndRotation(mc.player);
        dummy.setHeadYaw(camYaw);
        dummy.setBodyYaw(camYaw);
        dummy.noClip = noClip.isEnabled();
        dummy.getAbilities().flying = true;
        dummy.getAbilities().allowFlying = true;
        // Camera dummy is always invisible; showOriginalPlayer controls visibility of the real player body
        dummy.setInvisible(true);

        mc.world.addEntity(dummy);
        mc.setCameraEntity(dummy);
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null) {
            if (mc.player != null) {
                mc.setCameraEntity(mc.player);
            }
            if (dummy != null) {
                try {
                    dummy.discard();
                } catch (Throwable ignored) {
                }
                dummy = null;
            }
        }
        startWorld = null;
    }

    public void updateLookDelta(double dx, double dy) {
        if (!isFreecamActive()) return;
        camYaw += (float) (dx * 0.15);
        camPitch = Math.max(-89.5f, Math.min(89.5f, camPitch + (float) (dy * 0.15)));
        if (dummy != null) {
            dummy.setYaw(camYaw);
            dummy.setPitch(camPitch);
            dummy.lastYaw = camYaw;
            dummy.lastPitch = camPitch;
            dummy.setHeadYaw(camYaw);
            dummy.setBodyYaw(camYaw);
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null || mc.world == null) return;
        if (dummy == null) {
            onEnable();
            if (dummy == null) return;
        }
        if (mc.world != startWorld) {
            setEnabled(false);
            return;
        }
        if (resetOnDamage.isEnabled() && mc.player.hurtTime > 0) {
            setEnabled(false);
            return;
        }

        // Read raw physical keys BEFORE clearing MC KeyBindings so freezePlayer cleanly stops the real body
        boolean screenOpen = mc.currentScreen != null;
        double forward = 0.0;
        double strafe = 0.0;
        double up = 0.0;
        boolean boost = false;

        if (!screenOpen && mc.options != null) {
            if (isBindingPhysicallyDown(mc, mc.options.forwardKey)) forward += 1.0;
            if (isBindingPhysicallyDown(mc, mc.options.backKey)) forward -= 1.0;
            if (isBindingPhysicallyDown(mc, mc.options.leftKey)) strafe += 1.0;
            if (isBindingPhysicallyDown(mc, mc.options.rightKey)) strafe -= 1.0;
            if (isBindingPhysicallyDown(mc, mc.options.jumpKey)) up += 1.0;
            if (isBindingPhysicallyDown(mc, mc.options.sneakKey)) up -= 1.0;
            boost = isBindingPhysicallyDown(mc, mc.options.sprintKey);
        }

        if (freezePlayer.isEnabled() && mc.options != null) {
            mc.options.forwardKey.setPressed(false);
            mc.options.backKey.setPressed(false);
            mc.options.leftKey.setPressed(false);
            mc.options.rightKey.setPressed(false);
            mc.options.jumpKey.setPressed(false);
            mc.options.sneakKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
            if (mc.player.input != null) {
                mc.player.input.playerInput = PlayerInput.DEFAULT;
            }
        }

        // Normalize diagonal horizontal input so diagonal flight is not sqrt(2)x faster
        double horizLen = Math.hypot(forward, strafe);
        if (horizLen > 1.0) {
            forward /= horizLen;
            strafe /= horizLen;
        }

        dummy.setYaw(camYaw);
        dummy.setPitch(camPitch);
        dummy.setHeadYaw(camYaw);
        dummy.setBodyYaw(camYaw);
        dummy.noClip = noClip.isEnabled();
        dummy.getAbilities().flying = true;
        dummy.setInvisible(true);

        double baseSpeed = flySpeed.asFloat() * 0.65 * (boost ? speedBoost.asFloat() : 1.0);
        double yawRad = Math.toRadians(camYaw);
        double dx = (strafe * Math.cos(yawRad) - forward * Math.sin(yawRad)) * baseSpeed;
        double dz = (forward * Math.cos(yawRad) + strafe * Math.sin(yawRad)) * baseSpeed;
        double dy = up * baseSpeed * verticalSpeed.asFloat();

        dummy.lastX = dummy.getX();
        dummy.lastY = dummy.getY();
        dummy.lastZ = dummy.getZ();
        dummy.lastRenderX = dummy.getX();
        dummy.lastRenderY = dummy.getY();
        dummy.lastRenderZ = dummy.getZ();

        double curX = dummy.getX();
        double curY = dummy.getY();
        double curZ = dummy.getZ();

        if (noClip.isEnabled()) {
            dummy.setPosition(curX + dx, curY + dy, curZ + dz);
        } else {
            // Axis-separated solid block collision check so camera slides smoothly along walls
            Box box = dummy.getBoundingBox();
            double moveX = dx;
            double moveY = dy;
            double moveZ = dz;
            if (Math.abs(moveX) > 1e-6 && !mc.world.isSpaceEmpty(dummy, box.offset(moveX, 0.0, 0.0))) {
                moveX = 0.0;
            }
            Box afterX = box.offset(moveX, 0.0, 0.0);
            if (Math.abs(moveY) > 1e-6 && !mc.world.isSpaceEmpty(dummy, afterX.offset(0.0, moveY, 0.0))) {
                moveY = 0.0;
            }
            Box afterXY = afterX.offset(0.0, moveY, 0.0);
            if (Math.abs(moveZ) > 1e-6 && !mc.world.isSpaceEmpty(dummy, afterXY.offset(0.0, 0.0, moveZ))) {
                moveZ = 0.0;
            }
            dummy.setPosition(curX + moveX, curY + moveY, curZ + moveZ);
        }
        dummy.setVelocity(0, 0, 0);
    }

    private static boolean isBindingPhysicallyDown(MinecraftClient mc, KeyBinding kb) {
        if (kb == null || mc == null || mc.getWindow() == null) return false;
        try {
            InputUtil.Key bound = InputUtil.fromTranslationKey(kb.getBoundKeyTranslationKey());
            if (bound == null || bound.getCode() < 0) return kb.isPressed();
            long win = mc.getWindow().getHandle();
            if (bound.getCategory() == InputUtil.Type.MOUSE) {
                return GLFW.glfwGetMouseButton(win, bound.getCode()) == GLFW.GLFW_PRESS;
            }
            return InputUtil.isKeyPressed(mc.getWindow(), bound.getCode());
        } catch (Throwable ignored) {
            return kb.isPressed();
        }
    }

    public void syncCameraRotation(float yaw, float pitch) {
        // Managed directly via EntityLookHook updateLookDelta
    }

    public boolean isFreecamActive() {
        return isEnabled() && dummy != null;
    }

    @Override
    public String getDisplaySuffix() {
        return String.format(Locale.ROOT, "%.1fx", flySpeed.getValue());
    }
}
