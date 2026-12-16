package dev.aetherclient.launcher.core.launch

import dev.aetherclient.launcher.core.model.GameInstanceInfo
import dev.aetherclient.launcher.core.platform.OsType
import dev.aetherclient.launcher.core.platform.PlatformInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

object InstanceManager {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class MmcPack(
        val components: List<MmcComponent> = emptyList()
    )

    @Serializable
    private data class MmcComponent(
        val uid: String = "",
        val version: String = ""
    )

    private data class LauncherSource(
        val name: String,
        val binaryNames: List<String>,
        val flatpakAppId: String?,
        val extraBinPaths: List<Path>,
        val instanceRoots: List<Path>
    )

    private fun defaultSources(): List<LauncherSource> {
        val home = Paths.get(System.getProperty("user.home"))
        val appDataEnv = System.getenv("APPDATA")
        val appData = if (!appDataEnv.isNullOrBlank()) Paths.get(appDataEnv) else home.resolve("AppData/Roaming")
        val localAppDataEnv = System.getenv("LOCALAPPDATA")
        val localAppData = if (!localAppDataEnv.isNullOrBlank()) Paths.get(localAppDataEnv) else home.resolve("AppData/Local")
        val progFilesEnv = System.getenv("PROGRAMFILES")
        val progFiles = if (!progFilesEnv.isNullOrBlank()) Paths.get(progFilesEnv) else Paths.get("C:/Program Files")

        return listOf(
            LauncherSource(
                name = "FreesmLauncher",
                binaryNames = listOf("freesmlauncher", "freesmlauncher.exe"),
                flatpakAppId = "org.freesmlauncher.FreesmLauncher",
                extraBinPaths = listOf(
                    localAppData.resolve("Programs/FreesmLauncher/freesmlauncher.exe"),
                    progFiles.resolve("FreesmLauncher/freesmlauncher.exe"),
                    Paths.get("/Applications/Freesm Launcher.app/Contents/MacOS/freesmlauncher")
                ),
                instanceRoots = listOf(
                    home.resolve(".local/share/FreesmLauncher/instances"),
                    home.resolve(".var/app/org.freesmlauncher.FreesmLauncher/data/FreesmLauncher/instances"),
                    home.resolve("Library/Application Support/FreesmLauncher/instances"),
                    appData.resolve("FreesmLauncher/instances")
                )
            ),
            LauncherSource(
                name = "PrismLauncher",
                binaryNames = listOf("prismlauncher", "prismlauncher.exe"),
                flatpakAppId = "org.prismlauncher.PrismLauncher",
                extraBinPaths = listOf(
                    localAppData.resolve("Programs/PrismLauncher/prismlauncher.exe"),
                    progFiles.resolve("PrismLauncher/prismlauncher.exe"),
                    Paths.get("/Applications/Prism Launcher.app/Contents/MacOS/prismlauncher")
                ),
                instanceRoots = listOf(
                    home.resolve(".local/share/PrismLauncher/instances"),
                    home.resolve(".var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/instances"),
                    home.resolve("Library/Application Support/PrismLauncher/instances"),
                    appData.resolve("PrismLauncher/instances")
                )
            ),
            LauncherSource(
                name = "MultiMC",
                binaryNames = listOf("multimc", "multimc.exe"),
                flatpakAppId = null,
                extraBinPaths = listOf(
                    localAppData.resolve("Programs/MultiMC/MultiMC.exe"),
                    Paths.get("/Applications/MultiMC.app/Contents/MacOS/MultiMC")
                ),
                instanceRoots = listOf(
                    home.resolve(".local/share/multimc/instances"),
                    home.resolve("Library/Application Support/MultiMC/instances"),
                    appData.resolve("MultiMC/instances")
                )
            )
        )
    }

    suspend fun discoverInstances(): List<GameInstanceInfo> = withContext(Dispatchers.IO) {
        val found = mutableListOf<GameInstanceInfo>()
        val seenPaths = mutableSetOf<String>()
        for (source in defaultSources()) {
            val cmd = resolveLauncherCommand(source) ?: continue
            val binary = cmd.first()
            for (root in source.instanceRoots) {
                if (!Files.isDirectory(root)) continue
                runCatching {
                    Files.list(root).use { stream ->
                        stream.filter { Files.isDirectory(it) }.forEach { dir ->
                            val canonical = dir.toAbsolutePath().normalize().toString()
                            if (seenPaths.add(canonical)) {
                                parseInstanceDir(dir, source.name, binary, cmd)?.let(found::add)
                            }
                        }
                    }
                }
            }
        }
        found.sortedWith(
            compareByDescending<GameInstanceInfo> { it.isCompatible }
                .thenByDescending { it.mcVersion == "1.21.11" }
                .thenBy { it.name.lowercase() }
        )
    }

    internal fun parseInstanceDir(
        dir: Path,
        launcherName: String,
        launcherBinary: String,
        launcherCommand: List<String> = listOf(launcherBinary)
    ): GameInstanceInfo? {
        val cfgPath = dir.resolve("instance.cfg")
        if (!Files.isRegularFile(cfgPath)) return null

        val cfgText = runCatching { Files.readString(cfgPath, StandardCharsets.UTF_8) }.getOrNull() ?: return null
        val displayName = extractCfgValue(cfgText, "name")?.ifBlank { null } ?: dir.fileName.toString()

        var mcVersion = ""
        var isFabric = false
        val packPath = dir.resolve("mmc-pack.json")
        if (Files.isRegularFile(packPath)) {
            runCatching {
                val pack = json.decodeFromString<MmcPack>(Files.readString(packPath, StandardCharsets.UTF_8))
                for (comp in pack.components) {
                    if (comp.uid == "net.minecraft") {
                        mcVersion = comp.version
                    } else if (comp.uid == "net.fabricmc.fabric-loader") {
                        isFabric = true
                    }
                }
            }
        }

        val compatible = mcVersion == "1.21.11" && isFabric
        return GameInstanceInfo(
            id = dir.fileName.toString(),
            name = displayName,
            launcherName = launcherName,
            launcherBinary = launcherBinary,
            instanceDirPath = dir.toAbsolutePath().toString(),
            mcVersion = mcVersion.ifBlank { "?" },
            isFabric = isFabric,
            isCompatible = compatible,
            launcherCommand = launcherCommand
        )
    }

    suspend fun launchInstanceWithAgent(instance: GameInstanceInfo, agentJar: Path): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(instance.isCompatible) {
                    "Профиль ${instance.name} несовместим (нужен Fabric 1.21.11)"
                }
                val cfgPath = Paths.get(instance.instanceDirPath, "instance.cfg")
                require(Files.isRegularFile(cfgPath)) { "Не найден instance.cfg для ${instance.name}" }
                require(Files.isRegularFile(agentJar)) { "Не найден файл aether-agent.jar" }

                val original = Files.readString(cfgPath, StandardCharsets.UTF_8)
                val patched = patchInstanceCfgForAgent(original, agentJar)
                writeAtomically(cfgPath, patched)

                val devNull = File("/dev/null")
                val inputRedirect = if (devNull.exists()) {
                    ProcessBuilder.Redirect.from(devNull)
                } else {
                    ProcessBuilder.Redirect.PIPE
                }
                val fullCmd = instance.launcherCommand + listOf("--launch", instance.id)
                val proc = ProcessBuilder(fullCmd)
                    .redirectInput(inputRedirect)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                if (!devNull.exists()) {
                    runCatching { proc.outputStream.close() }
                }
                if (proc.waitFor(350L, TimeUnit.MILLISECONDS) && proc.exitValue() != 0) {
                    error("Лаунчер завершился с кодом ${proc.exitValue()}")
                }
                Unit
            }
        }

    /**
     * Strips any injected Aether -javaagent entry from all discovered instance.cfg files
     * without removing user JVM arguments like -Xmx or GC flags.
     */
    suspend fun cleanAllPatchedInstances(): Int = withContext(Dispatchers.IO) {
        var cleanedCount = 0
        for (source in defaultSources()) {
            for (root in source.instanceRoots) {
                if (!Files.isDirectory(root)) continue
                runCatching {
                    Files.list(root).use { stream ->
                        stream.filter { Files.isDirectory(it) }.forEach { dir ->
                            val cfgPath = dir.resolve("instance.cfg")
                            if (Files.isRegularFile(cfgPath)) {
                                runCatching {
                                    val original = Files.readString(cfgPath, StandardCharsets.UTF_8)
                                    val cleaned = removeAgentFromInstanceCfg(original)
                                    if (cleaned != original) {
                                        writeAtomically(cfgPath, cleaned)
                                        cleanedCount++
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        cleanedCount
    }

    internal fun removeAgentFromInstanceCfg(cfgText: String): String {
        val normalized = cfgText.replace("\r\n", "\n")
        val lines = normalized.split('\n').toMutableList()
        var modified = false
        for (i in lines.indices) {
            val trimmed = lines[i].trim()
            if (trimmed.startsWith("JvmArgs=")) {
                val raw = trimmed.substringAfter("JvmArgs=").trim()
                val existing = unwrapQSettingsJvmArgs(raw)
                val stripped = stripExistingAetherAgent(existing)
                if (stripped != existing) {
                    lines[i] = "JvmArgs=${escapeQSettings(stripped)}"
                    modified = true
                }
            }
        }
        if (!modified) return cfgText
        val joined = lines.joinToString("\n")
        return if (joined.endsWith("\n")) joined else "$joined\n"
    }

    internal fun patchInstanceCfgForAgent(cfgText: String, agentJar: Path): String {
        val absAgent = agentJar.toAbsolutePath().normalize().toString().replace('\\', '/')
        val agentFlag = if (absAgent.contains(' ')) "\"-javaagent:$absAgent\"" else "-javaagent:$absAgent"

        val normalized = cfgText.replace("\r\n", "\n")
        val lines = normalized.split('\n').toMutableList()

        val generalIdx = lines.indexOfFirst { it.trim() == "[General]" }
        if (generalIdx < 0) {
            return buildString {
                append("[General]\n")
                append("OverrideJavaArgs=true\n")
                append("JvmArgs=").append(agentFlag).append('\n')
                if (normalized.isNotBlank()) {
                    append(normalized)
                    if (!normalized.endsWith('\n')) append('\n')
                }
            }
        }

        var nextSectionIdx = lines.size
        for (i in (generalIdx + 1) until lines.size) {
            if (lines[i].trim().startsWith('[')) {
                nextSectionIdx = i
                break
            }
        }

        var existingJvmArgs = ""
        var overrideLineIdx = -1
        var legacyOverrideIdx = -1
        var jvmArgsLineIdx = -1
        for (i in (generalIdx + 1) until nextSectionIdx) {
            val trimmed = lines[i].trim()
            if (trimmed.startsWith("OverrideJavaArgs=")) {
                overrideLineIdx = i
            } else if (trimmed.startsWith("OverrideJvmArgs=")) {
                legacyOverrideIdx = i
            } else if (trimmed.startsWith("JvmArgs=")) {
                jvmArgsLineIdx = i
                existingJvmArgs = unwrapQSettingsJvmArgs(trimmed.substringAfter("JvmArgs=").trim())
            }
        }

        val cleanedExisting = stripExistingAetherAgent(existingJvmArgs)
        val combinedArgs = if (cleanedExisting.isBlank()) agentFlag else "$agentFlag $cleanedExisting"

        if (overrideLineIdx >= 0) {
            lines[overrideLineIdx] = "OverrideJavaArgs=true"
        } else if (legacyOverrideIdx >= 0) {
            lines[legacyOverrideIdx] = "OverrideJavaArgs=true"
        } else {
            lines.add(generalIdx + 1, "OverrideJavaArgs=true")
            if (jvmArgsLineIdx >= 0) jvmArgsLineIdx++
            nextSectionIdx++
        }

        if (jvmArgsLineIdx >= 0) {
            lines[jvmArgsLineIdx] = "JvmArgs=${escapeQSettings(combinedArgs)}"
        } else {
            val insertIdx = nextSectionIdx.coerceAtLeast(generalIdx + 1)
            lines.add(insertIdx, "JvmArgs=${escapeQSettings(combinedArgs)}")
        }

        val joined = lines.joinToString("\n")
        return if (joined.endsWith("\n")) joined else "$joined\n"
    }

    /**
     * Unwraps Qt QSettings string escaping safely without breaking a single quoted JVM flag
     * like `"-javaagent:/dir with spaces/aether-agent.jar"`.
     */
    internal fun unwrapQSettingsJvmArgs(rawValue: String): String {
        val unescaped = unescapeQSettings(rawValue)
        if (unescaped.length >= 2 && unescaped.startsWith('"') && unescaped.endsWith('"')) {
            val inner = unescaped.substring(1, unescaped.length - 1)
            // Preserve a single quoted -javaagent flag with spaces intact!
            if (inner.startsWith("-javaagent:", ignoreCase = true) && !inner.contains(" -")) {
                return unescaped
            }
            if (!inner.contains('"') || rawValue.contains("\\\"")) {
                return inner.trim()
            }
        }
        return unescaped
    }

    internal fun escapeQSettings(value: String): String =
        value.replace("\\", "\\\\")

    internal fun unescapeQSettings(value: String): String =
        value.replace("\\\"", "\"").replace("\\\\", "\\")

    internal fun stripExistingAetherAgent(args: String): String {
        if (args.isBlank()) return ""
        val withoutFullyQuoted = args.replace(
            Regex(""""-javaagent:[^"]*aether[^"]*\.jar"""", RegexOption.IGNORE_CASE),
            ""
        )
        val withoutPathQuoted = withoutFullyQuoted.replace(
            Regex("""-javaagent:(?:"[^"]*aether[^"]*\.jar"|[^\s"]*aether[^\s"]*\.jar)""", RegexOption.IGNORE_CASE),
            ""
        )
        return withoutPathQuoted.replace(Regex("""\s+"""), " ").trim()
    }

    private fun writeAtomically(target: Path, content: String) {
        val tmpCfg = target.resolveSibling("${target.fileName}.tmp")
        Files.writeString(tmpCfg, content, StandardCharsets.UTF_8)
        runCatching {
            Files.move(tmpCfg, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }.getOrElse {
            Files.move(tmpCfg, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun extractCfgValue(cfgText: String, key: String): String? {
        val prefix = "$key="
        for (line in cfgText.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.startsWith(prefix)) {
                return trimmed.substring(prefix.length).trim()
            }
        }
        return null
    }

    private fun resolveLauncherCommand(source: LauncherSource): List<String>? {
        val nativeBin = resolveBinary(source.binaryNames, source.extraBinPaths)
        if (nativeBin != null) {
            return listOf(nativeBin)
        }
        if (PlatformInfo.os == OsType.LINUX && source.flatpakAppId != null) {
            val flatpakBin = resolveBinary(listOf("flatpak"), emptyList())
            val home = Paths.get(System.getProperty("user.home"))
            val flatpakData = home.resolve(".var/app/${source.flatpakAppId}")
            if (flatpakBin != null && Files.isDirectory(flatpakData)) {
                return listOf(flatpakBin, "run", source.flatpakAppId)
            }
        }
        return null
    }

    private fun resolveBinary(names: List<String>, extraPaths: List<Path>): String? {
        for (explicit in extraPaths) {
            if (Files.isRegularFile(explicit) && Files.isExecutable(explicit)) {
                return explicit.toAbsolutePath().toString()
            }
        }
        val pathEnv = System.getenv("PATH").orEmpty()
        val pathDirs = pathEnv.split(File.pathSeparatorChar).filter { it.isNotBlank() }.map { Paths.get(it) }
        val fallbackDirs = listOf(Paths.get("/usr/bin"), Paths.get("/usr/local/bin"))
        for (name in names) {
            for (dir in (pathDirs + fallbackDirs)) {
                val candidate = dir.resolve(name)
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return candidate.toAbsolutePath().toString()
                }
            }
        }
        return null
    }
}
