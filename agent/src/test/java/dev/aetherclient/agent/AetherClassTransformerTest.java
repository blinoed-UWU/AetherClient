package dev.aetherclient.agent;

import dev.aetherclient.agent.transformer.AetherClassTransformer;
import dev.aetherclient.bridge.AetherBridge;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.invoke.MethodHandles;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class AetherClassTransformerTest {

    @AfterEach
    void cleanup() {
        AetherBridge.clearHooks();
    }

    @Test
    void transformsAllMinecraft12111HooksWithoutVerifyErrorsAndDispatchesCorrectArgs() throws Exception {
        byte[] dummyTracy = emptyClass("net/minecraft/class_10219");
        byte[] dummyKeyInput = emptyClass("net/minecraft/class_11908");
        byte[] dummyCharInput = emptyClass("net/minecraft/class_11905");
        byte[] dummyMouseInput = emptyClass("net/minecraft/class_11910");

        byte[] windowRaw = classWithCounterMethod(
                "net/minecraft/class_1041",
                "method_15998",
                "(Lnet/minecraft/class_10219;)V"
        );
        byte[] keyboardRaw = keyboardClassWithKeyAndChar();
        byte[] mouseRaw = mouseClassWithThreeMethods();
        byte[] mcRaw = classWithCounterMethod(
                "net/minecraft/class_310",
                "method_1574",
                "()V"
        );

        ByteClassLoader loader = new ByteClassLoader(getClass().getClassLoader());
        loader.define("net.minecraft.class_10219", dummyTracy);
        loader.define("net.minecraft.class_11908", dummyKeyInput);
        loader.define("net.minecraft.class_11905", dummyCharInput);
        loader.define("net.minecraft.class_11910", dummyMouseInput);

        AetherClassTransformer transformer = new AetherClassTransformer();
        byte[] windowTx = transformer.transform(loader, "net/minecraft/class_1041", null, null, windowRaw);
        byte[] keyboardTx = transformer.transform(loader, "net/minecraft/class_309", null, null, keyboardRaw);
        byte[] mouseTx = transformer.transform(loader, "net/minecraft/class_312", null, null, mouseRaw);
        byte[] mcTx = transformer.transform(loader, "net/minecraft/class_310", null, null, mcRaw);

        assertNotNull(windowTx);
        assertNotNull(keyboardTx);
        assertNotNull(mouseTx);
        assertNotNull(mcTx);

        // Second transform pass must be a strict idempotent no-op (returns null)
        assertNull(transformer.transform(loader, "net/minecraft/class_1041", null, null, windowTx));
        assertNull(transformer.transform(loader, "net/minecraft/class_309", null, null, keyboardTx));
        assertNull(transformer.transform(loader, "net/minecraft/class_312", null, null, mouseTx));
        assertNull(transformer.transform(loader, "net/minecraft/class_310", null, null, mcTx));

        verifyBytecode(windowTx, loader);
        verifyBytecode(keyboardTx, loader);
        verifyBytecode(mouseTx, loader);
        verifyBytecode(mcTx, loader);

        Class<?> winCls = loader.define("net.minecraft.class_1041", windowTx);
        Class<?> kbCls = loader.define("net.minecraft.class_309", keyboardTx);
        Class<?> msCls = loader.define("net.minecraft.class_312", mouseTx);
        Class<?> mcCls = loader.define("net.minecraft.class_310", mcTx);

        AtomicBoolean frameTickArg = new AtomicBoolean(false);
        AtomicInteger frameCalls = new AtomicInteger(0);
        AtomicBoolean cancelNext = new AtomicBoolean(true);
        AtomicInteger keyActionSeen = new AtomicInteger(-1);
        AtomicInteger charCalls = new AtomicInteger(0);
        AtomicReference<Double> cursorXSeen = new AtomicReference<>(0.0);
        AtomicReference<Double> cursorYSeen = new AtomicReference<>(0.0);
        AtomicInteger tickCalls = new AtomicInteger(0);

        AetherBridge.registerHooks(
                (rtc, tick) -> {
                    frameCalls.incrementAndGet();
                    frameTickArg.set(tick);
                },
                (dc, rtc) -> {},
                mc -> tickCalls.incrementAndGet(),
                (win, action, keyInput) -> {
                    keyActionSeen.set(action);
                    return cancelNext.get();
                },
                (win, mouseInput, action) -> cancelNext.get(),
                (win, x, y) -> {
                    cursorXSeen.set(x);
                    cursorYSeen.set(y);
                },
                (win, h, v) -> cancelNext.get(),
                (win, charInput) -> {
                    charCalls.incrementAndGet();
                    return cancelNext.get();
                }
        );

        Object tracy = loader.loadClass("net.minecraft.class_10219").getConstructor().newInstance();
        Object win = winCls.getConstructor().newInstance();
        winCls.getMethod("method_15998", tracy.getClass()).invoke(win, tracy);
        assertEquals(1, frameCalls.get());
        assertTrue(frameTickArg.get());

        Object ki = loader.loadClass("net.minecraft.class_11908").getConstructor().newInstance();
        Object ci = loader.loadClass("net.minecraft.class_11905").getConstructor().newInstance();
        Object kb = kbCls.getConstructor().newInstance();
        kbCls.getMethod("method_1466", long.class, int.class, ki.getClass()).invoke(kb, 99L, 1, ki);
        kbCls.getMethod("method_1457", long.class, ci.getClass()).invoke(kb, 99L, ci);
        assertEquals(1, keyActionSeen.get());
        assertEquals(1, charCalls.get());
        assertEquals(0, kbCls.getField("calls").getInt(kb), "Cancelled key and char events should short-circuit body");

        cancelNext.set(false);
        kbCls.getMethod("method_1466", long.class, int.class, ki.getClass()).invoke(kb, 99L, 0, ki);
        kbCls.getMethod("method_1457", long.class, ci.getClass()).invoke(kb, 99L, ci);
        assertEquals(2, kbCls.getField("calls").getInt(kb), "Uncancelled key and char events should run body");

        Object mi = loader.loadClass("net.minecraft.class_11910").getConstructor().newInstance();
        Object ms = msCls.getConstructor().newInstance();
        msCls.getMethod("method_1600", long.class, double.class, double.class).invoke(ms, 7L, 320.5, 180.25);
        assertEquals(320.5, cursorXSeen.get(), 0.0001);
        assertEquals(180.25, cursorYSeen.get(), 0.0001);
        msCls.getMethod("method_1601", long.class, mi.getClass(), int.class).invoke(ms, 7L, mi, 1);
        msCls.getMethod("method_1598", long.class, double.class, double.class).invoke(ms, 7L, 0.0, -1.0);
        assertEquals(3, msCls.getField("calls").getInt(ms));

        cancelNext.set(true);
        msCls.getMethod("method_1601", long.class, mi.getClass(), int.class).invoke(ms, 7L, mi, 1);
        msCls.getMethod("method_1598", long.class, double.class, double.class).invoke(ms, 7L, 0.0, -1.0);
        assertEquals(3, msCls.getField("calls").getInt(ms), "Cancelled mouse events should short-circuit body");

        Object mc = mcCls.getConstructor().newInstance();
        mcCls.getMethod("method_1574").invoke(mc);
        assertEquals(1, tickCalls.get());
    }

    @Test
    void transformsItemPhysicsCameraFovChatAndTooltipHooks() throws Exception {
        byte[] dummyCam = emptyClass("net/minecraft/class_4184");
        byte[] dummyMat = emptyClass("net/minecraft/class_4587");
        byte[] dummyState = emptyClass("net/minecraft/class_10039");
        byte[] dummyCmd = emptyClass("net/minecraft/class_11659");
        byte[] dummyCamState = emptyClass("net/minecraft/class_12075");
        byte[] dummyCtx = emptyClass("net/minecraft/class_332");

        byte[] gameRendererRaw = classWithFloatReturnMethod(
                "net/minecraft/class_757",
                "method_3196",
                "(Lnet/minecraft/class_4184;FZ)F",
                70.0f
        );
        byte[] itemRendererRaw = classWithCounterMethod(
                "net/minecraft/class_916",
                "method_3996",
                "(Lnet/minecraft/class_10039;Lnet/minecraft/class_4587;Lnet/minecraft/class_11659;Lnet/minecraft/class_12075;)V"
        );
        byte[] chatScreenRaw = classWithCounterMethod(
                "net/minecraft/class_408",
                "method_44056",
                "(Ljava/lang/String;Z)V"
        );
        byte[] handledRaw = classWithCounterMethod(
                "net/minecraft/class_465",
                "method_2380",
                "(Lnet/minecraft/class_332;II)V"
        );

        ByteClassLoader loader = new ByteClassLoader(getClass().getClassLoader());
        loader.define("net.minecraft.class_4184", dummyCam);
        loader.define("net.minecraft.class_4587", dummyMat);
        loader.define("net.minecraft.class_10039", dummyState);
        loader.define("net.minecraft.class_11659", dummyCmd);
        loader.define("net.minecraft.class_12075", dummyCamState);
        loader.define("net.minecraft.class_332", dummyCtx);

        AetherClassTransformer transformer = new AetherClassTransformer();
        byte[] grTx = transformer.transform(loader, "net/minecraft/class_757", null, null, gameRendererRaw);
        byte[] itemTx = transformer.transform(loader, "net/minecraft/class_916", null, null, itemRendererRaw);
        byte[] chatTx = transformer.transform(loader, "net/minecraft/class_408", null, null, chatScreenRaw);
        byte[] handledTx = transformer.transform(loader, "net/minecraft/class_465", null, null, handledRaw);

        assertNotNull(grTx);
        assertNotNull(itemTx);
        assertNotNull(chatTx);
        assertNotNull(handledTx);
        assertNull(transformer.transform(loader, "net/minecraft/class_757", null, null, grTx));
        assertNull(transformer.transform(loader, "net/minecraft/class_916", null, null, itemTx));

        verifyBytecode(grTx, loader);
        verifyBytecode(itemTx, loader);
        verifyBytecode(chatTx, loader);
        verifyBytecode(handledTx, loader);

        Class<?> grCls = loader.define("net.minecraft.class_757", grTx);
        Class<?> itemCls = loader.define("net.minecraft.class_916", itemTx);
        Class<?> chatCls = loader.define("net.minecraft.class_408", chatTx);
        Class<?> handledCls = loader.define("net.minecraft.class_465", handledTx);

        AetherBridge.registerCameraHooks((fov, td, ch) -> fov * 0.25f, null, null, null, null);
        Object gr = grCls.getConstructor().newInstance();
        Object cam = loader.loadClass("net.minecraft.class_4184").getConstructor().newInstance();
        float modifiedFov = (float) grCls.getMethod("method_3196", cam.getClass(), float.class, boolean.class)
                .invoke(gr, cam, 0.5f, true);
        assertEquals(17.5f, modifiedFov, 0.001f);
        assertEquals(17.5f, AetherBridge.getLastEffectiveFov(), 0.001f);

        AtomicInteger enterCalls = new AtomicInteger(0);
        AtomicInteger exitCalls = new AtomicInteger(0);
        AetherBridge.registerWorldHooks(null, null, null, new AetherBridge.ItemPhysicsHook() {
            @Override
            public boolean onItemEntityRenderEnter(Object state, Object mat) {
                enterCalls.incrementAndGet();
                return true;
            }

            @Override
            public void onItemEntityRenderExit(Object mat) {
                exitCalls.incrementAndGet();
            }
        });
        Object itemR = itemCls.getConstructor().newInstance();
        itemCls.getMethod(
                "method_3996",
                loader.loadClass("net.minecraft.class_10039"),
                loader.loadClass("net.minecraft.class_4587"),
                loader.loadClass("net.minecraft.class_11659"),
                loader.loadClass("net.minecraft.class_12075")
        ).invoke(
                itemR,
                loader.loadClass("net.minecraft.class_10039").getConstructor().newInstance(),
                loader.loadClass("net.minecraft.class_4587").getConstructor().newInstance(),
                loader.loadClass("net.minecraft.class_11659").getConstructor().newInstance(),
                loader.loadClass("net.minecraft.class_12075").getConstructor().newInstance()
        );
        assertEquals(1, enterCalls.get());
        assertEquals(1, exitCalls.get());
        assertEquals(1, itemCls.getField("calls").getInt(itemR));

        AetherBridge.registerChatHooks(msg -> msg.startsWith("."), null);
        Object chat = chatCls.getConstructor().newInstance();
        chatCls.getMethod("method_44056", String.class, boolean.class).invoke(chat, ".wp list", true);
        assertEquals(0, chatCls.getField("calls").getInt(chat), "Dot command must be cancelled");
        chatCls.getMethod("method_44056", String.class, boolean.class).invoke(chat, "hello", true);
        assertEquals(1, chatCls.getField("calls").getInt(chat), "Normal chat must pass through");

        AtomicBoolean tooltipDrawn = new AtomicBoolean(false);
        AetherBridge.registerOverlayHooks(null, null, (scr, ctx, x, y) -> {
            tooltipDrawn.set(true);
            return true;
        });
        Object handled = handledCls.getConstructor().newInstance();
        handledCls.getMethod("method_2380", loader.loadClass("net.minecraft.class_332"), int.class, int.class)
                .invoke(handled, loader.loadClass("net.minecraft.class_332").getConstructor().newInstance(), 10, 20);
        assertTrue(tooltipDrawn.get());
        assertEquals(0, handledCls.getField("calls").getInt(handled));
    }

    @Test
    void fireOverlayAndItemPhysicsPopMatrixStackOnAthrow() throws Exception {
        byte[] dummyMat = emptyClass("net/minecraft/class_4587");
        byte[] dummyVcp = emptyClass("net/minecraft/class_4597");
        byte[] dummySprite = emptyClass("net/minecraft/class_1058");
        byte[] dummyState = emptyClass("net/minecraft/class_10039");
        byte[] dummyCmd = emptyClass("net/minecraft/class_11659");
        byte[] dummyCamState = emptyClass("net/minecraft/class_12075");

        byte[] overlayRaw = classWithThrowingMethod(
                "net/minecraft/class_4603",
                "method_23070",
                "(Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;Lnet/minecraft/class_1058;)V",
                true
        );
        byte[] itemRaw = classWithThrowingMethod(
                "net/minecraft/class_916",
                "method_3996",
                "(Lnet/minecraft/class_10039;Lnet/minecraft/class_4587;Lnet/minecraft/class_11659;Lnet/minecraft/class_12075;)V",
                false
        );

        ByteClassLoader loader = new ByteClassLoader(getClass().getClassLoader());
        loader.define("net.minecraft.class_4587", dummyMat);
        loader.define("net.minecraft.class_4597", dummyVcp);
        loader.define("net.minecraft.class_1058", dummySprite);
        loader.define("net.minecraft.class_10039", dummyState);
        loader.define("net.minecraft.class_11659", dummyCmd);
        loader.define("net.minecraft.class_12075", dummyCamState);

        AetherClassTransformer transformer = new AetherClassTransformer();
        byte[] overlayTx = transformer.transform(loader, "net/minecraft/class_4603", null, null, overlayRaw);
        byte[] itemTx = transformer.transform(loader, "net/minecraft/class_916", null, null, itemRaw);
        assertNotNull(overlayTx);
        assertNotNull(itemTx);
        verifyBytecode(overlayTx, loader);
        verifyBytecode(itemTx, loader);

        Class<?> overlayCls = loader.define("net.minecraft.class_4603", overlayTx);
        Class<?> itemCls = loader.define("net.minecraft.class_916", itemTx);

        AtomicInteger fireEnter = new AtomicInteger(0);
        AtomicInteger fireExit = new AtomicInteger(0);
        AetherBridge.registerOverlayHooks(null, new AetherBridge.FireOverlayHook() {
            @Override
            public int onFireOverlayEnter(Object matrixStack) {
                fireEnter.incrementAndGet();
                return 2;
            }

            @Override
            public void onFireOverlayExit(Object matrixStack) {
                fireExit.incrementAndGet();
            }
        }, null);

        boolean threwFire = false;
        try {
            overlayCls.getMethod(
                    "method_23070",
                    loader.loadClass("net.minecraft.class_4587"),
                    loader.loadClass("net.minecraft.class_4597"),
                    loader.loadClass("net.minecraft.class_1058")
            ).invoke(
                    null,
                    loader.loadClass("net.minecraft.class_4587").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_4597").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_1058").getConstructor().newInstance()
            );
        } catch (java.lang.reflect.InvocationTargetException expected) {
            threwFire = expected.getCause() instanceof IllegalStateException;
        }
        assertTrue(threwFire, "Transformed fire overlay should rethrow original exception");
        assertEquals(1, fireEnter.get());
        assertEquals(1, fireExit.get(), "FireOverlayAdapter must pop MatrixStack on ATHROW");

        AtomicInteger itemEnter = new AtomicInteger(0);
        AtomicInteger itemExit = new AtomicInteger(0);
        AetherBridge.registerWorldHooks(null, null, null, new AetherBridge.ItemPhysicsHook() {
            @Override
            public boolean onItemEntityRenderEnter(Object state, Object mat) {
                itemEnter.incrementAndGet();
                return true;
            }

            @Override
            public void onItemEntityRenderExit(Object mat) {
                itemExit.incrementAndGet();
            }
        });

        boolean threwItem = false;
        Object itemObj = itemCls.getConstructor().newInstance();
        try {
            itemCls.getMethod(
                    "method_3996",
                    loader.loadClass("net.minecraft.class_10039"),
                    loader.loadClass("net.minecraft.class_4587"),
                    loader.loadClass("net.minecraft.class_11659"),
                    loader.loadClass("net.minecraft.class_12075")
            ).invoke(
                    itemObj,
                    loader.loadClass("net.minecraft.class_10039").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_4587").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_11659").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_12075").getConstructor().newInstance()
            );
        } catch (java.lang.reflect.InvocationTargetException expected) {
            threwItem = expected.getCause() instanceof IllegalStateException;
        }
        assertTrue(threwItem, "Transformed item renderer should rethrow original exception");
        assertEquals(1, itemEnter.get());
        assertEquals(1, itemExit.get(), "ItemPhysicsAdapter must pop MatrixStack on ATHROW");
    }

    @Test
    void fireOverlayAndItemPhysicsPopMatrixStackOnCalleeException() throws Exception {
        byte[] dummyMat = emptyClass("net/minecraft/class_4587");
        byte[] dummyVcp = emptyClass("net/minecraft/class_4597");
        byte[] dummySprite = emptyClass("net/minecraft/class_1058");
        byte[] dummyState = emptyClass("net/minecraft/class_10039");
        byte[] dummyCmd = emptyClass("net/minecraft/class_11659");
        byte[] dummyCamState = emptyClass("net/minecraft/class_12075");

        byte[] overlayRaw = classCallingThrowingCallee(
                "net/minecraft/class_4603",
                "method_23070",
                "(Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;Lnet/minecraft/class_1058;)V",
                true
        );
        byte[] itemRaw = classCallingThrowingCallee(
                "net/minecraft/class_916",
                "method_3996",
                "(Lnet/minecraft/class_10039;Lnet/minecraft/class_4587;Lnet/minecraft/class_11659;Lnet/minecraft/class_12075;)V",
                false
        );

        ByteClassLoader loader = new ByteClassLoader(getClass().getClassLoader());
        loader.define("net.minecraft.class_4587", dummyMat);
        loader.define("net.minecraft.class_4597", dummyVcp);
        loader.define("net.minecraft.class_1058", dummySprite);
        loader.define("net.minecraft.class_10039", dummyState);
        loader.define("net.minecraft.class_11659", dummyCmd);
        loader.define("net.minecraft.class_12075", dummyCamState);

        AetherClassTransformer transformer = new AetherClassTransformer();
        byte[] overlayTx = transformer.transform(loader, "net/minecraft/class_4603", null, null, overlayRaw);
        byte[] itemTx = transformer.transform(loader, "net/minecraft/class_916", null, null, itemRaw);
        assertNotNull(overlayTx);
        assertNotNull(itemTx);
        verifyBytecode(overlayTx, loader);
        verifyBytecode(itemTx, loader);

        Class<?> overlayCls = loader.define("net.minecraft.class_4603", overlayTx);
        Class<?> itemCls = loader.define("net.minecraft.class_916", itemTx);

        AtomicInteger fireExit = new AtomicInteger(0);
        AetherBridge.registerOverlayHooks(null, new AetherBridge.FireOverlayHook() {
            @Override
            public int onFireOverlayEnter(Object matrixStack) {
                return 2;
            }

            @Override
            public void onFireOverlayExit(Object matrixStack) {
                fireExit.incrementAndGet();
            }
        }, null);

        boolean threwFire = false;
        try {
            overlayCls.getMethod(
                    "method_23070",
                    loader.loadClass("net.minecraft.class_4587"),
                    loader.loadClass("net.minecraft.class_4597"),
                    loader.loadClass("net.minecraft.class_1058")
            ).invoke(
                    null,
                    loader.loadClass("net.minecraft.class_4587").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_4597").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_1058").getConstructor().newInstance()
            );
        } catch (java.lang.reflect.InvocationTargetException expected) {
            threwFire = expected.getCause() instanceof RuntimeException;
        }
        assertTrue(threwFire);
        assertEquals(1, fireExit.get(), "FireOverlayAdapter must pop MatrixStack when a callee throws");

        AtomicInteger itemExit = new AtomicInteger(0);
        AetherBridge.registerWorldHooks(null, null, null, new AetherBridge.ItemPhysicsHook() {
            @Override
            public boolean onItemEntityRenderEnter(Object state, Object mat) {
                return true;
            }

            @Override
            public void onItemEntityRenderExit(Object mat) {
                itemExit.incrementAndGet();
            }
        });

        boolean threwItem = false;
        Object itemObj = itemCls.getConstructor().newInstance();
        try {
            itemCls.getMethod(
                    "method_3996",
                    loader.loadClass("net.minecraft.class_10039"),
                    loader.loadClass("net.minecraft.class_4587"),
                    loader.loadClass("net.minecraft.class_11659"),
                    loader.loadClass("net.minecraft.class_12075")
            ).invoke(
                    itemObj,
                    loader.loadClass("net.minecraft.class_10039").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_4587").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_11659").getConstructor().newInstance(),
                    loader.loadClass("net.minecraft.class_12075").getConstructor().newInstance()
            );
        } catch (java.lang.reflect.InvocationTargetException expected) {
            threwItem = expected.getCause() instanceof RuntimeException;
        }
        assertTrue(threwItem);
        assertEquals(1, itemExit.get(), "ItemPhysicsAdapter must pop MatrixStack when a callee throws");
    }

    private static byte[] classCallingThrowingCallee(String internalName, String methodName, String desc, boolean isStatic) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor boom = cw.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "boomCallee", "()V", null, null);
        boom.visitCode();
        boom.visitTypeInsn(Opcodes.NEW, "java/lang/RuntimeException");
        boom.visitInsn(Opcodes.DUP);
        boom.visitLdcInsn("callee boom");
        boom.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/RuntimeException", "<init>", "(Ljava/lang/String;)V", false);
        boom.visitInsn(Opcodes.ATHROW);
        boom.visitMaxs(0, 0);
        boom.visitEnd();

        int access = Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0);
        MethodVisitor mv = cw.visitMethod(access, methodName, desc, null, null);
        mv.visitCode();
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, internalName, "boomCallee", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void transformsRealMinecraft12111IntermediaryJarCleanly() throws Exception {
        Path loomRoot = Path.of(System.getProperty("user.home"), ".gradle", "caches", "fabric-loom", "minecraftMaven",
                "net", "minecraft", "minecraft-merged-intermediary");
        Assumptions.assumeTrue(Files.isDirectory(loomRoot), "Loom cache not present; skipping real MC jar verification");

        Path mcJar = null;
        try (var stream = Files.walk(loomRoot, 3)) {
            mcJar = stream.filter(p -> p.getFileName().toString().endsWith("build.4-v2.jar")
                    && p.getFileName().toString().startsWith("minecraft-merged-intermediary-1.21.11")).findFirst().orElse(null);
        }
        Assumptions.assumeTrue(mcJar != null && Files.isRegularFile(mcJar), "MC 1.21.11 build.4 intermediary jar not found");

        List<URL> classpathUrls = new ArrayList<>();
        classpathUrls.add(mcJar.toUri().toURL());
        boolean hasRuntimeDeps = false;
        Path freesmLibs = Path.of(System.getProperty("user.home"), ".local", "share", "FreesmLauncher", "libraries");
        if (Files.isDirectory(freesmLibs)) {
            try (var stream = Files.walk(freesmLibs)) {
                List<Path> depJars = stream.filter(p -> p.toString().endsWith(".jar")).toList();
                for (Path dep : depJars) {
                    classpathUrls.add(dep.toUri().toURL());
                }
                hasRuntimeDeps = !depJars.isEmpty();
            }
        }
        URL[] urlArray = classpathUrls.toArray(URL[]::new);

        AetherClassTransformer transformer = new AetherClassTransformer();
        try (URLClassLoader mcLoader = new URLClassLoader(urlArray, getClass().getClassLoader());
             JarFile jar = new JarFile(mcJar.toFile())) {
            for (String internalName : AetherClassTransformer.TARGETS) {
                JarEntry entry = jar.getJarEntry(internalName + ".class");
                assertNotNull(entry, "Target class missing from MC 1.21.11 jar: " + internalName);
                byte[] raw;
                try (InputStream is = jar.getInputStream(entry)) {
                    raw = is.readAllBytes();
                }
                byte[] tx = transformer.transform(mcLoader, internalName, null, null, raw);
                assertNotNull(tx, "Hook failed to match any method in real MC 1.21.11 class: " + internalName);
                assertNull(transformer.transform(mcLoader, internalName, null, null, tx),
                        "Second transform pass was not idempotent for: " + internalName);

                // Full ASM dataflow/frame verification against real MC 1.21.11 class hierarchy
                verifyBytecode(tx, mcLoader);
                assertHasAnyBridgeCall(tx, internalName);

                // Also link through HotSpot's C++ bytecode verifier when runtime dependency jars are present
                if (hasRuntimeDeps) {
                    String binaryName = internalName.replace('/', '.');
                    try (URLClassLoader hotspotVerifierLoader = new URLClassLoader(urlArray, getClass().getClassLoader()) {
                        @Override
                        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                            if (binaryName.equals(name)) {
                                Class<?> loaded = findLoadedClass(name);
                                if (loaded == null) {
                                    loaded = defineClass(name, tx, 0, tx.length);
                                }
                                if (resolve) {
                                    resolveClass(loaded);
                                }
                                return loaded;
                            }
                            return super.loadClass(name, resolve);
                        }
                    }) {
                        Class<?> defined = hotspotVerifierLoader.loadClass(binaryName);
                        MethodHandles.privateLookupIn(defined, MethodHandles.lookup());
                    }
                }
            }
        }
    }

    private static void assertHasAnyBridgeCall(byte[] bytes, String internalName) {
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, 0);
        for (MethodNode mn : cn.methods) {
            for (AbstractInsnNode insn : mn.instructions) {
                if (insn instanceof MethodInsnNode min && "dev/aetherclient/bridge/AetherBridge".equals(min.owner)) {
                    return;
                }
            }
        }
        fail("No AetherBridge call injected into " + internalName);
    }

    private static void verifyBytecode(byte[] bytes, ClassLoader loader) {
        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(bytes), loader, false, new PrintWriter(sw));
        assertTrue(sw.toString().isEmpty(), "ASM CheckClassAdapter reported errors:\n" + sw);
    }

    private static byte[] emptyClass(String internalName) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] classWithFloatReturnMethod(String internalName, String methodName, String desc, float ret) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, methodName, desc, null, null);
        mv.visitCode();
        mv.visitLdcInsn(ret);
        mv.visitInsn(Opcodes.FRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] classWithThrowingMethod(String internalName, String methodName, String desc, boolean isStatic) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);

        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        int access = Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0);
        MethodVisitor mv = cw.visitMethod(access, methodName, desc, null, null);
        mv.visitCode();
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
        mv.visitInsn(Opcodes.DUP);
        mv.visitLdcInsn("synthetic failure");
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "(Ljava/lang/String;)V", false);
        mv.visitInsn(Opcodes.ATHROW);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] classWithCounterMethod(String internalName, String methodName, String desc) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PUBLIC, "calls", "I", null, 0).visitEnd();

        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, methodName, desc, null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitInsn(Opcodes.DUP);
        mv.visitFieldInsn(Opcodes.GETFIELD, internalName, "calls", "I");
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IADD);
        mv.visitFieldInsn(Opcodes.PUTFIELD, internalName, "calls", "I");
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] mouseClassWithThreeMethods() {
        String name = "net/minecraft/class_312";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PUBLIC, "calls", "I", null, 0).visitEnd();

        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        String[][] methods = {
                {"method_1601", "(JLnet/minecraft/class_11910;I)V"},
                {"method_1600", "(JDD)V"},
                {"method_1598", "(JDD)V"}
        };
        for (String[] m : methods) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, m[0], m[1], null, null);
            mv.visitCode();
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitInsn(Opcodes.DUP);
            mv.visitFieldInsn(Opcodes.GETFIELD, name, "calls", "I");
            mv.visitInsn(Opcodes.ICONST_1);
            mv.visitInsn(Opcodes.IADD);
            mv.visitFieldInsn(Opcodes.PUTFIELD, name, "calls", "I");
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] keyboardClassWithKeyAndChar() {
        String name = "net/minecraft/class_309";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PUBLIC, "calls", "I", null, 0).visitEnd();

        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        String[][] methods = {
                {"method_1466", "(JILnet/minecraft/class_11908;)V"},
                {"method_1457", "(JLnet/minecraft/class_11905;)V"}
        };
        for (String[] m : methods) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, m[0], m[1], null, null);
            mv.visitCode();
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitInsn(Opcodes.DUP);
            mv.visitFieldInsn(Opcodes.GETFIELD, name, "calls", "I");
            mv.visitInsn(Opcodes.ICONST_1);
            mv.visitInsn(Opcodes.IADD);
            mv.visitFieldInsn(Opcodes.PUTFIELD, name, "calls", "I");
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static final class ByteClassLoader extends ClassLoader {
        ByteClassLoader(ClassLoader parent) {
            super(parent);
        }

        Class<?> define(String binaryName, byte[] bytes) {
            return defineClass(binaryName, bytes, 0, bytes.length);
        }
    }
}
