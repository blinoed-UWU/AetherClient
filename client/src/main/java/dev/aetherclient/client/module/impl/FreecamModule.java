package dev.aetherclient.client.module.impl;

import dev.aetherclient.client.module.Category;
import dev.aetherclient.client.module.Module;
import dev.aetherclient.client.module.setting.BooleanSetting;
import dev.aetherclient.client.module.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.PlayerInput;

public final class FreecamModule extends Module {
    public final NumberSetting flySpeed = addSetting(new NumberSetting("fly_speed", "Скорость полёта", 1.2, 0.2, 5.0, 0.1).withEn("Fly Speed"));
    public final BooleanSetting noClip = addSetting(new BooleanSetting("noclip", "Проходить сквозь блоки", true).withEn("No-clip"));
    public final BooleanSetting freezePlayer = addSetting(new BooleanSetting("freeze_player", "Заморозить игрока", true).withEn("Freeze Player"));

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
                } catch (Throwable ignored) {}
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
            dummy.setHeadYaw(camYaw);
            dummy.setBodyYaw(camYaw);
        }
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (!isEnabled() || mc == null || mc.player == null || mc.world == null || dummy == null) return;
        if (mc.world != startWorld) {
            setEnabled(false);
            return;
        }

        if (freezePlayer.isEnabled() && mc.player.input != null) {
            mc.player.input.playerInput = PlayerInput.DEFAULT;
        }

        dummy.setYaw(camYaw);
        dummy.setPitch(camPitch);
        dummy.setHeadYaw(camYaw);
        dummy.setBodyYaw(camYaw);
        dummy.noClip = noClip.isEnabled();
        dummy.getAbilities().flying = true;

        double speed = flySpeed.asFloat() * 0.65;
        double forward = 0;
        double strafe = 0;
        double up = 0;

        if (mc.options.forwardKey.isPressed()) forward += 1;
        if (mc.options.backKey.isPressed()) forward -= 1;
        if (mc.options.leftKey.isPressed()) strafe += 1;
        if (mc.options.rightKey.isPressed()) strafe -= 1;
        if (mc.options.jumpKey.isPressed()) up += 1;
        if (mc.options.sneakKey.isPressed()) up -= 1;

        double yawRad = Math.toRadians(camYaw);
        double dx = (strafe * Math.cos(yawRad) - forward * Math.sin(yawRad)) * speed;
        double dz = (forward * Math.cos(yawRad) + strafe * Math.sin(yawRad)) * speed;
        double dy = up * speed;

        dummy.lastX = dummy.getX();
        dummy.lastY = dummy.getY();
        dummy.lastZ = dummy.getZ();
        dummy.lastRenderX = dummy.getX();
        dummy.lastRenderY = dummy.getY();
        dummy.lastRenderZ = dummy.getZ();

        dummy.setPosition(dummy.getX() + dx, dummy.getY() + dy, dummy.getZ() + dz);
        dummy.setVelocity(0, 0, 0);
    }

    public void syncCameraRotation(float yaw, float pitch) {
        // Managed directly via EntityLookHook updateLookDelta
    }

    public boolean isFreecamActive() {
        return isEnabled() && dummy != null;
    }

    @Override
    public String getDisplaySuffix() {
        return String.format(java.util.Locale.ROOT, "%.1fx", flySpeed.getValue());
    }
}
