package dev.aetherclient.agent;

import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Dynamic & premain Java agent entrypoint for Minecraft 1.21.11 Fabric.
 * Uses only JDK classes and separates the permanent LWJGL NanoVG native loader from
 * the reloadable Aether client classloader so unload -> re-inject cycles never violate
 * HotSpot's single-classloader native library rule.
 * Client initialization is deferred onto Minecraft's render thread via AetherBridge.
 */
public final class AetherAgentMain {
    private static final String MC_INTERMEDIARY_CLASS = "net.minecraft.class_310";
    private static final Set<String> REQUIRED_HOOK_CLASSES = Set.of(
            "net.minecraft.class_1041",
            "net.minecraft.class_310"
    );
    private static final Set<String> HOOK_CLASS_NAMES = Set.of(
            "net.minecraft.class_1041",
            "net.minecraft.class_309",
            "net.minecraft.class_312",
            "net.minecraft.class_310",
            "net.minecraft.class_757",
            "net.minecraft.class_742",
            "net.minecraft.class_1297",
            "net.minecraft.class_1309",
            "net.minecraft.class_4184",
            "net.minecraft.class_1937",
            "net.minecraft.class_4603",
            "net.minecraft.class_329",
            "net.minecraft.class_337",
            "net.minecraft.class_355",
            "net.minecraft.class_897",
            "net.minecraft.class_761",
            "net.minecraft.class_916",
            "net.minecraft.class_759",
            "net.minecraft.class_9975",
            "net.minecraft.class_408",
            "net.minecraft.class_338",
            "net.minecraft.class_465"
    );

    private static final Object LOCK = new Object();
    private static final AtomicLong SESSION_GENERATION = new AtomicLong(0L);

    private static volatile Path extractedDir;
    private static volatile boolean shutdownHookRegistered = false;
    private static volatile URLClassLoader nanovgLoader;
    private static volatile URLClassLoader activeClientLoader;
    private static volatile URLClassLoader activeAsmLoader;
    private static volatile Instrumentation savedInstrumentation;
    private static volatile ClassFileTransformer activeTransformer;
    private static volatile boolean prebootInProgress = false;

    private AetherAgentMain() {}

    public static void premain(String agentArgs, Instrumentation inst) {
        savedInstrumentation = inst;
        System.clearProperty("aether.agent.lastError");
        System.setProperty("aether.agent.loaded", "true");
        try {
            synchronized (LOCK) {
                Class<?> mcClass = findMinecraftClass(inst);
                if (mcClass != null) {
                    attachLocked(agentArgs, inst, mcClass);
                    return;
                }
                prebootInProgress = true;
                Path workDir = ensureExtractedPayloads(agentArgs);
                Class<?> bridgeClass = ensureBridgeAndTransformer(inst, workDir);

                Thread bootThread = new Thread(() -> {
                    long deadlineNanos = System.nanoTime() + TimeUnit.MINUTES.toNanos(3);
                    try {
                        while (System.nanoTime() < deadlineNanos) {
                            try {
                                Class<?> loadedMc = findMinecraftClass(inst);
                                if (loadedMc != null) {
                                    synchronized (LOCK) {
                                        scheduleClientBootLocked(agentArgs, loadedMc.getClassLoader(), workDir, bridgeClass);
                                    }
                                    return;
                                }
                                Thread.sleep(150L);
                            } catch (InterruptedException ie) {
                                Thread.currentThread().interrupt();
                                return;
                            } catch (Throwable t) {
                                recordLastError(t);
                                System.err.println("[AetherAgent] Deferred premain bootstrap failed:");
                                t.printStackTrace(System.err);
                                return;
                            }
                        }
                        System.err.println("[AetherAgent] Timed out waiting for net.minecraft.class_310 during premain");
                    } finally {
                        prebootInProgress = false;
                    }
                }, "Aether-PreBoot");
                bootThread.setDaemon(true);
                bootThread.start();
            }
        } catch (Throwable t) {
            prebootInProgress = false;
            recordLastError(t);
            t.printStackTrace(System.err);
            throw new RuntimeException("AetherAgent premain setup failed: " + t.getMessage(), t);
        }
    }

    public static void agentmain(String agentArgs, Instrumentation inst) {
        savedInstrumentation = inst;
        System.clearProperty("aether.agent.lastError");
        System.setProperty("aether.agent.loaded", "true");
        try {
            synchronized (LOCK) {
                if (prebootInProgress) {
                    return;
                }
                Class<?> mcClass = findMinecraftClass(inst);
                if (mcClass == null) {
                    throw new IllegalStateException("Minecraft 1.21.11 class_310 is not loaded in target JVM");
                }
                attachLocked(agentArgs, inst, mcClass);
            }
        } catch (Throwable t) {
            recordLastError(t);
            t.printStackTrace(System.err);
            throw new RuntimeException("AetherAgent injection failed: " + t.getMessage(), t);
        }
    }

    private static void attachLocked(String agentArgs, Instrumentation inst, Class<?> mcClass) throws Exception {
        Class<?> existingBridge = findBridgeClass();
        if (existingBridge != null && (boolean) existingBridge.getMethod("isInitialized").invoke(null)) {
            return;
        }
        Path workDir = ensureExtractedPayloads(agentArgs);
        Class<?> bridgeClass = ensureBridgeAndTransformer(inst, workDir);
        scheduleClientBootLocked(agentArgs, mcClass.getClassLoader(), workDir, bridgeClass);
    }

    private static Class<?> ensureBridgeAndTransformer(Instrumentation inst, Path workDir) throws Exception {
        Class<?> bridgeClass = findBridgeClass();
        if (bridgeClass == null) {
            Path bridgeJar = workDir.resolve("aether-bridge.jar");
            bridgeJar.toFile().deleteOnExit();
            inst.appendToBootstrapClassLoaderSearch(new JarFile(bridgeJar.toFile()));
            bridgeClass = Class.forName("dev.aetherclient.bridge.AetherBridge", true, null);
        }

        boolean alreadyTransformed = (boolean) bridgeClass.getMethod("areHooksTransformed").invoke(null);
        if (!alreadyTransformed) {
            installTransformer(inst, workDir);
            bridgeClass.getMethod("markHooksTransformed").invoke(null);
        }
        return bridgeClass;
    }

    /**
     * Loads the client classloader and defers AetherClientMain.bootstrap() onto Minecraft's
     * render thread (first Window.swapBuffers frame) so MinecraftClient.getInstance() and the
     * OpenGL context are guaranteed to exist without cross-thread races.
     */
    private static void scheduleClientBootLocked(
            String agentArgs,
            ClassLoader knotLoader,
            Path workDir,
            Class<?> bridgeClass
    ) throws Exception {
        boolean alreadyInit = (boolean) bridgeClass.getMethod("isInitialized").invoke(null);
        if (alreadyInit) {
            return;
        }

        // Keep LWJGL NanoVG + natives in a single JVM-lifetime classloader so unload -> re-inject works cleanly
        ClassLoader sharedNvg = loadSharedNanovgLoader();
        if (sharedNvg instanceof URLClassLoader ucl) {
            nanovgLoader = ucl;
        }
        if (nanovgLoader == null) {
            List<URL> nvgUrls = new ArrayList<>();
            nvgUrls.add(workDir.resolve("lwjgl-nanovg.jar").toUri().toURL());
            Path nativesDir = workDir.resolve("natives");
            if (Files.isDirectory(nativesDir)) {
                try (var stream = Files.list(nativesDir)) {
                    for (Path p : stream.filter(p -> p.toString().endsWith(".jar")).toList()) {
                        nvgUrls.add(p.toUri().toURL());
                    }
                }
            }
            nanovgLoader = new URLClassLoader(nvgUrls.toArray(URL[]::new), knotLoader);
            storeSharedNanovgLoader(nanovgLoader);
        }

        URLClassLoader prevClient = activeClientLoader;
        if (prevClient != null) {
            activeClientLoader = null;
            try {
                prevClient.close();
            } catch (IOException ignored) {}
        }

        URLClassLoader clientLoader = new URLClassLoader(
                new URL[]{workDir.resolve("aether-client.jar").toUri().toURL()},
                nanovgLoader
        );
        activeClientLoader = clientLoader;
        final long myGen = SESSION_GENERATION.incrementAndGet();
        bridgeClass.getMethod("setUnloadHandler", Runnable.class)
                .invoke(null, (Runnable) () -> onClientUnloaded(myGen));

        final String safeArgs = agentArgs == null ? "" : agentArgs;
        final Class<?> entry = Class.forName("dev.aetherclient.client.AetherClientMain", true, clientLoader);
        final Method bootstrapMethod = entry.getMethod("bootstrap", String.class);
        final AtomicBoolean booted = new AtomicBoolean(false);
        final AtomicBoolean fatalFailed = new AtomicBoolean(false);

        Class<?> frameHookIface = Class.forName("dev.aetherclient.bridge.AetherBridge$FrameRenderHook", true, null);
        Object deferredHook = Proxy.newProxyInstance(
                null,
                new Class<?>[]{frameHookIface},
                (proxy, method, args) -> {
                    if ("onFrameRender".equals(method.getName())
                            && !fatalFailed.get()
                            && booted.compareAndSet(false, true)) {
                        try {
                            bootstrapMethod.invoke(null, safeArgs);
                        } catch (Throwable t) {
                            fatalFailed.set(true);
                            recordLastError(t);
                            System.err.println("[AetherAgent] Render-thread bootstrap failed (halting retries):");
                            t.printStackTrace(System.err);
                        }
                    }
                    return null;
                }
        );
        bridgeClass.getMethod("setFrameRenderHook", frameHookIface).invoke(null, deferredHook);
    }

    private static void onClientUnloaded(long expectedGen) {
        Thread gcThread = new Thread(() -> {
            try {
                Thread.sleep(60L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            synchronized (LOCK) {
                if (SESSION_GENERATION.get() != expectedGen) {
                    return; // A newer attach/boot generation started before GC thread ran; abort teardown
                }
                Class<?> bridgeCheck = findBridgeClass();
                if (bridgeCheck != null) {
                    try {
                        if ((boolean) bridgeCheck.getMethod("isInitialized").invoke(null)) {
                            return; // Re-injected before GC thread ran; abort teardown
                        }
                    } catch (Throwable ignored) {}
                }

                // 1. Remove transformer and revert transformed bytecode back to clean vanilla
                Instrumentation inst = savedInstrumentation;
                ClassFileTransformer transformer = activeTransformer;
                if (inst != null && transformer != null) {
                    try {
                        inst.removeTransformer(transformer);
                    } catch (Throwable ignored) {}
                    activeTransformer = null;
                    try {
                        List<Class<?>> toRetransform = new ArrayList<>();
                        for (Class<?> cls : inst.getAllLoadedClasses()) {
                            if (HOOK_CLASS_NAMES.contains(cls.getName()) && inst.isModifiableClass(cls)) {
                                toRetransform.add(cls);
                            }
                        }
                        for (Class<?> cls : toRetransform) {
                            try {
                                inst.retransformClasses(cls);
                            } catch (Throwable clsErr) {
                                System.err.println("[AetherAgent] Unhook retransform failed for " + cls.getName() + ": " + clsErr.getMessage());
                            }
                        }
                    } catch (Throwable t) {
                        System.err.println("[AetherAgent] Class retransformation on unhook failed: " + t.getMessage());
                    }
                }

                // 2. Reset bridge state
                Class<?> bridgeClass = findBridgeClass();
                if (bridgeClass != null) {
                    try {
                        bridgeClass.getMethod("markHooksTransformedReset").invoke(null);
                    } catch (Throwable ignored) {}
                }

                // 3. Close client and asm classloaders (keep nanovgLoader & extractedDir alive for safe re-inject)
                URLClassLoader prev = activeClientLoader;
                if (prev != null) {
                    activeClientLoader = null;
                    try {
                        prev.close();
                    } catch (IOException ignored) {}
                }

                URLClassLoader asm = activeAsmLoader;
                if (asm != null) {
                    activeAsmLoader = null;
                    try {
                        asm.close();
                    } catch (IOException ignored) {}
                }

                // 4. Wipe active client & agent properties
                try {
                    System.clearProperty("aether.client.active");
                    System.clearProperty("aether.agent.loaded");
                } catch (Throwable ignored) {}
            }
            System.gc();
            System.gc();
        }, "Aether-UnloadGC");
        gcThread.setDaemon(true);
        gcThread.start();
    }

    private static Class<?> findMinecraftClass(Instrumentation inst) {
        for (Class<?> cls : inst.getAllLoadedClasses()) {
            if (MC_INTERMEDIARY_CLASS.equals(cls.getName())) {
                return cls;
            }
        }
        return null;
    }

    private static Class<?> findBridgeClass() {
        try {
            return Class.forName("dev.aetherclient.bridge.AetherBridge", true, null);
        } catch (ClassNotFoundException ignored) {
            return null;
        }
    }

    private static Path ensureExtractedPayloads(String agentArgs) throws IOException {
        if (extractedDir != null && Files.isDirectory(extractedDir)) {
            return extractedDir;
        }
        Path dir = Files.createTempDirectory("aether-agent-rt-");
        registerCleanupHook(dir);

        try {
            Path selfJarPath = resolveAgentJarPath(agentArgs);
            try (JarFile jar = new JarFile(selfJarPath.toFile())) {
                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    if (entry.isDirectory() || !entry.getName().startsWith("payload/")) continue;
                    String rel = entry.getName().substring("payload/".length());
                    Path out = dir.resolve(rel).normalize();
                    if (!out.startsWith(dir)) continue;
                    Files.createDirectories(out.getParent());
                    try (InputStream is = jar.getInputStream(entry)) {
                        Files.copy(is, out, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } catch (Exception e) {
            deleteRecursivelyQuietly(dir);
            throw new IOException("Failed to extract agent payloads", e);
        }

        extractedDir = dir;
        return dir;
    }

    private static Path resolveAgentJarPath(String agentArgs) throws Exception {
        if (agentArgs != null && !agentArgs.isBlank()) {
            for (String part : agentArgs.split(";")) {
                String trimmed = part.trim();
                if (trimmed.startsWith("jar=")) {
                    String raw = trimmed.substring("jar=".length()).trim();
                    if (!raw.isEmpty()) {
                        Path candidate = Path.of(raw).toAbsolutePath().normalize();
                        if (Files.isRegularFile(candidate)) {
                            return candidate;
                        }
                    }
                }
            }
        }
        return Path.of(AetherAgentMain.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    private static ClassLoader loadSharedNanovgLoader() {
        try {
            Class<?> loaderShim = Class.forName("dev.aetherclient.agent.AetherAgentLoader", false, ClassLoader.getSystemClassLoader());
            return (ClassLoader) loaderShim.getMethod("getSharedNanovgLoader").invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void storeSharedNanovgLoader(ClassLoader loader) {
        try {
            Class<?> loaderShim = Class.forName("dev.aetherclient.agent.AetherAgentLoader", false, ClassLoader.getSystemClassLoader());
            loaderShim.getMethod("setSharedNanovgLoader", ClassLoader.class).invoke(null, loader);
        } catch (Throwable ignored) {}
    }

    private static void recordLastError(Throwable t) {
        try {
            String msg = t.getClass().getSimpleName() + ": " + (t.getMessage() != null ? t.getMessage() : "init error");
            System.setProperty("aether.agent.lastError", msg);
        } catch (Throwable ignored) {}
    }

    private static void registerCleanupHook(Path dir) {
        if (shutdownHookRegistered) return;
        shutdownHookRegistered = true;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            URLClassLoader prev = activeClientLoader;
            if (prev != null) {
                try { prev.close(); } catch (IOException ignored) {}
            }
            URLClassLoader nvg = nanovgLoader;
            if (nvg != null) {
                try { nvg.close(); } catch (IOException ignored) {}
            }
            deleteRecursivelyQuietly(dir);
        }, "Aether-TempCleanup"));
    }

    private static void deleteRecursivelyQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {}
            });
        } catch (IOException ignored) {}
    }

    private static void installTransformer(Instrumentation inst, Path workDir) throws Exception {
        List<URL> urls = new ArrayList<>();
        urls.add(workDir.resolve("aether-transformer.jar").toUri().toURL());
        Path asmDir = workDir.resolve("asm");
        if (Files.isDirectory(asmDir)) {
            try (var stream = Files.list(asmDir)) {
                for (Path p : stream.filter(p -> p.toString().endsWith(".jar")).toList()) {
                    urls.add(p.toUri().toURL());
                }
            }
        }

        URLClassLoader asmLoader = new URLClassLoader(urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
        ClassFileTransformer transformer = null;
        List<Class<?>> transformedClasses = new ArrayList<>();
        try {
            Class<?> transformerClass = Class.forName(
                    "dev.aetherclient.agent.transformer.AetherClassTransformer",
                    true,
                    asmLoader
            );
            transformer = (ClassFileTransformer) transformerClass.getConstructor().newInstance();
            inst.addTransformer(transformer, true);

            List<Class<?>> toRetransform = new ArrayList<>();
            for (Class<?> cls : inst.getAllLoadedClasses()) {
                if (HOOK_CLASS_NAMES.contains(cls.getName()) && inst.isModifiableClass(cls)) {
                    toRetransform.add(cls);
                }
            }
            // Retransform required core classes first, then optional visual hooks one-by-one
            toRetransform.sort((a, b) -> {
                boolean aReq = REQUIRED_HOOK_CLASSES.contains(a.getName());
                boolean bReq = REQUIRED_HOOK_CLASSES.contains(b.getName());
                if (aReq != bReq) return aReq ? -1 : 1;
                return a.getName().compareTo(b.getName());
            });

            List<String> failedRequired = new ArrayList<>();
            int succeeded = 0;
            for (Class<?> cls : toRetransform) {
                try {
                    inst.retransformClasses(cls);
                    transformedClasses.add(cls);
                    succeeded++;
                } catch (Throwable clsErr) {
                    System.err.println("[AetherAgent] Failed to retransform " + cls.getName() + ": " + clsErr);
                    clsErr.printStackTrace(System.err);
                    if (REQUIRED_HOOK_CLASSES.contains(cls.getName())) {
                        failedRequired.add(
                                cls.getName() + " (" + clsErr.getClass().getSimpleName() + ": " + clsErr.getMessage() + ")"
                        );
                    }
                }
            }
            if (!failedRequired.isEmpty()) {
                throw new IllegalStateException("Required hook classes failed: " + String.join(", ", failedRequired));
            }
            System.out.println("[AetherAgent] Retransformed " + succeeded + "/" + toRetransform.size() + " Minecraft classes.");
            activeAsmLoader = asmLoader;
            activeTransformer = transformer;
        } catch (Throwable t) {
            if (transformer != null) {
                try {
                    inst.removeTransformer(transformer);
                } catch (Throwable ignored) {}
                // Revert any classes that were already transformed before the failure
                for (Class<?> cls : transformedClasses) {
                    try {
                        inst.retransformClasses(cls);
                    } catch (Throwable ignored) {}
                }
            }
            try {
                asmLoader.close();
            } catch (IOException ignored) {}
            throw t;
        }
    }
}
