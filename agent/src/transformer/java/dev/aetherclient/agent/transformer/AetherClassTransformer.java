package dev.aetherclient.agent.transformer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.AdviceAdapter;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Bytecode transformer for Minecraft 1.21.11 Fabric (intermediary mappings) that routes
 * rendering, camera, FOV, overlays, world atmosphere, chat, and input events into AetherBridge.
 */
public final class AetherClassTransformer implements ClassFileTransformer {
    private static final String BRIDGE = "dev/aetherclient/bridge/AetherBridge";

    public static final String TARGET_WINDOW = "net/minecraft/class_1041";
    public static final String TARGET_KEYBOARD = "net/minecraft/class_309";
    public static final String TARGET_MOUSE = "net/minecraft/class_312";
    public static final String TARGET_MINECRAFT = "net/minecraft/class_310";
    public static final String TARGET_GAME_RENDERER = "net/minecraft/class_757";
    public static final String TARGET_ABSTRACT_PLAYER = "net/minecraft/class_742";
    public static final String TARGET_ENTITY = "net/minecraft/class_1297";
    public static final String TARGET_LIVING_ENTITY = "net/minecraft/class_1309";
    public static final String TARGET_CAMERA = "net/minecraft/class_4184";
    public static final String TARGET_WORLD = "net/minecraft/class_1937";
    public static final String TARGET_OVERLAY_RENDERER = "net/minecraft/class_4603";
    public static final String TARGET_INGAME_HUD = "net/minecraft/class_329";
    public static final String TARGET_BOSS_BAR_HUD = "net/minecraft/class_337";
    public static final String TARGET_PLAYER_LIST_HUD = "net/minecraft/class_355";
    public static final String TARGET_ENTITY_RENDERER = "net/minecraft/class_897";
    public static final String TARGET_WORLD_RENDERER = "net/minecraft/class_761";
    public static final String TARGET_ITEM_ENTITY_RENDERER = "net/minecraft/class_916";
    public static final String TARGET_HELD_ITEM_RENDERER = "net/minecraft/class_759";
    public static final String TARGET_SKY_RENDERING = "net/minecraft/class_9975";
    public static final String TARGET_CHAT_SCREEN = "net/minecraft/class_408";
    public static final String TARGET_CHAT_HUD = "net/minecraft/class_338";
    public static final String TARGET_HANDLED_SCREEN = "net/minecraft/class_465";

    public static final Set<String> TARGETS = Set.of(
            TARGET_WINDOW,
            TARGET_KEYBOARD,
            TARGET_MOUSE,
            TARGET_MINECRAFT,
            TARGET_GAME_RENDERER,
            TARGET_ABSTRACT_PLAYER,
            TARGET_ENTITY,
            TARGET_LIVING_ENTITY,
            TARGET_CAMERA,
            TARGET_WORLD,
            TARGET_OVERLAY_RENDERER,
            TARGET_INGAME_HUD,
            TARGET_BOSS_BAR_HUD,
            TARGET_PLAYER_LIST_HUD,
            TARGET_ENTITY_RENDERER,
            TARGET_WORLD_RENDERER,
            TARGET_ITEM_ENTITY_RENDERER,
            TARGET_HELD_ITEM_RENDERER,
            TARGET_SKY_RENDERING,
            TARGET_CHAT_SCREEN,
            TARGET_CHAT_HUD,
            TARGET_HANDLED_SCREEN
    );

    @Override
    public byte[] transform(
            ClassLoader loader,
            String className,
            Class<?> classBeingRedefined,
            ProtectionDomain protectionDomain,
            byte[] classfileBuffer
    ) {
        if (className == null || !TARGETS.contains(className)) {
            return null;
        }
        try {
            return transformBytes(className, classfileBuffer, loader);
        } catch (Throwable t) {
            System.err.println("[AetherAgent] Failed to transform " + className + ": " + t.getMessage());
            t.printStackTrace(System.err);
            return null;
        }
    }

    public byte[] transformBytes(String internalName, byte[] classfileBuffer, ClassLoader targetLoader) {
        ClassReader cr = new ClassReader(classfileBuffer);
        ClassWriter cw = new ClassWriter(cr, 0);
        int[] hooksApplied = {0};
        int[] classHeader = new int[2]; // [0] = version, [1] = access
        String[] superNameHolder = new String[1];
        String[][] interfacesHolder = new String[1][];
        HierarchyResolver[] resolverHolder = new HierarchyResolver[1];

        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                classHeader[0] = version;
                classHeader[1] = access;
                superNameHolder[0] = superName;
                interfacesHolder[0] = interfaces;
                super.visit(version, access, name, signature, superName, interfaces);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor downstream = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (downstream == null) return null;

                AdviceFactory adapterFactory = selectHook(internalName, name, descriptor);
                if (adapterFactory == null) {
                    return downstream;
                }

                // Buffer matched method via MethodNode to guarantee strict idempotency and isolate frame computation
                final String[] methodExceptions = exceptions;
                return new MethodNode(Opcodes.ASM9, access, name, descriptor, signature, exceptions) {
                    @Override
                    public void visitEnd() {
                        super.visitEnd();
                        if (alreadyInjected(this)) {
                            accept(downstream);
                            return;
                        }
                        hooksApplied[0]++;
                        stripFrameNodes(this);

                        if (resolverHolder[0] == null) {
                            resolverHolder[0] = new HierarchyResolver(
                                    targetLoader,
                                    internalName,
                                    classHeader[1],
                                    superNameHolder[0],
                                    interfacesHolder[0]
                            );
                        }
                        HierarchyResolver resolver = resolverHolder[0];
                        ClassWriter singleCw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
                            @Override
                            protected String getCommonSuperClass(String type1, String type2) {
                                return resolver.commonSuperClass(type1, type2);
                            }
                        };
                        singleCw.visit(
                                classHeader[0],
                                classHeader[1],
                                internalName,
                                null,
                                superNameHolder[0],
                                interfacesHolder[0]
                        );
                        MethodVisitor singleMv = singleCw.visitMethod(access, name, descriptor, signature, methodExceptions);
                        MethodVisitor advised = adapterFactory.create(singleMv, access, name, descriptor);
                        accept(advised);
                        singleCw.visitEnd();

                        byte[] singleClassBytes = singleCw.toByteArray();
                        new ClassReader(singleClassBytes).accept(new ClassVisitor(Opcodes.ASM9) {
                            @Override
                            public MethodVisitor visitMethod(
                                    int mAccess,
                                    String mName,
                                    String mDesc,
                                    String mSig,
                                    String[] mEx
                            ) {
                                return downstream;
                            }
                        }, 0);
                    }
                };
            }
        };

        cr.accept(cv, 0);
        if (hooksApplied[0] == 0) {
            return null;
        }
        return cw.toByteArray();
    }

    private static void stripFrameNodes(MethodNode mn) {
        for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; ) {
            AbstractInsnNode next = insn.getNext();
            if (insn instanceof FrameNode) {
                mn.instructions.remove(insn);
            }
            insn = next;
        }
    }

    @FunctionalInterface
    private interface AdviceFactory {
        MethodVisitor create(MethodVisitor mv, int access, String name, String desc);
    }

    private static AdviceFactory selectHook(String internalName, String name, String descriptor) {
        return switch (internalName) {
            case TARGET_WINDOW -> ("method_15998".equals(name) && "(Lnet/minecraft/class_10219;)V".equals(descriptor))
                    ? FrameRenderAdapter::new
                    : null;
            case TARGET_KEYBOARD -> {
                if ("method_1466".equals(name) && "(JILnet/minecraft/class_11908;)V".equals(descriptor)) {
                    yield KeyboardAdapter::new;
                }
                if ("method_1457".equals(name) && "(JLnet/minecraft/class_11905;)V".equals(descriptor)) {
                    yield CharTypedAdapter::new;
                }
                yield null;
            }
            case TARGET_MOUSE -> {
                if ("method_1601".equals(name) && "(JLnet/minecraft/class_11910;I)V".equals(descriptor)) {
                    yield MouseButtonAdapter::new;
                }
                if ("method_1600".equals(name) && "(JDD)V".equals(descriptor)) {
                    yield CursorPosAdapter::new;
                }
                if ("method_1598".equals(name) && "(JDD)V".equals(descriptor)) {
                    yield MouseScrollAdapter::new;
                }
                yield null;
            }
            case TARGET_MINECRAFT -> ("method_1574".equals(name) && "()V".equals(descriptor))
                    ? ClientTickAdapter::new
                    : null;
            case TARGET_GAME_RENDERER -> {
                if ("method_3196".equals(name) && "(Lnet/minecraft/class_4184;FZ)F".equals(descriptor)) {
                    yield FovAdapter::new;
                }
                if ("method_3198".equals(name) && "(Lnet/minecraft/class_4587;F)V".equals(descriptor)) {
                    yield HurtCamAdapter::new;
                }
                if ("method_3189".equals(name) && "(Lnet/minecraft/class_1799;)V".equals(descriptor)) {
                    yield FloatingItemAdapter::new;
                }
                yield null;
            }
            case TARGET_ABSTRACT_PLAYER -> ("method_3118".equals(name) && "(ZF)F".equals(descriptor))
                    ? FovMultiplierAdapter::new
                    : null;
            case TARGET_ENTITY -> ("method_5872".equals(name) && "(DD)V".equals(descriptor))
                    ? EntityLookAdapter::new
                    : null;
            case TARGET_LIVING_ENTITY -> ("method_6028".equals(name) && "()I".equals(descriptor))
                    ? SwingDurationAdapter::new
                    : null;
            case TARGET_CAMERA -> ("method_19321".equals(name)
                    && "(Lnet/minecraft/class_1937;Lnet/minecraft/class_1297;ZZF)V".equals(descriptor))
                    ? CameraUpdateAdapter::new
                    : null;
            case TARGET_WORLD -> {
                if ("method_8532".equals(name) && "()J".equals(descriptor)) {
                    yield TimeOfDayAdapter::new;
                }
                if ("method_8430".equals(name) && "(F)F".equals(descriptor)) {
                    yield (mv, a, n, d) -> new FloatReturnAdapter(mv, a, n, d, "dispatchModifyRainGradient");
                }
                if ("method_8478".equals(name) && "(F)F".equals(descriptor)) {
                    yield (mv, a, n, d) -> new FloatReturnAdapter(mv, a, n, d, "dispatchModifyThunderGradient");
                }
                yield null;
            }
            case TARGET_OVERLAY_RENDERER -> {
                if ("method_23070".equals(name)
                        && "(Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;Lnet/minecraft/class_1058;)V".equals(descriptor)) {
                    yield FireOverlayAdapter::new;
                }
                if ("method_23069".equals(name)
                        && "(Lnet/minecraft/class_310;Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideUnderwaterOverlay");
                }
                yield null;
            }
            case TARGET_INGAME_HUD -> {
                if ("method_1757".equals(name) && "(Lnet/minecraft/class_332;Lnet/minecraft/class_266;)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideScoreboard");
                }
                if ("method_55803".equals(name) && "(Lnet/minecraft/class_332;Lnet/minecraft/class_9779;)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideScoreboard");
                }
                if ("method_1736".equals(name)
                        && "(Lnet/minecraft/class_332;Lnet/minecraft/class_9779;)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideCrosshair");
                }
                if ("method_1746".equals(name) && "(Lnet/minecraft/class_332;F)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHidePortalOverlay");
                }
                if ("method_61980".equals(name) && "(Lnet/minecraft/class_332;F)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideNauseaOverlay");
                }
                if ("method_31977".equals(name) && "(Lnet/minecraft/class_332;Lnet/minecraft/class_2960;F)V".equals(descriptor)) {
                    yield TextureOverlaySuppressAdapter::new;
                }
                if ("method_1765".equals(name) && "(Lnet/minecraft/class_332;Lnet/minecraft/class_9779;)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideVanillaPotions");
                }
                if ("method_1759".equals(name) && "(Lnet/minecraft/class_332;Lnet/minecraft/class_9779;)V".equals(descriptor)) {
                    yield (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideVanillaHotbar");
                }
                yield null;
            }
            case TARGET_BOSS_BAR_HUD -> ("method_1796".equals(name) && "(Lnet/minecraft/class_332;)V".equals(descriptor))
                    ? (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideBossBar")
                    : null;
            case TARGET_PLAYER_LIST_HUD -> ("method_1919".equals(name)
                    && "(Lnet/minecraft/class_332;ILnet/minecraft/class_269;Lnet/minecraft/class_266;)V".equals(descriptor))
                    ? (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideTabList")
                    : null;
            case TARGET_ENTITY_RENDERER -> ("method_3926".equals(name)
                    && "(Lnet/minecraft/class_10017;Lnet/minecraft/class_4587;Lnet/minecraft/class_11659;Lnet/minecraft/class_12075;)V".equals(descriptor))
                    ? (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideVanillaNametags")
                    : null;
            case TARGET_WORLD_RENDERER -> ("method_62210".equals(name)
                    && "(Lnet/minecraft/class_4597$class_4598;Lnet/minecraft/class_4587;ZLnet/minecraft/class_11658;)V".equals(descriptor))
                    ? (mv, a, n, d) -> new SuppressAdapter(mv, a, n, d, "shouldHideVanillaBlockOutline")
                    : null;
            case TARGET_ITEM_ENTITY_RENDERER -> ("method_3996".equals(name)
                    && "(Lnet/minecraft/class_10039;Lnet/minecraft/class_4587;Lnet/minecraft/class_11659;Lnet/minecraft/class_12075;)V".equals(descriptor))
                    ? ItemPhysicsAdapter::new
                    : null;
            case TARGET_HELD_ITEM_RENDERER -> {
                if ("method_3217".equals(name) && "(Lnet/minecraft/class_4587;Lnet/minecraft/class_1306;F)V".equals(descriptor)) {
                    yield SwingOffsetAdapter::new;
                }
                if ("method_3224".equals(name) && "(Lnet/minecraft/class_4587;Lnet/minecraft/class_1306;F)V".equals(descriptor)) {
                    yield EquipOffsetAdapter::new;
                }
                yield null;
            }
            case TARGET_SKY_RENDERING -> {
                if ("method_74926".equals(name)
                        && "(Lnet/minecraft/class_638;FLnet/minecraft/class_4184;Lnet/minecraft/class_12076;)V".equals(descriptor)) {
                    yield SkyStateUpdateAdapter::new;
                }
                if ("method_62302".equals(name) && "(I)V".equals(descriptor)) {
                    yield SkyColorTopAdapter::new;
                }
                if ("method_62306".equals(name) && "(Lnet/minecraft/class_4587;FI)V".equals(descriptor)) {
                    yield SkyColorGlowAdapter::new;
                }
                yield null;
            }
            case TARGET_CHAT_SCREEN -> ("method_44056".equals(name) && "(Ljava/lang/String;Z)V".equals(descriptor))
                    ? ChatSendAdapter::new
                    : null;
            case TARGET_CHAT_HUD -> ("method_44811".equals(name)
                    && "(Lnet/minecraft/class_2561;Lnet/minecraft/class_7469;Lnet/minecraft/class_7591;)V".equals(descriptor))
                    ? ChatReceiveAdapter::new
                    : null;
            case TARGET_HANDLED_SCREEN -> ("method_2380".equals(name) && "(Lnet/minecraft/class_332;II)V".equals(descriptor))
                    ? HandledTooltipAdapter::new
                    : null;
            default -> null;
        };
    }

    private static boolean alreadyInjected(MethodNode mn) {
        for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode min && BRIDGE.equals(min.owner)) {
                return true;
            }
        }
        return false;
    }

    private static final class FrameRenderAdapter extends AdviceAdapter {
        FrameRenderAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 1);
            super.visitInsn(ICONST_1);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchFrameRender", "(Ljava/lang/Object;Z)V", false);
        }
    }

    private static final class KeyboardAdapter extends AdviceAdapter {
        KeyboardAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(LLOAD, 1);
            super.visitVarInsn(ILOAD, 3);
            super.visitVarInsn(ALOAD, 4);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchKey", "(JILjava/lang/Object;)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class CharTypedAdapter extends AdviceAdapter {
        CharTypedAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(LLOAD, 1);
            super.visitVarInsn(ALOAD, 3);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchChar", "(JLjava/lang/Object;)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class MouseButtonAdapter extends AdviceAdapter {
        MouseButtonAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(LLOAD, 1);
            super.visitVarInsn(ALOAD, 3);
            super.visitVarInsn(ILOAD, 4);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchMouseButton", "(JLjava/lang/Object;I)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class CursorPosAdapter extends AdviceAdapter {
        CursorPosAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(LLOAD, 1);
            super.visitVarInsn(DLOAD, 3);
            super.visitVarInsn(DLOAD, 5);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchCursorPos", "(JDD)V", false);
        }
    }

    private static final class MouseScrollAdapter extends AdviceAdapter {
        MouseScrollAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(LLOAD, 1);
            super.visitVarInsn(DLOAD, 3);
            super.visitVarInsn(DLOAD, 5);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchMouseScroll", "(JDD)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class ClientTickAdapter extends AdviceAdapter {
        ClientTickAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 0);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchClientTick", "(Ljava/lang/Object;)V", false);
        }
    }

    private static final class FovAdapter extends AdviceAdapter {
        FovAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == FRETURN) {
                super.visitVarInsn(FLOAD, 2);
                super.visitVarInsn(ILOAD, 3);
                super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchModifyFov", "(FFZ)F", false);
            }
        }
    }

    private static final class FovMultiplierAdapter extends AdviceAdapter {
        FovMultiplierAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == FRETURN) {
                super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchModifyFovMultiplier", "(F)F", false);
            }
        }
    }

    private static final class HurtCamAdapter extends AdviceAdapter {
        HurtCamAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 1);
            super.visitVarInsn(FLOAD, 2);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchHurtCam", "(Ljava/lang/Object;F)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class FloatingItemAdapter extends AdviceAdapter {
        FloatingItemAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 1);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchShowFloatingItem", "(Ljava/lang/Object;)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class EntityLookAdapter extends AdviceAdapter {
        EntityLookAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 0);
            super.visitVarInsn(DLOAD, 1);
            super.visitVarInsn(DLOAD, 3);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchEntityLookDelta", "(Ljava/lang/Object;DD)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class SwingDurationAdapter extends AdviceAdapter {
        SwingDurationAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == IRETURN) {
                super.visitVarInsn(ALOAD, 0);
                super.visitInsn(SWAP);
                super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchModifyHandSwingDuration", "(Ljava/lang/Object;I)I", false);
            }
        }
    }

    private static final class CameraUpdateAdapter extends AdviceAdapter {
        CameraUpdateAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == RETURN) {
                super.visitVarInsn(ALOAD, 0);
                super.visitVarInsn(ALOAD, 1);
                super.visitVarInsn(ALOAD, 2);
                super.visitVarInsn(ILOAD, 3);
                super.visitVarInsn(ILOAD, 4);
                super.visitVarInsn(FLOAD, 5);
                super.visitMethodInsn(
                        INVOKESTATIC,
                        BRIDGE,
                        "dispatchCameraUpdate",
                        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;ZZF)V",
                        false
                );
            }
        }
    }

    private static final class TimeOfDayAdapter extends AdviceAdapter {
        TimeOfDayAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == LRETURN) {
                super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchModifyTimeOfDay", "(J)J", false);
            }
        }
    }

    private static final class FloatReturnAdapter extends AdviceAdapter {
        private final String bridgeMethod;

        FloatReturnAdapter(MethodVisitor mv, int access, String name, String desc, String bridgeMethod) {
            super(Opcodes.ASM9, mv, access, name, desc);
            this.bridgeMethod = bridgeMethod;
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == FRETURN) {
                super.visitMethodInsn(INVOKESTATIC, BRIDGE, bridgeMethod, "(F)F", false);
            }
        }
    }

    private static final class FireOverlayAdapter extends AdviceAdapter {
        private int stateLocal;
        private boolean tryActive;
        private final Label tryStart = new Label();
        private final Label tryEnd = new Label();
        private final Label catchHandler = new Label();

        FireOverlayAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            stateLocal = newLocal(Type.INT_TYPE);
            mv.visitVarInsn(ALOAD, 0); // static method: slot 0 is MatrixStack
            mv.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchFireOverlayEnter", "(Ljava/lang/Object;)I", false);
            mv.visitInsn(DUP);
            mv.visitVarInsn(ISTORE, stateLocal);
            mv.visitInsn(ICONST_1);
            Label cont = new Label();
            mv.visitJumpInsn(IF_ICMPNE, cont);
            mv.visitInsn(RETURN);
            mv.visitLabel(cont);
            mv.visitLabel(tryStart);
            tryActive = true;
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == RETURN) {
                emitFireExitIfPushed();
            }
        }

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {
            if (tryActive) {
                mv.visitLabel(tryEnd);
                mv.visitLabel(catchHandler);
                emitFireExitIfPushed();
                mv.visitInsn(ATHROW);
                mv.visitTryCatchBlock(tryStart, tryEnd, catchHandler, null);
            }
            super.visitMaxs(maxStack, maxLocals);
        }

        private void emitFireExitIfPushed() {
            mv.visitVarInsn(ILOAD, stateLocal);
            mv.visitInsn(ICONST_2);
            Label skip = new Label();
            mv.visitJumpInsn(IF_ICMPNE, skip);
            mv.visitVarInsn(ALOAD, 0);
            mv.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchFireOverlayExit", "(Ljava/lang/Object;)V", false);
            mv.visitLabel(skip);
        }
    }

    private static final class TextureOverlaySuppressAdapter extends AdviceAdapter {
        TextureOverlaySuppressAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 2); // Identifier texture
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "shouldHideTextureOverlay", "(Ljava/lang/Object;)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class SuppressAdapter extends AdviceAdapter {
        private final String bridgeMethod;

        SuppressAdapter(MethodVisitor mv, int access, String name, String desc, String bridgeMethod) {
            super(Opcodes.ASM9, mv, access, name, desc);
            this.bridgeMethod = bridgeMethod;
        }

        @Override
        protected void onMethodEnter() {
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, bridgeMethod, "()Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class ItemPhysicsAdapter extends AdviceAdapter {
        private int pushedLocal;
        private boolean tryActive;
        private final Label tryStart = new Label();
        private final Label tryEnd = new Label();
        private final Label catchHandler = new Label();

        ItemPhysicsAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            pushedLocal = newLocal(Type.BOOLEAN_TYPE);
            mv.visitVarInsn(ALOAD, 1); // ItemEntityRenderState
            mv.visitVarInsn(ALOAD, 2); // MatrixStack
            mv.visitMethodInsn(
                    INVOKESTATIC,
                    BRIDGE,
                    "dispatchItemEntityRenderEnter",
                    "(Ljava/lang/Object;Ljava/lang/Object;)Z",
                    false
            );
            mv.visitVarInsn(ISTORE, pushedLocal);
            mv.visitLabel(tryStart);
            tryActive = true;
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == RETURN) {
                emitItemExitIfPushed();
            }
        }

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {
            if (tryActive) {
                mv.visitLabel(tryEnd);
                mv.visitLabel(catchHandler);
                emitItemExitIfPushed();
                mv.visitInsn(ATHROW);
                mv.visitTryCatchBlock(tryStart, tryEnd, catchHandler, null);
            }
            super.visitMaxs(maxStack, maxLocals);
        }

        private void emitItemExitIfPushed() {
            mv.visitVarInsn(ILOAD, pushedLocal);
            Label skip = new Label();
            mv.visitJumpInsn(IFEQ, skip);
            mv.visitVarInsn(ALOAD, 2);
            mv.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchItemEntityRenderExit", "(Ljava/lang/Object;)V", false);
            mv.visitLabel(skip);
        }
    }

    private static final class SwingOffsetAdapter extends AdviceAdapter {
        SwingOffsetAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 1);
            super.visitVarInsn(ALOAD, 2);
            super.visitVarInsn(FLOAD, 3);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchSwingOffset", "(Ljava/lang/Object;Ljava/lang/Object;F)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class EquipOffsetAdapter extends AdviceAdapter {
        EquipOffsetAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 1);
            super.visitVarInsn(ALOAD, 2);
            super.visitVarInsn(FLOAD, 3);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchEquipOffset", "(Ljava/lang/Object;Ljava/lang/Object;F)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class SkyColorTopAdapter extends AdviceAdapter {
        SkyColorTopAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ILOAD, 1);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "getCustomSkyTopColor", "(I)I", false);
            super.visitVarInsn(ISTORE, 1);
        }
    }

    private static final class SkyColorGlowAdapter extends AdviceAdapter {
        SkyColorGlowAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ILOAD, 3);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "getCustomSkyBottomColor", "(I)I", false);
            super.visitVarInsn(ISTORE, 3);
        }
    }

    private static final class SkyStateUpdateAdapter extends AdviceAdapter {
        SkyStateUpdateAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodExit(int opcode) {
            if (opcode == RETURN) {
                super.visitVarInsn(ALOAD, 4);
                super.visitInsn(DUP);
                super.visitFieldInsn(GETFIELD, "net/minecraft/class_12076", "field_63097", "I");
                super.visitMethodInsn(INVOKESTATIC, BRIDGE, "getCustomSkyTopColor", "(I)I", false);
                super.visitFieldInsn(PUTFIELD, "net/minecraft/class_12076", "field_63097", "I");
            }
        }
    }

    private static final class ChatSendAdapter extends AdviceAdapter {
        ChatSendAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 1);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchSendChatMessage", "(Ljava/lang/String;)Z", false);
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private static final class ChatReceiveAdapter extends AdviceAdapter {
        ChatReceiveAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 1);
            super.visitMethodInsn(INVOKESTATIC, BRIDGE, "dispatchReceiveChatMessage", "(Ljava/lang/Object;)V", false);
        }
    }

    private static final class HandledTooltipAdapter extends AdviceAdapter {
        HandledTooltipAdapter(MethodVisitor mv, int access, String name, String desc) {
            super(Opcodes.ASM9, mv, access, name, desc);
        }

        @Override
        protected void onMethodEnter() {
            super.visitVarInsn(ALOAD, 0);
            super.visitVarInsn(ALOAD, 1);
            super.visitVarInsn(ILOAD, 2);
            super.visitVarInsn(ILOAD, 3);
            super.visitMethodInsn(
                    INVOKESTATIC,
                    BRIDGE,
                    "dispatchDrawHandledTooltip",
                    "(Ljava/lang/Object;Ljava/lang/Object;II)Z",
                    false
            );
            Label cont = new Label();
            super.visitJumpInsn(IFEQ, cont);
            super.visitInsn(RETURN);
            super.visitLabel(cont);
        }
    }

    private record TypeHeader(boolean isInterface, String superName, String[] interfaces) {}

    private static final class HierarchyResolver {
        private static final String OBJECT = "java/lang/Object";
        private static final String[] EMPTY_INTERFACES = new String[0];

        private final ClassLoader targetLoader;
        private final Map<String, TypeHeader> cache = new HashMap<>();

        HierarchyResolver(
                ClassLoader targetLoader,
                String selfName,
                int selfAccess,
                String selfSuper,
                String[] selfInterfaces
        ) {
            this.targetLoader = targetLoader != null ? targetLoader : ClassLoader.getSystemClassLoader();
            cache.put(OBJECT, new TypeHeader(false, null, EMPTY_INTERFACES));
            if (selfName != null) {
                cache.put(
                        selfName,
                        new TypeHeader(
                                (selfAccess & Opcodes.ACC_INTERFACE) != 0,
                                selfSuper,
                                selfInterfaces != null ? selfInterfaces : EMPTY_INTERFACES
                        )
                );
            }
        }

        String commonSuperClass(String type1, String type2) {
            if (type1 == null || type2 == null) return OBJECT;
            if (type1.equals(type2)) return type1;
            if (OBJECT.equals(type1) || OBJECT.equals(type2)) return OBJECT;
            if (type1.startsWith("[") || type2.startsWith("[")) return OBJECT;

            TypeHeader h1 = resolve(type1);
            TypeHeader h2 = resolve(type2);
            if (h1 == null || h2 == null) return OBJECT;

            if (isAssignableFrom(type1, type2)) return type1;
            if (isAssignableFrom(type2, type1)) return type2;
            if (h1.isInterface() || h2.isInterface()) return OBJECT;

            String cur = h1.superName();
            while (cur != null && !OBJECT.equals(cur)) {
                if (isAssignableFrom(cur, type2)) {
                    return cur;
                }
                TypeHeader ch = resolve(cur);
                cur = ch != null ? ch.superName() : null;
            }
            return OBJECT;
        }

        private boolean isAssignableFrom(String superType, String subType) {
            if (superType.equals(subType) || OBJECT.equals(superType)) return true;
            Set<String> visited = new HashSet<>();
            ArrayDeque<String> queue = new ArrayDeque<>();
            queue.add(subType);
            while (!queue.isEmpty()) {
                String cur = queue.poll();
                if (!visited.add(cur)) continue;
                if (superType.equals(cur)) return true;
                TypeHeader header = resolve(cur);
                if (header == null) continue;
                if (header.superName() != null) {
                    queue.add(header.superName());
                }
                for (String iface : header.interfaces()) {
                    queue.add(iface);
                }
            }
            return false;
        }

        private TypeHeader resolve(String internalName) {
            if (internalName == null || internalName.startsWith("[")) return null;
            if (cache.containsKey(internalName)) {
                return cache.get(internalName);
            }
            TypeHeader header = null;
            String resource = internalName + ".class";
            try (InputStream is = openClassResource(resource)) {
                if (is != null) {
                    ClassReader cr = new ClassReader(is);
                    String[] ifaces = cr.getInterfaces();
                    header = new TypeHeader(
                            (cr.getAccess() & Opcodes.ACC_INTERFACE) != 0,
                            cr.getSuperName(),
                            ifaces != null ? ifaces : EMPTY_INTERFACES
                    );
                }
            } catch (Throwable ignored) {
                // Fall through to Class.forName fallback
            }

            if (header == null) {
                try {
                    Class<?> cls = Class.forName(internalName.replace('/', '.'), false, targetLoader);
                    Class<?> sup = cls.getSuperclass();
                    Class<?>[] ifaces = cls.getInterfaces();
                    String[] ifaceNames = ifaces.length == 0 ? EMPTY_INTERFACES : new String[ifaces.length];
                    for (int i = 0; i < ifaces.length; i++) {
                        ifaceNames[i] = ifaces[i].getName().replace('.', '/');
                    }
                    header = new TypeHeader(
                            cls.isInterface(),
                            sup != null ? sup.getName().replace('.', '/') : null,
                            ifaceNames
                    );
                } catch (Throwable ignored) {
                    header = null;
                }
            }

            cache.put(internalName, header);
            return header;
        }

        private InputStream openClassResource(String resource) {
            InputStream is = targetLoader.getResourceAsStream(resource);
            if (is != null) return is;
            is = ClassLoader.getSystemResourceAsStream(resource);
            if (is != null) return is;
            ClassLoader platform = ClassLoader.getPlatformClassLoader();
            return platform != null ? platform.getResourceAsStream(resource) : null;
        }
    }
}
