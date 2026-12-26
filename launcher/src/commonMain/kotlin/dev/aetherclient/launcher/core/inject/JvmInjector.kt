package dev.aetherclient.launcher.core.inject

import com.sun.tools.attach.VirtualMachine
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.model.JvmProcessInfo
import dev.aetherclient.launcher.core.model.LogEntry
import dev.aetherclient.launcher.core.model.LogLevel
import dev.aetherclient.launcher.core.platform.HashUtils
import dev.aetherclient.launcher.core.platform.LauncherPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

object JvmInjector {
    private const val ACTIVE_CACHE_TTL_MS = 15_000L
    private const val MAX_RECENT_LOGS = 80
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val pidLocks = ConcurrentHashMap<String, Mutex>()
    private val activePidCache = ConcurrentHashMap<String, Long>()
    private val recentEvents = CopyOnWriteArrayList<LogEntry>()

    fun recordEvent(level: LogLevel, message: String, source: String = "Launcher") {
        val entry = LogEntry(
            timestamp = LocalTime.now().format(timeFmt),
            level = level,
            source = source,
            message = message
        )
        recentEvents.add(entry)
        while (recentEvents.size > MAX_RECENT_LOGS) {
            runCatching { recentEvents.removeAt(0) }
        }
    }

    fun getRecentEvents(): List<LogEntry> = recentEvents.toList()

    fun clearRecentEvents() {
        recentEvents.clear()
    }

    private fun isAlive(pid: String): Boolean =
        pid.toLongOrNull()?.let { ProcessHandle.of(it).map { h -> h.isAlive }.orElse(false) } ?: false

    private fun getPidLock(pid: String): Mutex {
        val lock = pidLocks.computeIfAbsent(pid) { Mutex() }
        if (pidLocks.size > 64) {
            pidLocks.entries.removeIf { (p, _) -> runCatching { !isAlive(p) }.getOrDefault(true) }
        }
        return lock
    }

    fun invalidatePidCache(pid: String) {
        activePidCache.remove(pid)
    }

    private val ignoredKeywords = listOf(
        "dev.aetherclient.launcher.MainKt",
        "GradleDaemon",
        "GradleServer",
        "KotlinCompileDaemon",
        "GradleWorkerMain",
        "idea_rt.jar",
        "jdt.ls"
    )

    private val versionArgRegex = Regex("""--version\s+(1\.\d+(?:\.\d+)?)""")
    private val versionPathRegex = Regex("""(?:minecraft[-/]|instances[/\\][^/\\]*?\b|profiles[/\\][^/\\]*?\b)(1\.\d+(?:\.\d+)?)""")
    private val instanceRegex = Regex("""[/\\](?:instances|profiles)[/\\]([^/\\]+)[/\\]natives""")

    fun isAttachAvailable(): Boolean {
        return runCatching {
            VirtualMachine.list()
            true
        }.getOrDefault(false)
    }

    suspend fun scanProcesses(includeAllJvms: Boolean): List<JvmProcessInfo> = withContext(Dispatchers.IO) {
        val selfPid = ProcessHandle.current().pid().toString()
        val seen = LinkedHashMap<String, String>()

        val descriptors = runCatching { VirtualMachine.list() }.getOrElse { emptyList() }
        for (desc in descriptors) {
            val pid = desc.id()
            if (pid != selfPid) {
                seen[pid] = desc.displayName().ifBlank { "JVM Process" }
            }
        }

        // Supplement with ProcessHandle.allProcesses() so JVMs launched with -XX:+PerfDisableSharedMem
        // or a private TMPDIR are still detected even if hsperfdata is absent.
        runCatching {
            ProcessHandle.allProcesses().forEach { handle ->
                val pid = handle.pid().toString()
                if (pid == selfPid || seen.containsKey(pid)) return@forEach
                val cmd = handle.info().command().orElse("")
                val lower = cmd.lowercase()
                val isJavaBin = lower.endsWith("/java") || lower.endsWith("/javaw") ||
                    lower.endsWith("\\java.exe") || lower.endsWith("\\javaw.exe") ||
                    lower == "java" || lower == "javaw"
                if (isJavaBin) {
                    val argsLine = handle.info().commandLine().orElse("")
                    seen[pid] = argsLine.ifBlank { cmd }
                }
            }
        }

        activePidCache.entries.removeIf { (p, _) -> !isAlive(p) }

        seen.entries
            .asSequence()
            .mapNotNull { (pid, rawDisplay) ->
                classifyProcess(
                    pid = pid,
                    rawDisplay = rawDisplay,
                    cmdline = readCommandLine(pid)
                )
            }
            .filter { includeAllJvms || it.isMinecraft }
            .sortedWith(
                compareByDescending<JvmProcessInfo> { it.isMinecraft && it.isCompatible12111 }
                    .thenByDescending { it.isMinecraft }
                    .thenBy { it.pid.toIntOrNull() ?: 0 }
            )
            .toList()
    }

    internal fun classifyProcess(pid: String, rawDisplay: String, cmdline: String): JvmProcessInfo? {
        val inspectText = "$rawDisplay $cmdline"

        if (ignoredKeywords.any { ignored -> inspectText.contains(ignored, ignoreCase = true) }) {
            return null
        }

        val isFabric = inspectText.contains("KnotClient", ignoreCase = true) ||
            inspectText.contains("fabricmc", ignoreCase = true) ||
            inspectText.contains("fabric-loader", ignoreCase = true)
        val isLauncherWrapper = inspectText.contains("org.prismlauncher.EntryPoint", ignoreCase = true) ||
            inspectText.contains("org.multimc.EntryPoint", ignoreCase = true)
        val isVanillaMc = inspectText.contains("net.minecraft.client.main.Main", ignoreCase = true) ||
            inspectText.contains("com/mojang/minecraft", ignoreCase = true) ||
            inspectText.contains("com\\mojang\\minecraft", ignoreCase = true) ||
            inspectText.contains("minecraft-", ignoreCase = true) ||
            inspectText.contains("minecraft.jar", ignoreCase = true)
        val isMc = isFabric || isVanillaMc || isLauncherWrapper

        val title = when {
            isFabric -> "Minecraft • Fabric"
            isLauncherWrapper || isVanillaMc -> "Minecraft • Java Edition"
            else -> rawDisplay.substringBefore(' ').substringAfterLast('.')
                .ifBlank { "Java Process" }
        }

        val instanceMatch = instanceRegex.find(inspectText)?.groupValues?.getOrNull(1)
        val versionMatch = versionArgRegex.find(inspectText)?.groupValues?.getOrNull(1)
            ?: versionPathRegex.find(inspectText)?.groupValues?.getOrNull(1)
        val detail = when {
            !instanceMatch.isNullOrBlank() -> instanceMatch
            !versionMatch.isNullOrBlank() -> versionMatch
            else -> rawDisplay.substringBefore(' ').substringAfterLast('.').ifBlank { rawDisplay.take(36) }
        }
        val subtitle = "PID $pid • $detail"
        val hasPreAgent = cmdline.contains("-javaagent:", ignoreCase = true) &&
            cmdline.contains("aether", ignoreCase = true)
        val compatible = if (!isMc) {
            false
        } else {
            isFabric && (versionMatch == null || versionMatch == "1.21.11")
        }

        return JvmProcessInfo(
            pid = pid,
            displayName = inspectText.take(220),
            title = title,
            subtitle = subtitle,
            isMinecraft = isMc,
            hasPreAgent = hasPreAgent,
            mcVersion = versionMatch.orEmpty(),
            isCompatible12111 = compatible
        )
    }

    private fun readCommandLine(pid: String): String {
        val pidNum = pid.toLongOrNull() ?: return ""
        val fromProc = runCatching {
            val procCmd = Paths.get("/proc", pid, "cmdline")
            if (Files.isReadable(procCmd)) {
                Files.readAllBytes(procCmd)
                    .toString(StandardCharsets.UTF_8)
                    .replace('\u0000', ' ')
                    .trim()
            } else ""
        }.getOrDefault("")
        if (fromProc.isNotBlank()) return fromProc

        return runCatching {
            ProcessHandle.of(pidNum)
                .flatMap { it.info().commandLine() }
                .orElse("")
        }.getOrDefault("")
    }

    suspend fun isClientActive(pid: String, forceProbe: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!isAlive(pid)) {
            activePidCache.remove(pid)
            return@withContext false
        }
        val now = System.currentTimeMillis()
        val cachedAt = activePidCache[pid]
        if (!forceProbe && cachedAt != null && (now - cachedAt) < ACTIVE_CACHE_TTL_MS) {
            return@withContext true
        }
        withTimeoutOrNull(3500L) {
            getPidLock(pid).withLock {
                runCatching {
                    val vm = VirtualMachine.attach(pid)
                    try {
                        val active = "true".equals(
                            vm.systemProperties.getProperty("aether.client.active"),
                            ignoreCase = true
                        )
                        if (active) {
                            activePidCache[pid] = System.currentTimeMillis()
                        } else {
                            activePidCache.remove(pid)
                        }
                        active
                    } finally {
                        runCatching { vm.detach() }
                    }
                }.getOrElse {
                    activePidCache.remove(pid)
                    false
                }
            }
        } ?: false
    }

    suspend fun injectAgent(
        pid: String,
        agentJar: Path,
        options: String = "",
        isEnglish: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val timed = withTimeoutOrNull(8000L) {
            getPidLock(pid).withLock {
                runCatching {
                    if (!Files.isRegularFile(agentJar)) {
                        val msg = LauncherStrings.tr(
                            isEnglish,
                            "Файл агента не найден: ${agentJar.toAbsolutePath()}",
                            "Agent file not found: ${agentJar.toAbsolutePath()}"
                        )
                        recordEvent(LogLevel.ERROR, msg, "Attach")
                        error(msg)
                    }
                    val stagedJar = stageVersionedAgentJar(agentJar)
                    val effectiveOptions = buildString {
                        if (options.isNotBlank()) {
                            append(options.trim().trimEnd(';'))
                            append(';')
                        }
                        append("jar=")
                        append(stagedJar.toAbsolutePath().normalize())
                    }
                    recordEvent(LogLevel.AETHER, "Attaching to PID $pid (${stagedJar.fileName})", "Attach")
                    val vm = VirtualMachine.attach(pid)
                    try {
                        val active = "true".equals(
                            vm.systemProperties.getProperty("aether.client.active"),
                            ignoreCase = true
                        )
                        if (!active) {
                            try {
                                vm.loadAgent(stagedJar.toAbsolutePath().toString(), effectiveOptions)
                            } catch (loadErr: Throwable) {
                                val remoteErr = runCatching {
                                    vm.systemProperties.getProperty("aether.agent.lastError")
                                }.getOrNull()?.takeIf { it.isNotBlank() }
                                activePidCache.remove(pid)
                                if (remoteErr != null) {
                                    val msg = LauncherStrings.tr(
                                        isEnglish,
                                        "Ошибка инициализации агента: $remoteErr",
                                        "Agent initialization failed: $remoteErr"
                                    )
                                    recordEvent(LogLevel.ERROR, msg, "Attach")
                                    error(msg)
                                }
                                recordEvent(LogLevel.ERROR, "loadAgent failed: ${loadErr.message}", "Attach")
                                throw loadErr
                            }
                            val remoteErr = runCatching {
                                vm.systemProperties.getProperty("aether.agent.lastError")
                            }.getOrNull()?.takeIf { it.isNotBlank() }
                            if (remoteErr != null) {
                                activePidCache.remove(pid)
                                val msg = LauncherStrings.tr(
                                    isEnglish,
                                    "Ошибка инициализации агента: $remoteErr",
                                    "Agent initialization failed: $remoteErr"
                                )
                                recordEvent(LogLevel.ERROR, msg, "Attach")
                                error(msg)
                            }
                        }
                        activePidCache[pid] = System.currentTimeMillis()
                        recordEvent(LogLevel.AETHER, "AetherClient active in PID $pid", "Attach")
                    } finally {
                        runCatching { vm.detach() }
                    }
                }
            }
        }
        timed ?: run {
            val timeoutMsg = LauncherStrings.tr(
                isEnglish,
                "Превышено время ожидания подключения к JVM ($pid)",
                "Timed out attaching to JVM ($pid)"
            )
            recordEvent(LogLevel.ERROR, timeoutMsg, "Attach")
            Result.failure(IllegalStateException(timeoutMsg))
        }
    }

    private fun stageVersionedAgentJar(sourceJar: Path): Path {
        val normalizedSource = sourceJar.toAbsolutePath().normalize()
        return runCatching {
            val sha8 = HashUtils.sha256(normalizedSource).take(8)
            if (sha8.length < 8) return@runCatching normalizedSource
            val dir = LauncherPaths.payloadsDir
            Files.createDirectories(dir)
            val staged = dir.resolve("aether-agent-$sha8.jar")
            if (!Files.isRegularFile(staged)) {
                val tmp = Files.createTempFile(dir, "aether-stage-", ".tmp")
                try {
                    Files.copy(normalizedSource, tmp, StandardCopyOption.REPLACE_EXISTING)
                    try {
                        Files.move(tmp, staged, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    } catch (_: Exception) {
                        Files.move(tmp, staged, StandardCopyOption.REPLACE_EXISTING)
                    }
                } finally {
                    runCatching { Files.deleteIfExists(tmp) }
                }
            }
            // Best-effort cleanup of older content-addressed staged jars (keep aether-agent.jar intact)
            runCatching {
                Files.list(dir).use { stream ->
                    stream.forEach { p ->
                        val name = p.fileName.toString()
                        if (name.startsWith("aether-agent-") && name.endsWith(".jar") && p != staged) {
                            runCatching { Files.deleteIfExists(p) }
                        }
                    }
                }
            }
            staged
        }.getOrElse { normalizedSource }
    }
}
