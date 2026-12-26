package dev.aetherclient.launcher.core.bootstrap

import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.inject.JvmInjector
import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.model.BootstrapState
import dev.aetherclient.launcher.core.platform.HashUtils
import dev.aetherclient.launcher.core.platform.LauncherPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest

data class PayloadTelemetry(
    val path: Path,
    val exists: Boolean,
    val shaShort: String,
    val sizeLabel: String
)

data class BootstrapResult(
    val attachReady: Boolean,
    val payloadPath: Path,
    val payloadExists: Boolean,
    val payloadShaShort: String,
    val payloadSizeLabel: String
)

object LoaderBootstrapper {
    @Volatile
    private var isExtracted = false

    fun resetExtractedState() {
        isExtracted = false
    }

    suspend fun runBootstrap(
        customAgentPath: String,
        isEnglish: Boolean = false,
        onStep: (BootstrapState) -> Unit
    ): BootstrapResult = withContext(Dispatchers.IO) {
        onStep(
            BootstrapState(
                stepTitle = LauncherStrings.tr(isEnglish, "Инициализация", "Initializing"),
                stepDetail = LauncherStrings.tr(isEnglish, "Подготовка рабочей директории и конфигурации...", "Preparing workspace directories and settings..."),
                progress = 0.25f
            )
        )
        Files.createDirectories(LauncherPaths.rootDir)
        Files.createDirectories(LauncherPaths.payloadsDir)

        onStep(
            BootstrapState(
                stepTitle = LauncherStrings.tr(isEnglish, "Проверка среды", "Checking Runtime"),
                stepDetail = LauncherStrings.tr(isEnglish, "Проверка Java Attach API (jdk.attach)...", "Verifying Java Attach API (jdk.attach)..."),
                progress = 0.55f
            )
        )
        val attachReady = JvmInjector.isAttachAvailable()

        onStep(
            BootstrapState(
                stepTitle = LauncherStrings.tr(isEnglish, "Подготовка агента", "Preparing Agent"),
                stepDetail = LauncherStrings.tr(isEnglish, "Проверка целостности AetherClient payload (SHA-256)...", "Verifying AetherClient agent payload (SHA-256)..."),
                progress = 0.82f
            )
        )
        val telemetry = computePayloadTelemetry(customAgentPath)

        onStep(
            BootstrapState(
                stepTitle = LauncherStrings.tr(isEnglish, "Поиск игры", "Scanning Game"),
                stepDetail = LauncherStrings.tr(isEnglish, "Сканирование сборок и запущенных процессов Minecraft...", "Scanning instances and running Minecraft processes..."),
                progress = 1.0f
            )
        )

        BootstrapResult(
            attachReady = attachReady,
            payloadPath = telemetry.path,
            payloadExists = telemetry.exists,
            payloadShaShort = telemetry.shaShort,
            payloadSizeLabel = telemetry.sizeLabel
        )
    }

    fun computePayloadTelemetry(customAgentPath: String): PayloadTelemetry {
        val resolved = resolvePayloadPath(customAgentPath)
        val exists = Files.isRegularFile(resolved)
        val sha = if (exists) runCatching { HashUtils.sha256(resolved).take(12) }.getOrDefault("?") else "—"
        val size = if (exists) {
            val bytes = runCatching { Files.size(resolved) }.getOrDefault(-1L)
            FileIoUtils.formatFileSize(bytes)
        } else {
            "—"
        }
        return PayloadTelemetry(
            path = resolved,
            exists = exists,
            shaShort = sha,
            sizeLabel = size
        )
    }

    fun forceReextractEmbeddedAgent(): PayloadTelemetry {
        isExtracted = false
        val target = LauncherPaths.payloadsDir.resolve("aether-agent.jar")
        runCatching { Files.deleteIfExists(target) }
        extractEmbeddedAgentIfNeeded(target)
        return computePayloadTelemetry("")
    }

    fun resolvePayloadPath(customAgentPath: String): Path {
        val custom = customAgentPath.trim()
        if (custom.isNotEmpty()) {
            val parsed = runCatching { Paths.get(custom) }.getOrNull()
            if (parsed != null && Files.isRegularFile(parsed)) {
                return parsed
            }
        }

        // 1. Check local build output first during development, or companion jar next to launcher
        val candidates = listOf(
            Paths.get("client/build/libs/aether-agent.jar"),
            Paths.get("../client/build/libs/aether-agent.jar"),
            Paths.get("aether-agent.jar"),
            Paths.get(System.getProperty("user.dir", ".")).resolve("aether-agent.jar")
        )
        for (candidate in candidates) {
            if (Files.isRegularFile(candidate)) {
                return candidate.toAbsolutePath().normalize()
            }
        }

        // 2. Extract embedded aether-agent.jar from launcher resources into payloadsDir
        val target = LauncherPaths.payloadsDir.resolve("aether-agent.jar")
        extractEmbeddedAgentIfNeeded(target)
        return target
    }

    fun extractEmbeddedAgentIfNeeded(target: Path): Boolean {
        if (isExtracted && Files.isRegularFile(target)) return true
        return runCatching {
            val resourceStream = LoaderBootstrapper::class.java.getResourceAsStream("/payload/aether-agent.jar")
                ?: LoaderBootstrapper::class.java.classLoader.getResourceAsStream("payload/aether-agent.jar")
                ?: Thread.currentThread().contextClassLoader?.getResourceAsStream("payload/aether-agent.jar")
                ?: ClassLoader.getSystemResourceAsStream("payload/aether-agent.jar")

            if (resourceStream == null) {
                return Files.isRegularFile(target) && Files.size(target) > 100_000L
            }

            Files.createDirectories(target.parent)
            val temp = Files.createTempFile(target.parent, "aether-agent-", ".tmp")
            var written = 0L
            try {
                val md = MessageDigest.getInstance("SHA-256")
                resourceStream.use { rawIn ->
                    DigestInputStream(rawIn, md).use { digestIn ->
                        Files.newOutputStream(temp).use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = digestIn.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                written += read
                            }
                        }
                    }
                }
                if (written <= 0L) return false

                val resourceSha = md.digest().joinToString("") { "%02x".format(it) }
                if (Files.isRegularFile(target)) {
                    val existingSha = runCatching { HashUtils.sha256(target) }.getOrNull()
                    if (existingSha != null && existingSha.equals(resourceSha, ignoreCase = true)) {
                        isExtracted = true
                        return true
                    }
                }

                try {
                    Files.move(
                        temp,
                        target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                    )
                } catch (_: Exception) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
                }
                isExtracted = true
                println("[LoaderBootstrapper] Extracted embedded aether-agent.jar ($written bytes, sha256=${resourceSha.take(12)}) -> $target")
                true
            } finally {
                runCatching { Files.deleteIfExists(temp) }
            }
        }.getOrElse { err ->
            System.err.println("[LoaderBootstrapper] Failed to extract embedded agent: ${err.message}")
            false
        }
    }
}
