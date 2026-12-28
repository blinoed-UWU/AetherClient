package dev.aetherclient.agent;

import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight JVM-lifetime Agent-Class / Premain-Class shim loaded by SystemClassLoader.
 * Delegates into an isolated URLClassLoader (parent = PlatformClassLoader) so hot-retrying
 * an updated aether-agent-<sha>.jar into an already-running JVM never reuses stale classes
 * cached in SystemClassLoader, while keeping the LWJGL NanoVG native classloader JVM-global.
 */
public final class AetherAgentLoader {
    private static final ConcurrentHashMap<String, URLClassLoader> RUNTIME_LOADERS = new ConcurrentHashMap<>();
    private static volatile ClassLoader sharedNanovgLoader;

    private AetherAgentLoader() {}

    public static void premain(String agentArgs, Instrumentation inst) {
        dispatch("premain", agentArgs, inst);
    }

    public static void agentmain(String agentArgs, Instrumentation inst) {
        dispatch("agentmain", agentArgs, inst);
    }

    public static ClassLoader getSharedNanovgLoader() {
        return sharedNanovgLoader;
    }

    public static void setSharedNanovgLoader(ClassLoader loader) {
        sharedNanovgLoader = loader;
    }

    private static void dispatch(String methodName, String agentArgs, Instrumentation inst) {
        try {
            Path jarPath = resolveJarPath(agentArgs);
            String key = buildCacheKey(jarPath);
            URLClassLoader runtimeLoader = RUNTIME_LOADERS.get(key);
            if (runtimeLoader == null) {
                String pathPrefix = jarPath.toString() + ":";
                for (var entry : RUNTIME_LOADERS.entrySet()) {
                    if (entry.getKey().startsWith(pathPrefix)) {
                        URLClassLoader stale = RUNTIME_LOADERS.remove(entry.getKey());
                        if (stale != null) {
                            try {
                                stale.close();
                            } catch (IOException ignored) {}
                        }
                    }
                }
                runtimeLoader = RUNTIME_LOADERS.computeIfAbsent(key, ignored -> {
                    try {
                        return new URLClassLoader(
                                new URL[]{jarPath.toUri().toURL()},
                                ClassLoader.getPlatformClassLoader()
                        );
                    } catch (Exception e) {
                        throw new IllegalStateException("Failed to create agent runtime loader for " + jarPath, e);
                    }
                });
            }

            Class<?> mainClass = Class.forName("dev.aetherclient.agent.AetherAgentMain", true, runtimeLoader);
            Method target = mainClass.getMethod(methodName, String.class, Instrumentation.class);
            target.invoke(null, agentArgs, inst);
        } catch (InvocationTargetException ite) {
            Throwable cause = ite.getCause() != null ? ite.getCause() : ite;
            recordLastError(cause);
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            if (cause instanceof Error err) {
                throw err;
            }
            throw new RuntimeException("AetherAgentLoader " + methodName + " failed: " + cause.getMessage(), cause);
        } catch (Throwable t) {
            recordLastError(t);
            if (t instanceof RuntimeException re) {
                throw re;
            }
            if (t instanceof Error err) {
                throw err;
            }
            throw new RuntimeException("AetherAgentLoader " + methodName + " failed: " + t.getMessage(), t);
        }
    }

    static Path resolveJarPath(String agentArgs) throws Exception {
        String argJar = extractOption(agentArgs, "jar");
        if (argJar != null && !argJar.isBlank()) {
            Path candidate = Path.of(argJar).toAbsolutePath().normalize();
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return Path.of(AetherAgentLoader.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toAbsolutePath()
                .normalize();
    }

    private static String extractOption(String agentArgs, String key) {
        if (agentArgs == null || agentArgs.isBlank()) {
            return null;
        }
        String prefix = key + "=";
        for (String part : agentArgs.split(";")) {
            String trimmed = part.trim();
            if (trimmed.startsWith(prefix)) {
                return trimmed.substring(prefix.length()).trim();
            }
        }
        return null;
    }

    private static String buildCacheKey(Path jarPath) {
        try {
            long size = Files.size(jarPath);
            long mtime = Files.getLastModifiedTime(jarPath).toMillis();
            return jarPath + ":" + size + ":" + mtime;
        } catch (Exception ignored) {
            return jarPath.toString();
        }
    }

    private static void recordLastError(Throwable t) {
        try {
            String msg = t.getClass().getSimpleName() + ": " + (t.getMessage() != null ? t.getMessage() : "init error");
            System.setProperty("aether.agent.lastError", msg);
        } catch (Throwable ignored) {}
    }
}
