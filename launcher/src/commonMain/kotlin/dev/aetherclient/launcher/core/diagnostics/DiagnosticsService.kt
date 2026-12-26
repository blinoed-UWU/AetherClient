package dev.aetherclient.launcher.core.diagnostics

import dev.aetherclient.launcher.core.bootstrap.LoaderBootstrapper
import dev.aetherclient.launcher.core.bootstrap.PayloadTelemetry
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.inject.JvmInjector
import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.launch.InstanceManager
import dev.aetherclient.launcher.core.model.DiagnosticCheckItem
import dev.aetherclient.launcher.core.model.DiagnosticQuickFix
import dev.aetherclient.launcher.core.model.GameInstanceInfo
import dev.aetherclient.launcher.core.model.JvmProcessInfo
import dev.aetherclient.launcher.core.model.LoaderSettings
import dev.aetherclient.launcher.core.model.LogEntry
import dev.aetherclient.launcher.core.model.LogLevel
import dev.aetherclient.launcher.core.platform.LauncherPaths
import dev.aetherclient.launcher.core.platform.PlatformInfo
import dev.aetherclient.launcher.core.storage.LauncherStateStore
import dev.aetherclient.launcher.core.update.UpdateManager
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

data class DiagnosticsSnapshot(
    val telemetry: PayloadTelemetry,
    val checks: List<DiagnosticCheckItem>
)

data class LiveLogSnapshot(
    val entries: List<LogEntry>,
    val sourcePath: String?,
    val heuristicHintRu: String?,
    val heuristicHintEn: String?
)

data class SafeMaintenanceResult(
    val cleanedInstancesCount: Int,
    val cleanedTempFiles: Boolean,
    val resetUiSettings: Boolean
)

object DiagnosticsService {
    private val timePrefixRegex = Regex("""^\[(\d{2}:\d{2}:\d{2})]\s*""")

    fun runHealthChecks(
        customAgentPath: String,
        instances: List<GameInstanceInfo>,
        processes: List<JvmProcessInfo>
    ): DiagnosticsSnapshot {
        val javaVer = System.getProperty("java.version", "?")
        val javaVendor = System.getProperty("java.vendor", "")
        val javaOk = javaVer.substringBefore('.').toIntOrNull()?.let { it >= 21 } ?: true
        val attach = JvmInjector.isAttachAvailable()
        val telemetry = LoaderBootstrapper.computePayloadTelemetry(customAgentPath)

        val compatInstances = instances.count { it.isCompatible }
        val runningMc = processes.count { it.isMinecraft }

        val checks = listOf(
            DiagnosticCheckItem(
                titleRu = "Java Runtime",
                titleEn = "Java Runtime",
                detailRu = "Java $javaVer ($javaVendor)",
                detailEn = "Java $javaVer ($javaVendor)",
                ok = javaOk,
                quickFix = if (!javaOk) DiagnosticQuickFix.JAVA_HELP else null
            ),
            DiagnosticCheckItem(
                titleRu = "Java Attach API (jdk.attach)",
                titleEn = "Java Attach API (jdk.attach)",
                detailRu = if (attach) "Доступен для динамического инжекта" else "Недоступен в текущей JVM",
                detailEn = if (attach) "Available for dynamic injection" else "Unavailable in current JVM",
                ok = attach,
                quickFix = if (!attach) DiagnosticQuickFix.JAVA_HELP else null
            ),
            DiagnosticCheckItem(
                titleRu = "Агент aether-agent.jar",
                titleEn = "Payload aether-agent.jar",
                detailRu = if (telemetry.exists) "${telemetry.sizeLabel} · SHA-256: ${telemetry.shaShort}" else "Не найден в payloads/",
                detailEn = if (telemetry.exists) "${telemetry.sizeLabel} · SHA-256: ${telemetry.shaShort}" else "Not found in payloads/",
                ok = telemetry.exists,
                quickFix = if (!telemetry.exists) DiagnosticQuickFix.REEXTRACT_AGENT else null
            ),
            DiagnosticCheckItem(
                titleRu = "Сборки Fabric 1.21.11",
                titleEn = "Fabric 1.21.11 Instances",
                detailRu = "Совместимых: $compatInstances из ${instances.size}",
                detailEn = "Compatible: $compatInstances of ${instances.size}",
                ok = compatInstances > 0,
                warning = compatInstances == 0,
                quickFix = if (compatInstances == 0) DiagnosticQuickFix.LOCATE_INSTANCES else null
            ),
            DiagnosticCheckItem(
                titleRu = "Процессы Minecraft",
                titleEn = "Minecraft Processes",
                detailRu = if (runningMc > 0) "Обнаружено: $runningMc" else "Игра сейчас не запущена",
                detailEn = if (runningMc > 0) "Detected: $runningMc" else "Game is not running",
                ok = runningMc > 0,
                warning = runningMc == 0
            )
        )
        return DiagnosticsSnapshot(telemetry, checks)
    }

    fun formatDiagnosticReport(
        attachReady: Boolean,
        payloadPath: Path,
        payloadExists: Boolean,
        payloadSizeLabel: String,
        payloadShaShort: String,
        instances: List<GameInstanceInfo>,
        processes: List<JvmProcessInfo>,
        recentLogs: List<LogEntry> = emptyList()
    ): String = buildString {
        appendLine("=== AetherLauncher Diagnostic Report ===")
        appendLine("Version: v${UpdateManager.CURRENT_VERSION}")
        appendLine("OS: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
        appendLine("Java: ${System.getProperty("java.version")} (${System.getProperty("java.vendor")})")
        appendLine("Host RAM: ${PlatformInfo.totalSystemMemoryMb()} MB")
        appendLine("Attach API: $attachReady")
        appendLine("Payload: $payloadPath (exists=$payloadExists, size=$payloadSizeLabel, sha256=$payloadShaShort)")
        appendLine("Instances: ${instances.size} (compatible=${instances.count { it.isCompatible }})")
        appendLine("Processes: ${processes.size} (minecraft=${processes.count { it.isMinecraft }})")
        appendLine("RootDir: ${LauncherPaths.rootDir}")
        val errors = recentLogs.filter { it.level == LogLevel.ERROR }.takeLast(8)
        if (errors.isNotEmpty()) {
            appendLine("--- Recent Errors ---")
            errors.forEach { appendLine("[${it.timestamp}] [${it.source}] ${it.message}") }
        }
    }

    fun readLiveLogs(
        selectedInstance: GameInstanceInfo?,
        maxLines: Int = 180,
        aetherLogsDir: Path = LauncherPaths.logsDir
    ): LiveLogSnapshot {
        val entries = mutableListOf<LogEntry>()
        var primarySource: String? = null

        // 1. Instance latest.log tail
        val instanceLogFile = selectedInstance?.let { inst ->
            val gameDir = if (inst.gameDirPath.isNotBlank()) Paths.get(inst.gameDirPath) else InstanceManager.resolveGameDir(Paths.get(inst.instanceDirPath))
            gameDir.resolve("logs").resolve("latest.log").takeIf { Files.isRegularFile(it) }
        }
        if (instanceLogFile != null) {
            primarySource = instanceLogFile.toAbsolutePath().toString()
            tailFileLines(instanceLogFile, maxLines).forEach { line ->
                entries.add(parseLogLine(line, "MC"))
            }
        }

        // 2. Aether logs directory tail (newest log file)
        if (Files.isDirectory(aetherLogsDir)) {
            val newestAetherLog = runCatching {
                Files.list(aetherLogsDir).use { stream ->
                    stream.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".log") }
                        .max(Comparator.comparingLong { runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L) })
                        .orElse(null)
                }
            }.getOrNull()
            if (newestAetherLog != null) {
                if (primarySource == null) primarySource = newestAetherLog.toAbsolutePath().toString()
                tailFileLines(newestAetherLog, 60).forEach { line ->
                    entries.add(parseLogLine(line, "Aether"))
                }
            }
        }

        // 3. In-memory launcher attach & launch events
        entries.addAll(JvmInjector.getRecentEvents())

        val capped = if (entries.size > maxLines) entries.takeLast(maxLines) else entries
        val (hintRu, hintEn) = analyzeLogHeuristics(capped)
        return LiveLogSnapshot(
            entries = capped,
            sourcePath = primarySource,
            heuristicHintRu = hintRu,
            heuristicHintEn = hintEn
        )
    }

    internal fun parseLogLine(rawLine: String, defaultSource: String): LogEntry {
        val trimmed = rawLine.trim()
        val match = timePrefixRegex.find(trimmed)
        val ts = match?.groupValues?.getOrNull(1) ?: "--:--:--"
        val body = if (match != null) trimmed.removeRange(match.range) else trimmed

        val lower = body.lowercase()
        val isAether = lower.contains("aether") || defaultSource.equals("Aether", ignoreCase = true)
        val level = when {
            lower.contains("/error]") || lower.contains("error:") || lower.contains("fatal") ||
                lower.contains("exception") || lower.contains("mixinapplyerror") ||
                lower.contains("outofmemoryerror") -> LogLevel.ERROR
            lower.contains("/warn]") || lower.contains("warning") -> LogLevel.WARN
            isAether -> LogLevel.AETHER
            else -> LogLevel.INFO
        }
        return LogEntry(
            timestamp = ts,
            level = level,
            source = if (isAether && defaultSource == "MC") "Aether" else defaultSource,
            message = body.take(400)
        )
    }

    internal fun analyzeLogHeuristics(entries: List<LogEntry>): Pair<String?, String?> {
        val text = entries.filter { it.level == LogLevel.ERROR || it.level == LogLevel.WARN }
            .joinToString("\n") { it.message }
            .lowercase()
        return when {
            text.contains("outofmemoryerror") ->
                "Нехватка RAM (OutOfMemoryError) — увеличьте выделение памяти в настройках запуска." to
                    "OutOfMemoryError detected — increase RAM allocation in Play launch tweaks."
            text.contains("fabric-api") && (text.contains("missing") || text.contains("requires")) ->
                "Отсутствует Fabric API — установите fabric-api для Minecraft 1.21.11." to
                    "Missing Fabric API — install fabric-api for Minecraft 1.21.11."
            text.contains("unsupportedclassversionerror") || text.contains("class file version 65") ->
                "Требуется Java 21 — обновите среду Java в настройках сборки." to
                    "Java 21 required — switch the instance runtime to Java 21."
            text.contains("mixinapplyerror") || text.contains("mixin transformation failed") ->
                "Обнаружен конфликт Mixin — проверьте несовместимые моды в окне модов." to
                    "Mixin conflict detected — try toggling conflicting mods in the Mod Drawer."
            text.contains("gl_invalid") || text.contains("glfw error") ->
                "Ошибка OpenGL/GLFW — обновите драйвер видеокарты." to
                    "OpenGL/GLFW error detected — check GPU drivers."
            else -> null to null
        }
    }

    private fun tailFileLines(file: Path, maxLines: Int): List<String> = runCatching {
        val size = Files.size(file)
        val maxReadBytes = 96 * 1024L
        val raw = if (size <= maxReadBytes) {
            Files.readString(file, StandardCharsets.UTF_8)
        } else {
            java.io.RandomAccessFile(file.toFile(), "r").use { raf ->
                raf.seek(size - maxReadBytes)
                val buf = ByteArray(maxReadBytes.toInt())
                val read = raf.read(buf)
                if (read > 0) String(buf, 0, read, StandardCharsets.UTF_8).substringAfter('\n') else ""
            }
        }
        raw.lineSequence().filter { it.isNotBlank() }.toList().takeLast(maxLines)
    }.getOrDefault(emptyList())

    /**
     * Safe maintenance cleanup:
     * - Cleans temp logs, cached payload jars, `/tmp/aether*`, and strips `-javaagent` from instances.
     * - NEVER deletes `configs/<name>.json`, `friends.json`, `waypoints.json`, or `rootDir`.
     */
    suspend fun cleanTempCachesAndAgentFlags(
        customInstancesDir: String = "",
        logsDir: Path = LauncherPaths.logsDir,
        payloadsDir: Path = LauncherPaths.payloadsDir,
        tmpDir: Path = Paths.get(System.getProperty("java.io.tmpdir", "/tmp")),
        cleanInstances: Boolean = true
    ): Int {
        FileIoUtils.deleteChildrenRecursively(logsDir)
        FileIoUtils.deleteChildrenRecursively(payloadsDir)
        LoaderBootstrapper.resetExtractedState()
        JvmInjector.clearRecentEvents()

        val cleanedCount = if (cleanInstances) {
            InstanceManager.cleanAllPatchedInstances(customInstancesDir)
        } else {
            0
        }

        if (Files.isDirectory(tmpDir)) {
            runCatching {
                Files.list(tmpDir).use { stream ->
                    stream.filter { it.fileName.toString().startsWith("aether", ignoreCase = true) }
                        .forEach { FileIoUtils.deletePathRecursively(it) }
                }
            }
        }
        return cleanedCount
    }

    /**
     * Safely resets ONLY launcher UI/behavior preferences (`loader_settings.json`),
     * preserving ALL user named profiles, `client.json`, `friends.json`, and `waypoints.json`.
     */
    fun resetLauncherUiSettingsOnly(stateFile: Path = LauncherPaths.stateFile): LoaderSettings {
        val fresh = LoaderSettings()
        LauncherStateStore.save(fresh, stateFile)
        return fresh
    }

    fun formatQuickFixHelp(fix: DiagnosticQuickFix, isEnglish: Boolean): String = when (fix) {
        DiagnosticQuickFix.JAVA_HELP -> LauncherStrings.tr(
            isEnglish,
            "Установите Eclipse Temurin / Adoptium Java 21 JDK (с модулем jdk.attach) и перезапустите лаунчер.",
            "Install Eclipse Temurin / Adoptium Java 21 JDK (with jdk.attach module) and restart the launcher."
        )
        DiagnosticQuickFix.LOCATE_INSTANCES -> LauncherStrings.tr(
            isEnglish,
            "Укажите папку сборок в Настройках или создайте сборку Minecraft 1.21.11 Fabric в Prism / Freesm / Modrinth.",
            "Select your custom instances folder in Settings or create a Minecraft 1.21.11 Fabric profile in Prism / Freesm / Modrinth."
        )
        DiagnosticQuickFix.REEXTRACT_AGENT -> LauncherStrings.tr(
            isEnglish,
            "Агент aether-agent.jar переизвлечён из ресурсов лаунчера.",
            "Re-extracted aether-agent.jar from embedded launcher resources."
        )
        DiagnosticQuickFix.OPEN_PAYLOADS -> LauncherStrings.tr(
            isEnglish,
            "Открыта папка payloads.",
            "Opened payloads directory."
        )
    }
}
