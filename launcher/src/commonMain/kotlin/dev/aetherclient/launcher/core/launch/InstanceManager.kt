package dev.aetherclient.launcher.core.launch

import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.inject.JvmInjector
import dev.aetherclient.launcher.core.io.FileIoUtils
import dev.aetherclient.launcher.core.model.GameInstanceInfo
import dev.aetherclient.launcher.core.model.GcPreset
import dev.aetherclient.launcher.core.model.InstanceModItem
import dev.aetherclient.launcher.core.model.LogLevel
import dev.aetherclient.launcher.core.platform.OsType
import dev.aetherclient.launcher.core.platform.PlatformInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

object InstanceManager {
    private val json = Json { ignoreUnknownKeys = true }

    private val xmxRegex = Regex("""-Xmx(\d+)([GgMm])""")
    private val gcFlagRegex = Regex(
        """-XX:(?:\+Use(?:G1|Z|Shenandoah|Parallel|Serial)GC|\+ZGenerational|\+UnlockExperimentalVMOptions|G1NewSizePercent=\d+|G1ReservePercent=\d+|MaxGCPauseMillis=\d+|G1HeapRegionSize=\d+[MmGg]?)""",
        RegexOption.IGNORE_CASE
    )
    private val perfModSignatures = listOf(
        "sodium" to "Sodium",
        "lithium" to "Lithium",
        "iris" to "Iris",
        "immediatelyfast" to "ImmediatelyFast",
        "ferritecore" to "FerriteCore",
        "entityculling" to "EntityCulling"
    )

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
        val appImageHints: List<String>,
        val flatpakAppId: String?,
        val extraBinPaths: List<Path>,
        val nativeInstanceRoots: List<Path>,
        val flatpakInstanceRoots: List<Path>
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
                appImageHints = listOf("freesm"),
                flatpakAppId = "org.freesmlauncher.FreesmLauncher",
                extraBinPaths = listOf(
                    localAppData.resolve("Programs/FreesmLauncher/freesmlauncher.exe"),
                    progFiles.resolve("FreesmLauncher/freesmlauncher.exe"),
                    Paths.get("/Applications/Freesm Launcher.app/Contents/MacOS/freesmlauncher")
                ),
                nativeInstanceRoots = listOf(
                    home.resolve(".local/share/FreesmLauncher/instances"),
                    home.resolve("Library/Application Support/FreesmLauncher/instances"),
                    appData.resolve("FreesmLauncher/instances")
                ),
                flatpakInstanceRoots = listOf(
                    home.resolve(".var/app/org.freesmlauncher.FreesmLauncher/data/FreesmLauncher/instances")
                )
            ),
            LauncherSource(
                name = "PrismLauncher",
                binaryNames = listOf("prismlauncher", "prismlauncher.exe"),
                appImageHints = listOf("prism"),
                flatpakAppId = "org.prismlauncher.PrismLauncher",
                extraBinPaths = listOf(
                    localAppData.resolve("Programs/PrismLauncher/prismlauncher.exe"),
                    progFiles.resolve("PrismLauncher/prismlauncher.exe"),
                    Paths.get("/Applications/Prism Launcher.app/Contents/MacOS/prismlauncher")
                ),
                nativeInstanceRoots = listOf(
                    home.resolve(".local/share/PrismLauncher/instances"),
                    home.resolve("Library/Application Support/PrismLauncher/instances"),
                    appData.resolve("PrismLauncher/instances")
                ),
                flatpakInstanceRoots = listOf(
                    home.resolve(".var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/instances")
                )
            ),
            LauncherSource(
                name = "MultiMC",
                binaryNames = listOf("multimc", "multimc.exe"),
                appImageHints = listOf("multimc"),
                flatpakAppId = null,
                extraBinPaths = listOf(
                    localAppData.resolve("Programs/MultiMC/MultiMC.exe"),
                    Paths.get("/Applications/MultiMC.app/Contents/MacOS/MultiMC")
                ),
                nativeInstanceRoots = listOf(
                    home.resolve(".local/share/multimc/instances"),
                    home.resolve("Library/Application Support/MultiMC/instances"),
                    appData.resolve("MultiMC/instances")
                ),
                flatpakInstanceRoots = emptyList()
            )
        )
    }

    private fun modrinthProfileRoots(): List<Path> {
        val home = Paths.get(System.getProperty("user.home"))
        val appDataEnv = System.getenv("APPDATA")
        val appData = if (!appDataEnv.isNullOrBlank()) Paths.get(appDataEnv) else home.resolve("AppData/Roaming")
        return listOf(
            home.resolve(".config/ModrinthApp/profiles"),
            home.resolve(".local/share/ModrinthApp/profiles"),
            home.resolve(".config/com.modrinth.theseus/profiles"),
            home.resolve(".local/share/com.modrinth.theseus/profiles"),
            home.resolve("Library/Application Support/ModrinthApp/profiles"),
            home.resolve("Library/Application Support/com.modrinth.theseus/profiles"),
            appData.resolve("ModrinthApp/profiles"),
            appData.resolve("com.modrinth.theseus/profiles")
        )
    }

    private fun officialMinecraftRoots(): List<Path> {
        val home = Paths.get(System.getProperty("user.home"))
        val appDataEnv = System.getenv("APPDATA")
        val appData = if (!appDataEnv.isNullOrBlank()) Paths.get(appDataEnv) else home.resolve("AppData/Roaming")
        return listOf(
            home.resolve(".minecraft"),
            home.resolve("Library/Application Support/minecraft"),
            appData.resolve(".minecraft")
        )
    }

    suspend fun discoverInstances(customInstancesDir: String = ""): List<GameInstanceInfo> = withContext(Dispatchers.IO) {
        val found = mutableListOf<GameInstanceInfo>()
        val seenPaths = mutableSetOf<String>()

        // 1. PrismLauncher / FreesmLauncher / MultiMC (native + Flatpak properly paired; portable still discovered!)
        for (source in defaultSources()) {
            val nativeCmd = resolveNativeLauncherCommand(source)
            val flatpakCmd = resolveFlatpakLauncherCommand(source)

            for (root in source.nativeInstanceRoots) {
                scanMmcRoot(root, source.name, nativeCmd, seenPaths, found)
            }
            for (root in source.flatpakInstanceRoots) {
                // Pair Flatpak instance dirs with Flatpak command (fall back to native only if flatpak unavailable)
                val effectiveCmd = flatpakCmd ?: nativeCmd
                scanMmcRoot(root, source.name, effectiveCmd, seenPaths, found)
            }
        }

        // 2. Modrinth App profiles
        for (root in modrinthProfileRoots()) {
            if (!Files.isDirectory(root)) continue
            runCatching {
                Files.list(root).use { stream ->
                    stream.filter { Files.isDirectory(it) }.forEach { dir ->
                        val canonical = dir.toAbsolutePath().normalize().toString()
                        if (seenPaths.add(canonical)) {
                            parseModrinthProfileDir(dir)?.let(found::add)
                        }
                    }
                }
            }
        }

        // 3. Official .minecraft Fabric profiles
        for (mcRoot in officialMinecraftRoots()) {
            if (!Files.isDirectory(mcRoot)) continue
            val canonical = mcRoot.toAbsolutePath().normalize().toString()
            if (seenPaths.add(canonical)) {
                parseOfficialMinecraftDir(mcRoot)?.let(found::add)
            }
        }

        // 4. User-configured custom instances directory (portable Prism/Freesm/MultiMC/Modrinth or direct instance)
        val trimmedCustom = customInstancesDir.trim()
        if (trimmedCustom.isNotEmpty()) {
            val customRoot = runCatching { Paths.get(trimmedCustom) }.getOrNull()
            if (customRoot != null && Files.isDirectory(customRoot)) {
                val prismFallbackCmd = defaultSources().firstNotNullOfOrNull { resolveNativeLauncherCommand(it) }
                // Check if customRoot itself is a single instance
                val canonicalSelf = customRoot.toAbsolutePath().normalize().toString()
                if (Files.isRegularFile(customRoot.resolve("instance.cfg"))) {
                    if (seenPaths.add(canonicalSelf)) {
                        parseInstanceDir(customRoot, "Custom", prismFallbackCmd?.firstOrNull().orEmpty(), prismFallbackCmd.orEmpty())
                            ?.let(found::add)
                    }
                } else if (Files.isRegularFile(customRoot.resolve("profile.json"))) {
                    if (seenPaths.add(canonicalSelf)) {
                        parseModrinthProfileDir(customRoot)?.let(found::add)
                    }
                } else {
                    // Scan subdirectories for Prism/MultiMC or Modrinth profiles
                    runCatching {
                        Files.list(customRoot).use { stream ->
                            stream.filter { Files.isDirectory(it) }.forEach { dir ->
                                val canonical = dir.toAbsolutePath().normalize().toString()
                                if (seenPaths.add(canonical)) {
                                    val mmc = parseInstanceDir(
                                        dir = dir,
                                        launcherName = "Custom",
                                        launcherBinary = prismFallbackCmd?.firstOrNull().orEmpty(),
                                        launcherCommand = prismFallbackCmd.orEmpty()
                                    )
                                    if (mmc != null) {
                                        found.add(mmc)
                                    } else {
                                        parseModrinthProfileDir(dir)?.let(found::add)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        found.sortedWith(
            compareByDescending<GameInstanceInfo> { it.isCompatible && it.canDirectLaunch }
                .thenByDescending { it.isCompatible }
                .thenByDescending { it.mcVersion == "1.21.11" }
                .thenBy { it.name.lowercase() }
        )
    }

    private fun scanMmcRoot(
        root: Path,
        launcherName: String,
        cmd: List<String>?,
        seenPaths: MutableSet<String>,
        found: MutableList<GameInstanceInfo>
    ) {
        if (!Files.isDirectory(root)) return
        val binary = cmd?.firstOrNull().orEmpty()
        val effectiveCmd = cmd.orEmpty()
        runCatching {
            Files.list(root).use { stream ->
                stream.filter { Files.isDirectory(it) }.forEach { dir ->
                    val canonical = dir.toAbsolutePath().normalize().toString()
                    if (seenPaths.add(canonical)) {
                        parseInstanceDir(dir, launcherName, binary, effectiveCmd)?.let(found::add)
                    }
                }
            }
        }
    }

    internal fun parseInstanceDir(
        dir: Path,
        launcherName: String,
        launcherBinary: String,
        launcherCommand: List<String> = if (launcherBinary.isNotBlank()) listOf(launcherBinary) else emptyList()
    ): GameInstanceInfo? {
        val cfgPath = dir.resolve("instance.cfg")
        if (!Files.isRegularFile(cfgPath)) return null

        val cfgText = runCatching { Files.readString(cfgPath, StandardCharsets.UTF_8) }.getOrNull() ?: return null
        val folderName = dir.fileName.toString()
        val displayName = extractCfgValue(cfgText, "name")?.ifBlank { null } ?: folderName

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

        val gameDir = resolveGameDir(dir)
        val modStats = inspectModsDirectory(gameDir.resolve("mods"))
        val ramMb = parseDetectedRamMb(cfgText)
        val compatible = mcVersion == "1.21.11" && isFabric
        val uniqueId = "$launcherName:$folderName"

        return GameInstanceInfo(
            id = uniqueId,
            name = displayName,
            launcherName = launcherName,
            launcherBinary = launcherBinary,
            instanceDirPath = dir.toAbsolutePath().toString(),
            mcVersion = mcVersion.ifBlank { "?" },
            isFabric = isFabric,
            isCompatible = compatible,
            launcherCommand = launcherCommand,
            folderName = folderName,
            canDirectLaunch = launcherCommand.isNotEmpty(),
            detectedRamMb = ramMb,
            modCount = modStats.count,
            hasFabricApi = modStats.hasFabricApi,
            perfModBadges = modStats.perfBadges,
            gameDirPath = gameDir.toAbsolutePath().toString()
        )
    }

    internal fun parseModrinthProfileDir(dir: Path): GameInstanceInfo? {
        val profileJson = dir.resolve("profile.json")
        if (!Files.isRegularFile(profileJson)) return null
        return runCatching {
            val root = json.parseToJsonElement(Files.readString(profileJson, StandardCharsets.UTF_8)).jsonObject
            val folderName = dir.fileName.toString()
            val name = root["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: folderName
            val mcVersion = root["game_version"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val loader = root["loader"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val isFabric = loader.equals("fabric", ignoreCase = true)
            val memMb = (root["memory"] as? JsonObject)?.get("maximum")?.jsonPrimitive?.intOrNull
            val modStats = inspectModsDirectory(dir.resolve("mods"))
            GameInstanceInfo(
                id = "ModrinthApp:$folderName",
                name = name,
                launcherName = "Modrinth App",
                launcherBinary = "",
                instanceDirPath = dir.toAbsolutePath().toString(),
                mcVersion = mcVersion.ifBlank { "?" },
                isFabric = isFabric,
                isCompatible = mcVersion == "1.21.11" && isFabric,
                launcherCommand = emptyList(),
                folderName = folderName,
                canDirectLaunch = false,
                detectedRamMb = memMb,
                modCount = modStats.count,
                hasFabricApi = modStats.hasFabricApi,
                perfModBadges = modStats.perfBadges,
                gameDirPath = dir.toAbsolutePath().toString()
            )
        }.getOrNull()
    }

    internal fun parseOfficialMinecraftDir(mcDir: Path): GameInstanceInfo? {
        val versionsDir = mcDir.resolve("versions")
        if (!Files.isDirectory(versionsDir)) return null
        val fabricVersion = runCatching {
            Files.list(versionsDir).use { stream ->
                val names = stream.filter { Files.isDirectory(it) }
                    .map { it.fileName.toString() }
                    .toList()
                names.firstOrNull { it.contains("fabric-loader", ignoreCase = true) && it.contains("1.21.11") }
                    ?: names.firstOrNull { it.contains("fabric-loader", ignoreCase = true) }
            }
        }.getOrNull() ?: return null

        val mcVer = Regex("""(1\.\d+(?:\.\d+)?)""").findAll(fabricVersion).lastOrNull()?.value ?: "?"
        val modStats = inspectModsDirectory(mcDir.resolve("mods"))
        return GameInstanceInfo(
            id = "Minecraft:.minecraft",
            name = "Official .minecraft ($mcVer)",
            launcherName = ".minecraft",
            launcherBinary = "",
            instanceDirPath = mcDir.toAbsolutePath().toString(),
            mcVersion = mcVer,
            isFabric = true,
            isCompatible = mcVer == "1.21.11",
            launcherCommand = emptyList(),
            folderName = ".minecraft",
            canDirectLaunch = false,
            detectedRamMb = null,
            modCount = modStats.count,
            hasFabricApi = modStats.hasFabricApi,
            perfModBadges = modStats.perfBadges,
            gameDirPath = mcDir.toAbsolutePath().toString()
        )
    }

    private data class ModScanStats(
        val count: Int,
        val hasFabricApi: Boolean,
        val perfBadges: List<String>
    )

    private fun inspectModsDirectory(modsDir: Path): ModScanStats {
        if (!Files.isDirectory(modsDir)) return ModScanStats(0, false, emptyList())
        return runCatching {
            var count = 0
            var hasFabricApi = false
            val detectedPerf = LinkedHashSet<String>()
            Files.list(modsDir).use { stream ->
                stream.filter { Files.isRegularFile(it) }.forEach { file ->
                    val lower = file.fileName.toString().lowercase()
                    if (lower.endsWith(".jar")) {
                        count++
                        if (lower.contains("fabric-api") || lower.contains("fabric_api")) {
                            hasFabricApi = true
                        }
                        for ((needle, badge) in perfModSignatures) {
                            if (lower.contains(needle)) {
                                detectedPerf.add(badge)
                            }
                        }
                    }
                }
            }
            ModScanStats(count, hasFabricApi, detectedPerf.toList())
        }.getOrDefault(ModScanStats(0, false, emptyList()))
    }

    fun resolveGameDir(instanceDir: Path): Path {
        val dotMc = instanceDir.resolve(".minecraft")
        if (Files.isDirectory(dotMc)) return dotMc
        val mc = instanceDir.resolve("minecraft")
        if (Files.isDirectory(mc)) return mc
        return instanceDir
    }

    suspend fun listInstanceMods(instance: GameInstanceInfo): List<InstanceModItem> = withContext(Dispatchers.IO) {
        val gameDir = if (instance.gameDirPath.isNotBlank()) Paths.get(instance.gameDirPath) else resolveGameDir(Paths.get(instance.instanceDirPath))
        val modsDir = gameDir.resolve("mods")
        if (!Files.isDirectory(modsDir)) return@withContext emptyList()
        runCatching {
            Files.list(modsDir).use { stream ->
                stream.filter { Files.isRegularFile(it) }
                    .toList()
                    .mapNotNull { file ->
                        val fn = file.fileName.toString()
                        val enabled = fn.endsWith(".jar", ignoreCase = true)
                        val disabled = fn.endsWith(".jar.disabled", ignoreCase = true)
                        if (!enabled && !disabled) return@mapNotNull null
                        val cleanName = fn
                            .removeSuffix(".disabled")
                            .removeSuffix(".jar")
                            .replace(Regex("""[-_+]\d.*$"""), "")
                            .replace('-', ' ')
                            .replace('_', ' ')
                            .trim()
                            .ifBlank { fn.removeSuffix(".disabled").removeSuffix(".jar") }
                        val sizeKb = (runCatching { Files.size(file) }.getOrDefault(0L) / 1024L).coerceAtLeast(1L)
                        InstanceModItem(
                            fileName = fn,
                            displayName = cleanName,
                            enabled = enabled,
                            sizeKb = sizeKb,
                            fullPath = file.toAbsolutePath().toString()
                        )
                    }
                    .sortedWith(compareByDescending<InstanceModItem> { it.enabled }.thenBy { it.displayName.lowercase() })
            }
        }.getOrDefault(emptyList())
    }

    suspend fun toggleInstanceMod(mod: InstanceModItem): Result<InstanceModItem> = withContext(Dispatchers.IO) {
        runCatching {
            val src = Paths.get(mod.fullPath)
            require(Files.isRegularFile(src)) { "Mod file not found: ${mod.fileName}" }
            val targetName = if (mod.enabled) {
                "${mod.fileName}.disabled"
            } else {
                mod.fileName.removeSuffix(".disabled")
            }
            val dst = src.resolveSibling(targetName)
            try {
                Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: Exception) {
                Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING)
            }
            mod.copy(
                fileName = targetName,
                enabled = !mod.enabled,
                fullPath = dst.toAbsolutePath().toString()
            )
        }
    }

    suspend fun launchInstanceWithAgent(
        instance: GameInstanceInfo,
        agentJar: Path,
        ramAllocationMb: Int = 0,
        gcPreset: GcPreset = GcPreset.PRESERVE,
        isEnglish: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(instance.isCompatible) {
                LauncherStrings.tr(
                    isEnglish,
                    "Профиль ${instance.name} несовместим (нужен Fabric 1.21.11)",
                    "Profile ${instance.name} is incompatible (requires Fabric 1.21.11)"
                )
            }
            require(instance.canDirectLaunch && instance.launcherCommand.isNotEmpty()) {
                LauncherStrings.tr(
                    isEnglish,
                    "Прямой запуск недоступен для ${instance.launcherName}. Запустите игру в ${instance.launcherName} и используйте «Инжект в игру».",
                    "Direct launch is unavailable for ${instance.launcherName}. Start the game in ${instance.launcherName} and use Inject Running."
                )
            }
            val cfgPath = Paths.get(instance.instanceDirPath, "instance.cfg")
            require(Files.isRegularFile(cfgPath)) {
                LauncherStrings.tr(
                    isEnglish,
                    "Не найден instance.cfg для ${instance.name}",
                    "instance.cfg not found for ${instance.name}"
                )
            }
            require(Files.isRegularFile(agentJar)) {
                LauncherStrings.tr(
                    isEnglish,
                    "Не найден файл aether-agent.jar",
                    "aether-agent.jar payload not found"
                )
            }

            val original = Files.readString(cfgPath, StandardCharsets.UTF_8)
            val patched = patchInstanceCfgForAgent(original, agentJar, ramAllocationMb, gcPreset)
            FileIoUtils.writeStringAtomically(cfgPath, patched)

            launchProcessWithStderrCapture(instance, isEnglish)
        }
    }

    suspend fun launchInstanceVanilla(
        instance: GameInstanceInfo,
        ramAllocationMb: Int = 0,
        gcPreset: GcPreset = GcPreset.PRESERVE,
        isEnglish: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(instance.canDirectLaunch && instance.launcherCommand.isNotEmpty()) {
                LauncherStrings.tr(
                    isEnglish,
                    "Прямой запуск недоступен для ${instance.launcherName}.",
                    "Direct launch is unavailable for ${instance.launcherName}."
                )
            }
            val cfgPath = Paths.get(instance.instanceDirPath, "instance.cfg")
            if (Files.isRegularFile(cfgPath)) {
                val original = Files.readString(cfgPath, StandardCharsets.UTF_8)
                var cleaned = removeAgentFromInstanceCfg(original)
                if (ramAllocationMb > 0 || gcPreset != GcPreset.PRESERVE) {
                    cleaned = applyRamAndGcToCfg(cleaned, ramAllocationMb, gcPreset)
                }
                if (cleaned != original) {
                    FileIoUtils.writeStringAtomically(cfgPath, cleaned)
                }
            }
            launchProcessWithStderrCapture(instance, isEnglish)
        }
    }

    private fun launchProcessWithStderrCapture(instance: GameInstanceInfo, isEnglish: Boolean) {
        val devNull = File("/dev/null")
        val inputRedirect = if (devNull.exists()) {
            ProcessBuilder.Redirect.from(devNull)
        } else {
            ProcessBuilder.Redirect.PIPE
        }
        val stderrFile = Files.createTempFile("aether-launch-err-", ".log")
        val fullCmd = instance.launcherCommand + listOf("--launch", instance.folderName)
        JvmInjector.recordEvent(LogLevel.INFO, "Launching: ${fullCmd.joinToString(" ")}", "Launch")
        val proc = ProcessBuilder(fullCmd)
            .redirectInput(inputRedirect)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.to(stderrFile.toFile()))
            .start()
        if (!devNull.exists()) {
            runCatching { proc.outputStream.close() }
        }
        if (proc.waitFor(450L, TimeUnit.MILLISECONDS) && proc.exitValue() != 0) {
            val stderrSnippet = runCatching {
                Files.readString(stderrFile, StandardCharsets.UTF_8)
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(3)
                    .joinToString(" | ")
                    .take(220)
            }.getOrDefault("")
            runCatching { Files.deleteIfExists(stderrFile) }
            val detail = if (stderrSnippet.isNotBlank()) ": $stderrSnippet" else ""
            val msg = LauncherStrings.tr(
                isEnglish,
                "Лаунчер завершился с кодом ${proc.exitValue()}$detail",
                "Launcher exited with code ${proc.exitValue()}$detail"
            )
            JvmInjector.recordEvent(LogLevel.ERROR, msg, "Launch")
            error(msg)
        }
        // Clean up stderr temp file once the launcher finishes or on JVM exit
        stderrFile.toFile().deleteOnExit()
    }

    /**
     * Strips any injected Aether -javaagent entry from all discovered instance.cfg files
     * without removing user JVM arguments like -Xmx or GC flags, and restores
     * `OverrideJavaArgs=false` when `JvmArgs` becomes empty.
     */
    suspend fun cleanAllPatchedInstances(customInstancesDir: String = ""): Int = withContext(Dispatchers.IO) {
        var cleanedCount = 0
        val roots = mutableListOf<Path>()
        for (source in defaultSources()) {
            roots.addAll(source.nativeInstanceRoots)
            roots.addAll(source.flatpakInstanceRoots)
        }
        val trimmedCustom = customInstancesDir.trim()
        if (trimmedCustom.isNotEmpty()) {
            runCatching { Paths.get(trimmedCustom) }.getOrNull()?.let { custom ->
                if (Files.isRegularFile(custom.resolve("instance.cfg"))) {
                    if (cleanSingleInstanceCfg(custom.resolve("instance.cfg"))) cleanedCount++
                } else if (Files.isDirectory(custom)) {
                    roots.add(custom)
                }
            }
        }
        for (root in roots.distinct()) {
            if (!Files.isDirectory(root)) continue
            runCatching {
                Files.list(root).use { stream ->
                    stream.filter { Files.isDirectory(it) }.forEach { dir ->
                        val cfgPath = dir.resolve("instance.cfg")
                        if (Files.isRegularFile(cfgPath) && cleanSingleInstanceCfg(cfgPath)) {
                            cleanedCount++
                        }
                    }
                }
            }
        }
        cleanedCount
    }

    suspend fun cleanSingleInstance(instance: GameInstanceInfo): Boolean = withContext(Dispatchers.IO) {
        val cfgPath = Paths.get(instance.instanceDirPath, "instance.cfg")
        if (!Files.isRegularFile(cfgPath)) return@withContext false
        cleanSingleInstanceCfg(cfgPath)
    }

    private fun cleanSingleInstanceCfg(cfgPath: Path): Boolean = runCatching {
        val original = Files.readString(cfgPath, StandardCharsets.UTF_8)
        val cleaned = removeAgentFromInstanceCfg(original)
        if (cleaned != original) {
            FileIoUtils.writeStringAtomically(cfgPath, cleaned)
            true
        } else {
            false
        }
    }.getOrDefault(false)

    internal fun removeAgentFromInstanceCfg(cfgText: String): String {
        val normalized = cfgText.replace("\r\n", "\n")
        val lines = normalized.split('\n').toMutableList()
        var modified = false
        var jvmArgsBecameEmpty = false
        for (i in lines.indices) {
            val trimmed = lines[i].trim()
            if (trimmed.startsWith("JvmArgs=")) {
                val raw = trimmed.substringAfter("JvmArgs=").trim()
                val existing = unwrapQSettingsJvmArgs(raw)
                val stripped = stripExistingAetherAgent(existing)
                if (stripped != existing) {
                    lines[i] = "JvmArgs=${escapeQSettings(stripped)}"
                    modified = true
                    if (stripped.isBlank()) {
                        jvmArgsBecameEmpty = true
                    }
                }
            }
        }
        if (!modified) return cfgText
        if (jvmArgsBecameEmpty) {
            for (i in lines.indices) {
                val trimmed = lines[i].trim()
                if (trimmed.startsWith("OverrideJavaArgs=")) {
                    lines[i] = "OverrideJavaArgs=false"
                } else if (trimmed.startsWith("OverrideJvmArgs=")) {
                    lines[i] = "OverrideJvmArgs=false"
                }
            }
        }
        val joined = lines.joinToString("\n")
        return if (joined.endsWith("\n")) joined else "$joined\n"
    }

    internal fun patchInstanceCfgForAgent(
        cfgText: String,
        agentJar: Path,
        ramAllocationMb: Int = 0,
        gcPreset: GcPreset = GcPreset.PRESERVE
    ): String {
        val absAgent = agentJar.toAbsolutePath().normalize().toString().replace('\\', '/')
        val agentFlag = if (absAgent.contains(' ')) "\"-javaagent:$absAgent\"" else "-javaagent:$absAgent"

        val normalized = cfgText.replace("\r\n", "\n")
        val lines = normalized.split('\n').toMutableList()

        val generalIdx = lines.indexOfFirst { it.trim() == "[General]" }
        if (generalIdx < 0) {
            val baseCfg = buildString {
                append("[General]\n")
                append("OverrideJavaArgs=true\n")
                append("JvmArgs=").append(agentFlag).append('\n')
                if (normalized.isNotBlank()) {
                    append(normalized)
                    if (!normalized.endsWith('\n')) append('\n')
                }
            }
            return if (ramAllocationMb > 0 || gcPreset != GcPreset.PRESERVE) {
                applyRamAndGcToCfg(baseCfg, ramAllocationMb, gcPreset)
            } else {
                baseCfg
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

        var cleanedExisting = stripExistingAetherAgent(existingJvmArgs)
        if (gcPreset != GcPreset.PRESERVE) {
            cleanedExisting = applyGcFlagsToArgs(cleanedExisting, gcPreset)
        }
        if (ramAllocationMb > 0) {
            cleanedExisting = cleanedExisting.replace(xmxRegex, "").replace(Regex("""\s+"""), " ").trim()
        }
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
            nextSectionIdx++
        }

        if (ramAllocationMb > 0) {
            upsertGeneralKey(lines, generalIdx, nextSectionIdx, "OverrideMemory", "true")
            // Recompute nextSectionIdx after possible insertion
            val updatedNext = findNextSection(lines, generalIdx)
            upsertGeneralKey(lines, generalIdx, updatedNext, "MaxMemAlloc", ramAllocationMb.toString())
        }

        val joined = lines.joinToString("\n")
        return if (joined.endsWith("\n")) joined else "$joined\n"
    }

    internal fun applyRamAndGcToCfg(cfgText: String, ramAllocationMb: Int, gcPreset: GcPreset): String {
        val normalized = cfgText.replace("\r\n", "\n")
        val lines = normalized.split('\n').toMutableList()
        var generalIdx = lines.indexOfFirst { it.trim() == "[General]" }
        if (generalIdx < 0) {
            lines.add(0, "[General]")
            generalIdx = 0
        }
        if (ramAllocationMb > 0) {
            upsertGeneralKey(lines, generalIdx, findNextSection(lines, generalIdx), "OverrideMemory", "true")
            upsertGeneralKey(lines, generalIdx, findNextSection(lines, generalIdx), "MaxMemAlloc", ramAllocationMb.toString())
            // Strip any conflicting -Xmx flag inside JvmArgs so MaxMemAlloc wins cleanly
            val nextAfterMem = findNextSection(lines, generalIdx)
            for (i in (generalIdx + 1) until nextAfterMem) {
                val t = lines[i].trim()
                if (t.startsWith("JvmArgs=")) {
                    val curArgs = unwrapQSettingsJvmArgs(t.substringAfter("JvmArgs=").trim())
                    val stripped = curArgs.replace(xmxRegex, "").replace(Regex("""\s+"""), " ").trim()
                    if (stripped != curArgs) {
                        lines[i] = "JvmArgs=${escapeQSettings(stripped)}"
                    }
                    break
                }
            }
        }
        if (gcPreset != GcPreset.PRESERVE) {
            val nextIdx = findNextSection(lines, generalIdx)
            var existingArgs = ""
            var jvmIdx = -1
            for (i in (generalIdx + 1) until nextIdx) {
                val t = lines[i].trim()
                if (t.startsWith("JvmArgs=")) {
                    jvmIdx = i
                    existingArgs = unwrapQSettingsJvmArgs(t.substringAfter("JvmArgs=").trim())
                }
            }
            val updatedArgs = applyGcFlagsToArgs(existingArgs, gcPreset)
            upsertGeneralKey(lines, generalIdx, findNextSection(lines, generalIdx), "OverrideJavaArgs", "true")
            if (jvmIdx >= 0) {
                // Re-locate JvmArgs in case OverrideJavaArgs was inserted above
                val newIdx = ((generalIdx + 1) until findNextSection(lines, generalIdx))
                    .firstOrNull { lines[it].trim().startsWith("JvmArgs=") }
                if (newIdx != null) {
                    lines[newIdx] = "JvmArgs=${escapeQSettings(updatedArgs)}"
                }
            } else {
                lines.add(findNextSection(lines, generalIdx), "JvmArgs=${escapeQSettings(updatedArgs)}")
            }
        }
        val joined = lines.joinToString("\n")
        return if (joined.endsWith("\n")) joined else "$joined\n"
    }

    private fun applyGcFlagsToArgs(args: String, preset: GcPreset): String {
        val stripped = args.replace(gcFlagRegex, "").replace(Regex("""\s+"""), " ").trim()
        val presetFlags = when (preset) {
            GcPreset.PRESERVE -> ""
            GcPreset.G1GC -> "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M"
            GcPreset.GEN_ZGC -> "-XX:+UseZGC -XX:+ZGenerational"
        }
        return listOf(stripped, presetFlags).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    private fun findNextSection(lines: List<String>, generalIdx: Int): Int {
        for (i in (generalIdx + 1) until lines.size) {
            if (lines[i].trim().startsWith('[')) return i
        }
        return lines.size
    }

    private fun upsertGeneralKey(lines: MutableList<String>, generalIdx: Int, nextSectionIdx: Int, key: String, value: String) {
        val prefix = "$key="
        for (i in (generalIdx + 1) until nextSectionIdx) {
            if (lines[i].trim().startsWith(prefix)) {
                lines[i] = "$prefix$value"
                return
            }
        }
        lines.add(nextSectionIdx.coerceAtLeast(generalIdx + 1), "$prefix$value")
    }

    internal fun parseDetectedRamMb(cfgText: String): Int? {
        val overrideMem = extractCfgValue(cfgText, "OverrideMemory")?.equals("true", ignoreCase = true) == true
        val maxMemAlloc = extractCfgValue(cfgText, "MaxMemAlloc")?.toIntOrNull()
        if (overrideMem && maxMemAlloc != null && maxMemAlloc > 0) {
            return maxMemAlloc
        }
        val jvmArgs = extractCfgValue(cfgText, "JvmArgs").orEmpty()
        val xmxMatch = xmxRegex.find(jvmArgs)
        if (xmxMatch != null) {
            val amount = xmxMatch.groupValues[1].toIntOrNull()
            val unit = xmxMatch.groupValues[2].lowercase()
            if (amount != null && amount > 0) {
                return if (unit == "g") amount * 1024 else amount
            }
        }
        return maxMemAlloc?.takeIf { it > 0 }
    }

    /**
     * Unwraps Qt QSettings string escaping safely without breaking a single quoted JVM flag
     * like `"-javaagent:/dir with spaces/aether-agent.jar"`.
     */
    internal fun unwrapQSettingsJvmArgs(rawValue: String): String {
        val unescaped = unescapeQSettings(rawValue)
        if (unescaped.length >= 2 && unescaped.startsWith('"') && unescaped.endsWith('"')) {
            val inner = unescaped.substring(1, unescaped.length - 1)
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

    private fun resolveNativeLauncherCommand(source: LauncherSource): List<String>? {
        val nativeBin = resolveBinary(source.binaryNames, source.extraBinPaths)
        if (nativeBin != null) {
            return listOf(nativeBin)
        }
        // Check portable AppImages on Linux (~/Applications, ~/.local/bin, ~/Downloads)
        if (PlatformInfo.os == OsType.LINUX && source.appImageHints.isNotEmpty()) {
            val home = Paths.get(System.getProperty("user.home"))
            val appImageDirs = listOf(
                home.resolve("Applications"),
                home.resolve(".local/bin"),
                home.resolve("Downloads")
            )
            for (dir in appImageDirs) {
                if (!Files.isDirectory(dir)) continue
                val found = runCatching {
                    Files.list(dir).use { stream ->
                        stream.filter { p ->
                            val n = p.fileName.toString().lowercase()
                            Files.isRegularFile(p) && Files.isExecutable(p) &&
                                n.endsWith(".appimage") &&
                                source.appImageHints.any { hint -> n.contains(hint) }
                        }.findFirst().orElse(null)
                    }
                }.getOrNull()
                if (found != null) {
                    return listOf(found.toAbsolutePath().toString())
                }
            }
        }
        return null
    }

    private fun resolveFlatpakLauncherCommand(source: LauncherSource): List<String>? {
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
        val home = Paths.get(System.getProperty("user.home"))
        val fallbackDirs = listOf(Paths.get("/usr/bin"), Paths.get("/usr/local/bin"), home.resolve(".local/bin"))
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
