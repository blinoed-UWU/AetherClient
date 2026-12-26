package dev.aetherclient.client;

import dev.aetherclient.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * First-person hand swing animation, swing duration scaling, and viewmodel equip-offset controller
 * extracted from AetherClientMain. Applies SwingAnimation speed cleanly once via swing duration.
 */
public final class HandViewmodelController {
    private final ModuleManager moduleManager;

    public HandViewmodelController(ModuleManager moduleManager) {
        this.moduleManager = moduleManager;
    }

    public int onModifySwingDuration(Object livingEntityObj, int originalDuration) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (moduleManager.swingAnimation.isEnabled() && mc != null && livingEntityObj == mc.player) {
            float spd = Math.max(0.25f, moduleManager.swingAnimation.swingSpeed.asFloat());
            return Math.max(2, Math.min(24, Math.round(originalDuration / spd)));
        }
        return originalDuration;
    }

    public boolean onApplySwingOffset(Object matrixStackObj, Object armObj, float swingProgress) {
        if (!moduleManager.swingAnimation.isEnabled()) return false;
        if (!(matrixStackObj instanceof MatrixStack matrices)) return false;
        if (!(armObj instanceof Arm arm)) return false;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        if (moduleManager.swingAnimation.ignoreMining.isEnabled()
                && mc.interactionManager != null
                && mc.interactionManager.isBreakingBlock()) {
            return false;
        }
        if (moduleManager.swingAnimation.onlyAttacking.isEnabled() && mc.targetedEntity == null) {
            return false;
        }
        if (!moduleManager.swingAnimation.offhandSwing.isEnabled() && arm != mc.player.getMainArm()) {
            return false;
        }

        int side = arm == Arm.RIGHT ? 1 : -1;
        // Swing speed is already applied once via onModifySwingDuration; never double-scale swingProgress here.
        float vmMult = moduleManager.viewmodel.isEnabled() ? moduleManager.viewmodel.swingMultiplier.asFloat() : 1.0f;
        float progress = Math.max(0f, Math.min(1f, swingProgress));
        if (moduleManager.swingAnimation.smoothReturn.isEnabled()) {
            progress = (float) Math.sin(progress * Math.PI * 0.5);
        }
        float sin1 = MathHelper.sin(progress * progress * (float) Math.PI);
        float sin2 = MathHelper.sin(MathHelper.sqrt(progress) * (float) Math.PI);
        float pitchAngle = moduleManager.swingAnimation.angle.asFloat();
        float strength = moduleManager.swingAnimation.strength.asFloat() * vmMult;
        String style = moduleManager.swingAnimation.mode.getValue();
        float sinSmooth = (float) (Math.sin(progress * Math.PI) * 0.5f);

        switch (style) {
            case "Chop" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * -20.0F * side * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.translate(0.4F * side, 0.2F, 0.2F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            }
            case "Twist" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(80.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -90.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((sin1 - sin2) * 60.0F * side * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30.0F));
            }
            case "Swipe" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(70.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-20.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((sin2 * sin1) * -5.0F * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((sin2 * sin1) * -120.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70.0F));
            }
            case "Down" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(76.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * -5.0F * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -155.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100.0F));
            }
            case "Smooth" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (45.0F + sin1 * -20.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * sin2 * -20.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -45.0F));
                matrices.translate(0, -0.1f * sin2, 0);
            }
            case "Smooth 2" -> {
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.translate(0, -0.1f * sin2, 0);
            }
            case "Power" -> {
                matrices.translate((-sinSmooth * sinSmooth * sin1) * side * strength, 0, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(61.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((sin2 * sin1) * -5.0F * strength * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((sin2 * sin1) * -30.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sinSmooth * -60.0F * strength));
            }
            case "Feast" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * 75.0F * side * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -45.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30.0F * side));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            }
            case "Вращение" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (45.0F + sin2 * 80.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * (sin1 - sin2) * 50.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -70.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -45.0F));
            }
            case "Компактный" -> {
                matrices.scale(0.85f, 0.85f, 0.85f);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (35.0F + sin2 * -15.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * sin2 * -12.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -50.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -35.0F));
            }
            case "1.7 Vanilla" -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * (45.0F + sin1 * -20.0F * strength)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * sin2 * -20.0F * strength));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength + pitchAngle));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * -45.0F));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    public boolean onApplyEquipOffset(Object matrixStackObj, Object armObj, float equipProgress) {
        boolean vmOn = moduleManager.viewmodel.isEnabled();
        boolean noEquip = moduleManager.swingAnimation.isEnabled() && moduleManager.swingAnimation.noEquipReset.isEnabled();
        if (!vmOn && !noEquip) return false;
        if (!(matrixStackObj instanceof MatrixStack matrices)) return false;
        if (!(armObj instanceof Arm arm)) return false;

        int side = arm == Arm.RIGHT ? 1 : -1;
        float eqProg = noEquip ? 0f : equipProgress;

        MinecraftClient mc = MinecraftClient.getInstance();
        boolean isMainHand = mc == null || mc.player == null || arm == mc.player.getMainArm();

        // When viewmodel is off OR mainHandOnly skips offhand, still apply noEquipReset if enabled
        if (!vmOn || (moduleManager.viewmodel.mainHandOnly.isEnabled() && !isMainHand)) {
            if (!noEquip) {
                return false;
            }
            matrices.translate((float) side * 0.56F, -0.52F, -0.72F);
            return true;
        }

        float offX;
        float offY;
        float offZ;
        float sc;
        if (moduleManager.viewmodel.separateHands.isEnabled() && !isMainHand) {
            offX = moduleManager.viewmodel.offhandX.asFloat();
            offY = moduleManager.viewmodel.offhandY.asFloat();
            offZ = moduleManager.viewmodel.offhandZ.asFloat();
            sc = moduleManager.viewmodel.offhandScale.asFloat();
        } else {
            boolean mirror = moduleManager.viewmodel.mirrorHands.isEnabled();
            offX = moduleManager.viewmodel.posX.asFloat() * (mirror ? (float) side : 1.0f);
            offY = moduleManager.viewmodel.posY.asFloat();
            offZ = moduleManager.viewmodel.posZ.asFloat();
            sc = moduleManager.viewmodel.scale.asFloat();
        }

        matrices.translate((float) side * 0.56F + offX, -0.52F + eqProg * -0.6F + offY, -0.72F + offZ);
        if (sc != 1.0f && sc > 0.01f) {
            matrices.scale(sc, sc, sc);
        }

        boolean mirrorRot = moduleManager.viewmodel.mirrorHands.isEnabled();
        float pitch = moduleManager.viewmodel.rotPitch.asFloat();
        float yaw = moduleManager.viewmodel.rotYaw.asFloat() * (mirrorRot ? (float) side : 1.0f);
        float roll = moduleManager.viewmodel.rotRoll.asFloat() * (mirrorRot ? (float) side : 1.0f);
        if (pitch != 0f) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        if (yaw != 0f) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        if (roll != 0f) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        return true;
    }
}
